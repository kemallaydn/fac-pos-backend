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
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.SliceImpl;
import org.springframework.security.access.AccessDeniedException;

class SaleReconciliationInventoryServiceTest {
    private final PosAuthorizationService authorization = mock(PosAuthorizationService.class);
    private final SaleReconciliationCaseRepository cases = mock(SaleReconciliationCaseRepository.class);
    private final SaleReconciliationInventoryService service =
        new SaleReconciliationInventoryService(authorization, cases, true);
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();

    @Test
    void listsOnlyOpenCasesWithinAuthorizedStoreWithStablePageSort() {
        var record = mock(SaleReconciliationCase.class);
        UUID caseId = UUID.randomUUID();
        UUID saleKey = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-11-16T12:00:00Z");
        when(record.getId()).thenReturn(caseId);
        when(record.getSaleKeyId()).thenReturn(saleKey);
        when(record.getReason()).thenReturn(SaleReconciliationCase.Reason.TMS_UNCERTAIN);
        when(record.getStatus()).thenReturn(SaleReconciliationCase.Status.OPEN);
        when(record.getCreatedAt()).thenReturn(createdAt);
        when(cases.findByMerchantIdAndStoreIdAndStatus(
            eq(merchant), eq(store), eq(SaleReconciliationCase.Status.OPEN), any(Pageable.class)))
            .thenReturn(new SliceImpl<>(List.of(record), PageRequest.of(0, 2), true));

        var result = service.listOpen("operator", merchant, store, 0, 2);
        assertEquals(1, result.entries().size());
        assertEquals(caseId, result.entries().getFirst().caseId());
        assertEquals(saleKey, result.entries().getFirst().saleReservationId());
        assertEquals(createdAt, result.entries().getFirst().openedAt());
        assertTrue(result.hasNext());
        verify(authorization).requireStorePermission("operator", merchant, store, PosPermission.VIEW_REPORTS);

        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(cases).findByMerchantIdAndStoreIdAndStatus(
            eq(merchant), eq(store), eq(SaleReconciliationCase.Status.OPEN), page.capture());
        assertEquals(0, page.getValue().getPageNumber());
        assertEquals(2, page.getValue().getPageSize());
        assertEquals(org.springframework.data.domain.Sort.Direction.DESC,
            page.getValue().getSort().getOrderFor("createdAt").getDirection());
        assertEquals(org.springframework.data.domain.Sort.Direction.DESC,
            page.getValue().getSort().getOrderFor("id").getDirection());
    }

    @Test
    void invalidPaginationNeverTouchesAuthorizationOrDatabase() {
        assertThrows(IllegalArgumentException.class,
            () -> service.listOpen("operator", merchant, store, -1, 20));
        assertThrows(IllegalArgumentException.class,
            () -> service.listOpen("operator", merchant, store, 0, 0));
        assertThrows(IllegalArgumentException.class,
            () -> service.listOpen("operator", merchant, store, 0, 101));
        assertThrows(IllegalArgumentException.class,
            () -> service.listOpen("operator", merchant, null, 0, 20));
        verifyNoInteractions(authorization, cases);
    }

    @Test
    void disabledInventoryIsFullyClosed() {
        var disabled = new SaleReconciliationInventoryService(authorization, cases, false);
        assertThrows(AccessDeniedException.class,
            () -> disabled.listOpen("operator", merchant, store, 0, 10));
        verifyNoInteractions(authorization, cases);
    }

    @Test
    void deniedViewerCannotEnumerateOtherStores() {
        doThrow(new AccessDeniedException("denied")).when(authorization)
            .requireStorePermission("operator", merchant, store, PosPermission.VIEW_REPORTS);
        assertThrows(AccessDeniedException.class,
            () -> service.listOpen("operator", merchant, store, 0, 10));
        verifyNoInteractions(cases);
    }
}
