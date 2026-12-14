package com.fac.pos.inventory;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.aes.identitylogin.core.model.IdentityStatus;
import com.aes.identitylogin.core.model.LoginIdentity;
import com.aes.identitylogin.core.model.LoginSession;
import com.aes.identitylogin.core.model.SessionStatus;
import com.aes.identitylogin.core.model.TokenIssuance;
import com.aes.identitylogin.core.port.IdentityStore;
import com.aes.identitylogin.core.port.LoginSessionStore;
import com.aes.identitylogin.core.port.TokenService;

import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.catalog.entity.InternalCatalogProduct;
import com.fac.pos.catalog.entity.InternalUnitDefinitionProposal;
import com.fac.pos.catalog.entity.InternalUnitDefinitionProposal.Dimension;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import com.fac.pos.catalog.repository.InternalUnitDefinitionProposalRepository;
import com.fac.pos.inventory.entity.InternalStockCountProposal;
import com.fac.pos.inventory.service.InternalStockCountProposalService;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.store.entity.Store;
import com.fac.pos.store.repository.StoreRepository;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import java.time.Instant;
import java.sql.SQLException;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * V47: verifies real PostgreSQL tenant/store FKs and immutable unverified
 * observations. No live stock balance or checkout authority is exercised.
 */
@Testcontainers
@AutoConfigureMockMvc
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false",
    "fac.pos.inventory.stock-count-proposal-enabled=true"
})
class InternalStockCountProposalIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired InternalStockCountProposalService counts;
    @Autowired InternalCatalogProductRepository products;
    @Autowired InternalUnitDefinitionProposalRepository units;
    @Autowired MerchantRepository merchants;
    @Autowired StoreRepository stores;
    @Autowired PosUserRepository users;
    @Autowired MerchantMembershipRepository memberships;
    @Autowired JdbcTemplate jdbc;
    @Autowired DataSource dataSource;
    @Autowired MockMvc mvc;
    @Autowired IdentityStore identities;
    @Autowired LoginSessionStore sessions;
    @Autowired TokenService tokens;

    private record Scope(UUID merchant, UUID store, UUID user, String identity) {}

    private Scope scope(MerchantRole role) {
        UUID merchant = UUID.randomUUID(), store = UUID.randomUUID();
        UUID user = UUID.randomUUID();
        Instant now = Instant.now();
        String identity = "stock-count-" + UUID.randomUUID();
        merchants.saveAndFlush(new Merchant(merchant,
            "COUNT-" + merchant.toString().substring(0, 8), "Stock Proposal Merchant", now));
        stores.saveAndFlush(new Store(store, merchant, "COUNT-STORE", "Count Store", now));
        users.saveAndFlush(new PosUser(user, identity, role.name(), now));
        memberships.saveAndFlush(new MerchantMembership(
            UUID.randomUUID(), merchant, user, role, now));
        return new Scope(merchant, store, user, identity);
    }

    private UUID product(Scope scope) {
        UUID id = UUID.randomUUID();
        products.saveAndFlush(new InternalCatalogProduct(id, scope.merchant(),
            "SKU-" + id.toString().substring(0, 8), "Count Observation Item", Instant.now()));
        return id;
    }

    private UUID unit(Scope scope) {
        UUID id = UUID.randomUUID();
        units.saveAndFlush(new InternalUnitDefinitionProposal(id, scope.merchant(),
            scope.store(), "EA", Dimension.COUNT, 0, scope.user(), Instant.now()));
        return id;
    }

    @Test
    void sameStoreCanAppendDistinctObservationsButOtherStoreAndMerchantCannotSeeThem() {
        var owner = scope(MerchantRole.OWNER);
        UUID product = product(owner), unit = unit(owner);
        var zero = counts.propose(owner.identity(), owner.merchant(), owner.store(),
            product, unit, 0);
        var more = counts.propose(owner.identity(), owner.merchant(), owner.store(),
            product, unit, 18);
        assertNotEquals(zero.id(), more.id());
        assertEquals(InternalStockCountProposal.Status.PROPOSED_UNVERIFIED, zero.status());
        assertEquals(18, more.quantityAtoms());
        assertEquals(zero, counts.read(owner.identity(), owner.merchant(),
            owner.store(), zero.id()));
        assertEquals(2, counts.list(owner.identity(), owner.merchant(),
            owner.store(), 0, 50).observations().size());

        UUID sibling = UUID.randomUUID();
        stores.saveAndFlush(new Store(sibling, owner.merchant(),
            "COUNT-STORE-2", "Sibling Store", Instant.now()));
        assertThrows(NoSuchElementException.class, () ->
            counts.read(owner.identity(), owner.merchant(), sibling, zero.id()));
        assertTrue(counts.list(owner.identity(), owner.merchant(),
            sibling, 0, 50).observations().isEmpty());

        var other = scope(MerchantRole.OWNER);
        assertThrows(NoSuchElementException.class, () ->
            counts.read(other.identity(), other.merchant(), other.store(), zero.id()));
        assertEquals(2, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_count_proposals
            WHERE merchant_id=? AND store_id=? AND status='PROPOSED_UNVERIFIED'
            """, Integer.class, owner.merchant(), owner.store()));
        assertEquals(2, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id=? AND store_id=?
            AND action='INTERNAL_STOCK_COUNT_PROPOSED'
            """, Integer.class, owner.merchant(), owner.store()));
    }

    @Test
    void cashierIsDeniedAndCannotWriteUnverifiedCount() {
        var cashier = scope(MerchantRole.CASHIER);
        assertThrows(AccessDeniedException.class, () ->
            counts.propose(cashier.identity(), cashier.merchant(), cashier.store(),
                UUID.randomUUID(), UUID.randomUUID(), 3));
        assertThrows(AccessDeniedException.class, () ->
            counts.list(cashier.identity(), cashier.merchant(), cashier.store(), 0, 10));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_count_proposals WHERE merchant_id=?
            """, Integer.class, cashier.merchant()));
    }

    @Test
    void v47RejectsCrossTenantForeignReferencesAndNegativeQuantityAtDatabaseLevel() {
        var owner = scope(MerchantRole.MANAGER);
        var foreign = scope(MerchantRole.OWNER);
        UUID localProduct = product(owner), localUnit = unit(owner);
        UUID foreignProduct = product(foreign), foreignUnit = unit(foreign);
        String sql = """
            INSERT INTO pos_internal_stock_count_proposals
            (id, merchant_id, store_id, product_id, unit_proposal_id,
             quantity_atoms, observed_by, status, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, 'PROPOSED_UNVERIFIED', now())
            """;
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(sql, UUID.randomUUID(), owner.merchant(), owner.store(),
                foreignProduct, localUnit, 5L, owner.user()));
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(sql, UUID.randomUUID(), owner.merchant(), owner.store(),
                localProduct, foreignUnit, 5L, owner.user()));
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(sql, UUID.randomUUID(), owner.merchant(), foreign.store(),
                localProduct, localUnit, 5L, owner.user()));
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(sql, UUID.randomUUID(), owner.merchant(), owner.store(),
                localProduct, localUnit, -1L, owner.user()));
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(sql, UUID.randomUUID(), owner.merchant(), owner.store(),
                localProduct, localUnit, InternalStockCountProposal.MAX_QUANTITY_ATOMS + 1,
                owner.user()));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_count_proposals WHERE merchant_id=?
            """, Integer.class, owner.merchant()));
    }
    @Test
    void exactStoreUnverifiedComparisonIsReadOnlyAndNeverAuthorizesAvailability() {
        var owner = scope(MerchantRole.OWNER);
        UUID product = product(owner), unit = unit(owner);
        var from = counts.propose(owner.identity(), owner.merchant(), owner.store(),
            product, unit, 30L);
        var to = counts.propose(owner.identity(), owner.merchant(), owner.store(),
            product, unit, 4L);
        var comparison = counts.compare(owner.identity(), owner.merchant(), owner.store(),
            from.id(), to.id());
        assertEquals(-26L, comparison.deltaCountAtoms());
        assertEquals(30L, comparison.fromCountAtoms());
        assertEquals(4L, comparison.toCountAtoms());
        assertEquals(product, comparison.productId());
        assertEquals(unit, comparison.unitProposalId());
        assertEquals(InternalStockCountProposalService.ComparisonStatus.COMPARISON_ONLY_UNVERIFIED,
            comparison.status());
        assertEquals(26L, counts.compare(owner.identity(), owner.merchant(),
            owner.store(), to.id(), from.id()).deltaCountAtoms());
        UUID siblingStore = UUID.randomUUID();
        stores.saveAndFlush(new Store(siblingStore, owner.merchant(),
            "COMPARE-SIBLING", "Compare Sibling", Instant.now()));
        assertThrows(NoSuchElementException.class, () ->
            counts.compare(owner.identity(), owner.merchant(), siblingStore,
                from.id(), to.id()));
        var other = scope(MerchantRole.OWNER);
        assertThrows(NoSuchElementException.class, () ->
            counts.compare(other.identity(), other.merchant(), other.store(),
                from.id(), to.id()));
        assertEquals(2, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_count_proposals
            WHERE merchant_id=? AND store_id=?
            """, Integer.class, owner.merchant(), owner.store()));
        assertEquals(2, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id=? AND store_id=?
            AND action='INTERNAL_STOCK_COUNT_PROPOSED'
            """, Integer.class, owner.merchant(), owner.store()));
    }

    @Test
    void comparisonRejectsDifferentProductsAndManagerOnlyScope() {
        var owner = scope(MerchantRole.OWNER);
        UUID unit = unit(owner), productA = product(owner), productB = product(owner);
        var from = counts.propose(owner.identity(), owner.merchant(), owner.store(),
            productA, unit, 1);
        var otherProduct = counts.propose(owner.identity(), owner.merchant(), owner.store(),
            productB, unit, 10);
        assertThrows(NoSuchElementException.class, () ->
            counts.compare(owner.identity(), owner.merchant(), owner.store(),
                from.id(), otherProduct.id()));
        var cashier = scope(MerchantRole.CASHIER);
        assertThrows(AccessDeniedException.class, () ->
            counts.compare(cashier.identity(), cashier.merchant(), cashier.store(),
                from.id(), otherProduct.id()));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_count_proposals
            WHERE merchant_id=? AND store_id=?
            """, Integer.class, cashier.merchant(), cashier.store()));
    }


    /** Test-only real verified JWT session, not a production device/token claim. */
    private String bearer(Scope scope) {
        Instant now = Instant.now();
        identities.save(new LoginIdentity(scope.identity(), IdentityStatus.ACTIVE,
            now, now, null, Map.of()));
        String sessionId = UUID.randomUUID().toString();
        sessions.save(new LoginSession(sessionId, scope.identity(), "test-user",
            "PASSWORD", List.of(), "ANDROID", "JUnit", "127.0.0.1",
            SessionStatus.ACTIVE, now, now, now.plusSeconds(3600), null, Map.of()));
        return tokens.issueTokens(new TokenIssuance(
            scope.identity(), sessionId, "test-user", "PASSWORD", List.of()))
            .accessToken();
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
            compareGet(String jwt, UUID merchant, UUID store, UUID fromId, UUID toId) {
        return get("/api/v1/internal-stock-count-proposals/compare")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
            .param("merchantId", merchant.toString())
            .param("storeId", store.toString())
            .param("fromId", fromId.toString())
            .param("toId", toId.toString());
    }

    @Test
    void realJwtOwnerAndManagerSeeOnlyReadOnlySignedUnverifiedCountDifference()
            throws Exception {
        for (MerchantRole role : new MerchantRole[] {
                MerchantRole.OWNER, MerchantRole.MANAGER}) {
            var manager = scope(role);
            UUID productId = product(manager), unitId = unit(manager);
            var before = counts.propose(manager.identity(), manager.merchant(),
                manager.store(), productId, unitId, 30L);
            var after = counts.propose(manager.identity(), manager.merchant(),
                manager.store(), productId, unitId, 4L);
            String jwt = bearer(manager);
            mvc.perform(compareGet(jwt, manager.merchant(), manager.store(),
                    before.id(), after.id()).header("X-Identity-Id", "forged-admin"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.merchantId")
                    .value(manager.merchant().toString()))
                .andExpect(jsonPath("$.storeId")
                    .value(manager.store().toString()))
                .andExpect(jsonPath("$.productId").value(productId.toString()))
                .andExpect(jsonPath("$.unitProposalId").value(unitId.toString()))
                .andExpect(jsonPath("$.fromId").value(before.id().toString()))
                .andExpect(jsonPath("$.toId").value(after.id().toString()))
                .andExpect(jsonPath("$.fromCountAtoms").value(30))
                .andExpect(jsonPath("$.toCountAtoms").value(4))
                .andExpect(jsonPath("$.deltaCountAtoms").value(-26))
                .andExpect(jsonPath("$.status").value("COMPARISON_ONLY_UNVERIFIED"))
                .andExpect(jsonPath("$.availableStock").doesNotExist())
                .andExpect(jsonPath("$.stockBalance").doesNotExist())
                .andExpect(jsonPath("$.reservedQuantity").doesNotExist())
                .andExpect(jsonPath("$.price").doesNotExist())
                .andExpect(jsonPath("$.approvedUnit").doesNotExist())
                .andExpect(jsonPath("$.sale").doesNotExist())
                .andExpect(jsonPath("$.payment").doesNotExist());
            mvc.perform(compareGet(jwt, manager.merchant(), manager.store(),
                    after.id(), before.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deltaCountAtoms").value(26));
            assertEquals(2, jdbc.queryForObject("""
                SELECT count(*) FROM pos_internal_stock_count_proposals
                WHERE merchant_id=? AND store_id=?
                """, Integer.class, manager.merchant(), manager.store()));
            assertEquals(2, jdbc.queryForObject("""
                SELECT count(*) FROM pos_audit_events
                WHERE merchant_id=? AND store_id=?
                AND action='INTERNAL_STOCK_COUNT_PROPOSED'
                """, Integer.class, manager.merchant(), manager.store()));
        }
    }

    @Test
    void signedJwtCannotBorrowOtherStoreMerchantOrCashierPrivileges()
            throws Exception {
        var owner = scope(MerchantRole.OWNER);
        UUID productId = product(owner), unitId = unit(owner);
        var a = counts.propose(owner.identity(), owner.merchant(), owner.store(),
            productId, unitId, 1);
        var b = counts.propose(owner.identity(), owner.merchant(), owner.store(),
            productId, unitId, 100);
        String ownerJwt = bearer(owner);
        var sibling = UUID.randomUUID();
        stores.saveAndFlush(new Store(sibling, owner.merchant(),
            "COMPARE-HTTP-SIBLING", "HTTP Sibling", Instant.now()));
        mvc.perform(compareGet(ownerJwt, owner.merchant(), sibling, a.id(), b.id()))
            .andExpect(status().isNotFound());
        var unrelated = scope(MerchantRole.OWNER);
        mvc.perform(compareGet(bearer(unrelated), owner.merchant(), owner.store(),
                a.id(), b.id()))
            .andExpect(status().isForbidden());
        mvc.perform(compareGet(bearer(unrelated), unrelated.merchant(),
                unrelated.store(), a.id(), b.id()))
            .andExpect(status().isNotFound());
        for (MerchantRole role : new MerchantRole[]{
                MerchantRole.CASHIER, MerchantRole.AUDITOR}) {
            var rejected = scope(role);
            mvc.perform(compareGet(bearer(rejected), owner.merchant(), owner.store(),
                    a.id(), b.id()).header("X-Identity-Id", owner.identity()))
                .andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/v1/internal-stock-count-proposals/compare")
                .header("X-Identity-Id", owner.identity())
                .param("merchantId", owner.merchant().toString())
                .param("storeId", owner.store().toString())
                .param("fromId", a.id().toString())
                .param("toId", b.id().toString()))
            .andExpect(status().isUnauthorized());
        assertEquals(2, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_count_proposals
            WHERE merchant_id=? AND store_id=?
            """, Integer.class, owner.merchant(), owner.store()));
    }

    @Test
    void malformedDuplicateOrIncompatibleCountsCannotBeTurnedIntoInventory()
            throws Exception {
        var owner = scope(MerchantRole.OWNER);
        UUID productA = product(owner), productB = product(owner), unitId = unit(owner);
        // V44 enforces UNIQUE (merchant_id, unit_code); the first proposal
        // uses EA. A distinct proposed-unit identity must use another code.
        UUID otherUnitId = UUID.randomUUID();
        units.saveAndFlush(new InternalUnitDefinitionProposal(otherUnitId,
            owner.merchant(), owner.store(), "BOX", Dimension.COUNT,
            0, owner.user(), Instant.now()));
        var before = counts.propose(owner.identity(), owner.merchant(), owner.store(),
            productA, unitId, 10);
        var otherProduct = counts.propose(owner.identity(), owner.merchant(), owner.store(),
            productB, unitId, 10);
        var otherUnit = counts.propose(owner.identity(), owner.merchant(), owner.store(),
            productA, otherUnitId, 10);
        String jwt = bearer(owner);
        mvc.perform(compareGet(jwt, owner.merchant(), owner.store(),
                before.id(), before.id()))
            .andExpect(status().isBadRequest());
        mvc.perform(compareGet(jwt, owner.merchant(), owner.store(),
                before.id(), otherProduct.id()))
            .andExpect(status().isNotFound());
        mvc.perform(compareGet(jwt, owner.merchant(), owner.store(),
                before.id(), otherUnit.id()))
            .andExpect(status().isNotFound());
        mvc.perform(compareGet(jwt, owner.merchant(), owner.store(),
                before.id(), UUID.randomUUID()))
            .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/internal-stock-count-proposals/compare")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                .param("merchantId", owner.merchant().toString())
                .param("storeId", owner.store().toString())
                .param("fromId", "NOT-A-UUID")
                .param("toId", otherProduct.id().toString()))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/internal-stock-count-proposals/compare")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt))
            .andExpect(status().isForbidden());
        assertEquals(3, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_count_proposals
            WHERE merchant_id=? AND store_id=?
            """, Integer.class, owner.merchant(), owner.store()));
        assertEquals(3, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id=? AND store_id=?
            AND action='INTERNAL_STOCK_COUNT_PROPOSED'
            """, Integer.class, owner.merchant(), owner.store()));
    }

    @Test
    void v54CandidateEvidenceIsScopedUniqueAppendOnlyAndNeverCountedAsStock() {
        var owner = scope(MerchantRole.OWNER);
        var foreign = scope(MerchantRole.OWNER);
        UUID ownProduct = product(owner), ownUnit = unit(owner);
        UUID foreignProduct = product(foreign), foreignUnit = unit(foreign);
        UUID requestId = UUID.randomUUID();
        String insert = """
            INSERT INTO pos_internal_stock_candidate_events
              (request_id, merchant_id, store_id, product_id, unit_proposal_id,
               candidate_version, kind, quantity_atoms, status, recorded_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'SIMULATION_ONLY_UNVERIFIED', now())
            """;
        jdbc.update(insert, requestId, owner.merchant(), owner.store(),
            ownProduct, ownUnit, 1L, "RECEIVE", 10L);
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_candidate_events
            WHERE merchant_id=? AND store_id=? AND product_id=?
            AND status='SIMULATION_ONLY_UNVERIFIED'
            """, Integer.class, owner.merchant(), owner.store(), ownProduct));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_count_proposals
            WHERE merchant_id=? AND store_id=?
            """, Integer.class, owner.merchant(), owner.store()));

        // Independent request IDs cannot collide on the same candidate revision.
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(insert, UUID.randomUUID(), owner.merchant(), owner.store(),
                ownProduct, ownUnit, 1L, "RESERVE", 2L));
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(insert, requestId, owner.merchant(), owner.store(),
                ownProduct, ownUnit, 2L, "RECEIVE", 2L));

        // A merchant/store scoped FK prevents cross-tenant fake inventory.
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(insert, UUID.randomUUID(), owner.merchant(), owner.store(),
                foreignProduct, ownUnit, 2L, "RECEIVE", 2L));
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(insert, UUID.randomUUID(), owner.merchant(), owner.store(),
                ownProduct, foreignUnit, 2L, "RECEIVE", 2L));
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(insert, UUID.randomUUID(), owner.merchant(), foreign.store(),
                ownProduct, ownUnit, 2L, "RECEIVE", 2L));

        for (long atoms : new long[]{0L, -1L, 1_000_000_000_001L}) {
            assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.update(insert, UUID.randomUUID(), owner.merchant(), owner.store(),
                    ownProduct, ownUnit, 2L, "RECEIVE", atoms));
        }
        for (long version : new long[]{0L, -1L, 1_000_000_000_001L}) {
            assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.update(insert, UUID.randomUUID(), owner.merchant(), owner.store(),
                    ownProduct, ownUnit, version, "RECEIVE", 1L));
        }
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(insert, UUID.randomUUID(), owner.merchant(), owner.store(),
                ownProduct, ownUnit, 2L, "APPROVED_STOCK", 1L));
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update("""
                UPDATE pos_internal_stock_candidate_events SET quantity_atoms=11
                WHERE request_id=?
                """, requestId));
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update("DELETE FROM pos_internal_stock_candidate_events WHERE request_id=?",
                requestId));
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.execute("TRUNCATE pos_internal_stock_candidate_events"));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_candidate_events
            WHERE request_id=?
            """, Integer.class, requestId));
    }

    @Test
    void v55CandidateEvidenceRequiresContiguousRevisionsPerExactStoreProductAndUnit() {
        var owner = scope(MerchantRole.OWNER);
        UUID productId = product(owner), unitId = unit(owner);
        UUID siblingStore = UUID.randomUUID();
        stores.saveAndFlush(new Store(siblingStore, owner.merchant(),
            "CANDIDATE-SIBLING", "Candidate Sibling", Instant.now()));

        String insert = """
            INSERT INTO pos_internal_stock_candidate_events
              (request_id, merchant_id, store_id, product_id, unit_proposal_id,
               candidate_version, kind, quantity_atoms, status, recorded_at)
            VALUES (?, ?, ?, ?, ?, ?, 'RECEIVE', 1,
                    'SIMULATION_ONLY_UNVERIFIED', now())
            """;

        // A fresh scope must begin at 1; no invented opening revision.
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(insert, UUID.randomUUID(), owner.merchant(), owner.store(),
                productId, unitId, 2L));
        jdbc.update(insert, UUID.randomUUID(), owner.merchant(), owner.store(),
            productId, unitId, 1L);
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(insert, UUID.randomUUID(), owner.merchant(), owner.store(),
                productId, unitId, 3L));
        jdbc.update(insert, UUID.randomUUID(), owner.merchant(), owner.store(),
            productId, unitId, 2L);

        // Sibling store has an independent sequence on the same product/unit.
        jdbc.update(insert, UUID.randomUUID(), owner.merchant(), siblingStore,
            productId, unitId, 1L);
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(insert, UUID.randomUUID(), owner.merchant(), siblingStore,
                productId, unitId, 3L));

        assertEquals(2, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_candidate_events
            WHERE merchant_id=? AND store_id=? AND product_id=? AND unit_proposal_id=?
            """, Integer.class, owner.merchant(), owner.store(), productId, unitId));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_candidate_events
            WHERE merchant_id=? AND store_id=? AND product_id=? AND unit_proposal_id=?
            """, Integer.class, owner.merchant(), siblingStore, productId, unitId));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_count_proposals
            WHERE merchant_id=? AND store_id=?
            """, Integer.class, owner.merchant(), owner.store()));
    }

    @Test
    void v55ConcurrentCandidateInsertSameScopeAndRevisionAllowsExactlyOneCommit()
            throws Exception {
        var owner = scope(MerchantRole.OWNER);
        UUID productId = product(owner), unitId = unit(owner);
        String insert = """
            INSERT INTO pos_internal_stock_candidate_events
              (request_id, merchant_id, store_id, product_id, unit_proposal_id,
               candidate_version, kind, quantity_atoms, status, recorded_at)
            VALUES (?, ?, ?, ?, ?, 1, 'RECEIVE', 1,
                    'SIMULATION_ONLY_UNVERIFIED', now())
            """;
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch ready = new CountDownLatch(2);
        Callable<Boolean> writer = () -> {
            try (var connection = dataSource.getConnection();
                 var statement = connection.prepareStatement(insert)) {
                statement.setObject(1, UUID.randomUUID());
                statement.setObject(2, owner.merchant());
                statement.setObject(3, owner.store());
                statement.setObject(4, productId);
                statement.setObject(5, unitId);
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Candidate race did not start");
                }
                try {
                    return statement.executeUpdate() == 1;
                } catch (SQLException rejected) {
                    // Either the V55 revision guard or V54 unique key must deny
                    // the loser. Any unrelated SQL error remains a test failure.
                    if ("23514".equals(rejected.getSQLState())
                            || "23505".equals(rejected.getSQLState())) {
                        return false;
                    }
                    throw rejected;
                }
            }
        };

        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(writer);
            var second = executor.submit(writer);
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            int accepted = (first.get(20, TimeUnit.SECONDS) ? 1 : 0)
                + (second.get(20, TimeUnit.SECONDS) ? 1 : 0);
            assertEquals(1, accepted);
            assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM pos_internal_stock_candidate_events
                WHERE merchant_id=? AND store_id=? AND product_id=?
                  AND unit_proposal_id=? AND candidate_version=1
                """, Integer.class, owner.merchant(), owner.store(), productId, unitId));
            assertEquals(0, jdbc.queryForObject("""
                SELECT count(*) FROM pos_internal_stock_count_proposals
                WHERE merchant_id=? AND store_id=?
                """, Integer.class, owner.merchant(), owner.store()));
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }
    }



    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
            historyGet(String jwt, UUID merchant, UUID store) {
        return get("/api/v1/internal-stock-count-proposals")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
            .param("merchantId", merchant.toString())
            .param("storeId", store.toString());
    }

    @Test
    void exactDimensionFilterPaginatesMatchingRowsAndNeverCrossesStoreOrMerchant()
            throws Exception {
        var owner = scope(MerchantRole.OWNER);
        UUID productId = product(owner), otherProduct = product(owner), unitId = unit(owner);
        UUID otherUnit = UUID.randomUUID();
        units.saveAndFlush(new InternalUnitDefinitionProposal(otherUnit,
            owner.merchant(), owner.store(), "BOX", Dimension.COUNT,
            0, owner.user(), Instant.now()));
        var first = counts.propose(owner.identity(), owner.merchant(), owner.store(),
            productId, unitId, 11);
        counts.propose(owner.identity(), owner.merchant(), owner.store(), otherProduct, unitId, 12);
        var second = counts.propose(owner.identity(), owner.merchant(), owner.store(),
            productId, unitId, 22);
        counts.propose(owner.identity(), owner.merchant(), owner.store(), productId, otherUnit, 33);
        // Read the persisted order to exercise the same tie-breaking semantics
        // without mutating immutable history or relying on wall-clock resolution.
        var ordered = jdbc.queryForList("""
            SELECT id FROM pos_internal_stock_count_proposals
            WHERE merchant_id=? AND store_id=? AND product_id=? AND unit_proposal_id=?
            ORDER BY created_at DESC, id DESC
            """, UUID.class, owner.merchant(), owner.store(), productId, unitId);
        assertEquals(java.util.Set.of(first.id(), second.id()), java.util.Set.copyOf(ordered));
        String jwt = bearer(owner);
        for (int page = 0; page < 2; page++) {
            UUID expected = ordered.get(page);
            mvc.perform(historyGet(jwt, owner.merchant(), owner.store())
                    .param("productId", productId.toString())
                    .param("unitProposalId", unitId.toString())
                    .param("page", Integer.toString(page)).param("limit", "1"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("X-POS-Stock-History-Filter", "exact-product-unit-v1"))
                .andExpect(jsonPath("$.hasNext").value(page == 0))
                .andExpect(jsonPath("$.observations.length()").value(1))
                .andExpect(jsonPath("$.observations[0].id").value(expected.toString()))
                .andExpect(jsonPath("$.observations[0].status").value("PROPOSED_UNVERIFIED"));
        }
        mvc.perform(historyGet(jwt, owner.merchant(), owner.store()))
            .andExpect(status().isOk())
            .andExpect(header().doesNotExist("X-POS-Stock-History-Filter"))
            .andExpect(jsonPath("$.observations.length()").value(4));
        var sibling = UUID.randomUUID();
        stores.saveAndFlush(new Store(sibling, owner.merchant(),
            "FILTER-SIBLING", "Filter Sibling", Instant.now()));
        counts.propose(owner.identity(), owner.merchant(), sibling, productId, unitId, 44);
        mvc.perform(historyGet(jwt, owner.merchant(), sibling)
                .param("productId", productId.toString()).param("unitProposalId", unitId.toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.observations.length()").value(1))
            .andExpect(jsonPath("$.observations[0].quantityAtoms").value(44));
        var foreign = scope(MerchantRole.OWNER);
        String foreignJwt = bearer(foreign);
        mvc.perform(historyGet(foreignJwt, foreign.merchant(), foreign.store())
                .param("productId", productId.toString()).param("unitProposalId", unitId.toString()))
            .andExpect(status().isOk())
            .andExpect(header().string("X-POS-Stock-History-Filter", "exact-product-unit-v1"))
            .andExpect(jsonPath("$.observations.length()").value(0));
        mvc.perform(historyGet(foreignJwt, owner.merchant(), owner.store())
                .param("productId", productId.toString()).param("unitProposalId", unitId.toString()))
            .andExpect(status().isForbidden())
            .andExpect(header().doesNotExist("X-POS-Stock-History-Filter"));
        mvc.perform(historyGet(jwt, owner.merchant(), owner.store())
                .param("productId", productId.toString()))
            .andExpect(status().isBadRequest())
            .andExpect(header().doesNotExist("X-POS-Stock-History-Filter"));
        mvc.perform(historyGet(jwt, owner.merchant(), owner.store())
                .param("productId", "").param("unitProposalId", ""))
            .andExpect(status().isBadRequest())
            .andExpect(header().doesNotExist("X-POS-Stock-History-Filter"));
        mvc.perform(historyGet(jwt, owner.merchant(), owner.store())
                .param("productId", productId.toString()).param("unitProposalId", "1-1-1-1-1"))
            .andExpect(status().isBadRequest())
            .andExpect(header().doesNotExist("X-POS-Stock-History-Filter"));
        assertEquals(4, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id=? AND store_id=?
            AND action='INTERNAL_STOCK_COUNT_PROPOSED'
            """, Integer.class, owner.merchant(), owner.store()));
    }


    @Test
    void v63DimensionHistoryIndexPreservesBothReadPathsAndExactTimestampTies() {
        String definition = jdbc.queryForObject("""
            SELECT pg_get_indexdef(indexrelid)
            FROM pg_index
            WHERE indrelid='pos_internal_stock_count_proposals'::regclass
              AND indexrelid='idx_internal_stock_count_dimension_history'::regclass
              AND indisvalid AND indisready AND NOT indisunique
            """, String.class);
        assertNotNull(definition);
        assertTrue(definition.contains("USING btree (merchant_id, store_id, product_id, "
            + "unit_proposal_id, status, created_at DESC, id DESC)"), definition);
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pg_index
            WHERE indrelid='pos_internal_stock_count_proposals'::regclass
              AND indexrelid='idx_internal_stock_count_store_history'::regclass
              AND indisvalid AND indisready
            """, Integer.class));

        var owner = scope(MerchantRole.MANAGER);
        UUID productId = product(owner), otherProduct = product(owner), unitId = unit(owner);
        UUID otherUnit = UUID.randomUUID();
        units.saveAndFlush(new InternalUnitDefinitionProposal(otherUnit,
            owner.merchant(), owner.store(), "BOX", Dimension.COUNT,
            0, owner.user(), Instant.now()));
        UUID sibling = UUID.randomUUID();
        stores.saveAndFlush(new Store(sibling, owner.merchant(),
            "INDEX-SIBLING", "Index sibling", Instant.now()));
        var foreign = scope(MerchantRole.OWNER);
        UUID foreignProduct = product(foreign), foreignUnit = unit(foreign);

        // Insert synthetic historical fixtures at controlled timestamps. No
        // mutation of an existing observation or production stock is involved.
        String insert = """
            INSERT INTO pos_internal_stock_count_proposals
              (id, merchant_id, store_id, product_id, unit_proposal_id,
               quantity_atoms, observed_by, status, created_at)
            VALUES (?, ?, ?, ?, ?, 1, ?, 'PROPOSED_UNVERIFIED', ?)
            """;
        Instant at = Instant.parse("2026-01-01T00:00:00Z");
        var tie = java.sql.Timestamp.from(at);
        UUID low = UUID.randomUUID(), high = UUID.randomUUID();
        // PostgreSQL orders UUIDs lexicographically by bytes.
        if (low.toString().compareTo(high.toString()) > 0) {
            UUID swap = low; low = high; high = swap;
        }
        UUID newest = UUID.randomUUID();
        for (UUID id : List.of(low, high)) {
            assertEquals(1, jdbc.update(insert, id, owner.merchant(), owner.store(),
                productId, unitId, owner.user(), tie));
        }
        var later = java.sql.Timestamp.from(at.plusSeconds(1));
        assertEquals(1, jdbc.update(insert, newest, owner.merchant(), owner.store(),
            productId, unitId, owner.user(), later));
        assertEquals(1, jdbc.update(insert, UUID.randomUUID(), owner.merchant(), owner.store(),
            otherProduct, unitId, owner.user(), later));
        assertEquals(1, jdbc.update(insert, UUID.randomUUID(), owner.merchant(), owner.store(),
            productId, otherUnit, owner.user(), later));
        assertEquals(1, jdbc.update(insert, UUID.randomUUID(), owner.merchant(), sibling,
            productId, unitId, owner.user(), later));
        assertEquals(1, jdbc.update(insert, UUID.randomUUID(), foreign.merchant(), foreign.store(),
            foreignProduct, foreignUnit, foreign.user(), later));

        var first = counts.listByDimension(owner.identity(), owner.merchant(), owner.store(),
            productId, unitId, 0, 2);
        assertEquals(List.of(newest, high), first.observations().stream()
            .map(InternalStockCountProposalService.Receipt::id).toList());
        assertTrue(first.hasNext());
        var second = counts.listByDimension(owner.identity(), owner.merchant(), owner.store(),
            productId, unitId, 1, 2);
        assertEquals(List.of(low), second.observations().stream()
            .map(InternalStockCountProposalService.Receipt::id).toList());
        assertFalse(second.hasNext());
        assertEquals(5, counts.list(owner.identity(), owner.merchant(), owner.store(),
            0, 20).observations().size());
        assertEquals(1, counts.listByDimension(owner.identity(), owner.merchant(), sibling,
            productId, unitId, 0, 20).observations().size());
        assertTrue(counts.listByDimension(foreign.identity(), foreign.merchant(), foreign.store(),
            productId, unitId, 0, 20).observations().isEmpty());
    }
}
