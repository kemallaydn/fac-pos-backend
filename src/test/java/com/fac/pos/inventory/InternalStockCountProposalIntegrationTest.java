package com.fac.pos.inventory;

import static org.junit.jupiter.api.Assertions.*;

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

/**
 * V47: verifies real PostgreSQL tenant/store FKs and immutable unverified
 * observations. No live stock balance or checkout authority is exercised.
 */
@Testcontainers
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


}
