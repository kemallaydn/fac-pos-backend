package com.fac.pos.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

import com.aes.identitylogin.security.IdentityLoginAuthenticationFilter;
import com.aes.identitylogin.core.model.LoginSession;
import com.aes.identitylogin.core.model.LoginIdentity;
import com.aes.identitylogin.core.model.LocalLoginMethod;
import com.aes.identitylogin.core.model.LocalMethodType;
import com.aes.identitylogin.core.model.IdentityStatus;
import com.aes.identitylogin.core.port.IdentityStore;
import com.aes.identitylogin.core.port.LocalMethodStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.fac.pos.identity.service.PosLoginAttemptLimiter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.aes.identitylogin.core.model.SessionStatus;
import com.aes.identitylogin.core.model.TokenIssuance;
import com.aes.identitylogin.core.port.LoginSessionStore;
import com.aes.identitylogin.core.port.TokenService;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.entity.StoreAssignment;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.authorization.repository.StoreAssignmentRepository;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.store.entity.Store;
import com.fac.pos.store.repository.StoreRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import com.fac.pos.authorization.service.OperatorProvisioningService;
import org.springframework.context.ApplicationContext;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.user.repository.PosUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Integration gate: released identity-login schema, starter, FAC POS repos and Flyway. */
@Testcontainers
@AutoConfigureMockMvc
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false",
    "fac.pos.identity.password-login-enabled=true",
    "fac.pos.identity.rate-limit-hmac-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
})
class IdentityLoginStarterContextTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        properties.add("spring.datasource.username", POSTGRES::getUsername);
        properties.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping requestMappings;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private IdentityStore identityStore;

    @Autowired
    private LocalMethodStore localMethodStore;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PosLoginAttemptLimiter loginLimiter;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private LoginSessionStore sessions;

    @Autowired
    private IdentityLoginAuthenticationFilter filter;

    @Autowired
    private CurrentPosIdentity identity;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private MerchantRepository merchants;

    @Autowired
    private PosUserRepository users;

    @Autowired
    private StoreRepository stores;

    @Autowired
    private MerchantMembershipRepository memberships;

    @Autowired
    private StoreAssignmentRepository assignments;

    /**
     * Inspect Spring's ACTUAL registered application routes, not only the
     * manually maintained OpenAPI document. Any newly exposed POS controller
     * breaks CI until its authorization and public contract are reviewed.
     * Spring Boot's own /error or actuator handlers are intentionally outside
     * com.fac.pos and subject to separate platform controls.
     */
    @Test
    void actualApplicationRouteInventoryMustMatchShippedReadOnlyApi() {
        Set<String> registeredRoutes = new HashSet<>();
        requestMappings.getHandlerMethods().forEach((mapping, handler) -> {
            if (!handler.getBeanType().getPackageName().startsWith("com.fac.pos.")) {
                return;
            }
            Set<RequestMethod> methods = mapping.getMethodsCondition().getMethods();
            assertEquals(1, methods.size(),
                "Each FAC POS controller method must declare exactly one HTTP verb");
            assertNotNull(mapping.getPathPatternsCondition(),
                "FAC POS endpoints must use explicit path patterns");
            for (String path : mapping.getPathPatternsCondition().getPatternValues()) {
                registeredRoutes.add(methods.iterator().next().name() + " " + path);
            }
        });
        assertEquals(Set.of(
            "GET /api/v1/system/ping",
            "GET /api/v1/auth/me",
            "GET /api/v1/auth/context",
            "GET /api/v1/catalog/items/lookup",
            "GET /api/v1/terminals/eligible",
            "GET /api/v1/merchants/{merchantId}/operators",
            "GET /api/v1/merchants/{merchantId}/audit-events",
            "GET /api/v1/reconciliation/open-cases",
            "GET /api/v1/reports/day-sales",
            "GET /api/v1/reports/day-sales-with-refunds",
            "GET /api/v1/reports/day-sales-with-refunds-and-cash",
            "GET /api/v1/financial-actions/pending",
            "GET /api/v1/financial-actions/pending/{requestId}",
            "GET /api/v1/financial-actions/pending/{requestId}/status",
            "GET /api/v1/financial-actions/history",
            "GET /api/v1/sale-recovery/status",
            "GET /api/v1/sale-recovery/reconciliation",
            "GET /api/v1/sale-recovery/evidence",
            "GET /api/v1/sale-recovery/review-requests",
            "GET /api/v1/sale-recovery/review-requests/{requestId}",
            "POST /api/v1/sale-recovery/review-requests/{requestId}/submit",
            "POST /api/v1/financial-actions/pending/{requestId}/reject",
            "GET /api/v1/identity-drafts/{id}",
            "GET /api/v1/identity-drafts/recent",
            "GET /api/v1/identity-drafts",
            "POST /api/v1/identity-drafts",
            "PUT /api/v1/identity-drafts/{id}",
            "DELETE /api/v1/identity-drafts/{id}",
            "POST /api/v1/auth/password-login",
            "POST /api/v1/auth/logout"), registeredRoutes,
            "Unexpected FAC POS HTTP route: review authorization, threat model and OpenAPI first");
    }

    @Test
    void realAuthenticatedJwtCannotAccessUnimplementedFinancialMutations() throws Exception {
        String jwt = activeToken("no-finance-route-" + UUID.randomUUID());
        for (String uri : List.of(
                "/api/v1/sales",
                "/api/v1/payments/charge",
                "/api/v1/payments/refund",
                "/api/v1/reconciliation/resolve",
                "/api/v1/provider-reference/rotate",
                "/api/v1/provider-reference/audit")) {
            mvc.perform(post(uri)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{}"))
                .andExpect(status().isForbidden());
        }
    }

    @Test
    void unauthenticatedRequestCannotTrustForgedIdentityHeader() throws Exception {
        mvc.perform(get("/api/v1/auth/me"))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/me").header("X-Identity-Id", "owner"))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/context").header("X-Identity-Id", "owner"))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/identity-drafts/" + UUID.randomUUID())
                .param("merchantId", UUID.randomUUID().toString())
                .param("storeId", UUID.randomUUID().toString())
                .param("terminalId", UUID.randomUUID().toString())
                .header("X-Identity-Id", "owner"))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/identity-drafts")
                .param("merchantId", UUID.randomUUID().toString())
                .param("storeId", UUID.randomUUID().toString())
                .param("terminalId", UUID.randomUUID().toString())
                .header("X-Identity-Id", "forged-owner"))
            .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/v1/identity-drafts/" + UUID.randomUUID())
                .param("merchantId", UUID.randomUUID().toString())
                .param("storeId", UUID.randomUUID().toString())
                .param("terminalId", UUID.randomUUID().toString())
                .param("expectedVersion", "1")
                .header("X-Identity-Id", "forged-owner"))
            .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/identity-drafts")
                .header("X-Identity-Id", "owner")
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/merchants/" + UUID.randomUUID() + "/operators")
                .header("X-Identity-Id", "forged-owner"))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/merchants/" + UUID.randomUUID() + "/audit-events")
                .header("X-Identity-Id", "forged-owner"))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/terminals/eligible")
                .param("merchantId", UUID.randomUUID().toString())
                .param("storeId", UUID.randomUUID().toString())
                .header("X-Identity-Id", "owner"))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/catalog/items/lookup")
                .param("merchantId", UUID.randomUUID().toString())
                .param("storeId", UUID.randomUUID().toString())
                .param("terminalId", UUID.randomUUID().toString())
                .param("barcode", "8690123456789")
                .header("X-Identity-Id", "owner"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void authenticatedIdentityWithoutPosUserGetsForbidden() throws Exception {
        String jwt = activeToken("not-provisioned-" + UUID.randomUUID());
        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/auth/context").header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt))
            .andExpect(status().isForbidden());
    }

    @Test
    void activatedPosUserCanReadOnlyOwnIdentity() throws Exception {
        String externalId = "identity-" + UUID.randomUUID();
        PosUser user = users.saveAndFlush(new PosUser(UUID.randomUUID(), externalId, "Test Cashier", Instant.now()));
        String jwt = activeToken(externalId);
        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                .header("X-Identity-Id", "forged-owner"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(user.getId().toString()))
            .andExpect(jsonPath("$.displayName").value("Test Cashier"));
    }

    @Test
    void currentUserEndpointRejectsMalformedHistoricalNameAndPreservesValidUnicode() throws Exception {
        String badIdentity = "bad-name-" + UUID.randomUUID();
        users.saveAndFlush(new PosUser(UUID.randomUUID(), badIdentity, "\u00a0\ufeff", Instant.now()));
        mvc.perform(get("/api/v1/auth/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + activeToken(badIdentity)))
            .andExpect(status().isForbidden());

        String goodIdentity = "good-name-" + UUID.randomUUID();
        PosUser valid = users.saveAndFlush(new PosUser(UUID.randomUUID(), goodIdentity,
            "  Çağrı Öztürk 👋  ", Instant.now()));
        mvc.perform(get("/api/v1/auth/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + activeToken(goodIdentity)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(valid.getId().toString()))
            .andExpect(jsonPath("$.displayName").value("  Çağrı Öztürk 👋  "));
    }

    @Test
    void authorizedOwnerCanReadScopedActiveMerchantStoreContext() throws Exception {
        Instant now = Instant.now();
        String external = "context-owner-" + UUID.randomUUID();
        PosUser user = users.saveAndFlush(new PosUser(UUID.randomUUID(), external, "Owner", now));
        Merchant allowed = merchants.saveAndFlush(new Merchant(
            UUID.randomUUID(), "M-" + UUID.randomUUID().toString().replace("-", ""), "Allowed Merchant", now));
        Merchant unrelated = merchants.saveAndFlush(new Merchant(
            UUID.randomUUID(), "M-" + UUID.randomUUID().toString().replace("-", ""), "Other Merchant", now));
        Store authorized = stores.saveAndFlush(new Store(
            UUID.randomUUID(), allowed.getId(), "STORE-A", "Authorized Store", now));
        stores.saveAndFlush(new Store(
            UUID.randomUUID(), unrelated.getId(), "STORE-B", "Private Store", now));
        memberships.saveAndFlush(new MerchantMembership(
            UUID.randomUUID(), allowed.getId(), user.getId(), MerchantRole.OWNER, now));

        mvc.perform(get("/api/v1/auth/context")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + activeToken(external))
                .header("X-Identity-Id", "forged-owner")
                .param("merchantId", unrelated.getId().toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.userId").value(user.getId().toString()))
            .andExpect(jsonPath("$.merchants.length()").value(1))
            .andExpect(jsonPath("$.merchants[0].id").value(allowed.getId().toString()))
            .andExpect(jsonPath("$.merchants[0].role").value("OWNER"))
            .andExpect(jsonPath("$.merchants[0].stores.length()").value(1))
            .andExpect(jsonPath("$.merchants[0].stores[0].id").value(authorized.getId().toString()))
            .andExpect(jsonPath("$.merchants[0].stores[0].name").value("Authorized Store"));
    }

    @Test
    void cashierSeesOnlyActiveAssignedStoreNotOtherStoresOrMerchants() throws Exception {
        Instant now = Instant.now();
        String external = "context-cashier-" + UUID.randomUUID();
        PosUser user = users.saveAndFlush(new PosUser(UUID.randomUUID(), external, "Cashier", now));
        Merchant merchant = merchants.saveAndFlush(new Merchant(
            UUID.randomUUID(), "M-" + UUID.randomUUID().toString().replace("-", ""), "Cashier Merchant", now));
        Merchant unrelated = merchants.saveAndFlush(new Merchant(
            UUID.randomUUID(), "M-" + UUID.randomUUID().toString().replace("-", ""), "Unassigned Merchant", now));
        Store assigned = stores.saveAndFlush(new Store(
            UUID.randomUUID(), merchant.getId(), "STORE-1", "Assigned Store", now));
        stores.saveAndFlush(new Store(
            UUID.randomUUID(), merchant.getId(), "STORE-2", "Unassigned Store", now));
        stores.saveAndFlush(new Store(
            UUID.randomUUID(), unrelated.getId(), "STORE-3", "Foreign Store", now));
        memberships.saveAndFlush(new MerchantMembership(
            UUID.randomUUID(), merchant.getId(), user.getId(), MerchantRole.CASHIER, now));
        // An active merchant membership is insufficient for a cashier; store
        // access is limited by the same-merchant active assignment query.
        assignments.saveAndFlush(new StoreAssignment(
            UUID.randomUUID(), merchant.getId(), assigned.getId(), user.getId(), now));

        mvc.perform(get("/api/v1/auth/context")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + activeToken(external)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.merchants.length()").value(1))
            .andExpect(jsonPath("$.merchants[0].role").value("CASHIER"))
            .andExpect(jsonPath("$.merchants[0].stores.length()").value(1))
            .andExpect(jsonPath("$.merchants[0].stores[0].id").value(assigned.getId().toString()));
    }

    @Test
    void activePosUserWithoutMembershipGetsEmptyContextNotGlobalTenants() throws Exception {
        String external = "context-without-tenant-" + UUID.randomUUID();
        PosUser user = users.saveAndFlush(new PosUser(
            UUID.randomUUID(), external, "No Membership", Instant.now()));
        mvc.perform(get("/api/v1/auth/context")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + activeToken(external)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.userId").value(user.getId().toString()))
            .andExpect(jsonPath("$.merchants.length()").value(0));
    }

    @Test
    void onlyCurrentMerchantOwnerCanListRosterWithoutSecretsOrCrossTenantData() throws Exception {
        Instant now = Instant.now();
        String ownerIdentity = "roster-owner-" + UUID.randomUUID();
        String cashierIdentity = "roster-cashier-" + UUID.randomUUID();
        PosUser owner = users.saveAndFlush(new PosUser(
            UUID.randomUUID(), ownerIdentity, "Owner", now));
        PosUser cashier = users.saveAndFlush(new PosUser(
            UUID.randomUUID(), cashierIdentity, "Employee", now));
        Merchant merchant = merchants.saveAndFlush(new Merchant(
            UUID.randomUUID(), "M-" + UUID.randomUUID().toString().replace("-", ""),
            "Roster Merchant", now));
        Merchant other = merchants.saveAndFlush(new Merchant(
            UUID.randomUUID(), "M-" + UUID.randomUUID().toString().replace("-", ""),
            "Private Merchant", now));
        Store store = stores.saveAndFlush(new Store(
            UUID.randomUUID(), merchant.getId(), "ROSTER-1", "Staff Store", now));
        memberships.saveAndFlush(new MerchantMembership(
            UUID.randomUUID(), merchant.getId(), owner.getId(), MerchantRole.OWNER, now));
        memberships.saveAndFlush(new MerchantMembership(
            UUID.randomUUID(), merchant.getId(), cashier.getId(), MerchantRole.CASHIER, now));
        assignments.saveAndFlush(new StoreAssignment(
            UUID.randomUUID(), merchant.getId(), store.getId(), cashier.getId(), now));
        // The roster rechecks shared identity ACTIVE state, not merely a POS row.
        identityStore.save(new LoginIdentity(
            ownerIdentity, IdentityStatus.ACTIVE, now, now, null, Map.of()));
        identityStore.save(new LoginIdentity(
            cashierIdentity, IdentityStatus.ACTIVE, now, now, null, Map.of()));
        String ownerJwt = activeToken(ownerIdentity);
        String cashierJwt = activeToken(cashierIdentity);

        mvc.perform(get("/api/v1/merchants/" + merchant.getId() + "/operators")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerJwt)
                .header("X-Identity-Id", "forged-cashier"))
            .andExpect(status().isOk())
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                .header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.merchantId").value(merchant.getId().toString()))
            .andExpect(jsonPath("$.operators.length()").value(2))
            .andExpect(jsonPath("$.operators[0].displayName").exists())
            .andExpect(jsonPath("$.operators[0].identityId").doesNotExist())
            .andExpect(jsonPath("$.operators[0].email").doesNotExist())
            .andExpect(jsonPath("$.operators[0].passwordHash").doesNotExist())
            .andExpect(jsonPath("$.nextAfterUserId").value(
                org.hamcrest.Matchers.nullValue()));

        // Real PostgreSQL cursor/order test. The first page includes an
        // exclusive last UUID, and the second page must contain only the other
        // same-merchant member, never leaking a foreign tenant row.
        String firstPage = mvc.perform(get("/api/v1/merchants/" + merchant.getId() + "/operators")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerJwt)
                .param("limit", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.operators.length()").value(1))
            .andExpect(jsonPath("$.nextAfterUserId").isNotEmpty())
            .andReturn().getResponse().getContentAsString();
        JsonNode first = objectMapper.readTree(firstPage);
        String after = first.path("nextAfterUserId").asText();
        String firstId = first.path("operators").get(0).path("userId").asText();
        String secondPage = mvc.perform(get("/api/v1/merchants/" + merchant.getId() + "/operators")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerJwt)
                .param("limit", "1").param("afterUserId", after))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.operators.length()").value(1))
            .andReturn().getResponse().getContentAsString();
        JsonNode second = objectMapper.readTree(secondPage);
        String secondId = second.path("operators").get(0).path("userId").asText();
        assertEquals(Set.of(owner.getId().toString(), cashier.getId().toString()),
            Set.of(firstId, secondId));

        mvc.perform(get("/api/v1/merchants/" + merchant.getId() + "/operators")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + cashierJwt))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/merchants/" + other.getId() + "/operators")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerJwt))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/merchants/" + merchant.getId() + "/operators")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerJwt)
                .param("limit", "51"))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/merchants/" + merchant.getId() + "/operators")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerJwt)
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isForbidden());

        // Existing JWT is not an eternal grant when merchant role is revoked.
        MerchantMembership formerOwner = memberships.findByMerchantIdAndUserId(
            merchant.getId(), owner.getId()).orElseThrow();
        formerOwner.changeRole(MerchantRole.MANAGER, Instant.now());
        memberships.saveAndFlush(formerOwner);
        mvc.perform(get("/api/v1/merchants/" + merchant.getId() + "/operators")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerJwt)
                .param("limit", "1").param("afterUserId", after))
            .andExpect(status().isForbidden());
    }

    @Test
    void ownerAuditExcludesProviderEventsAndSecretApprovalAndPreservesSameTimeCursor()
            throws Exception {
        // Flyway V17 is needed for bounded keyset reads at a large tenant.
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pg_indexes
            WHERE schemaname = current_schema()
              AND tablename = 'pos_audit_events'
              AND indexname = 'idx_pos_audit_merchant_created_id'
            """, Integer.class));
        Instant now = Instant.now();
        Instant auditAt = Instant.parse("2026-11-22T10:00:00Z");
        String ownerIdentity = "audit-owner-" + UUID.randomUUID();
        String clerkIdentity = "audit-clerk-" + UUID.randomUUID();
        PosUser owner = users.saveAndFlush(new PosUser(
            UUID.randomUUID(), ownerIdentity, "Owner", now));
        PosUser clerk = users.saveAndFlush(new PosUser(
            UUID.randomUUID(), clerkIdentity, "Cashier", now));
        Merchant merchant = merchants.saveAndFlush(new Merchant(
            UUID.randomUUID(), "M-" + UUID.randomUUID().toString().replace("-", ""),
            "Audit Merchant", now));
        Merchant unrelated = merchants.saveAndFlush(new Merchant(
            UUID.randomUUID(), "M-" + UUID.randomUUID().toString().replace("-", ""),
            "Other Audit Merchant", now));
        memberships.saveAndFlush(new MerchantMembership(
            UUID.randomUUID(), merchant.getId(), owner.getId(), MerchantRole.OWNER, now));
        memberships.saveAndFlush(new MerchantMembership(
            UUID.randomUUID(), merchant.getId(), clerk.getId(), MerchantRole.CASHIER, now));
        identityStore.save(new LoginIdentity(
            ownerIdentity, IdentityStatus.ACTIVE, now, now, null, Map.of()));
        identityStore.save(new LoginIdentity(
            clerkIdentity, IdentityStatus.ACTIVE, now, now, null, Map.of()));

        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();
        UUID secretProviderId = UUID.randomUUID();
        for (var item : List.of(
            Map.entry(firstId, "MEMBERSHIP_GRANTED"),
            Map.entry(secondId, "STORE_ASSIGNED"),
            Map.entry(secretProviderId, "PROVIDER_REFERENCE_VAULTED"))) {
            jdbc.update("""
                INSERT INTO pos_audit_events
                  (id, merchant_id, actor_user_id, action, subject_id, approval_reference, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, item.getKey(), merchant.getId(), owner.getId(), item.getValue(),
                clerk.getId(), "PRIVATE-APPROVAL-REFERENCE",
                java.sql.Timestamp.from(auditAt));
        }
        UUID otherId = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO pos_audit_events
              (id, merchant_id, actor_user_id, action, subject_id, approval_reference, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """, otherId, unrelated.getId(), owner.getId(), "STORE_ASSIGNED",
            owner.getId(), "OTHER-MERCHANT-SECRET", java.sql.Timestamp.from(auditAt));

        String bearer = activeToken(ownerIdentity);
        String first = mvc.perform(get("/api/v1/merchants/" + merchant.getId() + "/audit-events")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer)
                .header("X-Identity-Id", clerkIdentity)
                .param("limit", "1"))
            .andExpect(status().isOk())
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                .string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.events.length()").value(1))
            .andExpect(jsonPath("$.nextBeforeAt").isNotEmpty())
            .andExpect(jsonPath("$.nextBeforeId").isNotEmpty())
            .andReturn().getResponse().getContentAsString();
        assertTrue(!first.contains("PRIVATE-APPROVAL-REFERENCE"));
        JsonNode firstJson = objectMapper.readTree(first);
        String nextAt = firstJson.path("nextBeforeAt").asText();
        String nextId = firstJson.path("nextBeforeId").asText();

        String second = mvc.perform(get("/api/v1/merchants/" + merchant.getId() + "/audit-events")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer)
                .param("limit", "1").param("beforeAt", nextAt).param("beforeId", nextId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.events.length()").value(1))
            .andReturn().getResponse().getContentAsString();
        JsonNode secondJson = objectMapper.readTree(second);
        // The keyset must also work when the same instant is supplied
        // with a different explicit timezone offset, independent of runner TZ.
        String offsetCursor = Instant.parse(nextAt)
            .atOffset(java.time.ZoneOffset.ofHours(3)).toString();
        String sameInstantPage = mvc.perform(
            get("/api/v1/merchants/" + merchant.getId() + "/audit-events")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer)
                .param("limit", "1").param("beforeAt", offsetCursor).param("beforeId", nextId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.events.length()").value(1))
            .andReturn().getResponse().getContentAsString();
        assertEquals(secondJson.path("events").get(0).path("eventId").asText(),
            objectMapper.readTree(sameInstantPage).path("events").get(0)
                .path("eventId").asText());
        assertEquals(Set.of(firstId.toString(), secondId.toString()),
            Set.of(firstJson.path("events").get(0).path("eventId").asText(),
                secondJson.path("events").get(0).path("eventId").asText()));
        assertTrue(!second.contains("PRIVATE-APPROVAL-REFERENCE"));
        assertTrue(!second.contains("PROVIDER_REFERENCE_VAULTED"));
        assertTrue(!second.contains(otherId.toString()));

        mvc.perform(get("/api/v1/merchants/" + merchant.getId() + "/audit-events")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + activeToken(clerkIdentity)))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/merchants/" + unrelated.getId() + "/audit-events")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/merchants/" + merchant.getId() + "/audit-events")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer)
                .param("limit", "51"))
            .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/merchants/" + merchant.getId() + "/audit-events")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer)
                .param("beforeId", nextId))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/merchants/" + merchant.getId() + "/audit-events")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer)
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isForbidden());

        MerchantMembership revokedOwner = memberships.findByMerchantIdAndUserId(
            merchant.getId(), owner.getId()).orElseThrow();
        revokedOwner.changeRole(MerchantRole.MANAGER, Instant.now());
        memberships.saveAndFlush(revokedOwner);
        // A previously valid signed JWT must NOT read even the next page.
        mvc.perform(get("/api/v1/merchants/" + merchant.getId() + "/audit-events")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer)
                .param("limit", "1").param("beforeAt", nextAt).param("beforeId", nextId))
            .andExpect(status().isForbidden());
    }

    @Test
    void preprovisionedEmailPasswordLoginGivesShortLivedTokenAndRevocableSession() throws Exception {
        String email = "cashier-" + UUID.randomUUID() + "@example.test";
        String externalId = provisionVerifiedEmail(email, "StrongTestPassword!42");
        PosUser user = users.saveAndFlush(
            new PosUser(UUID.randomUUID(), externalId, "POS Cashier", Instant.now()));

        String body = objectMapper.writeValueAsString(Map.of(
            "email", email, "password", "StrongTestPassword!42",
            "identityId", "forged-ignored-identity"));
        String raw = mvc.perform(post("/api/v1/auth/password-login")
                .header("X-Forwarded-For", "203.0.113.66")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.user.id").value(user.getId().toString()))
            .andExpect(jsonPath("$.user.displayName").value("POS Cashier"))
            .andExpect(jsonPath("$.accessToken").isNotEmpty())
            .andExpect(jsonPath("$.accessTokenExpiresAt").isNotEmpty())
            .andExpect(jsonPath("$.refreshToken").doesNotExist())
            .andExpect(jsonPath("$.sessionId").doesNotExist())
            .andReturn().getResponse().getContentAsString();
        JsonNode jwt = objectMapper.readTree(raw);
        String bearer = jwt.get("accessToken").asText();
        mvc.perform(get("/api/v1/auth/context")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.userId").value(user.getId().toString()))
            .andExpect(jsonPath("$.merchants.length()").value(0));

        mvc.perform(post("/api/v1/auth/logout")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer))
            .andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/auth/context")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void unprovisionedIdentityCannotKeepItsNewlyIssuedSession() throws Exception {
        String email = "unprovisioned-" + UUID.randomUUID() + "@example.test";
        String identityId = provisionVerifiedEmail(email, "StrongTestPassword!42");

        mvc.perform(post("/api/v1/auth/password-login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(Map.of(
                    "email", email, "password", "StrongTestPassword!42"))))
            .andExpect(status().isUnauthorized());
        assertEquals(List.of(), sessions.listActiveByIdentityId(identityId),
            "An identity without POS user must never retain an active login session");
    }

    @Test
    void badPasswordAlwaysReturnsGenericUnauthorizedWithoutMintingSession() throws Exception {
        String email = "wrong-password-" + UUID.randomUUID() + "@example.test";
        String external = provisionVerifiedEmail(email, "StrongTestPassword!42");
        users.saveAndFlush(new PosUser(UUID.randomUUID(), external, "User", Instant.now()));

        mvc.perform(post("/api/v1/auth/password-login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(Map.of(
                    "email", email, "password", "wrong-secret"))))
            .andExpect(status().isUnauthorized());
        assertEquals(List.of(), sessions.listActiveByIdentityId(external));
    }


    @Test
    void postgresAccountThrottleSharedAcrossLimiterInstancesAndResetsAfterWindow() {
        String account = "guard-" + UUID.randomUUID() + "@example.test";
        String source = "192.0.2." + (10 + java.util.concurrent.ThreadLocalRandom.current().nextInt(190));
        String sharedHmac = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
        var anotherNode = new PosLoginAttemptLimiter(jdbc, sharedHmac);

        for (int i = 0; i < 8; i++) {
            (i % 2 == 0 ? loginLimiter : anotherNode).requireAllowed(account, source);
        }
        ResponseStatusException blocked = assertThrows(ResponseStatusException.class,
            () -> anotherNode.requireAllowed(account, source));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, blocked.getStatusCode());

        // A database window expiration, not JVM restart, releases only the
        // expired credential bucket. Other source counters retain history.
        String digest = hmacForTest("EMAIL", account);
        assertEquals(1, jdbc.update("""
            UPDATE pos_auth_login_attempt_windows
            SET window_started_at = clock_timestamp() - INTERVAL '61 seconds'
            WHERE scope = 'EMAIL' AND subject_hmac = ?
            """, digest));
        loginLimiter.requireAllowed(account, source);
        Integer attempts = jdbc.queryForObject("""
            SELECT attempts FROM pos_auth_login_attempt_windows
            WHERE scope = 'EMAIL' AND subject_hmac = ?
            """, Integer.class, digest);
        assertEquals(1, attempts);
    }

    @Test
    void postgresConcurrentThrottleRolloverUsesOneTimeSampleAndCountsEveryAttempt() throws Exception {
        String account = "rollover-" + UUID.randomUUID() + "@example.test";
        String uuid = UUID.randomUUID().toString().replace("-", "");
        String source = "2001:db8:" + uuid.substring(0, 4) + ":" + uuid.substring(4, 8)
            + ":" + uuid.substring(8, 12) + ":" + uuid.substring(12, 16) + "::1";
        var anotherNode = new PosLoginAttemptLimiter(jdbc,
            "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=");
        String accountDigest = hmacForTest("EMAIL", account);
        String sourceDigest = hmacForTest("SOURCE", source);
        loginLimiter.requireAllowed(account, source);
        for (String digest : List.of(accountDigest, sourceDigest)) {
            assertEquals(Boolean.TRUE, jdbc.queryForObject("""
                SELECT window_started_at=updated_at FROM pos_auth_login_attempt_windows
                WHERE subject_hmac=?
                """, Boolean.class, digest));
            assertEquals(1, jdbc.update("""
                UPDATE pos_auth_login_attempt_windows
                SET window_started_at=clock_timestamp()-interval '61 seconds', attempts=100
                WHERE subject_hmac=?
                """, digest));
        }
        var ready = new java.util.concurrent.CountDownLatch(16);
        var go = new java.util.concurrent.CountDownLatch(1);
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(16)) {
            var attempts = new java.util.ArrayList<java.util.concurrent.Future<Boolean>>();
            for (int index = 0; index < 16; index++) {
                var node = index % 2 == 0 ? loginLimiter : anotherNode;
                attempts.add(pool.submit(() -> {
                    ready.countDown();
                    assertTrue(go.await(10, java.util.concurrent.TimeUnit.SECONDS));
                    try {
                        node.requireAllowed(account, source);
                        return true;
                    } catch (ResponseStatusException blocked) {
                        assertEquals(HttpStatus.TOO_MANY_REQUESTS, blocked.getStatusCode());
                        return false;
                    }
                }));
            }
            assertTrue(ready.await(10, java.util.concurrent.TimeUnit.SECONDS));
            go.countDown();
            int admitted = 0;
            for (var attempt : attempts) {
                if (attempt.get(15, java.util.concurrent.TimeUnit.SECONDS)) admitted++;
            }
            assertEquals(8, admitted);
        }
        for (String digest : List.of(accountDigest, sourceDigest)) {
            assertEquals(16, jdbc.queryForObject("""
                SELECT attempts FROM pos_auth_login_attempt_windows WHERE subject_hmac=?
                """, Integer.class, digest));
            assertEquals(Boolean.TRUE, jdbc.queryForObject("""
                SELECT updated_at >= window_started_at
                    AND updated_at < window_started_at + interval '60 seconds'
                FROM pos_auth_login_attempt_windows WHERE subject_hmac=?
                """, Boolean.class, digest));
        }
    }

    @Test
    void postgresSourceThrottleRejectsThirtyFirstDistinctEmailAndPersistsOnlyHmac() {
        String source = "198.51.100." +
            (10 + java.util.concurrent.ThreadLocalRandom.current().nextInt(190));
        String prefix = "spray-" + UUID.randomUUID();
        for (int i = 0; i < 30; i++) {
            loginLimiter.requireAllowed(prefix + "-" + i + "@example.test", source);
        }
        var blocked = assertThrows(ResponseStatusException.class,
            () -> loginLimiter.requireAllowed(prefix + "-31@example.test", source));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, blocked.getStatusCode());
        String hmac = hmacForTest("SOURCE", source);
        assertEquals(31, jdbc.queryForObject("""
            SELECT attempts FROM pos_auth_login_attempt_windows
            WHERE scope = 'SOURCE' AND subject_hmac = ?
            """, Integer.class, hmac));
        assertEquals(0, jdbc.queryForObject("""
            SELECT COUNT(*) FROM pos_auth_login_attempt_windows
            WHERE subject_hmac LIKE '%@%' OR subject_hmac LIKE '%.%'
            """, Integer.class));
    }

    private static String hmacForTest(String scope, String text) {
        try {
            byte[] key = java.util.Base64.getDecoder().decode(
                "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=");
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(key, "HmacSHA256"));
            return java.util.HexFormat.of().formatHex(mac.doFinal(
                (scope + ":" + text).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.GeneralSecurityException impossible) {
            throw new AssertionError(impossible);
        }
    }

    @Test
    void theRealPasswordLoginRouteReturns429BeforeCheckingCredentials() throws Exception {
        String email = "throttled-" + UUID.randomUUID() + "@example.test";
        String servletSocketIp = "127.0.0.1";
        for (int i = 0; i < 8; i++) {
            loginLimiter.requireAllowed(email, servletSocketIp);
        }
        mvc.perform(post("/api/v1/auth/password-login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(Map.of(
                    "email", email,
                    "password", "wrong-password-no-identity"))))
            .andExpect(status().isTooManyRequests());
    }

    @Test
    void saleRecoveryStatusRequiresJwtAndIsClosedByDefault() throws Exception {
        for(String uri: java.util.List.of("/api/v1/sale-recovery/status","/api/v1/sale-recovery/reconciliation","/api/v1/sale-recovery/evidence","/api/v1/sale-recovery/review-requests","/api/v1/sale-recovery/review-requests/"+UUID.randomUUID())) {
        String merchant=UUID.randomUUID().toString(),store=UUID.randomUUID().toString(),
            terminal=UUID.randomUUID().toString(),transaction=UUID.randomUUID().toString();
        mvc.perform(get(uri).param("merchantId",merchant).param("storeId",store)
            .param("terminalId",terminal).param("clientTransactionId",transaction).param("caseId",UUID.randomUUID().toString())).andExpect(status().isUnauthorized());
        String jwt=activeToken("sale-recovery-"+UUID.randomUUID());
        mvc.perform(get(uri).header("Authorization","Bearer "+jwt).param("merchantId",merchant).param("storeId",store)
            .param("terminalId",terminal).param("clientTransactionId",transaction).param("caseId",UUID.randomUUID().toString())).andExpect(status().isForbidden());
        }
    }

    @Test
    void reviewRequestSubmitRequiresJwtAndIsClosedByDefault() throws Exception {
        String uri="/api/v1/sale-recovery/review-requests/"+UUID.randomUUID()+"/submit";
        for(boolean authenticated:new boolean[]{false,true}){
            var request=post(uri);
            for(String name:List.of("merchantId","storeId","terminalId","clientTransactionId","caseId","evidenceId"))
                request.param(name,UUID.randomUUID().toString());
            if(authenticated)request.header(HttpHeaders.AUTHORIZATION,"Bearer "+activeToken("request-"+UUID.randomUUID()));
            mvc.perform(request).andExpect(authenticated?status().isForbidden():status().isUnauthorized());
        }
    }

    @Test
    void financialHistoryRequiresJwtAndIsClosedByDefault() throws Exception {
        String uri="/api/v1/financial-actions/history";
        String merchant=UUID.randomUUID().toString(),store=UUID.randomUUID().toString();
        mvc.perform(get(uri).param("merchantId",merchant).param("storeId",store)).andExpect(status().isUnauthorized());
        String jwt=activeToken("financial-history-"+UUID.randomUUID());
        mvc.perform(get(uri).header("Authorization","Bearer "+jwt).param("merchantId",merchant).param("storeId",store))
            .andExpect(status().isForbidden());
    }

    @Test
    void financialStatusRequiresJwtAndIsClosedByDefault() throws Exception {
        String uri="/api/v1/financial-actions/pending/"+UUID.randomUUID()+"/status";
        String merchant=UUID.randomUUID().toString(),store=UUID.randomUUID().toString();
        mvc.perform(get(uri).param("merchantId",merchant).param("storeId",store)).andExpect(status().isUnauthorized());
        String jwt=activeToken("financial-status-"+UUID.randomUUID());
        mvc.perform(get(uri).header("Authorization","Bearer "+jwt).param("merchantId",merchant).param("storeId",store))
            .andExpect(status().isForbidden());
    }

    @Test
    void financialDecisionEndpointsAreClosedByDefault() throws Exception {
        String uri="/api/v1/financial-actions/pending/"+UUID.randomUUID();
        String merchant=UUID.randomUUID().toString(),store=UUID.randomUUID().toString();
        mvc.perform(get(uri).param("merchantId",merchant).param("storeId",store)).andExpect(status().isUnauthorized());
        String jwt=activeToken("decision-off-"+UUID.randomUUID());
        mvc.perform(get(uri).param("merchantId",merchant).param("storeId",store)
            .header(HttpHeaders.AUTHORIZATION,"Bearer "+jwt)).andExpect(status().isForbidden());
        mvc.perform(post(uri+"/reject").param("merchantId",merchant).param("storeId",store)
            .header(HttpHeaders.AUTHORIZATION,"Bearer "+jwt)).andExpect(status().isForbidden());
        mvc.perform(post(uri+"/approve").param("merchantId",merchant).param("storeId",store)
            .header(HttpHeaders.AUTHORIZATION,"Bearer "+jwt)).andExpect(status().isForbidden());
    }

    @Test
    void financialReviewIsClosedByDefaultAndCannotBeMutated() throws Exception {
        String uri="/api/v1/financial-actions/pending";
        String merchant=UUID.randomUUID().toString(),store=UUID.randomUUID().toString();
        mvc.perform(get(uri).param("merchantId",merchant).param("storeId",store))
            .andExpect(status().isUnauthorized());
        String jwt=activeToken("financial-off-"+UUID.randomUUID());
        mvc.perform(get(uri).param("merchantId",merchant).param("storeId",store)
            .header(HttpHeaders.AUTHORIZATION,"Bearer "+jwt)).andExpect(status().isForbidden());
        mvc.perform(post(uri).header(HttpHeaders.AUTHORIZATION,"Bearer "+jwt)
            .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
    }

    @Test
    void dayReportIsClosedByDefaultAndCannotBeMutated() throws Exception {
        for(String uri:java.util.List.of("/api/v1/reports/day-sales","/api/v1/reports/day-sales-with-refunds","/api/v1/reports/day-sales-with-refunds-and-cash")) {
        String merchant=UUID.randomUUID().toString(),store=UUID.randomUUID().toString();
        mvc.perform(get(uri).param("merchantId",merchant).param("storeId",store).param("day","2026-11-24"))
            .andExpect(status().isUnauthorized());
        String jwt=activeToken("report-off-"+UUID.randomUUID());
        mvc.perform(get(uri).param("merchantId",merchant).param("storeId",store).param("day","2026-11-24")
            .header(HttpHeaders.AUTHORIZATION,"Bearer "+jwt)).andExpect(status().isForbidden());
        mvc.perform(post(uri).header(HttpHeaders.AUTHORIZATION,"Bearer "+jwt)
            .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        }
    }

    @Test
    void reconciliationReviewIsClosedByDefaultAndCannotBeMutated() throws Exception {
        String uri = "/api/v1/reconciliation/open-cases";
        String merchant = UUID.randomUUID().toString(), store = UUID.randomUUID().toString();
        mvc.perform(get(uri).param("merchantId", merchant).param("storeId", store)
                .header("X-Identity-Id", "forged"))
            .andExpect(status().isUnauthorized());
        String jwt = activeToken("review-off-" + UUID.randomUUID());
        mvc.perform(get(uri).param("merchantId", merchant).param("storeId", store)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt))
            .andExpect(status().isForbidden());
        mvc.perform(post(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isForbidden());
    }

    @Test
    void upstreamRegistrationAndRefreshEndpointsRemainUnmappedAndForbidden() throws Exception {
        for (String path : List.of(
                "/identity-login/registrations/email",
                "/identity-login/logins/password",
                "/identity-login/tokens/refresh",
                "/identity-login/logins/google")) {
            mvc.perform(post(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{}"))
                .andExpect(status().isForbidden());
        }
    }

    private String provisionVerifiedEmail(String email, String password) {
        Instant now = Instant.now();
        String externalId = UUID.randomUUID().toString();
        identityStore.save(new LoginIdentity(
            externalId, IdentityStatus.ACTIVE, now, now, null, Map.of()));
        localMethodStore.save(new LocalLoginMethod(
            UUID.randomUUID().toString(), externalId,
            LocalMethodType.EMAIL, email, email, true,
            passwordEncoder.encode(password),
            now, now, null, 0, null));
        return externalId;
    }

    @Test
    void inactiveSessionCannotAccessPosEndpoints() throws Exception {
        String jwt = tokenFor("identity-revoked-" + UUID.randomUUID(), SessionStatus.REVOKED);
        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt))
            .andExpect(status().isUnauthorized());
    }

    private String activeToken(String externalId) {
        return tokenFor(externalId, SessionStatus.ACTIVE);
    }

    private String tokenFor(String externalId, SessionStatus status) {
        Instant now = Instant.now();
        String sessionId = UUID.randomUUID().toString();
        String subject = "integration-test-user";
        String method = "PASSWORD";
        sessions.save(new LoginSession(
            sessionId, externalId, subject, method, List.of(), "ANDROID", "JUnit", "127.0.0.1",
            status, now, now, now.plusSeconds(3600), null, Map.of()));
        return tokenService.issueTokens(
            new TokenIssuance(externalId, sessionId, subject, method, List.of())).accessToken();
    }

    @Test
    void internalCatalogAdminIsNotMappedWithoutExplicitFeatureFlag() throws Exception {
        assertTrue(applicationContext.getBeansOfType(
            com.fac.pos.catalog.controller.InternalCatalogAdminController.class).isEmpty());
        assertTrue(applicationContext.getBeansOfType(
            com.fac.pos.catalog.service.InternalCatalogMasterService.class).isEmpty());
        assertTrue(applicationContext.getBeansOfType(
            com.fac.pos.catalog.service.InternalUnitDefinitionProposalService.class).isEmpty());
        assertTrue(applicationContext.getBeansOfType(
            com.fac.pos.catalog.service.InternalUnitConversionCandidateService.class).isEmpty());
        assertTrue(applicationContext.getBeansOfType(
            com.fac.pos.catalog.controller.InternalCatalogMutationController.class).isEmpty());
        // B1.6 unapproved INTERNAL store price DRAFTs have no runtime service by default.
        assertTrue(applicationContext.getBeansOfType(
            com.fac.pos.pricing.service.InternalPriceDraftService.class).isEmpty());
        assertTrue(applicationContext.getBeansOfType(
            com.fac.pos.pricing.controller.InternalPriceDraftAdminController.class).isEmpty());
        // B1.8a proposed pricing review has NO active bean or HTTP route by default.
        assertTrue(applicationContext.getBeansOfType(
            com.fac.pos.pricing.service.InternalPriceReviewProposalService.class).isEmpty());
        assertTrue(applicationContext.getBeansOfType(
            com.fac.pos.pricing.service.InternalPriceReviewReadinessService.class).isEmpty());
        assertTrue(applicationContext.getBeansOfType(
            com.fac.pos.pricing.service.InternalPricePolicyEvidenceService.class).isEmpty());
        assertTrue(applicationContext.getBeansOfType(
            com.fac.pos.pricing.service.InternalPricePolicyIntegrityService.class).isEmpty());
        assertTrue(applicationContext.getBeansOfType(
            com.fac.pos.pricing.service.InternalEvidenceVaultService.class).isEmpty());
        assertTrue(applicationContext.getBeansOfType(
            com.fac.pos.pricing.controller.InternalPriceReviewReadinessController.class).isEmpty());
        String jwt = activeToken("catalog-off-" + UUID.randomUUID());
        // The endpoint remains absent when OFF. Security authenticates the
        // allowlisted path, then MVC returns 404 because no handler exists.
        mvc.perform(post("/api/v1/internal-catalog/products")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/internal-catalog/products")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                .param("merchantId", UUID.randomUUID().toString())
                .param("storeId", UUID.randomUUID().toString()))
            .andExpect(status().isNotFound());
        UUID productId = UUID.randomUUID();
        UUID merchantId = UUID.randomUUID();
        UUID storeId = UUID.randomUUID();
        UUID priceDraftId = UUID.randomUUID();
        mvc.perform(get("/api/v1/internal-price-reviews/" + UUID.randomUUID() + "/readiness")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                .param("merchantId", merchantId.toString())
                .param("storeId", storeId.toString()))
            .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/internal-price-drafts")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                .param("merchantId", merchantId.toString())
                .param("storeId", storeId.toString())
                .param("productId", productId.toString())
                .param("currencyCode", "TRY"))
            .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/internal-price-drafts")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/internal-price-drafts/" + priceDraftId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                .param("merchantId", merchantId.toString())
                .param("storeId", storeId.toString()))
            .andExpect(status().isNotFound());
        mvc.perform(patch("/api/v1/internal-price-drafts/" + priceDraftId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/internal-catalog/products/" + productId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                .param("merchantId", merchantId.toString())
                .param("storeId", storeId.toString()))
            .andExpect(status().isNotFound());
        mvc.perform(patch("/api/v1/internal-catalog/products/" + productId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"merchantId":"%s","storeId":"%s",
                     "expectedVersion":0,"description":"OFF"}
                    """.formatted(merchantId, storeId)))
            .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/internal-catalog/products/" + productId + "/disable")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"merchantId":"%s","storeId":"%s","expectedVersion":0}
                    """.formatted(merchantId, storeId)))
            .andExpect(status().isNotFound());
    }

    @Test
    void operatorProvisioningBeanIsDisabledByDefaultEvenWhenStagingPasswordIsEnabled() {
        assertTrue(applicationContext.getBeansOfType(OperatorProvisioningService.class).isEmpty(),
            "Default Spring context must not expose an operator provisioning service");
    }

    @Test
    void startupHasBothSharedIdentityAndPosRepositories() {
        assertNotNull(filter);
        assertNotNull(identity);
        assertNotNull(merchants);
        assertNotNull(users);
    }

    @Test
    void serverCorrelationIdAppearsOnPublicAndUnauthorizedResponsesWithoutEchoingCaller() throws Exception {
        String untrusted = "do-not-reflect-client-token";
        var success = mvc.perform(get("/api/v1/system/ping")
                .header("X-Request-Id", untrusted))
            .andExpect(status().isOk())
            .andExpect(header().exists("X-Request-Id"))
            .andReturn().getResponse();
        var denied = mvc.perform(get("/api/v1/auth/me")
                .header("X-Request-Id", untrusted))
            .andExpect(status().isUnauthorized())
            .andExpect(header().exists("X-Request-Id"))
            .andReturn().getResponse();

        String goodId = success.getHeader("X-Request-Id");
        String deniedId = denied.getHeader("X-Request-Id");
        assertEquals(4, UUID.fromString(goodId).version());
        assertEquals(4, UUID.fromString(deniedId).version());
        assertTrue(!goodId.equals(deniedId));
        assertTrue(!goodId.equals(untrusted));
        assertTrue(!deniedId.equals(untrusted));
        assertEquals(null, org.slf4j.MDC.get("pos_request_id"),
            "Request MDC must not leak back into the shared test thread");
    }

}
