package com.fac.pos.terminal.adapter;

import com.fac.pos.terminal.entity.TerminalStatus;
import com.fac.pos.terminal.port.TrustedTerminalKeyResolver;
import com.fac.pos.terminal.repository.TerminalRepository;
import com.fac.pos.terminal.repository.TrustedTerminalDeviceKeyRepository;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.GeneralSecurityException;
import java.security.spec.X509EncodedKeySpec;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Activated by explicit config only. Reads keys which were admitted by the
 * independently verified attestation boundary; never device-submitted keys.
 * A terminal REVOKED/SUSPENDED or a revoked/expired key is never trusted.
 */
@Component
@ConditionalOnProperty(prefix = "fac.pos.terminal.device-trust",
    name = {"registry-enabled", "authority-enabled"}, havingValue = "true")
public class DatabaseTrustedTerminalKeyResolver implements TrustedTerminalKeyResolver {
    private final TrustedTerminalDeviceKeyRepository keys;
    private final TerminalRepository terminals;
    private final Clock clock;

    public DatabaseTrustedTerminalKeyResolver(TrustedTerminalDeviceKeyRepository keys,
                                               TerminalRepository terminals) {
        this.keys = keys;
        this.terminals = terminals;
        this.clock = Clock.systemUTC();
    }

    @Override
    public Optional<PublicKey> resolve(UUID merchantId, UUID storeId, UUID terminalId) {
        if (merchantId == null || storeId == null || terminalId == null) return Optional.empty();
        if (terminals.findByIdAndMerchantIdAndStoreIdAndStatus(
            terminalId, merchantId, storeId, TerminalStatus.PENDING).isEmpty()) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        return keys.findByMerchantIdAndStoreIdAndTerminalIdAndRevokedAtIsNull(
                merchantId, storeId, terminalId)
            .filter(record -> !now.isBefore(record.getAttestedAt())
                && now.isBefore(record.getExpiresAt()))
            .flatMap(record -> decode(record.getPublicKeySpkiBase64()));
    }

    private static Optional<PublicKey> decode(String base64) {
        try {
            byte[] der = Base64.getDecoder().decode(base64);
            PublicKey key = KeyFactory.getInstance("Ed25519")
                .generatePublic(new X509EncodedKeySpec(der));
            if (!("EdDSA".equalsIgnoreCase(key.getAlgorithm())
                    || "Ed25519".equalsIgnoreCase(key.getAlgorithm()))) return Optional.empty();
            return Optional.of(key);
        } catch (IllegalArgumentException | GeneralSecurityException exception) {
            return Optional.empty();
        }
    }
}
