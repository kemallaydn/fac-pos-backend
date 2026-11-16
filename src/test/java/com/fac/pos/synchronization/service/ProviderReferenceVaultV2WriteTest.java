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
import org.junit.jupiter.api.Test;

/** Tests the safe switch for NEW authenticated references, not payment I/O. */
class ProviderReferenceVaultV2WriteTest {
    private static final String V1_KEY = Base64.getEncoder().encodeToString(
        "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));
    private static final String V2_KEY = Base64.getEncoder().encodeToString(
        "fedcba9876543210fedcba9876543210".getBytes(StandardCharsets.UTF_8));
    private final ProviderReferenceCipher v1 = new ProviderReferenceCipher(V1_KEY);
    private final ProviderReferenceCipherV2 v2 = new ProviderReferenceCipherV2(V2_KEY);
    private final ProviderReferenceVaultRepository repo = mock(ProviderReferenceVaultRepository.class);
    private final Instant timestamp = Instant.parse("2026-11-16T10:00:00Z");
    private final Clock clock = Clock.fixed(timestamp, ZoneOffset.UTC);
    private final UUID actor = UUID.randomUUID();

    private SaleProviderReferenceBinding binding() {
        var b = mock(SaleProviderReferenceBinding.class);
        when(b.getId()).thenReturn(UUID.randomUUID());
        when(b.getMerchantId()).thenReturn(UUID.randomUUID());
        when(b.getStoreId()).thenReturn(UUID.randomUUID());
        when(b.getTerminalId()).thenReturn(UUID.randomUUID());
        when(b.getSaleKeyId()).thenReturn(UUID.randomUUID());
        when(b.getProviderKind()).thenReturn(Kind.TMS);
        when(b.getProviderIssuer()).thenReturn("TRUSTED_TMS");
        when(b.getReferenceHmacSha256()).thenReturn("a".repeat(64));
        return b;
    }

    private AtomicReference<Envelope> setUpVersionTwo(SaleProviderReferenceBinding b) {
        UUID id = b.getId(), merchant = b.getMerchantId(), store = b.getStoreId();
        UUID terminal = b.getTerminalId(), sale = b.getSaleKeyId();
        AtomicReference<Envelope> existing = new AtomicReference<>();
        when(repo.findVersionTwoScoped(id, merchant, store, terminal, sale, Kind.TMS))
            .thenAnswer(ignored -> Optional.ofNullable(existing.get()));
        when(repo.insertVersionTwoIfAbsent(eq(id), eq(merchant), eq(store),
            eq(terminal), eq(sale), eq(Kind.TMS), any(), eq(actor), eq(timestamp)))
            .thenAnswer(call -> {
                existing.set(new Envelope(2, call.getArgument(6)));
                return 1;
            });
        return existing;
    }

    @Test
    void freshV2WriteCreatesOnlyVersionTwoCiphertextAndReturnsSameReference() {
        var binding = binding();
        var written = setUpVersionTwo(binding);
        var vault = new ProviderReferenceVault(v1, v2, repo, true, 2, clock);
        assertTrue(vault.storeIfEnabled(binding, "TMS-CORRELATED-REF", actor));
        assertEquals(2, written.get().keyVersion());
        assertEquals("TMS-CORRELATED-REF", vault.resolveForTrustedInquiry(binding));
        verify(repo, never()).insertIfAbsent(any(), any(), any(), any(), any(),
            any(), any(), any());
        verify(repo).insertVersionTwoIfAbsent(any(), any(), any(), any(), any(),
            eq(Kind.TMS), any(), eq(actor), eq(timestamp));
        assertFalse(vault.storeIfEnabled(binding, "TMS-CORRELATED-REF", actor));
        verify(repo, times(1)).insertVersionTwoIfAbsent(any(), any(), any(), any(), any(),
            any(), any(), any(), any());
        assertThrows(ProviderReferenceConflictException.class,
            () -> vault.storeIfEnabled(binding, "ANOTHER-REF", actor));
    }

    @Test
    void matchingLegacyV1IsValidatedBeforeV2AppendWithoutOverwritingV1() {
        var binding = binding();
        var first = new Envelope(1, v1.seal(binding, "OLD-REF-00042"));
        when(repo.findScoped(binding.getId(), binding.getMerchantId(), binding.getStoreId(),
            binding.getTerminalId(), binding.getSaleKeyId(), Kind.TMS))
            .thenReturn(Optional.of(first));
        setUpVersionTwo(binding);

        var vault = new ProviderReferenceVault(v1, v2, repo, true, 2, clock);
        assertTrue(vault.storeIfEnabled(binding, "OLD-REF-00042", actor));
        assertEquals("OLD-REF-00042", vault.resolveForTrustedInquiry(binding));
        assertArrayEquals(first.sealed().ciphertext(),
            repo.findScoped(binding.getId(), binding.getMerchantId(), binding.getStoreId(),
                binding.getTerminalId(), binding.getSaleKeyId(), Kind.TMS)
                .orElseThrow().sealed().ciphertext());
        verify(repo, never()).insertIfAbsent(any(), any(), any(), any(), any(),
            any(), any(), any());
    }

    @Test
    void oldV1MismatchRejectsNewV2WithoutWriting() {
        var binding = binding();
        var existingV1 = new Envelope(1, v1.seal(binding, "ORIGINAL-REF"));
        when(repo.findScoped(binding.getId(), binding.getMerchantId(), binding.getStoreId(),
            binding.getTerminalId(), binding.getSaleKeyId(), Kind.TMS))
            .thenReturn(Optional.of(existingV1));
        var vault = new ProviderReferenceVault(v1, v2, repo, true, 2, clock);
        assertThrows(ProviderReferenceConflictException.class,
            () -> vault.storeIfEnabled(binding, "FORGED-REF", actor));
        verify(repo, never()).insertVersionTwoIfAbsent(any(), any(), any(), any(),
            any(), any(), any(), any(), any());
    }

    @Test
    void V1LegacyRecordWithoutOriginalKeyFailsClosed() {
        var binding = binding();
        var existingV1 = new Envelope(1, v1.seal(binding, "OLD-REF"));
        when(repo.findScoped(binding.getId(), binding.getMerchantId(), binding.getStoreId(),
            binding.getTerminalId(), binding.getSaleKeyId(), Kind.TMS))
            .thenReturn(Optional.of(existingV1));
        var noV1Key = new ProviderReferenceVault(
            new ProviderReferenceCipher(""), v2, repo, true, 2, clock);
        assertThrows(IllegalStateException.class,
            () -> noV1Key.storeIfEnabled(binding, "OLD-REF", actor));
        verify(repo, never()).insertVersionTwoIfAbsent(any(), any(), any(), any(),
            any(), any(), any(), any(), any());
    }

    @Test
    void freshV2DoesNotRequireOldV1SecretButNeedsV2AndVerifiedActor() {
        var binding = binding();
        setUpVersionTwo(binding);
        var noV1Key = new ProviderReferenceVault(
            new ProviderReferenceCipher(""), v2, repo, true, 2, clock);
        assertTrue(noV1Key.storeIfEnabled(binding, "V2-ONLY", actor));
        assertEquals("V2-ONLY", noV1Key.resolveForTrustedInquiry(binding));

        var missingActor = new ProviderReferenceVault(v1, v2, repo, true, 2, clock);
        var otherBinding = binding();
        assertThrows(IllegalStateException.class,
            () -> missingActor.storeIfEnabled(otherBinding, "OTHER", null));

        var noV2Key = new ProviderReferenceVault(v1,
            new ProviderReferenceCipherV2(""), repo, true, 2, clock);
        assertThrows(IllegalStateException.class,
            () -> noV2Key.storeIfEnabled(otherBinding, "OTHER", actor));
    }

    @Test
    void switchingBackToV1DoesNotDowngradeExistingV2OrIgnoreCorruption() {
        var binding = binding();
        var data = v2.seal(binding, "TRUSTED-REF");
        when(repo.findVersionTwoScoped(binding.getId(), binding.getMerchantId(),
            binding.getStoreId(), binding.getTerminalId(), binding.getSaleKeyId(), Kind.TMS))
            .thenReturn(Optional.of(new Envelope(2, data)));
        var v1Mode = new ProviderReferenceVault(v1, v2, repo, true, 1, clock);
        assertFalse(v1Mode.storeIfEnabled(binding, "TRUSTED-REF", actor));
        verify(repo, never()).insertIfAbsent(any(), any(), any(), any(), any(), any(), any(), any());

        var changed = data.ciphertext().clone();
        changed[0] ^= 0x04;
        when(repo.findVersionTwoScoped(binding.getId(), binding.getMerchantId(),
            binding.getStoreId(), binding.getTerminalId(), binding.getSaleKeyId(), Kind.TMS))
            .thenReturn(Optional.of(new Envelope(2,
                new ProviderReferenceCipher.Sealed(data.nonce(), changed))));
        assertThrows(IllegalStateException.class,
            () -> v1Mode.storeIfEnabled(binding, "TRUSTED-REF", actor));
        verify(repo, never()).insertIfAbsent(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void invalidConfiguredWriteVersionFailsStartupClosed() {
        assertThrows(IllegalStateException.class,
            () -> new ProviderReferenceVault(v1, v2, repo, true, 0, clock));
        assertThrows(IllegalStateException.class,
            () -> new ProviderReferenceVault(v1, v2, repo, true, 3, clock));
    }
}
