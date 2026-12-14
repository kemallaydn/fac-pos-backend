package com.fac.pos.inventory.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.identity.adapter.CurrentPosIdentity;
import com.fac.pos.inventory.entity.InternalStockCountProposal.Status;
import com.fac.pos.inventory.service.InternalStockCountProposalService;
import com.fac.pos.inventory.service.InternalStockCountProposalService.Page;
import com.fac.pos.inventory.service.InternalStockCountProposalService.Comparison;
import com.fac.pos.inventory.service.InternalStockCountProposalService.ComparisonStatus;
import com.fac.pos.inventory.service.InternalStockCountProposalService.Receipt;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

class InternalStockCountProposalReadControllerTest {
    private final CurrentPosIdentity identity = mock(CurrentPosIdentity.class);
    private final InternalStockCountProposalService service =
        mock(InternalStockCountProposalService.class);
    private final Authentication authentication = mock(Authentication.class);
    private final InternalStockCountProposalReadController controller =
        new InternalStockCountProposalReadController(identity, service);
    private final UUID merchant = UUID.randomUUID(), store = UUID.randomUUID(),
        id = UUID.randomUUID(), product = UUID.randomUUID(), unit = UUID.randomUUID();

    @Test
    void ownerReadsBoundedUnverifiedObservationsWithoutStockAvailability() {
        when(identity.requireIdentityId(authentication)).thenReturn("owner");
        var receipt = new Receipt(id, merchant, store, product, unit,
            1000000000000L, Status.PROPOSED_UNVERIFIED);
        when(service.list("owner", merchant, store, 0, 20)).thenReturn(
            new Page(merchant, store, 0, 20, false, List.of(receipt)));
        var response = controller.list(authentication, merchant, store, 0, 20, null, null);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertFalse(response.getHeaders().containsKey("X-POS-Stock-History-Filter"));
        assertEquals(merchant, response.getBody().merchantId());
        assertEquals(store, response.getBody().storeId());
        assertEquals(1, response.getBody().observations().size());
        assertEquals(Status.PROPOSED_UNVERIFIED,
            response.getBody().observations().getFirst().status());
        verify(service).list("owner", merchant, store, 0, 20);
    }

    @Test
    void oneObservationIsStoreScopedAndNotSellableStock() {
        when(identity.requireIdentityId(authentication)).thenReturn("manager");
        var receipt = new Receipt(id, merchant, store, product, unit,
            1500L, Status.PROPOSED_UNVERIFIED);
        when(service.read("manager", merchant, store, id)).thenReturn(receipt);
        var response = controller.read(authentication, merchant, store, id);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertEquals(1500L, response.getBody().quantityAtoms());
        assertEquals(Status.PROPOSED_UNVERIFIED, response.getBody().status());
        verify(service).read("manager", merchant, store, id);
    }

    @Test
    void malformedPageCannotResolveActorOrAccessObservations() {
        for (int[] value : new int[][] {{-1, 20}, {1001, 20}, {0, 0}, {0, 51}}) {
            var failure = assertThrows(ResponseStatusException.class,
                () -> controller.list(authentication, merchant, store,
                    value[0], value[1], null, null));
            assertEquals(400, failure.getStatusCode().value());
        }
        verifyNoInteractions(identity, service);
    }

    @Test
    void anonymousAndForbiddenSessionsCannotReadObservations() {
        when(identity.requireIdentityId(authentication))
            .thenThrow(new AuthenticationCredentialsNotFoundException("no identity"));
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> controller.list(authentication, merchant, store, 0, 20, null, null));
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> controller.read(authentication, merchant, store, id));
        verifyNoInteractions(service);
        reset(identity);
        when(identity.requireIdentityId(authentication)).thenReturn("cashier");
        when(service.list("cashier", merchant, store, 0, 20))
            .thenThrow(new AccessDeniedException("role denied"));
        when(service.read("cashier", merchant, store, id))
            .thenThrow(new AccessDeniedException("store denied"));
        assertThrows(AccessDeniedException.class,
            () -> controller.list(authentication, merchant, store, 0, 20, null, null));
        assertThrows(AccessDeniedException.class,
            () -> controller.read(authentication, merchant, store, id));
    }

    @Test
    void foreignOrMissingStoreObservationIsGeneric404() {
        when(identity.requireIdentityId(authentication)).thenReturn("manager");
        when(service.read("manager", merchant, store, id))
            .thenThrow(new NoSuchElementException("foreign store record"));
        var failure = assertThrows(ResponseStatusException.class,
            () -> controller.read(authentication, merchant, store, id));
        assertEquals(404, failure.getStatusCode().value());
        assertFalse(failure.getReason().contains("foreign store"));
        verify(service).read("manager", merchant, store, id);
    }
    @Test
    void comparesHistoricalUnverifiedObservationsWithNoStoreAndNoMutation() {
        UUID second = UUID.randomUUID();
        when(identity.requireIdentityId(authentication)).thenReturn("manager");
        var comparison = new Comparison(merchant, store, product, unit,
            id, second, 20L, 7L, -13L, ComparisonStatus.COMPARISON_ONLY_UNVERIFIED);
        when(service.compare("manager", merchant, store, id, second))
            .thenReturn(comparison);
        var response = controller.compare(authentication, merchant, store, id, second);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertEquals(-13L, response.getBody().deltaCountAtoms());
        assertEquals(ComparisonStatus.COMPARISON_ONLY_UNVERIFIED,
            response.getBody().status());
        verify(service).compare("manager", merchant, store, id, second);
    }

    @Test
    void rejectsSameCountIdBeforeIdentityLookupAndReturnsGeneric404ForForeign() {
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> controller.compare(authentication, merchant, store, id, id))
            .getStatusCode().value());
        verifyNoInteractions(identity, service);
        UUID second = UUID.randomUUID();
        when(identity.requireIdentityId(authentication)).thenReturn("manager");
        when(service.compare("manager", merchant, store, id, second))
            .thenThrow(new NoSuchElementException("foreign store row"));
        var error = assertThrows(ResponseStatusException.class,
            () -> controller.compare(authentication, merchant, store, id, second));
        assertEquals(404, error.getStatusCode().value());
        assertFalse(error.getReason().contains("foreign"));
    }

    @Test
    void anonymousOrCashierCannotReadComparison() {
        UUID second = UUID.randomUUID();
        when(identity.requireIdentityId(authentication))
            .thenThrow(new AuthenticationCredentialsNotFoundException("absent"));
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> controller.compare(authentication, merchant, store, id, second));
        verifyNoInteractions(service);
        reset(identity);
        when(identity.requireIdentityId(authentication)).thenReturn("cashier");
        when(service.compare("cashier", merchant, store, id, second))
            .thenThrow(new AccessDeniedException("denied"));
        assertThrows(AccessDeniedException.class,
            () -> controller.compare(authentication, merchant, store, id, second));
    }



    @Test
    void dimensionFilterUsesBothExactIdsAndKeepsNoStore() {
        when(identity.requireIdentityId(authentication)).thenReturn("owner");
        var receipt = new Receipt(id, merchant, store, product, unit, 17L,
            Status.PROPOSED_UNVERIFIED);
        when(service.listByDimension("owner", merchant, store, product, unit, 1, 20))
            .thenReturn(new Page(merchant, store, 1, 20, false, List.of(receipt)));
        var response = controller.list(authentication, merchant, store, 1, 20,
            product.toString().toUpperCase(java.util.Locale.ROOT), unit.toString());
        assertEquals(200, response.getStatusCode().value());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertEquals("exact-product-unit-v1",
            response.getHeaders().getFirst("X-POS-Stock-History-Filter"));
        assertEquals(List.of(receipt), response.getBody().observations());
        verify(service).listByDimension("owner", merchant, store, product, unit, 1, 20);
        verifyNoMoreInteractions(service);
    }

    @Test
    void successfulEmptyFilteredPageStillAdvertisesExactFilterContract() {
        when(identity.requireIdentityId(authentication)).thenReturn("owner");
        when(service.listByDimension("owner", merchant, store, product, unit, 0, 20))
            .thenReturn(new Page(merchant, store, 0, 20, false, List.of()));
        var response = controller.list(authentication, merchant, store, 0, 20,
            product.toString(), unit.toString());
        assertEquals(200, response.getStatusCode().value());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertEquals("exact-product-unit-v1",
            response.getHeaders().getFirst("X-POS-Stock-History-Filter"));
        assertTrue(response.getBody().observations().isEmpty());
        verify(service).listByDimension("owner", merchant, store, product, unit, 0, 20);
        verifyNoMoreInteractions(service);
    }

    @Test
    void partialBlankOrMalformedDimensionPairNeverWidensHistory() {
        for (String[] pair : new String[][] {
                {product.toString(), null}, {null, unit.toString()}, {"", ""},
                {"", unit.toString()}, {product.toString(), " "},
                {"1-1-1-1-1", unit.toString()},
                {product.toString(), "NOT-A-UUID"}}) {
            assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> controller.list(authentication, merchant, store, 0, 20,
                    pair[0], pair[1])).getStatusCode().value());
        }
        verifyNoInteractions(identity, service);
    }
}
