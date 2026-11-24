package com.fac.pos.reporting.model;

import com.fac.pos.pricing.model.QuoteAmountCalculator.CurrencyUnit;
import com.fac.pos.refund.model.RefundLedger;
import com.fac.pos.sales.model.SaleLifecycle;
import com.fac.pos.sales.model.SplitTender;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Internal reservation-day cohort projection, never a bank or fiscal settlement. */
public final class DayRefundSummary {
    private DayRefundSummary() {}

    /** Null ledger means no refund events in the same consistent snapshot. */
    public record Entry(DaySalesSummary.Sale sale,RefundLedger ledger,boolean reviewRequired) {
        public Entry {
            Objects.requireNonNull(sale);
            if(ledger==null) {
                if(reviewRequired)throw invalid();
            } else if(!ledger.matchesOriginal(sale.saleKeyId(),sale.quote(),sale.tender()) ||
                    sale.lifecycle().phase()!=SaleLifecycle.Phase.COMPLETE ||
                    (ledger.reconciliationRequired() && !reviewRequired))throw invalid();
        }
    }
    public record Totals(long originalCompletedGrossMinor,long confirmedRefundMinor,
            long refundedCashMinor,long refundedCardMinor,long retainedCompletedMinor,
            long unresolvedRefundRequestedMinor,long refundReviewSaleCount,
            long excludedConfirmedRefundMinor,long excludedUnresolvedRefundMinor,
            long excludedReviewSaleCount) {
        private static Totals zero() {return new Totals(0,0,0,0,0,0,0,0,0,0);}
        private Totals include(Entry e) {
            var s=e.sale();
            boolean included=!s.openCase() && s.lifecycle().phase()==SaleLifecycle.Phase.COMPLETE;
            long cash=0,card=0,unresolved=0;
            if(e.ledger()!=null) {
                for(var a:e.ledger().attempts()) {
                    var tender=s.tender().attempts().stream().filter(t->t.id().equals(a.originalTenderId())
                        && t.outcome()==SplitTender.Outcome.CONFIRMED).findFirst().orElseThrow(DayRefundSummary::invalid);
                    switch(a.outcome()) {
                        case CONFIRMED -> {
                            switch(tender.method()) {
                                case CASH -> cash=Math.addExact(cash,a.amountMinor());
                                case CARD -> card=Math.addExact(card,a.amountMinor());
                            }
                        }
                        case IN_FLIGHT,UNKNOWN -> unresolved=Math.addExact(unresolved,a.amountMinor());
                        case DECLINED -> { }
                    }
                }
            }
            long refunded=Math.addExact(cash,card);
            if(!included) {
                return new Totals(originalCompletedGrossMinor,confirmedRefundMinor,refundedCashMinor,
                    refundedCardMinor,retainedCompletedMinor,unresolvedRefundRequestedMinor,refundReviewSaleCount,
                    Math.addExact(excludedConfirmedRefundMinor,refunded),
                    Math.addExact(excludedUnresolvedRefundMinor,unresolved),
                    Math.addExact(excludedReviewSaleCount,e.reviewRequired()?1:0));
            }
            long gross=s.quote().calculated().total().grossMinor();
            if(Math.addExact(refunded,unresolved)>gross)throw invalid();
            return new Totals(Math.addExact(originalCompletedGrossMinor,gross),
                Math.addExact(confirmedRefundMinor,refunded),Math.addExact(refundedCashMinor,cash),
                Math.addExact(refundedCardMinor,card),Math.addExact(retainedCompletedMinor,Math.subtractExact(gross,refunded)),
                Math.addExact(unresolvedRefundRequestedMinor,unresolved),
                Math.addExact(refundReviewSaleCount,e.reviewRequired()?1:0),excludedConfirmedRefundMinor,
                excludedUnresolvedRefundMinor,excludedReviewSaleCount);
        }
    }

    public record Summary(DaySalesSummary.Summary original,Map<CurrencyUnit,Totals> byCurrency) {
        public Summary {byCurrency=Map.copyOf(byCurrency);}
    }

    public static Summary calculate(DaySalesSummary.Scope scope,DaySalesSummary.Window window,
            Instant asOf,List<Entry> input) {
        var entries=List.copyOf(input);
        var original=DaySalesSummary.calculate(scope,window,asOf,entries.stream().map(Entry::sale).toList());
        var attempts=new HashSet<UUID>();
        var evidence=new HashSet<UUID>();
        // Reserve all original tender IDs/evidence before checking refunds, even across sales.
        for(var e:entries)for(var a:e.sale().tender().attempts()) {
            attempts.add(a.id());
            if(a.evidenceId()!=null)evidence.add(a.evidenceId());
        }
        var totals=new HashMap<CurrencyUnit,Totals>();
        for(var e:entries) {
            if(e.ledger()!=null)for(var a:e.ledger().attempts()) {
                if(!attempts.add(a.id()) || (a.evidenceId()!=null && !evidence.add(a.evidenceId())))throw invalid();
            }
            totals.compute(e.sale().quote().policy().currency(),(key,prior)->
                (prior==null?Totals.zero():prior).include(e));
        }
        for(var e:totals.entrySet()) {
            var t=e.getValue();var base=original.byCurrency().get(e.getKey());
            if(t.originalCompletedGrossMinor()!=base.completedGrossMinor() ||
                    t.refundedCashMinor()>base.completedCashMinor() || t.refundedCardMinor()>base.completedCardMinor() ||
                    Math.addExact(t.retainedCompletedMinor(),t.confirmedRefundMinor())!=base.completedGrossMinor() ||
                    Math.addExact(t.refundedCashMinor(),t.refundedCardMinor())!=t.confirmedRefundMinor())
                throw invalid();
        }
        return new Summary(original,totals);
    }
    private static IllegalArgumentException invalid(){return new IllegalArgumentException("Inconsistent refund report snapshot");}
}
