package com.fac.pos.audit.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.aes.identitylogin.core.model.IdentityStatus;
import com.aes.identitylogin.core.model.LoginIdentity;
import com.aes.identitylogin.core.port.IdentityStore;
import com.fac.pos.audit.dto.response.OwnerAuditHistoryResponse.Entry;
import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.entity.MerchantStatus;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;

/** Fast non-Docker regression gate, in addition to the PostgreSQL/JWT test. */
class OwnerAuditHistoryServiceTest {
    private static final String IDENTITY = "verified-owner";
    private final UUID merchantId = UUID.randomUUID();
    private final UUID ownerId = UUID.randomUUID();
    private final Instant now = Instant.parse("2026-11-23T10:00:00Z");
    private final IdentityStore identities = mock(IdentityStore.class);
    private final PosUserRepository users = mock(PosUserRepository.class);
    private final MerchantRepository merchants = mock(MerchantRepository.class);
    private final MerchantMembershipRepository memberships = mock(MerchantMembershipRepository.class);
    private final NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    private final OwnerAuditHistoryService service = new OwnerAuditHistoryService(
        identities, users, merchants, memberships, jdbc);

    private void authorize(MerchantRole role) {
        when(identities.findById(IDENTITY)).thenReturn(Optional.of(
            new LoginIdentity(IDENTITY, IdentityStatus.ACTIVE, now, now, null, Map.of())));
        when(users.findByIdentityIdAndActiveTrue(IDENTITY)).thenReturn(Optional.of(
            new PosUser(ownerId, IDENTITY, "Owner", now)));
        when(merchants.findByIdAndStatus(merchantId, MerchantStatus.ACTIVE))
            .thenReturn(Optional.of(new Merchant(merchantId, "M-1", "Merchant", now)));
        when(memberships.findByMerchantIdAndUserIdAndActiveTrue(merchantId, ownerId))
            .thenReturn(Optional.of(
                new MerchantMembership(UUID.randomUUID(), merchantId, ownerId, role, now)));
    }

    @Test
    void inactiveOrWrongRoleCannotReadEvenOneAuditRow() {
        assertThrows(AccessDeniedException.class,
            () -> service.list("not-provisioned", merchantId, null, null, 20));
        verifyNoInteractions(jdbc, memberships);

        authorize(MerchantRole.CASHIER);
        assertThrows(AccessDeniedException.class,
            () -> service.list(IDENTITY, merchantId, null, null, 20));
        verifyNoInteractions(jdbc);

        authorize(MerchantRole.MANAGER);
        assertThrows(AccessDeniedException.class,
            () -> service.list(IDENTITY, merchantId, null, null, 20));
        verifyNoInteractions(jdbc);
    }

    @Test
    void invalidCursorAndBoundNeverQueryIdentityOrDatabase() {
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
            () -> service.list(IDENTITY, merchantId, now, null, 20)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
            () -> service.list(IDENTITY, merchantId, null, UUID.randomUUID(), 20)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
            () -> service.list(IDENTITY, merchantId, null, null, 0)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
            () -> service.list(IDENTITY, merchantId, null, null, 51)).getStatusCode());
        verifyNoInteractions(identities, users, merchants, memberships, jdbc);
    }

    @Test
    void ownerFirstPageReadsOnlyAllowlistedMerchantRowsAndReturnsExclusiveCursor() {
        authorize(MerchantRole.OWNER);
        var first = new Entry(UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff"), "MEMBERSHIP_GRANTED",
            now, ownerId, UUID.randomUUID(), null, null);
        var second = new Entry(UUID.fromString("00000000-0000-0000-0000-000000000001"), "TERMINAL_REVOKED",
            now, ownerId, UUID.randomUUID(), null, null);
        when(jdbc.query(anyString(), any(MapSqlParameterSource.class),
                org.mockito.ArgumentMatchers.<RowMapper<Entry>>any()))
            .thenReturn(List.of(first, second));

        var response = service.list(IDENTITY, merchantId, null, null, 1);
        assertEquals(merchantId, response.merchantId());
        assertEquals(List.of(first), response.events());
        assertEquals(now, response.nextBeforeAt());
        assertEquals(first.eventId(), response.nextBeforeId());

        var sql = ArgumentCaptor.forClass(String.class);
        var parameters = ArgumentCaptor.forClass(MapSqlParameterSource.class);
        verify(jdbc).query(sql.capture(), parameters.capture(),
            org.mockito.ArgumentMatchers.<RowMapper<Entry>>any());
        assertTrue(sql.getValue().contains("WHERE merchant_id = :merchantId"));
        assertTrue(sql.getValue().contains("action IN (:actions)"));
        assertTrue(sql.getValue().contains("ORDER BY created_at DESC, id DESC"));
        assertFalse(sql.getValue().contains("approval_reference"));
        assertFalse(sql.getValue().contains("beforeAt"));
        assertEquals(merchantId, parameters.getValue().getValue("merchantId"));
        assertEquals(2, parameters.getValue().getValue("fetchLimit"));
        assertEquals(11, ((List<?>) parameters.getValue().getValue("actions")).size());
    }

    @Test
    void mismatchedActiveIdentityMerchantOrOwnerMembershipNeverReadsAudit() {
        authorize(MerchantRole.OWNER);
        when(identities.findById(IDENTITY)).thenReturn(Optional.of(
            new LoginIdentity("foreign", IdentityStatus.ACTIVE, now, now, null, Map.of())));
        assertThrows(AccessDeniedException.class, () -> service.list(IDENTITY, merchantId, null, null, 20));
        authorize(MerchantRole.OWNER);
        when(users.findByIdentityIdAndActiveTrue(IDENTITY)).thenReturn(Optional.of(
            new PosUser(ownerId, "foreign", "Owner", now)));
        assertThrows(AccessDeniedException.class, () -> service.list(IDENTITY, merchantId, null, null, 20));
        authorize(MerchantRole.OWNER);
        when(merchants.findByIdAndStatus(merchantId, MerchantStatus.ACTIVE)).thenReturn(Optional.of(
            new Merchant(UUID.randomUUID(), "M-2", "Foreign", now)));
        assertThrows(AccessDeniedException.class, () -> service.list(IDENTITY, merchantId, null, null, 20));
        authorize(MerchantRole.OWNER);
        when(memberships.findByMerchantIdAndUserIdAndActiveTrue(merchantId, ownerId)).thenReturn(Optional.of(
            new MerchantMembership(UUID.randomUUID(), merchantId, UUID.randomUUID(), MerchantRole.OWNER, now)));
        assertThrows(AccessDeniedException.class, () -> service.list(IDENTITY, merchantId, null, null, 20));
        verifyNoInteractions(jdbc);
    }

    @Test
    void auditPageDoesNotExposeForbiddenOrMalformedWitnessOrRepeatedEvent() {
        authorize(MerchantRole.OWNER);
        var first = new Entry(UUID.randomUUID(), "MEMBERSHIP_GRANTED", now, ownerId, UUID.randomUUID(), null, null);
        var forbidden = new Entry(UUID.randomUUID(), "FINANCIAL_ACTION_REJECTED",
            now.minusSeconds(1), ownerId, UUID.randomUUID(), null, null);
        var malformed = new Entry(UUID.randomUUID(), "MEMBERSHIP_GRANTED", now.minusSeconds(1), ownerId, null, null, null);
        var repeated = new Entry(first.eventId(), first.action(), now.minusSeconds(1), null, first.subjectId(), null, null);
        when(jdbc.query(anyString(), any(MapSqlParameterSource.class), org.mockito.ArgumentMatchers.<RowMapper<Entry>>any()))
            .thenReturn(List.of(first, forbidden), List.of(first, malformed), List.of(first, repeated),
                List.of(first, repeated, malformed));
        for (int n=0; n<4; n++) {
            assertThrows(IllegalStateException.class, () -> service.list(IDENTITY, merchantId, null, null, 1));
        }
    }

    @Test
    void orderedExclusiveAuditCursorUsesPostgresUnsignedUuidAndAllowsNullableActor() {
        authorize(MerchantRole.OWNER);
        UUID high = UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff");
        UUID low = UUID.fromString("00000000-0000-0000-0000-000000000001");
        var first = new Entry(high,"MEMBERSHIP_GRANTED",now,null,UUID.randomUUID(),null,null);
        var second = new Entry(low,"TERMINAL_REVOKED",now,ownerId,UUID.randomUUID(),null,null);
        when(jdbc.query(anyString(), any(MapSqlParameterSource.class), org.mockito.ArgumentMatchers.<RowMapper<Entry>>any()))
            .thenReturn(List.of(first,second),List.of(second,first),List.of(second),List.of(first));
        assertEquals(List.of(first,second), service.list(IDENTITY,merchantId,null,null,2).events());
        assertThrows(IllegalStateException.class, () -> service.list(IDENTITY,merchantId,null,null,2));
        assertEquals(List.of(second),service.list(IDENTITY,merchantId,now,high,2).events());
        assertThrows(IllegalStateException.class, () -> service.list(IDENTITY,merchantId,now,high,2));
    }

    @Test
    void timestampAndIdCursorIsBoundAsUtcTimestamptzWithoutOffsetLoss() {
        authorize(MerchantRole.OWNER);
        when(jdbc.query(anyString(), any(MapSqlParameterSource.class),
                org.mockito.ArgumentMatchers.<RowMapper<Entry>>any()))
            .thenReturn(List.of());

        var cursorAt = Instant.parse("2026-11-22T10:00:00.123456Z");
        var cursorId = UUID.randomUUID();
        var response = service.list(IDENTITY, merchantId, cursorAt, cursorId, 50);
        assertTrue(response.events().isEmpty());
        assertNull(response.nextBeforeAt());
        assertNull(response.nextBeforeId());

        var sql = ArgumentCaptor.forClass(String.class);
        var parameters = ArgumentCaptor.forClass(MapSqlParameterSource.class);
        verify(jdbc).query(sql.capture(), parameters.capture(),
            org.mockito.ArgumentMatchers.<RowMapper<Entry>>any());
        assertTrue(sql.getValue().contains("created_at < :beforeAt"));
        assertTrue(sql.getValue().contains("created_at = :beforeAt AND id < :beforeId"));
        assertEquals(cursorId, parameters.getValue().getValue("beforeId"));
        assertEquals(cursorAt.atOffset(ZoneOffset.UTC),
            parameters.getValue().getValue("beforeAt"));
        assertInstanceOf(OffsetDateTime.class, parameters.getValue().getValue("beforeAt"));
        assertEquals(51, parameters.getValue().getValue("fetchLimit"));
    }
}
