package com.fac.pos.sales.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.sales.entity.SaleIdempotencyKey;
import com.fac.pos.sales.entity.SaleReservationState;
import com.fac.pos.sales.repository.SaleIdempotencyKeyRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class SaleIdempotencyServiceTest {
    private static final String DIGEST = "a".repeat(64);
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID terminal = UUID.randomUUID();
    private final UUID user = UUID.randomUUID();
    private final UUID transaction = UUID.randomUUID();
    private final UUID reservationId = UUID.randomUUID();
    private final PosAuthorizationService authorization = mock(PosAuthorizationService.class);
    private final SaleIdempotencyKeyRepository keys = mock(SaleIdempotencyKeyRepository.class);
    private final Clock fixedClock = Clock.fixed(Instant.parse("2026-11-15T00:00:00Z"), ZoneOffset.UTC);
    private final SaleIdempotencyService service =
        new SaleIdempotencyService(authorization, keys, true, fixedClock);

    @BeforeEach
    void setUp() {
        when(authorization.requireActiveTerminalForSale("verified-user", merchant, store, terminal))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                user, merchant, store, MerchantRole.CASHIER));
    }

    private SaleIdempotencyKey stored(UUID storedStore, UUID storedTerminal, String digest) {
        SaleIdempotencyKey row = mock(SaleIdempotencyKey.class);
        when(row.getId()).thenReturn(reservationId);
        when(row.getMerchantId()).thenReturn(merchant);
        when(row.getClientTransactionId()).thenReturn(transaction);
        when(row.getCreatedByUserId()).thenReturn(user);
        when(row.getStoreId()).thenReturn(storedStore);
        when(row.getTerminalId()).thenReturn(storedTerminal);
        when(row.getPayloadSha256()).thenReturn(digest);
        when(row.getState()).thenReturn(SaleReservationState.RESERVED);
        return row;
    }

    private SaleIdempotencyKey existingRow(UUID rowStore, UUID rowTerminal, String digest,
            int inserted) {
        return existingRow(rowStore, rowTerminal, digest, inserted, user);
    }

    private SaleIdempotencyKey existingRow(UUID rowStore, UUID rowTerminal, String digest,
            int inserted, UUID requestingActor) {
        when(keys.insertIfAbsent(any(UUID.class), eq(merchant), eq(store), eq(terminal),
                eq(transaction), eq(DIGEST), eq(requestingActor), eq(fixedClock.instant())))
            .thenReturn(inserted);
        // Construct nested mock BEFORE starting Mockito's outer stubbing.
        // Mockito cannot start a new when(...) inside thenReturn(...).
        SaleIdempotencyKey existing = stored(rowStore, rowTerminal, digest);
        when(keys.findByMerchantIdAndClientTransactionId(merchant, transaction))
            .thenReturn(Optional.of(existing));
        return existing;
    }

    @Test
    void firstReservationReturnsOriginalServerIdWithoutTakingPayment() {
        var row = existingRow(store, terminal, DIGEST, 1);
        java.util.concurrent.atomic.AtomicReference<UUID> proposed = new java.util.concurrent.atomic.AtomicReference<>();
        when(keys.insertIfAbsent(any(UUID.class), eq(merchant), eq(store), eq(terminal),
                eq(transaction), eq(DIGEST), eq(user), eq(fixedClock.instant())))
            .thenAnswer(invocation -> { proposed.set(invocation.getArgument(0)); return 1; });
        when(row.getId()).thenAnswer(invocation -> proposed.get());
        var result = service.reserve("verified-user", merchant, store, terminal, transaction, DIGEST);
        assertEquals(proposed.get(), result.reservationId());
        assertEquals(transaction, result.clientTransactionId());
        assertEquals(SaleReservationState.RESERVED, result.state());
        assertFalse(result.duplicate());
        verify(keys).insertIfAbsent(any(UUID.class), eq(merchant), eq(store), eq(terminal),
            eq(transaction), eq(DIGEST), eq(user), eq(fixedClock.instant()));
    }

    @Test
    void identicalReplayReturnsSameReservationAndDuplicateFlag() {
        existingRow(store, terminal, DIGEST, 0);
        var result = service.reserve("verified-user", merchant, store, terminal, transaction, DIGEST);
        assertEquals(reservationId, result.reservationId());
        assertTrue(result.duplicate());
    }

    @Test
    void replayWithDifferentFingerprintIsRejectedWithoutOverwrite() {
        existingRow(store, terminal, "b".repeat(64), 0);
        assertThrows(SaleIdempotencyConflictException.class, () ->
            service.reserve("verified-user", merchant, store, terminal, transaction, DIGEST));
        verify(keys, never()).save(any());
    }

    @Test
    void replayOnDifferentTerminalIsRejectedEvenIfFingerprintIsIdentical() {
        existingRow(store, UUID.randomUUID(), DIGEST, 0);
        assertThrows(SaleIdempotencyConflictException.class, () ->
            service.reserve("verified-user", merchant, store, terminal, transaction, DIGEST));
    }

    @Test
    void replayOnDifferentStoreIsRejectedEvenIfFingerprintIsIdentical() {
        existingRow(UUID.randomUUID(), terminal, DIGEST, 0);
        assertThrows(SaleIdempotencyConflictException.class, () ->
            service.reserve("verified-user", merchant, store, terminal, transaction, DIGEST));
    }

    @Test
    void otherAuthorizedCashierCannotAdoptMatchingTransactionAtSameStoreAndTerminal() {
        UUID otherActor = UUID.randomUUID();
        existingRow(store, terminal, DIGEST, 0, otherActor);
        when(authorization.requireActiveTerminalForSale(
            "verified-user", merchant, store, terminal))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                otherActor, merchant, store, MerchantRole.CASHIER));

        var conflict = assertThrows(SaleIdempotencyConflictException.class, () ->
            service.reserve("verified-user", merchant, store, terminal, transaction, DIGEST));
        // Generic error must not reveal the original actor's identity.
        assertFalse(conflict.getMessage().contains(user.toString()));
        assertFalse(conflict.getMessage().contains(otherActor.toString()));
        assertFalse(conflict.getMessage().contains(DIGEST));
        verify(keys).insertIfAbsent(any(UUID.class), eq(merchant), eq(store), eq(terminal),
            eq(transaction), eq(DIGEST), eq(otherActor), eq(fixedClock.instant()));
        verify(keys, never()).save(any());
    }

    @Test
    void inconsistentPersistedIdentityOrMissingOwnerNeverReturnsReservation() {
        SaleIdempotencyKey row = existingRow(store, terminal, DIGEST, 0);
        when(row.getMerchantId()).thenReturn(UUID.randomUUID());
        assertThrows(SaleIdempotencyConflictException.class, () ->
            service.reserve("verified-user", merchant, store, terminal, transaction, DIGEST));

        when(row.getMerchantId()).thenReturn(merchant);
        when(row.getClientTransactionId()).thenReturn(UUID.randomUUID());
        assertThrows(SaleIdempotencyConflictException.class, () ->
            service.reserve("verified-user", merchant, store, terminal, transaction, DIGEST));

        when(row.getClientTransactionId()).thenReturn(transaction);
        when(row.getCreatedByUserId()).thenReturn(null);
        assertThrows(SaleIdempotencyConflictException.class, () ->
            service.reserve("verified-user", merchant, store, terminal, transaction, DIGEST));

        when(row.getCreatedByUserId()).thenReturn(user);
        when(row.getState()).thenReturn(null);
        assertThrows(SaleIdempotencyConflictException.class, () ->
            service.reserve("verified-user", merchant, store, terminal, transaction, DIGEST));

        when(row.getState()).thenReturn(SaleReservationState.RESERVED);
        when(row.getId()).thenReturn(null);
        assertThrows(SaleIdempotencyConflictException.class, () ->
            service.reserve("verified-user", merchant, store, terminal, transaction, DIGEST));
        verify(keys, never()).save(any());
    }

    @Test
    void newlyInsertedRowCannotBeReturnedWithSomeoneElsesActor() {
        UUID otherActor = UUID.randomUUID();
        SaleIdempotencyKey row = existingRow(store, terminal, DIGEST, 1);
        when(row.getCreatedByUserId()).thenReturn(otherActor);
        assertThrows(SaleIdempotencyConflictException.class, () ->
            service.reserve("verified-user", merchant, store, terminal, transaction, DIGEST));
        verify(keys, never()).save(any());
    }

    @Test
    void disabledByDefaultPreventsAllPersistenceOrAuthorization() {
        var disabled = new SaleIdempotencyService(authorization, keys, false, fixedClock);
        assertThrows(AccessDeniedException.class, () ->
            disabled.reserve("verified-user", merchant, store, terminal, transaction, DIGEST));
        verifyNoInteractions(keys);
        verifyNoInteractions(authorization);
    }

    @Test
    void unauthorizedOrUnactivatedTerminalCannotReserveAKey() {
        when(authorization.requireActiveTerminalForSale("verified-user", merchant, store, terminal))
            .thenThrow(new AccessDeniedException("terminal not activated"));
        assertThrows(AccessDeniedException.class, () ->
            service.reserve("verified-user", merchant, store, terminal, transaction, DIGEST));
        verifyNoInteractions(keys);
    }

    @Test
    void malformedDigestAndMissingTransactionAreRejectedBeforeDatabaseWork() {
        assertThrows(IllegalArgumentException.class, () ->
            service.reserve("verified-user", merchant, store, terminal, transaction, "ABC"));
        assertThrows(IllegalArgumentException.class, () ->
            service.reserve("verified-user", merchant, store, terminal, null, DIGEST));
        verifyNoInteractions(keys);
    }

    @Test
    void missingStoredRowAfterInsertFailsClosed() {
        when(keys.insertIfAbsent(any(UUID.class), eq(merchant), eq(store), eq(terminal),
                eq(transaction), eq(DIGEST), eq(user), eq(fixedClock.instant())))
            .thenReturn(0);
        assertThrows(IllegalStateException.class, () ->
            service.reserve("verified-user", merchant, store, terminal, transaction, DIGEST));
    }

    @Test
    void newlyInsertedIdMustBeExactProposedId() {
        existingRow(store, terminal, DIGEST, 1);
        assertThrows(SaleIdempotencyConflictException.class, () ->
            service.reserve("verified-user", merchant, store, terminal, transaction, DIGEST));
    }

    @Test
    void mismatchedAuthorizationScopeOrRoleNeverAccessesKeys() {
        for (var invalid : java.util.List.of(
                new PosAuthorizationService.AuthorizedStore(user, UUID.randomUUID(), store, MerchantRole.CASHIER),
                new PosAuthorizationService.AuthorizedStore(user, merchant, UUID.randomUUID(), MerchantRole.CASHIER),
                new PosAuthorizationService.AuthorizedStore(user, merchant, store, MerchantRole.AUDITOR),
                new PosAuthorizationService.AuthorizedStore(null, merchant, store, MerchantRole.CASHIER))) {
            when(authorization.requireActiveTerminalForSale("verified-user", merchant, store, terminal))
                .thenReturn(invalid);
            assertThrows(AccessDeniedException.class, () ->
                service.reserve("verified-user", merchant, store, terminal, transaction, DIGEST));
        }
        verifyNoInteractions(keys);
    }
}
