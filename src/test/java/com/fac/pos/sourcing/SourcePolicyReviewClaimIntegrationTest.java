package com.fac.pos.sourcing;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.SourceType;
import com.fac.pos.sourcing.entity.SourcePolicyReviewClaim.Status;
import com.fac.pos.sourcing.service.SourcePolicyProposalService;
import com.fac.pos.sourcing.service.SourcePolicyReviewClaimService;
import com.fac.pos.sourcing.service.SourcePolicyReviewClaimService.Verdict;
import com.fac.pos.store.entity.Store;
import com.fac.pos.store.repository.StoreRepository;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * V50: independent OWNER review claims and exact PostgreSQL CAS.
 * A review-case ID is NOT trusted proof, approval or source activation.
 */
@Testcontainers
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false",
    "fac.pos.sources.policy-proposal-enabled=true",
    "fac.pos.sources.policy-review-claim-enabled=true"
})
class SourcePolicyReviewClaimIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired SourcePolicyProposalService proposals;
    @Autowired SourcePolicyReviewClaimService reviews;
    @Autowired MerchantRepository merchants;
    @Autowired StoreRepository stores;
    @Autowired PosUserRepository users;
    @Autowired MerchantMembershipRepository memberships;
    @Autowired JdbcTemplate jdbc;

    private record User(UUID id, String identity) {}
    private record Setup(UUID merchant, UUID store, User author, User reviewer) {}
    private final Instant from = Instant.parse("2027-01-01T00:00:00Z");
    private final Instant until = Instant.parse("2027-06-01T00:00:00Z");

    private User user(UUID merchant, MerchantRole role) {
        UUID user = UUID.randomUUID();
        String identity = "review-claim-" + UUID.randomUUID();
        users.saveAndFlush(new PosUser(user, identity, role.name(), Instant.now()));
        memberships.saveAndFlush(new MerchantMembership(
            UUID.randomUUID(), merchant, user, role, Instant.now()));
        return new User(user, identity);
    }

    private Setup setup() {
        UUID merchant = UUID.randomUUID();
        UUID store = UUID.randomUUID();
        merchants.saveAndFlush(new Merchant(merchant,
            "REVIEW-" + merchant.toString().substring(0, 8), "Review Claim Merchant", Instant.now()));
        stores.saveAndFlush(new Store(store, merchant, "REVIEW-STORE", "Review Store", Instant.now()));
        return new Setup(merchant, store,
            user(merchant, MerchantRole.OWNER), user(merchant, MerchantRole.OWNER));
    }

    @Test void twoDifferentOwnersCreateReviewHistoryWithStrictCasButNeverActivePolicy() {
        Setup scope = setup();
        var proposal = proposals.propose(scope.author().identity(), scope.merchant(), scope.store(),
            Capability.PRICE_QUOTE, SourceType.EXTERNAL, "erp_x", 7, from, until);
        assertThrows(AccessDeniedException.class, () -> reviews.recordUnverifiedReview(
            scope.author().identity(), scope.merchant(), scope.store(),
            proposal.id(), 7, 0, "CASE-REVIEW-000001"));

        var first = reviews.recordUnverifiedReview(scope.reviewer().identity(),
            scope.merchant(), scope.store(), proposal.id(), 7, 0, "CASE-REVIEW-000001");
        assertEquals(1, first.reviewRevision());
        assertEquals(Status.UNVERIFIED_REVIEW_CLAIM, first.status());
        assertEquals(Verdict.NOT_APPROVED_NOT_ACTIVATABLE, first.verdict());
        assertEquals(first, reviews.read(scope.reviewer().identity(),
            scope.merchant(), scope.store(), first.id()));

        // Replay and stale expected revision cannot create duplicate claims/audit.
        assertThrows(IllegalStateException.class, () -> reviews.recordUnverifiedReview(
            scope.reviewer().identity(), scope.merchant(), scope.store(),
            proposal.id(), 7, 0, "CASE-REVIEW-000002"));
        var second = reviews.recordUnverifiedReview(scope.reviewer().identity(),
            scope.merchant(), scope.store(), proposal.id(), 7, 1, "CASE-REVIEW-000002");
        assertEquals(2, second.reviewRevision());
        assertNotEquals(first.id(), second.id());
        assertEquals(Verdict.NOT_APPROVED_NOT_ACTIVATABLE, second.verdict());
        assertEquals(2L, jdbc.queryForObject("""
            SELECT review_revision FROM pos_source_policy_review_revisions
            WHERE merchant_id=? AND store_id=? AND capability='PRICE_QUOTE'
            """, Long.class, scope.merchant(), scope.store()));
        assertEquals(2, jdbc.queryForObject("""
            SELECT count(*) FROM pos_source_policy_review_claims
            WHERE merchant_id=? AND store_id=? AND capability='PRICE_QUOTE'
              AND status='UNVERIFIED_REVIEW_CLAIM'
            """, Integer.class, scope.merchant(), scope.store()));
        assertEquals(2, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id=? AND store_id=? AND action='SOURCE_POLICY_REVIEW_CLAIMED'
            """, Integer.class, scope.merchant(), scope.store()));
    }

    @Test void versionMismatchAndForeignStoreCannotAdvanceReviewCounter() {
        Setup scope = setup();
        var proposal = proposals.propose(scope.author().identity(), scope.merchant(), scope.store(),
            Capability.INVENTORY, SourceType.INTERNAL, null, 3, from, until);
        assertThrows(IllegalStateException.class, () -> reviews.recordUnverifiedReview(
            scope.reviewer().identity(), scope.merchant(), scope.store(),
            proposal.id(), 4, 0, "CASE-REVIEW-000001"));
        UUID siblingStore = UUID.randomUUID();
        stores.saveAndFlush(new Store(siblingStore, scope.merchant(),
            "REVIEW-SIBLING", "Sibling", Instant.now()));
        assertThrows(NoSuchElementException.class, () -> reviews.recordUnverifiedReview(
            scope.reviewer().identity(), scope.merchant(), siblingStore,
            proposal.id(), 3, 0, "CASE-REVIEW-000001"));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_source_policy_review_revisions
            WHERE merchant_id=? AND capability='INVENTORY'
            """, Integer.class, scope.merchant()));
    }

    @Test void databaseRejectsForgeryAcrossTenantVersionSelfReviewAndMutation() {
        Setup scope = setup();
        Setup foreign = setup();
        var candidate = proposals.propose(scope.author().identity(), scope.merchant(),
            scope.store(), Capability.CATALOG_IDENTITY,
            SourceType.INTERNAL, null, 1, from, until);
        var valid = reviews.recordUnverifiedReview(scope.reviewer().identity(),
            scope.merchant(), scope.store(), candidate.id(), 1, 0, "CASE-REVIEW-000001");

        String insert = """
            INSERT INTO pos_source_policy_review_claims
              (id, merchant_id, store_id, capability, proposal_id, proposal_version,
               review_revision, claimant_id, review_case_ref, status, created_at)
            VALUES (?, ?, ?, 'CATALOG_IDENTITY', ?, ?, ?, ?, ?,
                    'UNVERIFIED_REVIEW_CLAIM', ?)
            """;
        Timestamp timestamp = Timestamp.from(Instant.now());
        // BEFORE INSERT guard may reject missing exact candidate scope before FK checks.
        assertThrows(DataAccessException.class, () ->
            jdbc.update(insert, UUID.randomUUID(), scope.merchant(), scope.store(),
                candidate.id(), 2L, 2L, scope.reviewer().id(), "CASE-REVIEW-000002", timestamp));
        assertThrows(DataAccessException.class, () ->
            jdbc.update(insert, UUID.randomUUID(), foreign.merchant(), foreign.store(),
                candidate.id(), 1L, 2L, foreign.reviewer().id(), "CASE-REVIEW-000003", timestamp));
        assertThrows(DataAccessException.class, () ->
            jdbc.update(insert, UUID.randomUUID(), scope.merchant(), scope.store(),
                candidate.id(), 1L, 2L, scope.author().id(), "CASE-REVIEW-000004", timestamp));
        assertThrows(DataAccessException.class, () ->
            jdbc.update("UPDATE pos_source_policy_review_claims SET review_case_ref=? WHERE id=?",
                "CASE-UPDATED-00005", valid.id()));
        assertThrows(DataAccessException.class, () ->
            jdbc.update("DELETE FROM pos_source_policy_review_claims WHERE id=?", valid.id()));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_source_policy_review_claims WHERE merchant_id=?
            """, Integer.class, scope.merchant()));
    }

    @Test void foreignMerchantAndCashierCannotReadReviewHistory() {
        Setup scope = setup();
        Setup foreign = setup();
        var proposal = proposals.propose(scope.author().identity(), scope.merchant(),
            scope.store(), Capability.UNIT_DEFINITION,
            SourceType.INTERNAL, null, 1, from, until);
        var claim = reviews.recordUnverifiedReview(scope.reviewer().identity(),
            scope.merchant(), scope.store(), proposal.id(), 1, 0, "CASE-REVIEW-000001");

        assertThrows(NoSuchElementException.class, () ->
            reviews.read(foreign.reviewer().identity(),
                foreign.merchant(), foreign.store(), claim.id()));
        User cashier = user(scope.merchant(), MerchantRole.CASHIER);
        assertThrows(AccessDeniedException.class, () ->
            reviews.read(cashier.identity(), scope.merchant(), scope.store(), claim.id()));
    }
}
