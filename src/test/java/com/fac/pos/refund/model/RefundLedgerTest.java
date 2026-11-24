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

class RefundLedgerTest {
    private final CurrencyUnit unit=new CurrencyUnit("TRY",2);
    private final UUID cash=UUID.randomUUID(),card=UUID.randomUUID(),cashProof=UUID.randomUUID();
    private final Instant now=Instant.parse("2026-11-24T10:00:00Z");
    private final CanonicalSaleQuote quote=assemble(UUID.randomUUID(),
        new Scope(UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID()),
        new DraftRef(UUID.randomUUID(),1),now,now.plusSeconds(60),
        new Policy(unit,TaxTreatment.INCLUDED,TaxRounding.HALF_UP),
        List.of(new PricedLine("001","A",10000,1,2000,UUID.randomUUID(),now.plusSeconds(60))));
    private final SplitTender paid=SplitTender.open(unit,10000)
        .start(cash,SplitTender.Method.CASH,unit,3000)
        .verify(cash,SplitTender.Outcome.CONFIRMED,unit,3000,cashProof)
        .start(card,SplitTender.Method.CARD,unit,7000)
        .verify(card,SplitTender.Outcome.CONFIRMED,unit,7000,UUID.randomUUID());
    private final SaleLifecycle complete=SaleLifecycle.fundedFromSplitTender()
        .advance(START_RECORDING).advance(VERIFIED_RECORDED).advance(START_RECEIPT)
        .advance(VERIFIED_RECEIPT_ISSUED).advance(START_SYNC).advance(VERIFIED_SYNCED);
    private RefundLedger ledger() {
        return RefundLedger.open(UUID.randomUUID(),quote,paid,complete,false);
    }

    @Test void partialRefundsAreBoundToOriginalTenderAndNeverExceedPaid() {
        var initial=ledger();
        UUID id=UUID.randomUUID();
        var partial=initial.start(id,card,unit,2000)
            .verify(id,RefundLedger.Outcome.CONFIRMED,unit,2000,UUID.randomUUID());
        assertEquals(5000,partial.unallocatedMinor(card));
        assertEquals(3000,partial.unallocatedMinor(cash));
        assertEquals(8000,partial.unallocatedMinor());
        assertEquals(2000,partial.confirmedRefundMinor());
        assertThrows(IllegalStateException.class,()->partial.start(UUID.randomUUID(),card,unit,5001));
        assertThrows(IllegalStateException.class,()->partial.start(UUID.randomUUID(),cash,unit,3001));
        assertThrows(IllegalStateException.class,()->partial.start(id,card,unit,1));
        assertThrows(IllegalStateException.class,()->partial.start(UUID.randomUUID(),UUID.randomUUID(),unit,1));
        assertEquals(10000,initial.unallocatedMinor());
        assertThrows(UnsupportedOperationException.class,()->partial.attempts().clear());
        UUID b=UUID.randomUUID(),c=UUID.randomUUID();
        var full=partial.start(b,card,unit,5000)
            .verify(b,RefundLedger.Outcome.CONFIRMED,unit,5000,UUID.randomUUID())
            .start(c,cash,unit,3000).verify(c,RefundLedger.Outcome.CONFIRMED,unit,3000,UUID.randomUUID());
        assertEquals(10000,full.confirmedRefundMinor());
        assertEquals(0,full.unallocatedMinor());
        assertThrows(IllegalStateException.class,()->full.start(UUID.randomUUID(),card,unit,1));
    }

    @Test void unknownHoldsCapacityAndBlocksAllFurtherRefundsUntilExactEvidence() {
        UUID id=UUID.randomUUID();
        var unknown=ledger().start(id,card,unit,4000).uncertain(id);
        assertTrue(unknown.hasOutstanding());
        assertTrue(unknown.reconciliationRequired());
        assertEquals(0,unknown.confirmedRefundMinor());
        assertEquals(3000,unknown.unallocatedMinor(card));
        assertThrows(IllegalStateException.class,()->unknown.start(UUID.randomUUID(),cash,unit,1));
        assertThrows(IllegalStateException.class,()->unknown.verify(id,RefundLedger.Outcome.CONFIRMED,unit,3999,UUID.randomUUID()));
        assertThrows(IllegalStateException.class,()->unknown.verify(id,RefundLedger.Outcome.DECLINED,unit,1,UUID.randomUUID()));
        assertThrows(IllegalStateException.class,()->unknown.verify(id,RefundLedger.Outcome.CONFIRMED,unit,4000,cashProof));
        assertThrows(IllegalStateException.class,()->unknown.verify(id,RefundLedger.Outcome.CONFIRMED,new CurrencyUnit("USD",2),4000,UUID.randomUUID()));
        var declined=unknown.verify(id,RefundLedger.Outcome.DECLINED,unit,0,UUID.randomUUID());
        assertFalse(declined.hasOutstanding());
        assertEquals(7000,declined.unallocatedMinor(card));
        assertThrows(IllegalStateException.class,()->declined.start(id,card,unit,1));
    }

    @Test void rejectsIncompleteOpenCaseWrongUnitOrZeroAmount() {
        assertThrows(IllegalStateException.class,()->RefundLedger.open(UUID.randomUUID(),quote,paid,complete,true));
        assertThrows(IllegalStateException.class,()->RefundLedger.open(UUID.randomUUID(),quote,paid,SaleLifecycle.initial(),false));
        assertThrows(IllegalStateException.class,()->RefundLedger.open(UUID.randomUUID(),quote,SplitTender.open(unit,10000),complete,false));
        var l=ledger();
        assertThrows(IllegalStateException.class,()->l.start(UUID.randomUUID(),cash,unit,0));
        assertThrows(IllegalStateException.class,()->l.start(UUID.randomUUID(),cash,new CurrencyUnit("TRY",3),1));
        assertThrows(IllegalStateException.class,()->l.start(cash,cash,unit,1));
        UUID a=UUID.randomUUID(),b=UUID.randomUUID(),proof=UUID.randomUUID();
        var next=l.start(a,cash,unit,1).verify(a,RefundLedger.Outcome.CONFIRMED,unit,1,proof)
            .start(b,cash,unit,1);
        assertThrows(IllegalStateException.class,()->next.verify(b,RefundLedger.Outcome.CONFIRMED,unit,1,proof));
    }

    @Test void boundsAttemptHistoryEvenWhenAllDeclined() {
        var l=ledger();
        for(int i=0;i<100;i++) {
            UUID id=UUID.randomUUID();
            l=l.start(id,cash,unit,1).verify(id,RefundLedger.Outcome.DECLINED,unit,0,UUID.randomUUID());
        }
        var capped=l;
        assertEquals(10000,capped.unallocatedMinor());
        assertThrows(IllegalStateException.class,()->capped.start(UUID.randomUUID(),cash,unit,1));
    }
}
