package com.fac.pos.pricing.controller;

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
import com.fac.pos.catalog.service.InternalCatalogMasterService;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.pricing.repository.InternalPriceDraftRepository;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Real signed bearer, active tenant/store RBAC, V37, exact minor decimal text. */
@Testcontainers
@AutoConfigureMockMvc
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false",
    "fac.pos.catalog.internal-master-enabled=true",
    "fac.pos.pricing.internal-draft-enabled=true"
})
class InternalPriceDraftAdminControllerIntegrationTest {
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
    @Autowired InternalCatalogMasterService catalog;
    @Autowired InternalPriceDraftRepository drafts;
    @Autowired JdbcTemplate jdbc;

    private record Scope(UUID merchantId, UUID storeId, String actor, String bearer) {}

    private Scope scope(MerchantRole role) {
        var now = Instant.now();
        UUID merchantId = UUID.randomUUID(), storeId = UUID.randomUUID(), userId = UUID.randomUUID();
        String identity = "price-http-" + UUID.randomUUID();
        merchants.saveAndFlush(new Merchant(merchantId,
            "PHTTP-" + merchantId.toString().substring(0, 8), "Price HTTP", now));
        stores.saveAndFlush(new Store(storeId, merchantId, "STORE-1", "Draft Store", now));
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
        return new Scope(merchantId, storeId, identity, bearer);
    }

    private UUID product(Scope owner, String sku, String barcode) {
        return catalog.register(owner.actor(), owner.merchantId(),
            owner.storeId(), sku, "Elma", barcode).id();
    }

    private static String createBody(Scope scope, UUID productId, String amount) {
        return """
            {"merchantId":"%s","storeId":"%s","productId":"%s",
             "currencyCode":"TRY","minorDigits":2,"unitPriceMinor":"%s"}
            """.formatted(scope.merchantId(), scope.storeId(), productId, amount);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder create(
            Scope scope, UUID product, String amount) {
        return post("/api/v1/internal-price-drafts")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + scope.bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content(createBody(scope, product, amount));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder lookup(
            Scope scope, UUID productId, String currencyCode) {
        return get("/api/v1/internal-price-drafts")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + scope.bearer())
            .param("merchantId", scope.merchantId().toString())
            .param("storeId", scope.storeId().toString())
            .param("productId", productId.toString())
            .param("currencyCode", currencyCode);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder read(
            Scope scope, UUID draftId) {
        return get("/api/v1/internal-price-drafts/" + draftId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + scope.bearer())
            .param("merchantId", scope.merchantId().toString())
            .param("storeId", scope.storeId().toString());
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder revise(
            Scope scope, UUID draftId, String version, String amount) {
        return patch("/api/v1/internal-price-drafts/" + draftId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + scope.bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"merchantId":"%s","storeId":"%s",
                 "expectedVersion":"%s","unitPriceMinor":"%s"}
                """.formatted(scope.merchantId(), scope.storeId(), version, amount));
    }

    private UUID draftId(Scope scope, UUID productId) {
        return jdbc.queryForObject("""
            SELECT id FROM pos_internal_price_drafts
            WHERE merchant_id = ? AND store_id = ? AND product_id = ?
            """, UUID.class, scope.merchantId(), scope.storeId(), productId);
    }

    @Test
    void ownerStoresExactHugeMinorStringAndVersionedPatchWithoutPricePublication()
            throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        UUID productId = product(owner, "SKU-LONG", "000001121");
        mvc.perform(create(owner, productId, "9007199254740993")
                .header("X-Identity-Id", "forged-manager"))
            .andExpect(status().isCreated())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.productId").value(productId.toString()))
            .andExpect(jsonPath("$.currencyCode").value("TRY"))
            .andExpect(jsonPath("$.minorDigits").value(2))
            .andExpect(jsonPath("$.unitPriceMinor").value("9007199254740993"))
            .andExpect(jsonPath("$.version").value("0"))
            .andExpect(jsonPath("$.state").value("DRAFT"))
            .andExpect(jsonPath("$.price").doesNotExist())
            .andExpect(jsonPath("$.stock").doesNotExist())
            .andExpect(jsonPath("$.taxRate").doesNotExist())
            .andExpect(jsonPath("$.active").doesNotExist());
        UUID draftId = draftId(owner, productId);
        mvc.perform(lookup(owner, productId, "TRY"))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.id").value(draftId.toString()))
            .andExpect(jsonPath("$.unitPriceMinor").value("9007199254740993"))
            .andExpect(jsonPath("$.state").value("DRAFT"));
        mvc.perform(lookup(owner, productId, "EUR")).andExpect(status().isNotFound());
        mvc.perform(lookup(owner, productId, "try")).andExpect(status().isBadRequest());
        mvc.perform(read(owner, draftId))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.unitPriceMinor").value("9007199254740993"))
            .andExpect(jsonPath("$.version").value("0"));
        mvc.perform(revise(owner, draftId, "0", "9007199254740995"))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.unitPriceMinor").value("9007199254740995"))
            .andExpect(jsonPath("$.version").value("1"))
            .andExpect(jsonPath("$.state").value("DRAFT"));
        mvc.perform(revise(owner, draftId, "0", "9007199254740997"))
            .andExpect(status().isConflict());
        assertEquals(9_007_199_254_740_995L,
            drafts.findById(draftId).orElseThrow().getUnitPriceMinor());
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id = ? AND subject_id = ?
              AND action = 'INTERNAL_PRICE_DRAFT_REVISED'
            """, Integer.class, owner.merchantId(), draftId));
    }

    @Test
    void duplicateDraftIs409AndManagerHasOwnScopeButNotForeignStore() throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        Scope foreign = scope(MerchantRole.OWNER);
        Scope manager = scope(MerchantRole.MANAGER);
        UUID id = product(owner, "SKU-SCOPE", "000001122");
        mvc.perform(create(owner, id, "10000")).andExpect(status().isCreated());
        mvc.perform(create(owner, id, "12000")).andExpect(status().isConflict());
        UUID draftId = draftId(owner, id);
        mvc.perform(read(foreign, draftId)).andExpect(status().isNotFound());
        mvc.perform(lookup(foreign, id, "TRY")).andExpect(status().isNotFound());
        mvc.perform(read(manager, draftId)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/internal-price-drafts/" + draftId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + foreign.bearer())
                .param("merchantId", owner.merchantId().toString())
                .param("storeId", owner.storeId().toString()))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/internal-price-drafts")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + manager.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(createBody(owner, id, "10000")))
            .andExpect(status().isForbidden());
        assertEquals("DRAFT", jdbc.queryForObject(
            "SELECT state FROM pos_internal_price_drafts WHERE id = ?",
            String.class, draftId));
    }

    @Test
    void cashierAuditorAndForgedActorNeverCreateOrReviseDrafts() throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        Scope cashier = scope(MerchantRole.CASHIER);
        Scope auditor = scope(MerchantRole.AUDITOR);
        UUID productId = product(owner, "SKU-LOCKED", "000001123");
        mvc.perform(create(owner, productId, "125")).andExpect(status().isCreated());
        UUID draftId = draftId(owner, productId);
        mvc.perform(create(cashier, productId, "126")).andExpect(status().isForbidden());
        mvc.perform(read(auditor, draftId)).andExpect(status().isForbidden());
        mvc.perform(lookup(auditor, productId, "TRY"))
            .andExpect(status().isForbidden());
        mvc.perform(revise(cashier, draftId, "0", "500"))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/internal-price-drafts")
                .header("X-Identity-Id", "forged-owner")
                .contentType(MediaType.APPLICATION_JSON)
                .content(createBody(owner, productId, "1000")))
            .andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/v1/internal-price-drafts/" + draftId)
                .header("X-Identity-Id", "forged-owner")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"merchantId":"%s","storeId":"%s",
                     "expectedVersion":"0","unitPriceMinor":"300"}
                    """.formatted(owner.merchantId(), owner.storeId())))
            .andExpect(status().isUnauthorized());
        assertEquals(125L, drafts.findById(draftId).orElseThrow().getUnitPriceMinor());
    }

    @Test
    void monetaryTamperingTypeConfusionAndOverflowFailWithoutWriting() throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        UUID productId = product(owner, "SKU-BAD", "000001124");
        String valid = createBody(owner, productId, "100");
        for (String field : new String[]{"price", "stock", "vatRate", "taxRate",
                "provider", "source", "state", "active", "actorIdentityId"}) {
            mvc.perform(post("/api/v1/internal-price-drafts")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.bearer())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(valid.replace("\"unitPriceMinor\":\"100\"",
                        "\"unitPriceMinor\":\"100\",\"" + field + "\":\"forged\"")))
                .andExpect(status().isBadRequest());
        }
        mvc.perform(create(owner, productId, "0")).andExpect(status().isBadRequest());
        mvc.perform(create(owner, productId, "9223372036854775808"))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/internal-price-drafts")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(valid.replace("\"unitPriceMinor\":\"100\"",
                    "\"unitPriceMinor\":100")))
            .andExpect(status().isBadRequest());
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_price_drafts
            WHERE merchant_id = ? AND product_id = ?
            """, Integer.class, owner.merchantId(), productId));
    }
}
