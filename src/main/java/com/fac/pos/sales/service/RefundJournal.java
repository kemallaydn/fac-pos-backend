package com.fac.pos.sales.service;

import com.fac.pos.pricing.model.CanonicalSaleQuote;
import com.fac.pos.refund.model.RefundLedger;
import com.fac.pos.refund.model.ItemRefundLedger;
import com.fac.pos.pricing.model.QuoteAmountCalculator.Amounts;
import java.util.Comparator;
import java.util.List;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Dormant internal journal. Not a bean, refund permission or provider dispatch. */
final class RefundJournal {
    enum Kind { START, UNKNOWN, CONFIRMED, DECLINED }
    record Command(UUID eventId,int expectedVersion,UUID actor,UUID refundId,UUID originalTenderId,
            Kind kind,Long amountMinor,UUID evidenceId) {
        Command {
            Objects.requireNonNull(eventId);Objects.requireNonNull(actor);
            Objects.requireNonNull(refundId);Objects.requireNonNull(originalTenderId);Objects.requireNonNull(kind);
            boolean valid=switch(kind) {
                case START -> amountMinor!=null && amountMinor>0 && evidenceId==null;
                case UNKNOWN -> amountMinor==null && evidenceId==null;
                case CONFIRMED -> amountMinor!=null && amountMinor>0 && evidenceId!=null;
                case DECLINED -> amountMinor!=null && amountMinor==0 && evidenceId!=null;
            };
            if(!valid || expectedVersion<0 || expectedVersion>=300)throw conflict();
        }
    }
    record ItemStart(UUID eventId,int expectedVersion,UUID actor,UUID refundId,UUID originalTenderId,
            List<ItemRefundLedger.Selection> selections) {
        ItemStart {
            Objects.requireNonNull(eventId);Objects.requireNonNull(actor);
            Objects.requireNonNull(refundId);Objects.requireNonNull(originalTenderId);
            if(expectedVersion<0 || expectedVersion>=300 || selections==null ||
                    selections.isEmpty() || selections.size()>500)throw conflict();
            selections=List.copyOf(selections).stream()
                .sorted(Comparator.comparingInt(ItemRefundLedger.Selection::lineIndex)).toList();
            if(selections.stream().map(ItemRefundLedger.Selection::lineIndex).distinct().count()!=selections.size())
                throw conflict();
        }
        Command command(long amount) {
            return new Command(eventId,expectedVersion,actor,refundId,originalTenderId,Kind.START,amount,null);
        }
    }
    record Snapshot(int version,RefundLedger ledger,boolean reviewRequired,boolean duplicate,
            ItemRefundLedger itemLedger) {}
    private record Row(Command command,int originalVersion,String mode) {}
    private final NamedParameterJdbcTemplate sql;
    private final TransactionTemplate tx;
    private final SplitTenderJournal tender;
    private final SaleLifecycleJournal lifecycle;
    private final Clock clock;

    RefundJournal(NamedParameterJdbcTemplate sql,PlatformTransactionManager manager,Clock clock) {
        this.sql=Objects.requireNonNull(sql);this.clock=Objects.requireNonNull(clock);
        tx=new TransactionTemplate(Objects.requireNonNull(manager));
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        tender=new SplitTenderJournal(sql,manager,clock);
        lifecycle=new SaleLifecycleJournal(sql,manager,clock);
    }
    Snapshot read(CanonicalSaleQuote quote,UUID sale) {return process(quote,sale,null,null);}
    Snapshot append(CanonicalSaleQuote quote,UUID sale,Command command) {
        return process(quote,sale,Objects.requireNonNull(command),null);
    }
    Snapshot startItems(CanonicalSaleQuote quote,UUID sale,ItemStart command) {
        return process(quote,sale,null,Objects.requireNonNull(command));
    }
    private Snapshot process(CanonicalSaleQuote quote,UUID sale,Command input,ItemStart itemStart) {
        Objects.requireNonNull(quote);Objects.requireNonNull(sale);
        return Objects.requireNonNull(tx.execute(status->{
            var q=quote.scope();
            // Existing tender reader acquires the shared reservation lock and
            // verifies quote bytes/binding. Nested REQUIRED transactions join ours.
            var funding=tender.read(quote,sale).funding();
            var state=lifecycle.read(new SaleLifecycleJournal.Scope(
                q.merchantId(),q.storeId(),q.terminalId(),sale)).state();
            var ledger=RefundLedger.open(sale,quote,funding,state,false);
            var p=new MapSqlParameterSource().addValue("merchant",q.merchantId())
                .addValue("store",q.storeId()).addValue("terminal",q.terminalId())
                .addValue("originalActor",q.actorId()).addValue("sale",sale).addValue("quote",quote.quoteId());
            var rows=sql.query("""
                SELECT event_version,event_id,actor_user_id,refund_id,original_tender_id,
                    original_tender_version,kind,amount_minor,evidence_id,allocation_mode
                FROM pos_refund_events
                WHERE merchant_id=:merchant AND store_id=:store AND terminal_id=:terminal
                  AND original_actor_id=:originalActor AND sale_key_id=:sale AND quote_id=:quote
                ORDER BY event_version LIMIT 301
                """,p,(rs,n)->new Row(new Command(rs.getObject("event_id",UUID.class),
                    rs.getInt("event_version")-1,rs.getObject("actor_user_id",UUID.class),
                    rs.getObject("refund_id",UUID.class),rs.getObject("original_tender_id",UUID.class),
                    Kind.valueOf(rs.getString("kind")),rs.getObject("amount_minor",Long.class),
                    rs.getObject("evidence_id",UUID.class)),rs.getInt("original_tender_version"),rs.getString("allocation_mode")));
            String mode=rows.isEmpty()?(itemStart==null?"MONEY":"ITEM"):rows.getFirst().mode();
            if(!mode.equals("MONEY") && !mode.equals("ITEM"))throw conflict();
            ItemRefundLedger itemLedger=mode.equals("ITEM")
                ?ItemRefundLedger.open(sale,quote,funding,state,false):null;
            int version=0;
            boolean review=false;
            for(var row:rows) {
                var c=row.command();
                if(c.expectedVersion()!=version++ || (review && c.kind()==Kind.START))throw conflict();
                if(row.originalVersion()!=originalVersion(p,c.originalTenderId()))throw conflict();
                if(!mode.equals(row.mode()))throw conflict();
                if(itemLedger==null) {
                    ledger=apply(ledger,c);
                } else if(c.kind()==Kind.START) {
                    var allocations=allocations(p,version,c.refundId());
                    itemLedger=itemLedger.start(c.refundId(),c.originalTenderId(),ledger.currency(),
                        selections(allocations));
                    var attempt=itemLedger.itemAttempts().getLast();
                    if(!attempt.allocations().equals(allocations) ||
                            attempt.total().grossMinor()!=c.amountMinor())throw conflict();
                    ledger=itemLedger.monetary();
                } else {
                    itemLedger=applyItems(itemLedger,c);
                    ledger=itemLedger.monetary();
                }
                if(c.kind()==Kind.UNKNOWN) {
                    requireReview(p,c.refundId(),version);
                    review=true;
                }
            }
            if(input==null && itemStart==null)return new Snapshot(version,ledger,review,false,itemLedger);
            if(itemStart!=null && itemLedger==null)throw conflict();
            UUID eventId=itemStart==null?input.eventId():itemStart.eventId();
            for(var row:rows) {
                if(row.command().eventId().equals(eventId)) {
                    var old=row.command();
                    if(itemStart!=null) {
                        if(old.kind()!=Kind.START || !old.equals(itemStart.command(old.amountMinor())) ||
                                !itemStart.selections().equals(selections(allocations(p,old.expectedVersion()+1,old.refundId()))))
                            throw conflict();
                    } else if(!old.equals(input) || (itemLedger!=null && input.kind()==Kind.START)) {
                        throw conflict();
                    }
                    return new Snapshot(version,ledger,review,true,itemLedger);
                }
            }
            if((itemStart==null?input.expectedVersion():itemStart.expectedVersion())!=version)throw conflict();
            if(itemLedger!=null && itemStart==null && input.kind()==Kind.START)throw conflict();
            ItemRefundLedger nextItems=itemLedger;
            Command command=input;
            if(itemStart!=null) {
                nextItems=itemLedger.start(itemStart.refundId(),itemStart.originalTenderId(),ledger.currency(),
                    itemStart.selections());
                command=itemStart.command(nextItems.itemAttempts().getLast().total().grossMinor());
            }
            if(command.kind()==Kind.START) {
                Integer open=sql.queryForObject("""
                    SELECT count(*) FROM pos_sale_reconciliation_cases
                    WHERE merchant_id=:merchant AND sale_key_id=:sale AND status='OPEN'
                    """,p,Integer.class);
                if(review || open==null || open!=0)throw conflict();
            }
            int originalVersion=originalVersion(p,command.originalTenderId());
            if(itemLedger!=null && itemStart==null)nextItems=applyItems(itemLedger,command);
            var next=nextItems==null?apply(ledger,command):nextItems.monetary();
            var at=Timestamp.from(clock.instant());
            p.addValue("version",version+1).addValue("event",command.eventId())
                .addValue("actor",command.actor()).addValue("refund",command.refundId())
                .addValue("originalTender",command.originalTenderId()).addValue("originalVersion",originalVersion)
                .addValue("kind",command.kind().name()).addValue("amount",command.amountMinor())
                .addValue("evidence",command.evidenceId()).addValue("at",at).addValue("mode",mode);
            if(sql.update("""
                INSERT INTO pos_refund_events
                    (merchant_id,store_id,terminal_id,original_actor_id,actor_user_id,sale_key_id,quote_id,
                     event_version,event_id,refund_id,original_tender_id,original_tender_version,kind,
                     amount_minor,evidence_id,recorded_at,allocation_mode)
                VALUES (:merchant,:store,:terminal,:originalActor,:actor,:sale,:quote,:version,:event,
                    :refund,:originalTender,:originalVersion,:kind,:amount,:evidence,:at,:mode)
                """,p)!=1)throw conflict();
            if(itemStart!=null) {
                for(var a:nextItems.itemAttempts().getLast().allocations()) {
                    if(sql.update("""
                        INSERT INTO pos_refund_item_allocations
                          (merchant_id,sale_key_id,event_version,refund_id,line_index,quantity,net_minor,tax_minor,gross_minor)
                        VALUES (:merchant,:sale,:version,:refund,:line,:quantity,:net,:tax,:gross)
                        """,p.addValue("line",a.lineIndex()).addValue("quantity",a.quantity())
                            .addValue("net",a.amounts().netMinor()).addValue("tax",a.amounts().taxMinor())
                            .addValue("gross",a.amounts().grossMinor()))!=1)throw conflict();
                }
            }
            if(command.kind()==Kind.UNKNOWN) {
                if(sql.update("""
                    INSERT INTO pos_refund_review_intents
                        (merchant_id,sale_key_id,refund_id,event_version,opened_at)
                    VALUES (:merchant,:sale,:refund,:version,:at)
                    """,p)!=1)throw conflict();
                review=true;
            }
            return new Snapshot(version+1,next,review,false,nextItems);
        }));
    }
    private List<ItemRefundLedger.Allocation> allocations(MapSqlParameterSource p,int version,UUID refund) {
        return sql.query("""
            SELECT line_index,quantity,net_minor,tax_minor,gross_minor FROM pos_refund_item_allocations
            WHERE merchant_id=:merchant AND sale_key_id=:sale AND event_version=:allocationVersion AND refund_id=:allocationRefund
            ORDER BY line_index LIMIT 501
            """,p.addValue("allocationVersion",version).addValue("allocationRefund",refund),
            (rs,n)->new ItemRefundLedger.Allocation(rs.getInt("line_index"),rs.getInt("quantity"),
                new Amounts(rs.getLong("net_minor"),rs.getLong("tax_minor"),rs.getLong("gross_minor"))));
    }
    private static List<ItemRefundLedger.Selection> selections(List<ItemRefundLedger.Allocation> rows) {
        return rows.stream().map(a->new ItemRefundLedger.Selection(a.lineIndex(),a.quantity())).toList();
    }
    private static ItemRefundLedger applyItems(ItemRefundLedger ledger,Command c) {
        var attempts=ledger.monetary().attempts();
        if(attempts.isEmpty() || !attempts.getLast().originalTenderId().equals(c.originalTenderId()))throw conflict();
        return switch(c.kind()) {
            case START -> throw conflict();
            case UNKNOWN -> ledger.uncertain(c.refundId());
            case CONFIRMED -> ledger.verify(c.refundId(),RefundLedger.Outcome.CONFIRMED,
                ledger.monetary().currency(),c.amountMinor(),c.evidenceId());
            case DECLINED -> ledger.verify(c.refundId(),RefundLedger.Outcome.DECLINED,
                ledger.monetary().currency(),c.amountMinor(),c.evidenceId());
        };
    }
    private int originalVersion(MapSqlParameterSource p,UUID id) {
        var rows=sql.query("""
            SELECT event_version FROM pos_sale_tender_events
            WHERE merchant_id=:merchant AND sale_key_id=:sale AND attempt_id=:originalTender AND kind='CONFIRMED'
            """,p.addValue("originalTender",id),(rs,n)->rs.getInt("event_version"));
        if(rows.size()!=1)throw conflict();
        return rows.getFirst();
    }
    private void requireReview(MapSqlParameterSource p,UUID id,int version) {
        Integer count=sql.queryForObject("""
            SELECT count(*) FROM pos_refund_review_intents
            WHERE merchant_id=:merchant AND sale_key_id=:sale AND refund_id=:refund AND event_version=:version
            """,p.addValue("refund",id).addValue("version",version),Integer.class);
        if(count==null || count!=1)throw conflict();
    }
    private static RefundLedger apply(RefundLedger ledger,Command c) {
        if(c.kind()!=Kind.START && (ledger.attempts().isEmpty() ||
                !ledger.attempts().getLast().originalTenderId().equals(c.originalTenderId())))throw conflict();
        return switch(c.kind()) {
            case START -> ledger.start(c.refundId(),c.originalTenderId(),ledger.currency(),c.amountMinor());
            case UNKNOWN -> ledger.uncertain(c.refundId());
            case CONFIRMED -> ledger.verify(c.refundId(),RefundLedger.Outcome.CONFIRMED,
                ledger.currency(),c.amountMinor(),c.evidenceId());
            case DECLINED -> ledger.verify(c.refundId(),RefundLedger.Outcome.DECLINED,
                ledger.currency(),c.amountMinor(),c.evidenceId());
        };
    }
    private static IllegalStateException conflict(){return new IllegalStateException("Refund journal conflict");}
}
