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
import com.fac.pos.catalog.repository.InternalCategoryReviewEventRepository;
import com.fac.pos.catalog.service.InternalProductCategoryProposalService;
import com.fac.pos.catalog.service.InternalCategoryOwnerReviewService;
import com.fac.pos.catalog.entity.InternalCategoryReviewEvent;
import com.fac.pos.catalog.entity.InternalCategoryReviewEvent.Decision;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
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
    "fac.pos.catalog.internal-category-proposal-enabled=true",
    "fac.pos.catalog.internal-category-review-enabled=true"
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
    @Autowired InternalCategoryOwnerReviewService reviews;
    @Autowired MerchantRepository merchants;
    @Autowired StoreRepository stores;
    @Autowired PosUserRepository users;
    @Autowired MerchantMembershipRepository memberships;
    @Autowired InternalCatalogProductRepository products;
    @Autowired InternalCategoryReviewEventRepository reviewEvents;
    @Autowired JdbcTemplate jdbc;
    @Autowired DataSource dataSource;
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

    private Scope additionalMember(Scope existing, MerchantRole role) {
        Instant now = Instant.now();
        UUID actor = UUID.randomUUID();
        String identity = "category-owner-review-" + UUID.randomUUID();
        users.saveAndFlush(new PosUser(actor, identity, role.name(), now));
        memberships.saveAndFlush(new MerchantMembership(
            UUID.randomUUID(), existing.merchant(), actor, role, now));
        return new Scope(existing.merchant(), existing.store(), actor, identity);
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
    void categoryPageKeepsActiveLinkAndIdentityInOneSnapshotAcrossDisable() throws Exception {
        var owner=scope(MerchantRole.OWNER);
        UUID productId=product(owner);
        var category=categories.proposeCategory(owner.identity(),owner.merchant(),owner.store(),"FOOD","Food");
        categories.proposeProductCategory(owner.identity(),owner.merchant(),owner.store(),productId,category.id());
        var executor=Executors.newSingleThreadExecutor();
        try(var writer=dataSource.getConnection()) {
            writer.setAutoCommit(false);
            try {
                // Hold the association read until the independent product
                // disable commits. Authorization/category reads establish
                // the reader's snapshot before it reaches this lock.
                try(var lock=writer.createStatement()) {
                    lock.execute("LOCK TABLE pos_internal_product_category_proposals IN ACCESS EXCLUSIVE MODE");
                }
                var reading=executor.submit(()->categories.listProposedCategoryProducts(
                    owner.identity(),owner.merchant(),owner.store(),category.id(),0,20));
                long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);
                boolean blocked=false;
                try(var waiting=writer.prepareStatement("""
                    SELECT EXISTS (
                      SELECT 1 FROM pg_locks l
                      WHERE l.relation='pos_internal_product_category_proposals'::regclass
                        AND NOT l.granted
                        AND pg_backend_pid()=ANY(pg_blocking_pids(l.pid))
                    )
                    """)) {
                    do {
                        try(var rows=waiting.executeQuery()) {
                            assertTrue(rows.next());
                            blocked=rows.getBoolean(1);
                        }
                        if(!blocked)Thread.sleep(25);
                    } while(!blocked&&!reading.isDone()&&System.nanoTime()<deadline);
                }
                assertTrue(blocked,"Reader reached the blocked category association query");
                try(var disable=writer.prepareStatement("""
                    UPDATE pos_internal_catalog_products
                    SET active=false,row_version=row_version+1,updated_at=clock_timestamp()
                    WHERE id=? AND merchant_id=? AND active=true
                    """)) {
                    disable.setObject(1,productId);
                    disable.setObject(2,owner.merchant());
                    assertEquals(1,disable.executeUpdate());
                }
                writer.commit();
                var page=reading.get(20,TimeUnit.SECONDS);
                assertEquals(InternalCategoryProposal.Status.PROPOSED_UNVERIFIED,page.status());
                assertFalse(page.hasNext());
                assertEquals(1,page.products().size());
                assertEquals(productId,page.products().getFirst().productId());
                assertEquals("Unpriced catalog product",page.products().getFirst().description());
                assertEquals(InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED,
                    page.products().getFirst().status());
            } finally {
                writer.rollback();
            }
        } finally {
            executor.shutdownNow();
        }
        var next=categories.listProposedCategoryProducts(owner.identity(),owner.merchant(),
            owner.store(),category.id(),0,20);
        assertTrue(next.products().isEmpty(),"New snapshot excludes the disabled product");
        assertFalse(next.hasNext());
        assertEquals(1,jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_product_category_proposals
            WHERE merchant_id=? AND category_id=? AND product_id=?
            """,Integer.class,owner.merchant(),category.id(),productId));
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


    @Test
    void realJwtOwnerReviewUsesMakerCheckerCASReplayAndNoApproval() throws Exception {
        var maker = scope(MerchantRole.MANAGER);
        var owner = additionalMember(maker, MerchantRole.OWNER);
        var otherOwner = additionalMember(maker, MerchantRole.OWNER);
        var category = categories.proposeCategory(maker.identity(), maker.merchant(),
            maker.store(), "FOOD", "Food");
        var requestId = UUID.randomUUID();
        String ownerBearer = bearer(owner);
        String otherOwnerBearer = bearer(otherOwner);
        String url = "/api/v1/internal-category-proposals/{categoryId}/reviews";
        String body = """
            {"merchantId":"%s","storeId":"%s","requestId":"%s",
             "expectedVersion":"0","decision":"READY_FOR_FURTHER_VERIFICATION"}
            """.formatted(maker.merchant(), maker.store(), requestId);

        mvc.perform(post(url, category.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerBearer)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isCreated())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.replayed").value(false))
            .andExpect(jsonPath("$.review.requestId").value(requestId.toString()))
            .andExpect(jsonPath("$.review.version").value("1"))
            .andExpect(jsonPath("$.review.decision").value("READY_FOR_FURTHER_VERIFICATION"))
            .andExpect(jsonPath("$.review.status").value("REVIEW_ONLY_UNVERIFIED"))
            .andExpect(jsonPath("$.review.reviewedBy").doesNotExist())
            .andExpect(jsonPath("$.review.approvedCategory").doesNotExist())
            .andExpect(jsonPath("$.review.price").doesNotExist())
            .andExpect(jsonPath("$.review.stock").doesNotExist());

        // Identical replay must return 200 with no additional stored event/audit.
        mvc.perform(post(url, category.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerBearer)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.replayed").value(true));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_category_review_events
            WHERE merchant_id=? AND category_id=?
            """, Integer.class, maker.merchant(), category.id()));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id=? AND action='INTERNAL_CATEGORY_REVIEW_RECORDED'
            """, Integer.class, maker.merchant()));

        // Same version with another request ID must never overtake a review.
        String stale = body.replace(requestId.toString(), UUID.randomUUID().toString());
        mvc.perform(post(url, category.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherOwnerBearer)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(stale))
            .andExpect(status().isConflict());
        // An idempotency key cannot change decision even by the same OWNER.
        mvc.perform(post(url, category.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerBearer)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(body.replace("READY_FOR_FURTHER_VERIFICATION", "NEEDS_REVISION")))
            .andExpect(status().isConflict());

        // Distinct OWNER may record a second version; no category publication.
        String next = """
            {"merchantId":"%s","storeId":"%s","requestId":"%s",
             "expectedVersion":"1","decision":"NEEDS_REVISION"}
            """.formatted(maker.merchant(), maker.store(), UUID.randomUUID());
        mvc.perform(post(url, category.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherOwnerBearer)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(next))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.review.version").value("2"))
            .andExpect(jsonPath("$.review.decision").value("NEEDS_REVISION"));
        mvc.perform(get(url, category.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerBearer)
                .param("merchantId", maker.merchant().toString())
                .param("storeId", maker.store().toString())
                .param("page", "0").param("limit", "1"))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.categoryStatus").value("PROPOSED_UNVERIFIED"))
            .andExpect(jsonPath("$.hasNext").value(true))
            .andExpect(jsonPath("$.reviews.length()").value(1))
            .andExpect(jsonPath("$.reviews[0].version").value("2"))
            .andExpect(jsonPath("$.reviews[0].status").value("REVIEW_ONLY_UNVERIFIED"));
        mvc.perform(get(url, category.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerBearer)
                .param("merchantId", maker.merchant().toString())
                .param("storeId", maker.store().toString())
                .param("page", "1").param("limit", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.hasNext").value(false))
            .andExpect(jsonPath("$.reviews.length()").value(1))
            .andExpect(jsonPath("$.reviews[0].version").value("1"))
            .andExpect(jsonPath("$.reviews[0].requestId").value(requestId.toString()))
            .andExpect(jsonPath("$.reviews[0].status").value("REVIEW_ONLY_UNVERIFIED"));
        assertEquals(2, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id=? AND action='INTERNAL_CATEGORY_REVIEW_RECORDED'
            """, Integer.class, maker.merchant()));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder reviewRequest(
            Scope maker, UUID category, String token, UUID request, Decision decision) {
        return post("/api/v1/internal-category-proposals/{categoryId}/reviews",category)
            .header(HttpHeaders.AUTHORIZATION,"Bearer "+token)
            .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
            .content("""
                {"merchantId":"%s","storeId":"%s","requestId":"%s",
                 "expectedVersion":"0","decision":"%s"}
                """.formatted(maker.merchant(),maker.store(),request,decision.name()));
    }

    private List<Integer> raceReviews(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder first,
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder second)
            throws Exception {
        var ready=new CountDownLatch(2);
        var start=new CountDownLatch(1);
        var executor=Executors.newFixedThreadPool(2);
        try {
            var a=executor.submit(()->{
                ready.countDown();
                if(!start.await(10,TimeUnit.SECONDS))throw new IllegalStateException("Review race start timed out");
                return mvc.perform(first).andReturn().getResponse().getStatus();
            });
            var b=executor.submit(()->{
                ready.countDown();
                if(!start.await(10,TimeUnit.SECONDS))throw new IllegalStateException("Review race start timed out");
                return mvc.perform(second).andReturn().getResponse().getStatus();
            });
            assertTrue(ready.await(10,TimeUnit.SECONDS),"Both review workers ready");
            start.countDown();
            return List.of(a.get(30,TimeUnit.SECONDS),b.get(30,TimeUnit.SECONDS));
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    private void assertSingleReviewAndAudit(Scope maker, UUID category, UUID request) {
        assertEquals(1,jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_category_review_events
            WHERE merchant_id=? AND category_id=?
            """,Integer.class,maker.merchant(),category));
        assertEquals(1,jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id=? AND action='INTERNAL_CATEGORY_REVIEW_RECORDED'
            """,Integer.class,maker.merchant()));
        assertEquals(1,jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id=? AND subject_id=? AND action='INTERNAL_CATEGORY_REVIEW_RECORDED'
            """,Integer.class,maker.merchant(),request));
        assertEquals("PROPOSED_UNVERIFIED",jdbc.queryForObject("""
            SELECT status FROM pos_internal_category_proposals WHERE merchant_id=? AND id=?
            """,String.class,maker.merchant(),category));
    }

    @Test
    void newlyConstructedDuplicateReviewIdMustInsertAndFailRatherThanMerge() throws Exception {
        var maker=scope(MerchantRole.MANAGER);
        var owner=additionalMember(maker,MerchantRole.OWNER);
        var category=categories.proposeCategory(maker.identity(),maker.merchant(),maker.store(),"FOOD","Food");
        UUID request=UUID.randomUUID();
        String token=bearer(owner);
        mvc.perform(reviewRequest(maker,category.id(),token,request,Decision.NEEDS_REVISION))
            .andExpect(status().isCreated());
        var collision=new InternalCategoryReviewEvent(request,maker.merchant(),maker.store(),
            category.id(),owner.actor(),1L,Decision.READY_FOR_FURTHER_VERIFICATION,Instant.now());
        assertTrue(collision.isNew());
        assertThrows(DataIntegrityViolationException.class,()->reviewEvents.saveAndFlush(collision));
        var stored=reviewEvents.findByRequestIdAndMerchantId(request,maker.merchant()).orElseThrow();
        assertFalse(stored.isNew());
        assertEquals(Decision.NEEDS_REVISION,stored.getDecision());
        assertEquals(1L,stored.getVersion());
        assertSingleReviewAndAudit(maker,category.id(),request);
    }

    @Test
    void concurrentDifferentOwnerRequestsForSameVersionHaveOneWinnerAndAudit() throws Exception {
        var maker=scope(MerchantRole.MANAGER);
        var first=additionalMember(maker,MerchantRole.OWNER);
        var second=additionalMember(maker,MerchantRole.OWNER);
        var category=categories.proposeCategory(maker.identity(),maker.merchant(),maker.store(),"FOOD","Food");
        UUID a=UUID.randomUUID(),b=UUID.randomUUID();
        String tokenA=bearer(first),tokenB=bearer(second);
        var statuses=raceReviews(
            reviewRequest(maker,category.id(),tokenA,a,Decision.NEEDS_REVISION),
            reviewRequest(maker,category.id(),tokenB,b,Decision.READY_FOR_FURTHER_VERIFICATION));
        assertEquals(List.of(201,409),statuses.stream().sorted().toList());
        boolean aWon=statuses.getFirst()==201;
        UUID winner=aWon?a:b,loser=aWon?b:a;
        var stored=reviewEvents.findByRequestIdAndMerchantId(winner,maker.merchant()).orElseThrow();
        assertEquals(aWon?first.actor():second.actor(),stored.getReviewerId());
        assertEquals(aWon?Decision.NEEDS_REVISION:Decision.READY_FOR_FURTHER_VERIFICATION,stored.getDecision());
        assertEquals(1L,stored.getVersion());
        assertTrue(reviewEvents.findByRequestIdAndMerchantId(loser,maker.merchant()).isEmpty());
        mvc.perform(reviewRequest(maker,category.id(),aWon?tokenA:tokenB,winner,stored.getDecision()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.replayed").value(true));
        assertSingleReviewAndAudit(maker,category.id(),winner);
    }

    @Test
    void concurrentIdenticalReviewRequestCreatesOnlyOneEventAndAudit() throws Exception {
        var maker=scope(MerchantRole.MANAGER);
        var owner=additionalMember(maker,MerchantRole.OWNER);
        var category=categories.proposeCategory(maker.identity(),maker.merchant(),maker.store(),"FOOD","Food");
        UUID request=UUID.randomUUID();
        String token=bearer(owner);
        var statuses=raceReviews(
            reviewRequest(maker,category.id(),token,request,Decision.NEEDS_REVISION),
            reviewRequest(maker,category.id(),token,request,Decision.NEEDS_REVISION));
        assertEquals(1L,statuses.stream().filter(code->code==201).count());
        assertTrue(statuses.stream().allMatch(code->code==201||code==200||code==409));
        mvc.perform(reviewRequest(maker,category.id(),token,request,Decision.NEEDS_REVISION))
            .andExpect(status().isOk()).andExpect(jsonPath("$.replayed").value(true))
            .andExpect(jsonPath("$.review.version").value("1"));
        assertSingleReviewAndAudit(maker,category.id(),request);
    }

    @Test
    void jwtScopeAndMakerCheckerDenialsNeverCreateReviewOrRevealTenant() throws Exception {
        var maker = scope(MerchantRole.OWNER);
        var other = additionalMember(maker, MerchantRole.OWNER);
        var manager = additionalMember(maker, MerchantRole.MANAGER);
        var foreign = scope(MerchantRole.OWNER);
        var category = categories.proposeCategory(maker.identity(), maker.merchant(),
            maker.store(), "DRINKS", "Drinks");
        UUID request = UUID.randomUUID();
        String payload = """
            {"merchantId":"%s","storeId":"%s","requestId":"%s",
             "expectedVersion":"0","decision":"NEEDS_REVISION"}
            """.formatted(maker.merchant(), maker.store(), request);
        String url = "/api/v1/internal-category-proposals/{categoryId}/reviews";
        mvc.perform(post(url, category.id())
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().isUnauthorized());
        mvc.perform(post(url, category.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer(manager))
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().isForbidden());
        // Even an active OWNER cannot review their own proposal.
        mvc.perform(post(url, category.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer(maker))
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().isForbidden());
        mvc.perform(post(url, category.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer(foreign))
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().isForbidden());
        String goodOwnerToken = bearer(other);
        mvc.perform(post(url, category.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + goodOwnerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(payload.replace(maker.store().toString(), UUID.randomUUID().toString())))
            .andExpect(status().isForbidden());
        mvc.perform(post(url, UUID.randomUUID())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + goodOwnerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().isNotFound());
        mvc.perform(get(url, category.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer(manager))
                .param("merchantId", maker.merchant().toString())
                .param("storeId", maker.store().toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.reviews.length()").value(0));
        mvc.perform(get(url, category.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + goodOwnerToken)
                .param("merchantId", maker.merchant().toString())
                .param("storeId", maker.store().toString())
                .param("limit", "51"))
            .andExpect(status().isBadRequest());
        mvc.perform(post(url, category.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + goodOwnerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(payload.replace("NEEDS_REVISION", "APPROVED")))
            .andExpect(status().isBadRequest());
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_category_review_events
            WHERE merchant_id=?
            """, Integer.class, maker.merchant()));
    }

    @Test
    void v53RejectsDirectSqlForgeriesAndAllHistoricalEvidenceMutations() {
        var maker = scope(MerchantRole.MANAGER);
        var reviewer = additionalMember(maker, MerchantRole.OWNER);
        var category = categories.proposeCategory(maker.identity(), maker.merchant(),
            maker.store(), "DAIRY", "Dairy");
        var productId = product(maker);
        categories.proposeProductCategory(maker.identity(), maker.merchant(),
            maker.store(), productId, category.id());
        UUID request = UUID.randomUUID();
        var review = reviews.submit(reviewer.identity(), maker.merchant(), maker.store(),
            category.id(), request, 0L, Decision.READY_FOR_FURTHER_VERIFICATION);
        assertEquals("1", review.review().version());

        String insert = """
            INSERT INTO pos_internal_category_review_events
              (request_id, merchant_id, store_id, category_id, reviewer_id,
               review_version, decision, recorded_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, now())
            """;
        // Direct SQL cannot bypass owner-only, maker-checker or monotone versions.
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(insert,
            UUID.randomUUID(), maker.merchant(), maker.store(), category.id(),
            maker.actor(), 2L, "NEEDS_REVISION"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(insert,
            UUID.randomUUID(), maker.merchant(), maker.store(), category.id(),
            reviewer.actor(), 3L, "NEEDS_REVISION"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(insert,
            UUID.randomUUID(), maker.merchant(), maker.store(), category.id(),
            reviewer.actor(), 2L, "APPROVED"));

        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
            "UPDATE pos_internal_category_proposals SET display_name='tampered' WHERE id=?",
            category.id()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
            "DELETE FROM pos_internal_category_proposals WHERE id=?", category.id()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
            "UPDATE pos_internal_product_category_proposals SET category_id=? WHERE merchant_id=?",
            UUID.randomUUID(), maker.merchant()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
            "DELETE FROM pos_internal_product_category_proposals WHERE merchant_id=?",
            maker.merchant()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
            "UPDATE pos_internal_category_review_events SET decision='NEEDS_REVISION' WHERE request_id=?",
            request));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
            "DELETE FROM pos_internal_category_review_events WHERE request_id=?", request));
        assertThrows(org.springframework.dao.DataAccessException.class, () ->
            jdbc.execute("TRUNCATE TABLE pos_internal_category_review_events"));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_category_review_events
            WHERE merchant_id=? AND category_id=?
            """, Integer.class, maker.merchant(), category.id()));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id=? AND action='INTERNAL_CATEGORY_REVIEW_RECORDED'
            """, Integer.class, maker.merchant()));
    }


    @Test
    void exactOwnReceiptIsRecoverableAfterLaterReviewButNotByAnotherOwner() throws Exception {
        var maker = scope(MerchantRole.MANAGER);
        var original = additionalMember(maker, MerchantRole.OWNER);
        var other = additionalMember(maker, MerchantRole.OWNER);
        var foreign = scope(MerchantRole.OWNER);
        var category = categories.proposeCategory(maker.identity(), maker.merchant(),
            maker.store(), "RECOVERY", "Recovery evidence");
        UUID request = UUID.randomUUID();
        var originalReceipt = reviews.submit(original.identity(), maker.merchant(), maker.store(),
            category.id(), request, 0L, Decision.NEEDS_REVISION);
        reviews.submit(other.identity(), maker.merchant(), maker.store(),
            category.id(), UUID.randomUUID(), 1L, Decision.READY_FOR_FURTHER_VERIFICATION);
        String url = "/api/v1/internal-category-proposals/{categoryId}/reviews/{requestId}";
        String merchant = maker.merchant().toString(), store = maker.store().toString();
        String originalBearer = bearer(original);
        mvc.perform(get(url, category.id(), request)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + originalBearer)
                .param("merchantId", merchant).param("storeId", store))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.requestId").value(request.toString()))
            .andExpect(jsonPath("$.categoryId").value(category.id().toString()))
            .andExpect(jsonPath("$.merchantId").value(merchant))
            .andExpect(jsonPath("$.storeId").value(store))
            .andExpect(jsonPath("$.version").value(originalReceipt.review().version()))
            .andExpect(jsonPath("$.decision").value("NEEDS_REVISION"))
            .andExpect(jsonPath("$.status").value("REVIEW_ONLY_UNVERIFIED"))
            .andExpect(jsonPath("$.reviewerId").doesNotExist())
            .andExpect(jsonPath("$.approvedCategory").doesNotExist());
        mvc.perform(get(url, category.id(), request)
                .param("merchantId", merchant).param("storeId", store))
            .andExpect(status().isUnauthorized());
        mvc.perform(get(url, category.id(), request)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer(other))
                .param("merchantId", merchant).param("storeId", store))
            .andExpect(status().isNotFound());
        mvc.perform(get(url, category.id(), request)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer(maker))
                .param("merchantId", merchant).param("storeId", store))
            .andExpect(status().isForbidden());
        mvc.perform(get(url, category.id(), request)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer(foreign))
                .param("merchantId", merchant).param("storeId", store))
            .andExpect(status().isForbidden());
        mvc.perform(get(url, category.id(), UUID.randomUUID())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + originalBearer)
                .param("merchantId", merchant).param("storeId", store))
            .andExpect(status().isNotFound());
        mvc.perform(get(url, category.id(), request)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + originalBearer)
                .param("merchantId", merchant).param("storeId", UUID.randomUUID().toString()))
            .andExpect(status().isForbidden());
        mvc.perform(post(url, category.id(), request)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + originalBearer))
            .andExpect(status().isForbidden());
        assertEquals(2, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_category_review_events
            WHERE merchant_id=? AND category_id=?
            """, Integer.class, maker.merchant(), category.id()));
        assertEquals(2, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id=? AND action='INTERNAL_CATEGORY_REVIEW_RECORDED'
            """, Integer.class, maker.merchant()));
    }

    @Test
    void readinessIsIndependentOwnerOnlyAndNeverCreatesReviewOrAudit() throws Exception {
        var maker = scope(MerchantRole.OWNER);
        var independent = additionalMember(maker, MerchantRole.OWNER);
        var manager = additionalMember(maker, MerchantRole.MANAGER);
        var foreign = scope(MerchantRole.OWNER);
        var category = categories.proposeCategory(maker.identity(), maker.merchant(),
            maker.store(), "PREFLIGHT", "Review preflight");
        String url = "/api/v1/internal-category-proposals/{categoryId}/reviews/readiness";
        String merchant = maker.merchant().toString(), store = maker.store().toString();
        String independentBearer = bearer(independent);
        mvc.perform(get(url, category.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + independentBearer)
                .param("merchantId", merchant).param("storeId", store))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.merchantId").value(merchant))
            .andExpect(jsonPath("$.storeId").value(store))
            .andExpect(jsonPath("$.categoryId").value(category.id().toString()))
            .andExpect(jsonPath("$.expectedVersion").value("0"))
            .andExpect(jsonPath("$.status").value("REVIEW_ONLY_UNVERIFIED"))
            .andExpect(jsonPath("$.requestId").doesNotExist())
            .andExpect(jsonPath("$.proposedBy").doesNotExist())
            .andExpect(jsonPath("$.reviewerId").doesNotExist());
        for (String denied : List.of(bearer(maker), bearer(manager), bearer(foreign))) {
            mvc.perform(get(url, category.id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + denied)
                    .param("merchantId", merchant).param("storeId", store))
                .andExpect(status().isForbidden());
        }
        mvc.perform(get(url, category.id()).param("merchantId", merchant).param("storeId", store))
            .andExpect(status().isUnauthorized());
        mvc.perform(get(url, UUID.randomUUID())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + independentBearer)
                .param("merchantId", merchant).param("storeId", store))
            .andExpect(status().isNotFound());
        mvc.perform(post(url, category.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + independentBearer))
            .andExpect(status().isForbidden());
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_category_review_events
            WHERE merchant_id=? AND category_id=?
            """, Integer.class, maker.merchant(), category.id()));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id=? AND action='INTERNAL_CATEGORY_REVIEW_RECORDED'
            """, Integer.class, maker.merchant()));

        reviews.submit(independent.identity(), maker.merchant(), maker.store(),
            category.id(), UUID.randomUUID(), 0L, Decision.NEEDS_REVISION);
        UUID siblingStore = UUID.randomUUID();
        stores.saveAndFlush(new Store(siblingStore, maker.merchant(), "SIBLING", "Sibling", Instant.now()));
        mvc.perform(get(url, category.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + independentBearer)
                .param("merchantId", merchant).param("storeId", siblingStore.toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.storeId").value(siblingStore.toString()))
            .andExpect(jsonPath("$.expectedVersion").value("1"));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_category_review_events
            WHERE merchant_id=? AND category_id=?
            """, Integer.class, maker.merchant(), category.id()));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id=? AND action='INTERNAL_CATEGORY_REVIEW_RECORDED'
            """, Integer.class, maker.merchant()));
    }


    @Test
    void categoryReadRejectsHistoricalLabelsWithoutChangingStoredProposalsOrProducts() {
        var owner = scope(MerchantRole.OWNER);
        UUID productId = product(owner);
        var category = categories.proposeCategory(owner.identity(), owner.merchant(),
            owner.store(), "FRUIT", "Meyve 🍎");
        var link = categories.proposeProductCategory(owner.identity(), owner.merchant(),
            owner.store(), productId, category.id());
        assertEquals("Meyve 🍎", categories.listCategories(owner.identity(), owner.merchant(),
            owner.store(), 0, 20).categories().getFirst().displayName());

        // V36 permits an internal control character; the service no longer publishes it.
        String malformedProduct = "Elma\tKutu";
        assertEquals(1, jdbc.update(
            "UPDATE pos_internal_catalog_products SET description=? WHERE id=?",
            malformedProduct, productId));
        assertThrows(IllegalStateException.class, () -> categories.listProposedCategoryProducts(
            owner.identity(), owner.merchant(), owner.store(), category.id(), 0, 20));
        assertEquals(malformedProduct, jdbc.queryForObject(
            "SELECT description FROM pos_internal_catalog_products WHERE id=?",
            String.class, productId));

        // Restore a valid fixture without changing the proposal relationship.
        assertEquals(1, jdbc.update(
            "UPDATE pos_internal_catalog_products SET description=? WHERE id=?",
            "İncir 🍎", productId));
        var restored = categories.listProposedCategoryProducts(owner.identity(), owner.merchant(),
            owner.store(), category.id(), 0, 20).products().getFirst();
        assertEquals("İncir 🍎", restored.description());
        assertEquals(link.id(), restored.proposalId());

        // PostgreSQL counts Unicode characters; the Java admission bounds UTF-16 units.
        UUID historicalId = UUID.randomUUID();
        String historicalName = "🍎".repeat(61);
        assertEquals(1, jdbc.update("""
            INSERT INTO pos_internal_category_proposals
            (id, merchant_id, origin_store_id, category_code, display_name,
             proposed_by, status, created_at)
            VALUES (?,?,?,?,?,?,'PROPOSED_UNVERIFIED',now())
            """, historicalId, owner.merchant(), owner.store(), "HISTORICAL",
            historicalName, owner.actor()));
        assertThrows(IllegalStateException.class, () -> categories.listCategories(
            owner.identity(), owner.merchant(), owner.store(), 0, 20));
        assertThrows(IllegalStateException.class, () -> categories.listProposedCategoryProducts(
            owner.identity(), owner.merchant(), owner.store(), historicalId, 0, 20));
        assertEquals(historicalName, jdbc.queryForObject(
            "SELECT display_name FROM pos_internal_category_proposals WHERE id=?",
            String.class, historicalId));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_product_category_proposals WHERE merchant_id=?
            """, Integer.class, owner.merchant()));
        assertEquals(2, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events WHERE merchant_id=?
              AND action IN ('INTERNAL_CATEGORY_PROPOSED','INTERNAL_PRODUCT_CATEGORY_PROPOSED')
            """, Integer.class, owner.merchant()));
    }

}
