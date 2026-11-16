package com.fac.pos.synchronization.service;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.sales.repository.SaleIdempotencyKeyRepository;
import com.fac.pos.synchronization.entity.SaleProviderReferenceBinding;
import com.fac.pos.synchronization.port.ProviderReferenceAttestation;
import com.fac.pos.synchronization.port.ProviderReferenceAttestation.Kind;
import com.fac.pos.synchronization.port.ProviderReferenceAttestation.ReferenceScope;
import com.fac.pos.synchronization.repository.SaleProviderReferenceBindingRepository;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Internal-only correlation anchor. This is NOT a provider result and cannot
 * be used to initiate another payment or to close a reconciliation case.
 * Attestation is a bounded, LOCAL cryptographic verification of provider-signed
 * evidence; it must never perform remote I/O while this transaction is open.
 */
@Service
public class SaleProviderReferenceBindingService {
    private static final int MAX_EVIDENCE_CHARS = 16384;
    private static final int MAX_REFERENCE_BYTES = 512;
    private final PosAuthorizationService authorization;
    private final SaleIdempotencyKeyRepository saleKeys;
    private final SaleProviderReferenceBindingRepository bindings;
    private final ProviderReferenceAttestation attestation;
    private final PosAuditService audit;
    private final ProviderReferenceVault vault;
    private final boolean enabled;
    private final byte[] hmacKey;
    private final Clock clock;

    @Autowired
    public SaleProviderReferenceBindingService(
            PosAuthorizationService authorization,
            SaleIdempotencyKeyRepository saleKeys,
            SaleProviderReferenceBindingRepository bindings,
            ProviderReferenceAttestation attestation, PosAuditService audit,
            ProviderReferenceVault vault,
            @Value("${fac.pos.sales.provider-reference-binding-enabled:false}") boolean enabled,
            @Value("${fac.pos.sales.provider-reference-hmac-key:}") String hmacKeyBase64) {
        this(authorization, saleKeys, bindings, attestation, audit, vault, enabled,
            hmacKeyBase64, Clock.systemUTC());
    }

    SaleProviderReferenceBindingService(PosAuthorizationService authorization,
            SaleIdempotencyKeyRepository saleKeys,
            SaleProviderReferenceBindingRepository bindings,
            ProviderReferenceAttestation attestation, PosAuditService audit,
            ProviderReferenceVault vault, boolean enabled,
            String hmacKeyBase64, Clock clock) {
        this.authorization = Objects.requireNonNull(authorization);
        this.saleKeys = Objects.requireNonNull(saleKeys);
        this.bindings = Objects.requireNonNull(bindings);
        this.attestation = Objects.requireNonNull(attestation);
        this.audit = Objects.requireNonNull(audit);
        this.vault = Objects.requireNonNull(vault);
        this.enabled = enabled;
        this.clock = Objects.requireNonNull(clock);
        this.hmacKey = decodeKey(hmacKeyBase64);
    }

    /**
     * Raw provider reference lives ONLY in the locally verified evidence
     * returned by the authority and is reduced to a keyed digest immediately.
     * No public controller exists. The server authenticates identity and
     * authorizes the terminal independently of any proof text supplied here.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Binding register(String verifiedIdentityId, UUID merchantId,
            UUID storeId, UUID terminalId, UUID clientTransactionId,
            Kind kind, String opaqueEvidence) {
        if (!enabled || hmacKey.length < 32) throw denied();
        if (merchantId == null || storeId == null || terminalId == null
                || clientTransactionId == null || kind == null
                || opaqueEvidence == null || opaqueEvidence.isBlank()
                || opaqueEvidence.length() > MAX_EVIDENCE_CHARS) {
            throw new IllegalArgumentException("Invalid provider evidence request");
        }

        var actor = authorization.requireActiveTerminalForSale(
            verifiedIdentityId, merchantId, storeId, terminalId);
        var sale = saleKeys.findByMerchantIdAndClientTransactionId(merchantId, clientTransactionId)
            .orElseThrow(SaleProviderReferenceBindingService::denied);
        if (!storeId.equals(sale.getStoreId())
                || !terminalId.equals(sale.getTerminalId())) throw denied();

        ReferenceScope expected = new ReferenceScope(merchantId, storeId,
            terminalId, clientTransactionId, sale.getId());
        ProviderReferenceAttestation.VerifiedReference proof;
        try {
            var verification = attestation.verify(expected, kind, opaqueEvidence);
            proof = verification == null ? null : verification.orElse(null);
        } catch (RuntimeException untrustedProviderError) {
            throw denied();
        }
        if (proof == null || !expected.equals(proof.scope()) || kind != proof.kind()
                || proof.issuer() == null
                || !proof.issuer().matches("[A-Za-z0-9._:-]{1,100}")
                || proof.evidenceSha256() == null
                || !proof.evidenceSha256().matches("[0-9a-f]{64}")
                || proof.verifiedAt() == null
                || proof.verifiedAt().isAfter(clock.instant())
                || proof.reference() == null || proof.reference().isBlank()
                || !proof.reference().equals(proof.reference().strip())
                || proof.reference().chars().anyMatch(Character::isISOControl)
                || proof.reference().getBytes(StandardCharsets.UTF_8).length > MAX_REFERENCE_BYTES) {
            throw denied();
        }

        // The merchant scope + framed issuer/reference prevents ambiguous
        // concatenations. HMAC avoids easy offline reversal of sequential IDs.
        String anchor = fingerprint(merchantId, proof.issuer(), proof.reference());
        Instant now = clock.instant();
        int inserted = bindings.insertIfAbsent(UUID.randomUUID(), merchantId, storeId,
            terminalId, sale.getId(), kind.name(), proof.issuer(), anchor,
            proof.evidenceSha256(), proof.verifiedAt(), actor.userId(), now);
        if (inserted != 0 && inserted != 1) {
            throw new IllegalStateException("Provider reference binding could not be persisted");
        }
        var stored = bindings.findByMerchantIdAndSaleKeyIdAndProviderKind(
            merchantId, sale.getId(), kind)
            .orElseThrow(() -> new IllegalStateException("Provider reference binding not found"));
        if (!merchantId.equals(stored.getMerchantId())
                || !storeId.equals(stored.getStoreId())
                || !terminalId.equals(stored.getTerminalId())
                || !sale.getId().equals(stored.getSaleKeyId())
                || kind != stored.getProviderKind()
                || !proof.issuer().equals(stored.getProviderIssuer())
                || !anchor.equals(stored.getReferenceHmacSha256())
                || !proof.evidenceSha256().equals(stored.getEvidenceSha256())) {
            throw new ProviderReferenceConflictException();
        }
        // Vault + binding + immutable audits MUST be in the same transaction.
        // When escrow is enabled, even an existing HMAC-only anchor can be
        // upgraded ONLY after fresh provider verification of the same reference.
        boolean vaulted = vault.storeIfEnabled(stored, proof.reference(), actor.userId());
        if (inserted == 1) {
            audit.record(merchantId, storeId, terminalId, actor.userId(),
                "PROVIDER_REFERENCE_ATTESTED", stored.getId(), null);
        }
        if (vaulted) {
            audit.record(merchantId, storeId, terminalId, actor.userId(),
                "PROVIDER_REFERENCE_VAULTED", stored.getId(), null);
        }
        return new Binding(stored.getId(), sale.getId(), kind, proof.issuer(), inserted == 0);
    }

    private String fingerprint(UUID merchantId, String issuer, String reference) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(hmacKey, "HmacSHA256"));
            feed(mac, merchantId.toString());
            feed(mac, issuer);
            feed(mac, reference);
            return HexFormat.of().formatHex(mac.doFinal());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Provider reference HMAC unavailable");
        }
    }

    private static void feed(Mac mac, String value) {
        byte[] data = value.getBytes(StandardCharsets.UTF_8);
        mac.update(ByteBuffer.allocate(4).putInt(data.length).array());
        mac.update(data);
    }

    private static byte[] decodeKey(String encoded) {
        if (encoded == null || encoded.isBlank()) return new byte[0];
        try {
            byte[] result = Base64.getDecoder().decode(encoded);
            if (result.length < 32) {
                Arrays.fill(result, (byte) 0);
                return new byte[0];
            }
            return result;
        } catch (IllegalArgumentException malformed) {
            return new byte[0];
        }
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("Provider reference binding denied");
    }

    public record Binding(UUID bindingId, UUID saleReservationId, Kind providerKind,
                          String verifiedIssuer, boolean duplicate) {}
}
