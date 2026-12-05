package com.fac.pos.sourcing.model;

import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission;
import com.fac.pos.sourcing.entity.SourcePolicyProposal;
import java.security.GeneralSecurityException;
import java.security.PublicKey;
import java.security.Signature;
import java.security.interfaces.EdECPublicKey;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * B3.7a offline signature-consistency check. All records/keys are supplied by
 * independently trusted infrastructure, NEVER request body/attachment fields.
 * A valid signature proves only control of a candidate private key; without
 * independently verified provider identity/custody/staging it grants nothing.
 * No Spring component, registry loader, HTTP API or source-policy activation.
 */
public final class ExternalEvidenceSignatureAssessment {
    public enum Outcome {
        SIGNATURE_VALID_ORIGIN_UNVERIFIED,
        DIGEST_NOT_MATCHED,
        STORED_EVIDENCE_MISMATCH,
        KEY_NOT_PROVISIONED,
        KEY_SCOPE_DENIED,
        KEY_REVOKED,
        KEY_WINDOW_DENIED,
        SIGNATURE_NOT_YET_VALID,
        SIGNATURE_EXPIRED,
        INVALID_SIGNATURE
    }

    /** Snapshot obtained from scoped immutable V51 and V49 persistence. */
    public record StoredEvidence(ExternalProviderEvidenceSubmission submission,
            SourcePolicyProposal proposal) {
        public StoredEvidence {
            Objects.requireNonNull(submission);
            Objects.requireNonNull(proposal);
        }

        boolean matches(SignedExternalEvidenceEnvelope envelope) {
            return submission.getStatus() == ExternalProviderEvidenceSubmission.Status.SUBMITTED_UNVERIFIED
                && proposal.getStatus() == SourcePolicyProposal.Status.PROPOSED_UNVERIFIED
                && proposal.getSourceType() == SourcePolicyProposal.SourceType.EXTERNAL
                && submission.getMerchantId().equals(proposal.getMerchantId())
                && submission.getStoreId().equals(proposal.getStoreId())
                && submission.getCapability() == proposal.getCapability()
                && submission.getProposalId().equals(proposal.getId())
                && submission.getProposalVersion() == proposal.getProposedVersion()
                && submission.getProviderKey().equals(proposal.getProviderKey())
                && submission.getMerchantId().equals(envelope.merchantId())
                && submission.getStoreId().equals(envelope.storeId())
                && submission.getCapability() == envelope.capability()
                && submission.getProposalId().equals(envelope.proposalId())
                && submission.getProposalVersion() == envelope.proposalVersion()
                && submission.getId().equals(envelope.submissionId())
                && submission.getProviderKey().equals(envelope.providerKey())
                && submission.getKind() == envelope.kind()
                && submission.getContractVersion().equals(envelope.contractVersion())
                && submission.getDeclaredSha256().equals(envelope.declaredSha256())
                && submission.getCaseReference().equals(envelope.caseReference())
                && submission.getObservedAt().equals(envelope.observedAt())
                && submission.getExpiresAt().equals(envelope.evidenceExpiresAt());
        }
    }

    /** Pre-installed candidate key metadata is not issuer authorization. */
    public record CandidateKey(String keyId, PublicKey key, UUID merchantId,
            String providerKey, Set<SourcePolicyProposal.Capability> capabilities,
            Instant activeFrom, Instant activeUntil, Instant revokedAt) {
        public CandidateKey {
            Objects.requireNonNull(merchantId);
            Objects.requireNonNull(activeFrom);
            Objects.requireNonNull(activeUntil);
            if (keyId == null || !keyId.matches("[A-Za-z0-9._-]{1,80}")
                    || !(key instanceof EdECPublicKey ed)
                    || !"Ed25519".equals(ed.getParams().getName())
                    || providerKey == null || !providerKey.matches("[a-z][a-z0-9_-]{0,39}")
                    || capabilities == null || capabilities.isEmpty()
                    || capabilities.stream().anyMatch(Objects::isNull)
                    || !activeUntil.isAfter(activeFrom)
                    || (revokedAt != null && revokedAt.isBefore(activeFrom))) {
                throw new IllegalArgumentException("Invalid external candidate issuer key");
            }
            capabilities = Set.copyOf(capabilities);
        }
    }

    private final Clock clock;
    private final Map<String, CandidateKey> keys;

    public ExternalEvidenceSignatureAssessment(Clock clock, Collection<CandidateKey> preProvisioned) {
        this.clock = Objects.requireNonNull(clock);
        Objects.requireNonNull(preProvisioned);
        Map<String, CandidateKey> validated = new HashMap<>();
        for (CandidateKey key : preProvisioned) {
            Objects.requireNonNull(key);
            if (validated.putIfAbsent(key.keyId(), key) != null) {
                throw new IllegalArgumentException("Duplicate issuer candidate key ID");
            }
        }
        keys = Map.copyOf(validated);
    }

    /**
     * The digest outcome must come from independent B3.6 byte-level assessment
     * on the SAME immutable stored submission, not caller-submitted flags.
     * This primitive is intentionally not wired to a runtime approval service.
     */
    public Outcome inspect(StoredEvidence stored, SignedExternalEvidenceEnvelope envelope,
            byte[] signature, ExternalEvidenceDigestAssessment.Outcome digestOutcome) {
        Objects.requireNonNull(stored);
        Objects.requireNonNull(envelope);
        if (digestOutcome != ExternalEvidenceDigestAssessment.Outcome.CONTENT_HASH_MATCHED_UNATTESTED) {
            return Outcome.DIGEST_NOT_MATCHED;
        }
        if (!stored.matches(envelope)) {
            return Outcome.STORED_EVIDENCE_MISMATCH;
        }
        CandidateKey candidate = keys.get(envelope.issuerKeyId());
        if (candidate == null) return Outcome.KEY_NOT_PROVISIONED;
        if (!candidate.merchantId().equals(envelope.merchantId())
                || !candidate.providerKey().equals(envelope.providerKey())
                || !candidate.capabilities().contains(envelope.capability())) {
            return Outcome.KEY_SCOPE_DENIED;
        }
        Instant now = clock.instant();
        if (candidate.revokedAt() != null && !now.isBefore(candidate.revokedAt())) {
            return Outcome.KEY_REVOKED;
        }
        if (now.isBefore(candidate.activeFrom()) || !now.isBefore(candidate.activeUntil())
                || envelope.signedAt().isBefore(candidate.activeFrom())
                || envelope.signatureExpiresAt().isAfter(candidate.activeUntil())) {
            return Outcome.KEY_WINDOW_DENIED;
        }
        if (now.isBefore(envelope.signedAt()) || now.isBefore(envelope.observedAt())) {
            return Outcome.SIGNATURE_NOT_YET_VALID;
        }
        if (!now.isBefore(envelope.signatureExpiresAt())
                || !now.isBefore(envelope.evidenceExpiresAt())) {
            return Outcome.SIGNATURE_EXPIRED;
        }
        if (signature == null || signature.length != 64) return Outcome.INVALID_SIGNATURE;
        try {
            Signature verifier = Signature.getInstance("Ed25519");
            verifier.initVerify(candidate.key());
            verifier.update(envelope.canonicalBytes());
            return verifier.verify(signature)
                ? Outcome.SIGNATURE_VALID_ORIGIN_UNVERIFIED
                : Outcome.INVALID_SIGNATURE;
        } catch (GeneralSecurityException invalid) {
            return Outcome.INVALID_SIGNATURE;
        }
    }
}
