package com.fac.pos.catalog.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.catalog.entity.InternalUnitDefinitionProposal.Dimension;
import com.fac.pos.catalog.entity.InternalUnitDefinitionProposal.Status;
import com.fac.pos.catalog.service.InternalUnitDefinitionProposalService;
import com.fac.pos.catalog.service.InternalUnitDefinitionProposalService.UnitProposalReceipt;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.math.BigInteger;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

class InternalUnitProposalWriteControllerTest {
    private final CurrentPosIdentity identity = mock(CurrentPosIdentity.class);
    private final InternalUnitDefinitionProposalService service =
        mock(InternalUnitDefinitionProposalService.class);
    private final Authentication authentication = mock(Authentication.class);
    private final InternalUnitProposalWriteController controller =
        new InternalUnitProposalWriteController(identity, service);
    private final UUID merchant = UUID.randomUUID(), store = UUID.randomUUID(),
        unit = UUID.randomUUID();

    private Map<String, Object> body(Object digits) {
        return Map.of("merchantId", merchant.toString(), "storeId", store.toString(),
            "unitCode", "KG", "dimension", "MASS", "proposedFractionalDigits", digits);
    }

    @Test
    void managerOnlyCreatesAuditedUnverifiedMerchantUnitWithoutCaching() {
        when(identity.requireIdentityId(authentication)).thenReturn("manager");
        var receipt = new UnitProposalReceipt(unit, merchant, store, "KG",
            Dimension.MASS, 3, Status.PROPOSED_UNVERIFIED);
        when(service.propose("manager", merchant, store, "KG", Dimension.MASS, 3))
            .thenReturn(receipt);
        var response = controller.propose(authentication, body(3));
        assertEquals(201, response.getStatusCode().value());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertEquals(Status.PROPOSED_UNVERIFIED, response.getBody().status());
        assertEquals(Dimension.MASS, response.getBody().dimension());
        assertEquals(3, response.getBody().proposedFractionalDigits());
        verify(service, times(1)).propose("manager", merchant, store,
            "KG", Dimension.MASS, 3);
    }

    @Test
    void validLongAndBigIntegerDigitsDoNotRoundValues() {
        when(identity.requireIdentityId(authentication)).thenReturn("owner");
        var receipt = new UnitProposalReceipt(unit, merchant, store, "KG",
            Dimension.MASS, 6, Status.PROPOSED_UNVERIFIED);
        when(service.propose("owner", merchant, store, "KG", Dimension.MASS, 6))
            .thenReturn(receipt);
        assertEquals(201, controller.propose(authentication, body(6L))
            .getStatusCode().value());
        assertEquals(201, controller.propose(authentication, body(BigInteger.valueOf(6)))
            .getStatusCode().value());
        verify(service, times(2)).propose("owner", merchant, store,
            "KG", Dimension.MASS, 6);
    }

    @Test
    void invalidRequestNeverResolvesIdentityOrPersistsAnyUnit() {
        var extraApproval = new HashMap<>(body(3));
        extraApproval.put("approved", true);
        var price = new HashMap<>(body(3));
        price.put("priceMinor", 1900);
        var invalidMerchant = new HashMap<>(body(3));
        invalidMerchant.put("merchantId", "foreign");
        var invalidStore = new HashMap<>(body(3));
        invalidStore.put("storeId", "bad");
        var invalidDimension = new HashMap<>(body(3));
        invalidDimension.put("dimension", "LENGTH");
        var missing = new HashMap<>(body(3));
        missing.remove("dimension");
        for (Map<String, Object> invalid : new Map[]{
                extraApproval, price, invalidMerchant, invalidStore, invalidDimension,
                missing, body(-1), body(7), body(2.5), body("3"),
                body(new BigInteger("9223372036854775808")),
                body(new BigInteger("-9223372036854775809")), Map.of()}) {
            var error = assertThrows(ResponseStatusException.class,
                () -> controller.propose(authentication, invalid));
            assertEquals(400, error.getStatusCode().value());
        }
        verifyNoInteractions(identity, service);
    }

    @Test
    void invalidCodeCannotCreateApprovedUnitOrLeakServiceDetail() {
        when(identity.requireIdentityId(authentication)).thenReturn("owner");
        when(service.propose("owner", merchant, store, "KG", Dimension.MASS, 3))
            .thenThrow(new IllegalArgumentException("invalid unit secret"));
        var error = assertThrows(ResponseStatusException.class,
            () -> controller.propose(authentication, body(3)));
        assertEquals(400, error.getStatusCode().value());
        assertFalse(error.getReason().contains("secret"));
    }

    @Test
    void duplicateMerchantCodeReturnsGeneric409() {
        when(identity.requireIdentityId(authentication)).thenReturn("owner");
        when(service.propose("owner", merchant, store, "KG", Dimension.MASS, 3))
            .thenThrow(new DataIntegrityViolationException("index tenant_user_secret"));
        var error = assertThrows(ResponseStatusException.class,
            () -> controller.propose(authentication, body(3)));
        assertEquals(409, error.getStatusCode().value());
        assertFalse(error.getReason().contains("tenant_user_secret"));
    }

    @Test
    void missingIdentityOrDeniedManagerRoleNeverGetsCreationReceipt() {
        when(identity.requireIdentityId(authentication))
            .thenThrow(new AuthenticationCredentialsNotFoundException("anonymous"));
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> controller.propose(authentication, body(3)));
        verifyNoInteractions(service);
        reset(identity);
        when(identity.requireIdentityId(authentication)).thenReturn("cashier");
        when(service.propose("cashier", merchant, store, "KG", Dimension.MASS, 3))
            .thenThrow(new AccessDeniedException("store denied"));
        assertThrows(AccessDeniedException.class,
            () -> controller.propose(authentication, body(3)));
    }
}
