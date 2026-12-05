package com.fac.pos.sourcing.service;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission;
import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission.Kind;
import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission.Status;
import com.fac.pos.sourcing.entity.SourcePolicyProposal;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.SourceType;
import com.fac.pos.sourcing.repository.ExternalProviderEvidenceSubmissionRepository;
import com.fac.pos.sourcing.repository.SourcePolicyProposalRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * B3.5a: Stores only DECLARED, UNVERIFIED digest metadata. A claimant-supplied
 * SHA-256 is not an inspected/verified document, credential, signed attestation,
 * staging test or provider certification. Never grants active source authority.
 */
@Service
@ConditionalOnProperty(prefix = "fac.pos.sources",
    name = "external-evidence-intake-enabled", havingValue = "true")
public class ExternalProviderEvidenceSubmissionService {
    private final PosAuthorizationService authorization;
    private final SourcePolicyProposalRepository proposals;
    private final ExternalProviderEvidenceSubmissionRepository submissions;
    private final PosAuditService audit;
    private final Clock clock;

    @Autowired
    public ExternalProviderEvidenceSubmissionService(
            PosAuthorizationService authorization,
            SourcePolicyProposalRepository proposals,
            ExternalProviderEvidenceSubmissionRepository submissions,
            PosAuditService audit) {
        this(authorization, proposals, submissions, audit, Clock.systemUTC());
    }

    ExternalProviderEvidenceSubmissionService(
            PosAuthorizationService authorization,
            SourcePolicyProposalRepository proposals,
            ExternalProviderEvidenceSubmissionRepository submissions,
            PosAuditService audit, Clock clock) {
        this.authorization = Objects.requireNonNull(authorization);
        this.proposals = Objects.requireNonNull(proposals);
        this.submissions = Objects.requireNonNull(submissions);
        this.audit = Objects.requireNonNull(audit);
        this.clock = Objects.requireNonNull(clock);
    }

    /**
     * This is not a file upload. No URLs, raw fixtures, credentials or secrets.
     * The backend does NOT compute the digest or verify the claimed artifact.
     */
    @Transactional
    public Receipt submitUnverified(String verifiedActor,
            UUID merchantId, UUID storeId, UUID proposalId, long proposalVersion,
            String claimedProviderKey, Kind kind, String contractVersion,
            String declaredSha256, String caseReference,
            Instant observedAt, Instant expiresAt) {
        requireScope(merchantId, storeId, proposalId);
        if (proposalVersion < 1 || proposalVersion > SourcePolicyProposal.MAX_VERSION) {
            throw new IllegalArgumentException("Invalid external candidate version");
        }
        ExternalProviderEvidenceSubmission.validate(kind, claimedProviderKey,
            contractVersion, declaredSha256, caseReference, observedAt, expiresAt);
        var actor = requireOwner(verifiedActor, merchantId, storeId);
        Instant now = clock.instant();
        if (observedAt.isAfter(now) || !expiresAt.isAfter(now)) {
            throw new IllegalArgumentException("Evidence must be within declared time window");
        }
        var candidate = proposals.findByIdAndMerchantIdAndStoreIdAndStatus(
            proposalId, merchantId, storeId,
            SourcePolicyProposal.Status.PROPOSED_UNVERIFIED)
            .orElseThrow(() -> new NoSuchElementException("Source policy candidate unavailable"));
        if (!merchantId.equals(candidate.getMerchantId())
                || !storeId.equals(candidate.getStoreId())
                || !proposalId.equals(candidate.getId())
                || candidate.getStatus() != SourcePolicyProposal.Status.PROPOSED_UNVERIFIED
                || candidate.getSourceType() != SourceType.EXTERNAL
                || !claimedProviderKey.equals(candidate.getProviderKey())
                || proposalVersion != candidate.getProposedVersion()) {
            throw new IllegalStateException("Evidence does not match exact EXTERNAL candidate");
        }
        SourcePolicyProposal.validate(candidate.getCapability(), candidate.getSourceType(),
            candidate.getProviderKey(), candidate.getProposedVersion(),
            candidate.getEffectiveFrom(), candidate.getEffectiveUntil());

        var input = new ExternalProviderEvidenceSubmission(UUID.randomUUID(),
            merchantId, storeId, candidate.getCapability(), proposalId, proposalVersion,
            claimedProviderKey, kind, contractVersion, declaredSha256, caseReference,
            observedAt, expiresAt, actor.userId(), now);
        var saved = submissions.saveAndFlush(input);
        audit.record(merchantId, storeId, null, actor.userId(),
            "EXTERNAL_EVIDENCE_METADATA_SUBMITTED", saved.getId(), null);
        return receipt(saved, merchantId, storeId, proposalId);
    }

    /** Read only immutable historical metadata, never provider readiness. */
    @Transactional(readOnly = true)
    public Receipt read(String verifiedActor, UUID merchantId, UUID storeId, UUID submissionId) {
        requireScope(merchantId, storeId, submissionId);
        requireOwner(verifiedActor, merchantId, storeId);
        var value = submissions.findByIdAndMerchantIdAndStoreIdAndStatus(
            submissionId, merchantId, storeId, Status.SUBMITTED_UNVERIFIED)
            .orElseThrow(() -> new NoSuchElementException("Evidence metadata unavailable"));
        if (!submissionId.equals(value.getId())) {
            throw new IllegalStateException("Inconsistent evidence submission identity");
        }
        return receipt(value, merchantId, storeId, value.getProposalId());
    }

    @Transactional(readOnly = true)
    public Page list(String verifiedActor, UUID merchantId, UUID storeId,
            UUID proposalId, int page, int limit) {
        requireScope(merchantId, storeId, proposalId);
        if (page < 0 || page > 1000 || limit < 1 || limit > 50) {
            throw new IllegalArgumentException("Invalid external evidence history page");
        }
        requireOwner(verifiedActor, merchantId, storeId);
        var slice = submissions.findByMerchantIdAndStoreIdAndProposalIdAndStatus(
            merchantId, storeId, proposalId, Status.SUBMITTED_UNVERIFIED,
            PageRequest.of(page, limit, Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        var rows = slice.getContent().stream()
            .map(row -> receipt(row, merchantId, storeId, proposalId)).toList();
        return new Page(merchantId, storeId, proposalId, page, limit,
            slice.hasNext(), List.copyOf(rows));
    }

    private PosAuthorizationService.AuthorizedStore requireOwner(
            String verifiedActor, UUID merchantId, UUID storeId) {
        var scope = authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        if (scope.role() != MerchantRole.OWNER) {
            throw new AccessDeniedException("Only OWNER may inspect provider evidence metadata");
        }
        return scope;
    }

    private static void requireScope(UUID merchantId, UUID storeId, UUID proposalOrSubmissionId) {
        if (merchantId == null || storeId == null || proposalOrSubmissionId == null) {
            throw new IllegalArgumentException("Missing external evidence scope");
        }
    }

    private static Receipt receipt(ExternalProviderEvidenceSubmission value,
            UUID merchantId, UUID storeId, UUID proposalId) {
        if (value == null || value.getId() == null
                || !merchantId.equals(value.getMerchantId())
                || !storeId.equals(value.getStoreId())
                || !proposalId.equals(value.getProposalId())
                || value.getCapability() == null
                || value.getStatus() != Status.SUBMITTED_UNVERIFIED
                || value.getProposalVersion() < 1
                || value.getProposalVersion() > SourcePolicyProposal.MAX_VERSION) {
            throw new IllegalStateException("Untrusted external evidence metadata scope");
        }
        try {
            ExternalProviderEvidenceSubmission.validate(value.getKind(),
                value.getProviderKey(), value.getContractVersion(),
                value.getDeclaredSha256(), value.getCaseReference(),
                value.getObservedAt(), value.getExpiresAt());
        } catch (IllegalArgumentException badRow) {
            throw new IllegalStateException("Invalid stored external evidence metadata", badRow);
        }
        return new Receipt(value.getId(), value.getMerchantId(), value.getStoreId(),
            value.getCapability(), value.getProposalId(), value.getProposalVersion(),
            value.getProviderKey(), value.getKind(), value.getContractVersion(),
            value.getDeclaredSha256(), value.getObservedAt(), value.getExpiresAt(),
            value.getStatus(), Verdict.UNVERIFIED_NOT_ADMISSIBLE);
    }

    /** A metadata receipt cannot grant routing, quote, stock or payment authority. */
    public enum Verdict { UNVERIFIED_NOT_ADMISSIBLE }

    public record Receipt(UUID id, UUID merchantId, UUID storeId,
        SourcePolicyProposal.Capability capability, UUID proposalId,
        long proposalVersion, String providerKey, Kind kind,
        String declaredContractVersion, String declaredSha256,
        Instant observedAt, Instant expiresAt, Status status, Verdict verdict) {}

    public record Page(UUID merchantId, UUID storeId, UUID proposalId,
        int page, int limit, boolean hasNext, List<Receipt> submissions) {}
}
