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
            lockReservation(scope);
            var rows = entries(scope);
            var state = replay(rows);
            requireHistoricalIntent(scope, rows);
            return new Snapshot(rows.size(), state, false);
        }));
    }

    private Snapshot appendLocked(Scope scope, Command command) {
        lockReservation(scope);
        var rows = entries(scope);
        var current = replay(rows);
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

    private void lockReservation(Scope scope) {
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
        if (tenderEvents == null || tenderEvents != 0) throw conflict();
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

    private static SaleLifecycle replay(List<Entry> rows) {
        if (rows.size() > 12) throw new IllegalStateException("Invalid lifecycle history");
        var current = SaleLifecycle.initial();
        int version = 0;
        for (var row : rows) {
            if (row.version() != ++version ||
                    (row.event().name().startsWith("VERIFIED_") != (row.evidenceId() != null))) {
                throw new IllegalStateException("Invalid lifecycle history");
            }
            current = current.advance(row.event());
        }
        return current;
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
