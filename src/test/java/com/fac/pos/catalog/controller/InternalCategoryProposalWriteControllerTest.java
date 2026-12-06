package com.fac.pos.catalog.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.catalog.entity.InternalCategoryProposal;
import com.fac.pos.catalog.entity.InternalProductCategoryProposal;
import com.fac.pos.catalog.service.InternalProductCategoryProposalService;
import com.fac.pos.catalog.service.InternalProductCategoryProposalService.CategoryReceipt;
import com.fac.pos.catalog.service.InternalProductCategoryProposalService.AssignmentReceipt;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

class InternalCategoryProposalWriteControllerTest {
    private final CurrentPosIdentity identity = mock(CurrentPosIdentity.class);
    private final InternalProductCategoryProposalService proposals =
        mock(InternalProductCategoryProposalService.class);
    private final Authentication authentication = mock(Authentication.class);
    private final InternalCategoryProposalWriteController controller =
        new InternalCategoryProposalWriteController(identity, proposals);
    private final UUID merchant = UUID.randomUUID(), store = UUID.randomUUID();
    private final UUID product = UUID.randomUUID(), category = UUID.randomUUID();

    private Map<String, Object> categoryBody() {
        return Map.of("merchantId", merchant.toString(),
            "storeId", store.toString(), "code", "FOOD",
            "displayName", "Food");
    }

    private Map<String, Object> assignmentBody() {
        return Map.of("merchantId", merchant.toString(),
            "storeId", store.toString(), "categoryId", category.toString());
    }

    @Test
    void categoryProposalUsesVerifiedActorAndReturnsOnlyUnapprovedEvidence() {
        when(identity.requireIdentityId(authentication)).thenReturn("owner");
        var receipt = new CategoryReceipt(category, merchant, store, "FOOD", "Food",
            InternalCategoryProposal.Status.PROPOSED_UNVERIFIED);
        when(proposals.proposeCategory("owner", merchant, store, "FOOD", "Food"))
            .thenReturn(receipt);
        var response = controller.proposeCategory(authentication, categoryBody());
        assertEquals(201, response.getStatusCode().value());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertEquals(InternalCategoryProposal.Status.PROPOSED_UNVERIFIED,
            response.getBody().status());
        verify(proposals).proposeCategory("owner", merchant, store, "FOOD", "Food");
    }

    @Test
    void assignmentProposalDoesNotApproveOrChangeStock() {
        when(identity.requireIdentityId(authentication)).thenReturn("manager");
        var receipt = new AssignmentReceipt(UUID.randomUUID(), merchant, store,
            product, category, InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED);
        when(proposals.proposeProductCategory("manager", merchant, store, product, category))
            .thenReturn(receipt);
        var response = controller.proposeProductCategory(
            authentication, product, assignmentBody());
        assertEquals(201, response.getStatusCode().value());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertEquals(InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED,
            response.getBody().status());
        verify(proposals).proposeProductCategory(
            "manager", merchant, store, product, category);
    }

    @Test
    void malformedAndExtraFieldsFailBeforePrincipalOrPersistence() {
        var invalidCategory = new HashMap<>(categoryBody());
        invalidCategory.put("status", "APPROVED");
        var invalidCategoryType = new HashMap<>(categoryBody());
        invalidCategoryType.put("code", 123);
        var invalidMerchant = new HashMap<>(categoryBody());
        invalidMerchant.put("merchantId", "not-uuid");
        var invalidCategoryName = new HashMap<>(categoryBody());
        invalidCategoryName.remove("displayName");
        for (var body : new Map[]{invalidCategory, invalidCategoryType,
                invalidMerchant, invalidCategoryName, Map.of()}) {
            var error = assertThrows(ResponseStatusException.class,
                () -> controller.proposeCategory(authentication, body));
            assertEquals(400, error.getStatusCode().value());
        }
        var invalidAssignment = new HashMap<>(assignmentBody());
        invalidAssignment.put("unitPriceMinor", 100);
        var invalidAssignmentId = new HashMap<>(assignmentBody());
        invalidAssignmentId.put("categoryId", "nope");
        for (var body : new Map[]{invalidAssignment, invalidAssignmentId, Map.of()}) {
            var error = assertThrows(ResponseStatusException.class,
                () -> controller.proposeProductCategory(authentication, product, body));
            assertEquals(400, error.getStatusCode().value());
        }
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> controller.proposeProductCategory(authentication, null,
                assignmentBody())).getStatusCode().value());
        verifyNoInteractions(identity, proposals);
    }

    @Test
    void serverSideValidationDoesNotWriteProposals() {
        when(identity.requireIdentityId(authentication)).thenReturn("owner");
        when(proposals.proposeCategory("owner", merchant, store, "FOOD", "Food"))
            .thenThrow(new IllegalArgumentException("invalid"));
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> controller.proposeCategory(authentication, categoryBody()))
            .getStatusCode().value());
    }

    @Test
    void duplicateProposalConflictsRemainExplicitAndSafe() {
        when(identity.requireIdentityId(authentication)).thenReturn("owner");
        when(proposals.proposeCategory("owner", merchant, store, "FOOD", "Food"))
            .thenThrow(new DataIntegrityViolationException("duplicate category"));
        when(proposals.proposeProductCategory("owner", merchant, store, product, category))
            .thenThrow(new DataIntegrityViolationException("duplicate association"));
        var catError = assertThrows(ResponseStatusException.class,
            () -> controller.proposeCategory(authentication, categoryBody()));
        var assocError = assertThrows(ResponseStatusException.class,
            () -> controller.proposeProductCategory(authentication, product,
                assignmentBody()));
        assertEquals(409, catError.getStatusCode().value());
        assertEquals(409, assocError.getStatusCode().value());
        assertFalse(catError.getReason().contains("duplicate category"));
    }

    @Test
    void unknownProductOrCategoryCannotCreateAssociation() {
        when(identity.requireIdentityId(authentication)).thenReturn("owner");
        when(proposals.proposeProductCategory("owner", merchant, store, product, category))
            .thenThrow(new NoSuchElementException("foreign product"));
        var error = assertThrows(ResponseStatusException.class,
            () -> controller.proposeProductCategory(authentication, product,
                assignmentBody()));
        assertEquals(404, error.getStatusCode().value());
        assertFalse(error.getReason().contains("foreign product"));
    }

    @Test
    void anonymousAndDeniedRolesNeverReceiveProposalReceipt() {
        when(identity.requireIdentityId(authentication))
            .thenThrow(new AuthenticationCredentialsNotFoundException("anon"));
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> controller.proposeCategory(authentication, categoryBody()));
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> controller.proposeProductCategory(authentication, product,
                assignmentBody()));
        verifyNoInteractions(proposals);
        reset(identity);
        when(identity.requireIdentityId(authentication)).thenReturn("cashier");
        when(proposals.proposeCategory("cashier", merchant, store, "FOOD", "Food"))
            .thenThrow(new AccessDeniedException("denied"));
        when(proposals.proposeProductCategory("cashier", merchant, store, product, category))
            .thenThrow(new AccessDeniedException("denied"));
        assertThrows(AccessDeniedException.class,
            () -> controller.proposeCategory(authentication, categoryBody()));
        assertThrows(AccessDeniedException.class,
            () -> controller.proposeProductCategory(authentication, product,
                assignmentBody()));
    }
}
