package com.fac.pos.sales.model;

import com.fac.pos.pricing.model.QuoteAmountCalculator.CurrencyUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * PROPOSED pure model for multiple exact-amount tenders. Not a payment
 * adapter, authorization, fiscal policy, or replacement for SaleLifecycle.
 */
public final class SplitTender {
    public enum Method { CASH, CARD }
    public enum Outcome { IN_FLIGHT, UNKNOWN, CONFIRMED, DECLINED }
    public record Attempt(UUID id, Method method, long requestedMinor, Outcome outcome, UUID evidenceId) {}

    private final CurrencyUnit currency;
    private final long totalMinor;
    private final List<Attempt> attempts;

    private SplitTender(CurrencyUnit currency, long totalMinor, List<Attempt> attempts) {
        this.currency = currency;
        this.totalMinor = totalMinor;
        this.attempts = List.copyOf(attempts);
    }

    public static SplitTender open(CurrencyUnit currency, long totalMinor) {
        Objects.requireNonNull(currency);
        if (totalMinor <= 0) throw new IllegalArgumentException("Positive payable amount required");
        return new SplitTender(currency, totalMinor, List.of());
    }

    public CurrencyUnit currency() { return currency; }
    public long totalMinor() { return totalMinor; }
    public List<Attempt> attempts() { return attempts; }
    public long confirmedMinor() {
        return attempts.stream().filter(a -> a.outcome() == Outcome.CONFIRMED)
            .mapToLong(Attempt::requestedMinor).reduce(0L, Math::addExact);
    }
    public long remainingMinor() { return Math.subtractExact(totalMinor, confirmedMinor()); }
    public boolean reconciliationRequired() {
        return attempts.stream().anyMatch(a -> a.outcome() == Outcome.UNKNOWN);
    }
    public boolean hasOutstanding() {
        return attempts.stream().anyMatch(a ->
            a.outcome() == Outcome.IN_FLIGHT || a.outcome() == Outcome.UNKNOWN);
    }
    public boolean fullyFunded() { return remainingMinor() == 0 && !hasOutstanding(); }

    public SplitTender start(UUID id, Method method, CurrencyUnit unit, long amountMinor) {
        Objects.requireNonNull(id);
        Objects.requireNonNull(method);
        if (!currency.equals(unit) || amountMinor <= 0 || amountMinor > remainingMinor()
                || hasOutstanding() || attempts.size() >= 20
                || attempts.stream().anyMatch(a -> a.id().equals(id))) {
            throw invalid();
        }
        var next = new ArrayList<>(attempts);
        next.add(new Attempt(id, method, amountMinor, Outcome.IN_FLIGHT, null));
        return new SplitTender(currency, totalMinor, next);
    }

    public SplitTender uncertain(UUID id) {
        var current = outstanding(id);
        if (current.outcome() != Outcome.IN_FLIGHT) throw invalid();
        return replace(current, Outcome.UNKNOWN, null);
    }

    /**
     * Evidence UUID is metadata, not proof. Future trusted adapters must
     * validate provider/physical cash evidence and exact amount/currency.
     * A partial approval or mismatch must stay unresolved, not become decline.
     */
    public SplitTender verify(UUID id, Outcome outcome, CurrencyUnit observedCurrency,
            long observedMinor, UUID evidenceId) {
        var current = outstanding(id);
        if (evidenceId == null || !currency.equals(observedCurrency)
                || attempts.stream().anyMatch(a -> evidenceId.equals(a.evidenceId()))
                || (outcome != Outcome.CONFIRMED && outcome != Outcome.DECLINED)
                || observedMinor != (outcome == Outcome.CONFIRMED ? current.requestedMinor() : 0)) {
            throw invalid();
        }
        return replace(current, outcome, evidenceId);
    }

    private Attempt outstanding(UUID id) {
        if (id == null || attempts.isEmpty()) throw invalid();
        var a = attempts.getLast();
        if (!id.equals(a.id()) ||
                (a.outcome() != Outcome.IN_FLIGHT && a.outcome() != Outcome.UNKNOWN)) throw invalid();
        return a;
    }

    private SplitTender replace(Attempt a, Outcome outcome, UUID evidenceId) {
        var next = new ArrayList<>(attempts);
        next.set(next.size()-1, new Attempt(a.id(), a.method(), a.requestedMinor(), outcome, evidenceId));
        return new SplitTender(currency, totalMinor, next);
    }

    private static IllegalStateException invalid() {
        return new IllegalStateException("Invalid proposed tender transition");
    }
}
