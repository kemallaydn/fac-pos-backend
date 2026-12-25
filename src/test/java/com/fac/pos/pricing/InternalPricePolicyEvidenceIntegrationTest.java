package com.fac.pos.pricing;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.catalog.service.InternalCatalogMasterService;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.pricing.entity.InternalPricePolicyEvidenceSubmission.Category;
import com.fac.pos.pricing.entity.InternalPricePolicyEvidenceSubmission.Status;
import com.fac.pos.pricing.model.QuoteAmountCalculator.TaxRounding;
import com.fac.pos.pricing.model.QuoteAmountCalculator.TaxTreatment;
import com.fac.pos.pricing.service.InternalPriceDraftService;
import com.fac.pos.pricing.service.InternalPricePolicyEvidenceService;
import com.fac.pos.pricing.service.InternalPriceReviewProposalService;
import com.fac.pos.pricing.service.InternalPriceReviewProposalService.ReviewTerms;
import com.fac.pos.pricing.service.InternalPriceReviewReadinessService;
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

/** Real PostgreSQL16 V39, no verified document, published price or quote. */
@Testcontainers
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false",
    "fac.pos.catalog.internal-master-enabled=true",
    "fac.pos.pricing.internal-draft-enabled=true",
    "fac.pos.pricing.internal-review-proposal-enabled=true",
    "fac.pos.pricing.internal-review-readiness-enabled=true",
    "fac.pos.pricing.internal-policy-evidence-enabled=true"
})
class InternalPricePolicyEvidenceIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        properties.add("spring.datasource.username", POSTGRES::getUsername);
        properties.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired InternalCatalogMasterService catalog;
    @Autowired InternalPriceDraftService drafts;
    @Autowired InternalPriceReviewProposalService proposals;
    @Autowired InternalPricePolicyEvidenceService evidence;
    @Autowired InternalPriceReviewReadinessService readiness;
    @Autowired MerchantRepository merchants;
    @Autowired StoreRepository stores;
    @Autowired PosUserRepository users;
    @Autowired MerchantMembershipRepository memberships;
    @Autowired JdbcTemplate jdbc;

    private record Scope(UUID merchant, UUID store, String actor) {}
    private record Review(UUID proposalId, InternalPriceDraftService.DraftReceipt draft) {}

    private Scope scope(MerchantRole role) {
        var now = Instant.now();
        UUID merchantId = UUID.randomUUID(), storeId = UUID.randomUUID(), user = UUID.randomUUID();
        String actor = "policy-evidence-" + UUID.randomUUID();
        merchants.saveAndFlush(new Merchant(merchantId,
            "EV-" + merchantId.toString().substring(0, 8), "Evidence Tenant", now));
        stores.saveAndFlush(new Store(storeId, merchantId, "STORE-1", "Evidence Store", now));
        users.saveAndFlush(new PosUser(user, actor, role.name(), now));
        memberships.saveAndFlush(new MerchantMembership(
            UUID.randomUUID(), merchantId, user, role, now));
        return new Scope(merchantId, storeId, actor);
    }

    private Review review(Scope scope) {
        var sku = "EV-" + UUID.randomUUID().toString().substring(0, 8);
        UUID product = catalog.register(scope.actor(), scope.merchant(),
            scope.store(), sku, "Evidence Product", "BAR-" + sku).id();
        var draft = drafts.createDraft(scope.actor(), scope.merchant(), scope.store(),
            product, "TRY", 2, 9_007_199_254_740_993L);
        var review = proposals.propose(scope.actor(), scope.merchant(), scope.store(),
            draft.id(), draft.version(), new ReviewTerms("EA",
                TaxTreatment.INCLUDED, TaxRounding.HALF_UP, 2_000,
                Instant.parse("2027-01-01T00:00:00Z"),
                Instant.parse("2027-02-01T00:00:00Z")));
        return new Review(review.id(), draft);
    }

    @Test
    void allFiveCategoriesAreUnverifiedAndNeverUnlockReadiness() {
        Scope owner = scope(MerchantRole.OWNER);
        var rev = review(owner);
        int i = 1;
        for (var category : Category.values()) {
            String digest = String.format("%064x", i++);
            var result = evidence.submitClaim(owner.actor(), owner.merchant(), owner.store(),
                rev.proposalId(), category, digest);
            assertEquals(Status.SUBMITTED_UNVERIFIED, result.status());
            assertEquals(category, result.category());
            assertEquals(digest, result.evidenceFingerprint());
            assertEquals(rev.draft().version(), result.draftVersion());
            assertEquals(Status.SUBMITTED_UNVERIFIED,
                evidence.readClaim(owner.actor(), owner.merchant(), owner.store(),
                    result.id()).status());
            assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM pos_audit_events
                WHERE merchant_id=? AND store_id=? AND subject_id=?
                AND action='INTERNAL_PRICE_EVIDENCE_SUBMITTED'
                """, Integer.class, owner.merchant(), owner.store(), result.id()));
        }
        var check = readiness.assess(owner.actor(), owner.merchant(), owner.store(),
            rev.proposalId());
        assertEquals(InternalPriceReviewReadinessService.Status.BLOCKED, check.status());
        // Five mandatory unverified authorities must remain; optional
        // PROPOSED_WINDOW_NOT_CURRENT may add a sixth reason.
        assertEquals(5L, check.blockers().stream()
            .filter(reason -> reason.name().endsWith("_UNVERIFIED")).count());
        assertTrue(check.blockers().contains(
            InternalPriceReviewReadinessService.Blocker.TAX_POLICY_UNVERIFIED));
        assertEquals(5, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_price_policy_evidence_submissions
            WHERE merchant_id=? AND store_id=? AND proposal_id=?
            """, Integer.class, owner.merchant(), owner.store(), rev.proposalId()));
    }

    @Test
    void duplicatesRejectAndStoreScopeCannotCrossTenants() {
        Scope owner = scope(MerchantRole.OWNER);
        Scope foreign = scope(MerchantRole.OWNER);
        var rev = review(owner);
        String digest = "b".repeat(64);
        evidence.submitClaim(owner.actor(), owner.merchant(), owner.store(),
            rev.proposalId(), Category.TAX, digest);
        assertThrows(DataIntegrityViolationException.class,
            () -> evidence.submitClaim(owner.actor(), owner.merchant(), owner.store(),
                rev.proposalId(), Category.TAX, digest));
        assertThrows(AccessDeniedException.class,
            () -> evidence.submitClaim(foreign.actor(), owner.merchant(), owner.store(),
                rev.proposalId(), Category.UNIT, "c".repeat(64)));
        assertThrows(java.util.NoSuchElementException.class,
            () -> evidence.submitClaim(foreign.actor(), foreign.merchant(), foreign.store(),
                rev.proposalId(), Category.UNIT, "c".repeat(64)));
        String sql = """
            INSERT INTO pos_internal_price_policy_evidence_submissions
              (id,merchant_id,store_id,proposal_id,draft_version,category,
               evidence_fingerprint,submitted_by,status,submitted_at)
              VALUES (?,?,?,?,0,?,?,? ,?,now())
            """;
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql,
            UUID.randomUUID(), foreign.merchant(), foreign.store(), rev.proposalId(),
            "TAX", "d".repeat(64), UUID.randomUUID(), "SUBMITTED_UNVERIFIED"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql,
            UUID.randomUUID(), owner.merchant(), owner.store(), rev.proposalId(),
            "TAX", "e".repeat(64), UUID.randomUUID(), "APPROVED"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql,
            UUID.randomUUID(), owner.merchant(), owner.store(), rev.proposalId(),
            "OTHER", "e".repeat(64), UUID.randomUUID(), "SUBMITTED_UNVERIFIED"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql,
            UUID.randomUUID(), owner.merchant(), owner.store(), rev.proposalId(),
            "TAX", "E".repeat(64), UUID.randomUUID(), "SUBMITTED_UNVERIFIED"));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_price_policy_evidence_submissions
            WHERE proposal_id=?
            """, Integer.class, rev.proposalId()));
    }

    @Test
    void concurrentIdenticalFingerprintClaimsKeepOneUnverifiedWitnessAndAudit() throws Exception {
        Scope owner = scope(MerchantRole.OWNER);
        Review review = review(owner);
        var ready = new java.util.concurrent.CountDownLatch(2);
        var go = new java.util.concurrent.CountDownLatch(1);
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<InternalPricePolicyEvidenceService.EvidenceReceipt> submit = () -> {
                ready.countDown();
                assertTrue(go.await(10, java.util.concurrent.TimeUnit.SECONDS));
                try {
                    return evidence.submitClaim(owner.actor(), owner.merchant(), owner.store(),
                        review.proposalId(), Category.TAX, "a".repeat(64));
                } catch (org.springframework.dao.DataIntegrityViolationException duplicate) {
                    return null;
                }
            };
            var a = pool.submit(submit);
            var b = pool.submit(submit);
            assertTrue(ready.await(10, java.util.concurrent.TimeUnit.SECONDS));
            go.countDown();
            var first = a.get(15, java.util.concurrent.TimeUnit.SECONDS);
            var second = b.get(15, java.util.concurrent.TimeUnit.SECONDS);
            assertTrue((first == null) != (second == null));
            var winner = first != null ? first : second;
            assertEquals(Status.SUBMITTED_UNVERIFIED, winner.status());
            assertEquals(winner, evidence.readClaim(owner.actor(), owner.merchant(), owner.store(), winner.id()));
            assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM pos_internal_price_policy_evidence_submissions
                WHERE merchant_id=? AND store_id=? AND proposal_id=?
                """, Integer.class, owner.merchant(), owner.store(), review.proposalId()));
            assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM pos_audit_events WHERE merchant_id=? AND store_id=?
                    AND action='INTERNAL_PRICE_EVIDENCE_SUBMITTED'
                """, Integer.class, owner.merchant(), owner.store()));
            assertEquals(InternalPriceReviewReadinessService.Status.BLOCKED,
                readiness.assess(owner.actor(), owner.merchant(), owner.store(), review.proposalId()).status());
        }
    }

    @Test
    void staleVersionDoesNotAllowClaimOrAlterExistingReview() {
        Scope owner = scope(MerchantRole.OWNER);
        var rev = review(owner);
        drafts.reviseDraft(owner.actor(), owner.merchant(), owner.store(),
            rev.draft().id(), rev.draft().version(), 77L);
        assertThrows(OptimisticLockingFailureException.class,
            () -> evidence.submitClaim(owner.actor(), owner.merchant(), owner.store(),
                rev.proposalId(), Category.TAX, "a".repeat(64)));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_price_policy_evidence_submissions
            WHERE proposal_id=?
            """, Integer.class, rev.proposalId()));
    }

    @Test
    void forcedAuditFailureRollsBackEvidenceWrite() {
        Scope owner = scope(MerchantRole.OWNER);
        var rev = review(owner);
        jdbc.execute("""
            ALTER TABLE pos_audit_events
            ADD CONSTRAINT ck_evidence_submitted_audit_fail
            CHECK (action <> 'INTERNAL_PRICE_EVIDENCE_SUBMITTED'
                   OR store_id <> '%s'::uuid)
            """.formatted(owner.store()));
        try {
            assertThrows(RuntimeException.class,
                () -> evidence.submitClaim(owner.actor(), owner.merchant(), owner.store(),
                    rev.proposalId(), Category.TAX, "f".repeat(64)));
        } finally {
            jdbc.execute("""
                ALTER TABLE pos_audit_events
                DROP CONSTRAINT ck_evidence_submitted_audit_fail
                """);
        }
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_price_policy_evidence_submissions
            WHERE proposal_id=?
            """, Integer.class, rev.proposalId()));
    }

    @Test
    void v43ExactProposalVersionBlocksForgedClaimAndRetroactiveRewrites() {
        Scope owner = scope(MerchantRole.OWNER);
        var rev = review(owner);
        long historicalVersion = rev.draft().version();

        // Existing V39 tenant/store/proposal FK accepts a forged version.
        // New V43 composite FK must deny it even when CHECKs are valid.
        String insert = """
            INSERT INTO pos_internal_price_policy_evidence_submissions
              (id,merchant_id,store_id,proposal_id,draft_version,category,
               evidence_fingerprint,submitted_by,status,submitted_at)
              VALUES (?,?,?,?,?,?,?,?,?,now())
            """;
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(insert,
            UUID.randomUUID(), owner.merchant(), owner.store(), rev.proposalId(),
            historicalVersion + 1, "TAX", "9".repeat(64), UUID.randomUUID(),
            "SUBMITTED_UNVERIFIED"));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_price_policy_evidence_submissions
            WHERE proposal_id=?
            """, Integer.class, rev.proposalId()));

        // Authorized original submission still inserts and audits correctly.
        var claim = evidence.submitClaim(owner.actor(), owner.merchant(), owner.store(),
            rev.proposalId(), Category.TAX, "9".repeat(64));
        assertEquals(historicalVersion, claim.draftVersion());
        assertEquals(Status.SUBMITTED_UNVERIFIED, claim.status());

        // The historical V38 proposal version and V39 claim version cannot
        // be rewritten once this exact FK link exists.
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
            UPDATE pos_internal_price_review_proposals
            SET draft_version=draft_version+1 WHERE id=?
            """, rev.proposalId()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
            UPDATE pos_internal_price_policy_evidence_submissions
            SET draft_version=draft_version+1 WHERE id=?
            """, claim.id()));

        // V37 is intentionally mutable under CAS. Revision does not rewrite
        // historical V38/V39 snapshots or create an approved sellable price.
        assertDoesNotThrow(() -> drafts.reviseDraft(
            owner.actor(), owner.merchant(), owner.store(),
            rev.draft().id(), rev.draft().version(), 123456L));
        assertEquals(historicalVersion, jdbc.queryForObject("""
            SELECT draft_version FROM pos_internal_price_review_proposals WHERE id=?
            """, Long.class, rev.proposalId()));
        assertEquals(historicalVersion, jdbc.queryForObject("""
            SELECT draft_version FROM pos_internal_price_policy_evidence_submissions WHERE id=?
            """, Long.class, claim.id()));
        assertEquals(InternalPriceReviewReadinessService.Status.BLOCKED,
            readiness.assess(owner.actor(), owner.merchant(), owner.store(),
                rev.proposalId()).status());
    }
}
