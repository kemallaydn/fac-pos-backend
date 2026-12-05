package com.fac.pos.sourcing.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission;
import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission.Kind;
import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission.Status;
import com.fac.pos.sourcing.entity.SourcePolicyProposal;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.SourceType;
import com.fac.pos.sourcing.repository.ExternalProviderEvidenceSubmissionRepository;
import com.fac.pos.sourcing.repository.SourcePolicyProposalRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.SliceImpl;
import org.springframework.security.access.AccessDeniedException;

class ExternalProviderEvidenceSubmissionServiceTest {
    private final PosAuthorizationService auth = mock(PosAuthorizationService.class);
    private final SourcePolicyProposalRepository candidates = mock(SourcePolicyProposalRepository.class);
    private final ExternalProviderEvidenceSubmissionRepository submissions =
        mock(ExternalProviderEvidenceSubmissionRepository.class);
    private final PosAuditService audit = mock(PosAuditService.class);
    private final Instant now = Instant.parse("2027-03-01T00:00:00Z");
    private final Instant observed = Instant.parse("2027-02-01T00:00:00Z");
    private final Instant expires = Instant.parse("2027-04-01T00:00:00Z");
    private final ExternalProviderEvidenceSubmissionService service =
        new ExternalProviderEvidenceSubmissionService(auth, candidates,
            submissions, audit, Clock.fixed(now, ZoneOffset.UTC));
    private final UUID merchant = UUID.randomUUID(), store = UUID.randomUUID();
    private final UUID proposalId = UUID.randomUUID(), actor = UUID.randomUUID();
    private static final String HASH = "a".repeat(64);
    private static final String CASE = "CASE-PROVIDER-000001";

    private SourcePolicyProposal proposal(UUID m, UUID s, SourceType source,
            String key, long version) {
        return new SourcePolicyProposal(proposalId, m, s, Capability.PRICE_QUOTE,
            source, key, version, now.minusSeconds(86400),
            now.plusSeconds(86400), actor, observed);
    }

    private void allow(MerchantRole role) {
        when(auth.requireStorePermission("owner", merchant, store, PosPermission.MANAGE_CATALOG))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                actor, merchant, store, role));
    }

    private void validCandidate() {
        allow(MerchantRole.OWNER);
        when(candidates.findByIdAndMerchantIdAndStoreIdAndStatus(
                proposalId, merchant, store, SourcePolicyProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(proposal(merchant, store,
                SourceType.EXTERNAL, "erp_x", 7)));
    }

    private ExternalProviderEvidenceSubmission saved(UUID m, UUID s, UUID p) {
        return new ExternalProviderEvidenceSubmission(
            UUID.randomUUID(), m, s, Capability.PRICE_QUOTE, p,
            7, "erp_x", Kind.CONTRACT_FIXTURE, "v2.1", HASH, CASE,
            observed, expires, actor, now);
    }

    @Test void exactExternalCandidateCanStoreOnlyUnverifiedMetadataWithAudit() {
        validCandidate();
        when(submissions.saveAndFlush(any(ExternalProviderEvidenceSubmission.class)))
            .thenAnswer(inv -> inv.getArgument(0));
        var receipt = service.submitUnverified("owner", merchant, store, proposalId, 7,
            "erp_x", Kind.CONTRACT_FIXTURE, "v2.1", HASH, CASE, observed, expires);
        assertEquals(Status.SUBMITTED_UNVERIFIED, receipt.status());
        assertEquals(ExternalProviderEvidenceSubmissionService.Verdict.UNVERIFIED_NOT_ADMISSIBLE,
            receipt.verdict());
        assertEquals(merchant, receipt.merchantId());
        assertEquals(store, receipt.storeId());
        assertEquals(7, receipt.proposalVersion());
        assertEquals(HASH, receipt.declaredSha256());
        verify(audit).record(eq(merchant), eq(store), isNull(), eq(actor),
            eq("EXTERNAL_EVIDENCE_METADATA_SUBMITTED"), eq(receipt.id()), isNull());
    }

    @Test void managerAndCashierCannotWriteOrInspectMetadata() {
        for (MerchantRole role : new MerchantRole[]{MerchantRole.MANAGER, MerchantRole.CASHIER}) {
            allow(role);
            assertThrows(AccessDeniedException.class, () ->
                service.submitUnverified("owner", merchant, store, proposalId, 7,
                    "erp_x", Kind.CONTRACT_FIXTURE, "v2.1", HASH, CASE, observed, expires));
            assertThrows(AccessDeniedException.class, () ->
                service.list("owner", merchant, store, proposalId, 0, 10));
            assertThrows(AccessDeniedException.class, () ->
                service.read("owner", merchant, store, UUID.randomUUID()));
        }
        verifyNoInteractions(candidates, submissions, audit);
    }

    @Test void malformedOrLongLivedMetadataRejectedBeforeAuthorization() {
        for (String bad : new String[]{"", "A".repeat(64), "abcd",
                "a".repeat(63), "a".repeat(65), "https://secret", null}) {
            assertThrows(IllegalArgumentException.class, () ->
                service.submitUnverified("owner", merchant, store, proposalId, 7,
                    "erp_x", Kind.TLS_TRUST_CHAIN, "v2", bad,
                    CASE, observed, expires));
        }
        for (String bad : new String[]{"", "https://host", "bad space", "ERP-X", null}) {
            assertThrows(IllegalArgumentException.class, () ->
                service.submitUnverified("owner", merchant, store, proposalId, 7,
                    bad, Kind.CONTRACT_FIXTURE, "v2", HASH,
                    CASE, observed, expires));
        }
        for (String bad : new String[]{"", "../password", "v 1", "V".repeat(41), null}) {
            assertThrows(IllegalArgumentException.class, () ->
                service.submitUnverified("owner", merchant, store, proposalId, 7,
                    "erp_x", Kind.CONTRACT_FIXTURE, bad, HASH,
                    CASE, observed, expires));
        }
        assertThrows(IllegalArgumentException.class, () ->
            service.submitUnverified("owner", merchant, store, proposalId, 7,
                "erp_x", null, "v2", HASH, CASE, observed, expires));
        assertThrows(IllegalArgumentException.class, () ->
            service.submitUnverified("owner", merchant, store, proposalId, 7,
                "erp_x", Kind.CONTRACT_FIXTURE, "v2", HASH, "CASE-123",
                observed, expires));
        assertThrows(IllegalArgumentException.class, () ->
            service.submitUnverified("owner", merchant, store, proposalId, 7,
                "erp_x", Kind.CONTRACT_FIXTURE, "v2", HASH, CASE, observed,
                observed.plusSeconds(181L * 86400L)));
        assertThrows(IllegalArgumentException.class, () ->
            service.submitUnverified("owner", merchant, store, proposalId, 7,
                "erp_x", Kind.CONTRACT_FIXTURE, "v2", HASH, CASE, observed, observed));
        assertThrows(IllegalArgumentException.class, () ->
            service.submitUnverified("owner", merchant, store, proposalId, 0,
                "erp_x", Kind.CONTRACT_FIXTURE, "v2", HASH, CASE, observed, expires));
        verifyNoInteractions(auth, candidates, submissions, audit);
    }

    @Test void expiredOrFutureDeclaredObservationsCannotBeSubmitted() {
        allow(MerchantRole.OWNER);
        assertThrows(IllegalArgumentException.class, () ->
            service.submitUnverified("owner", merchant, store, proposalId, 7,
                "erp_x", Kind.CONTRACT_FIXTURE, "v2", HASH, CASE,
                now.plusSeconds(1), now.plusSeconds(3600)));
        assertThrows(IllegalArgumentException.class, () ->
            service.submitUnverified("owner", merchant, store, proposalId, 7,
                "erp_x", Kind.CONTRACT_FIXTURE, "v2", HASH, CASE,
                observed, now));
        verifyNoInteractions(candidates, submissions, audit);
    }

    @Test void mismatchedVersionProviderOrInternalSourceNeverWrites() {
        validCandidate();
        assertThrows(IllegalStateException.class, () ->
            service.submitUnverified("owner", merchant, store, proposalId, 8,
                "erp_x", Kind.CONTRACT_FIXTURE, "v2", HASH, CASE, observed, expires));
        assertThrows(IllegalStateException.class, () ->
            service.submitUnverified("owner", merchant, store, proposalId, 7,
                "erp_y", Kind.CONTRACT_FIXTURE, "v2", HASH, CASE, observed, expires));
        when(candidates.findByIdAndMerchantIdAndStoreIdAndStatus(
            proposalId, merchant, store, SourcePolicyProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(proposal(merchant, store, SourceType.INTERNAL, null, 7)));
        assertThrows(IllegalStateException.class, () ->
            service.submitUnverified("owner", merchant, store, proposalId, 7,
                "erp_x", Kind.CONTRACT_FIXTURE, "v2", HASH, CASE, observed, expires));
        when(candidates.findByIdAndMerchantIdAndStoreIdAndStatus(
            proposalId, merchant, store, SourcePolicyProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(proposal(UUID.randomUUID(), store,
                SourceType.EXTERNAL, "erp_x", 7)));
        assertThrows(IllegalStateException.class, () ->
            service.submitUnverified("owner", merchant, store, proposalId, 7,
                "erp_x", Kind.CONTRACT_FIXTURE, "v2", HASH, CASE, observed, expires));
        verifyNoInteractions(submissions, audit);
    }

    @Test void scopedListingRejectsForgedRowsAndMissingRead() {
        allow(MerchantRole.OWNER);
        var row = saved(merchant, store, proposalId);
        when(submissions.findByMerchantIdAndStoreIdAndProposalIdAndStatus(
            eq(merchant), eq(store), eq(proposalId),
            eq(Status.SUBMITTED_UNVERIFIED), any()))
            .thenReturn(new SliceImpl<>(List.of(row), PageRequest.of(0, 10), false));
        var page = service.list("owner", merchant, store, proposalId, 0, 10);
        assertEquals(1, page.submissions().size());
        assertEquals(row.getId(), page.submissions().getFirst().id());
        assertEquals(ExternalProviderEvidenceSubmissionService.Verdict.UNVERIFIED_NOT_ADMISSIBLE,
            page.submissions().getFirst().verdict());

        when(submissions.findByMerchantIdAndStoreIdAndProposalIdAndStatus(
            eq(merchant), eq(store), eq(proposalId),
            eq(Status.SUBMITTED_UNVERIFIED), any()))
            .thenReturn(new SliceImpl<>(List.of(saved(merchant, UUID.randomUUID(), proposalId)),
                PageRequest.of(0, 10), false));
        assertThrows(IllegalStateException.class, () ->
            service.list("owner", merchant, store, proposalId, 0, 10));
        when(submissions.findByIdAndMerchantIdAndStoreIdAndStatus(
            row.getId(), merchant, store, Status.SUBMITTED_UNVERIFIED))
            .thenReturn(Optional.empty());
        assertThrows(NoSuchElementException.class, () ->
            service.read("owner", merchant, store, row.getId()));
    }
}
