package com.fac.pos.sourcing.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.sourcing.entity.SourcePolicyProposal;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.SourceType;
import com.fac.pos.sourcing.model.SourceCandidateFailureAssessment;
import com.fac.pos.sourcing.model.SourceCandidateFailureAssessment.Observation;
import com.fac.pos.sourcing.model.SourceCandidateFailureAssessment.SafeState;
import com.fac.pos.sourcing.repository.SourcePolicyProposalRepository;
import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class SourceCandidateOutageAssessmentServiceTest {
    private final PosAuthorizationService authorization = mock(PosAuthorizationService.class);
    private final SourcePolicyProposalRepository proposals =
        mock(SourcePolicyProposalRepository.class);
    private final SourceCandidateOutageAssessmentService service =
        new SourceCandidateOutageAssessmentService(authorization, proposals);
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID actor = UUID.randomUUID();
    private final UUID proposalId = UUID.randomUUID();

    private SourcePolicyProposal row(UUID tenant, UUID location, UUID id) {
        return new SourcePolicyProposal(id, tenant, location, Capability.INVENTORY,
            SourceType.EXTERNAL, "erp_x", 3,
            Instant.parse("2027-01-01T00:00:00Z"),
            Instant.parse("2027-12-31T00:00:00Z"),
            actor, Instant.now());
    }

    private void allow(MerchantRole role) {
        when(authorization.requireStorePermission(
            "owner", merchant, store, PosPermission.MANAGE_CATALOG))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                actor, merchant, store, role));
    }

    @Test void ownerCanOnlyReadUnverifiedSafeHold() {
        allow(MerchantRole.OWNER);
        when(proposals.findByIdAndMerchantIdAndStoreIdAndStatus(
            proposalId, merchant, store, SourcePolicyProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(row(merchant, store, proposalId)));
        var d = service.inspect("owner", merchant, store, proposalId,
            Observation.TIMEOUT);
        assertEquals(SafeState.HOLD, d.state());
        assertEquals(SourceCandidateFailureAssessment.Fallback.NONE, d.fallback());
        assertFalse(d.stockCommitAllowed());
        verify(proposals, never()).saveAndFlush(any());
    }

    @Test void nonOwnerCannotAccessDiagnosticOrRepository() {
        allow(MerchantRole.MANAGER);
        assertThrows(AccessDeniedException.class, () ->
            service.inspect("owner", merchant, store, proposalId, Observation.TIMEOUT));
        allow(MerchantRole.CASHIER);
        assertThrows(AccessDeniedException.class, () ->
            service.inspect("owner", merchant, store, proposalId, Observation.TIMEOUT));
        verifyNoInteractions(proposals);
    }

    @Test void invalidInputRejectedBeforeAuthorization() {
        assertThrows(IllegalArgumentException.class, () ->
            service.inspect("owner", null, store, proposalId, Observation.TIMEOUT));
        assertThrows(IllegalArgumentException.class, () ->
            service.inspect("owner", merchant, store, proposalId, null));
        assertThrows(IllegalArgumentException.class, () ->
            service.inspect("owner", merchant, store, null, Observation.TIMEOUT));
        verifyNoInteractions(authorization, proposals);
    }

    @Test void crossTenantStoreOrCandidateIdForgedReadCannotEscape() {
        allow(MerchantRole.OWNER);
        for (SourcePolicyProposal forgery : new SourcePolicyProposal[]{
                row(UUID.randomUUID(), store, proposalId),
                row(merchant, UUID.randomUUID(), proposalId),
                row(merchant, store, UUID.randomUUID())}) {
            when(proposals.findByIdAndMerchantIdAndStoreIdAndStatus(
                proposalId, merchant, store, SourcePolicyProposal.Status.PROPOSED_UNVERIFIED))
                .thenReturn(Optional.of(forgery));
            assertThrows(IllegalStateException.class, () ->
                service.inspect("owner", merchant, store, proposalId, Observation.TIMEOUT));
        }
        when(proposals.findByIdAndMerchantIdAndStoreIdAndStatus(
            proposalId, merchant, store, SourcePolicyProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.empty());
        assertThrows(NoSuchElementException.class, () ->
            service.inspect("owner", merchant, store, proposalId, Observation.TIMEOUT));
    }
}
