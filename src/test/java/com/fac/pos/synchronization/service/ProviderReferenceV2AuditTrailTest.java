package com.fac.pos.synchronization.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class ProviderReferenceV2AuditTrailTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-16T11:00:00Z"), ZoneOffset.UTC);
    private static final String KEY = Base64.getEncoder().encodeToString(
        "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));

    @Test
    void missingShortAndMalformedSecretsFailClosed() {
        assertFalse(new ProviderReferenceV2AuditTrail(jdbc, "", clock).available());
        assertFalse(new ProviderReferenceV2AuditTrail(jdbc, "%not-base64%", clock).available());
        assertFalse(new ProviderReferenceV2AuditTrail(jdbc,
            Base64.getEncoder().encodeToString("short-key".getBytes(StandardCharsets.UTF_8)),
            clock).available());
        assertThrows(IllegalStateException.class, () ->
            new ProviderReferenceV2AuditTrail(jdbc, "", clock)
                .record(UUID.randomUUID(), "identity", null,
                    ProviderReferenceV2AuditTrail.Outcome.STARTED, 10, 0));
        verifyNoInteractions(jdbc);
    }

    @Test
    void invalidInputNeverWritesAuditEvent() {
        var trail = new ProviderReferenceV2AuditTrail(jdbc, KEY, clock);
        assertTrue(trail.available());
        assertThrows(IllegalArgumentException.class,
            () -> trail.record(null, "identity", null,
                ProviderReferenceV2AuditTrail.Outcome.DENIED, 1, 0));
        assertThrows(IllegalArgumentException.class,
            () -> trail.record(UUID.randomUUID(), "", null,
                ProviderReferenceV2AuditTrail.Outcome.DENIED, 1, 0));
        assertThrows(IllegalArgumentException.class,
            () -> trail.record(UUID.randomUUID(), "identity", null,
                ProviderReferenceV2AuditTrail.Outcome.DENIED, 0, 0));
        assertThrows(IllegalArgumentException.class,
            () -> trail.record(UUID.randomUUID(), "identity", null,
                ProviderReferenceV2AuditTrail.Outcome.DENIED, 101, 0));
        assertThrows(IllegalArgumentException.class,
            () -> trail.record(UUID.randomUUID(), "identity", null,
                ProviderReferenceV2AuditTrail.Outcome.SUCCEEDED, 3, 4));
        assertThrows(IllegalArgumentException.class,
            () -> trail.record(UUID.randomUUID(), "identity", null,
                ProviderReferenceV2AuditTrail.Outcome.DENIED, 3, 1));
        assertThrows(IllegalArgumentException.class,
            () -> trail.record(UUID.randomUUID(), "x".repeat(257), null,
                ProviderReferenceV2AuditTrail.Outcome.STARTED, 3, 0));
        verifyNoInteractions(jdbc);
    }
}
