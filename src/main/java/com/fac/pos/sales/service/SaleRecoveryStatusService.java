package com.fac.pos.sales.service;

import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import java.time.Instant;
import java.util.UUID;
import com.fac.pos.synchronization.entity.SaleReconciliationCase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** Local metadata only. No provider evidence, retry authority or release. */
@Service
public class SaleRecoveryStatusService {
    private final PosAuthorizationService authorization;
    private final NamedParameterJdbcTemplate sql;
    private final boolean enabled;

    public SaleRecoveryStatusService(PosAuthorizationService authorization,NamedParameterJdbcTemplate sql,
            @Value("${fac.pos.sales.recovery-status-enabled:false}") boolean enabled) {
        this.authorization=authorization;this.sql=sql;this.enabled=enabled;
    }

    public Status status(String identity,UUID merchant,UUID store,UUID terminal,UUID clientTransaction) {
        if(!enabled)throw denied();
        if(merchant==null || store==null || terminal==null || clientTransaction==null)throw denied();
        var actor=authorize(identity,merchant,store);
        var rows=sql.query("""
            SELECT EXISTS(SELECT 1 FROM pos_sale_quote_bindings b WHERE b.sale_key_id=k.id) AS quote_bound,
                EXISTS(SELECT 1 FROM pos_sale_tender_events t WHERE t.merchant_id=k.merchant_id AND t.sale_key_id=k.id) AS tender_present,
                EXISTS(SELECT 1 FROM pos_sale_lifecycle_events l WHERE l.merchant_id=k.merchant_id AND l.sale_key_id=k.id) AS lifecycle_present,
                EXISTS(SELECT 1 FROM pos_local_sale_cancellations c WHERE c.sale_key_id=k.id) AS local_cancel,
                EXISTS(SELECT 1 FROM pos_sale_reconciliation_cases r WHERE r.merchant_id=k.merchant_id
                    AND r.store_id=k.store_id AND r.terminal_id=k.terminal_id AND r.sale_key_id=k.id AND r.status='OPEN') AS open_case
            FROM pos_sale_idempotency_keys k
            WHERE k.merchant_id=:merchant AND k.store_id=:store AND k.terminal_id=:terminal
                AND k.client_transaction_id=:transaction AND k.state='RESERVED'
            """,new MapSqlParameterSource().addValue("merchant",merchant).addValue("store",store)
                .addValue("terminal",terminal).addValue("transaction",clientTransaction),
            (rs,n)->new Status(merchant,store,terminal,clientTransaction,rs.getBoolean("quote_bound"),
                rs.getBoolean("tender_present"),rs.getBoolean("lifecycle_present"),rs.getBoolean("local_cancel"),
                rs.getBoolean("open_case")));
        if(!actor.equals(authorize(identity,merchant,store)))throw denied();
        if(rows.size()!=1)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Local reservation unavailable");
        return rows.getFirst();
    }

    /** Exact existing OPEN case, not an authorization to resolve or release the device. */
    public ReconciliationHandoff reconciliation(String identity,UUID merchant,UUID store,UUID terminal,UUID clientTransaction) {
        if(!enabled || merchant==null || store==null || terminal==null || clientTransaction==null)throw denied();
        var actor=authorize(identity,merchant,store);
        var rows=sql.query("""
            SELECT r.id,r.reason_code,r.created_at
            FROM pos_sale_idempotency_keys k
            JOIN pos_sale_reconciliation_cases r ON r.sale_key_id=k.id
              AND r.merchant_id=k.merchant_id AND r.store_id=k.store_id AND r.terminal_id=k.terminal_id
            WHERE k.merchant_id=:merchant AND k.store_id=:store AND k.terminal_id=:terminal
              AND k.client_transaction_id=:transaction AND k.state='RESERVED' AND r.status='OPEN'
            """,new MapSqlParameterSource().addValue("merchant",merchant).addValue("store",store)
                .addValue("terminal",terminal).addValue("transaction",clientTransaction),
            (rs,n)->new ReconciliationHandoff(merchant,store,terminal,clientTransaction,
                rs.getObject("id",UUID.class),SaleReconciliationCase.Reason.valueOf(rs.getString("reason_code")),
                SaleReconciliationCase.Status.OPEN,rs.getTimestamp("created_at").toInstant()));
        if(!actor.equals(authorize(identity,merchant,store)))throw denied();
        if(rows.size()!=1)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Scoped open case unavailable");
        return rows.getFirst();
    }

    public record ReconciliationHandoff(UUID merchantId,UUID storeId,UUID terminalId,UUID clientTransactionId,
        UUID caseId,SaleReconciliationCase.Reason reason,SaleReconciliationCase.Status status,Instant openedAt) {}

    /** Historical HOLD observations only; no current financial outcome or permission to act. */
    public EvidencePage evidence(String identity,UUID merchant,UUID store,UUID terminal,UUID clientTransaction,
            UUID caseId,int page,int limit) {
        if(!enabled || merchant==null || store==null || terminal==null || clientTransaction==null || caseId==null)throw denied();
        if(page<0 || page>1000 || limit<1 || limit>50)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid evidence page");
        var actor=authorizeEvidence(identity,merchant,store);
        var rows=sql.query("""
            SELECT e.id,e.provider_kind,e.observation,e.observed_at,e.recorded_at,e.disposition
            FROM pos_sale_idempotency_keys k
            JOIN pos_sale_reconciliation_cases r ON r.sale_key_id=k.id
              AND r.merchant_id=k.merchant_id AND r.store_id=k.store_id AND r.terminal_id=k.terminal_id
            LEFT JOIN LATERAL (
                SELECT h.id,h.provider_kind,h.observation,h.observed_at,h.recorded_at,h.disposition
                FROM pos_reconciliation_review_evidence h
                WHERE h.merchant_id=k.merchant_id AND h.store_id=k.store_id AND h.terminal_id=k.terminal_id
                  AND h.sale_key_id=k.id AND h.case_id=r.id
                ORDER BY h.recorded_at DESC,h.id DESC LIMIT :fetch OFFSET :offset
            ) e ON true
            WHERE k.merchant_id=:merchant AND k.store_id=:store AND k.terminal_id=:terminal
              AND k.client_transaction_id=:transaction AND k.state='RESERVED'
              AND r.id=:caseId AND r.status='OPEN'
            ORDER BY e.recorded_at DESC,e.id DESC
            """,new MapSqlParameterSource().addValue("merchant",merchant).addValue("store",store)
                .addValue("terminal",terminal).addValue("transaction",clientTransaction).addValue("caseId",caseId)
                .addValue("fetch",limit+1).addValue("offset",page*limit),
            (rs,n)->{
                UUID id=rs.getObject("id",UUID.class);
                return id==null?null:new EvidenceEntry(id,rs.getString("provider_kind"),rs.getString("observation"),
                    rs.getTimestamp("observed_at").toInstant(),rs.getTimestamp("recorded_at").toInstant(),rs.getString("disposition"));
            });
        if(!actor.equals(authorizeEvidence(identity,merchant,store)))throw denied();
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Scoped open case unavailable");
        var entries=rows.stream().filter(java.util.Objects::nonNull).limit(limit).toList();
        return new EvidencePage(merchant,store,terminal,clientTransaction,caseId,page,
            page<1000 && rows.size()>limit,entries);
    }

    /** Scoped historical review requests, including own requests; no decision authority. */
    public ReviewRequestPage reviewRequests(String identity,UUID merchant,UUID store,UUID terminal,
            UUID clientTransaction,UUID caseId,int page,int limit) {
        if(!enabled || merchant==null || store==null || terminal==null || clientTransaction==null || caseId==null)throw denied();
        if(page<0 || page>1000 || limit<1 || limit>50)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid review page");
        var actor=authorizeEvidence(identity,merchant,store);
        var rows=sql.query("""
            SELECT h.id,h.evidence_id,h.own_request,h.requested_at,h.expires_at,h.review_state,h.decided_at
            FROM pos_sale_idempotency_keys k
            JOIN pos_sale_reconciliation_cases c ON c.sale_key_id=k.id
                AND c.merchant_id=k.merchant_id AND c.store_id=k.store_id AND c.terminal_id=k.terminal_id
            LEFT JOIN LATERAL (
                SELECT q.id,q.evidence_id,q.requester_id=:actor AS own_request,q.requested_at,q.expires_at,
                    CASE WHEN d.decision='APPROVE_HOLD' THEN 'HOLD_APPROVED'
                         WHEN d.decision='REJECT' THEN 'REJECTED'
                         WHEN q.expires_at<=statement_timestamp() THEN 'EXPIRED'
                         ELSE 'PENDING' END AS review_state,d.decided_at
                FROM pos_reconciliation_review_requests q
                LEFT JOIN pos_reconciliation_review_decisions d ON d.request_id=q.id
                WHERE q.merchant_id=k.merchant_id AND q.store_id=k.store_id AND q.terminal_id=k.terminal_id
                  AND q.sale_key_id=k.id AND q.case_id=c.id AND q.requested_disposition='HOLD'
                ORDER BY q.requested_at DESC,q.id DESC LIMIT :fetch OFFSET :offset
            ) h ON true
            WHERE k.merchant_id=:merchant AND k.store_id=:store AND k.terminal_id=:terminal
                AND k.client_transaction_id=:transaction AND k.state='RESERVED'
                AND c.id=:caseId AND c.status='OPEN'
            ORDER BY h.requested_at DESC,h.id DESC
            """,new MapSqlParameterSource().addValue("merchant",merchant).addValue("store",store)
                .addValue("terminal",terminal).addValue("transaction",clientTransaction).addValue("caseId",caseId)
                .addValue("actor",actor.userId()).addValue("fetch",limit+1).addValue("offset",page*limit),
            (rs,n)->{
                UUID id=rs.getObject("id",UUID.class);
                if(id==null)return null;
                var decided=rs.getTimestamp("decided_at");
                return new ReviewRequestEntry(id,rs.getObject("evidence_id",UUID.class),rs.getBoolean("own_request"),
                    rs.getTimestamp("requested_at").toInstant(),rs.getTimestamp("expires_at").toInstant(),
                    ReviewState.valueOf(rs.getString("review_state")),decided==null?null:decided.toInstant());
            });
        if(!actor.equals(authorizeEvidence(identity,merchant,store)))throw denied();
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Scoped open case unavailable");
        return new ReviewRequestPage(merchant,store,terminal,clientTransaction,caseId,page,
            page<1000 && rows.size()>limit,rows.stream().filter(java.util.Objects::nonNull).limit(limit).toList());
    }

    /** Exact request status; never infer a result from an offset page or missing row. */
    public ReviewRequestStatus reviewRequestStatus(String identity,UUID merchant,UUID store,UUID terminal,
            UUID clientTransaction,UUID caseId,UUID requestId) {
        if(!enabled || merchant==null || store==null || terminal==null || clientTransaction==null
                || caseId==null || requestId==null)throw denied();
        var actor=authorizeEvidence(identity,merchant,store);
        var rows=sql.query("""
            SELECT q.id,q.evidence_id,q.requester_id=:actor AS own_request,q.requested_at,q.expires_at,
                CASE WHEN d.decision='APPROVE_HOLD' THEN 'HOLD_APPROVED'
                     WHEN d.decision='REJECT' THEN 'REJECTED'
                     WHEN q.expires_at<=statement_timestamp() THEN 'EXPIRED'
                     ELSE 'PENDING' END AS review_state,d.decided_at
            FROM pos_sale_idempotency_keys k
            JOIN pos_sale_reconciliation_cases c ON c.sale_key_id=k.id
              AND c.merchant_id=k.merchant_id AND c.store_id=k.store_id AND c.terminal_id=k.terminal_id
            JOIN pos_reconciliation_review_requests q ON q.sale_key_id=k.id AND q.case_id=c.id
              AND q.merchant_id=k.merchant_id AND q.store_id=k.store_id AND q.terminal_id=k.terminal_id
            LEFT JOIN pos_reconciliation_review_decisions d ON d.request_id=q.id
            WHERE k.merchant_id=:merchant AND k.store_id=:store AND k.terminal_id=:terminal
                AND k.client_transaction_id=:transaction AND k.state='RESERVED'
                AND c.id=:caseId AND c.status='OPEN' AND q.id=:requestId AND q.requested_disposition='HOLD'
            """,new MapSqlParameterSource().addValue("merchant",merchant).addValue("store",store)
                .addValue("terminal",terminal).addValue("transaction",clientTransaction).addValue("caseId",caseId)
                .addValue("actor",actor.userId()).addValue("requestId",requestId),
            (rs,n)->{
                var decided=rs.getTimestamp("decided_at");
                return new ReviewRequestEntry(rs.getObject("id",UUID.class),rs.getObject("evidence_id",UUID.class),
                    rs.getBoolean("own_request"),rs.getTimestamp("requested_at").toInstant(),
                    rs.getTimestamp("expires_at").toInstant(),ReviewState.valueOf(rs.getString("review_state")),
                    decided==null?null:decided.toInstant());
            });
        if(!actor.equals(authorizeEvidence(identity,merchant,store)))throw denied();
        if(rows.size()!=1)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Scoped review request unavailable");
        return new ReviewRequestStatus(merchant,store,terminal,clientTransaction,caseId,rows.getFirst());
    }

    public record ReviewRequestStatus(UUID merchantId,UUID storeId,UUID terminalId,UUID clientTransactionId,
        UUID caseId,ReviewRequestEntry entry) {}

    public enum ReviewState { PENDING, EXPIRED, HOLD_APPROVED, REJECTED }
    public record ReviewRequestEntry(UUID requestId,UUID evidenceId,boolean ownRequest,Instant requestedAt,
        Instant expiresAt,ReviewState state,Instant decidedAt) {}
    public record ReviewRequestPage(UUID merchantId,UUID storeId,UUID terminalId,UUID clientTransactionId,
        UUID caseId,int page,boolean hasNext,java.util.List<ReviewRequestEntry> entries) {}

    private PosAuthorizationService.AuthorizedStore authorizeEvidence(String identity,UUID merchant,UUID store) {
        var actor=authorize(identity,merchant,store);
        if(actor.userId()==null || actor.role()!=MerchantRole.OWNER ||
                !actor.equals(authorization.requireStorePermission(identity,merchant,store,PosPermission.REFUND)))throw denied();
        return actor;
    }

    public record EvidenceEntry(UUID evidenceId,String providerKind,String observation,Instant observedAt,
        Instant recordedAt,String disposition) {}
    public record EvidencePage(UUID merchantId,UUID storeId,UUID terminalId,UUID clientTransactionId,UUID caseId,
        int page,boolean hasNext,java.util.List<EvidenceEntry> entries) {}

    private PosAuthorizationService.AuthorizedStore authorize(String identity,UUID merchant,UUID store) {
        var actor=authorization.requireStorePermission(identity,merchant,store,PosPermission.VIEW_REPORTS);
        if(actor==null || !merchant.equals(actor.merchantId()) || !store.equals(actor.storeId())
            || (actor.role()!=MerchantRole.OWNER && actor.role()!=MerchantRole.MANAGER))throw denied();
        return actor;
    }

    private static AccessDeniedException denied(){return new AccessDeniedException("Sale recovery status denied");}

    public record Status(UUID merchantId,UUID storeId,UUID terminalId,UUID clientTransactionId,
        boolean quoteBound,boolean tenderJournalPresent,boolean lifecycleJournalPresent,
        boolean localCancellationRecorded,boolean openReconciliation) {}
}
