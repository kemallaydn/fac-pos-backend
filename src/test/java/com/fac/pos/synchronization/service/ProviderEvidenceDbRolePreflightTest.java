package com.fac.pos.synchronization.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class ProviderEvidenceDbRolePreflightTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);

    @Test
    void defaultOffNeverInspectsDatabaseOrChangesPrivileges() {
        new ProviderEvidenceDbRolePreflight(jdbc, false).verify();
        verifyNoInteractions(jdbc);
    }

    @Test
    void privilegedDatabaseOwnerCannotBypassGuard() {
        when(jdbc.queryForObject(anyString(), eq(Boolean.class))).thenReturn(true);
        assertThrows(IllegalStateException.class,
            () -> new ProviderEvidenceDbRolePreflight(jdbc, true).verify());
        verify(jdbc).queryForObject(anyString(), eq(Boolean.class));
        verifyNoMoreInteractions(jdbc);
    }

    @Test
    void databasePermissionQueryOutageFailsClosed() {
        when(jdbc.queryForObject(anyString(), eq(Boolean.class)))
            .thenThrow(new IllegalStateException("DB unavailable"));
        assertThrows(IllegalStateException.class,
            () -> new ProviderEvidenceDbRolePreflight(jdbc, true).verify());
    }

    @Test
    void createSchemaPrivilegeIsUnsafeEvenWithoutSuperuserStatus() {
        when(jdbc.queryForObject(anyString(), eq(Boolean.class)))
            .thenReturn(false, true);
        assertThrows(IllegalStateException.class,
            () -> new ProviderEvidenceDbRolePreflight(jdbc, true).verify());
        verify(jdbc, times(2)).queryForObject(anyString(), eq(Boolean.class));
    }
}
