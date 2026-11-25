package com.fac.pos.synchronization.service;

import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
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

/** Dormant request journal. A request cannot change case or financial state. */
final class ReconciliationReviewRequestJournal {
    record Requested(UUID requestId, Instant expiresAt, boolean duplicate) {}
    private final NamedParameterJdbcTemplate sql;
    private final PosAuthorizationService auth;
    private final TransactionTemplate tx;
    private final Clock clock;

    ReconciliationReviewRequestJournal(NamedParameterJdbcTemplate sql,PosAuthorizationService auth,
            PlatformTransactionManager manager,Clock clock) {
        this.sql=Objects.requireNonNull(sql);
        this.auth=Objects.requireNonNull(auth);
        this.clock=Objects.requireNonNull(clock);
        tx=new TransactionTemplate(Objects.requireNonNull(manager));
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    Requested request(String identity,ReconciliationReviewAdmission.Scope scope,UUID evidenceId,UUID requestId) {
        return request(identity,scope,evidenceId,requestId,false);
    }

    Requested requestAsOwner(String identity,ReconciliationReviewAdmission.Scope scope,UUID evidenceId,UUID requestId) {
        return request(identity,scope,evidenceId,requestId,true);
    }

    private Requested request(String identity,ReconciliationReviewAdmission.Scope scope,UUID evidenceId,UUID requestId,
            boolean ownerOnly) {
        if(identity==null || identity.isBlank() || scope==null || scope.merchantId()==null || scope.storeId()==null
                || scope.terminalId()==null || scope.clientTransactionId()==null || scope.caseId()==null
                || evidenceId==null || requestId==null)throw denied();
        return Objects.requireNonNull(tx.execute(status->{
            var actor=authorize(identity,scope,ownerOnly);
            var p=new MapSqlParameterSource().addValue("merchant",scope.merchantId()).addValue("store",scope.storeId())
                .addValue("terminal",scope.terminalId()).addValue("transaction",scope.clientTransactionId())
                .addValue("caseId",scope.caseId()).addValue("evidence",evidenceId)
                .addValue("request",requestId).addValue("actor",actor.userId());
            var sales=sql.query("""
                SELECT id FROM pos_sale_idempotency_keys WHERE merchant_id=:merchant AND store_id=:store
                    AND terminal_id=:terminal AND client_transaction_id=:transaction AND state='RESERVED' FOR UPDATE
                """,p,(rs,n)->rs.getObject("id",UUID.class));
            if(sales.size()!=1)throw denied();
            p.addValue("sale",sales.getFirst());
            var evidence=sql.query("""
                SELECT e.recorded_at FROM pos_reconciliation_review_evidence e
                JOIN pos_sale_reconciliation_cases c ON c.id=e.case_id AND c.merchant_id=e.merchant_id
                  AND c.store_id=e.store_id AND c.terminal_id=e.terminal_id AND c.sale_key_id=e.sale_key_id
                WHERE e.id=:evidence AND e.merchant_id=:merchant AND e.store_id=:store AND e.terminal_id=:terminal
                  AND e.sale_key_id=:sale AND e.case_id=:caseId AND e.disposition='HOLD' AND c.status='OPEN'
                """,p,(rs,n)->rs.getTimestamp("recorded_at").toInstant());
            if(evidence.size()!=1 || !actor.equals(authorize(identity,scope,ownerOnly)))throw denied();
            var now=clock.instant().truncatedTo(ChronoUnit.MICROS);
            if(now.isBefore(evidence.getFirst()))throw denied();
            var expires=now.plusSeconds(300);
            int inserted=sql.update("""
                INSERT INTO pos_reconciliation_review_requests
                    (id,merchant_id,store_id,terminal_id,sale_key_id,case_id,evidence_id,requester_id,requested_at,expires_at)
                VALUES (:request,:merchant,:store,:terminal,:sale,:caseId,:evidence,:actor,:at,:expires)
                ON CONFLICT (id) DO NOTHING
                """,p.addValue("at",Timestamp.from(now)).addValue("expires",Timestamp.from(expires)));
            if(inserted==0) {
                var stored=sql.query("""
                    SELECT expires_at FROM pos_reconciliation_review_requests
                    WHERE id=:request AND merchant_id=:merchant AND store_id=:store AND terminal_id=:terminal
                        AND sale_key_id=:sale AND case_id=:caseId AND evidence_id=:evidence AND requester_id=:actor
                        AND requested_disposition='HOLD'
                    """,p,(rs,n)->rs.getTimestamp("expires_at").toInstant());
                if(stored.size()!=1)throw denied();
                return new Requested(requestId,stored.getFirst(),true);
            }
            if(inserted!=1)throw denied();
            if(sql.update("""
                INSERT INTO pos_audit_events(id,merchant_id,store_id,terminal_id,actor_user_id,action,subject_id,approval_reference,created_at)
                VALUES (:audit,:merchant,:store,:terminal,:actor,'RECONCILIATION_REVIEW_REQUESTED',:caseId,:reference,:at)
                """,p.addValue("audit",UUID.randomUUID()).addValue("reference",requestId.toString()))!=1)throw denied();
            return new Requested(requestId,expires,false);
        }));
    }

    private PosAuthorizationService.AuthorizedStore authorize(String identity,ReconciliationReviewAdmission.Scope scope,boolean ownerOnly) {
        var actor=auth.requireStorePermission(identity,scope.merchantId(),scope.storeId(),PosPermission.REFUND);
        if(actor==null || actor.userId()==null || !scope.merchantId().equals(actor.merchantId())
                || !scope.storeId().equals(actor.storeId()) || (actor.role()!=MerchantRole.OWNER && (ownerOnly || actor.role()!=MerchantRole.MANAGER))
                || !actor.equals(auth.requireStorePermission(identity,scope.merchantId(),scope.storeId(),PosPermission.VIEW_REPORTS)))
            throw denied();
        return actor;
    }
    private static AccessDeniedException denied(){return new AccessDeniedException("Reconciliation review request denied");}
}
