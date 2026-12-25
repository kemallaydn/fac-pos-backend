package com.fac.pos.sales.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.pricing.model.QuoteAmountCalculator.CurrencyUnit;
import com.fac.pos.reporting.model.DaySalesSummary;
import java.time.*;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;

class DaySalesReportServiceTest {
    private final UUID merchant=UUID.randomUUID(),store=UUID.randomUUID();
    private final PosAuthorizationService auth=mock(PosAuthorizationService.class);
    private final DaySalesSnapshotReader reader=mock(DaySalesSnapshotReader.class);
    private final Instant now=Instant.parse("2026-11-24T10:00:00Z");
    private final Clock clock=Clock.fixed(now,ZoneOffset.UTC);
    private final DaySalesSummary.Scope scope=new DaySalesSummary.Scope(merchant,store);
    private final DaySalesSummary.Window window=new DaySalesSummary.Window(
        LocalDate.of(2026,11,24),ZoneId.of("Europe/Istanbul"));

    @Test void disabledInvalidAndDeniedNeverRead() {
        assertThrows(AccessDeniedException.class,()->new DaySalesReportService(auth,reader,false,clock)
            .report("u",merchant,store,"2026-11-24"));
        verifyNoInteractions(auth,reader);
        var service=new DaySalesReportService(auth,reader,true,clock);
        for(var day:new String[]{"2026-02-30","2026-11-25","2026-01-01","2026-1-01"}) {
            assertThrows(ResponseStatusException.class,()->service.report("u",merchant,store,day));
        }
        verifyNoInteractions(auth,reader);
        doThrow(new AccessDeniedException("denied")).when(auth)
            .requireStorePermission("u",merchant,store,PosPermission.VIEW_REPORTS);
        assertThrows(AccessDeniedException.class,()->service.report("u",merchant,store,"2026-11-24"));
        verifyNoInteractions(reader);
    }

    @Test void scopedReportUsesLosslessDecimalAndExplicitBasis() {
        var unit=new CurrencyUnit("TRY",2);
        var totals=new DaySalesSummary.Totals(1,0,0,Long.MAX_VALUE,0,Long.MAX_VALUE,
            0,Long.MAX_VALUE,0,0,0);
        when(reader.read(scope,window)).thenReturn(new DaySalesSnapshotReader.Report(
            new DaySalesSummary.Summary(scope,window,now,Map.of(unit,totals)),3));
        var result=new DaySalesReportService(auth,reader,true,clock).report("u",merchant,store,"2026-11-24");
        assertEquals("QUOTE_BOUND_RESERVATION_DAY",result.basis());
        assertEquals("3",result.unboundReservationCount());
        assertEquals(Long.toString(Long.MAX_VALUE),result.currencies().getFirst().completedGrossMinor());
        assertEquals("Europe/Istanbul",result.zone());
        assertEquals("2026-11-23T21:00:00Z",result.start());
        verify(auth,times(2)).requireStorePermission("u",merchant,store,PosPermission.VIEW_REPORTS);
        verify(reader).read(scope,window);
    }

    @Test void legacyReportsNeverReadOptionalCashProjection() {
        var original=new DaySalesSummary.Summary(scope,window,now,Map.of());
        var refund=new com.fac.pos.reporting.model.DayRefundSummary.Summary(original,Map.of());
        when(reader.read(scope,window)).thenReturn(new DaySalesSnapshotReader.Report(original,0,refund));
        when(reader.readWithCash(scope,window)).thenThrow(new ArithmeticException("cash subtotal overflow"));
        var service=new DaySalesReportService(auth,reader,true,clock);
        assertTrue(service.report("u",merchant,store,"2026-11-24").currencies().isEmpty());
        assertTrue(service.reportWithRefunds("u",merchant,store,"2026-11-24").refunds().isEmpty());
        verify(reader,times(2)).read(scope,window);
        verify(reader,never()).readWithCash(any(),any());
        assertThrows(ArithmeticException.class,()->service.reportWithCash("u",merchant,store,"2026-11-24"));
        verify(reader).readWithCash(scope,window);
    }

    @Test void refundReportSharesSnapshotAndPreservesOriginalContract() {
        var unit=new CurrencyUnit("TRY",2);
        var original=new DaySalesSummary.Summary(scope,window,now,Map.of(unit,
            new DaySalesSummary.Totals(1,0,0,10000,2000,12000,3000,9000,0,0,0)));
        var refund=new com.fac.pos.reporting.model.DayRefundSummary.Summary(original,Map.of(unit,
            new com.fac.pos.reporting.model.DayRefundSummary.Totals(12000,2000,0,2000,10000,1000,1,0,0,0)));
        when(reader.read(scope,window)).thenReturn(new DaySalesSnapshotReader.Report(original,0,refund));
        var service=new DaySalesReportService(auth,reader,true,clock);
        var result=service.reportWithRefunds("u",merchant,store,"2026-11-24");
        assertEquals("12000",result.sales().currencies().getFirst().completedGrossMinor());
        assertEquals("2000",result.refunds().getFirst().confirmedRefundMinor());
        assertEquals("10000",result.refunds().getFirst().retainedCompletedMinor());
        assertEquals("1000",result.refunds().getFirst().unresolvedRefundRequestedMinor());
        verify(reader).read(scope,window);
        verify(auth,times(2)).requireStorePermission("u",merchant,store,PosPermission.VIEW_REPORTS);
        when(reader.read(scope,window)).thenReturn(new DaySalesSnapshotReader.Report(original,0));
        assertThrows(IllegalStateException.class,()->service.reportWithRefunds("u",merchant,store,"2026-11-24"));
        assertEquals("12000",service.report("u",merchant,store,"2026-11-24").currencies().getFirst().completedGrossMinor());
    }

    @Test void cashReportUsesSameAuthorizedSnapshotAndDistinguishesMissingDetails() {
        var unit=new CurrencyUnit("TRY",2);
        var original=new DaySalesSummary.Summary(scope,window,now,Map.of(unit,
            new DaySalesSummary.Totals(1,0,0,20000,4000,24000,24000,0,0,0,0)));
        var refund=new com.fac.pos.reporting.model.DayRefundSummary.Summary(original,Map.of(unit,
            new com.fac.pos.reporting.model.DayRefundSummary.Totals(24000,0,0,0,24000,0,0,0,0,0)));
        var key=new DaySalesSnapshotReader.CashKey(unit,DaySalesSnapshotReader.CashBucket.COMPLETED);
        when(reader.readWithCash(scope,window)).thenReturn(new DaySalesSnapshotReader.Report(original,0,refund,
            Map.of(key,new DaySalesSnapshotReader.CashTotals(1,1,14000,10000,20000,6000))));
        var result=new DaySalesReportService(auth,reader,true,clock).reportWithCash("u",merchant,store,"2026-11-24");
        assertEquals("24000",result.sales().currencies().getFirst().completedCashMinor());
        assertEquals("0",result.refunds().getFirst().confirmedRefundMinor());
        var cash=result.cashFunding().getFirst();
        assertEquals("COMPLETED",cash.bucket());
        assertEquals("20000",cash.recordedReceivedMinor());
        assertEquals("6000",cash.recordedChangeMinor());
        assertEquals("10000",cash.missingAppliedMinor());
        assertEquals(1,cash.missingCount());
        assertFalse(cash.detailComplete());
        verify(reader).readWithCash(scope,window);
        verify(reader,never()).read(any(),any());
        verify(auth,times(2)).requireStorePermission("u",merchant,store,PosPermission.VIEW_REPORTS);
    }

    @Test void cashReportRejectsMissingInconsistentOrForeignFundingProjection() {
        var unit=new CurrencyUnit("TRY",2);
        var original=new DaySalesSummary.Summary(scope,window,now,Map.of(unit,
            new DaySalesSummary.Totals(1,0,0,20000,4000,24000,24000,0,0,0,0)));
        var refund=new com.fac.pos.reporting.model.DayRefundSummary.Summary(original,Map.of(unit,
            new com.fac.pos.reporting.model.DayRefundSummary.Totals(24000,0,0,0,24000,0,0,0,0,0)));
        var key=new DaySalesSnapshotReader.CashKey(unit,DaySalesSnapshotReader.CashBucket.COMPLETED);
        var service=new DaySalesReportService(auth,reader,true,clock);
        for(var funding:java.util.List.<Map<DaySalesSnapshotReader.CashKey,DaySalesSnapshotReader.CashTotals>>of(
                Map.of(),
                Map.of(key,new DaySalesSnapshotReader.CashTotals(1,0,23000,0,23000,0)),
                Map.of(key,new DaySalesSnapshotReader.CashTotals(1,0,24000,0,25000,0)),
                Map.of(key,new DaySalesSnapshotReader.CashTotals(21,0,24000,0,24000,0)),
                Map.of(new DaySalesSnapshotReader.CashKey(new CurrencyUnit("USD",2),
                    DaySalesSnapshotReader.CashBucket.COMPLETED),
                    new DaySalesSnapshotReader.CashTotals(1,0,24000,0,24000,0)))) {
            when(reader.readWithCash(scope,window)).thenReturn(new DaySalesSnapshotReader.Report(original,0,refund,funding));
            assertThrows(IllegalStateException.class,()->service.reportWithCash("u",merchant,store,"2026-11-24"));
        }
    }

    @Test void cashReportDisabledOrDeniedNeverReads() {
        assertThrows(AccessDeniedException.class,()->new DaySalesReportService(auth,reader,false,clock)
            .reportWithCash("u",merchant,store,"2026-11-24"));
        verifyNoInteractions(auth,reader);
        doThrow(new AccessDeniedException("denied")).when(auth)
            .requireStorePermission("u",merchant,store,PosPermission.VIEW_REPORTS);
        assertThrows(AccessDeniedException.class,()->new DaySalesReportService(auth,reader,true,clock)
            .reportWithCash("u",merchant,store,"2026-11-24"));
        verifyNoInteractions(reader);
    }

    @Test void rejectsScopeMismatchAndRevocationAfterRead() {
        var service=new DaySalesReportService(auth,reader,true,clock);
        when(reader.read(scope,window)).thenReturn(new DaySalesSnapshotReader.Report(
            new DaySalesSummary.Summary(new DaySalesSummary.Scope(merchant,UUID.randomUUID()),window,now,Map.of()),0));
        assertThrows(IllegalStateException.class,()->service.report("u",merchant,store,"2026-11-24"));
        when(reader.read(scope,window)).thenReturn(new DaySalesSnapshotReader.Report(
            new DaySalesSummary.Summary(scope,window,now,Map.of()),0));
        when(auth.requireStorePermission("u",merchant,store,PosPermission.VIEW_REPORTS))
            .thenReturn(null).thenThrow(new AccessDeniedException("revoked"));
        assertThrows(AccessDeniedException.class,()->service.report("u",merchant,store,"2026-11-24"));
    }

    @Test void salesProjectionRejectsNonconservedNegativeOrOrphanedAmounts() {
        var currency = new CurrencyUnit("TRY", 2);
        var service = new DaySalesReportService(auth, reader, true, clock);
        var invalid = java.util.List.of(
            new DaySalesSummary.Totals(-1,0,0,0,0,0,0,0,0,0,0),
            new DaySalesSummary.Totals(1,0,0,10,2,13,3,10,0,0,0),
            new DaySalesSummary.Totals(1,0,0,10,2,12,3,8,0,0,0),
            new DaySalesSummary.Totals(0,1,0,10,2,12,3,9,0,0,0),
            new DaySalesSummary.Totals(1,0,0,10,2,12,3,9,1,0,0),
            new DaySalesSummary.Totals(1,0,0,10,2,12,3,9,0,1,0),
            new DaySalesSummary.Totals(1,0,0,10,2,12,3,9,0,0,1),
            new DaySalesSummary.Totals(1,0,0,Long.MAX_VALUE,1,Long.MAX_VALUE,0,Long.MAX_VALUE,0,0,0),
            new DaySalesSummary.Totals(1,0,0,-1,1,0,0,0,0,0,0),
            new DaySalesSummary.Totals(0,0,0,0,0,0,0,0,0,0,0));
        for (var totals : invalid) {
            when(reader.read(scope,window)).thenReturn(new DaySalesSnapshotReader.Report(
                new DaySalesSummary.Summary(scope,window,now,Map.of(currency,totals)),0));
            assertThrows(IllegalStateException.class, () -> service.report("u",merchant,store,"2026-11-24"));
        }
    }

    @Test void cohortBoundAppliesAcrossCurrenciesWithoutConflatingUnboundReservations() {
        var tryUnit = new CurrencyUnit("TRY", 2);
        var usdUnit = new CurrencyUnit("USD", 2);
        var service = new DaySalesReportService(auth, reader, true, clock);
        var hundred = new DaySalesSummary.Totals(0,100,0,0,0,0,0,0,0,0,0);
        var hundredOne = new DaySalesSummary.Totals(0,101,0,0,0,0,0,0,0,0,0);
        when(reader.read(scope,window)).thenReturn(new DaySalesSnapshotReader.Report(
            new DaySalesSummary.Summary(scope,window,now,Map.of(tryUnit,hundred,usdUnit,hundredOne)),500));
        assertThrows(IllegalStateException.class, () -> service.report("u",merchant,store,"2026-11-24"));
        when(reader.read(scope,window)).thenReturn(new DaySalesSnapshotReader.Report(
            new DaySalesSummary.Summary(scope,window,now,Map.of(tryUnit,hundred,usdUnit,hundred)),500));
        var result = service.report("u",merchant,store,"2026-11-24");
        assertEquals("500", result.unboundReservationCount());
        assertEquals(200, result.currencies().stream().mapToLong(
            DaySalesReportService.CurrencyTotals::pendingCount).sum());
    }

}
