package com.fac.pos.catalog.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.catalog.entity.InternalCategoryProposal;
import com.fac.pos.catalog.entity.InternalProductCategoryProposal;
import com.fac.pos.catalog.service.InternalProductCategoryProposalService;
import com.fac.pos.catalog.service.InternalProductCategoryProposalService.AssignmentPage;
import com.fac.pos.catalog.service.InternalProductCategoryProposalService.AssignmentReceipt;
import com.fac.pos.catalog.service.InternalProductCategoryProposalService.CategoryPage;
import com.fac.pos.catalog.service.InternalProductCategoryProposalService.CategoryReceipt;
import com.fac.pos.catalog.service.InternalProductCategoryProposalService.CategoryProductEntry;
import com.fac.pos.catalog.service.InternalProductCategoryProposalService.CategoryProductPage;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

/** Read-only manager previews may never claim an approved category. */
class InternalCategoryProposalReadControllerTest {
    private final CurrentPosIdentity identity = mock(CurrentPosIdentity.class);
    private final InternalProductCategoryProposalService service =
        mock(InternalProductCategoryProposalService.class);
    private final Authentication authentication = mock(Authentication.class);
    private final InternalCategoryProposalReadController controller =
        new InternalCategoryProposalReadController(identity, service);
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID product = UUID.randomUUID();
    private final UUID category = UUID.randomUUID();

    @Test
    void verifiedManagerListsOnlyUnverifiedCategoriesWithoutHttpCaching() {
        when(identity.requireIdentityId(authentication)).thenReturn("manager");
        var receipt = new CategoryReceipt(category, merchant, store, "FOOD", "Food",
            InternalCategoryProposal.Status.PROPOSED_UNVERIFIED);
        when(service.listCategories("manager", merchant, store, 0, 20))
            .thenReturn(new CategoryPage(merchant, store, 0, 20, false,
                List.of(receipt)));

        var response = controller.listCategories(authentication, merchant, store, 0, 20);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertEquals(List.of(receipt), response.getBody().categories());
        assertEquals(InternalCategoryProposal.Status.PROPOSED_UNVERIFIED,
            response.getBody().categories().getFirst().status());
        verify(service).listCategories("manager", merchant, store, 0, 20);
    }

    @Test
    void productAssignmentsAreReadOnlyAndPreserveUnverifiedStatus() {
        when(identity.requireIdentityId(authentication)).thenReturn("owner");
        var item = new AssignmentReceipt(UUID.randomUUID(), merchant, store,
            product, category, InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED);
        when(service.listProductCategories("owner", merchant, store, product, 1, 10))
            .thenReturn(new AssignmentPage(merchant, store, product, 1, 10, false,
                List.of(item)));
        var response = controller.listAssignments(authentication, merchant,
            store, product, 1, 10);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertEquals(product, response.getBody().productId());
        assertEquals(InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED,
            response.getBody().assignments().getFirst().status());
        verify(service).listProductCategories("owner", merchant, store, product, 1, 10);
    }

    @Test
    void pageValidationHappensBeforeIdentityAndDataAccess() {
        for (int[] value : new int[][] {{-1, 20}, {1001, 20}, {0, 0}, {0, 51}}) {
            var error = assertThrows(ResponseStatusException.class,
                () -> controller.listCategories(authentication, merchant, store,
                    value[0], value[1]));
            assertEquals(400, error.getStatusCode().value());
            assertThrows(ResponseStatusException.class,
                () -> controller.listAssignments(authentication, merchant, store,
                    product, value[0], value[1]));
            assertThrows(ResponseStatusException.class,
                () -> controller.listProposedCategoryProducts(authentication,
                    merchant, store, category, value[0], value[1]));
        }
        verifyNoInteractions(identity, service);
    }

    @Test
    void anonymousOrDeniedActorNeverGetsProposalResults() {
        when(identity.requireIdentityId(authentication))
            .thenThrow(new AuthenticationCredentialsNotFoundException("anonymous"));
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> controller.listCategories(authentication, merchant, store, 0, 20));
        verifyNoInteractions(service);
        reset(identity);
        when(identity.requireIdentityId(authentication)).thenReturn("cashier");
        when(service.listCategories("cashier", merchant, store, 0, 20))
            .thenThrow(new AccessDeniedException("denied"));
        assertThrows(AccessDeniedException.class,
            () -> controller.listCategories(authentication, merchant, store, 0, 20));
    }

    @Test
    void privilegedReverseCategoryReadReturnsNoStoreAndOnlyUnverifiedIdentity() {
        when(identity.requireIdentityId(authentication)).thenReturn("manager");
        var productEntry = new CategoryProductEntry(UUID.randomUUID(), store,
            product, "SKU-01", "Water",
            InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED);
        when(service.listProposedCategoryProducts(
            "manager", merchant, store, category, 0, 20))
            .thenReturn(new CategoryProductPage(merchant, store, category,
                InternalCategoryProposal.Status.PROPOSED_UNVERIFIED, 0, 20,
                false, List.of(productEntry)));

        var response = controller.listProposedCategoryProducts(authentication,
            merchant, store, category, 0, 20);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertEquals(category, response.getBody().categoryId());
        assertEquals(InternalCategoryProposal.Status.PROPOSED_UNVERIFIED,
            response.getBody().status());
        assertEquals("Water", response.getBody().products().getFirst().description());
        verify(service).listProposedCategoryProducts(
            "manager", merchant, store, category, 0, 20);
    }

    @Test
    void unknownCategoryReturnsSanitized404AndNoSuccessfulPage() {
        when(identity.requireIdentityId(authentication)).thenReturn("owner");
        when(service.listProposedCategoryProducts(
            "owner", merchant, store, category, 0, 20))
            .thenThrow(new NoSuchElementException("private database detail"));
        var error = assertThrows(ResponseStatusException.class,
            () -> controller.listProposedCategoryProducts(authentication,
                merchant, store, category, 0, 20));
        assertEquals(404, error.getStatusCode().value());
        assertFalse(error.getReason().contains("private database detail"));
    }

    @Test
    void anonymousOrDeniedReverseCategoryReadNeverReturnsIdentityDetails() {
        when(identity.requireIdentityId(authentication))
            .thenThrow(new AuthenticationCredentialsNotFoundException("anonymous"));
        assertThrows(AuthenticationCredentialsNotFoundException.class, () ->
            controller.listProposedCategoryProducts(authentication,
                merchant, store, category, 0, 20));
        verifyNoInteractions(service);
        reset(identity);
        when(identity.requireIdentityId(authentication)).thenReturn("cashier");
        when(service.listProposedCategoryProducts(
            "cashier", merchant, store, category, 0, 20))
            .thenThrow(new AccessDeniedException("denied"));
        assertThrows(AccessDeniedException.class, () ->
            controller.listProposedCategoryProducts(authentication,
                merchant, store, category, 0, 20));
    }

}
