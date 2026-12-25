package com.fac.pos.user.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class PosUserServiceTest {
    private final PosUserRepository users = mock(PosUserRepository.class);
    private final PosUserService service = new PosUserService(users);

    @Test
    void authenticatedButNotProvisionedIsDenied() {
        assertThrows(AccessDeniedException.class,
            () -> service.requireActiveUser("identity-no-pos-membership"));
    }

    @Test
    void activePosUserCanReadSelf() {
        UUID id = UUID.randomUUID();
        PosUser user = mock(PosUser.class);
        when(user.getId()).thenReturn(id);
        when(user.getDisplayName()).thenReturn("POS User");
        when(user.isActive()).thenReturn(true);
        when(user.getIdentityId()).thenReturn("identity-1");
        when(users.findByIdentityIdAndActiveTrue("identity-1")).thenReturn(Optional.of(user));
        var result = service.requireActiveUser("identity-1");
        assertEquals(id, result.id());
        assertEquals("POS User", result.displayName());
    }

    @Test
    void activeRepositoryResultMustMatchVerifiedIdentity() {
        var user = mock(PosUser.class);
        when(user.getId()).thenReturn(UUID.randomUUID());
        when(user.isActive()).thenReturn(true);
        when(user.getIdentityId()).thenReturn("foreign");
        when(users.findByIdentityIdAndActiveTrue("identity-1")).thenReturn(Optional.of(user));
        assertThrows(AccessDeniedException.class, () -> service.requireActiveUser("identity-1"));
        when(user.getIdentityId()).thenReturn("identity-1");
        when(user.isActive()).thenReturn(false);
        assertThrows(AccessDeniedException.class, () -> service.requireActiveUser("identity-1"));
    }

    @Test
    void rejectsMissingVerifiedIdentity() {
        assertThrows(AccessDeniedException.class,
            () -> service.requireActiveUser(""));
    }

    @Test
    void malformedHistoricalDisplayNameDeniedAndValidUnicodeNamePreserved() {
        var user = mock(PosUser.class);
        when(user.getId()).thenReturn(UUID.randomUUID());
        when(user.isActive()).thenReturn(true);
        when(user.getIdentityId()).thenReturn("identity-1");
        when(users.findByIdentityIdAndActiveTrue("identity-1")).thenReturn(Optional.of(user));
        for (String name : java.util.Arrays.asList(null, "", " ", "\u00a0\ufeff", "x".repeat(161))) {
            when(user.getDisplayName()).thenReturn(name);
            assertThrows(AccessDeniedException.class, () -> service.requireActiveUser("identity-1"));
        }
        when(user.getDisplayName()).thenReturn("  Çağrı Öztürk 👋  ");
        assertEquals("  Çağrı Öztürk 👋  ", service.requireActiveUser("identity-1").displayName());
    }
}
