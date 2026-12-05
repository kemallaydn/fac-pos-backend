package com.fac.pos.sourcing;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.SourceType;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Status;
import com.fac.pos.sourcing.service.SourcePolicyProposalService;
import com.fac.pos.store.entity.Store;
import com.fac.pos.store.repository.StoreRepository;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** V49 non-active policy candidates with real PostgreSQL scope constraints. */
@Testcontainers
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false",
    "fac.pos.sources.policy-proposal-enabled=true"
})
class SourcePolicyProposalIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired SourcePolicyProposalService policies;
    @Autowired MerchantRepository merchants;
    @Autowired StoreRepository stores;
    @Autowired PosUserRepository users;
    @Autowired MerchantMembershipRepository memberships;
    @Autowired JdbcTemplate jdbc;

    private final Instant from = Instant.parse("2027-01-01T00:00:00Z");
    private final Instant until = Instant.parse("2027-04-01T00:00:00Z");

    private record Scope(UUID merchant, UUID store, UUID actor, String identity) {}

    private Scope scope(MerchantRole role) {
        UUID merchant = UUID.randomUUID();
        UUID store = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        String identity = "sourcing-" + UUID.randomUUID();
        Instant now = Instant.now();
        merchants.saveAndFlush(new Merchant(merchant,
            "SOURC-" + merchant.toString().substring(0, 8), "Source Policy Test", now));
        stores.saveAndFlush(new Store(store, merchant, "SOURC-STORE", "Source Test Store", now));
        users.saveAndFlush(new PosUser(actor, identity, role.name(), now));
        memberships.saveAndFlush(new MerchantMembership(
            UUID.randomUUID(), merchant, actor, role, now));
        return new Scope(merchant, store, actor, identity);
    }

    @Test void proposedInternalAndExternalChoicesAreOnlyStoreSpecificHistory() {
        var owner = scope(MerchantRole.OWNER);
        var internal = policies.propose(owner.identity(), owner.merchant(), owner.store(),
            Capability.PRICE_QUOTE, SourceType.INTERNAL, null, 1, from, until);
        var external = policies.propose(owner.identity(), owner.merchant(), owner.store(),
            Capability.INVENTORY, SourceType.EXTERNAL, "erp_x", 1, from, until);
        assertEquals(Status.PROPOSED_UNVERIFIED, internal.status());
        assertNull(internal.providerKey());
        assertEquals("erp_x", external.providerKey());
        assertEquals(internal, policies.read(owner.identity(),
            owner.merchant(), owner.store(), internal.id()));
        assertEquals(1, policies.list(owner.identity(), owner.merchant(),
            owner.store(), Capability.PRICE_QUOTE, 0, 10).proposals().size());
        assertEquals(1, policies.list(owner.identity(), owner.merchant(),
            owner.store(), Capability.INVENTORY, 0, 10).proposals().size());

        UUID sibling = UUID.randomUUID();
        stores.saveAndFlush(new Store(sibling, owner.merchant(),
            "SOURC-SIB", "Sibling Store", Instant.now()));
        assertThrows(NoSuchElementException.class, () ->
            policies.read(owner.identity(), owner.merchant(), sibling, internal.id()));
        assertTrue(policies.list(owner.identity(), owner.merchant(),
            sibling, Capability.PRICE_QUOTE, 0, 10).proposals().isEmpty());
        var foreign = scope(MerchantRole.OWNER);
        assertThrows(NoSuchElementException.class, () ->
            policies.read(foreign.identity(), foreign.merchant(), foreign.store(), internal.id()));
        assertEquals(2, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id=? AND store_id=? AND action='SOURCE_POLICY_PROPOSED'
            """, Integer.class, owner.merchant(), owner.store()));
    }

    @Test void managerAndCashierHaveNoPolicyConfigurationAuthority() {
        var manager = scope(MerchantRole.MANAGER);
        assertThrows(AccessDeniedException.class, () ->
            policies.propose(manager.identity(), manager.merchant(), manager.store(),
                Capability.INVENTORY, SourceType.INTERNAL, null, 1, from, until));
        var cashier = scope(MerchantRole.CASHIER);
        assertThrows(AccessDeniedException.class, () ->
            policies.propose(cashier.identity(), cashier.merchant(), cashier.store(),
                Capability.PRICE_QUOTE, SourceType.INTERNAL, null, 1, from, until));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_source_policy_proposals WHERE merchant_id IN (?,?)
            """, Integer.class, manager.merchant(), cashier.merchant()));
    }

    @Test void postgresRejectsDuplicateRevisionForSameStoreAndCapability() {
        var owner = scope(MerchantRole.OWNER);
        policies.propose(owner.identity(), owner.merchant(), owner.store(),
            Capability.INVENTORY, SourceType.INTERNAL, null, 5, from, until);
        assertThrows(DataIntegrityViolationException.class, () ->
            policies.propose(owner.identity(), owner.merchant(), owner.store(),
                Capability.INVENTORY, SourceType.EXTERNAL, "erp_y", 5, from, until));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_source_policy_proposals
            WHERE merchant_id=? AND store_id=? AND capability='INVENTORY'
            """, Integer.class, owner.merchant(), owner.store()));
        // Another capability can independently propose the same revision.
        policies.propose(owner.identity(), owner.merchant(), owner.store(),
            Capability.CATALOG_IDENTITY, SourceType.INTERNAL, null, 5, from, until);
    }

    @Test void v49DirectSqlRejectsForeignStoreUnsafeSourceVersionAndStatus() {
        var owner = scope(MerchantRole.OWNER);
        var foreign = scope(MerchantRole.OWNER);
        // JDBC prepared statements require an explicit SQL-compatible timestamp.
        var fromSql = java.sql.Timestamp.from(from);
        var untilSql = java.sql.Timestamp.from(until);
        String sql = """
            INSERT INTO pos_source_policy_proposals
            (id,merchant_id,store_id,capability,source_type,provider_key,
             proposed_version,effective_from,effective_until,proposed_by,status,created_at)
            VALUES (?, ?, ?, 'INVENTORY', ?, ?, ?, ?, ?, ?, ?, now())
            """;
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(sql, UUID.randomUUID(), owner.merchant(), foreign.store(),
                "INTERNAL", null, 1L, fromSql, untilSql, owner.actor(), "PROPOSED_UNVERIFIED"));
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(sql, UUID.randomUUID(), owner.merchant(), owner.store(),
                "INTERNAL", "erp_x", 1L, fromSql, untilSql, owner.actor(), "PROPOSED_UNVERIFIED"));
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(sql, UUID.randomUUID(), owner.merchant(), owner.store(),
                "EXTERNAL", null, 1L, fromSql, untilSql, owner.actor(), "PROPOSED_UNVERIFIED"));
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(sql, UUID.randomUUID(), owner.merchant(), owner.store(),
                "EXTERNAL", "https://unsafe", 1L, fromSql, untilSql, owner.actor(), "PROPOSED_UNVERIFIED"));
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(sql, UUID.randomUUID(), owner.merchant(), owner.store(),
                "INTERNAL", null, 0L, fromSql, untilSql, owner.actor(), "PROPOSED_UNVERIFIED"));
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(sql, UUID.randomUUID(), owner.merchant(), owner.store(),
                "INTERNAL", null, 1L, untilSql, fromSql, owner.actor(), "PROPOSED_UNVERIFIED"));
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(sql, UUID.randomUUID(), owner.merchant(), owner.store(),
                "INTERNAL", null, 1L, fromSql, untilSql, owner.actor(), "APPROVED"));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_source_policy_proposals WHERE merchant_id=?
            """, Integer.class, owner.merchant()));
    }
}
