package com.fac.pos.sales.service;

import com.fac.pos.pricing.model.CanonicalSaleQuote;
import com.fac.pos.pricing.model.QuoteAmountCalculator.Amounts;
import com.fac.pos.refund.model.ItemRefundLedger;
import com.fac.pos.refund.model.RefundLedger;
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

/** Dormant preparation of fiscal correction and stock inspection obligations.
 * A confirmed refund does not prove physical receipt or fiscal correction.
 * No external call, stock change, dispatch permission or authorization.
 */
final class RefundFollowupIntent {
    record Prepared(UUID intentId,Amounts correction,List<ItemRefundLedger.Allocation> inspections,
            boolean duplicate) {
        Prepared {inspections=List.copyOf(inspections);}
    }
    private record Stored(UUID intentId,UUID actor,int start,int confirmed,Amounts amounts) {}
    private record EventVersion(int version,String kind,long amount) {}
    private final NamedParameterJdbcTemplate sql;
    private final RefundJournal journal;
    private final TransactionTemplate tx;
    private final Clock clock;

    RefundFollowupIntent(NamedParameterJdbcTemplate sql,PlatformTransactionManager manager,Clock clock) {
        this.sql=Objects.requireNonNull(sql);this.clock=Objects.requireNonNull(clock);
        journal=new RefundJournal(sql,manager,clock);
        tx=new TransactionTemplate(Objects.requireNonNull(manager));
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    Prepared prepare(CanonicalSaleQuote quote,UUID sale,UUID refund,UUID intent,UUID actor) {
        Objects.requireNonNull(quote);Objects.requireNonNull(sale);Objects.requireNonNull(refund);
        Objects.requireNonNull(intent);Objects.requireNonNull(actor);
        return Objects.requireNonNull(tx.execute(status->{
            // Replay and validate full refund history under the shared reservation lock.
            var snapshot=journal.read(quote,sale);
            var items=snapshot.itemLedger();
            if(items==null)throw conflict();
            var monetary=items.monetary().attempts().stream().filter(a->a.id().equals(refund))
                .findFirst().orElseThrow(RefundFollowupIntent::conflict);
            if(monetary.outcome()!=RefundLedger.Outcome.CONFIRMED)throw conflict();
            var item=items.itemAttempts().stream().filter(a->a.refundId().equals(refund))
                .findFirst().orElseThrow(RefundFollowupIntent::conflict);
            if(item.total().grossMinor()!=monetary.amountMinor())throw conflict();
            var p=new MapSqlParameterSource().addValue("merchant",quote.scope().merchantId())
                .addValue("sale",sale).addValue("refund",refund).addValue("intent",intent).addValue("actor",actor);
            var events=sql.query("""
                SELECT event_version,kind,amount_minor FROM pos_refund_events
                WHERE merchant_id=:merchant AND sale_key_id=:sale AND refund_id=:refund
                  AND allocation_mode='ITEM' AND kind IN ('START','CONFIRMED')
                ORDER BY event_version
                """,p,(rs,n)->new EventVersion(rs.getInt("event_version"),rs.getString("kind"),rs.getLong("amount_minor")));
            if(events.size()!=2 || !events.getFirst().kind().equals("START") ||
                    !events.getLast().kind().equals("CONFIRMED") ||
                    events.getFirst().amount()!=monetary.amountMinor() ||
                    events.getLast().amount()!=monetary.amountMinor())throw conflict();
            int start=events.getFirst().version(),confirmed=events.getLast().version();
            var stored=sql.query("""
                SELECT intent_id,actor_user_id,start_version,confirmed_version,net_minor,tax_minor,gross_minor
                FROM pos_refund_followup_intents
                WHERE merchant_id=:merchant AND sale_key_id=:sale AND refund_id=:refund
                """,p,(rs,n)->new Stored(rs.getObject("intent_id",UUID.class),
                    rs.getObject("actor_user_id",UUID.class),rs.getInt("start_version"),
                    rs.getInt("confirmed_version"),new Amounts(rs.getLong("net_minor"),
                    rs.getLong("tax_minor"),rs.getLong("gross_minor"))));
            var expected=new Stored(intent,actor,start,confirmed,item.total());
            if(!stored.isEmpty()) {
                if(stored.size()!=1 || !stored.getFirst().equals(expected))throw conflict();
                requireInspections(p,item);
                return new Prepared(intent,item.total(),item.allocations(),true);
            }
            if(sql.update("""
                INSERT INTO pos_refund_followup_intents
                    (merchant_id,sale_key_id,refund_id,start_version,confirmed_version,intent_id,
                     actor_user_id,net_minor,tax_minor,gross_minor,created_at)
                VALUES (:merchant,:sale,:refund,:start,:confirmed,:intent,:actor,:net,:tax,:gross,:at)
                """,p.addValue("start",start).addValue("confirmed",confirmed)
                    .addValue("net",item.total().netMinor()).addValue("tax",item.total().taxMinor())
                    .addValue("gross",item.total().grossMinor()).addValue("at",Timestamp.from(clock.instant())))!=1)
                throw conflict();
            for(var line:item.allocations()) {
                if(sql.update("""
                    INSERT INTO pos_refund_stock_inspection_intents
                        (merchant_id,sale_key_id,refund_id,start_version,line_index)
                    VALUES (:merchant,:sale,:refund,:start,:line)
                    """,p.addValue("line",line.lineIndex()))!=1)throw conflict();
            }
            requireInspections(p,item);
            return new Prepared(intent,item.total(),item.allocations(),false);
        }));
    }

    private void requireInspections(MapSqlParameterSource p,ItemRefundLedger.ItemAttempt item) {
        var lines=sql.query("""
            SELECT line_index FROM pos_refund_stock_inspection_intents
            WHERE merchant_id=:merchant AND sale_key_id=:sale AND refund_id=:refund ORDER BY line_index
            """,p,(rs,n)->rs.getInt("line_index"));
        if(!lines.equals(item.allocations().stream().map(ItemRefundLedger.Allocation::lineIndex).toList()))
            throw conflict();
    }
    private static IllegalStateException conflict(){return new IllegalStateException("Refund followup intent conflict");}
}
