package com.fac.pos.synchronization.service;

/** Generic immutable reference conflict; never leak provider reference details. */
public final class ProviderReferenceConflictException extends IllegalStateException {
    public ProviderReferenceConflictException() {
        super("Verified provider reference conflicts with a previously recorded binding");
    }
}
