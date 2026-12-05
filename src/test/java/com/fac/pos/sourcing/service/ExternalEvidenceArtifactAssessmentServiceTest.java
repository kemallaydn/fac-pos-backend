package com.fac.pos.sourcing.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission;
import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission.Kind;
import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission.Status;
import com.fac.pos.sourcing.entity.SourcePolicyProposal;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.SourceType;
import com.fac.pos.sourcing.port.ExternalEvidenceArtifactPort;
import com.fac.pos.sourcing.port.ExternalEvidenceArtifactPort.Artifact;
import com.fac.pos.sourcing.port.ExternalEvidenceArtifactPort.ArtifactKey;
import com.fac.pos.sourcing.repository.ExternalProviderEvidenceSubmissionRepository;
import com.fac.pos.sourcing.repository.SourcePolicyProposalRepository;
import com.fac.pos.sourcing.service.ExternalEvidenceArtifactAssessmentService.OutcomeKind;
import com.fac.pos.sourcing.service.ExternalEvidenceArtifactAssessmentService.Verdict;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class ExternalEvidenceArtifactAssessmentServiceTest {
    private final PosAuthorizationService authorization = mock(PosAuthorizationService.class);
    private final ExternalProviderEvidenceSubmissionRepository submissions =
        mock(ExternalProviderEvidenceSubmissionRepository.class);
    private final SourcePolicyProposalRepository proposals =
        mock(SourcePolicyProposalRepository.class);
    private final ExternalEvidenceArtifactPort artifacts = mock(ExternalEvidenceArtifactPort.class);

    private final UUID merchant = UUID.randomUUID(), store = UUID.randomUUID();
    private final UUID author = UUID.randomUUID(), reviewer = UUID.randomUUID();
    private final UUID proposalId = UUID.randomUUID(), submissionId = UUID.randomUUID();
    private final Instant now = Instant.parse("2027-02-01T12:00:00Z");
    private final Instant from = now.minusSeconds(86400), until = now.plusSeconds(86400);
    private final byte[] artifactBytes = "contract-test-fixture".getBytes(StandardCharsets.UTF_8);
    private final String sha = HexFormat.of().formatHex(sha256(artifactBytes));
    private final ExternalEvidenceArtifactAssessmentService service =
        new ExternalEvidenceArtifactAssessmentService(
            authorization, submissions, proposals, artifacts, Clock.fixed(now, ZoneOffset.UTC));

    private static byte[] sha256(byte[] bytes) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(bytes);
        } catch (Exception impossible) { throw new AssertionError(impossible); }
    }

    private ExternalProviderEvidenceSubmission submission(UUID m, UUID s, UUID id,
            UUID submittingUser, Instant observedAt, Instant expiresAt) {
        return new ExternalProviderEvidenceSubmission(id, m, s, Capability.PRICE_QUOTE,
            proposalId, 4, "erp_x", Kind.CONTRACT_FIXTURE, "v2.1", sha,
            "CASE-DIGEST-000001", observedAt, expiresAt, submittingUser, from);
    }

    private SourcePolicyProposal candidate(UUID m, UUID s, SourceType type,
            String providerKey, long version) {
        return new SourcePolicyProposal(proposalId, m, s, Capability.PRICE_QUOTE,
            type, providerKey, version, from, until, author, from);
    }

    private void allow(MerchantRole role) {
        when(authorization.requireStorePermission(
            "reviewer", merchant, store, PosPermission.MANAGE_CATALOG))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                reviewer, merchant, store, role));
    }

    private void valid() {
        allow(MerchantRole.OWNER);
        when(submissions.findByIdAndMerchantIdAndStoreIdAndStatus(
            submissionId, merchant, store, Status.SUBMITTED_UNVERIFIED))
            .thenReturn(Optional.of(submission(merchant, store, submissionId, author,
                from, until)));
        when(proposals.findByIdAndMerchantIdAndStoreIdAndStatus(
            proposalId, merchant, store, SourcePolicyProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(candidate(merchant, store, SourceType.EXTERNAL, "erp_x", 4)));
    }

    @Test void independentOwnerCanComputeDigestButNeverAuthorizeAnything() throws Exception {
        valid();
        when(artifacts.open(any(ArtifactKey.class))).thenAnswer(inv -> {
            ArtifactKey key = inv.getArgument(0);
            return Optional.of(new Artifact(key, new ByteArrayInputStream(artifactBytes)));
        });
        var receipt = service.inspect("reviewer", merchant, store, submissionId);
        assertEquals(OutcomeKind.CONTENT_HASH_MATCHED_UNATTESTED, receipt.outcome());
        assertEquals(Verdict.UNVERIFIED_NOT_ADMISSIBLE, receipt.verdict());
        assertFalse(receipt.sourceSwitchAllowed());
        assertFalse(receipt.quoteAllowed());
        assertFalse(receipt.stockCommitAllowed());
        assertFalse(receipt.paymentAllowed());
        verify(artifacts).open(argThat(k -> k.submissionId().equals(submissionId)
            && k.merchantId().equals(merchant) && k.storeId().equals(store)
            && k.proposalId().equals(proposalId) && k.providerKey().equals("erp_x")));
        verify(submissions, never()).saveAndFlush(any());
    }

    @Test void ownerCannotAssessOwnSubmissionAndNonOwnersCannotRead() {
        valid();
        when(submissions.findByIdAndMerchantIdAndStoreIdAndStatus(
            submissionId, merchant, store, Status.SUBMITTED_UNVERIFIED))
            .thenReturn(Optional.of(submission(merchant, store, submissionId,
                reviewer, from, until)));
        assertThrows(AccessDeniedException.class, () ->
            service.inspect("reviewer", merchant, store, submissionId));
        allow(MerchantRole.MANAGER);
        assertThrows(AccessDeniedException.class, () ->
            service.inspect("reviewer", merchant, store, submissionId));
        allow(MerchantRole.CASHIER);
        assertThrows(AccessDeniedException.class, () ->
            service.inspect("reviewer", merchant, store, submissionId));
        verifyNoInteractions(proposals, artifacts);
    }

    @Test void missingOrWrongScopeMetadataAndProposalCannotReachPort() {
        valid();
        when(submissions.findByIdAndMerchantIdAndStoreIdAndStatus(
            submissionId, merchant, store, Status.SUBMITTED_UNVERIFIED))
            .thenReturn(Optional.of(submission(merchant, UUID.randomUUID(), submissionId,
                author, from, until)));
        assertThrows(IllegalStateException.class, () ->
            service.inspect("reviewer", merchant, store, submissionId));
        when(submissions.findByIdAndMerchantIdAndStoreIdAndStatus(
            submissionId, merchant, store, Status.SUBMITTED_UNVERIFIED))
            .thenReturn(Optional.of(submission(merchant, store, submissionId,
                author, from, until)));
        when(proposals.findByIdAndMerchantIdAndStoreIdAndStatus(
            proposalId, merchant, store, SourcePolicyProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(candidate(merchant, store, SourceType.INTERNAL, null, 4)));
        assertThrows(IllegalStateException.class, () ->
            service.inspect("reviewer", merchant, store, submissionId));
        when(proposals.findByIdAndMerchantIdAndStoreIdAndStatus(
            proposalId, merchant, store, SourcePolicyProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(candidate(merchant, store, SourceType.EXTERNAL, "erp_y", 4)));
        assertThrows(IllegalStateException.class, () ->
            service.inspect("reviewer", merchant, store, submissionId));
        when(proposals.findByIdAndMerchantIdAndStoreIdAndStatus(
            proposalId, merchant, store, SourcePolicyProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(candidate(merchant, store, SourceType.EXTERNAL, "erp_x", 5)));
        assertThrows(IllegalStateException.class, () ->
            service.inspect("reviewer", merchant, store, submissionId));
        verifyNoInteractions(artifacts);
    }

    @Test void expiredDeclaredEvidenceNeverLoadsArtifact() {
        valid();
        when(submissions.findByIdAndMerchantIdAndStoreIdAndStatus(
            submissionId, merchant, store, Status.SUBMITTED_UNVERIFIED))
            .thenReturn(Optional.of(submission(merchant, store, submissionId,
                author, now.minusSeconds(1000), now)));
        var result = service.inspect("reviewer", merchant, store, submissionId);
        assertEquals(OutcomeKind.DECLARED_WINDOW_INVALID, result.outcome());
        verifyNoInteractions(artifacts);
    }

    @Test void missingArtifactAndWrongOriginRemainUnavailable() throws Exception {
        valid();
        when(artifacts.open(any())).thenReturn(Optional.empty());
        assertEquals(OutcomeKind.ARTIFACT_NOT_AVAILABLE,
            service.inspect("reviewer", merchant, store, submissionId).outcome());

        when(artifacts.open(any())).thenAnswer(inv -> {
            ArtifactKey key = inv.getArgument(0);
            ArtifactKey wrongOrigin = new ArtifactKey(key.merchantId(),
                UUID.randomUUID(), key.capability(), key.proposalId(),
                key.proposalVersion(), key.submissionId(), key.providerKey(), key.declaredSha256());
            return Optional.of(new Artifact(wrongOrigin,
                new ByteArrayInputStream(artifactBytes)));
        });
        assertEquals(OutcomeKind.ARTIFACT_ORIGIN_MISMATCH,
            service.inspect("reviewer", merchant, store, submissionId).outcome());
    }

    @Test void unreadablePortNeverBecomesDigestMatch() throws Exception {
        valid();
        when(artifacts.open(any())).thenThrow(new IOException("fixture storage offline"));
        assertEquals(OutcomeKind.ARTIFACT_READ_FAILED,
            service.inspect("reviewer", merchant, store, submissionId).outcome());
    }

    @Test void missingSubmissionAndNullScopeFailBeforePort() {
        allow(MerchantRole.OWNER);
        assertThrows(NoSuchElementException.class, () ->
            service.inspect("reviewer", merchant, store, submissionId));
        assertThrows(IllegalArgumentException.class, () ->
            service.inspect("reviewer", null, store, submissionId));
        assertThrows(IllegalArgumentException.class, () ->
            service.inspect("reviewer", merchant, store, null));
        verifyNoInteractions(artifacts);
    }
}
