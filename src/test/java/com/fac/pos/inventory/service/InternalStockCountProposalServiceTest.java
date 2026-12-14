package com.fac.pos.inventory.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.catalog.entity.InternalCatalogProduct;
import com.fac.pos.catalog.entity.InternalUnitDefinitionProposal;
import com.fac.pos.catalog.entity.InternalUnitDefinitionProposal.Dimension;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import com.fac.pos.catalog.repository.InternalUnitDefinitionProposalRepository;
import com.fac.pos.inventory.entity.InternalStockCountProposal;
import com.fac.pos.inventory.entity.InternalStockCountProposal.Status;
import com.fac.pos.inventory.repository.InternalStockCountProposalRepository;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.SliceImpl;
import org.springframework.security.access.AccessDeniedException;

class InternalStockCountProposalServiceTest {
    private final PosAuthorizationService auth = mock(PosAuthorizationService.class);
    private final InternalCatalogProductRepository products = mock(InternalCatalogProductRepository.class);
    private final InternalUnitDefinitionProposalRepository units =
        mock(InternalUnitDefinitionProposalRepository.class);
    private final InternalStockCountProposalRepository repo =
        mock(InternalStockCountProposalRepository.class);
    private final PosAuditService audit = mock(PosAuditService.class);
    private final InternalStockCountProposalService service =
        new InternalStockCountProposalService(auth, products, units, repo, audit);

    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID actor = UUID.randomUUID();
    private final UUID productId = UUID.randomUUID();
    private final UUID unitId = UUID.randomUUID();

    private void allow() {
        when(auth.requireStorePermission("owner", merchant, store, PosPermission.MANAGE_CATALOG))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                actor, merchant, store, MerchantRole.OWNER));
    }

    private void validSources() {
        allow();
        when(products.findByIdAndMerchantIdAndActiveTrue(productId, merchant))
            .thenReturn(Optional.of(new InternalCatalogProduct(
                productId, merchant, "SKU-001", "Example", Instant.now())));
        when(units.findByIdAndMerchantIdAndStatus(unitId, merchant,
            InternalUnitDefinitionProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(new InternalUnitDefinitionProposal(
                unitId, merchant, store, "EA", Dimension.COUNT, 0,
                actor, Instant.now())));
        when(repo.saveAndFlush(any(InternalStockCountProposal.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test void ownerMayRecordZeroAndExactBoundedHistoryWithoutAnyStockMutation() {
        validSources();
        var zero = service.propose("owner", merchant, store, productId, unitId, 0);
        var high = service.propose("owner", merchant, store, productId, unitId,
            InternalStockCountProposal.MAX_QUANTITY_ATOMS);
        assertNotEquals(zero.id(), high.id());
        assertEquals(0, zero.quantityAtoms());
        assertEquals(InternalStockCountProposal.MAX_QUANTITY_ATOMS,
            high.quantityAtoms());
        assertEquals(Status.PROPOSED_UNVERIFIED, zero.status());
        assertEquals(merchant, high.merchantId());
        assertEquals(store, high.storeId());
        assertEquals(productId, high.productId());
        assertEquals(unitId, high.unitProposalId());
        verify(repo, times(2)).saveAndFlush(any(InternalStockCountProposal.class));
        verify(audit).record(eq(merchant), eq(store), isNull(), eq(actor),
            eq("INTERNAL_STOCK_COUNT_PROPOSED"), eq(zero.id()), isNull());
        verify(audit).record(eq(merchant), eq(store), isNull(), eq(actor),
            eq("INTERNAL_STOCK_COUNT_PROPOSED"), eq(high.id()), isNull());
    }

    @Test void cashierCannotReadOrWriteAnyUnderlyingStoreData() {
        when(auth.requireStorePermission("cashier", merchant, store, PosPermission.MANAGE_CATALOG))
            .thenThrow(new AccessDeniedException("Denied"));
        assertThrows(AccessDeniedException.class,
            () -> service.propose("cashier", merchant, store, productId, unitId, 5));
        assertThrows(AccessDeniedException.class,
            () -> service.read("cashier", merchant, store, UUID.randomUUID()));
        assertThrows(AccessDeniedException.class,
            () -> service.list("cashier", merchant, store, 0, 20));
        verifyNoInteractions(products, units, repo, audit);
    }

    @Test void inactiveOrCrossMerchantProductAndUnitFailWithoutAudit() {
        validSources();
        when(products.findByIdAndMerchantIdAndActiveTrue(productId, merchant))
            .thenReturn(Optional.empty());
        assertThrows(NoSuchElementException.class,
            () -> service.propose("owner", merchant, store, productId, unitId, 1));
        when(products.findByIdAndMerchantIdAndActiveTrue(productId, merchant))
            .thenReturn(Optional.of(new InternalCatalogProduct(
                productId, UUID.randomUUID(), "SKU-002", "Wrong merchant", Instant.now())));
        assertThrows(IllegalStateException.class,
            () -> service.propose("owner", merchant, store, productId, unitId, 1));
        when(products.findByIdAndMerchantIdAndActiveTrue(productId, merchant))
            .thenReturn(Optional.of(new InternalCatalogProduct(
                productId, merchant, "SKU-003", "Right merchant", Instant.now())));
        when(units.findByIdAndMerchantIdAndStatus(unitId, merchant,
            InternalUnitDefinitionProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(new InternalUnitDefinitionProposal(
                unitId, UUID.randomUUID(), store, "KG", Dimension.MASS,
                3, actor, Instant.now())));
        assertThrows(IllegalStateException.class,
            () -> service.propose("owner", merchant, store, productId, unitId, 1));
        verify(repo, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test void invalidAtomsAndIdentifiersAreRejectedBeforeAuthorization() {
        for (long quantity : new long[]{-1, Long.MIN_VALUE,
                InternalStockCountProposal.MAX_QUANTITY_ATOMS + 1, Long.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class,
                () -> service.propose("owner", merchant, store, productId, unitId, quantity));
        }
        assertThrows(IllegalArgumentException.class,
            () -> service.propose("owner", merchant, store, null, unitId, 1));
        assertThrows(IllegalArgumentException.class,
            () -> service.propose("owner", merchant, store, productId, null, 1));
        assertThrows(IllegalArgumentException.class,
            () -> service.read("owner", merchant, store, null));
        assertThrows(IllegalArgumentException.class,
            () -> service.list("owner", merchant, store, -1, 10));
        assertThrows(IllegalArgumentException.class,
            () -> service.list("owner", merchant, store, 0, 51));
        verifyNoInteractions(auth, products, units, repo, audit);
    }

    @Test void readAndListMustFilterByExactStoreAndMerchant() {
        allow();
        UUID id = UUID.randomUUID();
        var candidate = new InternalStockCountProposal(id, merchant, store,
            productId, unitId, 20, actor, Instant.now());
        when(repo.findByIdAndMerchantIdAndStoreIdAndStatus(
                id, merchant, store, Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(candidate));
        assertEquals(id, service.read("owner", merchant, store, id).id());

        when(repo.findByMerchantIdAndStoreIdAndStatus(
            eq(merchant), eq(store), eq(Status.PROPOSED_UNVERIFIED), any()))
            .thenReturn(new SliceImpl<>(List.of(candidate), PageRequest.of(0, 20), false));
        var result = service.list("owner", merchant, store, 0, 20);
        assertFalse(result.hasNext());
        assertEquals(1, result.observations().size());
        assertEquals(id, result.observations().getFirst().id());

        UUID foreignStore = UUID.randomUUID();
        when(auth.requireStorePermission("owner", merchant, foreignStore, PosPermission.MANAGE_CATALOG))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                actor, merchant, foreignStore, MerchantRole.OWNER));
        assertThrows(NoSuchElementException.class,
            () -> service.read("owner", merchant, foreignStore, id));
        verify(repo).findByIdAndMerchantIdAndStoreIdAndStatus(
            id, merchant, foreignStore, Status.PROPOSED_UNVERIFIED);
    }

    @Test void corruptedRepositoryRowsCannotEscapeTenantOrStoreScope() {
        allow();
        UUID id = UUID.randomUUID();
        var foreignStoreEntry = new InternalStockCountProposal(id, merchant,
            UUID.randomUUID(), productId, unitId, 10, actor, Instant.now());
        when(repo.findByIdAndMerchantIdAndStoreIdAndStatus(
            id, merchant, store, Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(foreignStoreEntry));
        assertThrows(IllegalStateException.class,
            () -> service.read("owner", merchant, store, id));

        when(repo.findByMerchantIdAndStoreIdAndStatus(
            eq(merchant), eq(store), eq(Status.PROPOSED_UNVERIFIED), any()))
            .thenReturn(new SliceImpl<>(List.of(foreignStoreEntry),
                PageRequest.of(0, 20), false));
        assertThrows(IllegalStateException.class,
            () -> service.list("owner", merchant, store, 0, 20));
    }

    @Test void persistedEntityCannotRepresentNegativeUnverifiedCount() {
        assertThrows(IllegalArgumentException.class, () ->
            new InternalStockCountProposal(UUID.randomUUID(), merchant, store,
                productId, unitId, -1, actor, Instant.now()));
        assertThrows(IllegalArgumentException.class, () ->
            new InternalStockCountProposal(UUID.randomUUID(), merchant, store,
                productId, unitId, Long.MAX_VALUE, actor, Instant.now()));
    }
    @Test
    void ownerMayCompareExactSameProductAndUnverifiedUnitOnlyAsSignedDelta() {
        allow();
        UUID older = UUID.randomUUID(), newer = UUID.randomUUID();
        var before = new InternalStockCountProposal(older, merchant, store, productId,
            unitId, 20L, actor, Instant.now());
        var after = new InternalStockCountProposal(newer, merchant, store, productId,
            unitId, 7L, actor, Instant.now());
        when(repo.findByIdAndMerchantIdAndStoreIdAndStatus(
            older, merchant, store, Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(before));
        when(repo.findByIdAndMerchantIdAndStoreIdAndStatus(
            newer, merchant, store, Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(after));
        var reduced = service.compare("owner", merchant, store, older, newer);
        assertEquals(-13L, reduced.deltaCountAtoms());
        assertEquals(20L, reduced.fromCountAtoms());
        assertEquals(7L, reduced.toCountAtoms());
        assertEquals(productId, reduced.productId());
        assertEquals(unitId, reduced.unitProposalId());
        assertEquals(InternalStockCountProposalService.ComparisonStatus.COMPARISON_ONLY_UNVERIFIED,
            reduced.status());
        assertEquals(10, InternalStockCountProposalService.Comparison.class
            .getRecordComponents().length);
        var reverse = service.compare("owner", merchant, store, newer, older);
        assertEquals(13L, reverse.deltaCountAtoms());
        verify(repo, never()).save(any());
        verify(repo, never()).saveAndFlush(any());
        verifyNoInteractions(audit, products, units);
    }

    @Test
    void comparisonDeniesCashierBeforeReadingEitherObservation() {
        UUID older = UUID.randomUUID(), newer = UUID.randomUUID();
        when(auth.requireStorePermission(
            "cashier", merchant, store, PosPermission.MANAGE_CATALOG))
            .thenThrow(new AccessDeniedException("denied"));
        assertThrows(AccessDeniedException.class,
            () -> service.compare("cashier", merchant, store, older, newer));
        verifyNoInteractions(repo, products, units, audit);
    }

    @Test
    void comparisonRejectsDuplicateOrMissingIdsBeforeAuthorizationOrDatabase() {
        UUID id = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class,
            () -> service.compare("owner", merchant, store, id, id));
        assertThrows(IllegalArgumentException.class,
            () -> service.compare("owner", merchant, store, null, id));
        assertThrows(IllegalArgumentException.class,
            () -> service.compare("owner", null, store, UUID.randomUUID(), id));
        verifyNoInteractions(auth, repo, products, units, audit);
    }

    @Test
    void comparisonNeverSubtractsDifferentUnverifiedProductOrUnit() {
        allow();
        UUID first = UUID.randomUUID(), other = UUID.randomUUID();
        var before = new InternalStockCountProposal(first, merchant, store, productId,
            unitId, 5L, actor, Instant.now());
        when(repo.findByIdAndMerchantIdAndStoreIdAndStatus(
            first, merchant, store, Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(before));
        when(repo.findByIdAndMerchantIdAndStoreIdAndStatus(
            other, merchant, store, Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(new InternalStockCountProposal(other, merchant, store,
                UUID.randomUUID(), unitId, 15L, actor, Instant.now())));
        assertThrows(NoSuchElementException.class,
            () -> service.compare("owner", merchant, store, first, other));
        when(repo.findByIdAndMerchantIdAndStoreIdAndStatus(
            other, merchant, store, Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(new InternalStockCountProposal(other, merchant, store,
                productId, UUID.randomUUID(), 15L, actor, Instant.now())));
        assertThrows(NoSuchElementException.class,
            () -> service.compare("owner", merchant, store, first, other));
        verify(repo, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test
    void missingOrForeignStoreCountNeverParticipatesInComparison() {
        allow();
        UUID id = UUID.randomUUID(), other = UUID.randomUUID();
        assertThrows(NoSuchElementException.class,
            () -> service.compare("owner", merchant, store, id, other));
        verify(repo).findByIdAndMerchantIdAndStoreIdAndStatus(
            id, merchant, store, Status.PROPOSED_UNVERIFIED);
        verifyNoInteractions(audit);
    }



    @Test
    void continuationOnlyAdvertisesAnAdmissiblePageAndPreservesObservation() {
        allow();
        UUID id = UUID.randomUUID();
        var observation = new InternalStockCountProposal(id, merchant, store,
            productId, unitId, 0L, actor, Instant.now());
        var sort = org.springframework.data.domain.Sort.by(
            org.springframework.data.domain.Sort.Direction.DESC, "createdAt", "id");
        for (int page : new int[]{999, 1000}) {
            var pageable = PageRequest.of(page, 1, sort);
            for (boolean next : new boolean[]{true, false}) {
                when(repo.findByMerchantIdAndStoreIdAndStatus(
                    merchant, store, Status.PROPOSED_UNVERIFIED, pageable))
                    .thenReturn(new SliceImpl<>(List.of(observation), pageable, next));
                var result = service.list("owner", merchant, store, page, 1);
                assertEquals(merchant, result.merchantId());
                assertEquals(store, result.storeId());
                assertEquals(page, result.page());
                assertEquals(1, result.limit());
                assertEquals(page < 1000 && next, result.hasNext());
                assertEquals(List.of(new InternalStockCountProposalService.Receipt(
                    id, merchant, store, productId, unitId, 0L,
                    Status.PROPOSED_UNVERIFIED)), result.observations());
            }
        }
        verify(auth, times(4)).requireStorePermission(
            "owner", merchant, store, PosPermission.MANAGE_CATALOG);
        verify(repo, never()).save(any());
        verify(repo, never()).saveAndFlush(any());
        verifyNoInteractions(products, units, audit);
        clearInvocations(auth, repo);
        assertThrows(IllegalArgumentException.class,
            () -> service.list("owner", merchant, store, 1001, 1));
        verifyNoInteractions(auth, repo, products, units, audit);
    }


    @Test
    void proposalRejectsWrongSameMerchantProductOrUnitBeforeSaving() {
        validSources();
        when(products.findByIdAndMerchantIdAndActiveTrue(productId, merchant))
            .thenReturn(Optional.of(new InternalCatalogProduct(
                UUID.randomUUID(), merchant, "SKU-OTHER", "Wrong product", Instant.now())));
        assertThrows(IllegalStateException.class,
            () -> service.propose("owner", merchant, store, productId, unitId, 5));
        verifyNoInteractions(units, audit);
        when(products.findByIdAndMerchantIdAndActiveTrue(productId, merchant))
            .thenReturn(Optional.of(new InternalCatalogProduct(
                productId, merchant, "SKU-001", "Correct product", Instant.now())));
        when(units.findByIdAndMerchantIdAndStatus(unitId, merchant,
            InternalUnitDefinitionProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(new InternalUnitDefinitionProposal(
                UUID.randomUUID(), merchant, store, "EA", Dimension.COUNT, 0,
                actor, Instant.now())));
        assertThrows(IllegalStateException.class,
            () -> service.propose("owner", merchant, store, productId, unitId, 5));
        verify(repo, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test
    void proposalRejectsMismatchedSavedEvidenceBeforeAudit() {
        validSources();
        for (String field : List.of("id", "merchant", "store", "product", "unit", "quantity", "observer")) {
            when(repo.saveAndFlush(any(InternalStockCountProposal.class))).thenAnswer(invocation -> {
                InternalStockCountProposal candidate = invocation.getArgument(0);
                return new InternalStockCountProposal(
                    field.equals("id") ? UUID.randomUUID() : candidate.getId(),
                    field.equals("merchant") ? UUID.randomUUID() : merchant,
                    field.equals("store") ? UUID.randomUUID() : store,
                    field.equals("product") ? UUID.randomUUID() : productId,
                    field.equals("unit") ? UUID.randomUUID() : unitId,
                    field.equals("quantity") ? 6 : 5,
                    field.equals("observer") ? UUID.randomUUID() : actor,
                    candidate.getCreatedAt());
            });
            assertThrows(IllegalStateException.class,
                () -> service.propose("owner", merchant, store, productId, unitId, 5), field);
        }
        when(repo.saveAndFlush(any(InternalStockCountProposal.class))).thenReturn(null);
        assertThrows(IllegalStateException.class,
            () -> service.propose("owner", merchant, store, productId, unitId, 5));
        verifyNoInteractions(audit);
    }

    @Test
    void exactReadAndBothComparisonOperandsRejectWrongSameScopeIdentity() {
        allow();
        UUID id = UUID.randomUUID(), other = UUID.randomUUID();
        var wrong = new InternalStockCountProposal(UUID.randomUUID(), merchant, store,
            productId, unitId, 3, actor, Instant.now());
        when(repo.findByIdAndMerchantIdAndStoreIdAndStatus(
            id, merchant, store, Status.PROPOSED_UNVERIFIED)).thenReturn(Optional.of(wrong));
        assertThrows(IllegalStateException.class,
            () -> service.read("owner", merchant, store, id));
        assertThrows(IllegalStateException.class,
            () -> service.compare("owner", merchant, store, id, other));
        verify(repo, never()).findByIdAndMerchantIdAndStoreIdAndStatus(
            other, merchant, store, Status.PROPOSED_UNVERIFIED);
        when(repo.findByIdAndMerchantIdAndStoreIdAndStatus(
            id, merchant, store, Status.PROPOSED_UNVERIFIED)).thenReturn(Optional.of(
                new InternalStockCountProposal(id, merchant, store, productId, unitId, 5,
                    actor, Instant.now())));
        when(repo.findByIdAndMerchantIdAndStoreIdAndStatus(
            other, merchant, store, Status.PROPOSED_UNVERIFIED)).thenReturn(Optional.of(wrong));
        assertThrows(IllegalStateException.class,
            () -> service.compare("owner", merchant, store, id, other));
        verifyNoInteractions(audit, products, units);
    }

    @Test
    void malformedPersistedQuantityOrMissingDimensionCannotEscapeReadOrList() {
        allow();
        UUID id = UUID.randomUUID();
        for (String field : List.of("negative", "oversized", "product", "unit", "id", "status")) {
            var row = mock(InternalStockCountProposal.class);
            when(row.getId()).thenReturn(field.equals("id") ? null : id);
            when(row.getMerchantId()).thenReturn(merchant);
            when(row.getStoreId()).thenReturn(store);
            when(row.getProductId()).thenReturn(field.equals("product") ? null : productId);
            when(row.getUnitProposalId()).thenReturn(field.equals("unit") ? null : unitId);
            when(row.getStatus()).thenReturn(field.equals("status") ? null : Status.PROPOSED_UNVERIFIED);
            when(row.getQuantityAtoms()).thenReturn(field.equals("negative") ? -1L
                : field.equals("oversized") ? InternalStockCountProposal.MAX_QUANTITY_ATOMS + 1 : 0L);
            when(repo.findByIdAndMerchantIdAndStoreIdAndStatus(
                id, merchant, store, Status.PROPOSED_UNVERIFIED)).thenReturn(Optional.of(row));
            when(repo.findByMerchantIdAndStoreIdAndStatus(
                eq(merchant), eq(store), eq(Status.PROPOSED_UNVERIFIED), any()))
                .thenReturn(new SliceImpl<>(List.of(row), PageRequest.of(0, 20), false));
            assertThrows(IllegalStateException.class,
                () -> service.read("owner", merchant, store, id), field);
            assertThrows(IllegalStateException.class,
                () -> service.list("owner", merchant, store, 0, 20), field);
        }
        verifyNoInteractions(audit, products, units);
    }

    @Test
    void incompleteExactReadScopeIsRejectedBeforeAnyAuthorizationOrLookup() {
        UUID id = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class,
            () -> service.read("owner", null, store, id));
        assertThrows(IllegalArgumentException.class,
            () -> service.read("owner", merchant, null, id));
        verifyNoInteractions(auth, products, units, repo, audit);
    }


    @Test
    void filteredHistoryUsesExactScopedPairBeforePaginationAndKeepsPageCeiling() {
        allow();
        UUID id = UUID.randomUUID();
        var row = new InternalStockCountProposal(id, merchant, store,
            productId, unitId, 20L, actor, Instant.now());
        var sort = org.springframework.data.domain.Sort.by(
            org.springframework.data.domain.Sort.Direction.DESC, "createdAt", "id");
        for (int page : new int[]{0, 999, 1000}) {
            var pageable = PageRequest.of(page, 1, sort);
            when(repo.findByMerchantIdAndStoreIdAndProductIdAndUnitProposalIdAndStatus(
                merchant, store, productId, unitId, Status.PROPOSED_UNVERIFIED, pageable))
                .thenReturn(new SliceImpl<>(List.of(row), pageable, true));
            var result = service.listByDimension("owner", merchant, store,
                productId, unitId, page, 1);
            assertEquals(List.of(new InternalStockCountProposalService.Receipt(
                id, merchant, store, productId, unitId, 20L, Status.PROPOSED_UNVERIFIED)),
                result.observations());
            assertEquals(page, result.page());
            assertEquals(page < 1000, result.hasNext());
        }
        verify(repo, never()).findByMerchantIdAndStoreIdAndStatus(any(), any(), any(), any());
        verifyNoInteractions(products, units, audit);
    }

    @Test
    void filteredHistoryRejectsWrongDimensionAndMissingPairBeforeLookup() {
        allow();
        for (var row : List.of(
                new InternalStockCountProposal(UUID.randomUUID(), merchant, store,
                    UUID.randomUUID(), unitId, 0L, actor, Instant.now()),
                new InternalStockCountProposal(UUID.randomUUID(), merchant, store,
                    productId, UUID.randomUUID(), 0L, actor, Instant.now()))) {
            when(repo.findByMerchantIdAndStoreIdAndProductIdAndUnitProposalIdAndStatus(
                eq(merchant), eq(store), eq(productId), eq(unitId),
                eq(Status.PROPOSED_UNVERIFIED), any()))
                .thenReturn(new SliceImpl<>(List.of(row), PageRequest.of(0, 20), false));
            assertThrows(IllegalStateException.class, () -> service.listByDimension(
                "owner", merchant, store, productId, unitId, 0, 20));
        }
        clearInvocations(auth, repo);
        assertThrows(IllegalArgumentException.class, () -> service.listByDimension(
            "owner", merchant, store, null, unitId, 0, 20));
        assertThrows(IllegalArgumentException.class, () -> service.listByDimension(
            "owner", merchant, store, productId, null, 0, 20));
        assertThrows(IllegalArgumentException.class, () -> service.listByDimension(
            "owner", merchant, store, productId, unitId, 1001, 20));
        verifyNoInteractions(auth, repo, products, units, audit);
    }

    @Test
    void historyRejectsDuplicateObservationIdentityInBothReadModes() {
        allow();
        UUID id = UUID.randomUUID();
        var first = new InternalStockCountProposal(id, merchant, store,
            productId, unitId, 1L, actor, Instant.now());
        var duplicate = new InternalStockCountProposal(id, merchant, store,
            productId, unitId, 2L, actor, Instant.now());
        var slice = new SliceImpl<>(List.of(first, duplicate), PageRequest.of(0, 2), false);
        when(repo.findByMerchantIdAndStoreIdAndStatus(
            eq(merchant), eq(store), eq(Status.PROPOSED_UNVERIFIED), any()))
            .thenReturn(slice);
        when(repo.findByMerchantIdAndStoreIdAndProductIdAndUnitProposalIdAndStatus(
            eq(merchant), eq(store), eq(productId), eq(unitId),
            eq(Status.PROPOSED_UNVERIFIED), any())).thenReturn(slice);
        assertThrows(IllegalStateException.class,
            () -> service.list("owner", merchant, store, 0, 2));
        assertThrows(IllegalStateException.class, () -> service.listByDimension(
            "owner", merchant, store, productId, unitId, 0, 2));
        verify(repo, never()).saveAndFlush(any());
        verifyNoInteractions(products, units, audit);
    }

    @Test
    void historyRejectsOversizedAndIncompleteContinuingSlicesInBothReadModes() {
        allow();
        var first = new InternalStockCountProposal(UUID.randomUUID(), merchant, store,
            productId, unitId, 0L, actor, Instant.now());
        var second = new InternalStockCountProposal(UUID.randomUUID(), merchant, store,
            productId, unitId, 1L, actor, Instant.now());
        var third = new InternalStockCountProposal(UUID.randomUUID(), merchant, store,
            productId, unitId, 2L, actor, Instant.now());
        var pageable = PageRequest.of(0, 2);
        List<SliceImpl<InternalStockCountProposal>> invalid = List.of(
            new SliceImpl<>(List.of(first, second, third), pageable, false),
            new SliceImpl<>(List.of(first), pageable, true),
            new SliceImpl<>(List.of(), pageable, true));
        for (var slice : invalid) {
            when(repo.findByMerchantIdAndStoreIdAndStatus(
                eq(merchant), eq(store), eq(Status.PROPOSED_UNVERIFIED), any()))
                .thenReturn(slice);
            when(repo.findByMerchantIdAndStoreIdAndProductIdAndUnitProposalIdAndStatus(
                eq(merchant), eq(store), eq(productId), eq(unitId),
                eq(Status.PROPOSED_UNVERIFIED), any())).thenReturn(slice);
            assertThrows(IllegalStateException.class,
                () -> service.list("owner", merchant, store, 0, 2));
            assertThrows(IllegalStateException.class, () -> service.listByDimension(
                "owner", merchant, store, productId, unitId, 0, 2));
        }
        for (var rows : List.of(List.<InternalStockCountProposal>of(), List.of(first),
                List.of(first, second))) {
            var slice = new SliceImpl<>(rows, pageable, false);
            when(repo.findByMerchantIdAndStoreIdAndStatus(
                eq(merchant), eq(store), eq(Status.PROPOSED_UNVERIFIED), any()))
                .thenReturn(slice);
            when(repo.findByMerchantIdAndStoreIdAndProductIdAndUnitProposalIdAndStatus(
                eq(merchant), eq(store), eq(productId), eq(unitId),
                eq(Status.PROPOSED_UNVERIFIED), any())).thenReturn(slice);
            var unfiltered = service.list("owner", merchant, store, 0, 2);
            var filtered = service.listByDimension("owner", merchant, store,
                productId, unitId, 0, 2);
            assertEquals(unfiltered, filtered);
            assertEquals(rows.stream().map(InternalStockCountProposal::getId).toList(),
                filtered.observations().stream()
                    .map(InternalStockCountProposalService.Receipt::id).toList());
            assertFalse(filtered.hasNext());
        }
        verify(repo, never()).saveAndFlush(any());
        verifyNoInteractions(products, units, audit);
    }

    @Test
    void filteredHistoryDeniesCashierBeforeRepositoryRead() {
        when(auth.requireStorePermission("cashier", merchant, store, PosPermission.MANAGE_CATALOG))
            .thenThrow(new AccessDeniedException("Denied"));
        assertThrows(AccessDeniedException.class, () -> service.listByDimension(
            "cashier", merchant, store, productId, unitId, 0, 20));
        verifyNoInteractions(repo, products, units, audit);
    }
}
