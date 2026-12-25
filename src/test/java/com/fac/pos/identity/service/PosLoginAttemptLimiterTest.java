package com.fac.pos.identity.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Base64;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

class PosLoginAttemptLimiterTest {
    private static final String HMAC_TEST_KEY = Base64.getEncoder().encodeToString(
        "0123456789abcdef0123456789abcdef".getBytes(java.nio.charset.StandardCharsets.UTF_8));

    @Test
    void noKeyOrWeakKeyFailsClosedWithoutTouchingDatabase() {
        JdbcTemplate db = mock(JdbcTemplate.class);
        for (String bad : java.util.Arrays.asList(null, "", "not-base64!", "YQ==")) {
            var limiter = new PosLoginAttemptLimiter(db, bad);
            var error = assertThrows(ResponseStatusException.class,
                () -> limiter.requireAllowed("staff@example.test", "203.0.113.1"));
            assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatusCode());
        }
        verifyNoInteractions(db);
    }

    @Test
    void callerAddressMissingFailsClosedWithoutDatabaseAccess() {
        JdbcTemplate db = mock(JdbcTemplate.class);
        var limiter = new PosLoginAttemptLimiter(db, HMAC_TEST_KEY);
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE,
            assertThrows(ResponseStatusException.class,
                () -> limiter.requireAllowed("staff@example.test", "")).getStatusCode());
        verifyNoInteractions(db);
    }

    @Test
    void databaseFailureDoesNotFallBackToProcessLocalLimiter() {
        JdbcTemplate db = mock(JdbcTemplate.class);
        when(db.queryForObject(anyString(), eq(Integer.class),
                eq("EMAIL"), anyString()))
            .thenThrow(new DataAccessResourceFailureException("test database unavailable"));
        var limiter = new PosLoginAttemptLimiter(db, HMAC_TEST_KEY);
        var error = assertThrows(ResponseStatusException.class,
            () -> limiter.requireAllowed("staff@example.test", "203.0.113.1"));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatusCode());
    }

    @Test
    void hmacKeysNeverContainRawEmailOrRemoteIpAndNormalizeEmailCase() {
        JdbcTemplate db = mock(JdbcTemplate.class);
        when(db.queryForObject(anyString(), eq(Integer.class),
                anyString(), anyString())).thenReturn(1);
        var limiter = new PosLoginAttemptLimiter(db, HMAC_TEST_KEY);
        limiter.requireAllowed("STAFF@EXAMPLE.TEST", "203.0.113.1");
        limiter.requireAllowed("staff@example.test", "203.0.113.1");

        ArgumentCaptor<String> scope = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> digest = ArgumentCaptor.forClass(String.class);
        verify(db, times(4)).queryForObject(anyString(), eq(Integer.class),
            scope.capture(), digest.capture());
        assertEquals(List.of("EMAIL", "SOURCE", "EMAIL", "SOURCE"),
            scope.getAllValues());
        assertEquals(digest.getAllValues().get(0), digest.getAllValues().get(2));
        assertEquals(digest.getAllValues().get(1), digest.getAllValues().get(3));
        assertNotEquals(digest.getAllValues().get(0), digest.getAllValues().get(1));
        for (String key : digest.getAllValues()) {
            assertTrue(key.matches("[0-9a-f]{64}"));
            assertTrue(!key.contains("staff") && !key.contains("203.0.113.1"));
        }
    }

    @Test
    void accountLimitAndSourceLimitAreIndependentAndBothCounted() {
        JdbcTemplate accountDb = mock(JdbcTemplate.class);
        when(accountDb.queryForObject(anyString(), eq(Integer.class),
                eq("EMAIL"), anyString())).thenReturn(9);
        when(accountDb.queryForObject(anyString(), eq(Integer.class),
                eq("SOURCE"), anyString())).thenReturn(1);
        var accountLimiter = new PosLoginAttemptLimiter(accountDb, HMAC_TEST_KEY);
        assertEquals(HttpStatus.TOO_MANY_REQUESTS,
            assertThrows(ResponseStatusException.class,
                () -> accountLimiter.requireAllowed("staff@example.test", "203.0.113.1"))
                .getStatusCode());
        verify(accountDb).queryForObject(anyString(), eq(Integer.class),
            eq("SOURCE"), anyString());

        JdbcTemplate sourceDb = mock(JdbcTemplate.class);
        when(sourceDb.queryForObject(anyString(), eq(Integer.class),
                eq("EMAIL"), anyString())).thenReturn(1);
        when(sourceDb.queryForObject(anyString(), eq(Integer.class),
                eq("SOURCE"), anyString())).thenReturn(31);
        var sourceLimiter = new PosLoginAttemptLimiter(sourceDb, HMAC_TEST_KEY);
        assertEquals(HttpStatus.TOO_MANY_REQUESTS,
            assertThrows(ResponseStatusException.class,
                () -> sourceLimiter.requireAllowed("staff@example.test", "203.0.113.1"))
                .getStatusCode());
    }

    @Test
    void limitsAreClearAndNonzero() {
        assertEquals(8, PosLoginAttemptLimiter.ACCOUNT_ATTEMPTS_PER_WINDOW);
        assertEquals(30, PosLoginAttemptLimiter.SOURCE_ATTEMPTS_PER_WINDOW);
    }
}
