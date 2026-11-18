package com.fac.pos.synchronization.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fac.pos.synchronization.entity.SaleProviderReferenceBinding;
import com.fac.pos.synchronization.port.ProviderReferenceAttestation.Kind;
import com.fac.pos.synchronization.repository.ProviderReferenceVaultRepository;
import com.fac.pos.synchronization.repository.ProviderReferenceVaultRepository.Envelope;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ProviderReferenceVaultTest {
    private final Instant now = Instant.parse("2026-11-16T08:00:00Z");
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    private final ProviderReferenceCipher cipher = new ProviderReferenceCipher(
        Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef"
            .getBytes(StandardCharsets.UTF_8)));
    private final ProviderReferenceVaultRepository repo = mock(ProviderReferenceVaultRepository.class);

    @BeforeEach
    void noV2RecordInLegacyFixtures() {
        lenient().when(repo.findVersionTwoScoped(any(), any(), any(), any(), any(), any()))
            .thenReturn(Optional.empty());
    }

    private SaleProviderReferenceBinding binding() {
        var binding = mock(SaleProviderReferenceBinding.class);
        when(binding.getId()).thenReturn(UUID.randomUUID());
        when(binding.getMerchantId()).thenReturn(UUID.randomUUID());
        when(binding.getStoreId()).thenReturn(UUID.randomUUID());
        when(binding.getTerminalId()).thenReturn(UUID.randomUUID());
        when(binding.getSaleKeyId()).thenReturn(UUID.randomUUID());
        when(binding.getProviderKind()).thenReturn(Kind.ACQUIRER);
        when(binding.getProviderIssuer()).thenReturn("VERIFIED_ACQUIRER");
        when(binding.getReferenceHmacSha256()).thenReturn("a".repeat(64));
        return binding;
    }

    @Test
    void storesOnceAndResolvesExactTrustedReference() {
        var binding = binding();
        // Read mock properties BEFORE matcher registration: invoking mock
        // getters between eq(...) calls corrupts Mockito's matcher stack.
        UUID id = binding.getId();
        UUID merchant = binding.getMerchantId();
        UUID store = binding.getStoreId();
        UUID terminal = binding.getTerminalId();
        UUID sale = binding.getSaleKeyId();
        var saved = new AtomicReference<Envelope>();
        when(repo.findScoped(id, merchant, store, terminal, sale, Kind.ACQUIRER))
            .thenAnswer(ignored -> Optional.ofNullable(saved.get()));
        when(repo.insertIfAbsent(eq(id), eq(merchant), eq(store), eq(terminal),
            eq(sale), eq(Kind.ACQUIRER), any(), eq(now)))
            .thenAnswer(invocation -> {
                saved.set(new Envelope(1, invocation.getArgument(6)));
                return 1;
            });
        var vault = new ProviderReferenceVault(cipher, repo, true, clock);

        assertTrue(vault.storeIfEnabled(binding, "ACQ-REF-000001"));
        assertEquals("ACQ-REF-000001", vault.resolveForTrustedInquiry(binding));
        assertFalse(vault.storeIfEnabled(binding, "ACQ-REF-000001"));
        verify(repo, times(1)).insertIfAbsent(any(), any(), any(), any(), any(),
            any(), any(), any());
        assertThrows(ProviderReferenceConflictException.class,
            () -> vault.storeIfEnabled(binding, "OTHER-REFERENCE"));
    }

    @Test
    void disabledVaultNeverTouchesDatabaseOrDecrypts() {
        var vault = new ProviderReferenceVault(cipher, repo, false, clock);
        assertFalse(vault.available());
        assertFalse(vault.storeIfEnabled(binding(), "ACQ-REF-000001"));
        assertThrows(IllegalStateException.class, () -> vault.resolveForTrustedInquiry(binding()));
        verifyNoInteractions(repo);
    }

    @Test
    void missingKeyFailsClosedWhenVaultEnabled() {
        var noKey = new ProviderReferenceCipher("");
        var vault = new ProviderReferenceVault(noKey, repo, true, clock);
        assertFalse(vault.available());
        assertThrows(IllegalStateException.class,
            () -> vault.storeIfEnabled(binding(), "ACQ-REF-000001"));
        verifyNoInteractions(repo);
    }

    @Test
    void missingCiphertextIsNeverSilentlyReturnedAsSuccess() {
        var binding = binding();
        when(repo.findScoped(binding.getId(), binding.getMerchantId(), binding.getStoreId(),
            binding.getTerminalId(), binding.getSaleKeyId(), Kind.ACQUIRER))
            .thenReturn(Optional.empty());
        var vault = new ProviderReferenceVault(cipher, repo, true, clock);
        assertThrows(IllegalStateException.class, () -> vault.resolveForTrustedInquiry(binding));
    }

    @Test
    void unexpectedKeyVersionIsRejectedBeforeDecrypt() {
        var binding = binding();
        when(repo.findScoped(binding.getId(), binding.getMerchantId(), binding.getStoreId(),
            binding.getTerminalId(), binding.getSaleKeyId(), Kind.ACQUIRER))
            .thenReturn(Optional.of(new Envelope(99,
                new ProviderReferenceCipher.Sealed(new byte[12], new byte[32]))));
        var vault = new ProviderReferenceVault(cipher, repo, true, clock);
        assertThrows(IllegalStateException.class, () -> vault.resolveForTrustedInquiry(binding));
    }
}
