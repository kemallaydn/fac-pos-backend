package com.fac.pos.terminal.service;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.terminal.entity.Terminal;
import com.fac.pos.terminal.entity.TerminalActivationRecord;
import com.fac.pos.terminal.entity.TerminalEnrollmentChallenge;
import com.fac.pos.terminal.entity.TerminalStatus;
import com.fac.pos.terminal.entity.TrustedTerminalDeviceKey;
import com.fac.pos.terminal.port.ProviderCredentialAuthority;
import com.fac.pos.terminal.port.TrustedTerminalKeyResolver;
import com.fac.pos.terminal.repository.TerminalActivationRepository;
import com.fac.pos.terminal.repository.TerminalEnrollmentChallengeRepository;
import com.fac.pos.terminal.repository.TerminalRepository;
import com.fac.pos.terminal.repository.TrustedTerminalDeviceKeyRepository;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Internal-only activation orchestrator. Default is disabled and the only
 * provider authority implementation denies every receipt. NO public route.
 */
@Service
public class TerminalActivationService {
    private static final Duration MAX_PROOF_AGE = Duration.ofMinutes(5);
    private static final int MAX_RECEIPT_BYTES = 4096;
    private final PosAuthorizationService authorization;
    private final TerminalRepository terminals;
    private final TerminalEnrollmentChallengeRepository challenges;
    private final TrustedTerminalDeviceKeyRepository keys;
    private final TerminalActivationRepository activations;
    private final TrustedTerminalKeyResolver keyResolver;
    private final ProviderCredentialAuthority provider;
    private final PosAuditService audit;
    private final boolean enabled;
    private final Clock clock;

    @Autowired
    public TerminalActivationService(PosAuthorizationService authorization,
            TerminalRepository terminals, TerminalEnrollmentChallengeRepository challenges,
            TrustedTerminalDeviceKeyRepository keys, TerminalActivationRepository activations,
            TrustedTerminalKeyResolver keyResolver, ProviderCredentialAuthority provider,
            PosAuditService audit,
            @Value("${fac.pos.terminal.activation-enabled:false}") boolean enabled) {
        this(authorization, terminals, challenges, keys, activations,
            keyResolver, provider, audit, enabled, Clock.systemUTC());
    }

    TerminalActivationService(PosAuthorizationService authorization,
            TerminalRepository terminals, TerminalEnrollmentChallengeRepository challenges,
            TrustedTerminalDeviceKeyRepository keys, TerminalActivationRepository activations,
            TrustedTerminalKeyResolver keyResolver, ProviderCredentialAuthority provider,
            PosAuditService audit, boolean enabled, Clock clock) {
        this.authorization = authorization;
        this.terminals = terminals;
        this.challenges = challenges;
        this.keys = keys;
        this.activations = activations;
        this.keyResolver = keyResolver;
        this.provider = provider;
        this.audit = audit;
        this.enabled = enabled;
        this.clock = clock;
    }

    /**
     * This internal operation is DENIED on all default deployments. The provider
     * authority must independently authenticate and bind its issuance receipt.
     */
    @Transactional
    public UUID activate(String verifiedOperatorIdentityId, UUID merchantId, UUID storeId,
            UUID terminalId, UUID challengeId, String signedProviderReceiptBase64Url) {
        if (!enabled || merchantId == null || storeId == null || terminalId == null
                || challengeId == null) throw denied();

        var actor = authorization.requireStorePermission(
            verifiedOperatorIdentityId, merchantId, storeId, PosPermission.MANAGE_TERMINALS);
        if (actor == null || actor.role() != MerchantRole.OWNER || actor.userId() == null
                || !merchantId.equals(actor.merchantId()) || !storeId.equals(actor.storeId())) throw denied();

        Terminal terminal = terminals.lockByIdAndMerchantIdAndStoreId(
            terminalId, merchantId, storeId).orElseThrow(TerminalActivationService::denied);
        if (!terminalId.equals(terminal.getId()) || !merchantId.equals(terminal.getMerchantId())
                || !storeId.equals(terminal.getStoreId()) || terminal.getStatus() != TerminalStatus.PENDING
                || activations.findByMerchantIdAndStoreIdAndTerminalId(
                    merchantId, storeId, terminalId).isPresent()) throw denied();

        Instant now = clock.instant();
        TerminalEnrollmentChallenge challenge = challenges.lockScoped(
            challengeId, merchantId, storeId, terminalId)
            .orElseThrow(TerminalActivationService::denied);
        if (!challengeId.equals(challenge.getId()) || !merchantId.equals(challenge.getMerchantId())
                || !storeId.equals(challenge.getStoreId()) || !terminalId.equals(challenge.getTerminalId())
                || challenge.getIssuedAt() == null || challenge.getExpiresAt() == null
                || challenge.getConsumedAt() == null || challenge.getConsumedAt().isBefore(challenge.getIssuedAt())
                || challenge.getVerifiedKeyFingerprintSha256() == null
                || now.isBefore(challenge.getConsumedAt())
                || !now.isBefore(challenge.getConsumedAt().plus(MAX_PROOF_AGE))
                || !challenge.getConsumedAt().isBefore(challenge.getExpiresAt())) throw denied();

        TrustedTerminalDeviceKey storedKey = keys
            .findByMerchantIdAndStoreIdAndTerminalIdAndRevokedAtIsNull(
                merchantId, storeId, terminalId).orElseThrow(TerminalActivationService::denied);
        if (storedKey.getId() == null || !merchantId.equals(storedKey.getMerchantId())
                || !storeId.equals(storedKey.getStoreId()) || !terminalId.equals(storedKey.getTerminalId())
                || storedKey.getRevokedAt() != null || storedKey.getAttestedAt() == null
                || storedKey.getExpiresAt() == null || now.isBefore(storedKey.getAttestedAt())
                || !now.isBefore(storedKey.getExpiresAt())
                || !constantTimeEqual(challenge.getVerifiedKeyFingerprintSha256(),
                    storedKey.getKeyFingerprintSha256())) throw denied();

        var trusted = keyResolver.resolve(merchantId, storeId, terminalId)
            .orElseThrow(TerminalActivationService::denied);
        byte[] trustedEncoded = trusted.getEncoded();
        if (trustedEncoded == null || !constantTimeEqual(
                sha256(trustedEncoded), storedKey.getKeyFingerprintSha256())) throw denied();

        byte[] signedReceipt = decodeReceipt(signedProviderReceiptBase64Url);
        var verified = provider.verifyProvisioning(merchantId, storeId, terminalId,
                storedKey.getKeyFingerprintSha256(), signedReceipt)
            .orElseThrow(TerminalActivationService::denied);
        if (verified.verifiedIssuer() == null
                || !verified.verifiedIssuer().matches("[A-Za-z0-9._:-]{1,100}")
                || verified.credentialExpiresAt() == null
                || !verified.credentialExpiresAt().isAfter(now)
                || verified.credentialExpiresAt().isAfter(storedKey.getExpiresAt())) throw denied();

        UUID recordId = UUID.randomUUID();
        activations.saveAndFlush(new TerminalActivationRecord(
            recordId, merchantId, storeId, terminalId, challengeId, storedKey.getId(),
            actor.userId(), verified.verifiedIssuer(), sha256(signedReceipt),
            verified.credentialExpiresAt(), now));
        terminal.activateAfterVerifiedEnrollment(now);
        audit.record(merchantId, storeId, terminalId, actor.userId(),
            "TERMINAL_ACTIVATED", terminalId, null);
        return recordId;
    }

    private static byte[] decodeReceipt(String value) {
        if (value == null || value.length() < 22 || value.length() > 5462
                || !value.matches("[A-Za-z0-9_-]+")) throw denied();
        try {
            byte[] data = Base64.getUrlDecoder().decode(value);
            if (data.length < 16 || data.length > MAX_RECEIPT_BYTES
                    || !Base64.getUrlEncoder().withoutPadding().encodeToString(data).equals(value)) {
                throw denied();
            }
            return data;
        } catch (IllegalArgumentException ex) {
            throw denied();
        }
    }

    private static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static boolean constantTimeEqual(String left, String right) {
        if (right == null || !right.matches("[0-9a-f]{64}")) return false;
        return MessageDigest.isEqual(HexFormat.of().parseHex(left),
            HexFormat.of().parseHex(right));
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("POS terminal activation denied");
    }
}
