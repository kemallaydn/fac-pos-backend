package com.fac.pos.pricing.model;

import java.security.GeneralSecurityException;
import java.security.PublicKey;
import java.security.Signature;
import java.security.interfaces.EdECPublicKey;
import java.time.Clock;
import java.util.Objects;

/**
 * Cryptographic consistency ONLY. This pure primitive is NOT an issuer trust
 * registry, not a service bean, not a document-ingress route and cannot remove
 * B1.8b pricing BLOCKED reasons.
 */
public final class DetachedEvidenceSignatureVerifier {
    public enum Outcome {
        SIGNATURE_VALID_POLICY_UNVERIFIED,
        INVALID_SIGNATURE,
        KEY_UNAVAILABLE,
        KEY_ID_MISMATCH,
        NOT_YET_VALID,
        EXPIRED
    }

    /**
     * Must be constructed by a separate, independently vetted server-side
     * trust anchor source. NEVER use a key provided alongside a request or
     * a document to infer issuer authority. No such trusted source ships here.
     */
    public record PreProvisionedKey(String keyId, PublicKey key) {
        public PreProvisionedKey {
            if (keyId == null || !keyId.matches("[A-Za-z0-9._-]{1,80}")
                    || !(key instanceof EdECPublicKey edKey)
                    || !"Ed25519".equals(edKey.getParams().getName())) {
                throw new IllegalArgumentException("Ed25519 public key required");
            }
        }
    }

    private final Clock clock;

    public DetachedEvidenceSignatureVerifier(Clock clock) {
        this.clock = Objects.requireNonNull(clock);
    }

    /**
     * Signature validity only under a key supplied by independently
     * authenticated infrastructure. Even VALID means policy UNVERIFIED.
     */
    public Outcome check(SignedEvidenceEnvelope envelope,
            byte[] detachedSignature, PreProvisionedKey vettedKey) {
        Objects.requireNonNull(envelope);
        if (vettedKey == null) return Outcome.KEY_UNAVAILABLE;
        if (!vettedKey.keyId().equals(envelope.issuerKeyId())) {
            return Outcome.KEY_ID_MISMATCH;
        }
        var now = clock.instant();
        if (now.isBefore(envelope.issuedAt())) return Outcome.NOT_YET_VALID;
        if (!now.isBefore(envelope.expiresAt())) return Outcome.EXPIRED;
        if (detachedSignature == null || detachedSignature.length != 64) {
            return Outcome.INVALID_SIGNATURE;
        }
        try {
            var verifier = Signature.getInstance("Ed25519");
            verifier.initVerify(vettedKey.key());
            verifier.update(envelope.canonicalBytes());
            return verifier.verify(detachedSignature)
                ? Outcome.SIGNATURE_VALID_POLICY_UNVERIFIED
                : Outcome.INVALID_SIGNATURE;
        } catch (GeneralSecurityException malformed) {
            // Neither provider exception messages nor keys belong in logs/DTOs.
            return Outcome.INVALID_SIGNATURE;
        }
    }
}
