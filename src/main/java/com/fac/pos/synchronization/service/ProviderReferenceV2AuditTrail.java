package com.fac.pos.synchronization.service;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Independent, append-only, small non-sensitive access events. REQUIRES_NEW
 * commits STARTED and failures even if the read-only page query rolls back.
 * The actor/cursor are always keyed digests (not ordinary SHA-256).
 */
@Service
public class ProviderReferenceV2AuditTrail {
    private static final String ACTOR_DOMAIN = "fac-pos-v2-global-audit-actor-v1";
    private static final String CURSOR_DOMAIN = "fac-pos-v2-global-audit-cursor-v1";
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final byte[] secret;

    @Autowired
    public ProviderReferenceV2AuditTrail(JdbcTemplate jdbc,
            @Value("${fac.pos.sales.provider-v2-integrity-audit-hmac-key:}") String encoded) {
        this(jdbc, encoded, Clock.systemUTC());
    }

    ProviderReferenceV2AuditTrail(JdbcTemplate jdbc, String encoded, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.clock = Objects.requireNonNull(clock);
        byte[] bytes = null;
        byte[] resolved = new byte[0];
        try {
            bytes = encoded == null || encoded.isBlank()
                ? new byte[0] : Base64.getDecoder().decode(encoded);
            if (bytes.length >= 32) resolved = bytes.clone();
        } catch (IllegalArgumentException invalidSecret) {
            // Malformed server secret must fail closed, never fall back to
            // an unkeyed hash or emit the supplied secret in error messages.
        } finally {
            if (bytes != null) Arrays.fill(bytes, (byte) 0);
        }
        this.secret = resolved;
    }

    public boolean available() {
        return secret.length >= 32;
    }

    public enum Outcome { DENIED, STARTED, SUCCEEDED, FAILED }

    /**
     * Only called from the authenticated, feature-gated global auditor
     * service. The DENIED actor identifier is an unverified claimed identity;
     * this is represented explicitly by identity_verified=false.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(UUID scanId, String identity, UUID afterBindingId,
            Outcome outcome, int pageSize, int examined) {
        if (!available()) throw new IllegalStateException("Global audit trail secret unavailable");
        if (scanId == null || identity == null || identity.isBlank()
                || identity.length() > 256 || outcome == null
                || pageSize < 1 || pageSize > 100 || examined < 0
                || examined > pageSize) {
            throw new IllegalArgumentException("Invalid global audit trail event");
        }
        if (outcome == Outcome.DENIED && examined != 0) {
            throw new IllegalArgumentException("Denied audit cannot examine rows");
        }
        jdbc.update("""
            INSERT INTO pos_provider_v2_integrity_audit_events
              (id, scan_id, actor_hmac_sha256, identity_verified, cursor_hmac_sha256,
               outcome, page_size, examined, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """, UUID.randomUUID(), scanId, fingerprint(ACTOR_DOMAIN, identity),
            outcome != Outcome.DENIED,
            afterBindingId == null ? null : fingerprint(CURSOR_DOMAIN, afterBindingId.toString()),
            outcome.name(), pageSize, examined, java.sql.Timestamp.from(clock.instant()));
    }

    private String fingerprint(String domain, String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            feed(mac, domain);
            feed(mac, value);
            return HexFormat.of().formatHex(mac.doFinal());
        } catch (GeneralSecurityException impossible) {
            throw new IllegalStateException("Global audit HMAC unavailable");
        }
    }

    private static void feed(Mac mac, String text) {
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        mac.update(ByteBuffer.allocate(4).putInt(data.length).array());
        mac.update(data);
    }
}
