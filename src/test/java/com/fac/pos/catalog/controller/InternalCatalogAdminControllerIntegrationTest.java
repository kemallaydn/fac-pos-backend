package com.fac.pos.catalog.controller;

import static org.junit.jupiter.api.Assertions.*;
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
import org.springframework.http.MediaType;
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

    private record Scope(UUID merchantId, UUID storeId, String bearer) {}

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
        return new Scope(merchantId, storeId, bearer);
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
}
