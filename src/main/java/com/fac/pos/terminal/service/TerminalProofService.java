package com.fac.pos.terminal.service;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.terminal.entity.TerminalEnrollmentChallenge;
import com.fac.pos.terminal.entity.TerminalStatus;
import com.fac.pos.terminal.port.TrustedTerminalKeyResolver;
import com.fac.pos.terminal.repository.TerminalEnrollmentChallengeRepository;
import com.fac.pos.terminal.repository.TerminalRepository;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Internal-only one-time Ed25519 proof-of-possession flow.
 * NO HTTP endpoint, NO terminal activation and NO self-service key registration.
 * Production resolver denies every key until an external trust anchor is reviewed.
 */
@Service
public class TerminalProofService {
    private static final Duration TTL = Duration.ofMinutes(2);
    private final PosAuthorizationService authorization;
    private final TerminalRepository terminals;
    private final TerminalEnrollmentChallengeRepository challenges;
    private final TrustedTerminalKeyResolver trustedKeys;
    private final PosAuditService audit;
    private final Clock clock;
    private final SecureRandom random;

    @Autowired
    public TerminalProofService(PosAuthorizationService authorization,
            TerminalRepository terminals, TerminalEnrollmentChallengeRepository challenges,
            TrustedTerminalKeyResolver trustedKeys, PosAuditService audit) {
        this(authorization, terminals, challenges, trustedKeys, audit,
            Clock.systemUTC(), new SecureRandom());
    }

    // Test constructor; Spring uses the public @Autowired constructor above.
    TerminalProofService(PosAuthorizationService authorization,
            TerminalRepository terminals, TerminalEnrollmentChallengeRepository challenges,
            TrustedTerminalKeyResolver trustedKeys, PosAuditService audit,
            Clock clock, SecureRandom random) {
        this.authorization = authorization;
        this.terminals = terminals;
        this.challenges = challenges;
        this.trustedKeys = trustedKeys;
        this.audit = audit;
        this.clock = clock;
        this.random = random;
    }

    @Transactional
    public IssuedChallenge issue(String verifiedActorIdentityId, UUID merchantId,
            UUID storeId, UUID terminalId) {
        var actor = authorization.requireStorePermission(
            verifiedActorIdentityId, merchantId, storeId, PosPermission.MANAGE_TERMINALS);
        if (actor == null || actor.userId() == null || merchantId == null || storeId == null
                || !merchantId.equals(actor.merchantId()) || !storeId.equals(actor.storeId())) throw denied();
        requirePendingTerminal(merchantId, storeId, terminalId);

        byte[] randomBytes = new byte[32];
        random.nextBytes(randomBytes);
        String nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
        // TIMESTAMPTZ is microsecond precision. Never let database rounding
        // cross the epoch-millisecond boundary signed by V1 device proof.
        Instant issuedAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
        Instant expiresAt = issuedAt.plus(TTL);
        UUID challengeId = UUID.randomUUID();
        challenges.saveAndFlush(new TerminalEnrollmentChallenge(challengeId, merchantId,
            storeId, terminalId, actor.userId(), Ed25519TerminalProof.sha256(nonce),
            issuedAt, expiresAt));
        audit.record(merchantId, storeId, terminalId, actor.userId(),
            "DEVICE_PROOF_ISSUED", terminalId, null);
        return new IssuedChallenge(challengeId, nonce, expiresAt);
    }

    /**
     * Verifies proof against ONLY an externally trusted public key.
     * This proves possession, not hardware origin; terminal stays PENDING.
     */
    @Transactional
    public VerifiedProof verify(UUID merchantId, UUID storeId, UUID terminalId,
            UUID challengeId, String nonce, String signatureBase64Url) {
        if (merchantId == null || storeId == null || terminalId == null || challengeId == null) {
            throw denied();
        }
        // Lock order MUST match activation: terminal first, challenge second.
        // This avoids a terminal/challenge deadlock under concurrent proofs
        // and activation calls.
        requirePendingTerminal(merchantId, storeId, terminalId);
        TerminalEnrollmentChallenge challenge = challenges.lockScoped(
            challengeId, merchantId, storeId, terminalId).orElseThrow(TerminalProofService::denied);
        Instant now = clock.instant();
        if (!challengeId.equals(challenge.getId()) || !merchantId.equals(challenge.getMerchantId())
                || !storeId.equals(challenge.getStoreId()) || !terminalId.equals(challenge.getTerminalId())
                || challenge.getIssuedAt() == null || challenge.getExpiresAt() == null
                || challenge.getNonceSha256() == null || !challenge.getNonceSha256().matches("[0-9a-f]{64}")
                || challenge.getConsumedAt() != null || now.isBefore(challenge.getIssuedAt())
                || !now.isBefore(challenge.getExpiresAt())) {
            throw denied();
        }

        final String digest;
        try {
            digest = Ed25519TerminalProof.sha256(nonce);
        } catch (IllegalArgumentException ex) {
            throw denied();
        }
        byte[] actual = HexFormat.of().parseHex(digest);
        byte[] expected = HexFormat.of().parseHex(challenge.getNonceSha256());
        if (!MessageDigest.isEqual(actual, expected)) throw denied();

        var trusted = trustedKeys.resolve(merchantId, storeId, terminalId)
            .orElseThrow(TerminalProofService::denied);
        byte[] payload = Ed25519TerminalProof.payload(
            merchantId, storeId, terminalId, challengeId, nonce, challenge.getExpiresAt());
        if (!Ed25519TerminalProof.verify(trusted, payload, signatureBase64Url)) throw denied();

        // Bind challenge to the exact public key that successfully verified
        // the proof, preventing activation after an intervening key rotation.
        byte[] encoded = trusted.getEncoded();
        if (encoded == null) throw denied();
        Instant consumedAt = now.truncatedTo(ChronoUnit.MICROS);
        challenge.consume(consumedAt, sha256(encoded));
        audit.record(merchantId, storeId, terminalId, null,
            "DEVICE_PROOF_VERIFIED", terminalId, null);
        return new VerifiedProof(terminalId, challengeId, consumedAt);
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 not available", ex);
        }
    }

    private void requirePendingTerminal(UUID merchantId, UUID storeId, UUID terminalId) {
        if (terminalId == null || merchantId == null || storeId == null) throw denied();
        var terminal = terminals.lockByIdAndMerchantIdAndStoreId(
            terminalId, merchantId, storeId).orElseThrow(TerminalProofService::denied);
        if (!terminalId.equals(terminal.getId()) || !merchantId.equals(terminal.getMerchantId())
                || !storeId.equals(terminal.getStoreId()) || terminal.getStatus() != TerminalStatus.PENDING) {
            throw denied();
        }
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("POS device proof denied");
    }

    public record IssuedChallenge(UUID id, String nonceBase64Url, Instant expiresAt) {}
    public record VerifiedProof(UUID terminalId, UUID challengeId, Instant verifiedAt) {}
}
