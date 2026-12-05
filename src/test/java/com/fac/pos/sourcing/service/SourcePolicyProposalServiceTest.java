package com.fac.pos.sourcing.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.sourcing.entity.SourcePolicyProposal;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.SourceType;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Status;
import com.fac.pos.sourcing.repository.SourcePolicyProposalRepository;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.SliceImpl;
import org.springframework.security.access.AccessDeniedException;

class SourcePolicyProposalServiceTest {
    private final PosAuthorizationService auth = mock(PosAuthorizationService.class);
    private final SourcePolicyProposalRepository repo = mock(SourcePolicyProposalRepository.class);
    private final PosAuditService audit = mock(PosAuditService.class);
    private final SourcePolicyProposalService service =
        new SourcePolicyProposalService(auth, repo, audit);

    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID user = UUID.randomUUID();
    private final Instant from = Instant.parse("2027-01-01T00:00:00Z");
    private final Instant until = Instant.parse("2027-06-01T00:00:00Z");

    private void as(MerchantRole role) {
        when(auth.requireStorePermission("actor", merchant, store, PosPermission.MANAGE_CATALOG))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                user, merchant, store, role));
    }

    private SourcePolicyProposal row(UUID ownMerchant, UUID ownStore, Capability capability) {
        return new SourcePolicyProposal(UUID.randomUUID(), ownMerchant, ownStore,
            capability, SourceType.EXTERNAL, "adapter_a", 7, from, until, user, Instant.now());
    }

    @Test void ownerMayProposeExactInternalAndExternalProvenanceOnly() {
        as(MerchantRole.OWNER);
        when(repo.saveAndFlush(any(SourcePolicyProposal.class)))
            .thenAnswer(call -> call.getArgument(0));
        var internal = service.propose("actor", merchant, store,
            Capability.CATALOG_IDENTITY, SourceType.INTERNAL, null, 1, from, until);
        var external = service.propose("actor", merchant, store,
            Capability.INVENTORY, SourceType.EXTERNAL, "adapter_a", 1, from, until);
        assertEquals(Status.PROPOSED_UNVERIFIED, internal.status());
        assertNull(internal.providerKey());
        assertEquals(SourceType.EXTERNAL, external.sourceType());
        assertEquals("adapter_a", external.providerKey());
        assertNotEquals(internal.id(), external.id());
        verify(repo, times(2)).saveAndFlush(any(SourcePolicyProposal.class));
        verify(audit).record(eq(merchant), eq(store), isNull(), eq(user),
            eq("SOURCE_POLICY_PROPOSED"), eq(internal.id()), isNull());
        verify(audit).record(eq(merchant), eq(store), isNull(), eq(user),
            eq("SOURCE_POLICY_PROPOSED"), eq(external.id()), isNull());
    }

    @Test void managerAndCashierCannotProposeOrReadPolicyHistory() {
        as(MerchantRole.MANAGER);
        assertThrows(AccessDeniedException.class, () -> service.propose("actor", merchant, store,
            Capability.PRICE_QUOTE, SourceType.INTERNAL, null, 1, from, until));
        assertThrows(AccessDeniedException.class, () ->
            service.read("actor", merchant, store, UUID.randomUUID()));
        assertThrows(AccessDeniedException.class, () ->
            service.list("actor", merchant, store, Capability.INVENTORY, 0, 10));
        verifyNoInteractions(repo, audit);
        as(MerchantRole.CASHIER);
        assertThrows(AccessDeniedException.class, () -> service.propose("actor", merchant, store,
            Capability.INVENTORY, SourceType.INTERNAL, null, 1, from, until));
        verifyNoInteractions(repo, audit);
    }

    @Test void invalidProviderVersionAndIntervalFailBeforeAuthorization() {
        assertThrows(IllegalArgumentException.class, () -> service.propose("actor", merchant,
            store, Capability.PRICE_QUOTE, SourceType.EXTERNAL, null, 1, from, until));
        assertThrows(IllegalArgumentException.class, () -> service.propose("actor", merchant,
            store, Capability.INVENTORY, SourceType.INTERNAL, "adapter_a", 1, from, until));
        for (String key : new String[]{"", "https://external", "Adapter", "adapter/secret",
                "a".repeat(41), "a b"}) {
            assertThrows(IllegalArgumentException.class, () -> service.propose("actor",
                merchant, store, Capability.UNIT_DEFINITION, SourceType.EXTERNAL,
                key, 1, from, until));
        }
        for (long version : new long[]{0, -1, SourcePolicyProposal.MAX_VERSION + 1}) {
            assertThrows(IllegalArgumentException.class, () -> service.propose("actor",
                merchant, store, Capability.INVENTORY, SourceType.INTERNAL, null,
                version, from, until));
        }
        assertThrows(IllegalArgumentException.class, () -> service.propose("actor", merchant,
            store, Capability.CATALOG_IDENTITY, SourceType.INTERNAL, null, 1, from, from));
        assertThrows(IllegalArgumentException.class, () -> service.propose("actor", merchant,
            store, Capability.CATALOG_IDENTITY, SourceType.INTERNAL, null, 1, until, from));
        assertThrows(IllegalArgumentException.class, () -> service.propose("actor", merchant,
            store, null, SourceType.INTERNAL, null, 1, from, until));
        assertThrows(IllegalArgumentException.class, () ->
            service.list("actor", merchant, store, Capability.PRICE_QUOTE, -1, 10));
        assertThrows(IllegalArgumentException.class, () ->
            service.list("actor", merchant, store, Capability.PRICE_QUOTE, 0, 51));
        verifyNoInteractions(auth, repo, audit);
    }

    @Test void forgedRepositoryRowsAreRejectedByExactStoreAndCapability() {
        as(MerchantRole.OWNER);
        UUID id = UUID.randomUUID();
        when(repo.findByIdAndMerchantIdAndStoreIdAndStatus(
                id, merchant, store, Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(row(merchant, UUID.randomUUID(), Capability.INVENTORY)));
        assertThrows(IllegalStateException.class,
            () -> service.read("actor", merchant, store, id));
        when(repo.findByIdAndMerchantIdAndStoreIdAndStatus(
                id, merchant, store, Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.empty());
        assertThrows(NoSuchElementException.class,
            () -> service.read("actor", merchant, store, id));

        var wrongCapability = row(merchant, store, Capability.PRICE_QUOTE);
        when(repo.findByMerchantIdAndStoreIdAndCapabilityAndStatus(eq(merchant),
                eq(store), eq(Capability.INVENTORY), eq(Status.PROPOSED_UNVERIFIED), any()))
            .thenReturn(new SliceImpl<>(List.of(wrongCapability),
                PageRequest.of(0, 10), false));
        assertThrows(IllegalStateException.class,
            () -> service.list("actor", merchant, store, Capability.INVENTORY, 0, 10));
        verifyNoInteractions(audit);
    }

    @Test void boundedListingOnlyExposesExactScopedUnverifiedHistory() {
        as(MerchantRole.OWNER);
        var row = row(merchant, store, Capability.INVENTORY);
        when(repo.findByMerchantIdAndStoreIdAndCapabilityAndStatus(eq(merchant),
                eq(store), eq(Capability.INVENTORY), eq(Status.PROPOSED_UNVERIFIED), any()))
            .thenReturn(new SliceImpl<>(List.of(row),
                PageRequest.of(0, 10), false));
        var page = service.list("actor", merchant, store, Capability.INVENTORY, 0, 10);
        assertFalse(page.hasNext());
        assertEquals(row.getId(), page.proposals().getFirst().id());
        assertEquals(merchant, page.merchantId());
        assertEquals(store, page.storeId());
    }
}
