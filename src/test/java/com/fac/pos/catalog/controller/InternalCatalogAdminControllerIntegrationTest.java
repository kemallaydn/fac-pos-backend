package com.fac.pos.catalog.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import com.fac.pos.catalog.repository.InternalCatalogBarcodeRepository;
import com.fac.pos.catalog.entity.InternalCatalogBarcode;
import com.fac.pos.catalog.entity.InternalCatalogProduct;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import com.fac.pos.catalog.service.InternalCatalogMasterService;
import com.fac.pos.terminal.entity.Terminal;
import com.fac.pos.terminal.entity.TerminalActivationRecord;
import com.fac.pos.terminal.entity.TerminalEnrollmentChallenge;
import com.fac.pos.terminal.entity.TrustedTerminalDeviceKey;
import com.fac.pos.terminal.repository.TerminalRepository;
import com.fac.pos.terminal.repository.TerminalActivationRepository;
import com.fac.pos.terminal.repository.TerminalEnrollmentChallengeRepository;
import com.fac.pos.terminal.repository.TrustedTerminalDeviceKeyRepository;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.store.entity.Store;
import com.fac.pos.store.repository.StoreRepository;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import java.time.Instant;
import javax.sql.DataSource;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Enabled-only, actual HTTP+JWT+RBAC+PostgreSQL catalog registration tests. */
@Testcontainers
@AutoConfigureMockMvc
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false",
    "fac.pos.catalog.internal-master-enabled=true"
})
class InternalCatalogAdminControllerIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired MockMvc mvc;
    @Autowired IdentityStore identities;
    @Autowired LoginSessionStore sessions;
    @Autowired TokenService tokens;
    @Autowired PosUserRepository users;
    @Autowired MerchantRepository merchants;
    @Autowired StoreRepository stores;
    @Autowired MerchantMembershipRepository memberships;
    @Autowired InternalCatalogBarcodeRepository barcodes;
    @Autowired InternalCatalogProductRepository productRows;
    @Autowired TerminalRepository terminalRepository;
    @Autowired TerminalActivationRepository activationRepository;
    @Autowired TerminalEnrollmentChallengeRepository challengeRepository;
    @Autowired TrustedTerminalDeviceKeyRepository trustedKeyRepository;
    @Autowired JdbcTemplate jdbc;
    @Autowired InternalCatalogMasterService catalogService;
    @Autowired DataSource dataSource;

    private record Scope(UUID merchantId, UUID storeId, String bearer, UUID userId) {}

    private Scope scope(MerchantRole role) {
        Instant now = Instant.now();
        UUID merchantId = UUID.randomUUID(), storeId = UUID.randomUUID();
        String identity = "catalog-admin-" + UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        merchants.saveAndFlush(new Merchant(
            merchantId, "CAT-" + merchantId.toString().substring(0, 8), "Admin Test", now));
        stores.saveAndFlush(new Store(
            storeId, merchantId, "STORE-1", "Internal", now));
        users.saveAndFlush(new PosUser(userId, identity, role.name(), now));
        memberships.saveAndFlush(new MerchantMembership(
            UUID.randomUUID(), merchantId, userId, role, now));
        identities.save(new LoginIdentity(identity, IdentityStatus.ACTIVE, now, now, null, Map.of()));
        String sessionId = UUID.randomUUID().toString();
        sessions.save(new LoginSession(sessionId, identity, "test-user", "PASSWORD",
            List.of(), "ANDROID", "JUnit", "127.0.0.1", SessionStatus.ACTIVE,
            now, now, now.plusSeconds(3600), null, Map.of()));
        String bearer = tokens.issueTokens(new TokenIssuance(
            identity, sessionId, "test-user", "PASSWORD", List.of())).accessToken();
        return new Scope(merchantId, storeId, bearer, userId);
    }

    private static String body(Scope s, String sku, String barcode) {
        return """
            {"merchantId":"%s","storeId":"%s","sku":"%s",
             "description":"Elma","barcode":"%s"}
            """.formatted(s.merchantId(), s.storeId(), sku, barcode);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request(
            Scope s, String body) {
        return post("/api/v1/internal-catalog/products")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + s.bearer())
            .contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder list(
            Scope s, int page, int limit) {
        return get("/api/v1/internal-catalog/products")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + s.bearer())
            .param("merchantId", s.merchantId().toString())
            .param("storeId", s.storeId().toString())
            .param("page", String.valueOf(page))
            .param("limit", String.valueOf(limit));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder detail(
            Scope s, UUID productId) {
        return get("/api/v1/internal-catalog/products/" + productId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + s.bearer())
            .param("merchantId", s.merchantId().toString())
            .param("storeId", s.storeId().toString());
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder rename(
            Scope s, UUID productId, long version, String description) {
        return patch("/api/v1/internal-catalog/products/" + productId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + s.bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"merchantId":"%s","storeId":"%s","expectedVersion":%d,
                 "description":"%s"}
                """.formatted(s.merchantId(), s.storeId(), version, description));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder disable(
            Scope s, UUID productId, long version) {
        return post("/api/v1/internal-catalog/products/" + productId + "/disable")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + s.bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"merchantId":"%s","storeId":"%s","expectedVersion":%d}
                """.formatted(s.merchantId(), s.storeId(), version));
    }

    private UUID registerProduct(Scope s, String sku, String barcode) throws Exception {
        mvc.perform(request(s, body(s, sku, barcode))).andExpect(status().isCreated());
        return barcodes.findByMerchantIdAndBarcode(s.merchantId(), barcode)
            .orElseThrow().getProductId();
    }

    private long version(UUID productId) {
        return jdbc.queryForObject(
            "SELECT row_version FROM pos_internal_catalog_products WHERE id = ?",
            Long.class, productId);
    }

    @Test
    void catalogPageKeepsProductAndAliasesInOneSnapshotAcrossConcurrentCommit() throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        UUID productId = registerProduct(owner, "SKU-SNAPSHOT", "000123");
        var executor = Executors.newSingleThreadExecutor();
        try (var writer = dataSource.getConnection()) {
            writer.setAutoCommit(false);
            try {
                // Synthetic fixture only. Block the batched alias SELECT, not
                // the first product Slice, until both identity changes commit.
                try (var lock = writer.createStatement()) {
                    lock.execute("LOCK TABLE pos_internal_catalog_barcodes IN ACCESS EXCLUSIVE MODE");
                }
                var reading = executor.submit(() -> mvc.perform(list(owner, 0, 20)));
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
                boolean blocked = false;
                try (var waiting = writer.prepareStatement("""
                    SELECT EXISTS (
                      SELECT 1 FROM pg_locks l
                      WHERE l.relation = 'pos_internal_catalog_barcodes'::regclass
                        AND NOT l.granted
                        AND pg_backend_pid() = ANY(pg_blocking_pids(l.pid))
                    )
                    """)) {
                    do {
                        try (var rows = waiting.executeQuery()) {
                            assertTrue(rows.next());
                            blocked = rows.getBoolean(1);
                        }
                        if (!blocked) Thread.sleep(25);
                    } while (!blocked && !reading.isDone() && System.nanoTime() < deadline);
                }
                assertTrue(blocked, "Reader reached the blocked alias query");
                // Advance the persisted timestamp, independent of JVM/Docker clock skew.
                try (var rename = writer.prepareStatement("""
                    UPDATE pos_internal_catalog_products
                    SET description = 'Yeni Elma', row_version = row_version + 1,
                        updated_at = updated_at + INTERVAL '1 microsecond'
                    WHERE id = ? AND merchant_id = ?
                    """)) {
                    rename.setObject(1, productId);
                    rename.setObject(2, owner.merchantId());
                    assertEquals(1, rename.executeUpdate());
                }
                try (var add = writer.prepareStatement("""
                    INSERT INTO pos_internal_catalog_barcodes
                      (id, merchant_id, product_id, barcode, created_at)
                    VALUES (?, ?, ?, '000124', clock_timestamp())
                    """)) {
                    add.setObject(1, UUID.randomUUID());
                    add.setObject(2, owner.merchantId());
                    add.setObject(3, productId);
                    assertEquals(1, add.executeUpdate());
                }
                writer.commit();

                reading.get(20, TimeUnit.SECONDS)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.products[0].id").value(productId.toString()))
                    .andExpect(jsonPath("$.products[0].description").value("Elma"))
                    .andExpect(jsonPath("$.products[0].barcodes.length()").value(1))
                    .andExpect(jsonPath("$.products[0].barcodes[0]").value("000123"));
            } finally {
                // Also releases the table lock if any test assertion fails.
                writer.rollback();
            }
        } finally {
            executor.shutdownNow();
        }
        mvc.perform(list(owner, 0, 20))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.products[0].id").value(productId.toString()))
            .andExpect(jsonPath("$.products[0].description").value("Yeni Elma"))
            .andExpect(jsonPath("$.products[0].barcodes.length()").value(2))
            .andExpect(jsonPath("$.products[0].barcodes[0]").value("000123"))
            .andExpect(jsonPath("$.products[0].barcodes[1]").value("000124"));
    }

    @Test
    void repositoryAliasReadStopsAtOverflowWitnessWithoutChangingStoredRows() throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        UUID productId = registerProduct(owner, "SKU-READ-LIMIT", "0000000999");
        barcodes.saveAllAndFlush(java.util.stream.IntStream.range(0, 205)
            .mapToObj(i -> new InternalCatalogBarcode(UUID.randomUUID(), owner.merchantId(),
                productId, "LIMIT-" + String.format(java.util.Locale.ROOT, "%03d", i),
                Instant.now())).toList());
        var result = barcodes.findByMerchantIdAndProductIdInOrderByBarcodeAsc(
            owner.merchantId(), List.of(productId),
            org.springframework.data.domain.PageRequest.of(0, 201));
        assertEquals(201, result.size());
        assertEquals("0000000999", result.getFirst().getBarcode());
        assertEquals("LIMIT-199", result.getLast().getBarcode());
        assertTrue(result.stream().allMatch(alias -> alias.getProductId().equals(productId)));
        assertEquals(206L, barcodes.countByMerchantIdAndProductId(owner.merchantId(), productId));
    }

    @Test
    void ownerCanReadAndRenameWithExactVersionWhileLegacyListRemainsUnchanged()
            throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        UUID id = registerProduct(owner, "SKU-EDIT", "000007777");
        long initial = version(id);
        mvc.perform(detail(owner, id).header("X-Identity-Id", "forged"))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.id").value(id.toString()))
            .andExpect(jsonPath("$.merchantId").value(owner.merchantId().toString()))
            .andExpect(jsonPath("$.sku").value("SKU-EDIT"))
            .andExpect(jsonPath("$.description").value("Elma"))
            .andExpect(jsonPath("$.active").value(true))
            .andExpect(jsonPath("$.version").value(initial))
            .andExpect(jsonPath("$.price").doesNotExist())
            .andExpect(jsonPath("$.stock").doesNotExist())
            .andExpect(jsonPath("$.barcodes").doesNotExist());
        mvc.perform(rename(owner, id, initial, "Yeni Elma"))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.description").value("Yeni Elma"))
            .andExpect(jsonPath("$.version").value(initial + 1))
            .andExpect(jsonPath("$.sku").value("SKU-EDIT"))
            .andExpect(jsonPath("$.price").doesNotExist());
        mvc.perform(detail(owner, id))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.description").value("Yeni Elma"))
            .andExpect(jsonPath("$.version").value(initial + 1));
        mvc.perform(list(owner, 0, 20))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.products[0].description").value("Yeni Elma"))
            .andExpect(jsonPath("$.products[0].barcodes[0]").value("000007777"))
            .andExpect(jsonPath("$.products[0].version").doesNotExist());
        mvc.perform(rename(owner, id, initial, "Stale Elma"))
            .andExpect(status().isConflict());
        mvc.perform(disable(owner, id, initial)).andExpect(status().isConflict());
        assertEquals("Yeni Elma", jdbc.queryForObject(
            "SELECT description FROM pos_internal_catalog_products WHERE id = ?",
            String.class, id));
        assertEquals(1, jdbc.queryForObject(
            "SELECT count(*) FROM pos_audit_events WHERE merchant_id = ? AND subject_id = ? " +
            "AND action = 'INTERNAL_CATALOG_PRODUCT_UPDATED'",
            Integer.class, owner.merchantId(), id));
    }

    @Test
    void managerCanDisableButCannotRestoreOrReassignRetiredBarcode() throws Exception {
        Scope manager = scope(MerchantRole.MANAGER);
        UUID id = registerProduct(manager, "SKU-STOP", "000009999");
        long initial = version(id);
        mvc.perform(disable(manager, id, initial))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.active").value(false))
            .andExpect(jsonPath("$.version").value(initial + 1))
            .andExpect(jsonPath("$.price").doesNotExist());
        mvc.perform(detail(manager, id)).andExpect(status().isNotFound());
        mvc.perform(rename(manager, id, initial + 1, "Reactivate"))
            .andExpect(status().isNotFound());
        mvc.perform(disable(manager, id, initial + 1)).andExpect(status().isNotFound());
        mvc.perform(list(manager, 0, 20))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.products.length()").value(0));
        mvc.perform(request(manager, body(manager, "SKU-OTHER", "000009999")))
            .andExpect(status().isConflict());
        assertEquals(id, barcodes.findByMerchantIdAndBarcode(
            manager.merchantId(), "000009999").orElseThrow().getProductId());
        assertEquals(1, jdbc.queryForObject(
            "SELECT count(*) FROM pos_audit_events WHERE merchant_id = ? AND subject_id = ? " +
            "AND action = 'INTERNAL_CATALOG_PRODUCT_DISABLED'",
            Integer.class, manager.merchantId(), id));
    }

    @Test
    void crossTenantCashierAuditorAndHeaderForgingNeverMutateProduct() throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        Scope cashier = scope(MerchantRole.CASHIER);
        Scope auditor = scope(MerchantRole.AUDITOR);
        Scope outsider = scope(MerchantRole.OWNER);
        UUID id = registerProduct(owner, "SKU-PRIVATE", "000008888");
        long before = version(id);
        mvc.perform(detail(cashier, id)).andExpect(status().isForbidden());
        mvc.perform(rename(cashier, id, before, "Forbidden"))
            .andExpect(status().isForbidden());
        mvc.perform(disable(auditor, id, before)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/internal-catalog/products/" + id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + outsider.bearer())
                .param("merchantId", owner.merchantId().toString())
                .param("storeId", owner.storeId().toString()))
            .andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/internal-catalog/products/" + id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + outsider.bearer())
                .header("X-Identity-Id", "forged-owner")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"merchantId":"%s","storeId":"%s","expectedVersion":%d,
                     "description":"Forged"}
                    """.formatted(owner.merchantId(), owner.storeId(), before)))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/internal-catalog/products/" + id + "/disable")
                .header("X-Identity-Id", "forged-owner")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"merchantId":"%s","storeId":"%s","expectedVersion":%d}
                    """.formatted(owner.merchantId(), owner.storeId(), before)))
            .andExpect(status().isUnauthorized());
        assertEquals("Elma", jdbc.queryForObject(
            "SELECT description FROM pos_internal_catalog_products WHERE id = ?",
            String.class, id));
        assertEquals(before, version(id));
    }

    @Test
    void malformedAndMonetaryEditPayloadsAreRejectedWithNoWrite() throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        UUID id = registerProduct(owner, "SKU-INVALID-EDIT", "000001234");
        long before = version(id);
        String valid = """
            {"merchantId":"%s","storeId":"%s","expectedVersion":%d,
             "description":"Yeni Elma"}
            """.formatted(owner.merchantId(), owner.storeId(), before);
        for (String extra : new String[]{"price", "stock", "barcode",
                "sku", "actorIdentityId", "taxRate", "providerId"}) {
            mvc.perform(patch("/api/v1/internal-catalog/products/" + id)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.bearer())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(valid.replace("\"description\":\"Yeni Elma\"",
                        "\"description\":\"Yeni Elma\",\"" + extra + "\":\"forged\"")))
                .andExpect(status().isBadRequest());
        }
        mvc.perform(rename(owner, id, -1, "Bad")).andExpect(status().isBadRequest());
        mvc.perform(patch("/api/v1/internal-catalog/products/" + id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(valid.replace("\"expectedVersion\":" + before,
                    "\"expectedVersion\":\""+before+"\"")))
            .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/v1/internal-catalog/products/" + id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(valid.replace("Yeni Elma", "Elma")))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/internal-catalog/products/" + id + "/disable")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"merchantId":"%s","storeId":"%s","expectedVersion":%d,"stock":7}
                    """.formatted(owner.merchantId(), owner.storeId(), before)))
            .andExpect(status().isBadRequest());
        assertEquals(before, version(id));
        assertEquals("Elma", jdbc.queryForObject(
            "SELECT description FROM pos_internal_catalog_products WHERE id = ?",
            String.class, id));
    }

    @Test
    void ownerCanListExactBarcodeAliasesWithoutMoneyAndNoStore() throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        mvc.perform(request(owner, body(owner, "SKU-A", "0001234567")))
            .andExpect(status().isCreated());
        UUID id = barcodes.findByMerchantIdAndBarcode(
            owner.merchantId(), "0001234567").orElseThrow().getProductId();
        // This future-compatible alias is still merchant-scoped; exact leading zeros survive.
        barcodes.saveAndFlush(new InternalCatalogBarcode(
            UUID.randomUUID(), owner.merchantId(), id, "0000001234567", Instant.now()));
        mvc.perform(list(owner, 0, 20)
                .header("X-Identity-Id", "forged-owner"))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.merchantId").value(owner.merchantId().toString()))
            .andExpect(jsonPath("$.storeId").value(owner.storeId().toString()))
            .andExpect(jsonPath("$.page").value(0))
            .andExpect(jsonPath("$.limit").value(20))
            .andExpect(jsonPath("$.hasNext").value(false))
            .andExpect(jsonPath("$.products.length()").value(1))
            .andExpect(jsonPath("$.products[0].id").value(id.toString()))
            .andExpect(jsonPath("$.products[0].sku").value("SKU-A"))
            .andExpect(jsonPath("$.products[0].barcodes[0]").value("0000001234567"))
            .andExpect(jsonPath("$.products[0].barcodes[1]").value("0001234567"))
            .andExpect(jsonPath("$.products[0].price").doesNotExist())
            .andExpect(jsonPath("$.products[0].stock").doesNotExist())
            .andExpect(jsonPath("$.products[0].vatRate").doesNotExist());
    }

    @Test
    void deterministicBoundedPagesNeverIncludeAnotherMerchant() throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        Scope foreign = scope(MerchantRole.OWNER);
        for (int i = 0; i < 3; i++) {
            mvc.perform(request(owner, body(owner, "LIST-" + i, "00000" + i)))
                .andExpect(status().isCreated());
        }
        mvc.perform(request(foreign, body(foreign, "FOREIGN", "000002")))
            .andExpect(status().isCreated());
        var ids = jdbc.query(
            "SELECT id FROM pos_internal_catalog_products WHERE merchant_id = ? " +
            "AND active = true ORDER BY created_at DESC, id DESC",
            (rs, row) -> (UUID) rs.getObject("id"), owner.merchantId());
        assertEquals(3, ids.size());
        mvc.perform(list(owner, 0, 2))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.products.length()").value(2))
            .andExpect(jsonPath("$.products[0].id").value(ids.get(0).toString()))
            .andExpect(jsonPath("$.products[1].id").value(ids.get(1).toString()))
            .andExpect(jsonPath("$.hasNext").value(true));
        mvc.perform(list(owner, 1, 2))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.products.length()").value(1))
            .andExpect(jsonPath("$.products[0].id").value(ids.get(2).toString()))
            .andExpect(jsonPath("$.hasNext").value(false));
        mvc.perform(list(owner, 2, 2))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.products.length()").value(0))
            .andExpect(jsonPath("$.hasNext").value(false));
    }

    @Test
    void cashierAuditorAndForeignTenantCannotListManagerIdentities() throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        Scope cashier = scope(MerchantRole.CASHIER);
        Scope auditor = scope(MerchantRole.AUDITOR);
        Scope manager = scope(MerchantRole.MANAGER);
        mvc.perform(request(owner, body(owner, "PRIVATE", "000099")))
            .andExpect(status().isCreated());
        mvc.perform(list(cashier, 0, 10)).andExpect(status().isForbidden());
        mvc.perform(list(auditor, 0, 10)).andExpect(status().isForbidden());
        mvc.perform(list(manager, 0, 10))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.products.length()").value(0));
        mvc.perform(get("/api/v1/internal-catalog/products")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + manager.bearer())
                .param("merchantId", owner.merchantId().toString())
                .param("storeId", owner.storeId().toString()))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/internal-catalog/products")
                .header("X-Identity-Id", "forged-owner")
                .param("merchantId", owner.merchantId().toString())
                .param("storeId", owner.storeId().toString()))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidPageAndInactiveProductsFailClosed() throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        mvc.perform(request(owner, body(owner, "ARCHIVED", "0000999")))
            .andExpect(status().isCreated());
        UUID id = barcodes.findByMerchantIdAndBarcode(
            owner.merchantId(), "0000999").orElseThrow().getProductId();
        jdbc.update("UPDATE pos_internal_catalog_products SET active = false WHERE id = ?", id);
        mvc.perform(list(owner, 0, 20))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.products.length()").value(0));
        for (int[] invalid : new int[][]{{-1, 20}, {1001, 20}, {0, 0}, {0, 51}}) {
            mvc.perform(list(owner, invalid[0], invalid[1]))
                .andExpect(status().isBadRequest());
        }
        mvc.perform(get("/api/v1/internal-catalog/products")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.bearer())
                .param("merchantId", "WRONG_UUID")
                .param("storeId", owner.storeId().toString()))
            .andExpect(status().isBadRequest());
    }

    @Test
    void ownerCanRegisterUnpricedExactBarcodeWithoutCsrfTokenAndDuplicateIs409()
            throws Exception {
        Scope s = scope(MerchantRole.OWNER);
        mvc.perform(request(s, body(s, "SKU-01", "0001234567890"))
                .header("X-Identity-Id", "forged-user"))
            .andExpect(status().isCreated())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.merchantId").value(s.merchantId().toString()))
            .andExpect(jsonPath("$.barcode").value("0001234567890"))
            .andExpect(jsonPath("$.sku").value("SKU-01"))
            .andExpect(jsonPath("$.price").doesNotExist())
            .andExpect(jsonPath("$.stock").doesNotExist());
        assertTrue(barcodes.findByMerchantIdAndBarcode(s.merchantId(), "0001234567890")
            .isPresent());
        mvc.perform(request(s, body(s, "SKU-02", "0001234567890")))
            .andExpect(status().isConflict());
    }

    @Test
    void cashierCannotWriteEvenWithValidAuthenticatedScope() throws Exception {
        Scope s = scope(MerchantRole.CASHIER);
        mvc.perform(request(s, body(s, "CASH-01", "0000000002")))
            .andExpect(status().isForbidden());
        assertTrue(barcodes.findByMerchantIdAndBarcode(s.merchantId(), "0000000002")
            .isEmpty());
    }

    @Test
    void noBearerOrUnrelatedMerchantStoreNeverRegisters() throws Exception {
        Scope authorized = scope(MerchantRole.MANAGER);
        Scope unrelated = scope(MerchantRole.OWNER);
        mvc.perform(post("/api/v1/internal-catalog/products")
                .header("X-Identity-Id", "forged-user")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(authorized, "NOAUTH", "000009")))
            .andExpect(status().isUnauthorized());
        mvc.perform(request(authorized, body(unrelated, "FOREIGN", "000010")))
            .andExpect(status().isForbidden());
        assertTrue(barcodes.findByMerchantIdAndBarcode(unrelated.merchantId(), "000010")
            .isEmpty());
    }

    @Test
    void monetaryFieldsAndInvalidTypesNeverReachDatabase() throws Exception {
        Scope s = scope(MerchantRole.OWNER);
        String valid = body(s, "SKU-INVALID", "0000000008");
        mvc.perform(request(s, valid.replace(
                "\"barcode\":\"0000000008\"", "\"barcode\":\"0000000008\",\"price\":100")))
            .andExpect(status().isBadRequest());
        mvc.perform(request(s, valid.replace(
                "\"barcode\":\"0000000008\"", "\"barcode\":123")))
            .andExpect(status().isBadRequest());
        assertTrue(barcodes.findByMerchantIdAndBarcode(s.merchantId(), "0000000008")
            .isEmpty());
    }
    @Test
    void internalBarcodeLookupRequiresActualActivatedTrustedTerminalBeforeIdentityRead()
            throws Exception {
        Scope owner = scope(MerchantRole.OWNER), outsider = scope(MerchantRole.OWNER);
        registerProduct(owner, "SKU-ID", "000005555");
        String url = "/api/v1/internal-catalog/items/lookup";
        mvc.perform(get(url)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.bearer())
                .param("merchantId", owner.merchantId().toString())
                .param("storeId", owner.storeId().toString())
                .param("terminalId", UUID.randomUUID().toString())
                .param("barcode", "000005555"))
            .andExpect(status().isForbidden());
        mvc.perform(get(url)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + outsider.bearer())
                .param("merchantId", owner.merchantId().toString())
                .param("storeId", owner.storeId().toString())
                .param("terminalId", UUID.randomUUID().toString())
                .param("barcode", "000005555"))
            .andExpect(status().isForbidden());
        mvc.perform(get(url)
                .header("X-Identity-Id", "forged-owner")
                .param("merchantId", owner.merchantId().toString())
                .param("storeId", owner.storeId().toString())
                .param("terminalId", UUID.randomUUID().toString())
                .param("barcode", "000005555"))
            .andExpect(status().isUnauthorized());
        mvc.perform(get(url)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.bearer())
                .param("merchantId", owner.merchantId().toString())
                .param("storeId", owner.storeId().toString())
                .param("terminalId", UUID.randomUUID().toString())
                .param("barcode", "000\\n5555"))
            .andExpect(status().isBadRequest());
    }

    /**
     * SYNTHETIC PostgreSQL fixture ONLY: bypasses actual external device and
     * provider issuance to exercise the already-shipped server authorization.
     * Must never be presented as hardware/PSP/TMS/fiscal certification.
     */
    private TrustedTerminalDeviceKey syntheticTrustedTerminal(Scope scope) {
        Instant now = Instant.now();
        UUID terminalId = UUID.randomUUID();
        var terminal = new Terminal(
            terminalId, scope.merchantId(), scope.storeId(), "TEST-" + terminalId.toString().substring(0, 8),
            now.minusSeconds(180));
        // Test fixture, not a production terminal-activation API.
        terminal.activateAfterVerifiedEnrollment(now.minusSeconds(30));
        terminalRepository.saveAndFlush(terminal);

        var challenge = new TerminalEnrollmentChallenge(
            UUID.randomUUID(), scope.merchantId(), scope.storeId(), terminalId,
            scope.userId(), "d".repeat(64), now.minusSeconds(120), now.plusSeconds(120));
        challenge.consume(now.minusSeconds(50), "a".repeat(64));
        challengeRepository.saveAndFlush(challenge);

        var key = new TrustedTerminalDeviceKey(
            UUID.randomUUID(), scope.merchantId(), scope.storeId(), terminalId,
            "MCowBQYDK2VwAyEA", "a".repeat(64), "TEST_ISSUER", "b".repeat(64),
            scope.userId(), now.minusSeconds(130), now.plusSeconds(3600),
            now.minusSeconds(125));
        trustedKeyRepository.saveAndFlush(key);
        activationRepository.saveAndFlush(new TerminalActivationRecord(
            UUID.randomUUID(), scope.merchantId(), scope.storeId(), terminalId,
            challenge.getId(), key.getId(), scope.userId(), "TEST_ISSUER",
            "c".repeat(64), now.plusSeconds(1800), now.minusSeconds(30)));
        return key;
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
            internalLookup(Scope scope, UUID terminalId, String barcode) {
        return get("/api/v1/internal-catalog/items/lookup")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + scope.bearer())
            .param("merchantId", scope.merchantId().toString())
            .param("storeId", scope.storeId().toString())
            .param("terminalId", terminalId.toString())
            .param("barcode", barcode);
    }

    @Test
    void syntheticAttestedTerminalReturnsOnlyMerchantScopedExactUnpricedIdentity()
            throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        Scope other = scope(MerchantRole.OWNER);
        UUID ownerProduct = registerProduct(owner, "SKU-OWNER", "000000000123");
        registerProduct(other, "SKU-OTHER", "000000000123");
        var ownerKey = syntheticTrustedTerminal(owner);
        var otherKey = syntheticTrustedTerminal(other);

        mvc.perform(internalLookup(owner, ownerKey.getTerminalId(), "000000000123")
                .header("X-Identity-Id", "fake-other-owner"))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.status").value("FOUND"))
            .andExpect(jsonPath("$.item.barcode").value("000000000123"))
            .andExpect(jsonPath("$.item.stockCode").value("SKU-OWNER"))
            .andExpect(jsonPath("$.item.description").value("Elma"))
            .andExpect(jsonPath("$.item.price").doesNotExist())
            .andExpect(jsonPath("$.item.stock").doesNotExist())
            .andExpect(jsonPath("$.item.tax").doesNotExist())
            .andExpect(jsonPath("$.price").doesNotExist())
            .andExpect(jsonPath("$.payment").doesNotExist());
        mvc.perform(internalLookup(other, otherKey.getTerminalId(), "000000000123"))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.status").value("FOUND"))
            .andExpect(jsonPath("$.item.stockCode").value("SKU-OTHER"));

        // The first owner's scope must not be borrowed by the other owner's JWT.
        mvc.perform(get("/api/v1/internal-catalog/items/lookup")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + other.bearer())
                .param("merchantId", owner.merchantId().toString())
                .param("storeId", owner.storeId().toString())
                .param("terminalId", ownerKey.getTerminalId().toString())
                .param("barcode", "000000000123"))
            .andExpect(status().isForbidden());

        mvc.perform(internalLookup(owner, ownerKey.getTerminalId(), "000000000999"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("NOT_FOUND"))
            .andExpect(jsonPath("$.item").value(org.hamcrest.Matchers.nullValue()));

        // Retire exact product through the real admin API. No zero-price fallback.
        mvc.perform(disable(owner, ownerProduct, version(ownerProduct)))
            .andExpect(status().isOk());
        mvc.perform(internalLookup(owner, ownerKey.getTerminalId(), "000000000123"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("NOT_FOUND"))
            .andExpect(jsonPath("$.item").value(org.hamcrest.Matchers.nullValue()));
        // Same barcode still belongs to other merchant; no tenant-wide tombstone.
        mvc.perform(internalLookup(other, otherKey.getTerminalId(), "000000000123"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.item.stockCode").value("SKU-OTHER"));
    }

    @Test
    void revokingSyntheticTrustedKeyInvalidatesPreviouslySuccessfulLookup()
            throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        registerProduct(owner, "SKU-REV", "0000000456");
        var key = syntheticTrustedTerminal(owner);
        mvc.perform(internalLookup(owner, key.getTerminalId(), "0000000456"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("FOUND"));
        key.revoke(Instant.now());
        trustedKeyRepository.saveAndFlush(key);
        mvc.perform(internalLookup(owner, key.getTerminalId(), "0000000456"))
            .andExpect(status().isForbidden());
    }


    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
            internalSearch(Scope scope, UUID terminalId, String query, int page, int limit) {
        return get("/api/v1/internal-catalog/items/search")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + scope.bearer())
            .param("merchantId", scope.merchantId().toString())
            .param("storeId", scope.storeId().toString())
            .param("terminalId", terminalId.toString())
            .param("query", query)
            .param("page", String.valueOf(page))
            .param("limit", String.valueOf(limit));
    }

    @Test
    void catalogPagesPreservePostgresqlUnsignedUuidTiesForOwnerAndAttestedSearch() throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        Instant time = Instant.parse("2026-12-01T00:00:00Z");
        UUID high = UUID.fromString("f0000000-0000-0000-0000-00000000c001");
        UUID low = UUID.fromString("70000000-0000-0000-0000-00000000c001");
        UUID newest = UUID.fromString("00000000-0000-0000-0000-00000000c001");
        for (var id : List.of(low, newest, high)) {
            String sku = id.equals(high) ? "SKU-01" : id.equals(low) ? "sku-01" : "SKU-1";
            String alias = id.equals(high) ? "000123" : id.equals(low) ? "00123" : "123";
            Instant created = id.equals(newest) ? time.plusSeconds(1) : time;
            productRows.saveAndFlush(new InternalCatalogProduct(id, owner.merchantId(), sku, "Elma", created));
            barcodes.saveAndFlush(new InternalCatalogBarcode(UUID.randomUUID(), owner.merchantId(), id, alias, created));
        }
        var key = syntheticTrustedTerminal(owner);
        for (boolean attested : List.of(false, true)) {
            var first = attested ? internalSearch(owner, key.getTerminalId(), "Elma", 0, 2)
                : list(owner, 0, 2);
            var second = attested ? internalSearch(owner, key.getTerminalId(), "Elma", 1, 2)
                : list(owner, 1, 2);
            mvc.perform(first).andExpect(status().isOk()).andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.products.length()").value(2))
                .andExpect(jsonPath("$.products[0].id").value(newest.toString()))
                .andExpect(jsonPath("$.products[1].id").value(high.toString()))
                .andExpect(jsonPath("$.products[1].barcodes[0]").value("000123"));
            mvc.perform(second).andExpect(status().isOk()).andExpect(jsonPath("$.hasNext").value(false))
                .andExpect(jsonPath("$.products.length()").value(1))
                .andExpect(jsonPath("$.products[0].id").value(low.toString()))
                .andExpect(jsonPath("$.products[0].sku").value("sku-01"))
                .andExpect(jsonPath("$.products[0].barcodes[0]").value("00123"));
        }
    }

    @Test
    void searchRequiresTrustedTerminalAndNeverReturnsTenantForeignOrMoney()
            throws Exception {
        Scope owner = scope(MerchantRole.OWNER), other = scope(MerchantRole.OWNER);
        UUID visible = registerProduct(owner, "SKU-SEARCH", "000002345");
        registerProduct(other, "SKU-SEARCH", "000002345");
        var key = syntheticTrustedTerminal(owner);
        mvc.perform(internalSearch(owner, key.getTerminalId(), "SKU-SEARCH", 0, 20))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.merchantId").value(owner.merchantId().toString()))
            .andExpect(jsonPath("$.storeId").value(owner.storeId().toString()))
            .andExpect(jsonPath("$.products.length()").value(1))
            .andExpect(jsonPath("$.products[0].id").value(visible.toString()))
            .andExpect(jsonPath("$.products[0].sku").value("SKU-SEARCH"))
            .andExpect(jsonPath("$.products[0].barcodes[0]").value("000002345"))
            .andExpect(jsonPath("$.products[0].price").doesNotExist())
            .andExpect(jsonPath("$.products[0].stock").doesNotExist())
            .andExpect(jsonPath("$.products[0].tax").doesNotExist())
            .andExpect(jsonPath("$.hasNext").value(false));
        mvc.perform(internalSearch(owner, key.getTerminalId(), "NOT-MATCHING", 0, 20))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.products.length()").value(0));

        mvc.perform(internalSearch(owner, UUID.randomUUID(), "SKU-SEARCH", 0, 20))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/internal-catalog/items/search")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + other.bearer())
                .param("merchantId", owner.merchantId().toString())
                .param("storeId", owner.storeId().toString())
                .param("terminalId", key.getTerminalId().toString())
                .param("query", "SKU-SEARCH"))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/internal-catalog/items/search")
                .header("X-Identity-Id", "forged-owner")
                .param("merchantId", owner.merchantId().toString())
                .param("storeId", owner.storeId().toString())
                .param("terminalId", key.getTerminalId().toString())
                .param("query", "SKU-SEARCH"))
            .andExpect(status().isUnauthorized());
        mvc.perform(internalSearch(owner, key.getTerminalId(), " SKU-SEARCH", 0, 20))
            .andExpect(status().isBadRequest());
        mvc.perform(internalSearch(owner, key.getTerminalId(), "SKU-SEARCH", 0, 21))
            .andExpect(status().isBadRequest());

        mvc.perform(disable(owner, visible, version(visible)))
            .andExpect(status().isOk());
        mvc.perform(internalSearch(owner, key.getTerminalId(), "SKU-SEARCH", 0, 20))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.products.length()").value(0));
        key.revoke(Instant.now());
        trustedKeyRepository.saveAndFlush(key);
        mvc.perform(internalSearch(owner, key.getTerminalId(), "SKU-SEARCH", 0, 20))
            .andExpect(status().isForbidden());
    }


    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder addAlias(
            Scope caller, UUID productId, long expectedVersion, String barcode) {
        return post("/api/v1/internal-catalog/products/" + productId + "/barcodes")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + caller.bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"merchantId":"%s","storeId":"%s","expectedVersion":%d,
                 "barcode":"%s"}
                """.formatted(caller.merchantId(), caller.storeId(), expectedVersion, barcode));
    }

    @Test
    void ownerAddsImmutableSecondBarcodeWithVersionedAuditAndListVisibility()
            throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        UUID productId = registerProduct(owner, "SKU-ALIAS", "0000001234");
        long initial = version(productId);

        mvc.perform(addAlias(owner, productId, initial, "0000005678"))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.id").value(productId.toString()))
            .andExpect(jsonPath("$.sku").value("SKU-ALIAS"))
            .andExpect(jsonPath("$.version").value(initial + 1))
            .andExpect(jsonPath("$.price").doesNotExist())
            .andExpect(jsonPath("$.stock").doesNotExist());
        assertEquals(productId, barcodes.findByMerchantIdAndBarcode(
            owner.merchantId(), "0000005678").orElseThrow().getProductId());
        assertEquals(productId, barcodes.findByMerchantIdAndBarcode(
            owner.merchantId(), "0000001234").orElseThrow().getProductId());
        mvc.perform(list(owner, 0, 20))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.products[0].barcodes.length()").value(2))
            .andExpect(jsonPath("$.products[0].barcodes[0]").value("0000001234"))
            .andExpect(jsonPath("$.products[0].barcodes[1]").value("0000005678"));

        mvc.perform(addAlias(owner, productId, initial, "0000009999"))
            .andExpect(status().isConflict());
        mvc.perform(addAlias(owner, productId, initial + 1, "0000005678"))
            .andExpect(status().isConflict());
        assertTrue(barcodes.findByMerchantIdAndBarcode(
            owner.merchantId(), "0000009999").isEmpty());
        assertEquals(initial + 1, version(productId));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events WHERE merchant_id = ?
              AND subject_id = ? AND action = 'INTERNAL_CATALOG_BARCODE_ADDED'
            """, Integer.class, owner.merchantId(), productId));
    }

    @Test
    void aliasRejectsOtherTenantCashierDisabledProductAndMalformedFields()
            throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        Scope outsider = scope(MerchantRole.OWNER);
        Scope cashier = scope(MerchantRole.CASHIER);
        UUID productId = registerProduct(owner, "SKU-LOCKED", "0000000011");
        long initial = version(productId);
        mvc.perform(addAlias(outsider, productId, initial, "0000000022"))
            .andExpect(status().isNotFound());
        // Build a request with ONLY the cashier's bearer. Appending a second
        // Authorization header to addAlias(owner, ...) leaves the first OWNER
        // token active and is not a valid negative security test.
        mvc.perform(post("/api/v1/internal-catalog/products/" + productId + "/barcodes")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + cashier.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"merchantId":"%s","storeId":"%s","expectedVersion":%d,
                     "barcode":"0000000033"}
                    """.formatted(owner.merchantId(), owner.storeId(), initial)))
            .andExpect(status().isForbidden());
        mvc.perform(addAlias(owner, productId, initial, "bad barcode"))
            .andExpect(status().isBadRequest());
        mvc.perform(addAlias(owner, productId, -1, "0000000033"))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/internal-catalog/products/" + productId + "/barcodes")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"merchantId":"%s","storeId":"%s","expectedVersion":%d,
                     "barcode":"0000000033","price":5}
                    """.formatted(owner.merchantId(), owner.storeId(), initial)))
            .andExpect(status().isBadRequest());
        assertEquals(initial, version(productId));
        assertTrue(barcodes.findByMerchantIdAndBarcode(
            owner.merchantId(), "0000000033").isEmpty());

        mvc.perform(disable(owner, productId, initial)).andExpect(status().isOk());
        mvc.perform(addAlias(owner, productId, initial + 1, "0000000044"))
            .andExpect(status().isNotFound());
        assertTrue(barcodes.findByMerchantIdAndBarcode(
            owner.merchantId(), "0000000044").isEmpty());
    }

    @Test
    void managerCannotStealBarcodeEvenAfterItsOriginalProductWasDisabled()
            throws Exception {
        Scope manager = scope(MerchantRole.MANAGER);
        UUID original = registerProduct(manager, "SKU-ORIGINAL", "012345678");
        UUID other = registerProduct(manager, "SKU-OTHER", "987654321");
        long firstVersion = version(original);
        mvc.perform(disable(manager, original, firstVersion))
            .andExpect(status().isOk());
        long otherVersion = version(other);
        mvc.perform(addAlias(manager, other, otherVersion, "012345678"))
            .andExpect(status().isConflict());
        assertEquals(otherVersion, version(other));
        assertEquals(original, barcodes.findByMerchantIdAndBarcode(
            manager.merchantId(), "012345678").orElseThrow().getProductId());
    }


    @Test
    void lastAllowedAliasSucceedsAndOverflowDoesNotMutateVersionOrAudit() throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        UUID productId = registerProduct(owner, "SKU-LIMIT", "0000000001");
        long initial = version(productId);
        var fixtures = java.util.stream.IntStream.range(0, 198)
            .mapToObj(i -> new InternalCatalogBarcode(UUID.randomUUID(), owner.merchantId(),
                productId, "FIXTURE-" + i, Instant.now())).toList();
        barcodes.saveAllAndFlush(fixtures);
        assertEquals(199L, barcodes.countByMerchantIdAndProductId(owner.merchantId(), productId));

        mvc.perform(addAlias(owner, productId, initial, "LAST-ALLOWED"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.version").value(initial + 1));
        mvc.perform(list(owner, 0, 20)).andExpect(status().isOk())
            .andExpect(jsonPath("$.products[0].barcodes.length()").value(200));
        mvc.perform(addAlias(owner, productId, initial + 1, "OVER-LIMIT"))
            .andExpect(status().isConflict());

        assertEquals(200L, barcodes.countByMerchantIdAndProductId(owner.merchantId(), productId));
        assertEquals(initial + 1, version(productId));
        assertTrue(barcodes.findByMerchantIdAndBarcode(owner.merchantId(), "OVER-LIMIT").isEmpty());
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events WHERE merchant_id = ?
              AND subject_id = ? AND action = 'INTERNAL_CATALOG_BARCODE_ADDED'
            """, Integer.class, owner.merchantId(), productId));
    }


    private List<Integer> raceAliasRequests(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder first,
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder second)
            throws Exception {
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var a = executor.submit(() -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Alias race start timed out");
                }
                return mvc.perform(first).andReturn().getResponse().getStatus();
            });
            var b = executor.submit(() -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Alias race start timed out");
                }
                return mvc.perform(second).andReturn().getResponse().getStatus();
            });
            assertTrue(ready.await(10, TimeUnit.SECONDS), "Both request workers ready");
            start.countDown();
            return List.of(a.get(30, TimeUnit.SECONDS), b.get(30, TimeUnit.SECONDS));
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    private int barcodeAddedAuditCount(UUID merchantId, UUID productId) {
        return jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events WHERE merchant_id = ?
              AND subject_id = ? AND action = 'INTERNAL_CATALOG_BARCODE_ADDED'
            """, Integer.class, merchantId, productId);
    }

    @Test
    void concurrentFinalAliasRequestsCommitExactlyOneVersionAndAudit() throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        UUID productId = registerProduct(owner, "SKU-RACE-LIMIT", "0000000001");
        long initial = version(productId);
        barcodes.saveAllAndFlush(java.util.stream.IntStream.range(0, 198)
            .mapToObj(i -> new InternalCatalogBarcode(UUID.randomUUID(), owner.merchantId(),
                productId, "RACE-FIXTURE-" + i, Instant.now())).toList());
        assertEquals(199L, barcodes.countByMerchantIdAndProductId(owner.merchantId(), productId));

        List<Integer> statuses = raceAliasRequests(
            addAlias(owner, productId, initial, "RACE-A"),
            addAlias(owner, productId, initial, "RACE-B"));
        assertEquals(List.of(200, 409), statuses.stream().sorted().toList());

        String winner = statuses.get(0) == 200 ? "RACE-A" : "RACE-B";
        String loser = statuses.get(0) == 200 ? "RACE-B" : "RACE-A";
        assertEquals(productId, barcodes.findByMerchantIdAndBarcode(owner.merchantId(), winner)
            .orElseThrow().getProductId());
        assertTrue(barcodes.findByMerchantIdAndBarcode(owner.merchantId(), loser).isEmpty());
        assertEquals(200L, barcodes.countByMerchantIdAndProductId(owner.merchantId(), productId));
        assertEquals(initial + 1, version(productId));
        assertEquals(1, barcodeAddedAuditCount(owner.merchantId(), productId));
        mvc.perform(list(owner, 0, 20)).andExpect(status().isOk())
            .andExpect(jsonPath("$.products[0].barcodes.length()").value(200));
    }

    @Test
    void concurrentSameAliasAcrossProductsRollsBackLosingProductVersion() throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        UUID first = registerProduct(owner, "SKU-RACE-FIRST", "0000000101");
        UUID second = registerProduct(owner, "SKU-RACE-SECOND", "0000000202");
        long firstVersion = version(first), secondVersion = version(second);
        String shared = "0000000303";

        List<Integer> statuses = raceAliasRequests(
            addAlias(owner, first, firstVersion, shared),
            addAlias(owner, second, secondVersion, shared));
        assertEquals(List.of(200, 409), statuses.stream().sorted().toList());

        boolean firstWon = statuses.get(0) == 200;
        UUID winner = firstWon ? first : second;
        UUID loser = firstWon ? second : first;
        assertEquals(winner, barcodes.findByMerchantIdAndBarcode(owner.merchantId(), shared)
            .orElseThrow().getProductId());
        assertEquals(2L, barcodes.countByMerchantIdAndProductId(owner.merchantId(), winner));
        assertEquals(1L, barcodes.countByMerchantIdAndProductId(owner.merchantId(), loser));
        assertEquals(firstVersion + (firstWon ? 1 : 0), version(first));
        assertEquals(secondVersion + (firstWon ? 0 : 1), version(second));
        assertEquals(1, barcodeAddedAuditCount(owner.merchantId(), winner));
        assertEquals(0, barcodeAddedAuditCount(owner.merchantId(), loser));
        assertEquals(first, barcodes.findByMerchantIdAndBarcode(owner.merchantId(), "0000000101")
            .orElseThrow().getProductId());
        assertEquals(second, barcodes.findByMerchantIdAndBarcode(owner.merchantId(), "0000000202")
            .orElseThrow().getProductId());
    }


    @Test
    void persistedControlLabelIsNotPublishedByCatalogReadServices() throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        UUID productId = registerProduct(owner, "SKU-HISTORICAL", "0000000789");
        String actor = users.findById(owner.userId()).orElseThrow().getIdentityId();
        long originalVersion = version(productId);
        String historical = "Elma\tKutu";
        // V36 accepts this historical/direct-import value: btrim only trims spaces.
        assertEquals(1, jdbc.update(
            "UPDATE pos_internal_catalog_products SET description = ? WHERE id = ?",
            historical, productId));
        assertThrows(IllegalStateException.class, () -> catalogService.listProducts(
            actor, owner.merchantId(), owner.storeId(), 0, 20));
        assertThrows(IllegalStateException.class, () -> catalogService.findByBarcode(
            actor, owner.merchantId(), owner.storeId(), "0000000789"));

        // Reads must not silently rewrite, delete or normalize the stored identity.
        assertEquals(historical, jdbc.queryForObject(
            "SELECT description FROM pos_internal_catalog_products WHERE id = ?",
            String.class, productId));
        assertEquals(originalVersion, version(productId));
        assertEquals(1, jdbc.queryForObject(
            "SELECT count(*) FROM pos_audit_events WHERE merchant_id = ? AND subject_id = ?",
            Integer.class, owner.merchantId(), productId));

        catalogService.renameDescription(actor, owner.merchantId(), owner.storeId(),
            productId, originalVersion, "İncir 🍎");
        var repaired = catalogService.listProducts(
            actor, owner.merchantId(), owner.storeId(), 0, 20).products().getFirst();
        assertEquals("İncir 🍎", repaired.description());
        assertEquals(List.of("0000000789"), repaired.barcodes());
        assertEquals("İncir 🍎", catalogService.findByBarcode(
            actor, owner.merchantId(), owner.storeId(), "0000000789").orElseThrow().description());
    }

}
