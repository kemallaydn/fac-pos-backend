package com.fac.pos.sales.service;

import com.fac.pos.sales.model.SaleLifecycle.Event;
import com.fac.pos.synchronization.entity.SaleReconciliationCase.Reason;
import java.sql.Timestamp;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/**
 * Internal metadata-only bridge to the existing V9 first-writer case/outbox.
 * Invoked only inside the journal transaction. No provider I/O, authority,
 * worker, resolution or automatic retry. Not a Spring bean.
 */
final class SaleLifecycleReconciliationIntent {
    private SaleLifecycleReconciliationIntent() {}

    static Reason reason(Event event) {
        return switch (event) {
            case PAYMENT_UNKNOWN -> Reason.PAYMENT_UNCERTAIN;
            case RECORDING_UNKNOWN -> Reason.TMS_UNCERTAIN;
            case VERIFIED_RECORDING_REJECTED -> Reason.TMS_REJECTED;
            case RECEIPT_UNKNOWN -> Reason.RECEIPT_UNCERTAIN;
            case VERIFIED_RECEIPT_REJECTED -> Reason.RECEIPT_REJECTED;
            case SYNC_UNKNOWN -> Reason.SYNC_UNCERTAIN;
            case VERIFIED_SYNC_REJECTED -> Reason.SYNC_REJECTED;
            default -> null;
        };
    }

    static void ensure(NamedParameterJdbcTemplate sql, SaleLifecycleJournal.Scope scope,
            UUID actor, Reason reason, Timestamp at) {
        UUID proposed = UUID.randomUUID();
        var p = params(scope).addValue("id", proposed).addValue("actor", actor)
            .addValue("reason", reason.name()).addValue("at", at);
        int inserted = sql.update("""
            INSERT INTO pos_sale_reconciliation_cases
              (id,merchant_id,store_id,terminal_id,sale_key_id,opened_by_user_id,reason_code,status,created_at)
            VALUES (:id,:merchant,:store,:terminal,:sale,:actor,:reason,'OPEN',:at)
            ON CONFLICT (merchant_id,sale_key_id) DO NOTHING
            """, p);
        if (inserted == 1) {
            p.addValue("caseId", proposed).addValue("outboxId", UUID.randomUUID())
                .addValue("auditId", UUID.randomUUID());
            if (sql.update("""
                INSERT INTO pos_sale_sync_outbox
                  (id,merchant_id,store_id,terminal_id,reconciliation_case_id,event_type,delivery_state,created_at)
                VALUES (:outboxId,:merchant,:store,:terminal,:caseId,'RECONCILIATION_REQUESTED','PENDING',:at)
                """, p) != 1) throw conflict();
            if (sql.update("""
                INSERT INTO pos_audit_events
                  (id,merchant_id,store_id,terminal_id,actor_user_id,action,subject_id,created_at)
                VALUES (:auditId,:merchant,:store,:terminal,:actor,'SALE_RECONCILIATION_OPENED',:caseId,:at)
                """, p) != 1) throw conflict();
        } else if (inserted != 0) {
            throw conflict();
        }
        requireExisting(sql, scope);
    }

    /** Do not invent an acknowledgement or repair an incomplete prior case. */
    static void requireExisting(NamedParameterJdbcTemplate sql, SaleLifecycleJournal.Scope scope) {
        Integer count = sql.queryForObject("""
            SELECT count(*) FROM pos_sale_reconciliation_cases c
            JOIN pos_sale_sync_outbox o ON o.merchant_id=c.merchant_id
              AND o.store_id=c.store_id AND o.terminal_id=c.terminal_id
              AND o.reconciliation_case_id=c.id
            WHERE c.merchant_id=:merchant AND c.store_id=:store
              AND c.terminal_id=:terminal AND c.sale_key_id=:sale AND c.status='OPEN'
              AND o.event_type='RECONCILIATION_REQUESTED' AND o.delivery_state='PENDING'
              AND EXISTS (SELECT 1 FROM pos_audit_events a
                  WHERE a.merchant_id=c.merchant_id AND a.store_id=c.store_id
                    AND a.terminal_id=c.terminal_id AND a.subject_id=c.id
                    AND a.actor_user_id=c.opened_by_user_id
                    AND a.action='SALE_RECONCILIATION_OPENED')
            """, params(scope), Integer.class);
        if (count == null || count != 1) throw conflict();
    }

    private static MapSqlParameterSource params(SaleLifecycleJournal.Scope scope) {
        return new MapSqlParameterSource().addValue("merchant", scope.merchantId())
            .addValue("store", scope.storeId()).addValue("terminal", scope.terminalId())
            .addValue("sale", scope.saleKeyId());
    }

    private static IllegalStateException conflict() {
        return new IllegalStateException("Incomplete reconciliation intent");
    }
}
