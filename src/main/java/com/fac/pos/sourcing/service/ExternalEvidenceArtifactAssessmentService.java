package com.fac.pos.sourcing.service;

import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission;
import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission.Status;
import com.fac.pos.sourcing.entity.SourcePolicyProposal;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.SourceType;
import com.fac.pos.sourcing.model.ExternalEvidenceDigestAssessment;
import com.fac.pos.sourcing.model.ExternalEvidenceDigestAssessment.Outcome;
import com.fac.pos.sourcing.port.ExternalEvidenceArtifactPort;
import com.fac.pos.sourcing.port.ExternalEvidenceArtifactPort.ArtifactKey;
import com.fac.pos.sourcing.repository.ExternalProviderEvidenceSubmissionRepository;
import com.fac.pos.sourcing.repository.SourcePolicyProposalRepository;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Non-authoritative B3.6 evidence byte comparison for exact V51 metadata.
 * Intentionally has NO production ExternalEvidenceArtifactPort implementation:
 * enabling this separately default-OFF service without audited artifact
 * storage fails application startup, rather than trusting caller bytes/URLs.
 * Even matching bytes cannot certify external provider identity or readiness.
 */
@Service
@ConditionalOnProperty(prefix = "fac.pos.sources",
    name = "external-artifact-digest-assessment-enabled", havingValue = "true")
public class ExternalEvidenceArtifactAssessmentService {
    private final PosAuthorizationService authorization;
    private final ExternalProviderEvidenceSubmissionRepository submissions;
    private final SourcePolicyProposalRepository proposals;
    private final ExternalEvidenceArtifactPort artifacts;
    private final Clock clock;

    @Autowired
    public ExternalEvidenceArtifactAssessmentService(
            PosAuthorizationService authorization,
            ExternalProviderEvidenceSubmissionRepository submissions,
            SourcePolicyProposalRepository proposals,
            ExternalEvidenceArtifactPort artifacts) {
        this(authorization, submissions, proposals, artifacts, Clock.systemUTC());
    }

    ExternalEvidenceArtifactAssessmentService(
            PosAuthorizationService authorization,
            ExternalProviderEvidenceSubmissionRepository submissions,
            SourcePolicyProposalRepository proposals,
            ExternalEvidenceArtifactPort artifacts, Clock clock) {
        this.authorization = Objects.requireNonNull(authorization);
        this.submissions = Objects.requireNonNull(submissions);
        this.proposals = Objects.requireNonNull(proposals);
        this.artifacts = Objects.requireNonNull(artifacts);
        this.clock = Objects.requireNonNull(clock);
    }

    /**
     * Read-only, independent OWNER check. Nothing is saved, approved, signed,
     * routed, priced, reserved, committed, charged or automatically retried.
     */
    @Transactional(readOnly = true)
    public Assessment inspect(String verifiedActor, UUID merchantId, UUID storeId,
            UUID submissionId) {
        if (merchantId == null || storeId == null || submissionId == null) {
            throw new IllegalArgumentException("Missing external artifact assessment scope");
        }
        var viewer = authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        if (viewer.role() != MerchantRole.OWNER) {
            throw new AccessDeniedException("Only OWNER may assess declared evidence digest");
        }
        var submission = submissions.findByIdAndMerchantIdAndStoreIdAndStatus(
            submissionId, merchantId, storeId, Status.SUBMITTED_UNVERIFIED)
            .orElseThrow(() -> new NoSuchElementException("Declared evidence metadata unavailable"));
        validateSubmission(submission, merchantId, storeId, submissionId);
        // Human claiming the original digest cannot self-attest its own bytes.
        if (viewer.userId().equals(submission.getSubmittedBy())) {
            throw new AccessDeniedException("Independent evidence assessor OWNER required");
        }

        var candidate = proposals.findByIdAndMerchantIdAndStoreIdAndStatus(
            submission.getProposalId(), merchantId, storeId,
            SourcePolicyProposal.Status.PROPOSED_UNVERIFIED)
            .orElseThrow(() -> new NoSuchElementException("External source candidate unavailable"));
        if (!merchantId.equals(candidate.getMerchantId())
                || !storeId.equals(candidate.getStoreId())
                || !submission.getProposalId().equals(candidate.getId())
                || candidate.getStatus() != SourcePolicyProposal.Status.PROPOSED_UNVERIFIED
                || candidate.getSourceType() != SourceType.EXTERNAL
                || candidate.getCapability() != submission.getCapability()
                || candidate.getProposedVersion() != submission.getProposalVersion()
                || !submission.getProviderKey().equals(candidate.getProviderKey())) {
            throw new IllegalStateException("External evidence candidate/provider scope mismatch");
        }
        try {
            SourcePolicyProposal.validate(candidate.getCapability(),
                candidate.getSourceType(), candidate.getProviderKey(),
                candidate.getProposedVersion(), candidate.getEffectiveFrom(),
                candidate.getEffectiveUntil());
        } catch (IllegalArgumentException invalid) {
            throw new IllegalStateException("Invalid external evidence candidate", invalid);
        }

        Instant now = clock.instant();
        if (now.isBefore(submission.getObservedAt())
                || !now.isBefore(submission.getExpiresAt())) {
            return receipt(submission, OutcomeKind.DECLARED_WINDOW_INVALID);
        }

        var key = new ArtifactKey(merchantId, storeId, submission.getCapability(),
            submission.getProposalId(), submission.getProposalVersion(),
            submissionId, submission.getProviderKey(), submission.getDeclaredSha256());
        try {
            var optionalArtifact = artifacts.open(key);
            if (optionalArtifact == null || optionalArtifact.isEmpty()) {
                return receipt(submission, OutcomeKind.ARTIFACT_NOT_AVAILABLE);
            }
            var artifact = optionalArtifact.get();
            if (artifact == null) {
                return receipt(submission, OutcomeKind.ARTIFACT_NOT_AVAILABLE);
            }
            if (!key.equals(artifact.origin())) {
                // The wrong origin MUST be rejected without reading its contents.
                try {
                    artifact.bytes().close();
                } catch (IOException closeFailure) {
                    // A denial must not become a false digest match.
                }
                return receipt(submission, OutcomeKind.ARTIFACT_ORIGIN_MISMATCH);
            }
            Outcome digestOutcome = ExternalEvidenceDigestAssessment.compare(
                artifact.bytes(), submission.getDeclaredSha256());
            return receipt(submission, switch (digestOutcome) {
                case CONTENT_HASH_MATCHED_UNATTESTED -> OutcomeKind.CONTENT_HASH_MATCHED_UNATTESTED;
                case DIGEST_MISMATCH, LENGTH_MISMATCH -> OutcomeKind.DIGEST_MISMATCH;
                case EMPTY_ARTIFACT -> OutcomeKind.EMPTY_ARTIFACT;
                case SIZE_LIMIT_EXCEEDED -> OutcomeKind.SIZE_LIMIT_EXCEEDED;
                case READ_FAILED -> OutcomeKind.ARTIFACT_READ_FAILED;
            });
        } catch (IOException | UncheckedIOException storageError) {
            return receipt(submission, OutcomeKind.ARTIFACT_READ_FAILED);
        }
    }

    private static void validateSubmission(ExternalProviderEvidenceSubmission row,
            UUID merchantId, UUID storeId, UUID submissionId) {
        if (row == null || !submissionId.equals(row.getId())
                || !merchantId.equals(row.getMerchantId())
                || !storeId.equals(row.getStoreId())
                || row.getStatus() != Status.SUBMITTED_UNVERIFIED
                || row.getCapability() == null || row.getProposalId() == null
                || row.getSubmittedBy() == null
                || row.getProposalVersion() < 1
                || row.getProposalVersion() > SourcePolicyProposal.MAX_VERSION) {
            throw new IllegalStateException("Untrusted provider evidence metadata scope");
        }
        try {
            ExternalProviderEvidenceSubmission.validate(row.getKind(), row.getProviderKey(),
                row.getContractVersion(), row.getDeclaredSha256(),
                row.getCaseReference(), row.getObservedAt(), row.getExpiresAt());
        } catch (IllegalArgumentException invalid) {
            throw new IllegalStateException("Invalid provider evidence metadata", invalid);
        }
    }

    private static Assessment receipt(ExternalProviderEvidenceSubmission row, OutcomeKind outcome) {
        return new Assessment(row.getId(), row.getMerchantId(), row.getStoreId(),
            row.getProposalId(), row.getProposalVersion(), outcome,
            Verdict.UNVERIFIED_NOT_ADMISSIBLE, false, false, false, false);
    }

    public enum OutcomeKind {
        CONTENT_HASH_MATCHED_UNATTESTED,
        DIGEST_MISMATCH,
        EMPTY_ARTIFACT,
        SIZE_LIMIT_EXCEEDED,
        ARTIFACT_READ_FAILED,
        ARTIFACT_NOT_AVAILABLE,
        ARTIFACT_ORIGIN_MISMATCH,
        DECLARED_WINDOW_INVALID
    }

    public enum Verdict { UNVERIFIED_NOT_ADMISSIBLE }

    public record Assessment(UUID submissionId, UUID merchantId, UUID storeId,
        UUID proposalId, long proposalVersion, OutcomeKind outcome, Verdict verdict,
        boolean sourceSwitchAllowed, boolean quoteAllowed,
        boolean stockCommitAllowed, boolean paymentAllowed) {}
}
