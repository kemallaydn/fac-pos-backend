package com.fac.pos.catalog.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.catalog.entity.InternalUnitDefinitionProposal;
import com.fac.pos.catalog.entity.InternalUnitDefinitionProposal.Dimension;
import com.fac.pos.catalog.repository.InternalUnitDefinitionProposalRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.SliceImpl;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;

/** Authorize before any unit lookup; no financial authority. */
class InternalUnitDefinitionProposalServiceTest {
    private final PosAuthorizationService authorization = mock(PosAuthorizationService.class);
    private final InternalUnitDefinitionProposalRepository repository =
        mock(InternalUnitDefinitionProposalRepository.class);
    private final PosAuditService audit = mock(PosAuditService.class);
    private final InternalUnitDefinitionProposalService service =
        new InternalUnitDefinitionProposalService(authorization, repository, audit);
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();

    @Test
    void deniedRoleCannotReadOrWriteProposalData() {
        when(authorization.requireStorePermission(
            "cashier", merchant, store, PosPermission.MANAGE_CATALOG))
            .thenThrow(new AccessDeniedException("No catalog management"));
        assertThrows(AccessDeniedException.class,
            () -> service.readProposal("cashier", merchant, store, UUID.randomUUID()));
        assertThrows(AccessDeniedException.class,
            () -> service.propose("cashier", merchant, store, "EA", Dimension.COUNT, 0));
        assertThrows(AccessDeniedException.class,
            () -> service.listProposals("cashier", merchant, store, 0, 10));
        verifyNoInteractions(repository, audit);
    }

    @Test
    void managerProposalIsUnverifiedAndAuditedSameTransaction() {
        UUID actorId = UUID.randomUUID();
        when(authorization.requireStorePermission(
            "manager", merchant, store, PosPermission.MANAGE_CATALOG))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                actorId, merchant, store, MerchantRole.MANAGER));
        when(repository.saveAndFlush(any(InternalUnitDefinitionProposal.class)))
            .thenAnswer(call -> call.getArgument(0));
        var receipt = service.propose("manager", merchant, store, "KG", Dimension.MASS, 3);
        assertEquals(InternalUnitDefinitionProposal.Status.PROPOSED_UNVERIFIED,
            receipt.status());
        assertEquals("KG", receipt.unitCode());
        assertEquals(3, receipt.proposedFractionalDigits());
        verify(audit).record(eq(merchant), eq(store), isNull(), eq(actorId),
            eq("INTERNAL_UNIT_DEFINITION_PROPOSED"), eq(receipt.id()), isNull());
    }

    @Test
    void invalidInputNeverCallsAuthorizationOrRepository() {
        assertThrows(IllegalArgumentException.class,
            () -> service.propose("manager", merchant, store, " kg", Dimension.MASS, 3));
        assertThrows(IllegalArgumentException.class,
            () -> service.propose("manager", merchant, store, "EA", Dimension.COUNT, 7));
        assertThrows(IllegalArgumentException.class,
            () -> service.listProposals("manager", merchant, store, 0, 0));
        verifyNoInteractions(authorization, repository, audit);
    }

    @Test
    void missingTenantScopedProposalRemainsUnavailable() {
        when(authorization.requireStorePermission(
            "manager", merchant, store, PosPermission.MANAGE_CATALOG))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                UUID.randomUUID(), merchant, store, MerchantRole.MANAGER));
        UUID id = UUID.randomUUID();
        when(repository.findByIdAndMerchantIdAndStatus(
            id, merchant, InternalUnitDefinitionProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.empty());
        assertThrows(java.util.NoSuchElementException.class,
            () -> service.readProposal("manager", merchant, store, id));
    }

    @Test
    void entityRejectsForgedStatusDimensionsAndInvalidCodes() {
        assertThrows(IllegalArgumentException.class,
            () -> new InternalUnitDefinitionProposal(UUID.randomUUID(), merchant, store,
                "kg", Dimension.MASS, 3, UUID.randomUUID(), Instant.now()));
        assertThrows(IllegalArgumentException.class,
            () -> new InternalUnitDefinitionProposal(UUID.randomUUID(), merchant, store,
                "EA", Dimension.COUNT, 7, UUID.randomUUID(), Instant.now()));
    }

    @Test
    void boundedContinuationPreservesUnverifiedRowsAtFinalPermittedPage() {
        UUID id = UUID.randomUUID();
        UUID originStore = UUID.randomUUID();
        var entry = new InternalUnitDefinitionProposal(id, merchant, originStore,
            "KG", Dimension.MASS, 3, UUID.randomUUID(), Instant.now());
        var state = InternalUnitDefinitionProposal.Status.PROPOSED_UNVERIFIED;
        var sort = Sort.by(Sort.Direction.DESC, "createdAt", "id");
        for (int page : new int[]{999, 1000}) {
            var pageable = PageRequest.of(page, 1, sort);
            for (boolean next : new boolean[]{true, false}) {
                when(repository.findByMerchantIdAndStatus(merchant, state, pageable))
                    .thenReturn(new SliceImpl<>(List.of(entry), pageable, next));
                var result = service.listProposals("manager", merchant, store, page, 1);
                assertEquals(merchant, result.merchantId());
                assertEquals(store, result.storeId());
                assertEquals(page, result.page());
                assertEquals(1, result.limit());
                assertEquals(page < 1000 && next, result.hasNext());
                assertEquals(List.of(new InternalUnitDefinitionProposalService.UnitProposalReceipt(
                    id, merchant, originStore, "KG", Dimension.MASS, 3, state)), result.units());
            }
        }
        verify(authorization, times(4)).requireStorePermission(
            "manager", merchant, store, PosPermission.MANAGE_CATALOG);
        verify(repository, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
        clearInvocations(authorization, repository);
        assertThrows(IllegalArgumentException.class,
            () -> service.listProposals("manager", merchant, store, 1001, 1));
        verifyNoInteractions(authorization, repository, audit);
    }

    @Test
    void exactUnitReadsAndPageIdentityRejectForeignOrMalformedResults() {
        UUID id = UUID.randomUUID(), actor = UUID.randomUUID();
        var state = InternalUnitDefinitionProposal.Status.PROPOSED_UNVERIFIED;
        var good = new InternalUnitDefinitionProposal(id, merchant, store, "KG",
            Dimension.MASS, 3, actor, Instant.now());
        var foreign = new InternalUnitDefinitionProposal(id, UUID.randomUUID(), store, "KG",
            Dimension.MASS, 3, actor, Instant.now());
        var wrong = new InternalUnitDefinitionProposal(UUID.randomUUID(), merchant, store, "KG",
            Dimension.MASS, 3, actor, Instant.now());
        for (var invalid : List.of(foreign, wrong)) {
            when(repository.findByIdAndMerchantIdAndStatus(id, merchant, state))
                .thenReturn(Optional.of(invalid));
            assertThrows(IllegalStateException.class, () ->
                service.readProposal("manager", merchant, store, id));
        }
        when(repository.findByIdAndMerchantIdAndStatus(id, merchant, state))
            .thenReturn(Optional.of(good));
        assertEquals(id, service.readProposal("manager", merchant, store, id).id());
        for (var invalid : List.of(
                new SliceImpl<>(List.of(good, wrong), PageRequest.of(0, 2), false),
                new SliceImpl<>(List.of(good), PageRequest.of(0, 2), true),
                new SliceImpl<>(List.of(foreign), PageRequest.of(0, 2), false),
                new SliceImpl<>(List.of(good, good), PageRequest.of(0, 2), false))) {
            when(repository.findByMerchantIdAndStatus(eq(merchant), eq(state), any()))
                .thenReturn(invalid);
            assertThrows(IllegalStateException.class, () ->
                service.listProposals("manager", merchant, store, 0, 2));
        }
        verify(repository, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

}
