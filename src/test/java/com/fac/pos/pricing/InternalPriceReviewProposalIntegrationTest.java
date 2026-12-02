package com.fac.pos.pricing;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.catalog.service.InternalCatalogMasterService;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.pricing.entity.InternalPriceReviewProposal;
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

/** Flyway V38, real PostgreSQL16, no approved tax/price/quote or HTTP authority. */
@Testcontainers
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false",
    "fac.pos.catalog.internal-master-enabled=true",
    "fac.pos.pricing.internal-draft-enabled=true",
    "fac.pos.pricing.internal-review-proposal-enabled=true"
})
class InternalPriceReviewProposalIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired InternalCatalogMasterService catalog;
    @Autowired InternalPriceDraftService drafts;
    @Autowired InternalPriceReviewProposalService reviews;
    @Autowired MerchantRepository merchants;
    @Autowired StoreRepository stores;
    @Autowired PosUserRepository users;
    @Autowired MerchantMembershipRepository memberships;
    @Autowired JdbcTemplate jdbc;

    private record Scope(UUID merchantId, UUID storeId, String actor) {}

    private Scope scope(MerchantRole role) {
        Instant now = Instant.now();
        UUID merchant = UUID.randomUUID(), store = UUID.randomUUID(), user = UUID.randomUUID();
        String actor = "review-proposal-" + UUID.randomUUID();
        merchants.saveAndFlush(new Merchant(merchant, "RV-" +
            merchant.toString().substring(0, 8), "Review Tenant", now));
        stores.saveAndFlush(new Store(store, merchant, "STORE-1", "Review Store", now));
        users.saveAndFlush(new PosUser(user, actor, role.name(), now));
        memberships.saveAndFlush(new MerchantMembership(
            UUID.randomUUID(), merchant, user, role, now));
        return new Scope(merchant, store, actor);
    }

    private InternalPriceDraftService.DraftReceipt draft(Scope scope, String sku, long minor) {
        UUID product = catalog.register(scope.actor(), scope.merchantId(),
            scope.storeId(), sku, "Review Product", "BAR-" + sku).id();
        return drafts.createDraft(scope.actor(), scope.merchantId(),
            scope.storeId(), product, "TRY", 2, minor);
    }

    private static ReviewTerms terms() {
        return new ReviewTerms("EA", TaxTreatment.INCLUDED,
            TaxRounding.HALF_UP, 2_000, Instant.parse("2027-01-01T00:00:00Z"),
            Instant.parse("2027-02-01T00:00:00Z"));
    }

    @Test
    void capturesImmutableVersionAndExactLargeMinorAmountWithoutPublication() {
        Scope owner = scope(MerchantRole.OWNER);
        var draft = draft(owner, "REVIEW-A", 9_007_199_254_740_993L);
        var review = reviews.propose(owner.actor(), owner.merchantId(),
            owner.storeId(), draft.id(), draft.version(), terms());
        assertEquals(InternalPriceReviewProposal.State.PROPOSED, review.state());
        assertEquals(draft.unitPriceMinor(), review.unitPriceMinor());
        assertEquals("TRY", review.currencyCode());
        assertEquals("EA", review.terms().unitCode());
        assertEquals(2_000, review.terms().taxBasisPoints());
        assertEquals("PROPOSED", jdbc.queryForObject(
            "SELECT state FROM pos_internal_price_review_proposals WHERE id = ?",
            String.class, review.id()));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id=? AND store_id=? AND subject_id=?
              AND action='INTERNAL_PRICE_REVIEW_PROPOSED'
            """, Integer.class, owner.merchantId(), owner.storeId(), review.id()));

        var changed = drafts.reviseDraft(owner.actor(), owner.merchantId(), owner.storeId(),
            draft.id(), draft.version(), 1_500L);
        assertEquals(1, changed.version());
        assertThrows(OptimisticLockingFailureException.class,
            () -> reviews.propose(owner.actor(), owner.merchantId(),
                owner.storeId(), draft.id(), draft.version(), terms()));
        var history = reviews.readProposed(owner.actor(), owner.merchantId(),
            owner.storeId(), review.id());
        assertEquals(0L, history.draftVersion());
        assertEquals(9_007_199_254_740_993L, history.unitPriceMinor());
        assertEquals(InternalPriceReviewProposal.State.PROPOSED, history.state());
        assertEquals(1, jdbc.queryForObject(
            "SELECT count(*) FROM pos_internal_price_review_proposals WHERE draft_id=?",
            Integer.class, draft.id()));
    }

    @Test
    void managerCanProposeOnlyWithinActiveAuthorizedStoreAndProduct() {
        Scope manager = scope(MerchantRole.MANAGER);
        var draft = draft(manager, "REVIEW-B", 4_250L);
        var proposed = reviews.propose(manager.actor(), manager.merchantId(),
            manager.storeId(), draft.id(), 0, terms());
        assertEquals(4_250L, proposed.unitPriceMinor());

        Scope outsider = scope(MerchantRole.OWNER);
        Scope cashier = scope(MerchantRole.CASHIER);
        Scope auditor = scope(MerchantRole.AUDITOR);
        assertThrows(AccessDeniedException.class,
            () -> reviews.propose(outsider.actor(), manager.merchantId(),
                manager.storeId(), draft.id(), 0, terms()));
        assertThrows(AccessDeniedException.class,
            () -> reviews.propose(cashier.actor(), cashier.merchantId(),
                cashier.storeId(), draft.id(), 0, terms()));
        assertThrows(AccessDeniedException.class,
            () -> reviews.readProposed(auditor.actor(), auditor.merchantId(),
                auditor.storeId(), proposed.id()));
        assertThrows(java.util.NoSuchElementException.class,
            () -> reviews.readProposed(outsider.actor(), outsider.merchantId(),
                outsider.storeId(), proposed.id()));
        assertThrows(java.util.NoSuchElementException.class,
            () -> reviews.propose(outsider.actor(), outsider.merchantId(),
                outsider.storeId(), draft.id(), 0, terms()));

        jdbc.update("UPDATE pos_internal_catalog_products SET active=false WHERE id=?",
            draft.productId());
        assertThrows(java.util.NoSuchElementException.class,
            () -> reviews.propose(manager.actor(), manager.merchantId(),
                manager.storeId(), draft.id(), 0, terms()));
        assertThrows(java.util.NoSuchElementException.class,
            () -> reviews.readProposed(manager.actor(), manager.merchantId(),
                manager.storeId(), proposed.id()));
    }

    @Test
    void v38DatabaseConstraintsRejectCrossStoreAndForbiddenStates() {
        Scope owner = scope(MerchantRole.OWNER);
        Scope other = scope(MerchantRole.OWNER);
        var draft = draft(owner, "REVIEW-C", 123L);
        String insert = """
            INSERT INTO pos_internal_price_review_proposals(
              id,merchant_id,store_id,draft_id,draft_version,unit_price_minor,
              currency_code,minor_digits,unit_code,tax_treatment,tax_rounding,
              tax_basis_points,proposed_valid_from,proposed_valid_until,state,created_at
            ) VALUES (?,?,?,?,0,123,'TRY',2,'EA','INCLUDED','HALF_UP',
                      2000,now(),now() + interval '1 day',?,now())
            """;
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(insert, UUID.randomUUID(), owner.merchantId(), other.storeId(),
                draft.id(), "PROPOSED"));
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update(insert, UUID.randomUUID(), owner.merchantId(), owner.storeId(),
                draft.id(), "ACTIVE"));
        assertThrows(DataIntegrityViolationException.class, () ->
            jdbc.update("""
                INSERT INTO pos_internal_price_review_proposals(
                  id,merchant_id,store_id,draft_id,draft_version,unit_price_minor,
                  currency_code,minor_digits,unit_code,tax_treatment,tax_rounding,
                  tax_basis_points,proposed_valid_from,proposed_valid_until,state,created_at
                ) VALUES (?,?,?,?,0,123,'TRY',2,'EA','INCLUDED','HALF_UP',
                          2000,now(),now(),'PROPOSED',now())
                """, UUID.randomUUID(), owner.merchantId(), owner.storeId(), draft.id()));
        assertEquals(0, jdbc.queryForObject(
            "SELECT count(*) FROM pos_internal_price_review_proposals WHERE draft_id=?",
            Integer.class, draft.id()));
    }

    @Test
    void auditFailureRollsBackFlushedReviewProposalTransaction() {
        Scope owner = scope(MerchantRole.OWNER);
        var draft = draft(owner, "REVIEW-D", 200L);
        // Other test cases may already have valid review audit rows.
        // Reject ONLY this freshly allocated store's new audit, not history.
        jdbc.execute("""
            ALTER TABLE pos_audit_events ADD CONSTRAINT ck_review_proposal_audit_fail
            CHECK (action <> 'INTERNAL_PRICE_REVIEW_PROPOSED'
                   OR store_id <> '%s'::uuid)
            """.formatted(owner.storeId()));
        try {
            assertThrows(RuntimeException.class,
                () -> reviews.propose(owner.actor(), owner.merchantId(),
                    owner.storeId(), draft.id(), draft.version(), terms()));
        } finally {
            jdbc.execute("""
                ALTER TABLE pos_audit_events DROP CONSTRAINT ck_review_proposal_audit_fail
                """);
        }
        assertEquals(0, jdbc.queryForObject(
            "SELECT count(*) FROM pos_internal_price_review_proposals WHERE draft_id=?",
            Integer.class, draft.id()));
    }
}
