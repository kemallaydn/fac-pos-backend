package com.fac.pos.sourcing;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.SourceType;
import com.fac.pos.sourcing.service.SourcePolicyProposalService;
import com.fac.pos.sourcing.service.SourcePolicyReadinessService;
import com.fac.pos.sourcing.service.SourcePolicyReadinessService.Finding;
import com.fac.pos.sourcing.service.SourcePolicyReadinessService.Verdict;
import com.fac.pos.store.entity.Store;
import com.fac.pos.store.repository.StoreRepository;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** B3.2 verifies repeatable-read diagnostics against real tenant-scoped V49 rows. */
@Testcontainers
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false",
    "fac.pos.sources.policy-proposal-enabled=true",
    "fac.pos.sources.policy-readiness-enabled=true"
})
class SourcePolicyReadinessIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES =
        new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired SourcePolicyProposalService proposals;
    @Autowired SourcePolicyReadinessService readiness;
    @Autowired MerchantRepository merchants;
    @Autowired StoreRepository stores;
    @Autowired PosUserRepository users;
    @Autowired MerchantMembershipRepository memberships;

    private record Scope(UUID merchant, UUID store, UUID user, String identity) {}

    private Scope scope(MerchantRole role) {
        UUID merchant = UUID.randomUUID();
        UUID store = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        String identity = "readiness-" + UUID.randomUUID();
        Instant now = Instant.now();
        merchants.saveAndFlush(new Merchant(merchant,
            "READ-" + merchant.toString().substring(0, 8), "Readiness Test", now));
        stores.saveAndFlush(new Store(store, merchant, "READ-STORE", "Readiness Store", now));
        users.saveAndFlush(new PosUser(actor, identity, role.name(), now));
        memberships.saveAndFlush(new MerchantMembership(
            UUID.randomUUID(), merchant, actor, role, now));
        return new Scope(merchant, store, actor, identity);
    }

    @Test
    void overlapAndVersionWarningsNeverAuthorizeARealSource() {
        var owner = scope(MerchantRole.OWNER);
        Instant now = Instant.now();
        Instant from = now.minus(Duration.ofDays(2));
        Instant until = now.plus(Duration.ofDays(2));
        var internal = proposals.propose(owner.identity(), owner.merchant(), owner.store(),
            Capability.PRICE_QUOTE, SourceType.INTERNAL, null, 1, from, until);
        var external = proposals.propose(owner.identity(), owner.merchant(), owner.store(),
            Capability.PRICE_QUOTE, SourceType.EXTERNAL, "erp_x", 2,
            now.minus(Duration.ofDays(1)), now.plus(Duration.ofDays(4)));

        var review = readiness.review(owner.identity(), owner.merchant(),
            owner.store(), internal.id());
        assertEquals(Verdict.NOT_APPROVED_NOT_ACTIVATABLE, review.verdict());
        assertEquals(internal.id(), review.proposalId());
        assertEquals(Capability.PRICE_QUOTE, review.capability());
        assertTrue(review.completeHistory());
        assertTrue(review.findings().contains(Finding.HUMAN_APPROVAL_REQUIRED));
        assertTrue(review.findings().contains(Finding.OVERLAPPING_PROPOSAL_WINDOW));
        assertTrue(review.findings().contains(Finding.NEWER_PROPOSAL_VERSION_EXISTS));

        var externalReview = readiness.review(owner.identity(), owner.merchant(),
            owner.store(), external.id());
        assertEquals(Verdict.NOT_APPROVED_NOT_ACTIVATABLE, externalReview.verdict());
        assertTrue(externalReview.findings().contains(Finding.PROVIDER_READINESS_NOT_VERIFIED));
        assertTrue(externalReview.findings().contains(Finding.OVERLAPPING_PROPOSAL_WINDOW));
    }

    @Test
    void touchingIntervalsAreNotOverlapsAndStoreOrMerchantCannotReadOthers() {
        var owner = scope(MerchantRole.OWNER);
        Instant now = Instant.now();
        Instant from = now.minus(Duration.ofDays(3));
        Instant until = now.plus(Duration.ofDays(3));
        var first = proposals.propose(owner.identity(), owner.merchant(), owner.store(),
            Capability.INVENTORY, SourceType.INTERNAL, null, 2, from, until);
        proposals.propose(owner.identity(), owner.merchant(), owner.store(),
            Capability.INVENTORY, SourceType.EXTERNAL, "erp_x", 1,
            until, until.plus(Duration.ofDays(5)));
        var review = readiness.review(owner.identity(), owner.merchant(), owner.store(),
            first.id());
        assertEquals(Verdict.NOT_APPROVED_NOT_ACTIVATABLE, review.verdict());
        assertFalse(review.findings().contains(Finding.OVERLAPPING_PROPOSAL_WINDOW));
        assertFalse(review.findings().contains(Finding.NEWER_PROPOSAL_VERSION_EXISTS));

        UUID otherStore = UUID.randomUUID();
        stores.saveAndFlush(new Store(otherStore, owner.merchant(),
            "READ-OTHER", "Other Store", Instant.now()));
        assertThrows(NoSuchElementException.class, () ->
            readiness.review(owner.identity(), owner.merchant(), otherStore, first.id()));
        var otherMerchant = scope(MerchantRole.OWNER);
        assertThrows(NoSuchElementException.class, () ->
            readiness.review(otherMerchant.identity(), otherMerchant.merchant(),
                otherMerchant.store(), first.id()));
    }

    @Test
    void nonOwnerCannotInspectSensitiveSourcePolicyHistory() {
        var manager = scope(MerchantRole.MANAGER);
        assertThrows(AccessDeniedException.class, () ->
            readiness.review(manager.identity(), manager.merchant(),
                manager.store(), UUID.randomUUID()));
        var cashier = scope(MerchantRole.CASHIER);
        assertThrows(AccessDeniedException.class, () ->
            readiness.review(cashier.identity(), cashier.merchant(),
                cashier.store(), UUID.randomUUID()));
    }
}
