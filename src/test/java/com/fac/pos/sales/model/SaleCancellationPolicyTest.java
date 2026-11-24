package com.fac.pos.sales.model;

import static org.junit.jupiter.api.Assertions.*;
import static com.fac.pos.sales.model.SaleCancellationPolicy.Decision.*;
import static com.fac.pos.sales.model.SaleLifecycle.Event.*;
import com.fac.pos.pricing.model.QuoteAmountCalculator.CurrencyUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SaleCancellationPolicyTest {
    private final CurrencyUnit unit=new CurrencyUnit("TRY",2);
    private final SplitTender empty=SplitTender.open(unit,1000);
    private final SaleLifecycle initial=SaleLifecycle.initial();
    private SplitTender paid(SplitTender.Method method,long amount) {
        var id=UUID.randomUUID();
        return empty.start(id,method,unit,amount)
            .verify(id,SplitTender.Outcome.CONFIRMED,unit,amount,UUID.randomUUID());
    }
    @Test void localCancelOnlyWithNoMovementOrOutstanding() {
        assertEquals(LOCAL_CANCEL,SaleCancellationPolicy.assess(empty,initial,false,false,false));
        var id=UUID.randomUUID();
        var pending=empty.start(id,SplitTender.Method.CARD,unit,1000);
        assertEquals(RECONCILIATION_REQUIRED,SaleCancellationPolicy.assess(pending,initial,false,false,false));
        assertEquals(RECONCILIATION_REQUIRED,SaleCancellationPolicy.assess(pending.uncertain(id),initial,false,false,false));
        var declined=pending.verify(id,SplitTender.Outcome.DECLINED,unit,0,UUID.randomUUID());
        assertEquals(LOCAL_CANCEL,SaleCancellationPolicy.assess(declined,initial,false,false,false));
        assertEquals(RECONCILIATION_REQUIRED,SaleCancellationPolicy.assess(empty,initial,false,true,false));
        assertEquals(RECONCILIATION_REQUIRED,SaleCancellationPolicy.assess(empty,initial,false,false,true));
    }
    @Test void cardCandidateNeverMeansAutomaticVoid() {
        var card=paid(SplitTender.Method.CARD,1000);
        assertEquals(VOID_REVIEW_REQUIRED,SaleCancellationPolicy.assess(card,initial,false,false,false));
        assertEquals(RECONCILIATION_REQUIRED,SaleCancellationPolicy.assess(paid(SplitTender.Method.CARD,500),initial,false,false,false));
        assertEquals(RECONCILIATION_REQUIRED,SaleCancellationPolicy.assess(paid(SplitTender.Method.CASH,1000),initial,false,false,false));
        assertEquals(RECONCILIATION_REQUIRED,SaleCancellationPolicy.assess(card,SaleLifecycle.fundedFromSplitTender(),true,false,false));
        var complete=SaleLifecycle.fundedFromSplitTender().advance(START_RECORDING).advance(VERIFIED_RECORDED)
            .advance(START_RECEIPT).advance(VERIFIED_RECEIPT_ISSUED).advance(START_SYNC).advance(VERIFIED_SYNCED);
        assertEquals(REFUND_REVIEW_REQUIRED,SaleCancellationPolicy.assess(card,complete,true,false,false));
        assertEquals(RECONCILIATION_REQUIRED,SaleCancellationPolicy.assess(card,complete,true,true,false));
    }
}
