package com.fac.pos.synchronization.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.sales.entity.SaleIdempotencyKey;
import com.fac.pos.sales.repository.SaleIdempotencyKeyRepository;
import com.fac.pos.synchronization.entity.SaleReconciliationCase;
import com.fac.pos.synchronization.repository.SaleReconciliationCaseRepository;
import com.fac.pos.synchronization.repository.SaleSyncOutboxRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class SaleReconciliationServiceTest {
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID terminal = UUID.randomUUID();
    private final UUID clientTransaction = UUID.randomUUID();
    private final UUID reservation = UUID.randomUUID();
    private final UUID caseId = UUID.randomUUID();
    private final UUID actorId = UUID.randomUUID();
    private final Instant now = Instant.parse("2026-11-16T12:00:00Z");
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    private final PosAuthorizationService authorization = mock(PosAuthorizationService.class);
    private final SaleIdempotencyKeyRepository saleKeys = mock(SaleIdempotencyKeyRepository.class);
    private final SaleReconciliationCaseRepository cases = mock(SaleReconciliationCaseRepository.class);
    private final SaleSyncOutboxRepository outbox = mock(SaleSyncOutboxRepository.class);
    private final PosAuditService audit = mock(PosAuditService.class);
    private final SaleReconciliationService service = new SaleReconciliationService(
        authorization, saleKeys, cases, outbox, audit, true, clock);

    private static final SaleReconciliationCase.Reason REASON =
        SaleReconciliationCase.Reason.TMS_UNCERTAIN;

    @BeforeEach
    void init() {
        when(authorization.requireActiveTerminalForSale("verified", merchant, store, terminal))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                actorId, merchant, store, MerchantRole.CASHIER));
    }

    private void stubCase(UUID keyStore, UUID keyTerminal, UUID caseStore, int inserted) {
        SaleIdempotencyKey key = mock(SaleIdempotencyKey.class);
        when(key.getId()).thenReturn(reservation);
        when(key.getStoreId()).thenReturn(keyStore);
        when(key.getTerminalId()).thenReturn(keyTerminal);
        SaleReconciliationCase record = mock(SaleReconciliationCase.class);
        when(record.getId()).thenReturn(caseId);
        when(record.getStoreId()).thenReturn(caseStore);
        when(record.getTerminalId()).thenReturn(terminal);
        when(record.getSaleKeyId()).thenReturn(reservation);
        when(record.getReason()).thenReturn(REASON);
        when(record.getStatus()).thenReturn(SaleReconciliationCase.Status.OPEN);
        when(saleKeys.findByMerchantIdAndClientTransactionId(merchant, clientTransaction))
            .thenReturn(Optional.of(key));
        when(cases.insertIfAbsent(any(UUID.class), eq(merchant), eq(store), eq(terminal),
            eq(reservation), eq(actorId), eq(REASON.name()), eq(now))).thenReturn(inserted);
        when(cases.findByMerchantIdAndSaleKeyId(merchant, reservation))
            .thenReturn(Optional.of(record));
    }

    @Test
    void firstCaseCreatesExactlyOneOutboxIntentAndAuditEntry() {
        stubCase(store, terminal, store, 1);
        when(outbox.insertPendingIfAbsent(any(UUID.class), eq(merchant),
            eq(store), eq(terminal), eq(caseId), eq(now))).thenReturn(1);
        var result = service.openCase("verified", merchant, store, terminal, clientTransaction, REASON);
        assertEquals(caseId, result.caseId());
        assertEquals(reservation, result.saleReservationId());
        assertEquals(SaleReconciliationCase.Status.OPEN, result.status());
        assertFalse(result.duplicate());
        verify(outbox, times(1)).insertPendingIfAbsent(any(UUID.class),
            eq(merchant), eq(store), eq(terminal), eq(caseId), eq(now));
        verify(audit).record(merchant, store, terminal, actorId,
            "SALE_RECONCILIATION_OPENED", caseId, null);
    }

    @Test
    void duplicateCaseReturnsSameIdWithoutSecondOutboxOrAudit() {
        stubCase(store, terminal, store, 0);
        var result = service.openCase("verified", merchant, store, terminal, clientTransaction, REASON);
        assertEquals(caseId, result.caseId());
        assertTrue(result.duplicate());
        verifyNoInteractions(outbox, audit);
    }

    @Test
    void deniesCrossStoreAndCrossTerminalReservationWithoutWriting() {
        stubCase(UUID.randomUUID(), terminal, store, 1);
        assertThrows(AccessDeniedException.class,
            () -> service.openCase("verified", merchant, store, terminal, clientTransaction, REASON));
        verifyNoInteractions(outbox, audit);
        verify(cases, never()).insertIfAbsent(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void deniesStoredCaseWithUnexpectedScope() {
        stubCase(store, terminal, UUID.randomUUID(), 0);
        assertThrows(AccessDeniedException.class,
            () -> service.openCase("verified", merchant, store, terminal, clientTransaction, REASON));
        verifyNoInteractions(outbox, audit);
    }

    @Test
    void absentSaleReservationCannotCreateAReconciliationCase() {
        assertThrows(AccessDeniedException.class,
            () -> service.openCase("verified", merchant, store, terminal, clientTransaction, REASON));
        verifyNoInteractions(cases, outbox, audit);
    }

    @Test
    void failedOutboxWriteIsNotTreatedAsCommittedCase() {
        stubCase(store, terminal, store, 1);
        when(outbox.insertPendingIfAbsent(any(UUID.class), eq(merchant),
            eq(store), eq(terminal), eq(caseId), eq(now))).thenReturn(0);
        assertThrows(IllegalStateException.class,
            () -> service.openCase("verified", merchant, store, terminal, clientTransaction, REASON));
        verifyNoInteractions(audit);
    }

    @Test
    void rejectsInvalidReasonAndInactiveOrUnverifiedTerminal() {
        assertThrows(IllegalArgumentException.class,
            () -> service.openCase("verified", merchant, store, terminal, clientTransaction, null));
        when(authorization.requireActiveTerminalForSale("verified", merchant, store, terminal))
            .thenThrow(new AccessDeniedException("inactive"));
        assertThrows(AccessDeniedException.class,
            () -> service.openCase("verified", merchant, store, terminal, clientTransaction, REASON));
        verifyNoInteractions(cases, outbox);
    }

    @Test
    void disabledByDefaultHasNoDataAccess() {
        var disabled = new SaleReconciliationService(
            authorization, saleKeys, cases, outbox, audit, false, clock);
        assertThrows(AccessDeniedException.class,
            () -> disabled.openCase("verified", merchant, store, terminal, clientTransaction, REASON));
        verifyNoInteractions(saleKeys, cases, outbox, audit);
    }

    @Test
    void authorizedReportViewerCanReadCaseEvenWithoutActiveTerminal() {
        SaleReconciliationCase record = mock(SaleReconciliationCase.class);
        when(record.getId()).thenReturn(caseId);
        when(record.getSaleKeyId()).thenReturn(reservation);
        when(record.getReason()).thenReturn(REASON);
        when(record.getStatus()).thenReturn(SaleReconciliationCase.Status.OPEN);
        when(cases.findByMerchantIdAndStoreIdAndId(merchant, store, caseId))
            .thenReturn(Optional.of(record));
        var status = service.viewCase("operator", merchant, store, caseId);
        assertEquals(caseId, status.caseId());
        verify(authorization).requireStorePermission("operator", merchant, store, PosPermission.VIEW_REPORTS);
        verifyNoInteractions(saleKeys, outbox, audit);
    }

    @Test
    void readFromOtherMerchantOrStoreFailsClosed() {
        assertThrows(AccessDeniedException.class,
            () -> service.viewCase("operator", merchant, store, caseId));
        verify(cases).findByMerchantIdAndStoreIdAndId(merchant, store, caseId);
    }
}
