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
    "fac.pos.catalog.internal-unit-proposal-enabled=true",
    "fac.pos.catalog.internal-unit-conversion-proposal-enabled=true"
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
    @Autowired com.fac.pos.catalog.service.InternalUnitConversionCandidateService conversions;
    @Autowired MerchantRepository merchants;
    @Autowired StoreRepository stores;
    @Autowired PosUserRepository users;
    @Autowired MerchantMembershipRepository memberships;
    @Autowired JdbcTemplate jdbc;
    @Autowired javax.sql.DataSource dataSource;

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

    private static int pgUuidCompare(UUID left, UUID right) {
        int most = Long.compareUnsigned(left.getMostSignificantBits(), right.getMostSignificantBits());
        return most != 0 ? most : Long.compareUnsigned(
            left.getLeastSignificantBits(), right.getLeastSignificantBits());
    }

    @Test
    void v45AcceptsExplicitRatioButRejectsReverseDuplicateAndForeignTenant() {
        var s = scope(MerchantRole.OWNER);
        var other = scope(MerchantRole.OWNER);
        var a = units.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
            "KG", Dimension.MASS, 3);
        var b = units.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
            "G", Dimension.MASS, 0);
        var foreign = units.propose(other.actor().verifiedIdentity(), other.merchant(),
            other.store(), "G", Dimension.MASS, 0);
        var converted = conversions.propose(s.actor().verifiedIdentity(),
            s.merchant(), s.store(), a.id(), b.id(), 1000, 1);
        assertEquals(com.fac.pos.catalog.entity.InternalUnitConversionCandidate.Status.PROPOSED_UNVERIFIED,
            converted.status());
        assertEquals(converted, conversions.read(s.actor().verifiedIdentity(),
            s.merchant(), s.store(), converted.id()));
        assertEquals(1, conversions.list(s.actor().verifiedIdentity(),
            s.merchant(), s.store(), 0, 10).candidates().size());
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id=? AND subject_id=? AND action='INTERNAL_UNIT_CONVERSION_PROPOSED'
            """, Integer.class, s.merchant(), converted.id()));
        assertThrows(IllegalArgumentException.class, () ->
            conversions.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
                b.id(), a.id(), 1, 1000));
        assertThrows(java.util.NoSuchElementException.class, () ->
            conversions.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
                a.id(), foreign.id(), 1000, 1));
        assertThrows(java.util.NoSuchElementException.class, () ->
            conversions.read(other.actor().verifiedIdentity(), other.merchant(),
                other.store(), converted.id()));
    }

    @Test
    void v45RejectsMismatchedDimensionAndInvalidSqlReferences() {
        var s = scope(MerchantRole.OWNER);
        var other = scope(MerchantRole.OWNER);
        var kg = units.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
            "KG", Dimension.MASS, 3);
        var ea = units.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
            "EA", Dimension.COUNT, 0);
        var foreign = units.propose(other.actor().verifiedIdentity(), other.merchant(),
            other.store(), "KG", Dimension.MASS, 3);
        assertThrows(IllegalArgumentException.class, () ->
            conversions.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
                kg.id(), ea.id(), 1, 1));
        assertThrows(IllegalArgumentException.class, () ->
            conversions.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
                kg.id(), kg.id(), 1, 1));
        assertThrows(IllegalArgumentException.class, () ->
            conversions.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
                kg.id(), ea.id(), 2, 4));
        UUID lower = pgUuidCompare(kg.id(), foreign.id()) < 0 ? kg.id() : foreign.id();
        UUID upper = lower.equals(kg.id()) ? foreign.id() : kg.id();
        String insert = """
            INSERT INTO pos_internal_unit_conversion_candidates
            (id,merchant_id,origin_store_id,lower_unit_id,upper_unit_id,
             numerator,denominator,proposed_by,status,created_at)
            VALUES (?,?,?,?,?,?,?,?,?,now())
            """;
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(insert,
            UUID.randomUUID(), s.merchant(), s.store(), lower, upper, 1, 1,
            s.actor().userId(), "PROPOSED_UNVERIFIED"));
        UUID pairLower = pgUuidCompare(kg.id(), ea.id()) < 0 ? kg.id() : ea.id();
        UUID pairUpper = pairLower.equals(kg.id()) ? ea.id() : kg.id();
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(insert,
            UUID.randomUUID(), s.merchant(), s.store(), pairLower, pairUpper, 0, 1,
            s.actor().userId(), "PROPOSED_UNVERIFIED"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(insert,
            UUID.randomUUID(), s.merchant(), s.store(), pairLower, pairUpper, 1, 1,
            s.actor().userId(), "APPROVED"));
    }

    @Test
    void v45RejectsBothConsistentAndConflictingGraphCycles() {
        var s = scope(MerchantRole.OWNER);
        var a = units.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
            "X", Dimension.MASS, 0);
        var b = units.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
            "Y", Dimension.MASS, 0);
        var c = units.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
            "Z", Dimension.MASS, 0);
        conversions.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
            a.id(), b.id(), 2, 1);
        conversions.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
            b.id(), c.id(), 3, 1);
        // Both 6/1 (consistent) and 5/1 (inconsistent) are refused as loops.
        for (int ratio : new int[] {5, 6}) {
            assertThrows(IllegalArgumentException.class, () ->
                conversions.propose(s.actor().verifiedIdentity(), s.merchant(),
                    s.store(), a.id(), c.id(), ratio, 1));
        }
        assertEquals(2, conversions.list(s.actor().verifiedIdentity(),
            s.merchant(), s.store(), 0, 50).candidates().size());
    }

    @Test
    void v45AccessDeniedForCashierAndAuditFailureRollsBack() {
        var owner = scope(MerchantRole.OWNER);
        var cashier = scope(MerchantRole.CASHIER);
        var a = units.propose(owner.actor().verifiedIdentity(), owner.merchant(), owner.store(),
            "A", Dimension.COUNT, 0);
        var b = units.propose(owner.actor().verifiedIdentity(), owner.merchant(), owner.store(),
            "B", Dimension.COUNT, 0);
        assertThrows(AccessDeniedException.class, () ->
            conversions.propose(cashier.actor().verifiedIdentity(), owner.merchant(),
                owner.store(), a.id(), b.id(), 1, 1));
        assertThrows(AccessDeniedException.class, () ->
            conversions.list(cashier.actor().verifiedIdentity(), cashier.merchant(),
                cashier.store(), 0, 10));
        jdbc.execute("""
            ALTER TABLE pos_audit_events ADD CONSTRAINT ck_unit_conversion_audit_fail
            CHECK (action <> 'INTERNAL_UNIT_CONVERSION_PROPOSED'
                   OR store_id <> '%s'::uuid)
            """.formatted(owner.store()));
        try {
            assertThrows(RuntimeException.class, () ->
                conversions.propose(owner.actor().verifiedIdentity(), owner.merchant(),
                    owner.store(), a.id(), b.id(), 1, 1));
        } finally {
            jdbc.execute("""
                ALTER TABLE pos_audit_events DROP CONSTRAINT ck_unit_conversion_audit_fail
                """);
        }
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_unit_conversion_candidates WHERE merchant_id=?
            """, Integer.class, owner.merchant()));
    }


    @Test
    void v45ConcurrentGraphWritesCannotCreateTriangle() throws Exception {
        var s = scope(MerchantRole.OWNER);
        var secondManager = actor(s.merchant(), MerchantRole.MANAGER);
        var a = units.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
            "CONCA", Dimension.COUNT, 0);
        var b = units.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
            "CONCB", Dimension.COUNT, 0);
        var c = units.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
            "CONCC", Dimension.COUNT, 0);
        conversions.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
            a.id(), b.id(), 2, 1);
        // With only A-B recorded, both A-C and B-C are individually valid.
        // They must not BOTH commit; the second would create a 3-edge cycle.
        var ready = new java.util.concurrent.CountDownLatch(2);
        var go = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.ExecutorService pool =
            java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<Boolean> left = () -> {
                ready.countDown();
                if (!go.await(20, java.util.concurrent.TimeUnit.SECONDS))
                    throw new AssertionError("Concurrent test start timeout");
                try {
                    conversions.propose(s.actor().verifiedIdentity(),
                        s.merchant(), s.store(), a.id(), c.id(), 3, 1);
                    return true;
                } catch (IllegalArgumentException expectedCycle) {
                    return false;
                }
            };
            java.util.concurrent.Callable<Boolean> right = () -> {
                ready.countDown();
                if (!go.await(20, java.util.concurrent.TimeUnit.SECONDS))
                    throw new AssertionError("Concurrent test start timeout");
                try {
                    conversions.propose(secondManager.verifiedIdentity(),
                        s.merchant(), s.store(), b.id(), c.id(), 5, 1);
                    return true;
                } catch (IllegalArgumentException expectedCycle) {
                    return false;
                }
            };
            var first = pool.submit(left);
            var second = pool.submit(right);
            assertTrue(ready.await(20, java.util.concurrent.TimeUnit.SECONDS));
            go.countDown();
            boolean firstAccepted = first.get(30, java.util.concurrent.TimeUnit.SECONDS);
            boolean secondAccepted = second.get(30, java.util.concurrent.TimeUnit.SECONDS);
            assertNotEquals(firstAccepted, secondAccepted,
                "Exactly one concurrent graph insertion may commit");
            assertEquals(2, conversions.list(s.actor().verifiedIdentity(),
                s.merchant(), s.store(), 0, 50).candidates().size());
            assertEquals(2, jdbc.queryForObject("""
                SELECT count(*) FROM pos_audit_events
                WHERE merchant_id=? AND action='INTERNAL_UNIT_CONVERSION_PROPOSED'
                """, Integer.class, s.merchant()));
            assertEquals(2, jdbc.queryForObject("""
                SELECT count(*) FROM pos_internal_unit_conversion_candidates
                WHERE merchant_id=? AND status='PROPOSED_UNVERIFIED'
                """, Integer.class, s.merchant()));
        } finally {
            go.countDown();
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(20, java.util.concurrent.TimeUnit.SECONDS));
        }
    }


    @Test
    void waitingConversionCannotUseManagerAuthorityAfterCommittedDemotion() throws Exception {
        var s = scope(MerchantRole.OWNER);
        var manager = actor(s.merchant(), MerchantRole.MANAGER);
        var first = units.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
            "ROLE_A", Dimension.COUNT, 0);
        var second = units.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
            "ROLE_B", Dimension.COUNT, 0);
        var executor = java.util.concurrent.Executors.newSingleThreadExecutor();
        try (var writer = dataSource.getConnection()) {
            writer.setAutoCommit(false);
            try {
                // Same merchant lock as authorized OwnerMembershipService.
                // Synthetic fixture only; no real user permissions are changed.
                try (var lock = writer.prepareStatement("SELECT id FROM pos_merchants WHERE id=? FOR UPDATE")) {
                    lock.setObject(1, s.merchant());
                    try (var rows = lock.executeQuery()) { assertTrue(rows.next()); }
                }
                var writing = executor.submit(() -> {
                    try {
                        conversions.propose(manager.verifiedIdentity(), s.merchant(), s.store(),
                            first.id(), second.id(), 2, 1);
                        return true;
                    } catch (org.springframework.security.access.AccessDeniedException denied) {
                        return false;
                    }
                });
                boolean blocked = false;
                long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(10);
                try (var waiting = writer.prepareStatement("""
                    SELECT EXISTS (SELECT 1 FROM pg_stat_activity a
                        WHERE pg_backend_pid()=ANY(pg_blocking_pids(a.pid)))
                    """)) {
                    do {
                        try (var rows = waiting.executeQuery()) {
                            assertTrue(rows.next());
                            blocked = rows.getBoolean(1);
                        }
                        if (!blocked) Thread.sleep(25);
                    } while (!blocked && !writing.isDone() && System.nanoTime() < deadline);
                }
                assertTrue(blocked, "Conversion writer reached merchant row lock after initial admission");
                try (var demotion = writer.prepareStatement("""
                    UPDATE pos_merchant_memberships SET role='AUDITOR',
                        updated_at=clock_timestamp() WHERE merchant_id=? AND user_id=?
                    """)) {
                    demotion.setObject(1, s.merchant());
                    demotion.setObject(2, manager.userId());
                    assertEquals(1, demotion.executeUpdate());
                }
                writer.commit();
                assertFalse(writing.get(20, java.util.concurrent.TimeUnit.SECONDS),
                    "Stale manager must not create a conversion candidate");
            } finally {
                writer.rollback();
            }
        } finally {
            executor.shutdownNow();
        }
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_unit_conversion_candidates WHERE merchant_id=?
            """, Integer.class, s.merchant()));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id=? AND action='INTERNAL_UNIT_CONVERSION_PROPOSED'
            """, Integer.class, s.merchant()));
    }

    @Test
    void v46DatabaseRejectsNonReducedRawSqlAndPreservesCanonicalRatio() {
        var s = scope(MerchantRole.OWNER);
        var a = units.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
            "GCD_A", Dimension.COUNT, 0);
        var b = units.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
            "GCD_B", Dimension.COUNT, 0);
        var c = units.propose(s.actor().verifiedIdentity(), s.merchant(), s.store(),
            "GCD_C", Dimension.COUNT, 0);

        UUID firstLow = pgUuidCompare(a.id(), b.id()) < 0 ? a.id() : b.id();
        UUID firstHigh = firstLow.equals(a.id()) ? b.id() : a.id();
        String insert = """
            INSERT INTO pos_internal_unit_conversion_candidates
            (id,merchant_id,origin_store_id,lower_unit_id,upper_unit_id,
             numerator,denominator,proposed_by,status,created_at)
            VALUES (?,?,?,?,?,?,?,?,?,now())
            """;
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(insert,
            UUID.randomUUID(), s.merchant(), s.store(), firstLow, firstHigh,
            2L, 4L, s.actor().userId(), "PROPOSED_UNVERIFIED"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(insert,
            UUID.randomUUID(), s.merchant(), s.store(), firstLow, firstHigh,
            999999999999L, 999999999999L, s.actor().userId(), "PROPOSED_UNVERIFIED"));

        UUID acceptedId = UUID.randomUUID();
        assertEquals(1, jdbc.update(insert,
            acceptedId, s.merchant(), s.store(), firstLow, firstHigh,
            2L, 3L, s.actor().userId(), "PROPOSED_UNVERIFIED"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
            UPDATE pos_internal_unit_conversion_candidates
            SET numerator=4, denominator=6 WHERE id=? AND merchant_id=?
            """, acceptedId, s.merchant()));
        assertEquals(2L, jdbc.queryForObject("""
            SELECT numerator FROM pos_internal_unit_conversion_candidates WHERE id=?
            """, Long.class, acceptedId));
        assertEquals(3L, jdbc.queryForObject("""
            SELECT denominator FROM pos_internal_unit_conversion_candidates WHERE id=?
            """, Long.class, acceptedId));

        UUID secondLow = pgUuidCompare(a.id(), c.id()) < 0 ? a.id() : c.id();
        UUID secondHigh = secondLow.equals(a.id()) ? c.id() : a.id();
        assertEquals(1, jdbc.update(insert,
            UUID.randomUUID(), s.merchant(), s.store(), secondLow, secondHigh,
            1_000_000_000_000L, 1L, s.actor().userId(), "PROPOSED_UNVERIFIED"));

        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pg_constraint
            WHERE conname='ck_unit_conversion_reduced'
              AND contype='c' AND convalidated
              AND pg_get_constraintdef(oid) LIKE '%gcd(%'
            """, Integer.class));
        assertEquals(2, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_unit_conversion_candidates
            WHERE merchant_id=? AND status='PROPOSED_UNVERIFIED'
            """, Integer.class, s.merchant()));
        // This schema-only test does not grant graph/approval authority
        // to callers that bypass the default-OFF application service.
    }

}
