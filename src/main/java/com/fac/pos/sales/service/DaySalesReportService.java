package com.fac.pos.sales.service;

import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.reporting.model.DaySalesSummary;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.DateTimeException;
import java.util.Comparator;
import java.util.List;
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
        var snapshot=reader.read(scope,window);
        var summary=snapshot.summary();
        if(!scope.equals(summary.scope()) || !window.equals(summary.window()) || snapshot.unboundReservationCount()<0)
            throw new IllegalStateException("Unexpected report snapshot");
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
        // Reauthorize after the independent snapshot transaction; do not return
        // the report if access was revoked during a potentially slow report read.
        authorization.requireStorePermission(identity,merchant,store,PosPermission.VIEW_REPORTS);
        return new Report(merchant,store,date.toString(),ZONE.getId(),window.start().toString(),
            window.endExclusive().toString(),summary.asOf().toString(),"QUOTE_BOUND_RESERVATION_DAY",
            decimal(snapshot.unboundReservationCount()),currencies);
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
    public record CurrencyTotals(String currency,int minorDigits,long completedCount,long pendingCount,
            long reconciliationCount,String completedNetMinor,String completedTaxMinor,String completedGrossMinor,
            String completedCashMinor,String completedCardMinor,String pendingConfirmedMinor,
            String reconciliationConfirmedMinor,String unresolvedRequestedMinor) {}
}
