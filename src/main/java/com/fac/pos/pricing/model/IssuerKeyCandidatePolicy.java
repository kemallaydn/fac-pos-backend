package com.fac.pos.pricing.model;

import com.fac.pos.pricing.entity.InternalPricePolicyEvidenceSubmission.Category;
import com.fac.pos.pricing.model.DetachedEvidenceSignatureVerifier.Outcome;
import com.fac.pos.pricing.model.DetachedEvidenceSignatureVerifier.PreProvisionedKey;
import java.security.PublicKey;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Deny-by-default OFFLINE key candidate guard, not an official issuer trust
 * authority. A manually provisioned public key can be controlled and tested
 * here, but who actually owns that key has NOT been independently certified.
 *
 * Deliberately no Spring bean, web endpoint, persistent policy or key loader:
 * this helper cannot be reached from public requests or pricing readiness.
 */
public final class IssuerKeyCandidatePolicy {
    public enum Decision {
        SIGNATURE_VALID_POLICY_UNVERIFIED,
        CLAIM_SNAPSHOT_MISMATCH,
        KEY_NOT_PROVISIONED,
        KEY_SCOPE_DENIED,
        KEY_REVOKED,
        KEY_WINDOW_DENIED,
        INVALID_SIGNATURE,
        SIGNATURE_NOT_YET_VALID,
        SIGNATURE_EXPIRED
    }

    /** V39/V41 read by a trusted scoped repository, never from request JSON. */
    public record StoredClaim(UUID merchantId, UUID storeId, UUID claimId,
            long draftVersion, Category category, String sha256Fingerprint) {
        public StoredClaim {
            Objects.requireNonNull(merchantId);
            Objects.requireNonNull(storeId);
            Objects.requireNonNull(claimId);
            Objects.requireNonNull(category);
            if (draftVersion < 0 || sha256Fingerprint == null
                    || !sha256Fingerprint.matches("[0-9a-f]{64}")) {
                throw new IllegalArgumentException("Invalid stored evidence snapshot");
            }
        }

        boolean matches(SignedEvidenceEnvelope envelope) {
            return merchantId.equals(envelope.merchantId())
                && storeId.equals(envelope.storeId())
                && claimId.equals(envelope.claimId())
                && draftVersion == envelope.draftVersion()
                && category == envelope.category()
                && sha256Fingerprint.equals(envelope.sha256Fingerprint());
        }
    }

    /**
     * Candidate key configured solely by a separate, non-request-controlled
     * deployment source. The key/metadata alone do NOT prove an official issuer.
     * The immutable category scope is a local DENIAL constraint, not permission
     * to change fiscal or price policy.
     */
    public record Candidate(String keyId, PublicKey key, UUID merchantId,
            Set<Category> categories, Instant activeFrom, Instant activeUntil,
            Instant revokedAt) {
        public Candidate {
            Objects.requireNonNull(merchantId);
            Objects.requireNonNull(activeFrom);
            Objects.requireNonNull(activeUntil);
            new PreProvisionedKey(keyId, key);
            if (categories == null || categories.isEmpty()
                    || categories.stream().anyMatch(Objects::isNull)
                    || !activeUntil.isAfter(activeFrom)
                    || (revokedAt != null && revokedAt.isBefore(activeFrom))) {
                throw new IllegalArgumentException("Invalid candidate key policy");
            }
            categories = Set.copyOf(categories);
        }
    }

    private final Clock clock;
    private final DetachedEvidenceSignatureVerifier verifier;
    private final Map<String, Candidate> candidates;

    /**
     * Empty catalog is the safe default. Reject duplicate IDs rather than
     * silently selecting an attacker-provisioned replacement public key.
     */
    public IssuerKeyCandidatePolicy(Clock clock, Collection<Candidate> provisioned) {
        this.clock = Objects.requireNonNull(clock);
        this.verifier = new DetachedEvidenceSignatureVerifier(clock);
        Objects.requireNonNull(provisioned);
        Map<String, Candidate> checked = new HashMap<>();
        for (Candidate candidate : provisioned) {
            Objects.requireNonNull(candidate);
            if (checked.putIfAbsent(candidate.keyId(), candidate) != null) {
                throw new IllegalArgumentException("Duplicate issuer candidate key ID");
            }
        }
        this.candidates = Map.copyOf(checked);
    }

    /**
     * Does NOT accept caller public keys or issuer-approval flags.
     * A cryptographically valid signature STILL means policy UNVERIFIED.
     * No result grants legal VAT, units, currency or sellable pricing.
     */
    public Decision evaluate(StoredClaim trustedDbClaim, SignedEvidenceEnvelope envelope,
            byte[] detachedSignature) {
        Objects.requireNonNull(trustedDbClaim);
        Objects.requireNonNull(envelope);
        if (!trustedDbClaim.matches(envelope)) return Decision.CLAIM_SNAPSHOT_MISMATCH;
        Candidate candidate = candidates.get(envelope.issuerKeyId());
        if (candidate == null) return Decision.KEY_NOT_PROVISIONED;
        if (!candidate.merchantId().equals(trustedDbClaim.merchantId())
                || !candidate.categories().contains(trustedDbClaim.category())) {
            return Decision.KEY_SCOPE_DENIED;
        }
        Instant now = clock.instant();
        if (candidate.revokedAt() != null && !now.isBefore(candidate.revokedAt())) {
            return Decision.KEY_REVOKED;
        }
        if (now.isBefore(candidate.activeFrom())
                || !now.isBefore(candidate.activeUntil())
                || envelope.issuedAt().isBefore(candidate.activeFrom())
                || envelope.expiresAt().isAfter(candidate.activeUntil())) {
            return Decision.KEY_WINDOW_DENIED;
        }
        Outcome result = verifier.check(envelope, detachedSignature,
            new PreProvisionedKey(candidate.keyId(), candidate.key()));
        return switch (result) {
            case SIGNATURE_VALID_POLICY_UNVERIFIED ->
                Decision.SIGNATURE_VALID_POLICY_UNVERIFIED;
            case NOT_YET_VALID -> Decision.SIGNATURE_NOT_YET_VALID;
            case EXPIRED -> Decision.SIGNATURE_EXPIRED;
            case INVALID_SIGNATURE, KEY_UNAVAILABLE, KEY_ID_MISMATCH ->
                Decision.INVALID_SIGNATURE;
        };
    }
}
