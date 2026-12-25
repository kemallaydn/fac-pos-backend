package com.fac.pos.terminal.service;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.terminal.entity.TerminalStatus;
import com.fac.pos.terminal.entity.TrustedTerminalDeviceKey;
import com.fac.pos.terminal.port.DeviceAttestationAuthority;
import com.fac.pos.terminal.repository.TerminalRepository;
import com.fac.pos.terminal.repository.TrustedTerminalDeviceKeyRepository;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Internal-only admission/revocation, without HTTP or device-submitted trust roots.
 * Admission is impossible with default DisabledDeviceAttestationAuthority.
 * Only a separately verified manufacturer/operator trust authority may approve a key.
 */
@Service
public class TerminalDeviceKeyService {
    private static final int MAX_EVIDENCE_BYTES = 4096;
    private final PosAuthorizationService authorization;
    private final TerminalRepository terminals;
    private final TrustedTerminalDeviceKeyRepository keys;
    private final DeviceAttestationAuthority attestation;
    private final PosAuditService audit;
    private final Clock clock;

    public TerminalDeviceKeyService(PosAuthorizationService authorization, TerminalRepository terminals,
            TrustedTerminalDeviceKeyRepository keys, DeviceAttestationAuthority attestation,
            PosAuditService audit) {
        this.authorization = authorization;
        this.terminals = terminals;
        this.keys = keys;
        this.attestation = attestation;
        this.audit = audit;
        this.clock = Clock.systemUTC();
    }

    /**
     * Approved manufacturer evidence must be checked by the trust authority.
     * Actor can never provide a public key directly as a trust decision.
     */
    @Transactional
    public UUID admit(String verifiedOperatorIdentityId, UUID merchantId, UUID storeId,
                      UUID terminalId, String signedAttestationBase64Url) {
        var actorId = requireOwner(verifiedOperatorIdentityId, merchantId, storeId);
        lockPending(merchantId, storeId, terminalId);
        if (keys.findByMerchantIdAndStoreIdAndTerminalIdAndRevokedAtIsNull(
                merchantId, storeId, terminalId).isPresent()) {
            throw denied();
        }
        byte[] evidence = decodeEvidence(signedAttestationBase64Url);
        var approved = attestation.verify(merchantId, storeId, terminalId, evidence)
            .orElseThrow(TerminalDeviceKeyService::denied);
        Instant now = clock.instant();
        if (approved.issuedAt() == null || approved.expiresAt() == null
                || approved.issuedAt().isAfter(now)
                || !approved.expiresAt().isAfter(now)
                || !approved.expiresAt().isAfter(approved.issuedAt())) {
            throw denied();
        }

        String issuer = approved.verifiedIssuer();
        if (issuer == null || !issuer.matches("[A-Za-z0-9._:-]{1,100}")) throw denied();

        String canonical = approved.publicKeySpkiBase64();
        byte[] encodedKey = decodeEd25519Key(canonical);
        UUID id = UUID.randomUUID();
        String fingerprint = sha256(encodedKey);
        String evidenceDigest = sha256(evidence);
        var saved = keys.saveAndFlush(new TrustedTerminalDeviceKey(
            id, merchantId, storeId, terminalId, canonical,
            fingerprint, issuer, evidenceDigest,
            actorId, approved.issuedAt(), approved.expiresAt(), now));
        if (!exactActiveKey(saved, merchantId, storeId, terminalId) || !id.equals(saved.getId())
                || !actorId.equals(saved.getApprovedByUserId()) || !canonical.equals(saved.getPublicKeySpkiBase64())
                || !fingerprint.equals(saved.getKeyFingerprintSha256()) || !issuer.equals(saved.getAttestationIssuer())
                || !evidenceDigest.equals(saved.getAttestationEvidenceSha256())
                || !approved.issuedAt().equals(saved.getAttestedAt()) || !approved.expiresAt().equals(saved.getExpiresAt())
                || !now.equals(saved.getCreatedAt())) throw denied();
        audit.record(merchantId, storeId, terminalId, actorId,
            "DEVICE_KEY_ADMITTED", terminalId, null);
        return id;
    }

    /** Revocation is terminal-scoped and permanent for the specific key. */
    @Transactional
    public boolean revoke(String verifiedOperatorIdentityId, UUID merchantId,
                          UUID storeId, UUID terminalId) {
        UUID actorId = requireOwner(verifiedOperatorIdentityId, merchantId, storeId);
        lockScoped(merchantId, storeId, terminalId);
        var active = keys.findByMerchantIdAndStoreIdAndTerminalIdAndRevokedAtIsNull(
            merchantId, storeId, terminalId);
        if (active.isEmpty()) return false;
        var key = active.orElseThrow();
        if (!exactActiveKey(key, merchantId, storeId, terminalId)) throw denied();
        key.revoke(clock.instant());
        audit.record(merchantId, storeId, terminalId, actorId,
            "DEVICE_KEY_REVOKED", terminalId, null);
        return true;
    }

    private UUID requireOwner(String identity, UUID merchant, UUID store) {
        var actor = authorization.requireStorePermission(
            identity, merchant, store, PosPermission.MANAGE_TERMINALS);
        if (actor == null || actor.userId() == null || actor.role() != MerchantRole.OWNER
                || merchant == null || store == null || !merchant.equals(actor.merchantId())
                || !store.equals(actor.storeId())) throw denied();
        return actor.userId();
    }

    private void lockPending(UUID merchantId, UUID storeId, UUID terminalId) {
        if (lockScoped(merchantId, storeId, terminalId) != TerminalStatus.PENDING) throw denied();
    }

    private TerminalStatus lockScoped(UUID merchantId, UUID storeId, UUID terminalId) {
        if (terminalId == null || merchantId == null || storeId == null) throw denied();
        var terminal = terminals.lockByIdAndMerchantIdAndStoreId(terminalId, merchantId, storeId)
            .orElseThrow(TerminalDeviceKeyService::denied);
        if (!terminalId.equals(terminal.getId()) || !merchantId.equals(terminal.getMerchantId())
                || !storeId.equals(terminal.getStoreId())) throw denied();
        return terminal.getStatus();
    }

    private static boolean exactActiveKey(TrustedTerminalDeviceKey key, UUID merchant, UUID store, UUID terminal) {
        return key != null && key.getId() != null && merchant.equals(key.getMerchantId())
            && store.equals(key.getStoreId()) && terminal.equals(key.getTerminalId()) && key.getRevokedAt() == null;
    }

    private static byte[] decodeEvidence(String base64Url) {
        if (base64Url == null || base64Url.length() < 22 || base64Url.length() > 5462
                || !base64Url.matches("[A-Za-z0-9_-]+")) throw denied();
        try {
            byte[] bytes = Base64.getUrlDecoder().decode(base64Url);
            if (bytes.length < 16 || bytes.length > MAX_EVIDENCE_BYTES
                    || !Base64.getUrlEncoder().withoutPadding().encodeToString(bytes).equals(base64Url)) {
                throw denied();
            }
            return bytes;
        } catch (IllegalArgumentException ex) {
            throw denied();
        }
    }

    private static byte[] decodeEd25519Key(String canonical) {
        if (canonical == null || canonical.length() > 256) throw denied();
        try {
            byte[] der = Base64.getDecoder().decode(canonical);
            if (!Base64.getEncoder().encodeToString(der).equals(canonical)) throw denied();
            PublicKey decoded = KeyFactory.getInstance("Ed25519")
                .generatePublic(new X509EncodedKeySpec(der));
            if (!("EdDSA".equalsIgnoreCase(decoded.getAlgorithm())
                    || "Ed25519".equalsIgnoreCase(decoded.getAlgorithm()))) throw denied();
            return der;
        } catch (IllegalArgumentException | GeneralSecurityException ex) {
            throw denied();
        }
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("POS device trust denied");
    }
}
