package com.fac.pos.reporting.model;

import static com.fac.pos.pricing.model.CanonicalSaleQuote.*;
import static com.fac.pos.pricing.model.QuoteAmountCalculator.*;
import static com.fac.pos.sales.model.SplitTender.Method.*;
import static com.fac.pos.sales.model.SplitTender.Outcome.CONFIRMED;
import static com.fac.pos.sales.model.SaleLifecycle.Event.*;
import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.pricing.model.CanonicalSaleQuote;
import com.fac.pos.sales.model.SaleLifecycle;
import com.fac.pos.sales.model.SplitTender;
import java.time.*;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DaySalesSummaryTest {
    private final UUID merchant=UUID.randomUUID(), store=UUID.randomUUID();
    private final DaySalesSummary.Scope scope=new DaySalesSummary.Scope(merchant,store);
    private final DaySalesSummary.Window window=new DaySalesSummary.Window(LocalDate.of(2026,11,24),ZoneId.of("Europe/Istanbul"));
    private final Instant at=window.start().plusSeconds(60);
    private final CurrencyUnit tryUnit=new CurrencyUnit("TRY",2);

    private CanonicalSaleQuote quote(CurrencyUnit currency,long amount,UUID storeId) {
        return assemble(UUID.randomUUID(),new Scope(merchant,storeId,UUID.randomUUID(),UUID.randomUUID()),
            new DraftRef(UUID.randomUUID(),1),at.minusSeconds(1),at.plusSeconds(120),
            new Policy(currency,TaxTreatment.INCLUDED,TaxRounding.HALF_UP),
            List.of(new PricedLine("001","A",amount,1,2000,UUID.randomUUID(),at.plusSeconds(120))));
    }

    private SplitTender confirmed(SplitTender tender,SplitTender.Method method,long amount) {
        UUID id=UUID.randomUUID();
        return tender.start(id,method,tender.currency(),amount)
            .verify(id,CONFIRMED,tender.currency(),amount,UUID.randomUUID());
    }

    private SaleLifecycle complete() {
        return SaleLifecycle.fundedFromSplitTender().advance(START_RECORDING).advance(VERIFIED_RECORDED)
            .advance(START_RECEIPT).advance(VERIFIED_RECEIPT_ISSUED).advance(START_SYNC).advance(VERIFIED_SYNCED);
    }

    private DaySalesSummary.Sale sale(CanonicalSaleQuote q,SplitTender tender,SaleLifecycle state,boolean open) {
        return new DaySalesSummary.Sale(UUID.randomUUID(),at,q,tender,state,open);
    }

    @Test
    void separatesCompletedPendingAndUncertainWithoutDoubleCounting() {
        var q=quote(tryUnit,12000,store);
        var funded=confirmed(confirmed(SplitTender.open(tryUnit,12000),CASH,3000),CARD,9000);
        var pending=confirmed(SplitTender.open(tryUnit,12000),CASH,1000);
        var u=UUID.randomUUID();
        var unknown=pending.start(u,CARD,tryUnit,11000).uncertain(u);
        var summary=DaySalesSummary.calculate(scope,window,at.plusSeconds(300),List.of(
            sale(q,funded,complete(),false),
            sale(quote(tryUnit,12000,store),confirmed(SplitTender.open(tryUnit,12000),CARD,2000),SaleLifecycle.initial(),false),
            sale(quote(tryUnit,12000,store),unknown,SaleLifecycle.initial(),false)));
        var totals=summary.byCurrency().get(tryUnit);
        assertEquals(new DaySalesSummary.Totals(1,1,1,10000,2000,12000,3000,9000,2000,1000,11000),totals);
        assertThrows(UnsupportedOperationException.class,()->summary.byCurrency().clear());
    }

    @Test
    void openCaseExcludesEvenModeledCompleteAndCurrenciesRemainSeparate() {
        var usd=new CurrencyUnit("USD",2);
        var a=sale(quote(tryUnit,12000,store),confirmed(SplitTender.open(tryUnit,12000),CARD,12000),complete(),true);
        var b=sale(quote(usd,12000,store),confirmed(SplitTender.open(usd,12000),CASH,12000),complete(),false);
        var result=DaySalesSummary.calculate(scope,window,at,List.of(a,b)).byCurrency();
        assertEquals(0,result.get(tryUnit).completedGrossMinor());
        assertEquals(12000,result.get(tryUnit).reconciliationConfirmedMinor());
        assertEquals(12000,result.get(usd).completedGrossMinor());
    }

    @Test
    void rejectsDuplicateCrossStoreWrongDayAndInconsistentFunding() {
        var q=quote(tryUnit,12000,store);
        var tender=SplitTender.open(tryUnit,12000);
        var a=sale(q,tender,SaleLifecycle.initial(),false);
        assertThrows(IllegalArgumentException.class,()->DaySalesSummary.calculate(scope,window,at,List.of(a,a)));
        assertThrows(IllegalArgumentException.class,()->DaySalesSummary.calculate(scope,window,at,List.of(a,
            sale(q,tender,SaleLifecycle.initial(),false))));
        assertThrows(IllegalArgumentException.class,()->DaySalesSummary.calculate(scope,window,at,List.of(
            sale(quote(tryUnit,12000,UUID.randomUUID()),tender,SaleLifecycle.initial(),false))));
        assertThrows(IllegalArgumentException.class,()->DaySalesSummary.calculate(scope,window,at.minusSeconds(1),List.of(a)));
        assertThrows(IllegalArgumentException.class,()->DaySalesSummary.calculate(scope,window,window.endExclusive(),List.of(
            new DaySalesSummary.Sale(UUID.randomUUID(),window.endExclusive(),q,tender,SaleLifecycle.initial(),false))));
        assertThrows(IllegalArgumentException.class,()->sale(q,tender,complete(),false));
        assertThrows(IllegalArgumentException.class,()->sale(q,SplitTender.open(tryUnit,1),SaleLifecycle.initial(),false));
    }

    @Test
    void dayBoundaryUsesExplicitZoneAndEmptyIsNotEvidenceOfClosure() {
        assertEquals(Instant.parse("2026-11-23T21:00:00Z"),window.start());
        assertTrue(window.contains(window.start()));
        assertFalse(window.contains(window.endExclusive()));
        var dst=new DaySalesSummary.Window(LocalDate.of(2026,3,29),ZoneId.of("Europe/Berlin"));
        assertEquals(23,Duration.between(dst.start(),dst.endExclusive()).toHours());
        assertTrue(DaySalesSummary.calculate(scope,window,at,List.of()).byCurrency().isEmpty());
    }

    @Test
    void refundProjectionRetainsOriginalGrossAndSeparatesUnknownAndExcluded() {
        var q=quote(tryUnit,12000,store);
        var paid=confirmed(confirmed(SplitTender.open(tryUnit,12000),CASH,3000),CARD,9000);
        var s=sale(q,paid,complete(),false);
        var id=UUID.randomUUID();
        var refund=com.fac.pos.refund.model.RefundLedger.open(s.saleKeyId(),q,paid,complete(),false)
            .start(id,paid.attempts().getLast().id(),tryUnit,2000)
            .verify(id,com.fac.pos.refund.model.RefundLedger.Outcome.CONFIRMED,tryUnit,2000,UUID.randomUUID());
        var unknown=UUID.randomUUID();
        refund=refund.start(unknown,paid.attempts().getFirst().id(),tryUnit,1000).uncertain(unknown);
        var result=DayRefundSummary.calculate(scope,window,at,List.of(new DayRefundSummary.Entry(s,refund,true)));
        assertEquals(12000,result.original().byCurrency().get(tryUnit).completedGrossMinor());
        assertEquals(new DayRefundSummary.Totals(12000,2000,0,2000,10000,1000,1,0,0,0),
            result.byCurrency().get(tryUnit));
        var excluded=new DaySalesSummary.Sale(s.saleKeyId(),at,q,paid,complete(),true);
        var e=DayRefundSummary.calculate(scope,window,at,List.of(new DayRefundSummary.Entry(excluded,refund,true)));
        assertEquals(new DayRefundSummary.Totals(0,0,0,0,0,0,0,2000,1000,1),e.byCurrency().get(tryUnit));
        var finalRefund=refund;
        assertThrows(IllegalArgumentException.class,()->new DayRefundSummary.Entry(s,finalRefund,false));
        assertThrows(IllegalArgumentException.class,()->new DayRefundSummary.Entry(
            sale(q,paid,complete(),false),finalRefund,true));
    }

    @Test
    void rejectsReusedTenderAcrossDistinctSalesAndOverflow() {
        var q=quote(tryUnit,12000,store);
        var paid=confirmed(SplitTender.open(tryUnit,12000),CARD,12000);
        assertThrows(IllegalArgumentException.class,()->DaySalesSummary.calculate(scope,window,at,List.of(
            sale(q,paid,complete(),false),sale(quote(tryUnit,12000,store),paid,complete(),false))));
        long big=Long.MAX_VALUE;
        var a=sale(quote(tryUnit,big,store),confirmed(SplitTender.open(tryUnit,big),CASH,big),complete(),false);
        var b=sale(quote(tryUnit,big,store),confirmed(SplitTender.open(tryUnit,big),CARD,big),complete(),false);
        assertThrows(ArithmeticException.class,()->DaySalesSummary.calculate(scope,window,at,List.of(a,b)));
    }
}
