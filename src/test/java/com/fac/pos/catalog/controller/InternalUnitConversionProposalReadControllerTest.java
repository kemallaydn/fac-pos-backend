package com.fac.pos.catalog.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.catalog.entity.InternalUnitConversionCandidate.Status;
import com.fac.pos.catalog.service.InternalUnitConversionCandidateService;
import com.fac.pos.catalog.service.InternalUnitConversionCandidateService.Receipt;
import com.fac.pos.catalog.service.InternalUnitConversionCandidateService.Page;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

class InternalUnitConversionProposalReadControllerTest {
    private final CurrentPosIdentity identity = mock(CurrentPosIdentity.class);
    private final InternalUnitConversionCandidateService service =
        mock(InternalUnitConversionCandidateService.class);
    private final Authentication authentication = mock(Authentication.class);
    private final InternalUnitConversionProposalReadController controller =
        new InternalUnitConversionProposalReadController(identity, service);
    private final UUID merchant = UUID.randomUUID(), store = UUID.randomUUID(),
        originStore = UUID.randomUUID(), candidate = UUID.randomUUID(),
        lower = UUID.randomUUID(), upper = UUID.randomUUID();

    private Receipt row(long numerator, long denominator) {
        return new Receipt(candidate, merchant, originStore, lower, upper,
            numerator, denominator, Status.PROPOSED_UNVERIFIED);
    }

    @Test
    void managerExplicitlyReadsOnlyTenantScopedUnverifiedCanonicalDecimalRatios() {
        when(identity.requireIdentityId(authentication)).thenReturn("owner");
        var item = row(1_000_000_000_000L, 1L);
        when(service.list("owner", merchant, store, 0, 20))
            .thenReturn(new Page(merchant, store, 0, 20, false, List.of(item)));
        var response = controller.list(authentication, merchant, store, 0, 20);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertEquals(1, response.getBody().candidates().size());
        var result = response.getBody().candidates().getFirst();
        assertEquals(merchant, result.merchantId());
        assertEquals(originStore, result.originStoreId());
        assertEquals(lower, result.lowerUnitId());
        assertEquals(upper, result.upperUnitId());
        assertEquals("1000000000000", result.numerator());
        assertEquals("1", result.denominator());
        assertEquals(Status.PROPOSED_UNVERIFIED, result.status());
        assertEquals(Set.of("id", "merchantId", "originStoreId",
                "lowerUnitId", "upperUnitId", "numerator", "denominator", "status"),
            Arrays.stream(InternalUnitConversionProposalReadController.CandidateView.class
                .getRecordComponents()).map(RecordComponent::getName)
                .collect(Collectors.toSet()));
        verify(service).list("owner", merchant, store, 0, 20);
        verifyNoMoreInteractions(service);
    }

    @Test
    void individualReadIsNoStoreAndDoesNotPerformProposedConversions() {
        when(identity.requireIdentityId(authentication)).thenReturn("manager");
        when(service.read("manager", merchant, store, candidate)).thenReturn(row(2L, 3L));
        var response = controller.read(authentication, merchant, store, candidate);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertEquals("2", response.getBody().numerator());
        assertEquals("3", response.getBody().denominator());
        assertEquals(Status.PROPOSED_UNVERIFIED, response.getBody().status());
        verify(service).read("manager", merchant, store, candidate);
        verifyNoMoreInteractions(service);
    }

    @Test
    void invalidPageRejectsBeforeIdentityOrService() {
        for (int[] pair : new int[][]{{-1,20},{1001,20},{0,0},{0,51}}) {
            var denied = assertThrows(ResponseStatusException.class,
                () -> controller.list(authentication, merchant, store, pair[0], pair[1]));
            assertEquals(400, denied.getStatusCode().value());
        }
        verifyNoInteractions(identity, service);
    }

    @Test
    void anonymousCashierAndAuditorCannotReadAnyUnitConversionProposal() {
        when(identity.requireIdentityId(authentication))
            .thenThrow(new AuthenticationCredentialsNotFoundException("no auth"));
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> controller.list(authentication, merchant, store, 0, 20));
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> controller.read(authentication, merchant, store, candidate));
        verifyNoInteractions(service);
        reset(identity);
        when(identity.requireIdentityId(authentication)).thenReturn("cashier");
        when(service.list("cashier", merchant, store, 0, 20))
            .thenThrow(new AccessDeniedException("store denied"));
        when(service.read("cashier", merchant, store, candidate))
            .thenThrow(new AccessDeniedException("store denied"));
        assertThrows(AccessDeniedException.class,
            () -> controller.list(authentication, merchant, store, 0, 20));
        assertThrows(AccessDeniedException.class,
            () -> controller.read(authentication, merchant, store, candidate));
        verify(service).list("cashier", merchant, store, 0, 20);
        verify(service).read("cashier", merchant, store, candidate);
    }

    @Test
    void crossMerchantOrMissingProposalReturnsGeneric404() {
        when(identity.requireIdentityId(authentication)).thenReturn("manager");
        when(service.read("manager", merchant, store, candidate))
            .thenThrow(new NoSuchElementException("sensitive foreign merchant"));
        var denied = assertThrows(ResponseStatusException.class,
            () -> controller.read(authentication, merchant, store, candidate));
        assertEquals(404, denied.getStatusCode().value());
        assertFalse(denied.getReason().contains("foreign"));
    }

    @Test
    void forgedScopeInvalidUnreducedAndOversizedRatiosFailClosed() {
        when(identity.requireIdentityId(authentication)).thenReturn("owner");
        when(service.list("owner", merchant, store, 0, 20))
            .thenReturn(new Page(UUID.randomUUID(), store, 0, 20, false,
                List.of(row(1,1))));
        assertThrows(IllegalStateException.class,
            () -> controller.list(authentication, merchant, store, 0, 20));
        reset(service);
        when(service.read("owner", merchant, store, candidate))
            .thenReturn(new Receipt(candidate, UUID.randomUUID(), originStore,
                lower, upper, 1, 1, Status.PROPOSED_UNVERIFIED));
        assertThrows(IllegalStateException.class,
            () -> controller.read(authentication, merchant, store, candidate));
        reset(service);
        for (long[] pair : new long[][]{{2,4},{0,1},{1,0},{1_000_000_000_001L,1}}) {
            when(service.read("owner", merchant, store, candidate))
                .thenReturn(row(pair[0],pair[1]));
            assertThrows(IllegalStateException.class,
                () -> controller.read(authentication, merchant, store, candidate));
        }
        verifyNoMoreInteractions(service);
    }
}
