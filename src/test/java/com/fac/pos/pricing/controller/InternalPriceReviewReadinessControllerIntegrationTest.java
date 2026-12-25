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
import com.fac.pos.pricing.model.QuoteAmountCalculator.TaxRounding;
import com.fac.pos.pricing.model.QuoteAmountCalculator.TaxTreatment;
import com.fac.pos.pricing.service.InternalPriceDraftService;
import com.fac.pos.pricing.service.InternalPriceReviewProposalService;
import com.fac.pos.pricing.service.InternalPriceReviewProposalService.ReviewTerms;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Signed bearer + real V37/V38 PostgreSQL records, zero pricing authority. */
@Testcontainers
@AutoConfigureMockMvc
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false",
    "fac.pos.catalog.internal-master-enabled=true",
    "fac.pos.pricing.internal-draft-enabled=true",
    "fac.pos.pricing.internal-review-proposal-enabled=true",
    "fac.pos.pricing.internal-review-readiness-enabled=true"
})
class InternalPriceReviewReadinessControllerIntegrationTest {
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
    @Autowired InternalPriceDraftService drafts;
    @Autowired InternalPriceReviewProposalService reviews;
    @Autowired JdbcTemplate jdbc;
    @Autowired javax.sql.DataSource dataSource;

    private record Scope(UUID merchantId, UUID storeId, String actor, String bearer) {}
    private record Review(UUID id, UUID productId,
            InternalPriceDraftService.DraftReceipt draft) {}

    private Scope scope(MerchantRole role) {
        Instant now = Instant.now();
        UUID merchant = UUID.randomUUID(), store = UUID.randomUUID(), user = UUID.randomUUID();
        String actor = "readiness-" + UUID.randomUUID();
        merchants.saveAndFlush(new Merchant(merchant,
            "RD-" + merchant.toString().substring(0, 8), "Readiness Tenant", now));
        stores.saveAndFlush(new Store(store, merchant, "STORE-1", "Readiness Store", now));
        users.saveAndFlush(new PosUser(user, actor, role.name(), now));
        memberships.saveAndFlush(new MerchantMembership(
            UUID.randomUUID(), merchant, user, role, now));
        identities.save(new LoginIdentity(actor, IdentityStatus.ACTIVE, now, now, null, Map.of()));
        String sessionId = UUID.randomUUID().toString();
        sessions.save(new LoginSession(sessionId, actor, "test-user", "PASSWORD",
            List.of(), "ANDROID", "JUnit", "127.0.0.1", SessionStatus.ACTIVE,
            now, now, now.plusSeconds(3600), null, Map.of()));
        String bearer = tokens.issueTokens(new TokenIssuance(
            actor, sessionId, "test-user", "PASSWORD", List.of())).accessToken();
        return new Scope(merchant, store, actor, bearer);
    }

    private Review review(Scope owner) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        UUID product = catalog.register(owner.actor(), owner.merchantId(),
            owner.storeId(), "RD-" + suffix, "Apple", "BAR-" + suffix).id();
        var draft = drafts.createDraft(owner.actor(), owner.merchantId(),
            owner.storeId(), product, "TRY", 2, 9_007_199_254_740_993L);
        var now = Instant.now();
        var terms = new ReviewTerms("EA", TaxTreatment.INCLUDED, TaxRounding.HALF_UP,
            2_000, now.minusSeconds(3600), now.plusSeconds(3600));
        var proposal = reviews.propose(owner.actor(), owner.merchantId(),
            owner.storeId(), draft.id(), draft.version(), terms);
        return new Review(proposal.id(), product, draft);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request(
            Scope owner, UUID id) {
        return get("/api/v1/internal-price-reviews/" + id + "/readiness")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.bearer())
            .param("merchantId", owner.merchantId().toString())
            .param("storeId", owner.storeId().toString());
    }

    @Test
    void signedOwnerAndManagerSeeBlockedDiagnosticButNoMoneyOrApprovals()
            throws Exception {
        for (MerchantRole role : new MerchantRole[]{
                MerchantRole.OWNER, MerchantRole.MANAGER}) {
            Scope owner = scope(role);
            Review review = review(owner);
            Integer before = jdbc.queryForObject(
                "SELECT count(*) FROM pos_internal_price_review_proposals WHERE id = ?",
                Integer.class, review.id());
            mvc.perform(request(owner, review.id())
                    .header("X-Identity-Id", "forged-superuser"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.proposalId").value(review.id().toString()))
                .andExpect(jsonPath("$.status").value("BLOCKED"))
                .andExpect(jsonPath("$.snapshotMatchesCurrentDraft").value(true))
                .andExpect(jsonPath("$.blockers[0]").value("CURRENCY_POLICY_UNVERIFIED"))
                .andExpect(jsonPath("$.blockers[1]").value("UNIT_DEFINITION_UNVERIFIED"))
                .andExpect(jsonPath("$.blockers[2]").value("TAX_POLICY_UNVERIFIED"))
                .andExpect(jsonPath("$.blockers[3]").value("ROUNDING_POLICY_UNVERIFIED"))
                .andExpect(jsonPath("$.blockers[4]").value("VALIDITY_POLICY_UNVERIFIED"))
                .andExpect(jsonPath("$.unitPriceMinor").doesNotExist())
                .andExpect(jsonPath("$.taxRate").doesNotExist())
                .andExpect(jsonPath("$.currencyCode").doesNotExist())
                .andExpect(jsonPath("$.price").doesNotExist())
                .andExpect(jsonPath("$.publish").doesNotExist());
            assertEquals(before, jdbc.queryForObject(
                "SELECT count(*) FROM pos_internal_price_review_proposals WHERE id = ?",
                Integer.class, review.id()));
        }
    }

    @Test
    void draftMutationMakesReviewStaleWithoutApprovalOrCheckout() throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        Review review = review(owner);
        drafts.reviseDraft(owner.actor(), owner.merchantId(), owner.storeId(),
            review.draft().id(), review.draft().version(), 1_000L);
        mvc.perform(request(owner, review.id()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("BLOCKED"))
            .andExpect(jsonPath("$.snapshotMatchesCurrentDraft").value(false))
            .andExpect(jsonPath("$.blockers[0]").value("DRAFT_SNAPSHOT_STALE"))
            .andExpect(jsonPath("$.blockers[1]").value("CURRENCY_POLICY_UNVERIFIED"));
    }

    @Test
    void concurrentDraftRevisionDoesNotMixDiagnosticSnapshots() throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        Review review = review(owner);
        var executor = java.util.concurrent.Executors.newSingleThreadExecutor();
        try (var writer = dataSource.getConnection()) {
            writer.setAutoCommit(false);
            try {
                // Synthetic lock fixture only. The diagnostic has already
                // established its read snapshot when the draft SELECT waits.
                try (var lock = writer.createStatement()) {
                    lock.execute("LOCK TABLE pos_internal_price_drafts IN ACCESS EXCLUSIVE MODE");
                }
                var reading = executor.submit(() -> mvc.perform(request(owner, review.id())));
                long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(10);
                boolean blocked = false;
                try (var waiting = writer.prepareStatement("""
                    SELECT EXISTS (
                       SELECT 1 FROM pg_locks l
                       WHERE l.relation='pos_internal_price_drafts'::regclass AND NOT l.granted
                         AND pg_backend_pid()=ANY(pg_blocking_pids(l.pid))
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
                assertTrue(blocked, "Reader reached the blocked draft query");
                try (var revision = writer.prepareStatement("""
                    UPDATE pos_internal_price_drafts
                    SET unit_price_minor=unit_price_minor+1, row_version=row_version+1,
                        updated_at=updated_at+interval '1 microsecond'
                    WHERE id=? AND merchant_id=? AND store_id=?
                    """)) {
                    revision.setObject(1, review.draft().id());
                    revision.setObject(2, owner.merchantId());
                    revision.setObject(3, owner.storeId());
                    assertEquals(1, revision.executeUpdate());
                }
                writer.commit();
                reading.get(20, java.util.concurrent.TimeUnit.SECONDS)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("BLOCKED"))
                    .andExpect(jsonPath("$.snapshotMatchesCurrentDraft").value(true))
                    .andExpect(jsonPath("$.blockers[0]").value("CURRENCY_POLICY_UNVERIFIED"))
                    .andExpect(jsonPath("$.unitPriceMinor").doesNotExist());
            } finally {
                writer.rollback();
            }
        } finally {
            executor.shutdownNow();
        }
        mvc.perform(request(owner, review.id()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("BLOCKED"))
            .andExpect(jsonPath("$.snapshotMatchesCurrentDraft").value(false))
            .andExpect(jsonPath("$.blockers[0]").value("DRAFT_SNAPSHOT_STALE"))
            .andExpect(jsonPath("$.unitPriceMinor").doesNotExist());
    }

    @Test
    void foreignMerchantCashierAuditorAndMissingBearerCannotReadReview() throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        Review review = review(owner);
        Scope foreign = scope(MerchantRole.OWNER);
        Scope cashier = scope(MerchantRole.CASHIER);
        Scope auditor = scope(MerchantRole.AUDITOR);
        mvc.perform(request(foreign, review.id())).andExpect(status().isNotFound());
        // Use a SINGLE bearer header: appending a second header to an
        // OWNER fixture could cause the filter to choose the owner's token.
        mvc.perform(get("/api/v1/internal-price-reviews/" + review.id() + "/readiness")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + cashier.bearer())
                .header("X-Identity-Id", owner.actor())
                .param("merchantId", owner.merchantId().toString())
                .param("storeId", owner.storeId().toString()))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/internal-price-reviews/" + review.id() + "/readiness")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + auditor.bearer())
                .param("merchantId", owner.merchantId().toString())
                .param("storeId", owner.storeId().toString()))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/internal-price-reviews/" + review.id() + "/readiness")
                .param("merchantId", owner.merchantId().toString())
                .param("storeId", owner.storeId().toString()))
            .andExpect(status().isUnauthorized());
        mvc.perform(request(owner, UUID.randomUUID())).andExpect(status().isNotFound());
    }

    @Test
    void disabledProductAndUnshippedMutatingMethodsFailClosed() throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        Review review = review(owner);
        mvc.perform(post("/api/v1/internal-price-reviews/" + review.id() + "/readiness")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.bearer()))
            .andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/internal-price-reviews/" + review.id() + "/readiness")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.bearer()))
            .andExpect(status().isForbidden());
        jdbc.update("UPDATE pos_internal_catalog_products SET active=false WHERE id=?",
            review.productId());
        mvc.perform(request(owner, review.id())).andExpect(status().isNotFound());
    }
}
