package com.fac.pos.refund.model;

import static com.fac.pos.pricing.model.CanonicalSaleQuote.*;
import static com.fac.pos.pricing.model.QuoteAmountCalculator.*;
import static com.fac.pos.sales.model.SaleLifecycle.Event.*;
import static org.junit.jupiter.api.Assertions.*;
import com.fac.pos.pricing.model.CanonicalSaleQuote;
import com.fac.pos.sales.model.SaleLifecycle;
import com.fac.pos.sales.model.SplitTender;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ItemRefundLedgerTest {
    private final CurrencyUnit unit=new CurrencyUnit("TRY",2);
    private final Instant now=Instant.parse("2026-11-24T10:00:00Z");
    private final UUID tender=UUID.randomUUID();
    private final SaleLifecycle complete=SaleLifecycle.fundedFromSplitTender()
        .advance(START_RECORDING).advance(VERIFIED_RECORDED).advance(START_RECEIPT)
        .advance(VERIFIED_RECEIPT_ISSUED).advance(START_SYNC).advance(VERIFIED_SYNCED);
    private CanonicalSaleQuote quote(TaxTreatment treatment) {
        return assemble(UUID.randomUUID(),new Scope(UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID()),
            new DraftRef(UUID.randomUUID(),1),now,now.plusSeconds(60),
            new Policy(unit,treatment,TaxRounding.HALF_UP),
            List.of(new PricedLine("001","A",1,3,2000,UUID.randomUUID(),now.plusSeconds(60)),
                new PricedLine("001","A",100,2,0,UUID.randomUUID(),now.plusSeconds(60))));
    }
    private ItemRefundLedger open(CanonicalSaleQuote quote) {
        long gross=quote.calculated().total().grossMinor();
        var paid=SplitTender.open(unit,gross).start(tender,SplitTender.Method.CARD,unit,gross)
            .verify(tender,SplitTender.Outcome.CONFIRMED,unit,gross,UUID.randomUUID());
        return ItemRefundLedger.open(UUID.randomUUID(),quote,paid,complete,false);
    }
    private ItemRefundLedger.Selection select(int line,int qty) {
        return new ItemRefundLedger.Selection(line,qty);
    }
    private ItemRefundLedger confirm(ItemRefundLedger l,ItemRefundLedger.Selection... selections) {
        UUID id=UUID.randomUUID();
        var next=l.start(id,tender,unit,List.of(selections));
        long gross=next.itemAttempts().getLast().total().grossMinor();
        return next.verify(id,RefundLedger.Outcome.CONFIRMED,unit,gross,UUID.randomUUID());
    }

    @Test void fullRefundConservesOriginalTaxNetAndGrossAcrossPartitions() {
        for(var treatment:TaxTreatment.values()) {
            var q=quote(treatment);
            var l=open(q);
            var one=confirm(l,select(0,1));
            assertEquals(0,one.confirmedAmounts().taxMinor());
            var two=confirm(one,select(0,1));
            assertEquals(0,two.confirmedAmounts().taxMinor());
            var all=confirm(two,select(1,2),select(0,1));
            assertEquals(q.calculated().total(),all.confirmedAmounts());
            assertEquals(q.calculated().total().grossMinor(),all.monetary().confirmedRefundMinor());
            assertEquals(0,all.remainingQuantity(0));
            assertEquals(0,all.remainingQuantity(1));
            assertEquals(0,all.monetary().unallocatedMinor());
            assertEquals(all.confirmedAmounts(),confirm(l,select(0,3),select(1,2)).confirmedAmounts());
            assertThrows(IllegalStateException.class,()->all.start(UUID.randomUUID(),tender,unit,List.of(select(0,1))));
        }
    }

    @Test void outstandingAndUnknownHoldQuantityUntilVerifiedZeroDecline() {
        var l=open(quote(TaxTreatment.INCLUDED));
        UUID id=UUID.randomUUID();
        var pending=l.start(id,tender,unit,List.of(select(0,2)));
        assertEquals(1,pending.remainingQuantity(0));
        assertEquals(0,pending.confirmedAmounts().grossMinor());
        var unknown=pending.uncertain(id);
        assertEquals(1,unknown.remainingQuantity(0));
        assertThrows(IllegalStateException.class,()->unknown.start(UUID.randomUUID(),tender,unit,List.of(select(1,1))));
        assertThrows(IllegalStateException.class,()->unknown.verify(id,RefundLedger.Outcome.CONFIRMED,unit,1,UUID.randomUUID()));
        var declined=unknown.verify(id,RefundLedger.Outcome.DECLINED,unit,0,UUID.randomUUID());
        assertEquals(3,declined.remainingQuantity(0));
        assertEquals(0,declined.confirmedAmounts().grossMinor());
        assertEquals(1,confirm(declined,select(0,3)).confirmedAmounts().taxMinor());
    }

    @Test void duplicateLineAndQuantityAndOriginalTenderCapsAreEnforced() {
        var q=quote(TaxTreatment.INCLUDED);
        var l=open(q);
        assertThrows(IllegalStateException.class,()->l.start(UUID.randomUUID(),tender,unit,List.of(select(0,1),select(0,1))));
        assertThrows(IllegalStateException.class,()->l.start(UUID.randomUUID(),tender,unit,List.of(select(0,4))));
        assertThrows(IllegalStateException.class,()->l.start(UUID.randomUUID(),tender,unit,List.of(select(2,1))));
        assertThrows(IllegalStateException.class,()->l.start(UUID.randomUUID(),tender,new CurrencyUnit("USD",2),List.of(select(0,1))));
        var paid=SplitTender.open(unit,203).start(tender,SplitTender.Method.CASH,unit,50)
            .verify(tender,SplitTender.Outcome.CONFIRMED,unit,50,UUID.randomUUID());
        var card=UUID.randomUUID();
        paid=paid.start(card,SplitTender.Method.CARD,unit,153)
            .verify(card,SplitTender.Outcome.CONFIRMED,unit,153,UUID.randomUUID());
        var split=ItemRefundLedger.open(UUID.randomUUID(),q,paid,complete,false);
        assertThrows(IllegalStateException.class,()->split.start(UUID.randomUUID(),tender,unit,List.of(select(1,1))));
        assertEquals(3,l.remainingQuantity(0));
        assertEquals(2,l.remainingQuantity(1));
    }
}
