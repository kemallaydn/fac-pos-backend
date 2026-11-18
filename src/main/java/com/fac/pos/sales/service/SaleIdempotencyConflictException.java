package com.fac.pos.sales.service;

/** Generic conflict: never disclose another terminal's document fingerprint. */
public final class SaleIdempotencyConflictException extends IllegalStateException {
    public SaleIdempotencyConflictException() {
        super("Sale transaction identifier is already reserved for different content or scope");
    }
}
