package com.fac.pos.synchronization.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.sales.entity.SaleIdempotencyKey;
import com.fac.pos.sales.repository.SaleIdempotencyKeyRepository;
import com.fac.pos.synchronization.entity.SaleProviderReferenceBinding;
import com.fac.pos.synchronization.port.ProviderReferenceAttestation;
import com.fac.pos.synchronization.port.ProviderReferenceAttestation.Kind;
import com.fac.pos.synchronization.port.ProviderReferenceAttestation.ReferenceScope;
import com.fac.pos.synchronization.port.ProviderReferenceAttestation.VerifiedReference;
import com.fac.pos.synchronization.repository.SaleProviderReferenceBindingRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;

class SaleProviderReferenceBindingServiceTest {
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID terminal = UUID.randomUUID();
    private final UUID user = UUID.randomUUID();
    private final UUID transaction = UUID.randomUUID();
    private final UUID saleKeyId = UUID.randomUUID();
    private final UUID bindingId = UUID.randomUUID();
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-16T08:00:00Z"), ZoneOffset.UTC);
    private static final String SIGNATURE = "provider-signed-fixture";
    private static final String ISSUER = "ACQ-TEST";
    private static final String PROVIDER_REFERENCE = "PROVIDER-000001";
    private static final String EVIDENCE_HASH = "a".repeat(64);
    private static final String KEY_BASE64 =
        Base64.getEncoder().encodeToString("unit-test-only-secret-32-bytes-00000000".getBytes(StandardCharsets.UTF_8));

    private final PosAuthorizationService authorization = mock(PosAuthorizationService.class);
    private final SaleIdempotencyKeyRepository saleKeys = mock(SaleIdempotencyKeyRepository.class);
    private final SaleProviderReferenceBindingRepository bindings = mock(SaleProviderReferenceBindingRepository.class);
    private final ProviderReferenceAttestation verifier = mock(ProviderReferenceAttestation.class);
    private final PosAuditService audit = mock(PosAuditService.class);
    private final ProviderReferenceVault vault = mock(ProviderReferenceVault.class);

    private SaleProviderReferenceBindingService service() {
        return new SaleProviderReferenceBindingService(authorization, saleKeys, bindings,
            verifier, audit, vault, true, KEY_BASE64, clock);
    }

    private ReferenceScope scope() {
        return new ReferenceScope(merchant, store, terminal, transaction, saleKeyId);
    }

    private VerifiedReference verified(String issuer, String reference, ReferenceScope claims,
            Kind kind, Instant attestedAt) {
        return new VerifiedReference(claims, kind, issuer, reference, EVIDENCE_HASH, attestedAt);
    }

    private SaleProviderReferenceBinding stored(Kind kind, String referenceHmac) {
        var stored = mock(SaleProviderReferenceBinding.class);
        when(stored.getId()).thenReturn(bindingId);
        when(stored.getMerchantId()).thenReturn(merchant);
        when(stored.getStoreId()).thenReturn(store);
        when(stored.getTerminalId()).thenReturn(terminal);
        when(stored.getSaleKeyId()).thenReturn(saleKeyId);
        when(stored.getProviderKind()).thenReturn(kind);
        when(stored.getProviderIssuer()).thenReturn(ISSUER);
        when(stored.getReferenceHmacSha256()).thenReturn(referenceHmac);
        when(stored.getEvidenceSha256()).thenReturn(EVIDENCE_HASH);
        return stored;
    }

    @BeforeEach
    void authorizedSale() {
        when(authorization.requireActiveTerminalForSale("verified", merchant, store, terminal))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                user, merchant, store, MerchantRole.CASHIER));
        var sale = mock(SaleIdempotencyKey.class);
        when(sale.getId()).thenReturn(saleKeyId);
        when(sale.getStoreId()).thenReturn(store);
        when(sale.getTerminalId()).thenReturn(terminal);
        when(saleKeys.findByMerchantIdAndClientTransactionId(merchant, transaction))
            .thenReturn(Optional.of(sale));
    }

    private void verifiedProof(Kind kind) {
        when(verifier.verify(scope(), kind, SIGNATURE))
            .thenReturn(Optional.of(verified(ISSUER, PROVIDER_REFERENCE, scope(),
                kind, clock.instant().minusSeconds(60))));
    }

    private void prepareExistingRow(Kind kind, int inserted) {
        verifiedProof(kind);
        java.util.concurrent.atomic.AtomicReference<String> referenceDigest =
            new java.util.concurrent.atomic.AtomicReference<>();
        var existing = stored(kind, "0".repeat(64));
        when(existing.getReferenceHmacSha256()).thenAnswer(ignored -> referenceDigest.get());
        when(bindings.findByMerchantIdAndSaleKeyIdAndProviderKind(merchant, saleKeyId, kind))
            .thenReturn(Optional.of(existing));
        when(bindings.insertIfAbsent(any(UUID.class), eq(merchant), eq(store), eq(terminal),
            eq(saleKeyId), eq(kind.name()), eq(ISSUER), anyString(),
            eq(EVIDENCE_HASH), eq(clock.instant().minusSeconds(60)), eq(user),
            eq(clock.instant()))).thenAnswer(call -> {
                referenceDigest.set(call.getArgument(7));
                return inserted;
            });
    }

    @Test
    void verifiedProviderReferenceIsBoundWithoutStoringRawReference() throws Exception {
        prepareExistingRow(Kind.ACQUIRER, 1);
        var result = service().register("verified", merchant, store, terminal,
            transaction, Kind.ACQUIRER, SIGNATURE);

        assertEquals(bindingId, result.bindingId());
        assertEquals(saleKeyId, result.saleReservationId());
        assertEquals(Kind.ACQUIRER, result.providerKind());
        assertFalse(result.duplicate());
        verify(audit).record(merchant, store, terminal, user,
            "PROVIDER_REFERENCE_ATTESTED", bindingId, null);
        ArgumentCaptor<String> digest = ArgumentCaptor.forClass(String.class);
        verify(bindings).insertIfAbsent(any(UUID.class), eq(merchant), eq(store), eq(terminal),
            eq(saleKeyId), eq("ACQUIRER"), eq(ISSUER), digest.capture(),
            eq(EVIDENCE_HASH), eq(clock.instant().minusSeconds(60)), eq(user), eq(clock.instant()));
        assertTrue(digest.getValue().matches("[0-9a-f]{64}"));
        String plainSha256 = HexFormat.of().formatHex(
            MessageDigest.getInstance("SHA-256").digest(PROVIDER_REFERENCE.getBytes(StandardCharsets.UTF_8)));
        assertNotEquals(plainSha256, digest.getValue());
        assertNotEquals(PROVIDER_REFERENCE, digest.getValue());
    }

    @Test
    void sameVerifiedReferenceIsIdempotentWithoutRepeatedAudit() {
        prepareExistingRow(Kind.TMS, 0);
        var result = service().register("verified", merchant, store, terminal,
            transaction, Kind.TMS, SIGNATURE);
        assertTrue(result.duplicate());
        assertEquals(bindingId, result.bindingId());
        verifyNoInteractions(audit);
    }

    @Test
    void immutableReferenceMismatchIsRejectedWithoutAudit() {
        verifiedProof(Kind.TMS);
        var mismatch = stored(Kind.TMS, "b".repeat(64));
        when(bindings.insertIfAbsent(any(UUID.class), any(), any(), any(), any(),
            anyString(), anyString(), anyString(), anyString(), any(), any(), any())).thenReturn(0);
        when(bindings.findByMerchantIdAndSaleKeyIdAndProviderKind(merchant, saleKeyId, Kind.TMS))
            .thenReturn(Optional.of(mismatch));
        assertThrows(ProviderReferenceConflictException.class, () ->
            service().register("verified", merchant, store, terminal, transaction, Kind.TMS, SIGNATURE));
        verifyNoInteractions(audit);
    }

    @Test
    void defaultDisabledOrMissingSecretCannotCallVerifierOrDatabase() {
        var disabled = new SaleProviderReferenceBindingService(
            authorization, saleKeys, bindings, verifier, audit, vault, false, "", clock);
        assertThrows(AccessDeniedException.class, () ->
            disabled.register("verified", merchant, store, terminal, transaction, Kind.TMS, SIGNATURE));
        var noSecret = new SaleProviderReferenceBindingService(
            authorization, saleKeys, bindings, verifier, audit, vault, true, "", clock);
        assertThrows(AccessDeniedException.class, () ->
            noSecret.register("verified", merchant, store, terminal, transaction, Kind.TMS, SIGNATURE));
        verifyNoInteractions(verifier, bindings, audit);
    }

    @Test
    void missingOriginalSaleOrWrongScopeIsNotAttested() {
        when(saleKeys.findByMerchantIdAndClientTransactionId(merchant, transaction))
            .thenReturn(Optional.empty());
        assertThrows(AccessDeniedException.class, () ->
            service().register("verified", merchant, store, terminal, transaction, Kind.TMS, SIGNATURE));
        verifyNoInteractions(verifier, bindings);
    }

    @Test
    void fakeUnsignedOrVerifierExceptionCannotWriteReference() {
        when(verifier.verify(scope(), Kind.ACQUIRER, SIGNATURE)).thenReturn(Optional.empty());
        assertThrows(AccessDeniedException.class, () ->
            service().register("verified", merchant, store, terminal,
                transaction, Kind.ACQUIRER, SIGNATURE));
        when(verifier.verify(scope(), Kind.ACQUIRER, SIGNATURE))
            .thenThrow(new IllegalStateException("vendor endpoint unavailable"));
        assertThrows(AccessDeniedException.class, () ->
            service().register("verified", merchant, store, terminal,
                transaction, Kind.ACQUIRER, SIGNATURE));
        verifyNoInteractions(bindings, audit);
    }

    @Test
    void proofForDifferentTerminalCannotBeReplayed() {
        var otherScope = new ReferenceScope(merchant, store, UUID.randomUUID(), transaction, saleKeyId);
        when(verifier.verify(scope(), Kind.TMS, SIGNATURE))
            .thenReturn(Optional.of(verified(ISSUER, PROVIDER_REFERENCE, otherScope,
                Kind.TMS, clock.instant())));
        assertThrows(AccessDeniedException.class, () ->
            service().register("verified", merchant, store, terminal, transaction, Kind.TMS, SIGNATURE));
        verifyNoInteractions(bindings, audit);
    }

    @Test
    void wrongProviderKindCannotBeUsedToBindTmsResult() {
        when(verifier.verify(scope(), Kind.TMS, SIGNATURE))
            .thenReturn(Optional.of(verified(ISSUER, PROVIDER_REFERENCE, scope(),
                Kind.ACQUIRER, clock.instant())));
        assertThrows(AccessDeniedException.class, () ->
            service().register("verified", merchant, store, terminal, transaction, Kind.TMS, SIGNATURE));
        verifyNoInteractions(bindings);
    }

    @Test
    void futureDatedAndMalformedProofsAreRejected() {
        when(verifier.verify(scope(), Kind.ACQUIRER, SIGNATURE))
            .thenReturn(Optional.of(verified(ISSUER, PROVIDER_REFERENCE, scope(),
                Kind.ACQUIRER, clock.instant().plusSeconds(5))));
        assertThrows(AccessDeniedException.class, () ->
            service().register("verified", merchant, store, terminal, transaction,
                Kind.ACQUIRER, SIGNATURE));

        when(verifier.verify(scope(), Kind.ACQUIRER, SIGNATURE))
            .thenReturn(Optional.of(verified("INVALID ISSUER", PROVIDER_REFERENCE, scope(),
                Kind.ACQUIRER, clock.instant())));
        assertThrows(AccessDeniedException.class, () ->
            service().register("verified", merchant, store, terminal, transaction,
                Kind.ACQUIRER, SIGNATURE));

        when(verifier.verify(scope(), Kind.ACQUIRER, SIGNATURE))
            .thenReturn(Optional.of(verified(ISSUER, "contains\ncontrol", scope(),
                Kind.ACQUIRER, clock.instant())));
        assertThrows(AccessDeniedException.class, () ->
            service().register("verified", merchant, store, terminal, transaction,
                Kind.ACQUIRER, SIGNATURE));
        verifyNoInteractions(bindings);
    }

    @Test
    void unactivatedTerminalAndMissingInputsCannotProduceBinding() {
        assertThrows(IllegalArgumentException.class, () ->
            service().register("verified", merchant, store, terminal, transaction,
                Kind.TMS, null));
        when(authorization.requireActiveTerminalForSale("verified", merchant, store, terminal))
            .thenThrow(new AccessDeniedException("no terminal"));
        assertThrows(AccessDeniedException.class, () ->
            service().register("verified", merchant, store, terminal, transaction,
                Kind.TMS, SIGNATURE));
        verifyNoInteractions(verifier, bindings);
    }
}
