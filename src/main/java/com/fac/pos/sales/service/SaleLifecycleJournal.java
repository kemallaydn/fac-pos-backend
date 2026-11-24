package com.fac.pos.sales.service;

import com.fac.pos.sales.model.SaleLifecycle;
import com.fac.pos.sales.model.SaleLifecycle.Event;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Dormant internal persistence building block, intentionally NOT a Spring bean.
 * No public entry point, provider dispatch, or proof verifier exists. The
 * future authorized adapter must bind the actor and evidence to this sale
 * before invoking this journal; a UUID alone does not verify an outcome.
 */
final class SaleLifecycleJournal {
    record Scope(UUID merchantId, UUID storeId, UUID terminalId, UUID saleKeyId) {
        Scope {
            Objects.requireNonNull(merchantId);
            Objects.requireNonNull(storeId);
            Objects.requireNonNull(terminalId);
            Objects.requireNonNull(saleKeyId);
        }
    }

    record Command(UUID eventId, int expectedVersion, UUID actorId, Event event, UUID evidenceId) {
        Command {
            Objects.requireNonNull(eventId);
            Objects.requireNonNull(actorId);
            Objects.requireNonNull(event);
            if (expectedVersion < 0 || expectedVersion > 12 ||
                    (event.name().startsWith("VERIFIED_") != (evidenceId != null))) {
                throw new IllegalArgumentException("Invalid lifecycle event metadata");
            }
        }
    }

    record Snapshot(int version, SaleLifecycle state, boolean duplicate) {}
    private record Entry(int version, UUID id, UUID actorId, Event event, UUID evidenceId) {}

    private final NamedParameterJdbcTemplate sql;
    private final TransactionTemplate tx;
    private final Clock clock;

    SaleLifecycleJournal(NamedParameterJdbcTemplate sql, PlatformTransactionManager manager, Clock clock) {
        this.sql = Objects.requireNonNull(sql);
        this.clock = Objects.requireNonNull(clock);
        this.tx = new TransactionTemplate(Objects.requireNonNull(manager));
        this.tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    Snapshot append(Scope scope, Command command) {
        Objects.requireNonNull(scope);
        Objects.requireNonNull(command);
        return Objects.requireNonNull(tx.execute(status -> appendLocked(scope, command)));
    }

    Snapshot read(Scope scope) {
        Objects.requireNonNull(scope);
        return Objects.requireNonNull(tx.execute(status -> {
            boolean split = lockReservation(scope);
            var rows = entries(scope);
            var state = replay(rows, split);
            if (split) requireRecordingIntent(scope, rows);
            requireHistoricalIntent(scope, rows);
            return new Snapshot(rows.size(), state, false);
        }));
    }

    private Snapshot appendLocked(Scope scope, Command command) {
        boolean split = lockReservation(scope);
        if (split && isPaymentEvent(command.event())) throw conflict();
        var rows = entries(scope);
        var current = replay(rows, split);
        if (split) {
            requireRecordingIntent(scope, rows);
            if (command.event() == Event.START_RECORDING) {
                requireIntentEvent(scope, command.eventId(), command.actorId());
            } else if (command.event() == Event.START_RECEIPT) {
                requireReceiptIntent(scope, command.eventId(), command.actorId(), command.expectedVersion());
            } else if (command.event() == Event.START_SYNC) {
                requireSyncIntent(scope, command.eventId(), command.actorId(), command.expectedVersion());
            }
        }
        requireHistoricalIntent(scope, rows);
        // Lost acknowledgement: an exact historical replay can return current
        // status but never append another event or imply permission to dispatch.
        for (var row : rows) {
            if (row.id().equals(command.eventId())) {
                if (row.version() != command.expectedVersion() + 1
                        || !row.actorId().equals(command.actorId())
                        || row.event() != command.event()
                        || !Objects.equals(row.evidenceId(), command.evidenceId())) {
                    throw conflict();
                }
                return new Snapshot(rows.size(), current, true);
            }
        }
        if (command.expectedVersion() != rows.size()) throw conflict();
        var next = current.advance(command.event());
        int version = rows.size() + 1;
        var at = Timestamp.from(clock.instant());
        int inserted = sql.update("""
            INSERT INTO pos_sale_lifecycle_events
                (merchant_id, store_id, terminal_id, sale_key_id, event_version,
                 event_id, actor_user_id, event_type, evidence_id, recorded_at)
            VALUES (:merchant, :store, :terminal, :sale, :version,
                    :eventId, :actor, :event, :evidence, :at)
            """, params(scope).addValue("version", version)
                .addValue("eventId", command.eventId()).addValue("actor", command.actorId())
                .addValue("event", command.event().name()).addValue("evidence", command.evidenceId())
                .addValue("at", at));
        if (inserted != 1) throw new IllegalStateException("Lifecycle append failed");
        var reason = SaleLifecycleReconciliationIntent.reason(command.event());
        if (reason != null) {
            SaleLifecycleReconciliationIntent.ensure(sql, scope, command.actorId(), reason, at);
        }
        return new Snapshot(version, next, false);
    }

    private void requireHistoricalIntent(Scope scope, List<Entry> rows) {
        if (rows.stream().anyMatch(row -> SaleLifecycleReconciliationIntent.reason(row.event()) != null)) {
            SaleLifecycleReconciliationIntent.requireExisting(sql, scope);
        }
    }

    private boolean lockReservation(Scope scope) {
        // Serialize ALL cooperative writers on the same existing reservation.
        var rows = sql.query("""
            SELECT id FROM pos_sale_idempotency_keys
            WHERE merchant_id=:merchant AND store_id=:store AND terminal_id=:terminal AND id=:sale
            FOR UPDATE
            """, params(scope), (rs, n) -> rs.getObject("id", UUID.class));
        if (rows.size() != 1) throw conflict();
        Integer tenderEvents = sql.queryForObject("""
            SELECT count(*) FROM pos_sale_tender_events
            WHERE merchant_id=:merchant AND sale_key_id=:sale
            """, params(scope), Integer.class);
        if (tenderEvents == null) throw conflict();
        Integer bindings = sql.queryForObject("""
            SELECT count(*) FROM pos_sale_quote_bindings
            WHERE merchant_id=:merchant AND store_id=:store AND terminal_id=:terminal AND sale_key_id=:sale
            """, params(scope), Integer.class);
        if (bindings == null || bindings < 0 || bindings > 1) throw conflict();
        if (bindings == 0 && tenderEvents == 0) return false;
        // A quote-bound reservation may only enter recording after a durable
        // split seal; there is no alternative single-payment shortcut.
        Integer valid = sql.queryForObject("""
            SELECT count(*) FROM pos_sale_funding_seals s
            JOIN pos_sale_tender_events e ON e.merchant_id=s.merchant_id
                AND e.sale_key_id=s.sale_key_id AND e.event_version=s.tender_version
            WHERE s.merchant_id=:merchant AND s.store_id=:store AND s.terminal_id=:terminal
                AND s.sale_key_id=:sale AND s.tender_version=:count AND e.kind='CONFIRMED'
                AND s.funded_minor=(SELECT sum(t.amount_minor) FROM pos_sale_tender_events t
                    WHERE t.merchant_id=s.merchant_id AND t.sale_key_id=s.sale_key_id AND t.kind='CONFIRMED')
            """, params(scope).addValue("count",tenderEvents), Integer.class);
        if (valid == null || valid != 1 || bindings != 1) throw conflict();
        return true;
    }

    private List<Entry> entries(Scope scope) {
        return sql.query("""
            SELECT event_version, event_id, actor_user_id, event_type, evidence_id
            FROM pos_sale_lifecycle_events
            WHERE merchant_id=:merchant AND store_id=:store AND terminal_id=:terminal AND sale_key_id=:sale
            ORDER BY event_version
            LIMIT 13
            """, params(scope), (rs, n) -> new Entry(rs.getInt("event_version"),
                rs.getObject("event_id", UUID.class), rs.getObject("actor_user_id", UUID.class),
                Event.valueOf(rs.getString("event_type")), rs.getObject("evidence_id", UUID.class)));
    }

    private static SaleLifecycle replay(List<Entry> rows, boolean split) {
        if (rows.size() > 12) throw new IllegalStateException("Invalid lifecycle history");
        var current = split ? SaleLifecycle.fundedFromSplitTender() : SaleLifecycle.initial();
        int version = 0;
        for (var row : rows) {
            if (row.version() != ++version || (split && isPaymentEvent(row.event())) ||
                    (row.event().name().startsWith("VERIFIED_") != (row.evidenceId() != null))) {
                throw new IllegalStateException("Invalid lifecycle history");
            }
            current = current.advance(row.event());
        }
        return current;
    }

    private void requireRecordingIntent(Scope scope, List<Entry> rows) {
        for (var row : rows) {
            if (row.event() == Event.START_RECORDING) {
                requireIntentEvent(scope, row.id(), row.actorId());
            } else if (row.event() == Event.START_RECEIPT) {
                requireReceiptIntent(scope, row.id(), row.actorId(), row.version()-1);
            } else if (row.event() == Event.START_SYNC) {
                requireSyncIntent(scope, row.id(), row.actorId(), row.version()-1);
            }
        }
    }

    private void requireIntentEvent(Scope scope, UUID eventId, UUID actor) {
        Integer count=sql.queryForObject("""
            SELECT count(*) FROM pos_tms_recording_intents
            WHERE sale_key_id=:sale AND merchant_id=:merchant AND store_id=:store
              AND terminal_id=:terminal AND recording_event_id=:event AND actor_user_id=:actor
            """,params(scope).addValue("event",eventId).addValue("actor",actor),Integer.class);
        if (count==null || count!=1) throw conflict();
    }

    private void requireReceiptIntent(Scope scope, UUID eventId, UUID actor, int version) {
        Integer count=sql.queryForObject("""
            SELECT count(*) FROM pos_fiscal_receipt_intents
            WHERE sale_key_id=:sale AND merchant_id=:merchant AND store_id=:store
              AND terminal_id=:terminal AND receipt_event_id=:event AND actor_user_id=:actor
              AND expected_version=:version
            """,params(scope).addValue("event",eventId).addValue("actor",actor)
                .addValue("version",version),Integer.class);
        if (count==null || count!=1) throw conflict();
    }

    private void requireSyncIntent(Scope scope, UUID eventId, UUID actor, int version) {
        Integer count=sql.queryForObject("""
            SELECT count(*) FROM pos_sale_sync_intents
            WHERE sale_key_id=:sale AND merchant_id=:merchant AND store_id=:store
              AND terminal_id=:terminal AND sync_event_id=:event AND actor_user_id=:actor
              AND expected_version=:version
            """,params(scope).addValue("event",eventId).addValue("actor",actor)
                .addValue("version",version),Integer.class);
        if (count==null || count!=1) throw conflict();
    }

    private static boolean isPaymentEvent(Event event) {
        return switch(event) {
            case START_PAYMENT, PAYMENT_UNKNOWN, VERIFIED_FULL_PAYMENT, VERIFIED_PAYMENT_DECLINED -> true;
            default -> false;
        };
    }

    private static MapSqlParameterSource params(Scope scope) {
        return new MapSqlParameterSource().addValue("merchant", scope.merchantId())
            .addValue("store", scope.storeId()).addValue("terminal", scope.terminalId())
            .addValue("sale", scope.saleKeyId());
    }

    private static IllegalStateException conflict() {
        return new IllegalStateException("Sale lifecycle scope or version conflict");
    }
}
