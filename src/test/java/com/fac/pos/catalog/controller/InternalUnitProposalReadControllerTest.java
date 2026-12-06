package com.fac.pos.catalog.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.catalog.entity.InternalUnitDefinitionProposal.Dimension;
import com.fac.pos.catalog.entity.InternalUnitDefinitionProposal.Status;
import com.fac.pos.catalog.service.InternalUnitDefinitionProposalService;
import com.fac.pos.catalog.service.InternalUnitDefinitionProposalService.UnitProposalPage;
import com.fac.pos.catalog.service.InternalUnitDefinitionProposalService.UnitProposalReceipt;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

class InternalUnitProposalReadControllerTest {
    private final CurrentPosIdentity identity = mock(CurrentPosIdentity.class);
    private final InternalUnitDefinitionProposalService service =
        mock(InternalUnitDefinitionProposalService.class);
    private final Authentication authentication = mock(Authentication.class);
    private final InternalUnitProposalReadController controller =
        new InternalUnitProposalReadController(identity, service);
    private final UUID merchant = UUID.randomUUID(), store = UUID.randomUUID(),
        originStore = UUID.randomUUID(), unit = UUID.randomUUID();

    @Test
    void ownerGetsOnlyUnverifiedMerchantWideHistoryNotApprovedUnits() {
        when(identity.requireIdentityId(authentication)).thenReturn("owner");
        var row = new UnitProposalReceipt(unit, merchant, originStore,
            "KG", Dimension.MASS, 3, Status.PROPOSED_UNVERIFIED);
        when(service.listProposals("owner", merchant, store, 0, 20))
            .thenReturn(new UnitProposalPage(merchant, store, 0, 20,
                false, List.of(row)));
        var result = controller.list(authentication, merchant, store, 0, 20);
        assertEquals(200, result.getStatusCode().value());
        assertEquals("no-store", result.getHeaders().getCacheControl());
        assertEquals(1, result.getBody().units().size());
        assertEquals(originStore, result.getBody().units().getFirst().originStoreId());
        assertEquals(Status.PROPOSED_UNVERIFIED, result.getBody().units().getFirst().status());
        assertEquals(Dimension.MASS, result.getBody().units().getFirst().dimension());
        assertEquals(3, result.getBody().units().getFirst().proposedFractionalDigits());
        verify(service).listProposals("owner", merchant, store, 0, 20);
    }

    @Test
    void privilegedIndividualProposalIsNeverCertifiedMeasurement() {
        when(identity.requireIdentityId(authentication)).thenReturn("manager");
        var row = new UnitProposalReceipt(unit, merchant, store,
            "EA", Dimension.COUNT, 0, Status.PROPOSED_UNVERIFIED);
        when(service.readProposal("manager", merchant, store, unit)).thenReturn(row);
        var result = controller.read(authentication, merchant, store, unit);
        assertEquals("no-store", result.getHeaders().getCacheControl());
        assertEquals(unit, result.getBody().id());
        assertEquals(Status.PROPOSED_UNVERIFIED, result.getBody().status());
        verify(service).readProposal("manager", merchant, store, unit);
    }

    @Test
    void badPaginationDoesNotResolveIdentityOrReadRepository() {
        for (int[] a : new int[][] {{-1,20}, {1001,20}, {0,0}, {0,51}}) {
            var e = assertThrows(ResponseStatusException.class,
                () -> controller.list(authentication, merchant, store, a[0], a[1]));
            assertEquals(400, e.getStatusCode().value());
        }
        verifyNoInteractions(identity, service);
    }

    @Test
    void unknownOrOtherMerchantProposalIsGeneric404() {
        when(identity.requireIdentityId(authentication)).thenReturn("manager");
        when(service.readProposal("manager", merchant, store, unit))
            .thenThrow(new NoSuchElementException("foreign unit secret"));
        var error = assertThrows(ResponseStatusException.class,
            () -> controller.read(authentication, merchant, store, unit));
        assertEquals(404, error.getStatusCode().value());
        assertFalse(error.getReason().contains("foreign"));
    }

    @Test
    void anonymousAndUnauthorizedStoreNeverReceiveUnitHistory() {
        when(identity.requireIdentityId(authentication))
            .thenThrow(new AuthenticationCredentialsNotFoundException("no session"));
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> controller.list(authentication, merchant, store, 0, 20));
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> controller.read(authentication, merchant, store, unit));
        verifyNoInteractions(service);
        reset(identity);
        when(identity.requireIdentityId(authentication)).thenReturn("cashier");
        when(service.listProposals("cashier", merchant, store, 0, 20))
            .thenThrow(new AccessDeniedException("scope denied"));
        when(service.readProposal("cashier", merchant, store, unit))
            .thenThrow(new AccessDeniedException("scope denied"));
        assertThrows(AccessDeniedException.class,
            () -> controller.list(authentication, merchant, store, 0, 20));
        assertThrows(AccessDeniedException.class,
            () -> controller.read(authentication, merchant, store, unit));
    }
}
