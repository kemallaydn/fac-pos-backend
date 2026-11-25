package com.fac.pos.synchronization.port;

import com.fac.pos.synchronization.port.ProviderReferenceAttestation.Kind;
import com.fac.pos.synchronization.port.ProviderReferenceAttestation.ReferenceScope;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Proposed trusted LOCAL verifier of provider-origin evidence. No network I/O.
 * Must verify signature/authenticated provenance, issuer, transaction reference,
 * immutable binding, status and observation time. Never trust mobile claims.
 * No real implementation is registered; empty means no usable evidence.
 */
public interface ProviderStatusAttestation {
    enum Observation { CAPTURED, DECLINED, RECORDED, REJECTED, PENDING }
    record Binding(ReferenceScope scope, Kind kind, UUID bindingId,
                   String issuer, String referenceHmacSha256) {}
    record VerifiedStatus(Binding binding, Observation observation,
                          String evidenceSha256, Instant observedAt) {}
    Optional<VerifiedStatus> verify(Binding expected, String opaqueEvidence);
}
