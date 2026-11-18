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

class ProviderReferenceVaultRotationTest {
    private final String firstKey = Base64.getEncoder().encodeToString(
        "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));
    private final String secondKey = Base64.getEncoder().encodeToString(
        "fedcba9876543210fedcba9876543210".getBytes(StandardCharsets.UTF_8));
    private final ProviderReferenceCipher v1 = new ProviderReferenceCipher(firstKey);
    private final ProviderReferenceCipherV2 v2 = new ProviderReferenceCipherV2(secondKey);
    private final ProviderReferenceVaultRepository repo = mock(ProviderReferenceVaultRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-16T08:00:00Z"), ZoneOffset.UTC);
    private final UUID actor = UUID.randomUUID();

    private SaleProviderReferenceBinding binding() {
        var record = mock(SaleProviderReferenceBinding.class);
        when(record.getId()).thenReturn(UUID.randomUUID());
        when(record.getMerchantId()).thenReturn(UUID.randomUUID());
        when(record.getStoreId()).thenReturn(UUID.randomUUID());
        when(record.getTerminalId()).thenReturn(UUID.randomUUID());
        when(record.getSaleKeyId()).thenReturn(UUID.randomUUID());
        when(record.getProviderKind()).thenReturn(Kind.TMS);
        when(record.getProviderIssuer()).thenReturn("VERIFIED_TMS");
        when(record.getReferenceHmacSha256()).thenReturn("a".repeat(64));
        return record;
    }

    private void mockVersionOne(SaleProviderReferenceBinding binding, String reference) {
        var encrypted = new Envelope(1, v1.seal(binding, reference));
        when(repo.findScoped(binding.getId(), binding.getMerchantId(), binding.getStoreId(),
            binding.getTerminalId(), binding.getSaleKeyId(), Kind.TMS))
            .thenReturn(Optional.of(encrypted));
    }

    @Test
    void appendOnlyRewrapPreservesV1AndPrefersV2ForTrustedRead() {
        var binding = binding();
        String reference = "TMS-000001-UNIQUE";
        mockVersionOne(binding, reference);
        AtomicReference<Envelope> v2Row = new AtomicReference<>();
        when(repo.findVersionTwoScoped(binding.getId(), binding.getMerchantId(),
            binding.getStoreId(), binding.getTerminalId(), binding.getSaleKeyId(), Kind.TMS))
            .thenAnswer(ignored -> Optional.ofNullable(v2Row.get()));
        UUID bindingId = binding.getId();
        UUID merchantId = binding.getMerchantId();
        UUID storeId = binding.getStoreId();
        UUID terminalId = binding.getTerminalId();
        UUID saleId = binding.getSaleKeyId();
        when(repo.insertVersionTwoIfAbsent(eq(bindingId), eq(merchantId),
            eq(storeId), eq(terminalId), eq(saleId),
            eq(Kind.TMS), any(), eq(actor), eq(clock.instant())))
            .thenAnswer(invocation -> {
                v2Row.set(new Envelope(2, invocation.getArgument(6)));
                return 1;
            });
        var vault = new ProviderReferenceVault(v1, v2, repo, true, clock);
        assertTrue(vault.rewrapVersionTwo(binding, actor));
        assertEquals(reference, vault.resolveForTrustedInquiry(binding));
        assertFalse(vault.rewrapVersionTwo(binding, actor));
        verify(repo, times(1)).insertVersionTwoIfAbsent(any(), any(), any(), any(), any(),
            any(), any(), any(), any());
        assertEquals(reference, v1.open(binding,
            repo.findScoped(binding.getId(), binding.getMerchantId(), binding.getStoreId(),
                binding.getTerminalId(), binding.getSaleKeyId(), Kind.TMS).orElseThrow().sealed()));
        assertFalse(vault.rewrapVersionTwo(binding, UUID.randomUUID()));
    }

    @Test
    void corruptedVersionTwoFailsClosedWithoutFallingBackToIntactV1() {
        var binding = binding();
        var original = v1.seal(binding, "TMS-VALID-REF");
        var corrupted = v2.seal(binding, "TMS-VALID-REF");
        byte[] mutated = corrupted.ciphertext().clone();
        mutated[0] ^= 0x04;
        when(repo.findVersionTwoScoped(binding.getId(), binding.getMerchantId(),
            binding.getStoreId(), binding.getTerminalId(), binding.getSaleKeyId(), Kind.TMS))
            .thenReturn(Optional.of(new Envelope(2,
                new ProviderReferenceCipher.Sealed(corrupted.nonce(), mutated))));
        var vault = new ProviderReferenceVault(v1, v2, repo, true, clock);
        assertThrows(IllegalStateException.class, () -> vault.resolveForTrustedInquiry(binding));
        verify(repo, never()).findScoped(any(), any(), any(), any(), any(), any());
        assertEquals("TMS-VALID-REF", v1.open(binding, original));
    }

    @Test
    void versionTwoCanBeReadWithoutLegacyV1KeyAfterSuccessfulRewrap() {
        var binding = binding();
        var ciphertextV2 = v2.seal(binding, "TMS-REF-NEW-KEY");
        when(repo.findVersionTwoScoped(binding.getId(), binding.getMerchantId(),
            binding.getStoreId(), binding.getTerminalId(), binding.getSaleKeyId(), Kind.TMS))
            .thenReturn(Optional.of(new Envelope(2, ciphertextV2)));
        var withoutOldKey = new ProviderReferenceVault(
            new ProviderReferenceCipher(""), v2, repo, true, clock);
        assertTrue(withoutOldKey.available());
        assertEquals("TMS-REF-NEW-KEY", withoutOldKey.resolveForTrustedInquiry(binding));
        verify(repo, never()).findScoped(any(), any(), any(), any(), any(), any());
    }

    @Test
    void wrongV2KeyOrVersionCannotDecryptOrDowngrade() {
        var binding = binding();
        var encrypted = v2.seal(binding, "TMS-REF");
        assertThrows(IllegalStateException.class, () -> v1.open(binding, encrypted));
        assertThrows(IllegalStateException.class, () -> v2.open(binding, v1.seal(binding, "TMS-REF")));
        when(repo.findVersionTwoScoped(binding.getId(), binding.getMerchantId(),
            binding.getStoreId(), binding.getTerminalId(), binding.getSaleKeyId(), Kind.TMS))
            .thenReturn(Optional.of(new Envelope(3, encrypted)));
        var vault = new ProviderReferenceVault(v1, v2, repo, true, clock);
        assertThrows(IllegalStateException.class, () -> vault.resolveForTrustedInquiry(binding));
    }

    @Test
    void rotationCannotStartIfEitherKeyIsUnavailable() {
        var binding = binding();
        var withoutSecond = new ProviderReferenceVault(
            v1, new ProviderReferenceCipherV2(""), repo, true, clock);
        assertThrows(IllegalStateException.class, () ->
            withoutSecond.rewrapVersionTwo(binding, actor));
        var withoutFirst = new ProviderReferenceVault(
            new ProviderReferenceCipher(""), v2, repo, true, clock);
        assertThrows(IllegalStateException.class, () ->
            withoutFirst.rewrapVersionTwo(binding, actor));
        verifyNoInteractions(repo);
    }
}
