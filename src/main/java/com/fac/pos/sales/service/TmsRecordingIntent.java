package com.fac.pos.sales.service;

import com.fac.pos.pricing.model.CanonicalSaleQuote;
import com.fac.pos.sales.model.SaleLifecycle.Event;
import com.fac.pos.sales.model.SaleLifecycle.Phase;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Dormant transactional preparation, not a transport or dispatch permit.
 * An existing intent is never permission to resend. Future TMS integration
 * must establish authenticated contract, payload and evidence independently.
 */
final class TmsRecordingIntent {
    record Prepared(UUID eventId, boolean duplicate, Phase phase) {}
    private final NamedParameterJdbcTemplate sql;
    private final TransactionTemplate tx;
    private final SaleLifecycleJournal journal;
    private final Clock clock;

    TmsRecordingIntent(NamedParameterJdbcTemplate sql, PlatformTransactionManager manager, Clock clock) {
        this.sql = Objects.requireNonNull(sql);
        this.clock = Objects.requireNonNull(clock);
        tx = new TransactionTemplate(Objects.requireNonNull(manager));
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        journal = new SaleLifecycleJournal(sql, manager, clock);
    }

    Prepared prepare(CanonicalSaleQuote quote, UUID sale, UUID eventId) {
        Objects.requireNonNull(quote);
        Objects.requireNonNull(sale);
        Objects.requireNonNull(eventId);
        return Objects.requireNonNull(tx.execute(status -> {
            var q = quote.scope();
            var scope = new SaleLifecycleJournal.Scope(q.merchantId(), q.storeId(), q.terminalId(), sale);
            var p = new MapSqlParameterSource().addValue("merchant",q.merchantId())
                .addValue("store",q.storeId()).addValue("terminal",q.terminalId())
                .addValue("actor",q.actorId()).addValue("sale",sale)
                .addValue("quote",quote.quoteId()).addValue("digest",quote.sha256())
                .addValue("event",eventId);
            var locked = sql.query("""
                SELECT id FROM pos_sale_idempotency_keys WHERE id=:sale
                  AND merchant_id=:merchant AND store_id=:store AND terminal_id=:terminal
                  AND created_by_user_id=:actor AND payload_sha256=:digest FOR UPDATE
                """,p,(rs,n)->rs.getObject("id",UUID.class));
            if (locked.size()!=1) throw conflict();
            var documents = sql.query("""
                SELECT q.canonical_document FROM pos_sale_quote_bindings b
                JOIN pos_sale_quotes q ON q.id=b.quote_id AND q.document_sha256=b.document_sha256
                JOIN pos_sale_funding_seals s ON s.sale_key_id=b.sale_key_id
                WHERE b.sale_key_id=:sale AND b.quote_id=:quote AND b.merchant_id=:merchant
                  AND b.store_id=:store AND b.terminal_id=:terminal AND b.actor_user_id=:actor
                  AND b.document_sha256=:digest AND s.funded_minor=:funded
                """,p.addValue("funded",quote.calculated().total().grossMinor()),
                (rs,n)->rs.getBytes("canonical_document"));
            if (documents.size()!=1 || !MessageDigest.isEqual(documents.getFirst(),quote.canonicalBytes()))
                throw conflict();
            var existing=sql.query("""
                SELECT recording_event_id FROM pos_tms_recording_intents
                WHERE sale_key_id=:sale AND merchant_id=:merchant AND store_id=:store
                  AND terminal_id=:terminal AND actor_user_id=:actor AND quote_id=:quote
                """,p,(rs,n)->rs.getObject("recording_event_id",UUID.class));
            var command=new SaleLifecycleJournal.Command(eventId,0,q.actorId(),Event.START_RECORDING,null);
            if (!existing.isEmpty()) {
                if (existing.size()!=1 || !eventId.equals(existing.getFirst())) throw conflict();
                var replay=journal.append(scope,command);
                if (!replay.duplicate()) throw conflict();
                return new Prepared(eventId,true,replay.state().phase());
            }
            var current=journal.read(scope);
            if (current.version()!=0 || current.state().phase()!=Phase.AWAITING_RECORDING) throw conflict();
            Integer cases=sql.queryForObject("""
                SELECT count(*) FROM pos_sale_reconciliation_cases
                WHERE merchant_id=:merchant AND sale_key_id=:sale AND status='OPEN'
                """,p,Integer.class);
            if (cases==null || cases!=0) throw conflict();
            if (sql.update("""
                INSERT INTO pos_tms_recording_intents
                  (sale_key_id,merchant_id,store_id,terminal_id,actor_user_id,quote_id,recording_event_id,created_at)
                VALUES (:sale,:merchant,:store,:terminal,:actor,:quote,:event,:at)
                """,p.addValue("at",Timestamp.from(clock.instant())))!=1) throw conflict();
            var started=journal.append(scope,command);
            if (started.duplicate() || started.state().phase()!=Phase.RECORDING_IN_PROGRESS) throw conflict();
            return new Prepared(eventId,false,started.state().phase());
        }));
    }

    /** A lost reply or process restart is uncertain, never automatic retransmission. */
    SaleLifecycleJournal.Snapshot markUnknown(SaleLifecycleJournal.Scope scope, UUID actor,
            UUID eventId, int expectedVersion) {
        return journal.append(scope,new SaleLifecycleJournal.Command(eventId,expectedVersion,
            actor,Event.RECORDING_UNKNOWN,null));
    }

    private static IllegalStateException conflict() {
        return new IllegalStateException("TMS recording intent conflict");
    }
}
