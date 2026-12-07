package com.fac.pos.inventory.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.identity.adapter.CurrentPosIdentity;
import com.fac.pos.inventory.entity.InternalStockCountProposal.Status;
import com.fac.pos.inventory.service.InternalStockCountProposalService;
import com.fac.pos.inventory.service.InternalStockCountProposalService.Receipt;
import java.math.BigInteger;
import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

class InternalStockCountProposalWriteControllerTest {
    private final CurrentPosIdentity identity = mock(CurrentPosIdentity.class);
    private final InternalStockCountProposalService service =
        mock(InternalStockCountProposalService.class);
    private final Authentication authentication = mock(Authentication.class);
    private final InternalStockCountProposalWriteController controller =
        new InternalStockCountProposalWriteController(identity, service);
    private final UUID merchant = UUID.randomUUID(), store = UUID.randomUUID(),
        product = UUID.randomUUID(), unit = UUID.randomUUID(), id = UUID.randomUUID();

    private Map<String, Object> body(Object atoms) {
        return Map.of("merchantId", merchant.toString(), "storeId", store.toString(),
            "productId", product.toString(), "unitProposalId", unit.toString(),
            "quantityAtoms", atoms);
    }

    @Test
    void managerSubmitsOnlyHistoricalUnverifiedObservationWithNoStore() {
        when(identity.requireIdentityId(authentication)).thenReturn("manager");
        var receipt = new Receipt(id, merchant, store, product, unit,
            1000000000000L, Status.PROPOSED_UNVERIFIED);
        when(service.propose("manager", merchant, store, product, unit,
            1000000000000L)).thenReturn(receipt);
        var response = controller.propose(authentication, body(1000000000000L));
        assertEquals(201, response.getStatusCode().value());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertEquals(Status.PROPOSED_UNVERIFIED, response.getBody().status());
        assertEquals(1000000000000L, response.getBody().quantityAtoms());
        verify(service, times(1)).propose("manager", merchant, store, product,
            unit, 1000000000000L);
    }

    @Test
    void integerAndZeroAtomsCanBeProposedWithoutAssumingStockBalance() {
        when(identity.requireIdentityId(authentication)).thenReturn("owner");
        var receipt = new Receipt(id, merchant, store, product, unit,
            0L, Status.PROPOSED_UNVERIFIED);
        when(service.propose("owner", merchant, store, product, unit, 0L))
            .thenReturn(receipt);
        assertEquals(201, controller.propose(authentication, body(0))
            .getStatusCode().value());
        verify(service).propose("owner", merchant, store, product, unit, 0L);
    }

    @Test
    void invalidBodiesFailBeforeActorOrDataAccess() {
        var withStock = new HashMap<>(body(5));
        withStock.put("availableStock", 9);
        var withActor = new HashMap<>(body(5));
        withActor.put("actorId", UUID.randomUUID().toString());
        var missingQuantity = new HashMap<>(body(5));
        missingQuantity.remove("quantityAtoms");
        var wrongUnit = new HashMap<>(body(5));
        wrongUnit.put("unitProposalId", "bad");
        var wrongMerchant = new HashMap<>(body(5));
        wrongMerchant.put("merchantId", "bad");
        var invalid = new Map[]{
            withStock, withActor, missingQuantity, wrongUnit, wrongMerchant,
            body(-1), body(1000000000001L), body(5.0),
            body("5"), body(new BigInteger("9223372036854775808")),
            body(new BigInteger("-9223372036854775809")), Map.of()
        };
        for (var proposal : invalid) {
            var exception = assertThrows(ResponseStatusException.class,
                () -> controller.propose(authentication, proposal));
            assertEquals(400, exception.getStatusCode().value());
        }
        verifyNoInteractions(identity, service);
    }

    @Test
    void actorMissingOrForbiddenPreventsObservationReceipt() {
        when(identity.requireIdentityId(authentication))
            .thenThrow(new AuthenticationCredentialsNotFoundException("missing"));
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> controller.propose(authentication, body(5)));
        verifyNoInteractions(service);
        reset(identity);
        when(identity.requireIdentityId(authentication)).thenReturn("cashier");
        when(service.propose("cashier", merchant, store, product, unit, 5L))
            .thenThrow(new AccessDeniedException("store denied"));
        assertThrows(AccessDeniedException.class,
            () -> controller.propose(authentication, body(5)));
    }

    @Test
    void foreignOrMissingProductAndUnitUseGeneric404() {
        when(identity.requireIdentityId(authentication)).thenReturn("owner");
        when(service.propose("owner", merchant, store, product, unit, 5L))
            .thenThrow(new NoSuchElementException("foreign unit details"));
        var exception = assertThrows(ResponseStatusException.class,
            () -> controller.propose(authentication, body(5)));
        assertEquals(404, exception.getStatusCode().value());
        assertFalse(exception.getReason().contains("foreign unit details"));
    }

    @Test
    void domainAtomValidationIs400AndCannotCreateApprovedStock() {
        when(identity.requireIdentityId(authentication)).thenReturn("owner");
        when(service.propose("owner", merchant, store, product, unit, 5L))
            .thenThrow(new IllegalArgumentException("invalid"));
        var exception = assertThrows(ResponseStatusException.class,
            () -> controller.propose(authentication, body(5)));
        assertEquals(400, exception.getStatusCode().value());
        assertFalse(exception.getReason().contains("invalid"));
    }
}
