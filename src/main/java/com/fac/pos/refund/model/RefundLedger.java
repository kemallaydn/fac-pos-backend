package com.fac.pos.refund.model;

import com.fac.pos.pricing.model.CanonicalSaleQuote;
import com.fac.pos.pricing.model.QuoteAmountCalculator.CurrencyUnit;
import com.fac.pos.sales.model.SaleLifecycle;
import com.fac.pos.sales.model.SplitTender;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * PROPOSED immutable monetary refund capacity model. No authorization,
 * provider dispatch, fiscal credit note, stock return, or void semantics.
 */
public final class RefundLedger {
    public enum Outcome { IN_FLIGHT, UNKNOWN, CONFIRMED, DECLINED }
    public record Attempt(UUID id, UUID originalTenderId, long amountMinor,
            Outcome outcome, UUID evidenceId) {}
    private final UUID saleId;
    private final CanonicalSaleQuote quote;
    private final SplitTender original;
    private final List<Attempt> attempts;

    private RefundLedger(UUID saleId, CanonicalSaleQuote quote,
            SplitTender original, List<Attempt> attempts) {
        this.saleId=saleId;
        this.quote=quote;
        this.original=original;
        this.attempts=List.copyOf(attempts);
    }

    /** A future trusted adapter must prove these snapshots belong to the same durable sale. */
    public static RefundLedger open(UUID saleId, CanonicalSaleQuote quote,
            SplitTender original, SaleLifecycle lifecycle, boolean openCase) {
        Objects.requireNonNull(saleId);
        Objects.requireNonNull(quote);
        Objects.requireNonNull(original);
        Objects.requireNonNull(lifecycle);
        if (openCase || lifecycle.phase()!=SaleLifecycle.Phase.COMPLETE || !original.fullyFunded()
                || !quote.policy().currency().equals(original.currency())
                || quote.calculated().total().grossMinor()!=original.totalMinor()) throw conflict();
        return new RefundLedger(saleId,quote,original,List.of());
    }
    /** Structural association only; not independent evidence of payment. */
    public boolean matchesOriginal(UUID sale,CanonicalSaleQuote document,SplitTender funding) {
        return saleId.equals(sale) && quote.scope().equals(document.scope())
            && quote.quoteId().equals(document.quoteId()) && quote.sha256().equals(document.sha256())
            && original.currency().equals(funding.currency()) && original.totalMinor()==funding.totalMinor()
            && original.attempts().equals(funding.attempts());
    }
    public UUID saleId() { return saleId; }
    public UUID quoteId() { return quote.quoteId(); }
    public CanonicalSaleQuote.Scope scope() { return quote.scope(); }
    public CurrencyUnit currency() { return original.currency(); }
    public List<Attempt> attempts() { return attempts; }

    public boolean hasOutstanding() {
        return attempts.stream().anyMatch(a->a.outcome()==Outcome.IN_FLIGHT || a.outcome()==Outcome.UNKNOWN);
    }
    public boolean reconciliationRequired() {
        return attempts.stream().anyMatch(a->a.outcome()==Outcome.UNKNOWN);
    }
    public long confirmedRefundMinor() {
        return attempts.stream().filter(a->a.outcome()==Outcome.CONFIRMED)
            .mapToLong(Attempt::amountMinor).reduce(0L,Math::addExact);
    }
    /** Capacity excludes confirmed and still uncertain/in-flight refunds. */
    public long unallocatedMinor(UUID originalTenderId) {
        var paid=originalTender(originalTenderId);
        long used=attempts.stream().filter(a->a.originalTenderId().equals(originalTenderId)
                    && a.outcome()!=Outcome.DECLINED)
            .mapToLong(Attempt::amountMinor).reduce(0L,Math::addExact);
        return Math.subtractExact(paid.requestedMinor(),used);
    }
    public long unallocatedMinor() {
        return original.attempts().stream().filter(a->a.outcome()==SplitTender.Outcome.CONFIRMED)
            .mapToLong(a->unallocatedMinor(a.id())).reduce(0L,Math::addExact);
    }

    public RefundLedger start(UUID refundId, UUID originalTenderId, CurrencyUnit unit, long amountMinor) {
        Objects.requireNonNull(refundId);
        if (!currency().equals(unit) || hasOutstanding() || attempts.size()>=100
                || amountMinor<=0 || amountMinor>unallocatedMinor(originalTenderId)
                || original.attempts().stream().anyMatch(a->a.id().equals(refundId))
                || attempts.stream().anyMatch(a->a.id().equals(refundId))) throw conflict();
        var next=new ArrayList<>(attempts);
        next.add(new Attempt(refundId,originalTenderId,amountMinor,Outcome.IN_FLIGHT,null));
        return new RefundLedger(saleId,quote,original,next);
    }
    public RefundLedger uncertain(UUID refundId) {
        var a=outstanding(refundId);
        if(a.outcome()!=Outcome.IN_FLIGHT) throw conflict();
        return replace(a,Outcome.UNKNOWN,null);
    }
    /**
     * Exact independently verified amount or verified zero movement only.
     * An evidence UUID is not proof; provider references/amount must be
     * independently checked against the original tender and refund.
     */
    public RefundLedger verify(UUID refundId, Outcome result, CurrencyUnit observedCurrency,
            long observedMinor, UUID evidenceId) {
        var a=outstanding(refundId);
        if(evidenceId==null || !currency().equals(observedCurrency)
                || (result!=Outcome.CONFIRMED && result!=Outcome.DECLINED)
                || observedMinor!=(result==Outcome.CONFIRMED?a.amountMinor():0)
                || original.attempts().stream().anyMatch(t->evidenceId.equals(t.evidenceId()))
                || attempts.stream().anyMatch(t->evidenceId.equals(t.evidenceId()))) throw conflict();
        return replace(a,result,evidenceId);
    }
    private SplitTender.Attempt originalTender(UUID id) {
        if(id==null)throw conflict();
        return original.attempts().stream().filter(a->id.equals(a.id())
            && a.outcome()==SplitTender.Outcome.CONFIRMED).findFirst().orElseThrow(RefundLedger::conflict);
    }
    private Attempt outstanding(UUID id) {
        if(id==null || attempts.isEmpty())throw conflict();
        var a=attempts.getLast();
        if(!id.equals(a.id()) || (a.outcome()!=Outcome.IN_FLIGHT && a.outcome()!=Outcome.UNKNOWN))
            throw conflict();
        return a;
    }
    private RefundLedger replace(Attempt a,Outcome outcome,UUID evidenceId) {
        var next=new ArrayList<>(attempts);
        next.set(next.size()-1,new Attempt(a.id(),a.originalTenderId(),a.amountMinor(),outcome,evidenceId));
        return new RefundLedger(saleId,quote,original,next);
    }
    private static IllegalStateException conflict() {
        return new IllegalStateException("Invalid proposed refund transition or capacity");
    }
}
