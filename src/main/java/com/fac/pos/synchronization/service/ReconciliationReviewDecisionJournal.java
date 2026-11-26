package com.fac.pos.synchronization.service;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Dormant internal decision journal; APPROVE_HOLD means continued hold, never release. */
final class ReconciliationReviewDecisionJournal {
    enum Decision { APPROVE_HOLD, REJECT }
    record Decided(UUID requestId, Decision decision, Instant decidedAt, boolean duplicate) {}
    @FunctionalInterface
    interface ReviewProof {
        /** Revalidate both independent tokens, active sessions and scoped permissions on every call. */
        ReconciliationReviewAdmission.ReviewContext revalidate();
    }
    private record Request(UUID requesterId, Instant requestedAt, Instant expiresAt, Instant observedAt) {}
    private record Stored(UUID reviewerId, Decision decision, Instant decidedAt) {}

    private final NamedParameterJdbcTemplate sql;
    private final TransactionTemplate tx;
    private final Clock clock;

    ReconciliationReviewDecisionJournal(NamedParameterJdbcTemplate sql,
            PlatformTransactionManager manager,Clock clock) {
        this.sql=Objects.requireNonNull(sql);
        this.clock=Objects.requireNonNull(clock);
        tx=new TransactionTemplate(Objects.requireNonNull(manager));
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    Decided decide(ReconciliationReviewAdmission.Scope scope,UUID evidenceId,UUID requestId,
            Decision decision,ReviewProof proof) {
        if(scope==null || scope.merchantId()==null || scope.storeId()==null || scope.terminalId()==null
                || scope.clientTransactionId()==null || scope.caseId()==null || evidenceId==null
                || requestId==null || decision==null || proof==null)throw denied();
        return Objects.requireNonNull(tx.execute(status->{
            var context=requireContext(scope,proof.revalidate());
            var p=new MapSqlParameterSource().addValue("merchant",scope.merchantId()).addValue("store",scope.storeId())
                .addValue("terminal",scope.terminalId()).addValue("transaction",scope.clientTransactionId())
                .addValue("sale",context.saleReservationId()).addValue("caseId",scope.caseId())
                .addValue("evidence",evidenceId).addValue("request",requestId)
                .addValue("requester",context.requesterUserId()).addValue("reviewer",context.reviewerUserId());
            var locked=sql.query("""
                SELECT id FROM pos_sale_idempotency_keys
                WHERE id=:sale AND merchant_id=:merchant AND store_id=:store AND terminal_id=:terminal
                  AND client_transaction_id=:transaction AND state='RESERVED' FOR UPDATE
                """,p,(rs,n)->rs.getObject("id",UUID.class));
            if(locked.size()!=1 || !context.saleReservationId().equals(locked.getFirst()))throw denied();
            var requests=sql.query("""
                SELECT q.requester_id,q.requested_at,q.expires_at,e.observed_at
                FROM pos_reconciliation_review_requests q
                JOIN pos_reconciliation_review_evidence e ON e.id=q.evidence_id
                  AND e.merchant_id=q.merchant_id AND e.store_id=q.store_id AND e.terminal_id=q.terminal_id
                  AND e.sale_key_id=q.sale_key_id AND e.case_id=q.case_id
                JOIN pos_sale_reconciliation_cases c ON c.id=q.case_id AND c.merchant_id=q.merchant_id
                  AND c.store_id=q.store_id AND c.terminal_id=q.terminal_id AND c.sale_key_id=q.sale_key_id
                WHERE q.id=:request AND q.merchant_id=:merchant AND q.store_id=:store AND q.terminal_id=:terminal
                  AND q.sale_key_id=:sale AND q.case_id=:caseId AND q.evidence_id=:evidence
                  AND q.requester_id=:requester AND q.requested_disposition='HOLD' AND e.disposition='HOLD'
                  AND c.status='OPEN' FOR UPDATE OF q
                """,p,(rs,n)->new Request(rs.getObject("requester_id",UUID.class),
                    rs.getTimestamp("requested_at").toInstant(),rs.getTimestamp("expires_at").toInstant(),
                    rs.getTimestamp("observed_at").toInstant()));
            if(requests.size()!=1 || !context.requesterUserId().equals(requests.getFirst().requesterId())
                    || !context.equals(requireContext(scope,proof.revalidate())))throw denied();
            var request=requests.getFirst();
            var existing=sql.query("""
                SELECT reviewer_id,decision,decided_at FROM pos_reconciliation_review_decisions WHERE request_id=:request
                """,p,(rs,n)->new Stored(rs.getObject("reviewer_id",UUID.class),
                    Decision.valueOf(rs.getString("decision")),rs.getTimestamp("decided_at").toInstant()));
            if(!existing.isEmpty()){
                if(existing.size()!=1 || !context.reviewerUserId().equals(existing.getFirst().reviewerId())
                        || decision!=existing.getFirst().decision())throw denied();
                if(!context.equals(requireContext(scope,proof.revalidate())))throw denied();
                return new Decided(requestId,decision,existing.getFirst().decidedAt(),true);
            }
            Instant now=clock.instant().truncatedTo(ChronoUnit.MICROS);
            requireCurrentWindow(request,decision,now);
            if(sql.update("""
                INSERT INTO pos_reconciliation_review_decisions
                    (request_id,requester_id,reviewer_id,requested_at,expires_at,decision,decided_at)
                VALUES (:request,:requester,:reviewer,:requestedAt,:expiresAt,:decision,:now)
                """,p.addValue("requestedAt",Timestamp.from(request.requestedAt()))
                    .addValue("expiresAt",Timestamp.from(request.expiresAt())).addValue("decision",decision.name())
                    .addValue("now",Timestamp.from(now)))!=1)throw denied();
            if(sql.update("""
                INSERT INTO pos_audit_events(id,merchant_id,store_id,terminal_id,actor_user_id,action,subject_id,approval_reference,created_at)
                VALUES (:audit,:merchant,:store,:terminal,:reviewer,:action,:caseId,:reference,:now)
                """,p.addValue("audit",UUID.randomUUID()).addValue("reference",requestId.toString())
                    .addValue("action",decision==Decision.APPROVE_HOLD?"RECONCILIATION_HOLD_APPROVED":"RECONCILIATION_REVIEW_REJECTED"))!=1)throw denied();
            // A failure here rolls back BOTH rows; no successful result escapes a stale proof.
            if(!context.equals(requireContext(scope,proof.revalidate())))throw denied();
            requireCurrentWindow(request,decision,clock.instant());
            return new Decided(requestId,decision,now,false);
        }));
    }

    private static ReconciliationReviewAdmission.ReviewContext requireContext(
            ReconciliationReviewAdmission.Scope scope,ReconciliationReviewAdmission.ReviewContext context) {
        if(context==null || !scope.equals(context.scope()) || context.saleReservationId()==null
                || context.requesterUserId()==null || context.reviewerUserId()==null || context.reason()==null
                || context.requesterUserId().equals(context.reviewerUserId()))throw denied();
        return context;
    }

    private static void requireCurrentWindow(Request request,Decision decision,Instant now) {
        if(now.isBefore(request.requestedAt()) || !now.isBefore(request.expiresAt())
                || now.isBefore(request.observedAt()))throw denied();
        // A negative review may reject a stale observation, but never an expired request.
        if(decision==Decision.APPROVE_HOLD && request.observedAt().isBefore(now.minusSeconds(300)))throw denied();
    }

    private static AccessDeniedException denied(){return new AccessDeniedException("Reconciliation review decision denied");}
}

