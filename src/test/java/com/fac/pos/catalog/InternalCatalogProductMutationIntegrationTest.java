package com.fac.pos.catalog;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.catalog.repository.InternalCatalogBarcodeRepository;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import com.fac.pos.catalog.service.InternalCatalogMasterService;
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
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Real PostgreSQL16 tests for INTERNAL metadata CAS and permanent identity reservation. */
@Testcontainers
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false",
    "fac.pos.catalog.internal-master-enabled=true"
})
class InternalCatalogProductMutationIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired InternalCatalogMasterService catalog;
    @Autowired InternalCatalogProductRepository products;
    @Autowired InternalCatalogBarcodeRepository barcodes;
    @Autowired MerchantRepository merchants;
    @Autowired StoreRepository stores;
    @Autowired PosUserRepository users;
    @Autowired MerchantMembershipRepository memberships;
    @Autowired JdbcTemplate jdbc;

    private record Scope(UUID merchantId, UUID storeId, String verifiedActor) {}

    private Scope scope(MerchantRole role) {
        Instant now = Instant.now();
        UUID merchant = UUID.randomUUID();
        UUID store = UUID.randomUUID();
        UUID user = UUID.randomUUID();
        String verifiedActor = "catalog-mutate-" + UUID.randomUUID();
        merchants.saveAndFlush(new Merchant(
            merchant, "EDIT-" + merchant.toString().substring(0, 8), "Catalog Edit", now));
        stores.saveAndFlush(new Store(store, merchant, "STORE-1", "Edit Test", now));
        users.saveAndFlush(new PosUser(user, verifiedActor, role.name(), now));
        memberships.saveAndFlush(new MerchantMembership(
            UUID.randomUUID(), merchant, user, role, now));
        return new Scope(merchant, store, verifiedActor);
    }

    @Test
    void exactVersionIncrementsAndStaleWriteCannotUndoRename() {
        Scope owner = scope(MerchantRole.OWNER);
        UUID id = catalog.register(owner.verifiedActor(), owner.merchantId(),
            owner.storeId(), "SKU-101", "Elma", "0000123").id();
        var initial = catalog.readAdminProduct(owner.verifiedActor(),
            owner.merchantId(), owner.storeId(), id);
        assertTrue(initial.active());
        assertEquals("Elma", initial.description());
        long previous = initial.version();

        var updated = catalog.renameDescription(owner.verifiedActor(),
            owner.merchantId(), owner.storeId(), id, previous, "Kırmızı Elma");
        assertEquals(previous + 1, updated.version());
        assertEquals("Kırmızı Elma", updated.description());
        assertEquals("SKU-101", updated.sku());
        assertThrows(OptimisticLockingFailureException.class,
            () -> catalog.renameDescription(owner.verifiedActor(), owner.merchantId(),
                owner.storeId(), id, previous, "Bayat Elma"));
        assertThrows(OptimisticLockingFailureException.class,
            () -> catalog.disableProduct(owner.verifiedActor(), owner.merchantId(),
                owner.storeId(), id, previous));
        assertEquals("Kırmızı Elma", catalog.readAdminProduct(owner.verifiedActor(),
            owner.merchantId(), owner.storeId(), id).description());
        assertEquals("0000123", catalog.findByBarcode(owner.verifiedActor(),
            owner.merchantId(), owner.storeId(), "0000123").orElseThrow().barcode());
        assertEquals(1, countAudit(owner.merchantId(), "INTERNAL_CATALOG_PRODUCT_UPDATED"));
        assertEquals(0, countAudit(owner.merchantId(), "INTERNAL_CATALOG_PRODUCT_DISABLED"));
    }

    @Test
    void disablingIsPermanentAndLeavesBarcodeAndSkuReserved() {
        Scope manager = scope(MerchantRole.MANAGER);
        UUID id = catalog.register(manager.verifiedActor(), manager.merchantId(),
            manager.storeId(), "SKU-STOP", "Pasif Ürün", "00000999").id();
        var before = catalog.readAdminProduct(manager.verifiedActor(),
            manager.merchantId(), manager.storeId(), id);
        var disabled = catalog.disableProduct(manager.verifiedActor(),
            manager.merchantId(), manager.storeId(), id, before.version());
        assertFalse(disabled.active());
        assertEquals(before.version() + 1, disabled.version());
        assertFalse(products.findById(id).orElseThrow().isActive());
        assertTrue(catalog.findByBarcode(manager.verifiedActor(),
            manager.merchantId(), manager.storeId(), "00000999").isEmpty());
        assertTrue(catalog.listProducts(manager.verifiedActor(),
            manager.merchantId(), manager.storeId(), 0, 20).products().isEmpty());
        assertThrows(java.util.NoSuchElementException.class,
            () -> catalog.readAdminProduct(manager.verifiedActor(),
                manager.merchantId(), manager.storeId(), id));
        assertThrows(java.util.NoSuchElementException.class,
            () -> catalog.disableProduct(manager.verifiedActor(),
                manager.merchantId(), manager.storeId(), id, disabled.version()));
        assertThrows(DataIntegrityViolationException.class,
            () -> catalog.register(manager.verifiedActor(), manager.merchantId(),
                manager.storeId(), "SKU-NEW", "Başka", "00000999"));
        assertEquals(id, barcodes.findByMerchantIdAndBarcode(
            manager.merchantId(), "00000999").orElseThrow().getProductId());
        assertEquals(1, countAudit(manager.merchantId(), "INTERNAL_CATALOG_PRODUCT_DISABLED"));
    }

    @Test
    void cashierAuditorAndForeignTenantCannotReadEditOrDisableOtherProduct() {
        Scope owner = scope(MerchantRole.OWNER);
        Scope cashier = scope(MerchantRole.CASHIER);
        Scope auditor = scope(MerchantRole.AUDITOR);
        Scope foreign = scope(MerchantRole.OWNER);
        UUID productId = catalog.register(owner.verifiedActor(), owner.merchantId(),
            owner.storeId(), "SKU-PRIVATE", "Özel", "000555").id();
        long version = catalog.readAdminProduct(owner.verifiedActor(),
            owner.merchantId(), owner.storeId(), productId).version();

        assertThrows(AccessDeniedException.class,
            () -> catalog.renameDescription(cashier.verifiedActor(),
                cashier.merchantId(), cashier.storeId(), productId, version, "Sahte"));
        assertThrows(AccessDeniedException.class,
            () -> catalog.disableProduct(auditor.verifiedActor(),
                auditor.merchantId(), auditor.storeId(), productId, version));
        assertThrows(AccessDeniedException.class,
            () -> catalog.readAdminProduct(foreign.verifiedActor(),
                owner.merchantId(), owner.storeId(), productId));
        assertThrows(java.util.NoSuchElementException.class,
            () -> catalog.renameDescription(foreign.verifiedActor(),
                foreign.merchantId(), foreign.storeId(), productId, version, "Sahte"));
        assertEquals("Özel", products.findById(productId).orElseThrow().getDescription());
        assertEquals(0, countAudit(owner.merchantId(), "INTERNAL_CATALOG_PRODUCT_UPDATED"));
        assertEquals(0, countAudit(owner.merchantId(), "INTERNAL_CATALOG_PRODUCT_DISABLED"));
    }

    @Test
    void auditFailureRollsBackAlreadyFlushedProductMutation() {
        Scope owner = scope(MerchantRole.OWNER);
        UUID id = catalog.register(owner.verifiedActor(), owner.merchantId(),
            owner.storeId(), "SKU-AUDIT", "Önce", "00008888").id();
        long previous = catalog.readAdminProduct(owner.verifiedActor(),
            owner.merchantId(), owner.storeId(), id).version();
        // A temporary database constraint forces the audit insert to fail at
        // transaction commit, AFTER the new product row has already flushed.
        jdbc.execute("""
            ALTER TABLE pos_audit_events ADD CONSTRAINT
            ck_catalog_mutation_test_audit_failure
            CHECK (action <> 'INTERNAL_CATALOG_PRODUCT_UPDATED'
                OR subject_id <> '%s'::uuid)
            """.formatted(id));
        try {
            assertThrows(RuntimeException.class,
                () -> catalog.renameDescription(owner.verifiedActor(),
                    owner.merchantId(), owner.storeId(), id, previous, "Sonra"));
        } finally {
            jdbc.execute("""
                ALTER TABLE pos_audit_events DROP CONSTRAINT
                ck_catalog_mutation_test_audit_failure
                """);
        }
        var persisted = catalog.readAdminProduct(owner.verifiedActor(),
            owner.merchantId(), owner.storeId(), id);
        assertEquals("Önce", persisted.description());
        assertEquals(previous, persisted.version());
        assertEquals(0, countAudit(owner.merchantId(), "INTERNAL_CATALOG_PRODUCT_UPDATED"));
    }

    private int countAudit(UUID merchant, String action) {
        Integer count = jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id = ? AND action = ?
            """, Integer.class, merchant, action);
        return count == null ? 0 : count;
    }
}
