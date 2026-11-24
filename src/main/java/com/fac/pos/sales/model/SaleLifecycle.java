package com.fac.pos.sales.model;

import java.util.Objects;

/**
 * PROPOSED domain transition model, deliberately disconnected from HTTP,
 * persistence and provider SDKs. A VERIFIED event names the evidence that a
 * future trusted server adapter must supply; the event itself is not evidence.
 * This model represents a single fully funded payment, not split tenders.
 */
public final class SaleLifecycle {
    public enum Outcome { NOT_STARTED, IN_FLIGHT, UNKNOWN, CONFIRMED, REJECTED }
    public enum Event {
        START_PAYMENT, PAYMENT_UNKNOWN, VERIFIED_FULL_PAYMENT, VERIFIED_PAYMENT_DECLINED,
        START_RECORDING, RECORDING_UNKNOWN, VERIFIED_RECORDED, VERIFIED_RECORDING_REJECTED,
        START_RECEIPT, RECEIPT_UNKNOWN, VERIFIED_RECEIPT_ISSUED, VERIFIED_RECEIPT_REJECTED,
        START_SYNC, SYNC_UNKNOWN, VERIFIED_SYNCED, VERIFIED_SYNC_REJECTED
    }
    public enum Phase {
        AWAITING_PAYMENT, PAYMENT_IN_PROGRESS, PAYMENT_DECLINED,
        AWAITING_RECORDING, RECORDING_IN_PROGRESS,
        AWAITING_RECEIPT, RECEIPT_IN_PROGRESS,
        AWAITING_SYNC, SYNC_IN_PROGRESS, RECONCILIATION_REQUIRED, COMPLETE
    }

    private final Outcome payment;
    private final Outcome recording;
    private final Outcome receipt;
    private final Outcome sync;

    private SaleLifecycle(Outcome payment, Outcome recording, Outcome receipt, Outcome sync) {
        this.payment = payment;
        this.recording = recording;
        this.receipt = receipt;
        this.sync = sync;
    }

    public static SaleLifecycle initial() {
        return new SaleLifecycle(Outcome.NOT_STARTED, Outcome.NOT_STARTED,
            Outcome.NOT_STARTED, Outcome.NOT_STARTED);
    }

    /** Only a validated durable split funding seal may seed this downstream state. */
    public static SaleLifecycle fundedFromSplitTender() {
        return new SaleLifecycle(Outcome.CONFIRMED, Outcome.NOT_STARTED,
            Outcome.NOT_STARTED, Outcome.NOT_STARTED);
    }

    public Outcome payment() { return payment; }
    public Outcome recording() { return recording; }
    public Outcome receipt() { return receipt; }
    public Outcome sync() { return sync; }

    /** Returns a new state; rejects illegal, duplicate and out-of-order transitions. */
    public SaleLifecycle advance(Event event) {
        Objects.requireNonNull(event, "Lifecycle event required");
        return switch (event) {
            case START_PAYMENT -> withPayment(start(payment, true));
            case PAYMENT_UNKNOWN -> withPayment(uncertain(payment));
            case VERIFIED_FULL_PAYMENT -> withPayment(verified(payment, Outcome.CONFIRMED));
            case VERIFIED_PAYMENT_DECLINED -> withPayment(verified(payment, Outcome.REJECTED));
            case START_RECORDING -> withRecording(start(recording, payment == Outcome.CONFIRMED));
            case RECORDING_UNKNOWN -> withRecording(uncertain(recording));
            case VERIFIED_RECORDED -> withRecording(verified(recording, Outcome.CONFIRMED));
            case VERIFIED_RECORDING_REJECTED -> withRecording(verified(recording, Outcome.REJECTED));
            case START_RECEIPT -> withReceipt(start(receipt, recording == Outcome.CONFIRMED));
            case RECEIPT_UNKNOWN -> withReceipt(uncertain(receipt));
            case VERIFIED_RECEIPT_ISSUED -> withReceipt(verified(receipt, Outcome.CONFIRMED));
            case VERIFIED_RECEIPT_REJECTED -> withReceipt(verified(receipt, Outcome.REJECTED));
            case START_SYNC -> withSync(start(sync, receipt == Outcome.CONFIRMED));
            case SYNC_UNKNOWN -> withSync(uncertain(sync));
            case VERIFIED_SYNCED -> withSync(verified(sync, Outcome.CONFIRMED));
            case VERIFIED_SYNC_REJECTED -> withSync(verified(sync, Outcome.REJECTED));
        };
    }

    public Phase phase() {
        if (payment == Outcome.UNKNOWN || recording == Outcome.UNKNOWN
                || receipt == Outcome.UNKNOWN || sync == Outcome.UNKNOWN
                || recording == Outcome.REJECTED || receipt == Outcome.REJECTED
                || sync == Outcome.REJECTED) {
            return Phase.RECONCILIATION_REQUIRED;
        }
        if (payment == Outcome.REJECTED) return Phase.PAYMENT_DECLINED;
        if (payment == Outcome.NOT_STARTED) return Phase.AWAITING_PAYMENT;
        if (payment == Outcome.IN_FLIGHT) return Phase.PAYMENT_IN_PROGRESS;
        if (recording == Outcome.NOT_STARTED) return Phase.AWAITING_RECORDING;
        if (recording == Outcome.IN_FLIGHT) return Phase.RECORDING_IN_PROGRESS;
        if (receipt == Outcome.NOT_STARTED) return Phase.AWAITING_RECEIPT;
        if (receipt == Outcome.IN_FLIGHT) return Phase.RECEIPT_IN_PROGRESS;
        if (sync == Outcome.NOT_STARTED) return Phase.AWAITING_SYNC;
        if (sync == Outcome.IN_FLIGHT) return Phase.SYNC_IN_PROGRESS;
        return Phase.COMPLETE;
    }

    private static Outcome start(Outcome current, boolean prerequisite) {
        if (!prerequisite || current != Outcome.NOT_STARTED) throw invalid();
        return Outcome.IN_FLIGHT;
    }

    private static Outcome uncertain(Outcome current) {
        if (current != Outcome.IN_FLIGHT) throw invalid();
        return Outcome.UNKNOWN;
    }

    private static Outcome verified(Outcome current, Outcome result) {
        if (current != Outcome.IN_FLIGHT && current != Outcome.UNKNOWN) throw invalid();
        return result;
    }

    private SaleLifecycle withPayment(Outcome value) {
        return new SaleLifecycle(value, recording, receipt, sync);
    }
    private SaleLifecycle withRecording(Outcome value) {
        return new SaleLifecycle(payment, value, receipt, sync);
    }
    private SaleLifecycle withReceipt(Outcome value) {
        return new SaleLifecycle(payment, recording, value, sync);
    }
    private SaleLifecycle withSync(Outcome value) {
        return new SaleLifecycle(payment, recording, receipt, value);
    }

    private static IllegalStateException invalid() {
        return new IllegalStateException("Illegal sale lifecycle transition");
    }
}
