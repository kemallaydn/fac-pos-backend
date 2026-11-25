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
