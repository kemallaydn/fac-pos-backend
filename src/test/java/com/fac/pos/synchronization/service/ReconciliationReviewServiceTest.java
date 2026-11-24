package com.fac.pos.synchronization.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.synchronization.entity.SaleReconciliationCase;
import com.fac.pos.synchronization.repository.SaleReconciliationCaseRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.SliceImpl;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;

class ReconciliationReviewServiceTest {
    private final UUID merchant = UUID.randomUUID(), store = UUID.randomUUID();
    private final PosAuthorizationService auth = mock(PosAuthorizationService.class);
    private final SaleReconciliationCaseRepository cases = mock(SaleReconciliationCaseRepository.class);

    @Test
    void defaultGateAndDeniedRoleNeverReadRows() {
        assertThrows(AccessDeniedException.class, () ->
            new ReconciliationReviewService(auth, cases, false).list("user", merchant, store, 0, 20));
        verifyNoInteractions(auth, cases);
        var enabled = new ReconciliationReviewService(auth, cases, true);
        assertThrows(ResponseStatusException.class, () -> enabled.list("user", merchant, store, -1, 20));
        assertThrows(ResponseStatusException.class, () -> enabled.list("user", merchant, store, 0, 51));
        doThrow(new AccessDeniedException("denied")).when(auth)
            .requireStorePermission("user", merchant, store, PosPermission.VIEW_REPORTS);
        assertThrows(AccessDeniedException.class, () -> enabled.list("user", merchant, store, 0, 20));
        verifyNoInteractions(cases);
    }

    @Test
    void projectionIsScopedAndHasNoReservationOrProviderIdentifiers() {
        var row = mock(SaleReconciliationCase.class);
        UUID id = UUID.randomUUID();
        when(row.getMerchantId()).thenReturn(merchant);
        when(row.getStoreId()).thenReturn(store);
        when(row.getId()).thenReturn(id);
        when(row.getReason()).thenReturn(SaleReconciliationCase.Reason.RECEIPT_UNCERTAIN);
        when(row.getStatus()).thenReturn(SaleReconciliationCase.Status.OPEN);
        when(row.getCreatedAt()).thenReturn(Instant.parse("2026-11-24T10:00:00Z"));
        when(cases.findByMerchantIdAndStoreIdAndStatus(eq(merchant), eq(store),
            eq(SaleReconciliationCase.Status.OPEN), any(Pageable.class)))
            .thenReturn(new SliceImpl<>(List.of(row), PageRequest.of(0, 1), true));
        var enabled = new ReconciliationReviewService(auth, cases, true);
        var result = enabled.list("user", merchant, store, 0, 1);
        assertEquals(id, result.entries().getFirst().caseId());
        assertEquals(merchant, result.merchantId());
        assertEquals(store, result.storeId());
        assertTrue(result.hasNext());
        verify(row, never()).getSaleKeyId();
        verify(row, never()).getOpenedByUserId();
        when(row.getStoreId()).thenReturn(UUID.randomUUID());
        assertThrows(IllegalStateException.class, () -> enabled.list("user", merchant, store, 0, 1));
    }
}
