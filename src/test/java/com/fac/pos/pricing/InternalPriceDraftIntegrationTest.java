package com.fac.pos.pricing;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.catalog.service.InternalCatalogMasterService;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.pricing.entity.InternalPriceDraft;
import com.fac.pos.pricing.repository.InternalPriceDraftRepository;
import com.fac.pos.pricing.service.InternalPriceDraftService;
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

/**
 * Real PostgreSQL 16 Flyway V37, tenant FK and @Version price DRAFT gates.
 * These records are NOT authoritative prices, taxes, quotes or sale entries.
 */
@Testcontainers
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false",
    "fac.pos.catalog.internal-master-enabled=true",
    "fac.pos.pricing.internal-draft-enabled=true"
})
class InternalPriceDraftIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired InternalCatalogMasterService catalog;
    @Autowired InternalPriceDraftService priceDrafts;
    @Autowired InternalPriceDraftRepository drafts;
    @Autowired MerchantRepository merchants;
    @Autowired StoreRepository stores;
    @Autowired PosUserRepository users;
    @Autowired MerchantMembershipRepository memberships;
    @Autowired JdbcTemplate jdbc;

    private record Scope(UUID merchantId, UUID storeId, String actor) {}

    private Scope scope(MerchantRole role) {
        var now = Instant.now();
        UUID merchantId = UUID.randomUUID(), storeId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String actor = "draft-price-" + UUID.randomUUID();
        merchants.saveAndFlush(new Merchant(merchantId, "DRAFT-" +
            merchantId.toString().substring(0, 8), "Draft Only", now));
        stores.saveAndFlush(new Store(
            storeId, merchantId, "STORE-1", "Price Draft Store", now));
        users.saveAndFlush(new PosUser(userId, actor, role.name(), now));
        memberships.saveAndFlush(new MerchantMembership(
            UUID.randomUUID(), merchantId, userId, role, now));
        return new Scope(merchantId, storeId, actor);
    }

    private UUID product(Scope scope, String sku, String barcode) {
        return catalog.register(scope.actor(), scope.merchantId(),
            scope.storeId(), sku, "Elma", barcode).id();
    }

    private int auditCount(Scope scope, UUID draftId, String action) {
        return jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id = ? AND store_id = ? AND subject_id = ?
              AND action = ?
            """, Integer.class, scope.merchantId(), scope.storeId(),
                draftId, action);
    }

    @Test
    void exactIntegerPriceDraftWithExplicitCurrencyAndCASNeverIssuesCheckoutPrice() {
        Scope manager = scope(MerchantRole.MANAGER);
        UUID product = product(manager, "SKU-PRICE", "0000123456");
        var draft = priceDrafts.createDraft(manager.actor(), manager.merchantId(),
            manager.storeId(), product, "TRY", 2, 12_000L);
        assertEquals(InternalPriceDraft.State.DRAFT, draft.state());
        assertEquals(0L, draft.version());
        assertEquals("TRY", draft.currencyCode());
        assertEquals(2, draft.minorDigits());
        assertEquals(12_000L, draft.unitPriceMinor());
        assertEquals(product, draft.productId());
        assertEquals(12_000L, priceDrafts.readDraft(manager.actor(),
            manager.merchantId(), manager.storeId(), draft.id()).unitPriceMinor());
        assertEquals(1, auditCount(manager, draft.id(), "INTERNAL_PRICE_DRAFT_CREATED"));

        var revised = priceDrafts.reviseDraft(manager.actor(), manager.merchantId(),
            manager.storeId(), draft.id(), draft.version(), 15_500L);
        assertEquals(1L, revised.version());
        assertEquals(15_500L, revised.unitPriceMinor());
        assertEquals(1, auditCount(manager, draft.id(), "INTERNAL_PRICE_DRAFT_REVISED"));
        assertThrows(OptimisticLockingFailureException.class,
            () -> priceDrafts.reviseDraft(manager.actor(), manager.merchantId(),
                manager.storeId(), draft.id(), draft.version(), 99_999L));
        assertEquals(15_500L, drafts.findById(draft.id()).orElseThrow()
            .getUnitPriceMinor());
        assertEquals(1, auditCount(manager, draft.id(), "INTERNAL_PRICE_DRAFT_REVISED"));
        assertEquals("DRAFT", jdbc.queryForObject(
            "SELECT state FROM pos_internal_price_drafts WHERE id = ?",
            String.class, draft.id()));
    }

    @Test
    void lastRepresentableVersionRemainsReadableAndCannotWrapOrAudit() {
        Scope owner = scope(MerchantRole.OWNER);
        UUID product = product(owner, "SKU-FINAL", "000002223");
        var draft = priceDrafts.createDraft(owner.actor(), owner.merchantId(),
            owner.storeId(), product, "TRY", 2, 12000);
        jdbc.update("UPDATE pos_internal_price_drafts SET row_version = ? WHERE id = ?",
            Long.MAX_VALUE - 1, draft.id());
        var last = priceDrafts.reviseDraft(owner.actor(), owner.merchantId(), owner.storeId(),
            draft.id(), Long.MAX_VALUE - 1, 15000);
        assertEquals(Long.MAX_VALUE, last.version());
        assertEquals(last, priceDrafts.readDraftForProduct(owner.actor(), owner.merchantId(),
            owner.storeId(), product, "TRY"));
        assertThrows(OptimisticLockingFailureException.class, () ->
            priceDrafts.reviseDraft(owner.actor(), owner.merchantId(), owner.storeId(),
                draft.id(), Long.MAX_VALUE, 17000));
        assertEquals(last, priceDrafts.readDraft(owner.actor(), owner.merchantId(), owner.storeId(), draft.id()));
        assertEquals(1, auditCount(owner, draft.id(), "INTERNAL_PRICE_DRAFT_REVISED"));
    }

    @Test
    void activeStoreScopedUniquenessAllowsAnotherStoreButNoHiddenOverwrite() {
        Scope owner = scope(MerchantRole.OWNER);
        UUID product = product(owner, "SKU-SCOPED", "000002222");
        var original = priceDrafts.createDraft(owner.actor(), owner.merchantId(),
            owner.storeId(), product, "TRY", 2, 9_999);
        assertThrows(DataIntegrityViolationException.class, () ->
            priceDrafts.createDraft(owner.actor(), owner.merchantId(),
                owner.storeId(), product, "TRY", 2, 10_000));
        var anotherStore = new Store(UUID.randomUUID(), owner.merchantId(),
            "STORE-2", "Other Store", Instant.now());
        stores.saveAndFlush(anotherStore);
        var second = priceDrafts.createDraft(owner.actor(), owner.merchantId(),
            anotherStore.getId(), product, "TRY", 2, 8_888);
        assertNotEquals(original.id(), second.id());
        assertEquals(9_999L, priceDrafts.readDraft(owner.actor(), owner.merchantId(),
            owner.storeId(), original.id()).unitPriceMinor());
        assertThrows(java.util.NoSuchElementException.class, () ->
            priceDrafts.readDraft(owner.actor(), owner.merchantId(),
                anotherStore.getId(), original.id()));
    }

    @Test
    void foreignMerchantAndUnauthorizedStaffCannotAccessDraftIdentity() {
        Scope owner = scope(MerchantRole.OWNER);
        Scope outsider = scope(MerchantRole.OWNER);
        Scope cashier = scope(MerchantRole.CASHIER);
        Scope auditor = scope(MerchantRole.AUDITOR);
        UUID productId = product(owner, "SKU-PRIVATE", "00000991");
        var draft = priceDrafts.createDraft(owner.actor(), owner.merchantId(),
            owner.storeId(), productId, "TRY", 2, 500);
        assertThrows(AccessDeniedException.class, () ->
            priceDrafts.readDraft(outsider.actor(), owner.merchantId(),
                owner.storeId(), draft.id()));
        assertThrows(AccessDeniedException.class, () ->
            priceDrafts.createDraft(cashier.actor(), cashier.merchantId(),
                cashier.storeId(), productId, "TRY", 2, 500));
        assertThrows(AccessDeniedException.class, () ->
            priceDrafts.readDraft(auditor.actor(), auditor.merchantId(),
                auditor.storeId(), draft.id()));
        assertThrows(java.util.NoSuchElementException.class, () ->
            priceDrafts.readDraft(outsider.actor(), outsider.merchantId(),
                outsider.storeId(), draft.id()));
        assertThrows(java.util.NoSuchElementException.class, () ->
            priceDrafts.createDraft(outsider.actor(), outsider.merchantId(),
                outsider.storeId(), productId, "TRY", 2, 500));
        assertEquals(0, auditCount(owner, draft.id(), "INTERNAL_PRICE_DRAFT_REVISED"));
    }

    @Test
    void databaseTenantConstraintsForbidCrossMerchantStoreAndProduct() {
        Scope owner = scope(MerchantRole.OWNER);
        Scope foreign = scope(MerchantRole.OWNER);
        UUID ownerProduct = product(owner, "SKU-TENANT-A", "0000000991");
        UUID foreignProduct = product(foreign, "SKU-TENANT-B", "0000000992");
        for (UUID[] pair : new UUID[][]{
                {foreign.storeId(), ownerProduct},
                {owner.storeId(), foreignProduct}}) {
            assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.update("""
                    INSERT INTO pos_internal_price_drafts (
                      id,merchant_id,store_id,product_id,currency_code,minor_digits,
                      unit_price_minor,state,row_version,created_at,updated_at
                    ) VALUES (?,?,?,?,?,?,?,'DRAFT',0,now(),now())
                    """, UUID.randomUUID(), owner.merchantId(), pair[0], pair[1],
                        "TRY", 2, 1_000L));
        }
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update("""
                INSERT INTO pos_internal_price_drafts (
                  id,merchant_id,store_id,product_id,currency_code,minor_digits,
                  unit_price_minor,state,row_version,created_at,updated_at
                ) VALUES (?,?,?,?,?,?,?,'ACTIVE',0,now(),now())
                """, UUID.randomUUID(), owner.merchantId(), owner.storeId(),
                    ownerProduct, "TRY", 2, 1_000L));
        assertEquals(0, jdbc.queryForObject(
            "SELECT count(*) FROM pos_internal_price_drafts WHERE merchant_id = ?",
            Integer.class, owner.merchantId()));
    }

    @Test
    void inactiveCatalogProductCannotHaveDraftReadOrRevisionOrNewDraft() {
        Scope owner = scope(MerchantRole.OWNER);
        UUID productId = product(owner, "SKU-INACTIVE", "000008889");
        var draft = priceDrafts.createDraft(owner.actor(), owner.merchantId(),
            owner.storeId(), productId, "TRY", 2, 120);
        jdbc.update("UPDATE pos_internal_catalog_products SET active=false WHERE id=?",
            productId);
        assertThrows(java.util.NoSuchElementException.class, () ->
            priceDrafts.readDraft(owner.actor(), owner.merchantId(),
                owner.storeId(), draft.id()));
        assertThrows(java.util.NoSuchElementException.class, () ->
            priceDrafts.reviseDraft(owner.actor(), owner.merchantId(),
                owner.storeId(), draft.id(), draft.version(), 180));
        assertThrows(java.util.NoSuchElementException.class, () ->
            priceDrafts.createDraft(owner.actor(), owner.merchantId(),
                owner.storeId(), productId, "EUR", 2, 180));
        assertEquals(0, auditCount(owner, draft.id(), "INTERNAL_PRICE_DRAFT_REVISED"));
    }

    @Test
    void failedAuditRollsBackFlushedDraftAmountAndVersion() {
        Scope owner = scope(MerchantRole.OWNER);
        UUID productId = product(owner, "SKU-AUDIT", "000008888");
        var draft = priceDrafts.createDraft(owner.actor(), owner.merchantId(),
            owner.storeId(), productId, "TRY", 2, 200);
        // Constrain only THIS draft, not existing valid audit events from other tests.
        jdbc.execute("""
            ALTER TABLE pos_audit_events ADD CONSTRAINT
              ck_price_draft_test_audit_failure
            CHECK (action <> 'INTERNAL_PRICE_DRAFT_REVISED'
                   OR subject_id <> '%s'::uuid)
            """.formatted(draft.id()));
        try {
            assertThrows(RuntimeException.class, () ->
                priceDrafts.reviseDraft(owner.actor(), owner.merchantId(),
                    owner.storeId(), draft.id(), draft.version(), 600));
        } finally {
            jdbc.execute("""
                ALTER TABLE pos_audit_events DROP CONSTRAINT
                ck_price_draft_test_audit_failure
                """);
        }
        var persisted = priceDrafts.readDraft(owner.actor(), owner.merchantId(),
            owner.storeId(), draft.id());
        assertEquals(200L, persisted.unitPriceMinor());
        assertEquals(draft.version(), persisted.version());
        assertEquals(0, auditCount(owner, draft.id(), "INTERNAL_PRICE_DRAFT_REVISED"));
    }
}
