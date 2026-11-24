package com.fac.pos.sales.model;

import java.util.Objects;

/** Conservative classification, never authority for a provider reversal. */
public final class SaleCancellationPolicy {
    private SaleCancellationPolicy() {}
    public enum Decision { LOCAL_CANCEL, VOID_REVIEW_REQUIRED, REFUND_REVIEW_REQUIRED, RECONCILIATION_REQUIRED }

    public static Decision assess(SplitTender funding, SaleLifecycle lifecycle, boolean sealed,
            boolean openCase, boolean hasRefundHistory) {
        Objects.requireNonNull(funding);
        Objects.requireNonNull(lifecycle);
        if(openCase || funding.hasOutstanding() ||
                lifecycle.phase()==SaleLifecycle.Phase.RECONCILIATION_REQUIRED)
            return Decision.RECONCILIATION_REQUIRED;
        if(sealed && funding.fullyFunded() && lifecycle.phase()==SaleLifecycle.Phase.COMPLETE)
            return Decision.REFUND_REVIEW_REQUIRED;
        if(hasRefundHistory || sealed || lifecycle.phase()!=SaleLifecycle.Phase.AWAITING_PAYMENT)
            return Decision.RECONCILIATION_REQUIRED;
        if(funding.confirmedMinor()==0 &&
                funding.attempts().stream().allMatch(a->a.outcome()==SplitTender.Outcome.DECLINED))
            return Decision.LOCAL_CANCEL;
        // A fully confirmed single card tender is merely a candidate for provider review.
        // Actual settlement status, reversal eligibility and evidence must be independently checked.
        if(funding.fullyFunded() && funding.attempts().stream()
                .filter(a->a.outcome()==SplitTender.Outcome.CONFIRMED).count()==1 &&
                funding.attempts().stream().filter(a->a.outcome()==SplitTender.Outcome.CONFIRMED)
                    .allMatch(a->a.method()==SplitTender.Method.CARD))
            return Decision.VOID_REVIEW_REQUIRED;
        return Decision.RECONCILIATION_REQUIRED;
    }
}
