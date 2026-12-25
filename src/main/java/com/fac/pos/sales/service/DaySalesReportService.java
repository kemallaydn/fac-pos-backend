package com.fac.pos.sales.service;

import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.reporting.model.DaySalesSummary;
import com.fac.pos.pricing.model.QuoteAmountCalculator.CurrencyUnit;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.DateTimeException;
import java.util.Comparator;
import java.util.List;
import java.util.ArrayList;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.server.ResponseStatusException;

/** Staging-only, modeled reservation-day cohort. NOT fiscal close or settlement. */
@Service
public class DaySalesReportService {
    private static final ZoneId ZONE=ZoneId.of("Europe/Istanbul");
    private final PosAuthorizationService authorization;
    private final DaySalesSnapshotReader reader;
    private final boolean enabled;
    private final Clock clock;

    @Autowired
    public DaySalesReportService(PosAuthorizationService authorization,
            NamedParameterJdbcTemplate sql, PlatformTransactionManager manager,
            @Value("${fac.pos.sales.day-report-enabled:false}") boolean enabled) {
        this(authorization,new DaySalesSnapshotReader(sql,manager,Clock.systemUTC()),enabled,Clock.systemUTC());
    }

    DaySalesReportService(PosAuthorizationService authorization,DaySalesSnapshotReader reader,
            boolean enabled,Clock clock) {
        this.authorization=Objects.requireNonNull(authorization);
        this.reader=Objects.requireNonNull(reader);
        this.enabled=enabled;
        this.clock=Objects.requireNonNull(clock);
    }

    public Report report(String identity,UUID merchant,UUID store,String day) {
        return render(readAuthorized(identity,merchant,store,day,false));
    }

    public RefundReport reportWithRefunds(String identity,UUID merchant,UUID store,String day) {
        return renderRefunds(readAuthorized(identity,merchant,store,day,false));
    }

    /** Same authorized snapshot for sales, refunds and recorded cash detail. */
    public CashReport reportWithCash(String identity,UUID merchant,UUID store,String day) {
        var snapshot=readAuthorized(identity,merchant,store,day,true);
        var base=renderRefunds(snapshot);
        var rows=new ArrayList<CashCurrencyTotals>();
        var funding=snapshot.cashFunding();
        for(var key:funding.keySet()) {
            if(!snapshot.summary().byCurrency().containsKey(key.currency()) || key.bucket()==null)
                throw cashConflict();
        }
        for(var sale:base.sales().currencies()) {
            var unit=new CurrencyUnit(sale.currency(),sale.minorDigits());
            for(var bucket:DaySalesSnapshotReader.CashBucket.values()) {
                var t=funding.get(new DaySalesSnapshotReader.CashKey(unit,bucket));
                long count=switch(bucket) {
                    case COMPLETED -> sale.completedCount();
                    case PENDING -> sale.pendingCount();
                    case RECONCILIATION -> sale.reconciliationCount();
                };
                long limit=Long.parseLong(switch(bucket) {
                    case COMPLETED -> sale.completedCashMinor();
                    case PENDING -> sale.pendingConfirmedMinor();
                    case RECONCILIATION -> sale.reconciliationConfirmedMinor();
                });
                if(t==null) {
                    if(bucket==DaySalesSnapshotReader.CashBucket.COMPLETED && limit!=0) throw cashConflict();
                    continue;
                }
                long attempts=Math.addExact(t.recordedCount(),t.missingCount());
                long applied=t.confirmedAppliedMinor();
                if(t.recordedCount()<0 || t.missingCount()<0 || attempts<=0 || attempts>count*20 ||
                    t.recordedAppliedMinor()<t.recordedCount() || t.missingAppliedMinor()<t.missingCount() ||
                    (t.recordedCount()==0 && (t.recordedAppliedMinor()!=0 || t.recordedReceivedMinor()!=0 || t.recordedChangeMinor()!=0)) ||
                    (t.missingCount()==0 && t.missingAppliedMinor()!=0) ||
                    t.recordedChangeMinor()<0 || t.recordedReceivedMinor()!=Math.addExact(t.recordedAppliedMinor(),t.recordedChangeMinor()) ||
                    applied>limit || (bucket==DaySalesSnapshotReader.CashBucket.COMPLETED && applied!=limit))
                    throw cashConflict();
                rows.add(new CashCurrencyTotals(unit.code(),unit.minorDigits(),bucket.name(),
                    t.recordedCount(),t.missingCount(),decimal(t.recordedAppliedMinor()),
                    decimal(t.missingAppliedMinor()),decimal(t.recordedReceivedMinor()),
                    decimal(t.recordedChangeMinor()),t.detailComplete()));
            }
        }
        return new CashReport(base.sales(),base.refunds(),rows);
    }

    private static IllegalStateException cashConflict() {
        return new IllegalStateException("Inconsistent cash funding projection");
    }

    private RefundReport renderRefunds(DaySalesSnapshotReader.Report snapshot) {
        var sales=render(snapshot);
        var projection=snapshot.refunds();
        if(projection==null || !projection.original().equals(snapshot.summary()) ||
                !projection.byCurrency().keySet().equals(snapshot.summary().byCurrency().keySet()))
            throw new IllegalStateException("Missing or inconsistent refund projection");
        var refunds=sales.currencies().stream().map(row->{
            var t=projection.byCurrency().get(new CurrencyUnit(row.currency(),row.minorDigits()));
            if(t.originalCompletedGrossMinor()!=Long.parseLong(row.completedGrossMinor()) ||
                    Math.addExact(t.refundedCashMinor(),t.refundedCardMinor())!=t.confirmedRefundMinor() ||
                    Math.addExact(t.retainedCompletedMinor(),t.confirmedRefundMinor())!=t.originalCompletedGrossMinor() ||
                    Math.addExact(t.confirmedRefundMinor(),t.unresolvedRefundRequestedMinor())>t.originalCompletedGrossMinor() ||
                    t.refundedCashMinor()>Long.parseLong(row.completedCashMinor()) ||
                    t.refundedCardMinor()>Long.parseLong(row.completedCardMinor()) ||
                    t.refundReviewSaleCount()<0 || t.refundReviewSaleCount()>row.completedCount() ||
                    t.excludedReviewSaleCount()<0 || t.excludedReviewSaleCount()>row.pendingCount()+row.reconciliationCount() ||
                    Math.addExact(t.excludedConfirmedRefundMinor(),t.excludedUnresolvedRefundMinor())>
                        Math.addExact(Long.parseLong(row.pendingConfirmedMinor()),Long.parseLong(row.reconciliationConfirmedMinor())))
                throw new IllegalStateException("Inconsistent refund totals");
            return new RefundCurrencyTotals(row.currency(),row.minorDigits(),
                decimal(t.confirmedRefundMinor()),decimal(t.refundedCashMinor()),decimal(t.refundedCardMinor()),
                decimal(t.retainedCompletedMinor()),decimal(t.unresolvedRefundRequestedMinor()),t.refundReviewSaleCount(),
                decimal(t.excludedConfirmedRefundMinor()),decimal(t.excludedUnresolvedRefundMinor()),t.excludedReviewSaleCount());
        }).toList();
        return new RefundReport(sales,refunds);
    }

    private DaySalesSnapshotReader.Report readAuthorized(String identity,UUID merchant,UUID store,String day,boolean withCash) {
        if(!enabled) throw new AccessDeniedException("Day report disabled");
        if(merchant==null || store==null || day==null || !day.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))
            throw invalidDay();
        LocalDate date;
        try { date=LocalDate.parse(day); } catch(DateTimeException ex) { throw invalidDay(); }
        var today=LocalDate.now(clock.withZone(ZONE));
        if(date.isAfter(today) || date.isBefore(today.minusDays(90))) throw invalidDay();
        authorization.requireStorePermission(identity,merchant,store,PosPermission.VIEW_REPORTS);
        var scope=new DaySalesSummary.Scope(merchant,store);
        var window=new DaySalesSummary.Window(date,ZONE);
        var snapshot=withCash?reader.readWithCash(scope,window):reader.read(scope,window);
        var summary=snapshot.summary();
        if(!scope.equals(summary.scope()) || !window.equals(summary.window()) || snapshot.unboundReservationCount()<0)
            throw new IllegalStateException("Unexpected report snapshot");
        authorization.requireStorePermission(identity,merchant,store,PosPermission.VIEW_REPORTS);
        return snapshot;
    }

    private Report render(DaySalesSnapshotReader.Report snapshot) {
        var summary=snapshot.summary();
        var scope=summary.scope();
        var window=summary.window();
        validateSalesProjection(summary);
        var currencies=summary.byCurrency().entrySet().stream()
            .sorted(Comparator.comparing((java.util.Map.Entry<com.fac.pos.pricing.model.QuoteAmountCalculator.CurrencyUnit,
                DaySalesSummary.Totals> e)->e.getKey().code()).thenComparingInt(e->e.getKey().minorDigits()))
            .map(e->{
                var u=e.getKey();var t=e.getValue();
                return new CurrencyTotals(u.code(),u.minorDigits(),t.completedCount(),t.pendingCount(),
                    t.reconciliationCount(),decimal(t.completedNetMinor()),decimal(t.completedTaxMinor()),
                    decimal(t.completedGrossMinor()),decimal(t.completedCashMinor()),decimal(t.completedCardMinor()),
                    decimal(t.pendingConfirmedMinor()),decimal(t.reconciliationConfirmedMinor()),
                    decimal(t.unresolvedRequestedMinor()));
            }).toList();
        return new Report(scope.merchantId(),scope.storeId(),window.day().toString(),ZONE.getId(),window.start().toString(),
            window.endExclusive().toString(),summary.asOf().toString(),"QUOTE_BOUND_RESERVATION_DAY",
            decimal(snapshot.unboundReservationCount()),currencies);
    }

    /** Enforce the reader's own bounded cohort and conservation guarantees at the response boundary. */
    private static void validateSalesProjection(DaySalesSummary.Summary summary) {
        if (summary.asOf() == null) throw salesConflict();
        long cohort = 0;
        try {
            for (var totals : summary.byCurrency().values()) {
                long complete = totals.completedCount();
                long pending = totals.pendingCount();
                long reconciliation = totals.reconciliationCount();
                if (complete < 0 || pending < 0 || reconciliation < 0
                        || complete > DaySalesSnapshotReader.MAX_SALES
                        || pending > DaySalesSnapshotReader.MAX_SALES
                        || reconciliation > DaySalesSnapshotReader.MAX_SALES) throw salesConflict();
                long count = Math.addExact(Math.addExact(complete, pending), reconciliation);
                cohort = Math.addExact(cohort, count);
                if (count == 0 || cohort > DaySalesSnapshotReader.MAX_SALES
                        || totals.completedNetMinor() < 0 || totals.completedTaxMinor() < 0
                        || totals.completedGrossMinor() < 0 || totals.completedCashMinor() < 0
                        || totals.completedCardMinor() < 0 || totals.pendingConfirmedMinor() < 0
                        || totals.reconciliationConfirmedMinor() < 0 || totals.unresolvedRequestedMinor() < 0
                        || Math.addExact(totals.completedNetMinor(), totals.completedTaxMinor()) != totals.completedGrossMinor()
                        || Math.addExact(totals.completedCashMinor(), totals.completedCardMinor()) != totals.completedGrossMinor()
                        || (complete == 0 && totals.completedGrossMinor() != 0)
                        || (pending == 0 && totals.pendingConfirmedMinor() != 0)
                        || (reconciliation == 0 && totals.reconciliationConfirmedMinor() != 0)
                        || (pending == 0 && reconciliation == 0 && totals.unresolvedRequestedMinor() != 0)) {
                    throw salesConflict();
                }
            }
        } catch (ArithmeticException overflow) {
            throw salesConflict();
        }
    }

    private static IllegalStateException salesConflict() {
        return new IllegalStateException("Inconsistent day sales projection");
    }

    private static String decimal(long value) {
        if(value<0)throw new IllegalStateException("Negative report value");
        return Long.toString(value);
    }
    private static ResponseStatusException invalidDay() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid proposed report day");
    }
    public record Report(UUID merchantId,UUID storeId,String day,String zone,String start,
            String endExclusive,String asOf,String basis,String unboundReservationCount,
            List<CurrencyTotals> currencies) {
        public Report { currencies=List.copyOf(currencies); }
    }
    public record RefundReport(Report sales,List<RefundCurrencyTotals> refunds) {
        public RefundReport {refunds=List.copyOf(refunds);}
    }
    public record CashReport(Report sales,List<RefundCurrencyTotals> refunds,List<CashCurrencyTotals> cashFunding) {
        public CashReport { refunds=List.copyOf(refunds); cashFunding=List.copyOf(cashFunding); }
    }
    public record CashCurrencyTotals(String currency,int minorDigits,String bucket,
            long recordedCount,long missingCount,String recordedAppliedMinor,String missingAppliedMinor,
            String recordedReceivedMinor,String recordedChangeMinor,boolean detailComplete) {}
    public record RefundCurrencyTotals(String currency,int minorDigits,String confirmedRefundMinor,
            String refundedCashMinor,String refundedCardMinor,String retainedCompletedMinor,
            String unresolvedRefundRequestedMinor,long refundReviewSaleCount,String excludedConfirmedRefundMinor,
            String excludedUnresolvedRefundMinor,long excludedReviewSaleCount) {}
    public record CurrencyTotals(String currency,int minorDigits,long completedCount,long pendingCount,
            long reconciliationCount,String completedNetMinor,String completedTaxMinor,String completedGrossMinor,
            String completedCashMinor,String completedCardMinor,String pendingConfirmedMinor,
            String reconciliationConfirmedMinor,String unresolvedRequestedMinor) {}
}
