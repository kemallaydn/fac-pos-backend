package com.fac.pos.sourcing.model;

import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission;
import com.fac.pos.sourcing.entity.SourcePolicyProposal;
import com.fac.pos.sourcing.port.ExternalEvidenceArtifactPort.ArtifactKey;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * B3.7b offline candidate custody snapshot consistency. NOT an object store,
 * externally verified chain of custody, issuer authority, or production gate.
 * Inputs must be supplied by independently trusted repository/storage adapters;
 * never accept a manifest from client JSON as authenticated storage evidence.
 */
public final class ExternalEvidenceCustodyAssessment {
    private ExternalEvidenceCustodyAssessment() {}

    public enum Outcome {
        CUSTODY_METADATA_MATCHED_UNATTESTED,
        SOURCE_SCOPE_MISMATCH,
        ARTIFACT_SCOPE_MISMATCH,
        OBJECT_NOT_IMMUTABLE,
        OBJECT_METADATA_INVALID,
        STORAGE_DIGEST_MISMATCH,
        STORAGE_LENGTH_INVALID,
        SUBMITTER_NOT_INDEPENDENT,
        RETENTION_NOT_COVERED,
        EVIDENCE_EXPIRED
    }

    /**
     * Backend-generated opaque object ID, locked store version and metadata.
     * Identity/version are NOT user-defined paths, remote URLs or credentials.
     */
    public record CandidateManifest(ArtifactKey origin, UUID objectId,
            String immutableVersionId, String storageSha256, long contentLength,
            UUID ingestedBy, Instant storedAt, Instant retainedUntil,
            boolean immutableVersionLocked) {
        public CandidateManifest {
            Objects.requireNonNull(origin);
            Objects.requireNonNull(objectId);
            Objects.requireNonNull(ingestedBy);
            Objects.requireNonNull(storedAt);
            Objects.requireNonNull(retainedUntil);
        }
    }

    /** Only comparisons, no persistence, no open/read and no approval flags. */
    public static Outcome inspect(ExternalProviderEvidenceSubmission submission,
            SourcePolicyProposal proposal, ArtifactKey requested,
            CandidateManifest candidate, Clock clock) {
        Objects.requireNonNull(submission);
        Objects.requireNonNull(proposal);
        Objects.requireNonNull(requested);
        Objects.requireNonNull(clock);
        if (submission.getStatus() != ExternalProviderEvidenceSubmission.Status.SUBMITTED_UNVERIFIED
                || proposal.getStatus() != SourcePolicyProposal.Status.PROPOSED_UNVERIFIED
                || proposal.getSourceType() != SourcePolicyProposal.SourceType.EXTERNAL
                || !submission.getMerchantId().equals(proposal.getMerchantId())
                || !submission.getStoreId().equals(proposal.getStoreId())
                || submission.getCapability() != proposal.getCapability()
                || !submission.getProposalId().equals(proposal.getId())
                || submission.getProposalVersion() != proposal.getProposedVersion()
                || !submission.getProviderKey().equals(proposal.getProviderKey())) {
            return Outcome.SOURCE_SCOPE_MISMATCH;
        }
        ArtifactKey exact = new ArtifactKey(submission.getMerchantId(),
            submission.getStoreId(), submission.getCapability(),
            submission.getProposalId(), submission.getProposalVersion(),
            submission.getId(), submission.getProviderKey(), submission.getDeclaredSha256());
        if (!exact.equals(requested) || candidate == null
                || !requested.equals(candidate.origin())) {
            return Outcome.ARTIFACT_SCOPE_MISMATCH;
        }
        if (!candidate.immutableVersionLocked()) return Outcome.OBJECT_NOT_IMMUTABLE;
        if (candidate.immutableVersionId() == null
                || !candidate.immutableVersionId().matches("[A-Za-z0-9_-]{16,128}")
                || candidate.storageSha256() == null
                || !candidate.storageSha256().matches("[0-9a-f]{64}")
                || candidate.storedAt().isBefore(submission.getObservedAt())
                || candidate.storedAt().isAfter(clock.instant())
                || !candidate.retainedUntil().isAfter(candidate.storedAt())) {
            return Outcome.OBJECT_METADATA_INVALID;
        }
        if (!candidate.storageSha256().equals(submission.getDeclaredSha256())) {
            return Outcome.STORAGE_DIGEST_MISMATCH;
        }
        if (candidate.contentLength() <= 0
                || candidate.contentLength() > ExternalEvidenceDigestAssessment.MAX_CONTENT_BYTES) {
            return Outcome.STORAGE_LENGTH_INVALID;
        }
        if (candidate.ingestedBy().equals(submission.getSubmittedBy())) {
            return Outcome.SUBMITTER_NOT_INDEPENDENT;
        }
        if (candidate.retainedUntil().isBefore(submission.getExpiresAt())) {
            return Outcome.RETENTION_NOT_COVERED;
        }
        Instant now = clock.instant();
        if (now.isBefore(submission.getObservedAt())
                || !now.isBefore(submission.getExpiresAt())) {
            return Outcome.EVIDENCE_EXPIRED;
        }
        return Outcome.CUSTODY_METADATA_MATCHED_UNATTESTED;
    }
}
