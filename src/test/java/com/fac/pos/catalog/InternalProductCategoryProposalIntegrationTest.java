package com.fac.pos.catalog;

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
import com.fac.pos.catalog.entity.InternalCategoryProposal;
import com.fac.pos.catalog.entity.InternalProductCategoryProposal;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import com.fac.pos.catalog.service.InternalProductCategoryProposalService;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.store.entity.Store;
import com.fac.pos.store.repository.StoreRepository;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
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
 * Flyway V48: merchant-scoped unverified category identity and product mapping.
 * No financial price, inventory balance or checkout authority is exercised.
 */
@Testcontainers
@AutoConfigureMockMvc
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false",
    "fac.pos.catalog.internal-category-proposal-enabled=true"
})
class InternalProductCategoryProposalIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired InternalProductCategoryProposalService categories;
    @Autowired MerchantRepository merchants;
    @Autowired StoreRepository stores;
    @Autowired PosUserRepository users;
    @Autowired MerchantMembershipRepository memberships;
    @Autowired InternalCatalogProductRepository products;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired IdentityStore identities;
    @Autowired LoginSessionStore sessions;
    @Autowired TokenService tokens;

    private record Scope(UUID merchant, UUID store, UUID actor, String identity) {}

    private Scope scope(MerchantRole role) {
        UUID merchant = UUID.randomUUID(), store = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        Instant now = Instant.now();
        String identity = "cat-proposal-" + UUID.randomUUID();
        merchants.saveAndFlush(new Merchant(merchant,
            "CATP-" + merchant.toString().substring(0, 8), "Catalog Category Test", now));
        stores.saveAndFlush(new Store(store, merchant, "STORE-A", "First Store", now));
        users.saveAndFlush(new PosUser(actor, identity, role.name(), now));
        memberships.saveAndFlush(new MerchantMembership(
            UUID.randomUUID(), merchant, actor, role, now));
        return new Scope(merchant, store, actor, identity);
    }

    private String bearer(Scope owner) {
        Instant now = Instant.now();
        identities.save(new LoginIdentity(owner.identity(), IdentityStatus.ACTIVE,
            now, now, null, Map.of()));
        String sessionId = UUID.randomUUID().toString();
        sessions.save(new LoginSession(sessionId, owner.identity(), "test-user", "PASSWORD",
            List.of(), "ANDROID", "JUnit", "127.0.0.1", SessionStatus.ACTIVE,
            now, now, now.plusSeconds(3600), null, Map.of()));
        return tokens.issueTokens(new TokenIssuance(owner.identity(), sessionId,
            "test-user", "PASSWORD", List.of())).accessToken();
    }

    private UUID product(Scope owner) {
        UUID productId = UUID.randomUUID();
        products.saveAndFlush(new InternalCatalogProduct(productId,
            owner.merchant(), "SKU-" + productId.toString().substring(0, 8),
            "Unpriced catalog product", Instant.now()));
        return productId;
    }

    @Test
    void twoAuthorizedStoresShareMerchantTaxonomyWithoutCrossMerchantRead() {
        var owner = scope(MerchantRole.OWNER);
        UUID product = product(owner);
        var drinks = categories.proposeCategory(owner.identity(), owner.merchant(),
            owner.store(), "DRINKS", "Drinks and Water");
        var link = categories.proposeProductCategory(owner.identity(), owner.merchant(),
            owner.store(), product, drinks.id());
        assertEquals(InternalCategoryProposal.Status.PROPOSED_UNVERIFIED, drinks.status());
        assertEquals(InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED, link.status());

        UUID siblingStore = UUID.randomUUID();
        stores.saveAndFlush(new Store(siblingStore, owner.merchant(),
            "STORE-B", "Second Store", Instant.now()));
        var siblingCategories = categories.listCategories(owner.identity(),
            owner.merchant(), siblingStore, 0, 20);
        assertEquals(1, siblingCategories.categories().size());
        assertEquals(drinks.id(), siblingCategories.categories().getFirst().id());
        var siblingLinks = categories.listProductCategories(owner.identity(),
            owner.merchant(), siblingStore, product, 0, 20);
        assertEquals(1, siblingLinks.assignments().size());
        assertEquals(link.id(), siblingLinks.assignments().getFirst().id());

        var foreign = scope(MerchantRole.OWNER);
        assertTrue(categories.listCategories(foreign.identity(),
            foreign.merchant(), foreign.store(), 0, 20).categories().isEmpty());
        assertTrue(categories.listProductCategories(foreign.identity(),
            foreign.merchant(), foreign.store(), product, 0, 20).assignments().isEmpty());
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id=? AND store_id=? AND action='INTERNAL_CATEGORY_PROPOSED'
            """, Integer.class, owner.merchant(), owner.store()));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id=? AND store_id=? AND action='INTERNAL_PRODUCT_CATEGORY_PROPOSED'
            """, Integer.class, owner.merchant(), owner.store()));
    }

    @Test
    void duplicateCategoryCodesAndProductPairsFailClosed() {
        var owner = scope(MerchantRole.MANAGER);
        UUID product = product(owner);
        var category = categories.proposeCategory(owner.identity(), owner.merchant(),
            owner.store(), "FOOD", "Food");
        assertThrows(DataIntegrityViolationException.class, () ->
            categories.proposeCategory(owner.identity(), owner.merchant(),
                owner.store(), "FOOD", "Not a replacement"));
        categories.proposeProductCategory(owner.identity(), owner.merchant(),
            owner.store(), product, category.id());
        assertThrows(DataIntegrityViolationException.class, () ->
            categories.proposeProductCategory(owner.identity(), owner.merchant(),
                owner.store(), product, category.id()));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_category_proposals
            WHERE merchant_id=? AND category_code='FOOD'
            """, Integer.class, owner.merchant()));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_product_category_proposals
            WHERE merchant_id=? AND product_id=?
            """, Integer.class, owner.merchant(), product));
    }

    @Test
    void cashierCannotProposeOrListMerchantTaxonomy() {
        var cashier = scope(MerchantRole.CASHIER);
        assertThrows(AccessDeniedException.class, () ->
            categories.proposeCategory(cashier.identity(), cashier.merchant(),
                cashier.store(), "FOOD", "Food"));
        assertThrows(AccessDeniedException.class, () ->
            categories.proposeProductCategory(cashier.identity(), cashier.merchant(),
                cashier.store(), UUID.randomUUID(), UUID.randomUUID()));
        assertThrows(AccessDeniedException.class, () ->
            categories.listCategories(cashier.identity(), cashier.merchant(),
                cashier.store(), 0, 20));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_category_proposals WHERE merchant_id=?
            """, Integer.class, cashier.merchant()));
    }

    @Test
    void v48DatabaseRejectsCrossTenantReferencesInvalidCodesAndApproval() {
        var owner = scope(MerchantRole.OWNER);
        var foreign = scope(MerchantRole.OWNER);
        UUID localProduct = product(owner), foreignProduct = product(foreign);
        var localCategory = categories.proposeCategory(owner.identity(),
            owner.merchant(), owner.store(), "DRY", "Dry Goods");
        var foreignCategory = categories.proposeCategory(foreign.identity(),
            foreign.merchant(), foreign.store(), "DRY", "Foreign Dry Goods");

        String assignment = """
            INSERT INTO pos_internal_product_category_proposals
            (id, merchant_id, origin_store_id, product_id, category_id,
             proposed_by, status, created_at)
            VALUES (?, ?, ?, ?, ?, ?, 'PROPOSED_UNVERIFIED', now())
            """;
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(assignment, UUID.randomUUID(), owner.merchant(), owner.store(),
                foreignProduct, localCategory.id(), owner.actor()));
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(assignment, UUID.randomUUID(), owner.merchant(), owner.store(),
                localProduct, foreignCategory.id(), owner.actor()));
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(assignment, UUID.randomUUID(), owner.merchant(), foreign.store(),
                localProduct, localCategory.id(), owner.actor()));

        String category = """
            INSERT INTO pos_internal_category_proposals
            (id, merchant_id, origin_store_id, category_code, display_name,
             proposed_by, status, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, now())
            """;
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(category, UUID.randomUUID(), owner.merchant(), owner.store(),
                "bad code", "Bad", owner.actor(), "PROPOSED_UNVERIFIED"));
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(category, UUID.randomUUID(), owner.merchant(), owner.store(),
                "MORE", "More", owner.actor(), "APPROVED"));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_product_category_proposals
            WHERE merchant_id=?
            """, Integer.class, owner.merchant()));
    }

    @Test
    void categoryReverseReadIsMerchantScopedPagedAndSkipsInactiveBeforePagination() {
        var owner = scope(MerchantRole.OWNER);
        var foreign = scope(MerchantRole.OWNER);
        var cashier = scope(MerchantRole.CASHIER);
        UUID p1 = product(owner), p2 = product(owner), p3 = product(owner);
        var category = categories.proposeCategory(owner.identity(), owner.merchant(),
            owner.store(), "FOOD", "Foods");
        var other = categories.proposeCategory(owner.identity(), owner.merchant(),
            owner.store(), "DRINKS", "Drinks");
        categories.proposeProductCategory(owner.identity(), owner.merchant(),
            owner.store(), p1, category.id());
        categories.proposeProductCategory(owner.identity(), owner.merchant(),
            owner.store(), p2, category.id());
        categories.proposeProductCategory(owner.identity(), owner.merchant(),
            owner.store(), p3, category.id());
        categories.proposeProductCategory(owner.identity(), owner.merchant(),
            owner.store(), p1, other.id());

        var inactive = products.findByIdAndMerchantIdAndActiveTrue(p2, owner.merchant())
            .orElseThrow();
        inactive.disable(Instant.now());
        products.saveAndFlush(inactive);

        var first = categories.listProposedCategoryProducts(owner.identity(),
            owner.merchant(), owner.store(), category.id(), 0, 1);
        var next = categories.listProposedCategoryProducts(owner.identity(),
            owner.merchant(), owner.store(), category.id(), 1, 1);
        assertEquals(InternalCategoryProposal.Status.PROPOSED_UNVERIFIED, first.status());
        assertEquals(1, first.products().size());
        assertEquals(1, next.products().size());
        assertTrue(first.hasNext());
        assertFalse(next.hasNext());
        var visible = java.util.Set.of(first.products().getFirst().productId(),
            next.products().getFirst().productId());
        assertEquals(java.util.Set.of(p1, p3), visible,
            "Disabled p2 must not shift a paged active result away");
        for (var row : java.util.List.of(first.products().getFirst(),
                next.products().getFirst())) {
            assertEquals(InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED,
                row.status());
            assertNotNull(row.sku());
            assertNotNull(row.description());
        }

        UUID siblingStore = UUID.randomUUID();
        stores.saveAndFlush(new Store(siblingStore, owner.merchant(),
            "STORE-C", "Sibling", Instant.now()));
        var sibling = categories.listProposedCategoryProducts(owner.identity(),
            owner.merchant(), siblingStore, category.id(), 0, 20);
        assertEquals(owner.merchant(), sibling.merchantId());
        assertEquals(siblingStore, sibling.storeId());
        assertEquals(2, sibling.products().size());

        var otherCategory = categories.listProposedCategoryProducts(owner.identity(),
            owner.merchant(), owner.store(), other.id(), 0, 20);
        assertEquals(1, otherCategory.products().size());
        assertEquals(p1, otherCategory.products().getFirst().productId());
        assertThrows(java.util.NoSuchElementException.class, () ->
            categories.listProposedCategoryProducts(foreign.identity(),
                foreign.merchant(), foreign.store(), category.id(), 0, 20));
        assertThrows(AccessDeniedException.class, () ->
            categories.listProposedCategoryProducts(cashier.identity(),
                cashier.merchant(), cashier.store(), category.id(), 0, 20));

        assertEquals(4, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_product_category_proposals
            WHERE merchant_id=?
            """, Integer.class, owner.merchant()));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pg_indexes
            WHERE schemaname = current_schema()
              AND tablename = 'pos_internal_product_category_proposals'
              AND indexname = 'idx_internal_category_product_history'
            """, Integer.class));
    }


    @Test
    void realJwtPostgresqlReverseCategoryApiIsReadOnlyAndDenyByDefault() throws Exception {
        var owner = scope(MerchantRole.OWNER);
        var cashier = scope(MerchantRole.CASHIER);
        UUID product = product(owner);
        var category = categories.proposeCategory(owner.identity(),
            owner.merchant(), owner.store(), "BREAD", "Bread");
        categories.proposeProductCategory(owner.identity(), owner.merchant(),
            owner.store(), product, category.id());
        String ownerToken = bearer(owner), cashierToken = bearer(cashier);
        String endpoint = "/api/v1/internal-category-proposals/{categoryId}/products";

        mvc.perform(get(endpoint, category.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                .param("merchantId", owner.merchant().toString())
                .param("storeId", owner.store().toString())
                .param("page", "0").param("limit", "20"))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.merchantId").value(owner.merchant().toString()))
            .andExpect(jsonPath("$.categoryId").value(category.id().toString()))
            .andExpect(jsonPath("$.status").value("PROPOSED_UNVERIFIED"))
            .andExpect(jsonPath("$.products.length()").value(1))
            .andExpect(jsonPath("$.products[0].productId").value(product.toString()))
            .andExpect(jsonPath("$.products[0].sku").isString())
            .andExpect(jsonPath("$.products[0].description").isString())
            .andExpect(jsonPath("$.products[0].status").value("PROPOSED_UNVERIFIED"))
            .andExpect(jsonPath("$.products[0].unitPriceMinor").doesNotExist())
            .andExpect(jsonPath("$.products[0].stockBalance").doesNotExist())
            .andExpect(jsonPath("$.products[0].approved").doesNotExist());

        mvc.perform(get(endpoint, category.id())
                .param("merchantId", owner.merchant().toString())
                .param("storeId", owner.store().toString()))
            .andExpect(status().isUnauthorized());
        mvc.perform(get(endpoint, category.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + cashierToken)
                .param("merchantId", owner.merchant().toString())
                .param("storeId", owner.store().toString()))
            .andExpect(status().isForbidden());
        mvc.perform(get(endpoint, category.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                .param("merchantId", owner.merchant().toString())
                .param("storeId", UUID.randomUUID().toString()))
            .andExpect(status().isForbidden());
        mvc.perform(get(endpoint, UUID.randomUUID())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                .param("merchantId", owner.merchant().toString())
                .param("storeId", owner.store().toString()))
            .andExpect(status().isNotFound());
        mvc.perform(get(endpoint, category.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                .param("merchantId", owner.merchant().toString())
                .param("storeId", owner.store().toString())
                .param("page", "1001"))
            .andExpect(status().isBadRequest());
        mvc.perform(post(endpoint, category.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                .param("merchantId", owner.merchant().toString())
                .param("storeId", owner.store().toString()))
            .andExpect(status().isForbidden());
    }

}
