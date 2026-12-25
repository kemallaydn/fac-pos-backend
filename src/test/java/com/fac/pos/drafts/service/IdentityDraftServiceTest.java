package com.fac.pos.drafts.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.drafts.model.IdentityDraftCommand;
import com.fac.pos.drafts.model.IdentityDraftLine;
import com.fac.pos.drafts.repository.IdentityDraftRepository;
import com.fac.pos.drafts.repository.IdentityDraftRepository.Row;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;

class IdentityDraftServiceTest {
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID terminal = UUID.randomUUID();
    private final UUID author = UUID.randomUUID();
    private final UUID draft = UUID.randomUUID();
    private final Instant instant = Instant.parse("2026-11-21T11:00:00Z");
    private final PosAuthorizationService authorization = mock(PosAuthorizationService.class);
    private final IdentityDraftRepository repository = mock(IdentityDraftRepository.class);
    private final IdentityDraftService service = new IdentityDraftService(
        authorization, repository, Clock.fixed(instant, ZoneOffset.UTC));
    private final List<IdentityDraftLine> lines = List.of(
        new IdentityDraftLine("8690000000012", "SKU-12", "Ürün", 2));

    @BeforeEach
    void authorized() {
        when(authorization.requireActiveTerminalForSale("verified-user", merchant, store, terminal))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                author, merchant, store, MerchantRole.CASHIER));
    }

    private IdentityDraftCommand cmd(Integer version, List<IdentityDraftLine> items) {
        return new IdentityDraftCommand(draft, merchant, store, terminal, version, items);
    }

    private Row row(int version, UUID owner, UUID scopeStore, List<IdentityDraftLine> rows) {
        return new Row(draft, merchant, scopeStore, terminal, owner, version, rows, instant);
    }

    @Test
    void createsServerIssuedUuidForMobileWithoutInsecureJavascriptRandomness() {
        when(repository.insert(any(UUID.class), eq(merchant), eq(store), eq(terminal),
            eq(author), eq(lines), eq(instant))).thenReturn(1);
        when(repository.findOwned(eq(merchant), eq(store), eq(terminal), eq(author), any(UUID.class))).thenAnswer(invocation -> {
            UUID generated = invocation.getArgument(4);
            return Optional.of(new Row(generated, merchant, store, terminal,
                author, 1, lines, instant));
        });
        var command = new IdentityDraftCommand(null, merchant, store, terminal, null, lines);
        var created = service.create("verified-user", command);
        assertNotNull(created.draftId());
        assertEquals(1, created.version());
        assertEquals("UNPRICED", created.status());
        verify(repository).insert(eq(created.draftId()), eq(merchant), eq(store),
            eq(terminal), eq(author), eq(lines), eq(instant));
    }

    @Test
    void createsIdempotentlyWithoutMoneyOrExternalProviderCalls() {
        when(repository.insert(draft, merchant, store, terminal, author, lines, instant)).thenReturn(1);
        when(repository.findOwned(merchant, store, terminal, author, draft)).thenReturn(Optional.of(row(1, author, store, lines)));

        var created = service.create("verified-user", cmd(null, lines));
        assertEquals("UNPRICED", created.status());
        assertEquals(1, created.version());
        assertEquals(lines, created.items());
        verify(repository).insert(draft, merchant, store, terminal, author, lines, instant);
    }

    @Test
    void identicalReplayAcceptsOriginalRowButDifferentDraftConflicts() {
        when(repository.insert(draft, merchant, store, terminal, author, lines, instant)).thenReturn(0);
        when(repository.findOwned(merchant, store, terminal, author, draft)).thenReturn(Optional.of(row(1, author, store, lines)));
        assertEquals(1, service.create("verified-user", cmd(null, lines)).version());

        when(repository.findOwned(merchant, store, terminal, author, draft)).thenReturn(Optional.of(
            row(1, author, store, List.of(new IdentityDraftLine(
                "8690000000012", "DIFFERENT", "Ürün", 2)))));
        assertEquals(409, assertThrows(ResponseStatusException.class,
            () -> service.create("verified-user", cmd(null, lines))).getStatusCode().value());
    }

    @Test
    void replaysOnOtherAuthorStoreOrAdvancedRevisionAreDenied() {
        when(repository.findOwned(merchant, store, terminal, author, draft)).thenReturn(Optional.of(row(1, UUID.randomUUID(), store, lines)));
        assertEquals(409, assertThrows(ResponseStatusException.class,
            () -> service.create("verified-user", cmd(null, lines))).getStatusCode().value());
        when(repository.findOwned(merchant, store, terminal, author, draft)).thenReturn(Optional.of(row(1, author, UUID.randomUUID(), lines)));
        assertEquals(409, assertThrows(ResponseStatusException.class,
            () -> service.create("verified-user", cmd(null, lines))).getStatusCode().value());
        when(repository.findOwned(merchant, store, terminal, author, draft)).thenReturn(Optional.of(row(2, author, store, lines)));
        assertEquals(409, assertThrows(ResponseStatusException.class,
            () -> service.create("verified-user", cmd(null, lines))).getStatusCode().value());
    }

    @Test
    void unauthorizedTerminalNeverTouchesRepository() {
        when(authorization.requireActiveTerminalForSale("verified-user", merchant, store, terminal))
            .thenThrow(new AccessDeniedException("denied"));
        assertThrows(AccessDeniedException.class,
            () -> service.create("verified-user", cmd(null, lines)));
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsInvalidAndDuplicateBasketLinesBeforeDatabase() {
        for (var invalid : List.of(
            List.of(new IdentityDraftLine("x", "SKU", "A", 0)),
            List.of(new IdentityDraftLine("x", "SKU", "A", 1000)),
            List.of(new IdentityDraftLine("../", "SKU", "A", 1)),
            List.of(new IdentityDraftLine("x", "", "A", 1)),
            List.of(new IdentityDraftLine("x", "SKU", "", 1)),
            List.of(lines.getFirst(), lines.getFirst())
        )) {
            assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.create("verified-user", cmd(null, invalid))).getStatusCode().value());
        }
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> service.create("verified-user", cmd(1, lines))).getStatusCode().value());
        verifyNoInteractions(repository);
    }

    @Test
    void versionedUpdateIsAtomicAndConflictsAreNeverSilentlyOverwritten() {
        when(repository.update(draft, merchant, store, terminal, author, 1, lines, instant))
            .thenReturn(1);
        when(repository.findOwned(merchant, store, terminal, author, draft)).thenReturn(Optional.of(row(2, author, store, lines)));
        assertEquals(2, service.update("verified-user", cmd(1, lines)).version());

        when(repository.update(draft, merchant, store, terminal, author, 1, lines, instant))
            .thenReturn(0);
        assertEquals(409, assertThrows(ResponseStatusException.class,
            () -> service.update("verified-user", cmd(1, lines))).getStatusCode().value());
    }

    @Test
    void finalRepresentableRevisionIsUsableButExhaustedUpdatesConflict() {
        int max = Integer.MAX_VALUE;
        when(repository.update(draft, merchant, store, terminal, author, max - 1, lines, instant))
            .thenReturn(1);
        when(repository.findOwned(merchant, store, terminal, author, draft))
            .thenReturn(Optional.of(row(max, author, store, lines)));
        assertEquals(max, service.update("verified-user", cmd(max - 1, lines)).version());
        assertEquals(max, service.get("verified-user", merchant, store, terminal, draft).version());

        when(repository.update(draft, merchant, store, terminal, author, max, lines, instant))
            .thenReturn(0);
        clearInvocations(repository);
        assertEquals(409, assertThrows(ResponseStatusException.class,
            () -> service.update("verified-user", cmd(max, lines))).getStatusCode().value());
        verify(repository, never()).findOwned(any(), any(), any(), any(), any());
        when(repository.delete(draft, merchant, store, terminal, author, max)).thenReturn(1);
        service.delete("verified-user", merchant, store, terminal, draft, max);
    }

    @Test
    void updateRejectsUnexpectedRevisionAndChangedItemsInReadback() {
        when(repository.update(draft, merchant, store, terminal, author, 1, lines, instant))
            .thenReturn(1);
        for (Row unexpected : List.of(
            row(1, author, store, lines),
            row(3, author, store, lines),
            row(2, author, store, List.of(new IdentityDraftLine(
                "8690000000012", "SKU-12", "Ürün", 3))))) {
            when(repository.findOwned(merchant, store, terminal, author, draft))
                .thenReturn(Optional.of(unexpected));
            assertThrows(IllegalStateException.class,
                () -> service.update("verified-user", cmd(1, lines)));
        }
        when(repository.findOwned(merchant, store, terminal, author, draft))
            .thenReturn(Optional.of(row(2, author, store, lines)));
        assertEquals(lines, service.update("verified-user", cmd(1, lines)).items());
    }

    @Test
    void mostRecentDraftIsResolvedOnlyAfterActiveTerminalAuthorization() {
        when(repository.latest(merchant, store, terminal, author))
            .thenReturn(Optional.of(row(5, author, store, lines)));
        assertEquals(5, service.latest("verified-user", merchant, store, terminal).version());
        verify(repository).latest(merchant, store, terminal, author);
        when(repository.latest(merchant, store, terminal, author)).thenReturn(Optional.empty());
        assertEquals(404, assertThrows(ResponseStatusException.class,
            () -> service.latest("verified-user", merchant, store, terminal)).getStatusCode().value());
    }

    @Test
    void readIsStrictlyOwnerAndStoreScopedAfterFreshTerminalCheck() {
        when(repository.findOwned(merchant, store, terminal, author, draft)).thenReturn(Optional.of(row(3, author, store, lines)));
        assertEquals(3, service.get("verified-user", merchant, store, terminal, draft).version());
        when(repository.findOwned(merchant, store, terminal, author, draft)).thenReturn(Optional.of(row(3, UUID.randomUUID(), store, lines)));
        assertEquals(404, assertThrows(ResponseStatusException.class,
            () -> service.get("verified-user", merchant, store, terminal, draft)).getStatusCode().value());
        when(repository.findOwned(merchant, store, terminal, author, draft)).thenReturn(Optional.empty());
        assertEquals(404, assertThrows(ResponseStatusException.class,
            () -> service.get("verified-user", merchant, store, terminal, draft)).getStatusCode().value());
    }

    @Test
    void storedDraftGetAndLatestCannotExposeMalformedIdentityPayload() {
        var invalidLines = List.of(
            List.<IdentityDraftLine>of(),
            List.of(lines.getFirst(), lines.getFirst()),
            List.of(new IdentityDraftLine("bad barcode", "SKU-12", "Ürün", 2)),
            List.of(new IdentityDraftLine("8690000000012", "SKU-12", "Ürün", 1000)),
            List.of(new IdentityDraftLine("8690000000012", " ", "Ürün", 2)),
            List.of(new IdentityDraftLine("8690000000012", "SKU-12", "X".repeat(301), 2)));
        var invalidRows = new java.util.ArrayList<Row>();
        for (var invalid : invalidLines) invalidRows.add(row(1, author, store, invalid));
        invalidRows.add(row(0, author, store, lines));
        invalidRows.add(new Row(draft, merchant, store, terminal, author, 1, lines, null));
        invalidRows.add(new Row(draft, merchant, store, terminal, author, 1, lines, instant.plusNanos(1)));
        for (var malformed : invalidRows) {
            when(repository.findOwned(merchant, store, terminal, author, draft)).thenReturn(Optional.of(malformed));
            when(repository.latest(merchant, store, terminal, author)).thenReturn(Optional.of(malformed));
            assertThrows(IllegalStateException.class, () ->
                service.get("verified-user", merchant, store, terminal, draft));
            assertThrows(IllegalStateException.class, () ->
                service.latest("verified-user", merchant, store, terminal));
        }
        var valid = List.of(new IdentityDraftLine("001", "SKU", "Ürün", 1),
            new IdentityDraftLine("1", "sku", "Ürün", 999));
        when(repository.findOwned(merchant, store, terminal, author, draft))
            .thenReturn(Optional.of(row(1, author, store, valid)));
        assertEquals(valid, service.get("verified-user", merchant, store, terminal, draft).items());
    }

    @Test
    void createAndUpdateRejectInvalidPersistedTimestampEvenWithExactItemsAndVersion() {
        when(repository.findOwned(merchant, store, terminal, author, draft))
            .thenReturn(Optional.of(new Row(draft, merchant, store, terminal, author, 1, lines, null)),
                Optional.of(new Row(draft, merchant, store, terminal, author, 2, lines, null)));
        assertThrows(IllegalStateException.class, () -> service.create("verified-user", cmd(null, lines)));
        when(repository.update(draft, merchant, store, terminal, author, 1, lines, instant)).thenReturn(1);
        assertThrows(IllegalStateException.class, () -> service.update("verified-user", cmd(1, lines)));
    }

    @Test
    void scopedLookupMissPreservesNotFoundAndCreateConflict() {
        when(repository.findOwned(merchant, store, terminal, author, draft)).thenReturn(Optional.empty());
        assertEquals(404, assertThrows(ResponseStatusException.class,
            () -> service.get("verified-user", merchant, store, terminal, draft)).getStatusCode().value());
        assertEquals(409, assertThrows(ResponseStatusException.class,
            () -> service.create("verified-user", cmd(null, lines))).getStatusCode().value());
        verify(repository, times(2)).findOwned(merchant, store, terminal, author, draft);
    }

    @Test
    void exactLookupRejectsUnexpectedMerchantTerminalAndDraftIdInReadback() {
        for (Row unexpected : List.of(
            new Row(draft, UUID.randomUUID(), store, terminal, author, 1, lines, instant),
            new Row(draft, merchant, store, UUID.randomUUID(), author, 1, lines, instant),
            new Row(UUID.randomUUID(), merchant, store, terminal, author, 1, lines, instant))) {
            when(repository.findOwned(merchant, store, terminal, author, draft))
                .thenReturn(Optional.of(unexpected));
            assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> service.get("verified-user", merchant, store, terminal, draft)).getStatusCode().value());
            assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> service.create("verified-user", cmd(null, lines))).getStatusCode().value());
            when(repository.update(draft, merchant, store, terminal, author, 1, lines, instant))
                .thenReturn(1);
            assertThrows(IllegalStateException.class, () -> service.update("verified-user", cmd(1, lines)));
        }
    }

    @Test
    void deletesOnlyExactAuthorAndCurrentVersionAfterFreshTerminalAuthorization() {
        when(repository.delete(draft, merchant, store, terminal, author, 4)).thenReturn(1);
        service.delete("verified-user", merchant, store, terminal, draft, 4);
        verify(repository).delete(draft, merchant, store, terminal, author, 4);
        when(repository.delete(draft, merchant, store, terminal, author, 4)).thenReturn(0);
        assertEquals(409, assertThrows(ResponseStatusException.class,
            () -> service.delete("verified-user", merchant, store, terminal, draft, 4))
                .getStatusCode().value());
        verify(repository, times(2)).delete(draft, merchant, store, terminal, author, 4);
    }

    @Test
    void deleteRejectsInvalidVersionAndRevokedTerminalWithoutTouchingRepository() {
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> service.delete("verified-user", merchant, store, terminal, draft, 0))
                .getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> service.delete("verified-user", merchant, store, terminal, null, 1))
                .getStatusCode().value());
        verifyNoInteractions(repository);
        when(authorization.requireActiveTerminalForSale("verified-user", merchant, store, terminal))
            .thenThrow(new AccessDeniedException("revoked"));
        assertThrows(AccessDeniedException.class,
            () -> service.delete("verified-user", merchant, store, terminal, draft, 1));
        verifyNoInteractions(repository);
    }

    @Test
    void historyCursorRequiresBothPartsAndFreshAuthorization() {
        when(repository.historyBefore(merchant, store, terminal, author, 10, instant, draft))
            .thenReturn(List.of(new IdentityDraftRepository.Summary(draft, 1, 1, instant.minusSeconds(1))));
        assertEquals(1, service.historyBefore("verified-user", merchant, store, terminal, 10,
            instant.toString(), draft).drafts().size());
        verify(repository).historyBefore(merchant, store, terminal, author, 10, instant, draft);
        clearInvocations(repository);
        for (String bad : new String[]{null, "", "bad", "2026-11-21T11:00:00.000000001Z",
                "2026-11-21T24:00:00Z"}) {
            assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.historyBefore("verified-user", merchant, store, terminal, 10, bad, draft))
                .getStatusCode().value());
        }
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> service.historyBefore("verified-user", merchant, store, terminal, 10,
                instant.toString(), null)).getStatusCode().value());
        when(authorization.requireActiveTerminalForSale("verified-user", merchant, store, terminal))
            .thenThrow(new AccessDeniedException("revoked"));
        assertThrows(AccessDeniedException.class,
            () -> service.historyBefore("verified-user", merchant, store, terminal, 10,
                instant.toString(), draft));
        verifyNoInteractions(repository);
    }

    @Test
    void historyRejectsOversizedDuplicateOrMalformedRepositoryRows() {
        var first = new IdentityDraftRepository.Summary(draft, 2, 1, instant);
        var other = UUID.randomUUID();
        for (var invalid : List.of(
            List.of(first, new IdentityDraftRepository.Summary(other, 1, 1, instant.minusSeconds(1))),
            List.of(new IdentityDraftRepository.Summary(null, 1, 1, instant)),
            List.of(new IdentityDraftRepository.Summary(draft, 0, 1, instant)),
            List.of(new IdentityDraftRepository.Summary(draft, 1, 81, instant)),
            List.of(new IdentityDraftRepository.Summary(draft, 1, 1, null)),
            List.of(new IdentityDraftRepository.Summary(draft, 1, 1, instant.plusNanos(1))))) {
            when(repository.history(merchant, store, terminal, author, 1)).thenReturn(invalid);
            assertThrows(IllegalStateException.class,
                () -> service.history("verified-user", merchant, store, terminal, 1));
        }
        when(repository.history(merchant, store, terminal, author, 2))
            .thenReturn(List.of(first, new IdentityDraftRepository.Summary(draft, 1, 1, instant.minusSeconds(1))));
        assertThrows(IllegalStateException.class,
            () -> service.history("verified-user", merchant, store, terminal, 2));
        when(repository.history(merchant, store, terminal, author, 2))
            .thenReturn(List.of(first, new IdentityDraftRepository.Summary(other, 1, 1, instant.plusSeconds(1))));
        assertThrows(IllegalStateException.class,
            () -> service.history("verified-user", merchant, store, terminal, 2));
    }

    @Test
    void historyTiedUuidOrderAndExclusiveCursorMatchPostgresUnsignedTuple() {
        UUID high = UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff");
        UUID low = UUID.fromString("00000000-0000-0000-0000-000000000001");
        var first = new IdentityDraftRepository.Summary(high, 1, 1, instant);
        var second = new IdentityDraftRepository.Summary(low, 1, 1, instant);
        when(repository.history(merchant, store, terminal, author, 2)).thenReturn(List.of(first, second), List.of(second, first));
        assertEquals(List.of(high, low), service.history("verified-user", merchant, store, terminal, 2)
            .drafts().stream().map(s -> s.draftId()).toList());
        assertThrows(IllegalStateException.class,
            () -> service.history("verified-user", merchant, store, terminal, 2));
        when(repository.historyBefore(merchant, store, terminal, author, 2, instant, high))
            .thenReturn(List.of(second), List.of(first), List.of(new IdentityDraftRepository.Summary(low, 1, 1, instant.plusSeconds(1))));
        assertEquals(low, service.historyBefore("verified-user", merchant, store, terminal, 2,
            instant.toString(), high).drafts().getFirst().draftId());
        assertThrows(IllegalStateException.class, () -> service.historyBefore(
            "verified-user", merchant, store, terminal, 2, instant.toString(), high));
        assertThrows(IllegalStateException.class, () -> service.historyBefore(
            "verified-user", merchant, store, terminal, 2, instant.toString(), high));
    }

    @Test
    void historyAuthorizesBeforeAnyEnumerationAndReturnsBoundedOwnMetadata() {
        var repoRows = List.of(
            new IdentityDraftRepository.Summary(draft, 2, 1, instant),
            new IdentityDraftRepository.Summary(UUID.randomUUID(), 1, 3, instant.minusSeconds(30)));
        when(repository.history(merchant, store, terminal, author, 10)).thenReturn(repoRows);
        var response = service.history("verified-user", merchant, store, terminal, 10);
        assertEquals(2, response.drafts().size());
        assertEquals(draft, response.drafts().getFirst().draftId());
        assertEquals("UNPRICED", response.drafts().getFirst().status());
        assertEquals(1, response.drafts().getFirst().itemCount());
        assertEquals(2, response.drafts().getFirst().version());
        verify(repository).history(merchant, store, terminal, author, 10);

        for (int limit : new int[] {0, 21, -1}) {
            assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.history("verified-user", merchant, store, terminal, limit))
                .getStatusCode().value());
        }
        clearInvocations(repository);
        when(authorization.requireActiveTerminalForSale("verified-user", merchant, store, terminal))
            .thenThrow(new AccessDeniedException("revoked"));
        assertThrows(AccessDeniedException.class,
            () -> service.history("verified-user", merchant, store, terminal, 10));
        verifyNoInteractions(repository);
    }
}
