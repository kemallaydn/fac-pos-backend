package com.fac.pos.terminal.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

import com.fac.pos.terminal.entity.Terminal;
import com.fac.pos.terminal.entity.TrustedTerminalDeviceKey;
import com.fac.pos.terminal.entity.TerminalStatus;
import com.fac.pos.terminal.repository.TerminalRepository;
import com.fac.pos.terminal.repository.TrustedTerminalDeviceKeyRepository;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DatabaseTrustedTerminalKeyResolverTest {
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID terminal = UUID.randomUUID();
    private final TrustedTerminalDeviceKeyRepository keys = mock(TrustedTerminalDeviceKeyRepository.class);
    private final TerminalRepository terminals = mock(TerminalRepository.class);
    private final DatabaseTrustedTerminalKeyResolver resolver =
        new DatabaseTrustedTerminalKeyResolver(keys, terminals);

    private void pending() {
        Terminal t = new Terminal(terminal, merchant, store, "POS-1", Instant.now());
        when(terminals.findByIdAndMerchantIdAndStoreIdAndStatus(
            terminal, merchant, store, TerminalStatus.PENDING)).thenReturn(Optional.of(t));
    }

    private void keyRecord(String spki, Instant issued, Instant expiry) {
        var record = new TrustedTerminalDeviceKey(UUID.randomUUID(), merchant, store, terminal,
            spki, "a".repeat(64), "APPROVED_TEST_CA", "b".repeat(64),
            UUID.randomUUID(), issued, expiry, Instant.now().minusSeconds(100));
        when(keys.findByMerchantIdAndStoreIdAndTerminalIdAndRevokedAtIsNull(merchant, store, terminal))
            .thenReturn(Optional.of(record));
    }

    @Test
    void loadsOnlyAttestedUnexpiredEd25519PublicKey() throws Exception {
        pending();
        var pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        keyRecord(Base64.getEncoder().encodeToString(pair.getPublic().getEncoded()),
            Instant.now().minusSeconds(10), Instant.now().plusSeconds(3600));
        assertEquals(pair.getPublic(), resolver.resolve(merchant, store, terminal).orElseThrow());
    }

    @Test
    void revokedOrNonPendingTerminalNeverResolves() {
        assertTrue(resolver.resolve(merchant, store, terminal).isEmpty());
        verifyNoInteractions(keys);
    }

    @Test
    void expiredKeyIsNotUsable() throws Exception {
        pending();
        var pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        keyRecord(Base64.getEncoder().encodeToString(pair.getPublic().getEncoded()),
            Instant.now().minusSeconds(3600), Instant.now().minusSeconds(5));
        assertTrue(resolver.resolve(merchant, store, terminal).isEmpty());
    }

    @Test
    void invalidKeyEncodingCannotBypassValidation() {
        pending();
        keyRecord("not-a-key", Instant.now().minusSeconds(10), Instant.now().plusSeconds(3600));
        assertTrue(resolver.resolve(merchant, store, terminal).isEmpty());
    }
}
