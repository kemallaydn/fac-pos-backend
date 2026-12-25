package com.fac.pos.pricing;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.catalog.service.InternalCatalogMasterService;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.pricing.entity.InternalPricePolicyEvidenceSubmission.Category;
import com.fac.pos.pricing.entity.InternalPricePolicyIntegrityFinding.Outcome;
import com.fac.pos.pricing.entity.InternalPricePolicyIntegrityFinding.Status;
import com.fac.pos.pricing.model.BoundedEvidenceDigest;
import com.fac.pos.pricing.model.QuoteAmountCalculator.TaxRounding;
import com.fac.pos.pricing.model.QuoteAmountCalculator.TaxTreatment;
import com.fac.pos.pricing.service.InternalPriceDraftService;
import com.fac.pos.pricing.service.InternalPricePolicyEvidenceService;
import com.fac.pos.pricing.service.InternalPricePolicyIntegrityService;
import com.fac.pos.pricing.service.InternalPriceReviewProposalService;
import com.fac.pos.pricing.service.InternalPriceReviewProposalService.ReviewTerms;
import com.fac.pos.pricing.service.InternalPriceReviewReadinessService;
import com.fac.pos.store.entity.Store;
import com.fac.pos.store.repository.StoreRepository;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import java.nio.charset.StandardCharsets;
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

/** End-to-end V40 PostgreSQL16, no real documents or approved pricing. */
@Testcontainers
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false",
    "fac.pos.catalog.internal-master-enabled=true",
    "fac.pos.pricing.internal-draft-enabled=true",
    "fac.pos.pricing.internal-review-proposal-enabled=true",
    "fac.pos.pricing.internal-policy-evidence-enabled=true",
    "fac.pos.pricing.internal-policy-integrity-enabled=true",
    "fac.pos.pricing.internal-review-readiness-enabled=true"
})
class InternalPricePolicyIntegrityIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired InternalCatalogMasterService catalog;
    @Autowired InternalPriceDraftService drafts;
    @Autowired InternalPriceReviewProposalService proposals;
    @Autowired InternalPricePolicyEvidenceService evidence;
    @Autowired InternalPricePolicyIntegrityService integrity;
    @Autowired InternalPriceReviewReadinessService readiness;
    @Autowired MerchantRepository merchants;
    @Autowired StoreRepository stores;
    @Autowired PosUserRepository users;
    @Autowired MerchantMembershipRepository memberships;
    @Autowired JdbcTemplate jdbc;

    private record Actor(UUID userId, String identity) {}
    private record Scope(UUID merchant, UUID store, Actor submitter, Actor owner) {}
    private record Claim(UUID id, UUID proposalId,
            InternalPriceDraftService.DraftReceipt draft, String digest) {}
    private static final byte[] BYTES = "price evidence sample content"
        .getBytes(StandardCharsets.UTF_8);

    private Actor actor(UUID merchant, MerchantRole role) {
        UUID userId = UUID.randomUUID();
        String identity = "integrity-" + UUID.randomUUID();
        Instant now = Instant.now();
        users.saveAndFlush(new PosUser(userId, identity, role.name(), now));
        memberships.saveAndFlush(new MerchantMembership(
            UUID.randomUUID(), merchant, userId, role, now));
        return new Actor(userId, identity);
    }

    private Scope scope() {
        Instant now = Instant.now();
        UUID merchant = UUID.randomUUID(), store = UUID.randomUUID();
        merchants.saveAndFlush(new Merchant(merchant,
            "IG-" + merchant.toString().substring(0, 8), "Integrity Merchant", now));
        stores.saveAndFlush(new Store(store, merchant, "STORE-1", "Integrity Store", now));
        return new Scope(merchant, store, actor(merchant, MerchantRole.MANAGER),
            actor(merchant, MerchantRole.OWNER));
    }

    private Claim claim(Scope scope, Category category, byte[] submittedBytes) {
        String sku = "IG-" + UUID.randomUUID().toString().substring(0, 8);
        var product = catalog.register(scope.submitter().identity(), scope.merchant(),
            scope.store(), sku, "Integrity Product", "BAR-" + sku).id();
        var draft = drafts.createDraft(scope.submitter().identity(), scope.merchant(),
            scope.store(), product, "TRY", 2, 9_007_199_254_740_993L);
        var proposal = proposals.propose(scope.submitter().identity(), scope.merchant(),
            scope.store(), draft.id(), draft.version(),
            new ReviewTerms("EA", TaxTreatment.INCLUDED, TaxRounding.HALF_UP, 2000,
                Instant.parse("2027-01-01T00:00:00Z"),
                Instant.parse("2027-02-01T00:00:00Z")));
        String digest = BoundedEvidenceDigest.sha256(submittedBytes);
        var submission = evidence.submitClaim(scope.submitter().identity(),
            scope.merchant(), scope.store(), proposal.id(), category, digest);
        return new Claim(submission.id(), proposal.id(), draft, digest);
    }

    @Test
    void independentOwnerChecksEqualBytesButCannotApproveTaxOrPrice() {
        var s = scope();
        var c = claim(s, Category.TAX, BYTES);
        var result = integrity.checkClaim(s.owner().identity(), s.merchant(),
            s.store(), c.id(), BYTES);
        assertEquals(Outcome.MATCHED_UNVERIFIED, result.outcome());
        assertEquals(Status.INTEGRITY_ONLY, result.status());
        assertEquals(s.owner().userId(), result.reviewedBy());
        assertEquals(result, integrity.readFinding(s.owner().identity(),
            s.merchant(), s.store(), result.id()));
        assertEquals("MATCHED_UNVERIFIED", jdbc.queryForObject(
            "SELECT outcome FROM pos_internal_price_policy_integrity_findings WHERE id=?",
            String.class, result.id()));
        assertEquals(s.submitter().userId(), jdbc.queryForObject(
            "SELECT submitted_by FROM pos_internal_price_policy_integrity_findings WHERE id=?",
            UUID.class, result.id()));
        assertEquals(c.digest(), jdbc.queryForObject(
            "SELECT observed_fingerprint FROM pos_internal_price_policy_integrity_findings WHERE id=?",
            String.class, result.id()));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id=? AND store_id=? AND subject_id=?
              AND action='INTERNAL_PRICE_INTEGRITY_CHECKED'
            """, Integer.class, s.merchant(), s.store(), result.id()));
        var remaining = readiness.assess(s.owner().identity(), s.merchant(),
            s.store(), c.proposalId());
        assertEquals(InternalPriceReviewReadinessService.Status.BLOCKED, remaining.status());
        assertEquals(5L, remaining.blockers().stream()
            .filter(v -> v.name().endsWith("_UNVERIFIED")).count());
    }

    @Test
    void mismatchPersistsOnlyIntegrityFindingAndNoApproval() {
        var s = scope();
        var c = claim(s, Category.CURRENCY, BYTES);
        var result = integrity.checkClaim(s.owner().identity(), s.merchant(),
            s.store(), c.id(), "different bytes".getBytes(StandardCharsets.UTF_8));
        assertEquals(Outcome.MISMATCH, result.outcome());
        assertEquals(Status.INTEGRITY_ONLY, result.status());
        assertNotEquals(c.digest(), jdbc.queryForObject(
            "SELECT observed_fingerprint FROM pos_internal_price_policy_integrity_findings WHERE id=?",
            String.class, result.id()));
    }

    @Test
    void managerAndSameOwnerAndCashierCannotReviewOrRead() {
        var s = scope();
        var c = claim(s, Category.UNIT, BYTES);
        assertThrows(AccessDeniedException.class,
            () -> integrity.checkClaim(s.submitter().identity(), s.merchant(),
                s.store(), c.id(), BYTES));
        var cashier = actor(s.merchant(), MerchantRole.CASHIER);
        assertThrows(AccessDeniedException.class,
            () -> integrity.checkClaim(cashier.identity(), s.merchant(),
                s.store(), c.id(), BYTES));

        var ownerSubmission = evidence.submitClaim(s.owner().identity(), s.merchant(),
            s.store(), c.proposalId(), Category.VALIDITY,
            BoundedEvidenceDigest.sha256(BYTES));
        assertThrows(AccessDeniedException.class,
            () -> integrity.checkClaim(s.owner().identity(), s.merchant(),
                s.store(), ownerSubmission.id(), BYTES));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_price_policy_integrity_findings
            WHERE merchant_id=? AND store_id=?
            """, Integer.class, s.merchant(), s.store()));
    }

    @Test
    void otherMerchantCannotReadOrWriteThisStoresClaim() {
        var s = scope();
        var c = claim(s, Category.ROUNDING, BYTES);
        var foreign = scope();
        assertThrows(AccessDeniedException.class,
            () -> integrity.checkClaim(foreign.owner().identity(),
                s.merchant(), s.store(), c.id(), BYTES));
        assertThrows(java.util.NoSuchElementException.class,
            () -> integrity.checkClaim(foreign.owner().identity(), foreign.merchant(),
                foreign.store(), c.id(), BYTES));
        assertThrows(java.util.NoSuchElementException.class,
            () -> integrity.readFinding(s.owner().identity(), s.merchant(),
                s.store(), UUID.randomUUID()));
    }

    @Test
    void staleDraftAndDuplicateFindingAreRejectedWithoutExtraAudit() {
        var s = scope();
        var first = claim(s, Category.VALIDITY, BYTES);
        drafts.reviseDraft(s.submitter().identity(), s.merchant(), s.store(),
            first.draft().id(), first.draft().version(), 100L);
        assertThrows(OptimisticLockingFailureException.class,
            () -> integrity.checkClaim(s.owner().identity(), s.merchant(),
                s.store(), first.id(), BYTES));

        var second = claim(s, Category.TAX, BYTES);
        integrity.checkClaim(s.owner().identity(), s.merchant(),
            s.store(), second.id(), BYTES);
        assertThrows(DataIntegrityViolationException.class,
            () -> integrity.checkClaim(s.owner().identity(), s.merchant(),
                s.store(), second.id(), BYTES));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_price_policy_integrity_findings
            WHERE merchant_id=? AND store_id=?
            """, Integer.class, s.merchant(), s.store()));
    }

    @Test
    void concurrentSameClaimChecksCreateOneIntegrityOnlyWitnessAndAudit() throws Exception {
        var s = scope();
        var claim = claim(s, Category.TAX, BYTES);
        var ready = new java.util.concurrent.CountDownLatch(2);
        var go = new java.util.concurrent.CountDownLatch(1);
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<InternalPricePolicyIntegrityService.IntegrityReceipt> check = () -> {
                ready.countDown();
                assertTrue(go.await(10, java.util.concurrent.TimeUnit.SECONDS));
                try {
                    return integrity.checkClaim(s.owner().identity(), s.merchant(), s.store(), claim.id(), BYTES);
                } catch (org.springframework.dao.DataIntegrityViolationException duplicate) {
                    return null;
                }
            };
            var a = pool.submit(check);
            var b = pool.submit(check);
            assertTrue(ready.await(10, java.util.concurrent.TimeUnit.SECONDS));
            go.countDown();
            var first = a.get(15, java.util.concurrent.TimeUnit.SECONDS);
            var second = b.get(15, java.util.concurrent.TimeUnit.SECONDS);
            assertTrue((first == null) != (second == null));
            var winner = first != null ? first : second;
            assertEquals(Status.INTEGRITY_ONLY, winner.status());
            assertEquals(Outcome.MATCHED_UNVERIFIED, winner.outcome());
            assertEquals(winner, integrity.readFinding(s.owner().identity(), s.merchant(), s.store(), winner.id()));
            assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM pos_internal_price_policy_integrity_findings
                WHERE merchant_id=? AND store_id=? AND claim_id=?
                """, Integer.class, s.merchant(), s.store(), claim.id()));
            assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM pos_audit_events WHERE merchant_id=? AND store_id=?
                    AND action='INTERNAL_PRICE_INTEGRITY_CHECKED'
                """, Integer.class, s.merchant(), s.store()));
            assertEquals(InternalPriceReviewReadinessService.Status.BLOCKED,
                readiness.assess(s.owner().identity(), s.merchant(), s.store(), claim.proposalId()).status());
        }
    }

    @Test
    void v40ForeignKeySeparationAndOutcomeConstraintsFailClosed() {
        var s = scope();
        var c = claim(s, Category.TAX, BYTES);
        var other = scope();
        String sql = """
            INSERT INTO pos_internal_price_policy_integrity_findings
            (id,merchant_id,store_id,claim_id,claim_fingerprint,observed_fingerprint,
             submitted_by,reviewed_by,outcome,status,reviewed_at)
            VALUES (?,?,?,?,?,?,?,?,?,?,now())
            """;
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql,
            UUID.randomUUID(), other.merchant(), other.store(), c.id(),
            c.digest(), c.digest(), s.submitter().userId(), s.owner().userId(),
            "MATCHED_UNVERIFIED", "INTEGRITY_ONLY"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql,
            UUID.randomUUID(), s.merchant(), s.store(), c.id(),
            c.digest(), c.digest(), s.submitter().userId(), s.submitter().userId(),
            "MATCHED_UNVERIFIED", "INTEGRITY_ONLY"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql,
            UUID.randomUUID(), s.merchant(), s.store(), c.id(),
            c.digest(), c.digest(), s.submitter().userId(), s.owner().userId(),
            "VERIFIED", "INTEGRITY_ONLY"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql,
            UUID.randomUUID(), s.merchant(), s.store(), c.id(),
            c.digest(), c.digest(), s.submitter().userId(), s.owner().userId(),
            "MATCHED_UNVERIFIED", "APPROVED"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql,
            UUID.randomUUID(), s.merchant(), s.store(), c.id(),
            c.digest(), c.digest(), s.submitter().userId(), s.owner().userId(),
            "MISMATCH", "INTEGRITY_ONLY"));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_price_policy_integrity_findings WHERE claim_id=?
            """, Integer.class, c.id()));
    }

    @Test
    void auditFailureRollsBackAnOtherwiseInsertedFinding() {
        var s = scope();
        var c = claim(s, Category.TAX, BYTES);
        jdbc.execute("""
            ALTER TABLE pos_audit_events
            ADD CONSTRAINT ck_integrity_audit_fail
            CHECK (action <> 'INTERNAL_PRICE_INTEGRITY_CHECKED'
                   OR store_id <> '%s'::uuid)
            """.formatted(s.store()));
        try {
            assertThrows(RuntimeException.class,
                () -> integrity.checkClaim(s.owner().identity(), s.merchant(),
                    s.store(), c.id(), BYTES));
        } finally {
            jdbc.execute("""
                ALTER TABLE pos_audit_events DROP CONSTRAINT ck_integrity_audit_fail
                """);
        }
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_price_policy_integrity_findings
            WHERE claim_id=?
            """, Integer.class, c.id()));
    }

    @Test
    void v42ExactClaimForeignKeyRejectsForgedFindingIdentityAndParentRewrites() {
        var s = scope();
        var c = claim(s, Category.TAX, BYTES);
        String fake = c.digest().equals("0".repeat(64))
            ? "1".repeat(64) : "0".repeat(64);
        String insert = """
            INSERT INTO pos_internal_price_policy_integrity_findings
            (id,merchant_id,store_id,claim_id,claim_fingerprint,observed_fingerprint,
             submitted_by,reviewed_by,outcome,status,reviewed_at)
            VALUES (?,?,?,?,?,?,?,?,?,?,now())
            """;
        // All V40 CHECKs pass here: V42 exact-claim FK must reject them.
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(insert,
            UUID.randomUUID(), s.merchant(), s.store(), c.id(),
            fake, fake, s.submitter().userId(), s.owner().userId(),
            "MATCHED_UNVERIFIED", "INTEGRITY_ONLY"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(insert,
            UUID.randomUUID(), s.merchant(), s.store(), c.id(),
            c.digest(), c.digest(), UUID.randomUUID(), s.owner().userId(),
            "MATCHED_UNVERIFIED", "INTEGRITY_ONLY"));

        // Correct service write still works on V42.
        var finding = integrity.checkClaim(s.owner().identity(), s.merchant(),
            s.store(), c.id(), BYTES);
        assertEquals(Outcome.MATCHED_UNVERIFIED, finding.outcome());
        // Attempted direct SQL tampering with either side of the FK fails.
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
            UPDATE pos_internal_price_policy_integrity_findings
            SET claim_fingerprint=?, observed_fingerprint=? WHERE id=?
            """, fake, fake, finding.id()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
            UPDATE pos_internal_price_policy_integrity_findings
            SET submitted_by=? WHERE id=?
            """, UUID.randomUUID(), finding.id()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
            UPDATE pos_internal_price_policy_evidence_submissions
            SET evidence_fingerprint=? WHERE id=?
            """, fake, c.id()));
        assertEquals(c.digest(), jdbc.queryForObject("""
            SELECT claim_fingerprint
            FROM pos_internal_price_policy_integrity_findings WHERE id=?
            """, String.class, finding.id()));
        assertEquals("SUBMITTED_UNVERIFIED", jdbc.queryForObject("""
            SELECT status FROM pos_internal_price_policy_evidence_submissions
            WHERE id=?
            """, String.class, c.id()));
    }
}
