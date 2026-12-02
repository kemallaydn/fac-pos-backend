package com.fac.pos.catalog;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.catalog.entity.InternalUnitDefinitionProposal.Dimension;
import com.fac.pos.catalog.entity.InternalUnitDefinitionProposal.Status;
import com.fac.pos.catalog.service.InternalUnitDefinitionProposalService;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.store.entity.Store;
import com.fac.pos.store.repository.StoreRepository;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import java.time.Instant;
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

/** V44 PostgreSQL16 tenant-scoped unverified unit definitions, NOT price units. */
@Testcontainers
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false",
    "fac.pos.catalog.internal-unit-proposal-enabled=true"
})
class InternalUnitDefinitionProposalIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired InternalUnitDefinitionProposalService units;
    @Autowired MerchantRepository merchants;
    @Autowired StoreRepository stores;
    @Autowired PosUserRepository users;
    @Autowired MerchantMembershipRepository memberships;
    @Autowired JdbcTemplate jdbc;

    private record Actor(UUID userId, String verifiedIdentity) {}
    private record Scope(UUID merchant, UUID store, Actor actor) {}

    private Actor actor(UUID merchant, MerchantRole role) {
        UUID userId = UUID.randomUUID();
        String identity = "unit-" + UUID.randomUUID();
        Instant now = Instant.now();
        users.saveAndFlush(new PosUser(userId, identity, role.name(), now));
        memberships.saveAndFlush(new MerchantMembership(
            UUID.randomUUID(), merchant, userId, role, now));
        return new Actor(userId, identity);
    }

    private Scope scope(MerchantRole role) {
        UUID merchantId = UUID.randomUUID(), storeId = UUID.randomUUID();
        Instant now = Instant.now();
        merchants.saveAndFlush(new Merchant(merchantId,
            "UNIT-" + merchantId.toString().substring(0, 8), "Unit Test Merchant", now));
        stores.saveAndFlush(new Store(storeId, merchantId, "UNIT-STORE", "Unit Test Store", now));
        return new Scope(merchantId, storeId, actor(merchantId, role));
    }

    @Test
    void explicitCountMassVolumeAreOnlyUnverifiedAndPagedWithinMerchant() {
        var s = scope(MerchantRole.OWNER);
        var ea = units.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
            "EA", Dimension.COUNT, 0);
        var kg = units.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
            "KG", Dimension.MASS, 3);
        var l = units.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
            "L", Dimension.VOLUME, 3);
        for (var p : java.util.List.of(ea, kg, l)) {
            assertEquals(Status.PROPOSED_UNVERIFIED, p.status());
            assertEquals(s.merchant(), p.merchantId());
            assertEquals(s.store(), p.originStoreId());
            assertEquals(p, units.readProposal(s.actor().verifiedIdentity(),
                s.merchant(), s.store(), p.id()));
            assertEquals(s.actor().userId(), jdbc.queryForObject("""
                SELECT proposed_by FROM pos_internal_unit_definition_proposals
                WHERE id=?
                """, UUID.class, p.id()));
            assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM pos_audit_events
                WHERE merchant_id=? AND store_id=? AND subject_id=?
                  AND action='INTERNAL_UNIT_DEFINITION_PROPOSED'
                """, Integer.class, s.merchant(), s.store(), p.id()));
        }
        var first = units.listProposals(s.actor().verifiedIdentity(),
            s.merchant(), s.store(), 0, 2);
        var second = units.listProposals(s.actor().verifiedIdentity(),
            s.merchant(), s.store(), 1, 2);
        assertEquals(2, first.units().size());
        assertTrue(first.hasNext());
        assertEquals(1, second.units().size());
        assertFalse(second.hasNext());
        assertEquals(3, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_unit_definition_proposals
            WHERE merchant_id=? AND status='PROPOSED_UNVERIFIED'
            """, Integer.class, s.merchant()));
        // There are no source conversions or price/unit activation generated.
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_price_review_proposals
            WHERE merchant_id=?
            """, Integer.class, s.merchant()));
    }

    @Test
    void duplicateWithinMerchantDoesNotReplaceButSecondMerchantMayReuseExactCode() {
        var a = scope(MerchantRole.MANAGER);
        var b = scope(MerchantRole.OWNER);
        units.propose(a.actor().verifiedIdentity(), a.merchant(), a.store(),
            "KG", Dimension.MASS, 3);
        assertThrows(DataIntegrityViolationException.class,
            () -> units.propose(a.actor().verifiedIdentity(), a.merchant(), a.store(),
                "KG", Dimension.COUNT, 0));
        var second = units.propose(b.actor().verifiedIdentity(), b.merchant(), b.store(),
            "KG", Dimension.MASS, 2);
        assertEquals(Status.PROPOSED_UNVERIFIED, second.status());
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_unit_definition_proposals
            WHERE merchant_id=? AND unit_code='KG' AND dimension='MASS'
              AND proposed_fractional_digits=3
            """, Integer.class, a.merchant()));
        assertEquals(1, units.listProposals(a.actor().verifiedIdentity(),
            a.merchant(), a.store(), 0, 50).units().size());
    }

    @Test
    void managerMayProposeButCashierAuditorCannotAndForeignTenantCannotRead() {
        var manager = scope(MerchantRole.MANAGER);
        var cashier = scope(MerchantRole.CASHIER);
        var auditor = scope(MerchantRole.AUDITOR);
        var foreignManager = scope(MerchantRole.MANAGER);
        var p = units.propose(manager.actor().verifiedIdentity(), manager.merchant(),
            manager.store(), "EA", Dimension.COUNT, 0);
        assertThrows(AccessDeniedException.class,
            () -> units.propose(cashier.actor().verifiedIdentity(), cashier.merchant(),
                cashier.store(), "EA", Dimension.COUNT, 0));
        assertThrows(AccessDeniedException.class,
            () -> units.listProposals(auditor.actor().verifiedIdentity(),
                auditor.merchant(), auditor.store(), 0, 10));
        assertThrows(AccessDeniedException.class,
            () -> units.readProposal(cashier.actor().verifiedIdentity(),
                manager.merchant(), manager.store(), p.id()));
        assertThrows(java.util.NoSuchElementException.class,
            () -> units.readProposal(foreignManager.actor().verifiedIdentity(),
                foreignManager.merchant(), foreignManager.store(), p.id()));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_unit_definition_proposals
            WHERE merchant_id=?
            """, Integer.class, cashier.merchant()));
    }

    @Test
    void twoStoresSameMerchantCanReadSharedProposalButNoCrossMerchantScope() {
        var s = scope(MerchantRole.OWNER);
        UUID otherStore = UUID.randomUUID();
        stores.saveAndFlush(new Store(otherStore, s.merchant(),
            "UNIT-STORE-2", "Second Store", Instant.now()));
        var proposal = units.propose(s.actor().verifiedIdentity(), s.merchant(),
            s.store(), "L", Dimension.VOLUME, 3);
        assertEquals(proposal, units.readProposal(s.actor().verifiedIdentity(),
            s.merchant(), otherStore, proposal.id()));
        assertEquals(1, units.listProposals(s.actor().verifiedIdentity(),
            s.merchant(), otherStore, 0, 50).units().size());
    }

    @Test
    void v44DatabaseRejectsForeignStoreMembershipInvalidDimensionPrecisionCodeAndApproval() {
        var s = scope(MerchantRole.OWNER);
        var foreign = scope(MerchantRole.MANAGER);
        String sql = """
            INSERT INTO pos_internal_unit_definition_proposals
            (id,merchant_id,origin_store_id,unit_code,dimension,
             proposed_fractional_digits,proposed_by,status,created_at)
            VALUES (?,?,?,?,?,?,?,?,now())
            """;
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql,
            UUID.randomUUID(), s.merchant(), foreign.store(),
            "EA", "COUNT", 0, s.actor().userId(), "PROPOSED_UNVERIFIED"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql,
            UUID.randomUUID(), s.merchant(), s.store(),
            "EA", "COUNT", 0, foreign.actor().userId(), "PROPOSED_UNVERIFIED"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql,
            UUID.randomUUID(), s.merchant(), s.store(),
            "EA", "AREA", 0, s.actor().userId(), "PROPOSED_UNVERIFIED"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql,
            UUID.randomUUID(), s.merchant(), s.store(),
            "EA", "COUNT", 7, s.actor().userId(), "PROPOSED_UNVERIFIED"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql,
            UUID.randomUUID(), s.merchant(), s.store(),
            "kg", "MASS", 3, s.actor().userId(), "PROPOSED_UNVERIFIED"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql,
            UUID.randomUUID(), s.merchant(), s.store(),
            "EA", "COUNT", 0, s.actor().userId(), "APPROVED"));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_unit_definition_proposals
            WHERE merchant_id=?
            """, Integer.class, s.merchant()));
    }

    @Test
    void auditFailureRollsBackProposalTransaction() {
        var s = scope(MerchantRole.OWNER);
        jdbc.execute("""
            ALTER TABLE pos_audit_events ADD CONSTRAINT ck_unit_proposal_audit_fail
            CHECK (action <> 'INTERNAL_UNIT_DEFINITION_PROPOSED'
                   OR store_id <> '%s'::uuid)
            """.formatted(s.store()));
        try {
            assertThrows(RuntimeException.class,
                () -> units.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
                    "EA", Dimension.COUNT, 0));
        } finally {
            jdbc.execute("""
                ALTER TABLE pos_audit_events DROP CONSTRAINT ck_unit_proposal_audit_fail
                """);
        }
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_unit_definition_proposals
            WHERE merchant_id=?
            """, Integer.class, s.merchant()));
    }

    @Test
    void invalidInputAndPageBoundariesAreFailClosed() {
        var s = scope(MerchantRole.OWNER);
        for (String bad : java.util.List.of("", "ea", " KG", "KG ", "A".repeat(17))) {
            assertThrows(IllegalArgumentException.class,
                () -> units.propose(s.actor().verifiedIdentity(), s.merchant(),
                    s.store(), bad, Dimension.MASS, 3));
        }
        assertThrows(IllegalArgumentException.class,
            () -> units.propose(s.actor().verifiedIdentity(), s.merchant(),
                s.store(), null, Dimension.MASS, 3));
        assertThrows(IllegalArgumentException.class,
            () -> units.propose(s.actor().verifiedIdentity(), s.merchant(),
                s.store(), "EA", null, 0));
        assertThrows(IllegalArgumentException.class,
            () -> units.propose(s.actor().verifiedIdentity(), s.merchant(),
                s.store(), "EA", Dimension.COUNT, -1));
        assertThrows(IllegalArgumentException.class,
            () -> units.propose(s.actor().verifiedIdentity(), s.merchant(),
                s.store(), "EA", Dimension.COUNT, 7));
        assertThrows(IllegalArgumentException.class,
            () -> units.readProposal(s.actor().verifiedIdentity(), s.merchant(),
                s.store(), null));
        assertThrows(IllegalArgumentException.class,
            () -> units.listProposals(s.actor().verifiedIdentity(), s.merchant(),
                s.store(), -1, 10));
        assertThrows(IllegalArgumentException.class,
            () -> units.listProposals(s.actor().verifiedIdentity(), s.merchant(),
                s.store(), 0, 51));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_unit_definition_proposals
            WHERE merchant_id=?
            """, Integer.class, s.merchant()));
    }
}
