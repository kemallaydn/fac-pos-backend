package com.fac.pos.sales.service;

import com.fac.pos.pricing.model.CanonicalSaleQuote;
import com.fac.pos.sales.model.SplitTender;
import com.fac.pos.sales.model.SplitTender.Method;
import com.fac.pos.sales.model.SplitTender.Outcome;
import com.fac.pos.synchronization.entity.SaleReconciliationCase.Reason;
import java.security.MessageDigest;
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

/** Dormant internal journal. Evidence IDs are references, never proof or dispatch permission. */
final class SplitTenderJournal {
    enum Kind { START, UNKNOWN, CONFIRMED, DECLINED }
    record Command(UUID eventId, int expectedVersion, UUID attemptId, Kind kind,
            Method method, Long amountMinor, UUID evidenceId) {
        Command {
            Objects.requireNonNull(eventId);
            Objects.requireNonNull(attemptId);
            Objects.requireNonNull(kind);
            boolean valid = switch (kind) {
                case START -> method != null && amountMinor != null && amountMinor > 0 && evidenceId == null;
                case UNKNOWN -> method == null && amountMinor == null && evidenceId == null;
                case CONFIRMED -> method == null && amountMinor != null && amountMinor > 0 && evidenceId != null;
                case DECLINED -> method == null && amountMinor != null && amountMinor == 0 && evidenceId != null;
            };
            if (!valid || expectedVersion < 0 || expectedVersion >= 60) throw conflict();
        }
    }
    /** Supplemental received/change values, not independently authenticated cash proof. */
    record CashDetail(long receivedMinor, long changeMinor) {
        CashDetail {
            if (receivedMinor <= 0 || changeMinor < 0 || changeMinor >= receivedMinor) {
                throw conflict();
            }
        }
        long appliedMinor() { return receivedMinor - changeMinor; }
    }
    record Snapshot(int version, SplitTender funding, boolean duplicate) {}
    record Seal(int tenderVersion, long fundedMinor, boolean duplicate) {}

    private final NamedParameterJdbcTemplate sql;
    private final TransactionTemplate tx;
    private final Clock clock;

    SplitTenderJournal(NamedParameterJdbcTemplate sql, PlatformTransactionManager manager, Clock clock) {
        this.sql = Objects.requireNonNull(sql);
        this.clock = Objects.requireNonNull(clock);
        tx = new TransactionTemplate(Objects.requireNonNull(manager));
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    Snapshot read(CanonicalSaleQuote quote, UUID sale) {
        return process(quote, sale, null, null, null);
    }

    Snapshot append(CanonicalSaleQuote quote, UUID sale, Command command) {
        return process(quote, sale, Objects.requireNonNull(command), null, null);
    }

    /** Dormant path: persist cash detail with its exact confirmation, in one transaction. */
    Snapshot appendCashConfirmation(CanonicalSaleQuote quote, UUID sale, Command command,
            CashDetail cash) {
        Objects.requireNonNull(command);
        Objects.requireNonNull(cash);
        if (command.kind()!=Kind.CONFIRMED || command.amountMinor()!=cash.appliedMinor()) {
            throw conflict();
        }
        return process(quote,sale,command,null,cash);
    }

    /** Explicit one-time handoff; an OPEN reconciliation case blocks first seal. */
    Seal seal(CanonicalSaleQuote quote, UUID sale, int expectedVersion) {
        if (expectedVersion < 1 || expectedVersion > 60) throw conflict();
        var snapshot = process(quote, sale, null, expectedVersion, null);
        return new Seal(snapshot.version(), snapshot.funding().confirmedMinor(), snapshot.duplicate());
    }

    private Snapshot process(CanonicalSaleQuote quote, UUID sale, Command command, Integer sealVersion, CashDetail cash) {
        Objects.requireNonNull(quote);
        Objects.requireNonNull(sale);
        return Objects.requireNonNull(tx.execute(status -> {
            var scope = quote.scope();
            var p = new MapSqlParameterSource().addValue("merchant",scope.merchantId())
                .addValue("store",scope.storeId()).addValue("terminal",scope.terminalId())
                .addValue("actor",scope.actorId()).addValue("sale",sale)
                .addValue("quote",quote.quoteId()).addValue("digest",quote.sha256());
            // Shared reservation lock serializes all cooperative writers.
            var locked = sql.query("""
                SELECT id FROM pos_sale_idempotency_keys
                WHERE id=:sale AND merchant_id=:merchant AND store_id=:store AND terminal_id=:terminal
                  AND created_by_user_id=:actor AND payload_sha256=:digest AND state='RESERVED'
                FOR UPDATE
                """,p,(rs,n)->rs.getObject("id",UUID.class));
            if (locked.size()!=1) throw conflict();
            var documents = sql.query("""
                SELECT q.canonical_document FROM pos_sale_quote_bindings b
                JOIN pos_sale_quotes q ON q.id=b.quote_id AND q.merchant_id=b.merchant_id
                    AND q.store_id=b.store_id AND q.terminal_id=b.terminal_id
                    AND q.actor_user_id=b.actor_user_id AND q.document_sha256=b.document_sha256
                WHERE b.sale_key_id=:sale AND b.quote_id=:quote AND b.merchant_id=:merchant
                  AND b.store_id=:store AND b.terminal_id=:terminal
                  AND b.actor_user_id=:actor AND b.document_sha256=:digest
                """,p,(rs,n)->rs.getBytes("canonical_document"));
            if (documents.size()!=1 || !MessageDigest.isEqual(documents.getFirst(),quote.canonicalBytes()))
                throw conflict();
            // Downstream lifecycle rows are allowed only after the immutable split funding seal.
            Integer lifecycleCount=sql.queryForObject("""
                SELECT count(*) FROM pos_sale_lifecycle_events
                WHERE merchant_id=:merchant AND sale_key_id=:sale
                """,p,Integer.class);
            var seals = sql.query("""
                SELECT tender_version,funded_minor FROM pos_sale_funding_seals
                WHERE merchant_id=:merchant AND store_id=:store AND terminal_id=:terminal
                  AND actor_user_id=:actor AND sale_key_id=:sale AND quote_id=:quote
                """,p,(rs,n)->new Seal(rs.getInt("tender_version"),rs.getLong("funded_minor"),true));
            if (lifecycleCount==null || seals.size()>1 || (lifecycleCount!=0 && seals.isEmpty()))
                throw conflict();
            List<Command> history=sql.query("""
                SELECT event_id,event_version,attempt_id,kind,method,amount_minor,evidence_id
                FROM pos_sale_tender_events WHERE merchant_id=:merchant AND store_id=:store
                  AND terminal_id=:terminal AND actor_user_id=:actor AND sale_key_id=:sale AND quote_id=:quote
                ORDER BY event_version LIMIT 61
                """,p,(rs,n)->new Command(rs.getObject("event_id",UUID.class),
                    rs.getInt("event_version")-1,rs.getObject("attempt_id",UUID.class),
                    Kind.valueOf(rs.getString("kind")),
                    rs.getString("method")==null?null:Method.valueOf(rs.getString("method")),
                    rs.getObject("amount_minor",Long.class),rs.getObject("evidence_id",UUID.class)));
            var funding=SplitTender.open(quote.policy().currency(),quote.calculated().total().grossMinor());
            int version=0;
            var lifecycleScope=new SaleLifecycleJournal.Scope(scope.merchantId(),scope.storeId(),scope.terminalId(),sale);
            for (var row:history) {
                if (row.expectedVersion()!=version++) throw conflict();
                funding=apply(funding,row);
            }
            if (history.stream().anyMatch(row->row.kind()==Kind.UNKNOWN))
                SaleLifecycleReconciliationIntent.requireExisting(sql,lifecycleScope);
            Integer cancelled=sql.queryForObject("""
                SELECT count(*) FROM pos_local_sale_cancellations
                WHERE merchant_id=:merchant AND sale_key_id=:sale
                """,p,Integer.class);
            if(cancelled==null || cancelled>1)throw conflict();
            if(cancelled==1 && (!seals.isEmpty() || lifecycleCount!=0 || funding.hasOutstanding() || funding.confirmedMinor()!=0))
                throw conflict();
            if(cancelled==1 && sealVersion!=null)throw conflict();
            if (!seals.isEmpty()) {
                var seal=seals.getFirst();
                if (!funding.fullyFunded() || seal.tenderVersion()!=version
                        || seal.fundedMinor()!=funding.confirmedMinor()) throw conflict();
                if (sealVersion!=null) {
                    if (sealVersion!=version) throw conflict();
                    return new Snapshot(version,funding,true);
                }
            } else if (sealVersion!=null) {
                if (sealVersion!=version || !funding.fullyFunded()) throw conflict();
                // No automatic clearance of an uncertain or manually opened case.
                Integer open=sql.queryForObject("""
                    SELECT count(*) FROM pos_sale_reconciliation_cases
                    WHERE merchant_id=:merchant AND sale_key_id=:sale AND status='OPEN'
                    """,p,Integer.class);
                if (open==null || open!=0) throw conflict();
                if (sql.update("""
                    INSERT INTO pos_sale_funding_seals
                        (merchant_id,store_id,terminal_id,actor_user_id,sale_key_id,quote_id,
                         tender_version,funded_minor,sealed_at)
                    VALUES (:merchant,:store,:terminal,:actor,:sale,:quote,:version,:funded,:at)
                    """,p.addValue("version",version).addValue("funded",funding.confirmedMinor())
                        .addValue("at",Timestamp.from(clock.instant())))!=1) throw conflict();
                return new Snapshot(version,funding,false);
            }
            if (command==null) return new Snapshot(version,funding,false);
            for (var row:history) {
                if (row.eventId().equals(command.eventId())) {
                    if (!row.equals(command)) throw conflict();
                    if (row.kind()==Kind.CONFIRMED) {
                        var recorded = sql.query("""
                            SELECT received_minor,change_minor FROM pos_sale_cash_confirmation_details
                            WHERE merchant_id=:merchant AND store_id=:store AND terminal_id=:terminal
                              AND actor_user_id=:actor AND sale_key_id=:sale AND quote_id=:quote
                              AND confirmation_event_id=:cashEvent
                            """,p.addValue("cashEvent",command.eventId()),
                            (rs,n)->new CashDetail(rs.getLong("received_minor"),rs.getLong("change_minor")));
                        if (cash==null ? !recorded.isEmpty()
                                : recorded.size()!=1 || !cash.equals(recorded.getFirst())) throw conflict();
                    }
                    return new Snapshot(version,funding,true);
                }
            }
            if (cancelled==1 || !seals.isEmpty() || command.expectedVersion()!=version) throw conflict();
            var at=clock.instant();
            // Conservative provisional policy: expiry blocks any new attempt, never recovery.
            if (command.kind()==Kind.START && !quote.matchesCurrentContext(scope,quote.draft(),at))
                throw conflict();
            if (cash!=null) {
                if (funding.attempts().isEmpty() || funding.attempts().getLast().method()!=Method.CASH
                        || (cash.changeMinor()>0 && cash.appliedMinor()!=funding.remainingMinor())) {
                    throw conflict();
                }
            }
            var next=apply(funding,command);
            int inserted=sql.update("""
                INSERT INTO pos_sale_tender_events
                    (merchant_id,store_id,terminal_id,actor_user_id,sale_key_id,quote_id,
                     event_version,event_id,attempt_id,kind,method,amount_minor,evidence_id,recorded_at)
                VALUES (:merchant,:store,:terminal,:actor,:sale,:quote,
                    :version,:event,:attempt,:kind,:method,:amount,:evidence,:at)
                """,p.addValue("version",version+1).addValue("event",command.eventId())
                    .addValue("attempt",command.attemptId()).addValue("kind",command.kind().name())
                    .addValue("method",command.method()==null?null:command.method().name())
                    .addValue("amount",command.amountMinor()).addValue("evidence",command.evidenceId())
                    .addValue("at",Timestamp.from(at)));
            if (inserted!=1) throw conflict();
            if (cash!=null && sql.update("""
                    INSERT INTO pos_sale_cash_confirmation_details
                        (merchant_id,store_id,terminal_id,actor_user_id,sale_key_id,quote_id,
                         attempt_id,confirmation_version,confirmation_event_id,received_minor,applied_minor,change_minor)
                    VALUES (:merchant,:store,:terminal,:actor,:sale,:quote,:attempt,:version,:event,
                        :received,:amount,:change)
                    """,p.addValue("received",cash.receivedMinor()).addValue("change",cash.changeMinor()))!=1) {
                throw conflict();
            }
            if (command.kind()==Kind.UNKNOWN)
                SaleLifecycleReconciliationIntent.ensure(sql,lifecycleScope,scope.actorId(),
                    Reason.PAYMENT_UNCERTAIN,Timestamp.from(at));
            return new Snapshot(version+1,next,false);
        }));
    }

    private static SplitTender apply(SplitTender state,Command c) {
        return switch(c.kind()) {
            case START -> state.start(c.attemptId(),c.method(),state.currency(),c.amountMinor());
            case UNKNOWN -> state.uncertain(c.attemptId());
            case CONFIRMED -> state.verify(c.attemptId(),Outcome.CONFIRMED,state.currency(),c.amountMinor(),c.evidenceId());
            case DECLINED -> state.verify(c.attemptId(),Outcome.DECLINED,state.currency(),c.amountMinor(),c.evidenceId());
        };
    }
    private static IllegalStateException conflict() {
        return new IllegalStateException("Tender journal scope, version or transition conflict");
    }
}
