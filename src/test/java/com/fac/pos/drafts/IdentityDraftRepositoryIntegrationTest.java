package com.fac.pos.drafts;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.drafts.model.IdentityDraftLine;
import com.fac.pos.drafts.repository.IdentityDraftRepository;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Tests the actual V16 migration and atomic draft repository on PostgreSQL 16. */
@Testcontainers
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false"
})
class IdentityDraftRepositoryIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired private JdbcTemplate jdbc;
    @Autowired private IdentityDraftRepository drafts;

    @Test
    @Transactional
    void ownerTerminalKeysetIndexMatchesQueriesAndKeepsInterleavedScopesSeparate() {
        String definition = jdbc.queryForObject("""
            SELECT pg_get_indexdef(indexrelid)
            FROM pg_index
            WHERE indrelid='pos_identity_drafts'::regclass
              AND indexrelid='idx_pos_identity_drafts_owner_terminal_history'::regclass
              AND indisvalid AND indisready
            """, String.class);
        assertNotNull(definition);
        assertTrue(definition.contains("USING btree (merchant_id, store_id, terminal_id, "
            + "created_by_user_id, updated_at DESC, id DESC)"), definition);

        Instant now = Instant.parse("2026-11-21T12:00:00Z");
        Timestamp at = Timestamp.from(now);
        UUID merchant = UUID.randomUUID(), store = UUID.randomUUID();
        UUID terminal = UUID.randomUUID(), otherTerminal = UUID.randomUUID();
        UUID user = UUID.randomUUID(), otherUser = UUID.randomUUID();
        jdbc.update("INSERT INTO pos_merchants (id,code,name,status,created_at,updated_at) "
            + "VALUES (?,?,?,'ACTIVE',?,?)", merchant, "M-" + merchant, "Merchant", at, at);
        jdbc.update("INSERT INTO pos_stores (id,merchant_id,code,name,status,created_at,updated_at) "
            + "VALUES (?,?,?,?,'ACTIVE',?,?)", store, merchant, "S-" + store, "Store", at, at);
        for (UUID t : List.of(terminal, otherTerminal)) {
            jdbc.update("INSERT INTO pos_terminals (id,merchant_id,store_id,code,status,created_at,updated_at) "
                + "VALUES (?,?,?,?,'PENDING',?,?)", t, merchant, store, "T-" + t, at, at);
        }
        for (UUID u : List.of(user, otherUser)) {
            jdbc.update("INSERT INTO pos_users (id,identity_id,display_name,active,created_at,updated_at) "
                + "VALUES (?,?,?,true,?,?)", u, "history-index-" + u, "Operator", at, at);
        }

        var items = List.of(new IdentityDraftLine("0869000000001", "SKU-001", "Ürün", 2));
        UUID low = UUID.fromString("00000000-0000-0000-0000-000000000011");
        UUID high = UUID.fromString("ffffffff-ffff-ffff-ffff-fffffffffff1");
        UUID newest = UUID.randomUUID(), oldest = UUID.randomUUID();
        UUID foreignTerminal = UUID.randomUUID(), foreignAuthor = UUID.randomUUID();
        assertEquals(1, drafts.insert(low, merchant, store, terminal, user, items, now));
        assertEquals(1, drafts.insert(high, merchant, store, terminal, user, items, now));
        assertEquals(1, drafts.insert(newest, merchant, store, terminal, user, items, now.plusSeconds(1)));
        assertEquals(1, drafts.insert(oldest, merchant, store, terminal, user, items, now.minusSeconds(1)));
        assertEquals(1, drafts.insert(foreignTerminal, merchant, store, otherTerminal, user,
            items, now.plusSeconds(2)));
        assertEquals(1, drafts.insert(foreignAuthor, merchant, store, terminal, otherUser,
            items, now.plusSeconds(3)));

        assertEquals(newest, drafts.latest(merchant, store, terminal, user).orElseThrow().id());
        var first = drafts.history(merchant, store, terminal, user, 2);
        assertEquals(List.of(newest, high),
            first.stream().map(IdentityDraftRepository.Summary::id).toList());
        var second = drafts.historyBefore(merchant, store, terminal, user, 2,
            first.getLast().updatedAt(), first.getLast().id());
        assertEquals(List.of(low, oldest),
            second.stream().map(IdentityDraftRepository.Summary::id).toList());
        assertTrue(drafts.historyBefore(merchant, store, terminal, user, 2,
            second.getLast().updatedAt(), second.getLast().id()).isEmpty());
        assertEquals(List.of(foreignTerminal), drafts.history(merchant, store, otherTerminal, user, 2)
            .stream().map(IdentityDraftRepository.Summary::id).toList());
        assertEquals(List.of(foreignAuthor), drafts.history(merchant, store, terminal, otherUser, 2)
            .stream().map(IdentityDraftRepository.Summary::id).toList());
        // Real repository tuple order must also survive the service's response validation.
        var auth = org.mockito.Mockito.mock(com.fac.pos.authorization.service.PosAuthorizationService.class);
        org.mockito.Mockito.when(auth.requireActiveTerminalForSale("test-owner", merchant, store, terminal))
            .thenReturn(new com.fac.pos.authorization.service.PosAuthorizationService.AuthorizedStore(
                user, merchant, store, com.fac.pos.authorization.entity.MerchantRole.CASHIER));
        var service = new com.fac.pos.drafts.service.IdentityDraftService(auth, drafts);
        var firstResponse = service.history("test-owner", merchant, store, terminal, 2);
        assertEquals(List.of(newest, high), firstResponse.drafts().stream().map(d -> d.draftId()).toList());
        var cursor = firstResponse.drafts().getLast();
        var secondResponse = service.historyBefore("test-owner", merchant, store, terminal, 2,
            cursor.updatedAt().toString(), cursor.draftId());
        assertEquals(List.of(low, oldest), secondResponse.drafts().stream().map(d -> d.draftId()).toList());

        assertEquals(items, service.get("test-owner", merchant, store, terminal, newest).items());
        assertEquals(items, service.latest("test-owner", merchant, store, terminal).items());
        // Historical/corrupt JSON may satisfy the array constraint but not admitted line semantics.
        jdbc.update("""
            UPDATE pos_identity_drafts SET items_json=CAST(? AS jsonb) WHERE id=?
            """, "[{\"barcode\":\"0869000000001\",\"stockCode\":\"SKU-001\",\"description\":\"Ürün\",\"quantity\":1000}]", newest);
        assertThrows(IllegalStateException.class, () -> service.get("test-owner", merchant, store, terminal, newest));
        assertThrows(IllegalStateException.class, () -> service.latest("test-owner", merchant, store, terminal));


    }

    @Test
    @Transactional
    void insertsJsonbWithTenantForeignKeysAndVersionedCompareAndSet() {
        Instant now = Instant.parse("2026-11-21T12:00:00Z");
        Timestamp at = Timestamp.from(now);
        UUID merchant = UUID.randomUUID();
        UUID store = UUID.randomUUID();
        UUID terminal = UUID.randomUUID();
        UUID user = UUID.randomUUID();
        UUID draft = UUID.randomUUID();

        jdbc.update("INSERT INTO pos_merchants (id,code,name,status,created_at,updated_at) " +
            "VALUES (?,?,?,'ACTIVE',?,?)",
            merchant, "M-" + merchant, "Merchant", at, at);
        jdbc.update("INSERT INTO pos_stores (id,merchant_id,code,name,status,created_at,updated_at) " +
            "VALUES (?,?,?,?,'ACTIVE',?,?)",
            store, merchant, "S-" + store, "Store", at, at);
        jdbc.update("INSERT INTO pos_terminals (id,merchant_id,store_id,code,status,created_at,updated_at) " +
            "VALUES (?,?,?,?,'PENDING',?,?)",
            terminal, merchant, store, "T-" + terminal, at, at);
        jdbc.update("INSERT INTO pos_users (id,identity_id,display_name,active,created_at,updated_at) " +
            "VALUES (?,?,?,true,?,?)",
            user, "draft-integration-" + user, "Operator", at, at);

        var items = List.of(new IdentityDraftLine("0869000000001", "SKU-001", "Ürün", 2));
        assertEquals(1, drafts.insert(draft, merchant, store, terminal, user, items, now));
        assertEquals(0, drafts.insert(draft, merchant, store, terminal, user, items, now));
        var original = drafts.findOwned(merchant, store, terminal, user, draft).orElseThrow();
        assertEquals(1, original.version());
        assertEquals(items, original.items());
        assertEquals(user, original.userId());
        assertEquals(terminal, original.terminalId());
        assertEquals("array", jdbc.queryForObject(
            "SELECT jsonb_typeof(items_json) FROM pos_identity_drafts WHERE id=?", String.class, draft));
        assertTrue(drafts.findOwned(UUID.randomUUID(), store, terminal, user, draft).isEmpty());
        assertTrue(drafts.findOwned(merchant, UUID.randomUUID(), terminal, user, draft).isEmpty());
        assertTrue(drafts.findOwned(merchant, store, UUID.randomUUID(), user, draft).isEmpty());
        assertTrue(drafts.findOwned(merchant, store, terminal, UUID.randomUUID(), draft).isEmpty());
        assertEquals(draft, drafts.latest(merchant, store, terminal, user).orElseThrow().id());
        assertTrue(drafts.latest(merchant, store, terminal, UUID.randomUUID()).isEmpty());
        assertTrue(drafts.latest(merchant, UUID.randomUUID(), terminal, user).isEmpty());

        var modified = List.of(new IdentityDraftLine("0869000000001", "SKU-001", "Ürün", 4));
        assertEquals(0, drafts.update(draft, merchant, store, terminal, UUID.randomUUID(), 1,
            modified, now.plusSeconds(1)));
        assertEquals(0, drafts.update(draft, merchant, store, terminal, user, 2,
            modified, now.plusSeconds(1)));
        assertEquals(1, drafts.update(draft, merchant, store, terminal, user, 1,
            modified, now.plusSeconds(1)));
        assertEquals(0, drafts.update(draft, merchant, store, terminal, user, 1,
            items, now.plusSeconds(2)));
        assertEquals(2, drafts.findOwned(merchant, store, terminal, user, draft).orElseThrow().version());
        assertEquals(modified, drafts.findOwned(merchant, store, terminal, user, draft).orElseThrow().items());

        UUID newer = UUID.randomUUID();
        assertEquals(1, drafts.insert(newer, merchant, store, terminal, user,
            List.of(new IdentityDraftLine("0869000000002", "SKU-002", "Diğer ürün", 5)),
            now.plusSeconds(5)));
        var history = drafts.history(merchant, store, terminal, user, 10);
        assertEquals(2, history.size());
        assertEquals(newer, history.getFirst().id());
        assertEquals(draft, history.get(1).id());
        assertEquals(1, history.getFirst().itemCount());
        assertEquals(2, history.get(1).version());
        assertEquals(List.of(draft), drafts.historyBefore(merchant, store, terminal, user, 10,
            history.getFirst().updatedAt(), newer).stream().map(IdentityDraftRepository.Summary::id).toList());
        assertTrue(drafts.historyBefore(merchant, store, terminal, UUID.randomUUID(), 10,
            history.getFirst().updatedAt(), newer).isEmpty());
        assertTrue(drafts.historyBefore(merchant, UUID.randomUUID(), terminal, user, 10,
            history.getFirst().updatedAt(), newer).isEmpty());
        // Same-timestamp rows use PostgreSQL UUID ordering as the tie-break.
        UUID low = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID high = UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff");
        Instant tie = now.minusSeconds(1);
        assertEquals(1, drafts.insert(low, merchant, store, terminal, user, items, tie));
        assertEquals(1, drafts.insert(high, merchant, store, terminal, user, items, tie));
        assertEquals(List.of(low), drafts.historyBefore(merchant, store, terminal, user, 10,
            tie, high).stream().map(IdentityDraftRepository.Summary::id).toList());
        assertTrue(drafts.historyBefore(merchant, store, terminal, user, 10, tie, low).isEmpty());
        assertEquals(1, drafts.delete(low, merchant, store, terminal, user, 1));
        assertEquals(1, drafts.delete(high, merchant, store, terminal, user, 1));
        assertEquals(List.of(newer), drafts.history(merchant, store, terminal, user, 1)
            .stream().map(IdentityDraftRepository.Summary::id).toList());
        assertTrue(drafts.history(merchant, store, terminal, UUID.randomUUID(), 10).isEmpty());
        assertTrue(drafts.history(merchant, UUID.randomUUID(), terminal, user, 10).isEmpty());
        assertTrue(drafts.history(UUID.randomUUID(), store, terminal, user, 10).isEmpty());
        assertThrows(org.springframework.dao.InvalidDataAccessApiUsageException.class,
            () -> drafts.history(merchant, store, terminal, user, 21));
        assertEquals(0, drafts.delete(newer, merchant, store, terminal, UUID.randomUUID(), 1));
        assertEquals(0, drafts.delete(newer, merchant, store, terminal, user, 2));
        assertEquals(0, drafts.delete(newer, UUID.randomUUID(), store, terminal, user, 1));
        assertEquals(0, drafts.delete(newer, merchant, UUID.randomUUID(), terminal, user, 1));
        assertEquals(0, drafts.delete(newer, merchant, store, UUID.randomUUID(), user, 1));
        assertEquals(1, drafts.delete(newer, merchant, store, terminal, user, 1));
        assertEquals(0, drafts.delete(newer, merchant, store, terminal, user, 1));
        assertTrue(drafts.findOwned(merchant, store, terminal, user, newer).isEmpty());
        assertEquals(draft, drafts.latest(merchant, store, terminal, user).orElseThrow().id());
        assertEquals(List.of(draft), drafts.history(merchant, store, terminal, user, 10)
            .stream().map(IdentityDraftRepository.Summary::id).toList());
        // PostgreSQL INTEGER admits the last revision, but must not evaluate
        // version + 1 at exhaustion. The final revision remains readable/deletable.
        UUID exhausted = UUID.randomUUID();
        assertEquals(1, drafts.insert(exhausted, merchant, store, terminal, user, items, now));
        assertEquals(1, jdbc.update("UPDATE pos_identity_drafts SET version = ? WHERE id = ?",
            Integer.MAX_VALUE - 1, exhausted));
        assertEquals(1, drafts.update(exhausted, merchant, store, terminal, user,
            Integer.MAX_VALUE - 1, modified, now.plusSeconds(10)));
        var finalRevision = drafts.findOwned(merchant, store, terminal, user, exhausted).orElseThrow();
        assertEquals(Integer.MAX_VALUE, finalRevision.version());
        assertEquals(modified, finalRevision.items());
        assertEquals(now.plusSeconds(10), finalRevision.updatedAt());
        assertEquals(0, drafts.update(exhausted, merchant, store, terminal, user,
            Integer.MAX_VALUE, items, now.plusSeconds(11)));
        assertEquals(finalRevision,
            drafts.findOwned(merchant, store, terminal, user, exhausted).orElseThrow());
        assertEquals(Integer.MAX_VALUE, drafts.history(merchant, store, terminal, user, 1)
            .getFirst().version());
        assertEquals(1, drafts.delete(exhausted, merchant, store, terminal, user, Integer.MAX_VALUE));

        // V16 admits arrays with malformed line fields. Foreign scope must be
        // excluded by SQL before the JSON payload is deserialized.
        UUID corruptDraft = UUID.randomUUID();
        assertEquals(1, drafts.insert(corruptDraft, merchant, store, terminal, user, items, now));
        assertEquals(1, jdbc.update(
            "UPDATE pos_identity_drafts SET items_json = CAST(? AS jsonb) WHERE id = ?",
            "[{\"quantity\":\"not-an-integer\"}]", corruptDraft));
        assertTrue(drafts.findOwned(UUID.randomUUID(), store, terminal, user, corruptDraft).isEmpty());
        assertTrue(drafts.findOwned(merchant, UUID.randomUUID(), terminal, user, corruptDraft).isEmpty());
        assertTrue(drafts.findOwned(merchant, store, UUID.randomUUID(), user, corruptDraft).isEmpty());
        assertTrue(drafts.findOwned(merchant, store, terminal, UUID.randomUUID(), corruptDraft).isEmpty());
        var failure = assertThrows(RuntimeException.class,
            () -> drafts.findOwned(merchant, store, terminal, user, corruptDraft));
        assertTrue(java.util.stream.Stream.iterate((Throwable) failure,
            java.util.Objects::nonNull, Throwable::getCause)
            .anyMatch(cause -> "Persisted identity draft is invalid".equals(cause.getMessage())));
    }
}
