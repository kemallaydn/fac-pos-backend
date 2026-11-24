package com.fac.pos.reporting.model;

import com.fac.pos.pricing.model.CanonicalSaleQuote;
import com.fac.pos.pricing.model.QuoteAmountCalculator.CurrencyUnit;
import com.fac.pos.sales.model.SaleLifecycle;
import com.fac.pos.sales.model.SplitTender;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * PROPOSED in-memory reservation-day cohort summary, not a cash drawer,
 * fiscal daily closure, payment-date report, or bank settlement statement.
 * Inputs must eventually come from a consistent scoped server snapshot.
 */
public final class DaySalesSummary {
    private DaySalesSummary() {}

    public record Scope(UUID merchantId, UUID storeId) {
        public Scope {
            Objects.requireNonNull(merchantId);
            Objects.requireNonNull(storeId);
        }
    }

    public record Window(LocalDate day, ZoneId zone) {
        public Window {
            Objects.requireNonNull(day);
            Objects.requireNonNull(zone);
            if (!day.plusDays(1).atStartOfDay(zone).toInstant()
                    .isAfter(day.atStartOfDay(zone).toInstant()))
                throw new IllegalArgumentException("Invalid business day");
        }
        public Instant start() { return day.atStartOfDay(zone).toInstant(); }
        public Instant endExclusive() { return day.plusDays(1).atStartOfDay(zone).toInstant(); }
        public boolean contains(Instant instant) {
            return instant != null && !instant.isBefore(start()) && instant.isBefore(endExclusive());
        }
    }

    /** The current model snapshot of one reservation created in the selected day. */
    public record Sale(UUID saleKeyId, Instant reservedAt, CanonicalSaleQuote quote,
            SplitTender tender, SaleLifecycle lifecycle, boolean openCase) {
        public Sale {
            Objects.requireNonNull(saleKeyId);
            Objects.requireNonNull(reservedAt);
            Objects.requireNonNull(quote);
            Objects.requireNonNull(tender);
            Objects.requireNonNull(lifecycle);
            if (!quote.policy().currency().equals(tender.currency())
                    || quote.calculated().total().grossMinor() != tender.totalMinor())
                throw invalid();
            if (lifecycle.payment() == SaleLifecycle.Outcome.CONFIRMED && !tender.fullyFunded())
                throw invalid();
        }
    }

    public record Totals(long completedCount, long pendingCount, long reconciliationCount,
            long completedNetMinor, long completedTaxMinor, long completedGrossMinor,
            long completedCashMinor, long completedCardMinor,
            long pendingConfirmedMinor, long reconciliationConfirmedMinor,
            long unresolvedRequestedMinor) {
        private static Totals zero() { return new Totals(0,0,0,0,0,0,0,0,0,0,0); }

        private Totals include(Sale sale) {
            long cash=0,card=0,unresolved=0;
            for (var a:sale.tender().attempts()) {
                if (a.outcome()==SplitTender.Outcome.CONFIRMED) {
                    switch(a.method()) {
                        case CASH -> cash=Math.addExact(cash,a.requestedMinor());
                        case CARD -> card=Math.addExact(card,a.requestedMinor());
                    }
                } else if (a.outcome()==SplitTender.Outcome.UNKNOWN
                        || a.outcome()==SplitTender.Outcome.IN_FLIGHT) {
                    unresolved=Math.addExact(unresolved,a.requestedMinor());
                }
            }
            long confirmed=Math.addExact(cash,card);
            boolean reconcile=sale.openCase() || sale.tender().reconciliationRequired()
                || sale.lifecycle().phase()==SaleLifecycle.Phase.RECONCILIATION_REQUIRED;
            if (reconcile) {
                return new Totals(completedCount,pendingCount,Math.incrementExact(reconciliationCount),
                    completedNetMinor,completedTaxMinor,completedGrossMinor,completedCashMinor,completedCardMinor,
                    pendingConfirmedMinor,Math.addExact(reconciliationConfirmedMinor,confirmed),
                    Math.addExact(unresolvedRequestedMinor,unresolved));
            }
            if (sale.lifecycle().phase()!=SaleLifecycle.Phase.COMPLETE) {
                return new Totals(completedCount,Math.incrementExact(pendingCount),reconciliationCount,
                    completedNetMinor,completedTaxMinor,completedGrossMinor,completedCashMinor,completedCardMinor,
                    Math.addExact(pendingConfirmedMinor,confirmed),reconciliationConfirmedMinor,
                    Math.addExact(unresolvedRequestedMinor,unresolved));
            }
            var a=sale.quote().calculated().total();
            if (!sale.tender().fullyFunded() || unresolved!=0 || confirmed!=a.grossMinor()
                    || Math.addExact(a.netMinor(),a.taxMinor())!=a.grossMinor()) throw invalid();
            return new Totals(Math.incrementExact(completedCount),pendingCount,reconciliationCount,
                Math.addExact(completedNetMinor,a.netMinor()),Math.addExact(completedTaxMinor,a.taxMinor()),
                Math.addExact(completedGrossMinor,a.grossMinor()),Math.addExact(completedCashMinor,cash),
                Math.addExact(completedCardMinor,card),pendingConfirmedMinor,reconciliationConfirmedMinor,
                unresolvedRequestedMinor);
        }
    }

    public record Summary(Scope scope, Window window, Instant asOf, Map<CurrencyUnit,Totals> byCurrency) {
        public Summary { byCurrency=Map.copyOf(byCurrency); }
    }

    /**
     * Rejects unexpected scope, day or duplicates rather than silently filtering.
     * asOf describes caller snapshot time; does not itself prove consistency.
     */
    public static Summary calculate(Scope scope, Window window, Instant asOf, List<Sale> input) {
        Objects.requireNonNull(scope);
        Objects.requireNonNull(window);
        Objects.requireNonNull(asOf);
        var sales=List.copyOf(input);
        var ids=new HashSet<UUID>();
        var quotes=new HashSet<UUID>();
        var attempts=new HashSet<UUID>();
        var evidence=new HashSet<UUID>();
        var result=new HashMap<CurrencyUnit,Totals>();
        for (var sale:sales) {
            var q=sale.quote();
            if (!scope.merchantId().equals(q.scope().merchantId())
                    || !scope.storeId().equals(q.scope().storeId())
                    || !window.contains(sale.reservedAt()) || sale.reservedAt().isAfter(asOf)
                    || !q.matchesCurrentContext(q.scope(),q.draft(),sale.reservedAt())
                    || !ids.add(sale.saleKeyId()) || !quotes.add(q.quoteId())) throw invalid();
            for (var attempt:sale.tender().attempts()) {
                if (!attempts.add(attempt.id())
                        || (attempt.evidenceId()!=null && !evidence.add(attempt.evidenceId()))) throw invalid();
            }
            result.compute(q.policy().currency(),(key,prior)->
                (prior==null?Totals.zero():prior).include(sale));
        }
        return new Summary(scope,window,asOf,result);
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Inconsistent proposed daily sales snapshot");
    }
}
