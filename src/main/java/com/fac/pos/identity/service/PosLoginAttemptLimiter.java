package com.fac.pos.identity.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Database-atomic, cross-instance staging password admission guard.
 *
 * Counts ALL attempts, successful or otherwise, before consulting password
 * verification. Never accepts untrusted X-Forwarded-For or client tenant IDs.
 * HMAC reduces disclosure of account/IP identifiers in DB snapshots.
 *
 * No reset-on-success: a known password must not bypass spray throttling.
 * Fixed 60-second windows are an extra gate, not ingress WAF protection.
 */
@Service
public class PosLoginAttemptLimiter {
    static final int ACCOUNT_ATTEMPTS_PER_WINDOW = 8;
    static final int SOURCE_ATTEMPTS_PER_WINDOW = 30;

    private static final String UPSERT = """
        INSERT INTO pos_auth_login_attempt_windows
          (scope, subject_hmac, window_started_at, attempts, updated_at)
        SELECT ?, ?, observed_at, 1, observed_at
        FROM (SELECT clock_timestamp() AS observed_at) AS observation
        ON CONFLICT (scope, subject_hmac) DO UPDATE SET
          (attempts, window_started_at, updated_at) = (
            SELECT
              CASE WHEN pos_auth_login_attempt_windows.window_started_at
                   <= observed_at - INTERVAL '60 seconds'
                THEN 1
                ELSE LEAST(pos_auth_login_attempt_windows.attempts + 1, 1000000)
              END,
              CASE WHEN pos_auth_login_attempt_windows.window_started_at
                   <= observed_at - INTERVAL '60 seconds'
                THEN observed_at
                ELSE pos_auth_login_attempt_windows.window_started_at
              END,
              observed_at
            FROM (SELECT clock_timestamp() AS observed_at) AS observation
          )
        RETURNING attempts
        """;
    private static final String CLEANUP = """
        DELETE FROM pos_auth_login_attempt_windows
        WHERE updated_at < clock_timestamp() - INTERVAL '48 hours'
        """;

    private final JdbcTemplate jdbc;
    private final byte[] hmacKey;

    public PosLoginAttemptLimiter(
            JdbcTemplate jdbc,
            @Value("${fac.pos.identity.rate-limit-hmac-key:}") String encodedKey) {
        this.jdbc = jdbc;
        this.hmacKey = decodeKey(encodedKey);
    }

    /**
     * Fail closed if the limiter is not fully configured or the DB is down.
     * Upstream password verifier/session issuer must never run on such failures.
     */
    public void requireAllowed(String email, String socketRemoteAddress) {
        if (hmacKey == null
                || email == null || email.isBlank()
                || socketRemoteAddress == null || socketRemoteAddress.isBlank()
                || socketRemoteAddress.length() > 128) {
            throw unavailable();
        }

        String normalizedEmail = email.strip().toLowerCase(Locale.ROOT);
        int account = increment("EMAIL", fingerprint("EMAIL", normalizedEmail));
        int source = increment("SOURCE", fingerprint("SOURCE", socketRemoteAddress));
        // Both counters are advanced even if one has already exceeded its cap.
        if (account > ACCOUNT_ATTEMPTS_PER_WINDOW
                || source > SOURCE_ATTEMPTS_PER_WINDOW) {
            throw new ResponseStatusException(
                HttpStatus.TOO_MANY_REQUESTS, "Too many sign-in attempts");
        }
    }

    private int increment(String scope, String digest) {
        try {
            Integer count = jdbc.queryForObject(UPSERT, Integer.class, scope, digest);
            if (count == null || count < 1) throw unavailable();
            return count;
        } catch (DataAccessException databaseError) {
            // Do not fall back to local-only counters if the shared DB fails.
            throw unavailable();
        }
    }

    private String fingerprint(String scope, String text) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(hmacKey, "HmacSHA256"));
            return HexFormat.of().formatHex(
                mac.doFinal((scope + ":" + text).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException error) {
            throw unavailable();
        }
    }

    private static byte[] decodeKey(String encoded) {
        if (encoded == null) return null;
        try {
            byte[] decoded = Base64.getDecoder().decode(encoded);
            return decoded.length >= 32 ? decoded : null;
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(
            HttpStatus.SERVICE_UNAVAILABLE, "POS login admission is unavailable");
    }

    /** Prune stale, pseudonymous rows in staging, not active windows. */
    @Scheduled(initialDelay = 3600000, fixedDelay = 3600000)
    public void pruneStaleWindows() {
        jdbc.update(CLEANUP);
    }
}
