package com.fac.pos.catalog.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.catalog.entity.InternalCatalogProduct;
import com.fac.pos.catalog.entity.InternalCategoryProposal;
import com.fac.pos.catalog.entity.InternalProductCategoryProposal;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import com.fac.pos.catalog.repository.InternalCategoryProposalRepository;
import com.fac.pos.catalog.repository.InternalProductCategoryProposalRepository;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.SliceImpl;
import org.springframework.security.access.AccessDeniedException;

class InternalProductCategoryProposalServiceTest {
    private final PosAuthorizationService auth = mock(PosAuthorizationService.class);
    private final InternalCatalogProductRepository products =
        mock(InternalCatalogProductRepository.class);
    private final InternalCategoryProposalRepository categories =
        mock(InternalCategoryProposalRepository.class);
    private final InternalProductCategoryProposalRepository assignments =
        mock(InternalProductCategoryProposalRepository.class);
    private final PosAuditService audit = mock(PosAuditService.class);
    private final InternalProductCategoryProposalService service =
        new InternalProductCategoryProposalService(
            auth, products, categories, assignments, audit);

    private final UUID merchant = UUID.randomUUID(), store = UUID.randomUUID();
    private final UUID actor = UUID.randomUUID(), productId = UUID.randomUUID();
    private final UUID categoryId = UUID.randomUUID();

    private void allow() {
        when(auth.requireStorePermission("owner", merchant, store, PosPermission.MANAGE_CATALOG))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                actor, merchant, store, MerchantRole.OWNER));
    }

    private InternalCategoryProposal category(UUID owner) {
        return new InternalCategoryProposal(categoryId, owner, store,
            "DRINKS", "Drinks", actor, Instant.now());
    }

    private void validReferences() {
        allow();
        when(products.findByIdAndMerchantIdAndActiveTrue(productId, merchant))
            .thenReturn(Optional.of(new InternalCatalogProduct(
                productId, merchant, "SKU-01", "Water", Instant.now())));
        when(categories.findByIdAndMerchantIdAndStatus(
            categoryId, merchant, InternalCategoryProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(category(merchant)));
    }

    @Test void authorizedOwnerCanProposeCategoryAndLinkExistingProduct() {
        validReferences();
        when(categories.saveAndFlush(any(InternalCategoryProposal.class)))
            .thenAnswer(call -> call.getArgument(0));
        when(assignments.saveAndFlush(any(InternalProductCategoryProposal.class)))
            .thenAnswer(call -> call.getArgument(0));
        var proposed = service.proposeCategory("owner", merchant, store,
            "DRINKS", "Drinks");
        assertEquals(merchant, proposed.merchantId());
        assertEquals(store, proposed.originStoreId());
        assertEquals("DRINKS", proposed.code());
        assertEquals(InternalCategoryProposal.Status.PROPOSED_UNVERIFIED, proposed.status());

        var linked = service.proposeProductCategory("owner", merchant,
            store, productId, categoryId);
        assertEquals(productId, linked.productId());
        assertEquals(categoryId, linked.categoryId());
        assertEquals(InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED,
            linked.status());
        verify(audit).record(eq(merchant), eq(store), isNull(), eq(actor),
            eq("INTERNAL_CATEGORY_PROPOSED"), eq(proposed.id()), isNull());
        verify(audit).record(eq(merchant), eq(store), isNull(), eq(actor),
            eq("INTERNAL_PRODUCT_CATEGORY_PROPOSED"), eq(linked.id()), isNull());
    }

    @Test void cashierDenialPrecedesEveryRepositoryReadAndWrite() {
        when(auth.requireStorePermission("cashier", merchant, store,
                PosPermission.MANAGE_CATALOG))
            .thenThrow(new AccessDeniedException("Denied"));
        assertThrows(AccessDeniedException.class, () ->
            service.proposeCategory("cashier", merchant, store, "DRINKS", "Drinks"));
        assertThrows(AccessDeniedException.class, () ->
            service.proposeProductCategory("cashier", merchant, store, productId, categoryId));
        assertThrows(AccessDeniedException.class, () ->
            service.listCategories("cashier", merchant, store, 0, 20));
        assertThrows(AccessDeniedException.class, () ->
            service.listProductCategories("cashier", merchant, store, productId, 0, 20));
        verifyNoInteractions(products, categories, assignments, audit);
    }

    @Test void invalidInputsFailBeforeAuthorizationOrWrites() {
        for (String code : new String[]{"", "drinks", "BAD SPACE", "A".repeat(33)}) {
            assertThrows(IllegalArgumentException.class, () ->
                service.proposeCategory("owner", merchant, store, code, "Valid Name"));
        }
        for (String name : new String[]{"", " ", " trailing", "Trailing ", "bad\nname",
                "A".repeat(121), "El\ud800ma", "El\udc00ma", "\udc00\ud800", "El\u0080ma"}) {
            assertThrows(IllegalArgumentException.class, () ->
                service.proposeCategory("owner", merchant, store, "DRINKS", name));
            assertThrows(IllegalArgumentException.class, () ->
                new InternalCategoryProposal(categoryId, merchant, store, "DRINKS",
                    name, actor, Instant.now()));
        }
        assertThrows(IllegalArgumentException.class, () ->
            service.proposeProductCategory("owner", merchant, store, null, categoryId));
        assertThrows(IllegalArgumentException.class, () ->
            service.proposeProductCategory("owner", merchant, store, productId, null));
        assertThrows(IllegalArgumentException.class, () ->
            service.listCategories("owner", merchant, store, -1, 20));
        assertThrows(IllegalArgumentException.class, () ->
            service.listCategories("owner", merchant, store, 0, 51));
        assertThrows(IllegalArgumentException.class, () ->
            service.listProductCategories("owner", merchant, store, null, 0, 20));
        verifyNoInteractions(auth, products, categories, assignments, audit);
    }

    @Test void missingAndCrossTenantProductOrCategoryCannotCreateAssignment() {
        validReferences();
        when(products.findByIdAndMerchantIdAndActiveTrue(productId, merchant))
            .thenReturn(Optional.empty());
        assertThrows(NoSuchElementException.class, () ->
            service.proposeProductCategory("owner", merchant, store, productId, categoryId));
        when(products.findByIdAndMerchantIdAndActiveTrue(productId, merchant))
            .thenReturn(Optional.of(new InternalCatalogProduct(
                productId, UUID.randomUUID(), "SKU-02", "Foreign", Instant.now())));
        assertThrows(IllegalStateException.class, () ->
            service.proposeProductCategory("owner", merchant, store, productId, categoryId));
        when(products.findByIdAndMerchantIdAndActiveTrue(productId, merchant))
            .thenReturn(Optional.of(new InternalCatalogProduct(
                productId, merchant, "SKU-03", "Local", Instant.now())));
        when(categories.findByIdAndMerchantIdAndStatus(
                categoryId, merchant, InternalCategoryProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(category(UUID.randomUUID())));
        assertThrows(IllegalStateException.class, () ->
            service.proposeProductCategory("owner", merchant, store, productId, categoryId));
        verify(assignments, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test void listingRejectsCorruptedTenantAndProductResults() {
        allow();
        var correct = category(merchant);
        when(categories.findByMerchantIdAndStatus(eq(merchant),
            eq(InternalCategoryProposal.Status.PROPOSED_UNVERIFIED), any()))
            .thenReturn(new SliceImpl<>(List.of(correct), PageRequest.of(0, 10), false));
        var result = service.listCategories("owner", merchant, store, 0, 10);
        assertEquals(categoryId, result.categories().getFirst().id());
        assertFalse(result.hasNext());

        when(categories.findByMerchantIdAndStatus(eq(merchant),
            eq(InternalCategoryProposal.Status.PROPOSED_UNVERIFIED), any()))
            .thenReturn(new SliceImpl<>(
                List.of(category(UUID.randomUUID())), PageRequest.of(0, 10), false));
        assertThrows(IllegalStateException.class, () ->
            service.listCategories("owner", merchant, store, 0, 10));

        var wrongProduct = new InternalProductCategoryProposal(
            UUID.randomUUID(), merchant, store, UUID.randomUUID(), categoryId,
            actor, Instant.now());
        when(assignments.findByMerchantIdAndProductIdAndStatus(
            eq(merchant), eq(productId),
            eq(InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED), any()))
            .thenReturn(new SliceImpl<>(
                List.of(wrongProduct), PageRequest.of(0, 10), false));
        assertThrows(IllegalStateException.class, () ->
            service.listProductCategories("owner", merchant, store, productId, 0, 10));
    }

    @Test void reverseCategoryReadAuthorizesAndListsOnlyActiveUnpricedIdentities() {
        allow();
        var category = category(merchant);
        var link = new InternalProductCategoryProposal(UUID.randomUUID(),
            merchant, store, productId, categoryId, actor, Instant.now());
        var product = new InternalCatalogProduct(productId, merchant,
            "SKU-01", "Water", Instant.now());
        when(categories.findByIdAndMerchantIdAndStatus(
            categoryId, merchant, InternalCategoryProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(category));
        when(assignments.findActiveProductHistoryForCategory(
            eq(merchant), eq(categoryId),
            eq(InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED), any()))
            .thenReturn(new SliceImpl<>(List.of(link), PageRequest.of(0, 20), false));
        when(products.findByMerchantIdAndIdInAndActiveTrue(merchant, List.of(productId)))
            .thenReturn(List.of(product));

        var result = service.listProposedCategoryProducts(
            "owner", merchant, store, categoryId, 0, 20);
        assertEquals(merchant, result.merchantId());
        assertEquals(store, result.storeId());
        assertEquals(categoryId, result.categoryId());
        assertEquals(InternalCategoryProposal.Status.PROPOSED_UNVERIFIED, result.status());
        assertFalse(result.hasNext());
        assertEquals(1, result.products().size());
        var entry = result.products().getFirst();
        assertEquals(link.getId(), entry.proposalId());
        assertEquals(productId, entry.productId());
        assertEquals("SKU-01", entry.sku());
        assertEquals("Water", entry.description());
        assertEquals(InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED, entry.status());
        verify(auth).requireStorePermission("owner", merchant, store, PosPermission.MANAGE_CATALOG);
        verify(assignments).findActiveProductHistoryForCategory(
            eq(merchant), eq(categoryId),
            eq(InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED), any());
        verify(products).findByMerchantIdAndIdInAndActiveTrue(merchant, List.of(productId));
        verifyNoInteractions(audit);
    }

    @Test void categoryListsRetainLastPageRowsButNeverAdvertisePage1001() {
        allow();
        var category = category(merchant);
        var link = new InternalProductCategoryProposal(UUID.randomUUID(),
            merchant, store, productId, categoryId, actor, Instant.now());
        var product = new InternalCatalogProduct(productId, merchant,
            "SKU-01", "Water", Instant.now());
        when(categories.findByIdAndMerchantIdAndStatus(
            categoryId, merchant, InternalCategoryProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(category));
        when(products.findByMerchantIdAndIdInAndActiveTrue(merchant, List.of(productId)))
            .thenReturn(List.of(product));
        for (int page : new int[] {999, 1000}) {
            for (boolean more : new boolean[] {true, false}) {
                var pageable = PageRequest.of(page, 1,
                    org.springframework.data.domain.Sort.by(
                        org.springframework.data.domain.Sort.Direction.DESC, "createdAt", "id"));
                when(categories.findByMerchantIdAndStatus(
                    merchant, InternalCategoryProposal.Status.PROPOSED_UNVERIFIED, pageable))
                    .thenReturn(new SliceImpl<>(List.of(category), pageable, more));
                when(assignments.findByMerchantIdAndProductIdAndStatus(
                    merchant, productId, InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED,
                    pageable)).thenReturn(new SliceImpl<>(List.of(link), pageable, more));
                when(assignments.findActiveProductHistoryForCategory(
                    merchant, categoryId, InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED,
                    pageable)).thenReturn(new SliceImpl<>(List.of(link), pageable, more));

                var listed = service.listCategories("owner", merchant, store, page, 1);
                var assigned = service.listProductCategories(
                    "owner", merchant, store, productId, page, 1);
                var reversed = service.listProposedCategoryProducts(
                    "owner", merchant, store, categoryId, page, 1);
                boolean expected = page < 1000 && more;
                assertEquals(expected, listed.hasNext());
                assertEquals(expected, assigned.hasNext());
                assertEquals(expected, reversed.hasNext());
                assertEquals(page, listed.page());
                assertEquals(page, assigned.page());
                assertEquals(page, reversed.page());
                assertEquals(merchant, listed.merchantId());
                assertEquals(store, assigned.storeId());
                assertEquals(categoryId, reversed.categoryId());
                assertEquals(1, listed.categories().size());
                assertEquals(1, assigned.assignments().size());
                assertEquals(1, reversed.products().size());
                assertEquals(categoryId, listed.categories().getFirst().id());
                assertEquals(link.getId(), assigned.assignments().getFirst().id());
                assertEquals(productId, reversed.products().getFirst().productId());
                assertEquals("SKU-01", reversed.products().getFirst().sku());
                assertEquals(InternalCategoryProposal.Status.PROPOSED_UNVERIFIED, reversed.status());
            }
        }
        verify(auth, times(12)).requireStorePermission(
            "owner", merchant, store, PosPermission.MANAGE_CATALOG);
        verify(categories, never()).saveAndFlush(any());
        verify(assignments, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test void reverseCategoryReadRequiresPermissionBeforeAnyRepositoryAccess() {
        when(auth.requireStorePermission("cashier", merchant, store,
            PosPermission.MANAGE_CATALOG))
            .thenThrow(new AccessDeniedException("Denied"));
        assertThrows(AccessDeniedException.class, () ->
            service.listProposedCategoryProducts("cashier", merchant, store, categoryId, 0, 20));
        verifyNoInteractions(products, categories, assignments, audit);
    }

    @Test void reverseCategoryReadRejectsUnknownCategoryBeforeProductQuery() {
        allow();
        when(categories.findByIdAndMerchantIdAndStatus(
            categoryId, merchant, InternalCategoryProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.empty());
        assertThrows(NoSuchElementException.class, () ->
            service.listProposedCategoryProducts("owner", merchant, store, categoryId, 0, 20));
        verifyNoInteractions(products, assignments, audit);
    }

    @Test void reverseCategoryReadRejectsCorruptTenantOrDisabledRow() {
        allow();
        when(categories.findByIdAndMerchantIdAndStatus(
            categoryId, merchant, InternalCategoryProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(category(merchant)));
        var link = new InternalProductCategoryProposal(UUID.randomUUID(),
            merchant, store, productId, categoryId, actor, Instant.now());
        when(assignments.findActiveProductHistoryForCategory(
            eq(merchant), eq(categoryId),
            eq(InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED), any()))
            .thenReturn(new SliceImpl<>(List.of(link), PageRequest.of(0, 20), false));
        when(products.findByMerchantIdAndIdInAndActiveTrue(merchant, List.of(productId)))
            .thenReturn(List.of());
        assertThrows(IllegalStateException.class, () ->
            service.listProposedCategoryProducts("owner", merchant, store, categoryId, 0, 20));
        when(products.findByMerchantIdAndIdInAndActiveTrue(merchant, List.of(productId)))
            .thenReturn(List.of(new InternalCatalogProduct(productId, UUID.randomUUID(),
                "SKU-WRONG", "Foreign", Instant.now())));
        assertThrows(IllegalStateException.class, () ->
            service.listProposedCategoryProducts("owner", merchant, store, categoryId, 0, 20));
        var wrongCategory = new InternalProductCategoryProposal(UUID.randomUUID(),
            merchant, store, productId, UUID.randomUUID(), actor, Instant.now());
        when(assignments.findActiveProductHistoryForCategory(
            eq(merchant), eq(categoryId),
            eq(InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED), any()))
            .thenReturn(new SliceImpl<>(List.of(wrongCategory), PageRequest.of(0, 20), false));
        assertThrows(IllegalStateException.class, () ->
            service.listProposedCategoryProducts("owner", merchant, store, categoryId, 0, 20));
    }

    @Test void reverseCategoryReadInvalidInputsAndEmptyPageStaySafe() {
        assertThrows(IllegalArgumentException.class, () ->
            service.listProposedCategoryProducts("owner", merchant, store, null, 0, 20));
        assertThrows(IllegalArgumentException.class, () ->
            service.listProposedCategoryProducts("owner", merchant, store, categoryId, -1, 20));
        assertThrows(IllegalArgumentException.class, () ->
            service.listProposedCategoryProducts("owner", merchant, store, categoryId, 0, 51));
        verifyNoInteractions(auth, products, categories, assignments, audit);

        allow();
        when(categories.findByIdAndMerchantIdAndStatus(
            categoryId, merchant, InternalCategoryProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(category(merchant)));
        when(assignments.findActiveProductHistoryForCategory(
            eq(merchant), eq(categoryId),
            eq(InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED), any()))
            .thenReturn(new SliceImpl<>(List.of(), PageRequest.of(0, 20), false));
        var empty = service.listProposedCategoryProducts(
            "owner", merchant, store, categoryId, 0, 20);
        assertEquals(List.of(), empty.products());
        assertFalse(empty.hasNext());
        verify(products, never()).findByMerchantIdAndIdInAndActiveTrue(
            any(), anyList());
    }


    @Test void historicalCategoryLabelsAreRejectedBeforePublicationOrNewAssignments() {
        validReferences();
        var historical = spy(category(merchant));
        when(categories.findByMerchantIdAndStatus(eq(merchant),
            eq(InternalCategoryProposal.Status.PROPOSED_UNVERIFIED), any()))
            .thenReturn(new SliceImpl<>(List.of(historical), PageRequest.of(0, 20), false));
        when(categories.findByIdAndMerchantIdAndStatus(categoryId, merchant,
            InternalCategoryProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(historical));

        for (String label : List.of("Bad\tName", "\u2003Name", "El\ud800ma",
                "🍎".repeat(61))) {
            doReturn(label).when(historical).getDisplayName();
            assertThrows(IllegalStateException.class, () ->
                service.listCategories("owner", merchant, store, 0, 20));
            assertThrows(IllegalStateException.class, () ->
                service.listProposedCategoryProducts("owner", merchant, store, categoryId, 0, 20));
            assertThrows(IllegalStateException.class, () ->
                service.proposeProductCategory("owner", merchant, store, productId, categoryId));
        }
        doReturn("İçecek 🍎").when(historical).getDisplayName();
        assertEquals("İçecek 🍎",
            service.listCategories("owner", merchant, store, 0, 20).categories().getFirst().displayName());
        verifyNoInteractions(assignments, audit);
        verify(categories, never()).saveAndFlush(any());
    }

    @Test void categoryProductProjectionUsesTheSameLabelAdmissionAsCatalogSearch() {
        allow();
        when(categories.findByIdAndMerchantIdAndStatus(categoryId, merchant,
            InternalCategoryProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(category(merchant)));
        var link = new InternalProductCategoryProposal(UUID.randomUUID(),
            merchant, store, productId, categoryId, actor, Instant.now());
        when(assignments.findActiveProductHistoryForCategory(eq(merchant), eq(categoryId),
            eq(InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED), any()))
            .thenReturn(new SliceImpl<>(List.of(link), PageRequest.of(0, 20), false));

        for (String label : List.of("Elma\tKutu", "\u2003Elma", "El\ud800ma",
                "🍎".repeat(101))) {
            when(products.findByMerchantIdAndIdInAndActiveTrue(merchant, List.of(productId)))
                .thenReturn(List.of(new InternalCatalogProduct(productId, merchant,
                    "SKU-01", label, Instant.now())));
            assertThrows(IllegalStateException.class, () ->
                service.listProposedCategoryProducts("owner", merchant, store, categoryId, 0, 20));
        }
        when(products.findByMerchantIdAndIdInAndActiveTrue(merchant, List.of(productId)))
            .thenReturn(List.of(new InternalCatalogProduct(productId, merchant,
                "SKU-01", "İncir 🍎", Instant.now())));
        var result = service.listProposedCategoryProducts("owner", merchant, store, categoryId, 0, 20);
        assertEquals(link.getId(), result.products().getFirst().proposalId());
        assertEquals(productId, result.products().getFirst().productId());
        assertEquals("İncir 🍎", result.products().getFirst().description());
        verifyNoInteractions(audit);
        verify(products, never()).saveAndFlush(any());
        verify(assignments, never()).saveAndFlush(any());
    }


    @Test void invalidCategorySliceShapesAndDuplicateCodesFailClosed() {
        allow();
        var first = category(merchant);
        var duplicateCode = new InternalCategoryProposal(UUID.randomUUID(), merchant, store,
            "DRINKS", "Different label", actor, Instant.now());
        var second = new InternalCategoryProposal(UUID.randomUUID(), merchant, store,
            "FOOD", "Food", actor, Instant.now());
        for (var invalid : List.of(
                new SliceImpl<>(List.of(first, second), PageRequest.of(0, 1), false),
                new SliceImpl<>(List.of(first), PageRequest.of(0, 2), true),
                new SliceImpl<>(List.<InternalCategoryProposal>of(), PageRequest.of(0, 2), true),
                new SliceImpl<>(List.of(first, first), PageRequest.of(0, 2), false),
                new SliceImpl<>(List.of(first, duplicateCode), PageRequest.of(0, 2), false))) {
            when(categories.findByMerchantIdAndStatus(eq(merchant),
                eq(InternalCategoryProposal.Status.PROPOSED_UNVERIFIED), any())).thenReturn(invalid);
            assertThrows(IllegalStateException.class, () ->
                service.listCategories("owner", merchant, store, 0, invalid.getSize()));
        }
        when(categories.findByMerchantIdAndStatus(eq(merchant),
            eq(InternalCategoryProposal.Status.PROPOSED_UNVERIFIED), any()))
            .thenReturn(new SliceImpl<>(List.of(first, second), PageRequest.of(0, 2), true));
        assertEquals(List.of(first.getId(), second.getId()), service.listCategories(
            "owner", merchant, store, 0, 2).categories().stream().map(
                InternalProductCategoryProposalService.CategoryReceipt::id).toList());
        verifyNoInteractions(products, assignments, audit);
    }

    @Test void categoryAssignmentsRejectRepeatedLinkBeforeReadingProducts() {
        validReferences();
        var first = new InternalProductCategoryProposal(UUID.randomUUID(),
            merchant, store, productId, categoryId, actor, Instant.now());
        var duplicate = new InternalProductCategoryProposal(UUID.randomUUID(),
            merchant, store, productId, categoryId, actor, Instant.now());
        var impossible = new SliceImpl<>(List.of(first, duplicate), PageRequest.of(0, 20), false);
        when(assignments.findByMerchantIdAndProductIdAndStatus(eq(merchant), eq(productId),
            eq(InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED), any()))
            .thenReturn(impossible);
        when(assignments.findActiveProductHistoryForCategory(eq(merchant), eq(categoryId),
            eq(InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED), any()))
            .thenReturn(impossible);
        assertThrows(IllegalStateException.class, () ->
            service.listProductCategories("owner", merchant, store, productId, 0, 20));
        assertThrows(IllegalStateException.class, () ->
            service.listProposedCategoryProducts("owner", merchant, store, categoryId, 0, 20));
        verify(products, never()).findByMerchantIdAndIdInAndActiveTrue(any(), anyList());
        verifyNoInteractions(audit);
    }

    @Test void wrongSameMerchantReferenceCannotCreateAnAssignmentOrReadReversePage() {
        validReferences();
        when(products.findByIdAndMerchantIdAndActiveTrue(productId, merchant))
            .thenReturn(Optional.of(new InternalCatalogProduct(UUID.randomUUID(), merchant,
                "OTHER", "Other", Instant.now())));
        assertThrows(IllegalStateException.class, () ->
            service.proposeProductCategory("owner", merchant, store, productId, categoryId));
        validReferences();
        when(categories.findByIdAndMerchantIdAndStatus(categoryId, merchant,
            InternalCategoryProposal.Status.PROPOSED_UNVERIFIED)).thenReturn(Optional.of(
                new InternalCategoryProposal(UUID.randomUUID(), merchant, store,
                    "OTHER", "Other", actor, Instant.now())));
        assertThrows(IllegalStateException.class, () ->
            service.proposeProductCategory("owner", merchant, store, productId, categoryId));
        assertThrows(IllegalStateException.class, () ->
            service.listProposedCategoryProducts("owner", merchant, store, categoryId, 0, 20));
        verifyNoInteractions(assignments, audit);
    }

    @Test void reverseCategoryRejectsExtraAndUnrequestedProducts() {
        validReferences();
        var link = new InternalProductCategoryProposal(UUID.randomUUID(),
            merchant, store, productId, categoryId, actor, Instant.now());
        when(assignments.findActiveProductHistoryForCategory(eq(merchant), eq(categoryId),
            eq(InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED), any()))
            .thenReturn(new SliceImpl<>(List.of(link), PageRequest.of(0, 20), false));
        var expected = new InternalCatalogProduct(productId, merchant, "SKU-01", "Water", Instant.now());
        var extra = new InternalCatalogProduct(UUID.randomUUID(), merchant, "SKU-02", "Other", Instant.now());
        for (var invalid : List.of(List.of(expected, extra), List.of(extra))) {
            when(products.findByMerchantIdAndIdInAndActiveTrue(merchant, List.of(productId)))
                .thenReturn(invalid);
            assertThrows(IllegalStateException.class, () ->
                service.listProposedCategoryProducts("owner", merchant, store, categoryId, 0, 20));
        }
        when(products.findByMerchantIdAndIdInAndActiveTrue(merchant, List.of(productId)))
            .thenReturn(List.of(expected));
        assertEquals(productId, service.listProposedCategoryProducts("owner", merchant,
            store, categoryId, 0, 20).products().getFirst().productId());
        verifyNoInteractions(audit);
    }

}
