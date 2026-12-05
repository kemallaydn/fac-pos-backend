package com.fac.pos.sourcing;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.SourceType;
import com.fac.pos.sourcing.model.SourceCandidateFailureAssessment.AuthorityVerdict;
import com.fac.pos.sourcing.model.SourceCandidateFailureAssessment.Fallback;
import com.fac.pos.sourcing.model.SourceCandidateFailureAssessment.NextAction;
import com.fac.pos.sourcing.model.SourceCandidateFailureAssessment.Observation;
import com.fac.pos.sourcing.model.SourceCandidateFailureAssessment.SafeState;
import com.fac.pos.sourcing.service.SourceCandidateOutageAssessmentService;
import com.fac.pos.sourcing.service.SourcePolicyProposalService;
import com.fac.pos.store.entity.Store;
import com.fac.pos.store.repository.StoreRepository;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * PostgreSQL V49 candidate lookup with a separately disabled-by-default
 * B3.4 read-only outage diagnostic. No provider, financial or stock API.
 */
@Testcontainers
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false",
    "fac.pos.sources.policy-proposal-enabled=true",
    "fac.pos.sources.outage-assessment-enabled=true"
})
class SourceCandidateOutageAssessmentIntegrationTest {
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
    @Autowired SourceCandidateOutageAssessmentService assessments;
    @Autowired MerchantRepository merchants;
    @Autowired StoreRepository stores;
    @Autowired PosUserRepository users;
    @Autowired MerchantMembershipRepository memberships;
    @Autowired JdbcTemplate jdbc;

    private record Scope(UUID merchant, UUID store, String identity) {}

    private Scope scope(MerchantRole role) {
        UUID merchant = UUID.randomUUID();
        UUID store = UUID.randomUUID();
        UUID user = UUID.randomUUID();
        Instant now = Instant.now();
        String identity = "outage-assess-" + UUID.randomUUID();
        merchants.saveAndFlush(new Merchant(merchant,
            "OUTAGE-" + merchant.toString().substring(0, 8), "Source Outage Test", now));
        stores.saveAndFlush(new Store(store, merchant, "OUTAGE-STORE", "Outage Store", now));
        users.saveAndFlush(new PosUser(user, identity, role.name(), now));
        memberships.saveAndFlush(new MerchantMembership(
            UUID.randomUUID(), merchant, user, role, now));
        return new Scope(merchant, store, identity);
    }

    @Test void realTenantScopedExternalFailuresNeverFallbackOrChangeAnySourceRecord() {
        var owner = scope(MerchantRole.OWNER);
        var proposal = proposals.propose(owner.identity(), owner.merchant(), owner.store(),
            Capability.PRICE_QUOTE, SourceType.EXTERNAL, "erp_x", 1,
            Instant.parse("2027-01-01T00:00:00Z"),
            Instant.parse("2027-06-01T00:00:00Z"));
        var timeout = assessments.inspect(owner.identity(), owner.merchant(), owner.store(),
            proposal.id(), Observation.TIMEOUT);
        assertEquals(SafeState.UNKNOWN, timeout.state());
        assertEquals(Fallback.NONE, timeout.fallback());
        assertEquals(AuthorityVerdict.NOT_APPROVED_NOT_ACTIVATABLE, timeout.verdict());
        assertFalse(timeout.quoteAllowed());
        assertFalse(timeout.paymentAllowed());

        var auth = assessments.inspect(owner.identity(), owner.merchant(), owner.store(),
            proposal.id(), Observation.AUTH_REJECTED);
        assertEquals(SafeState.SOURCE_UNAVAILABLE, auth.state());
        assertEquals(NextAction.REVIEW_CONFIGURATION, auth.nextAction());
        var malformed = assessments.inspect(owner.identity(), owner.merchant(), owner.store(),
            proposal.id(), Observation.MALFORMED_RESPONSE);
        assertEquals(SafeState.HOLD, malformed.state());

        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_source_policy_proposals
            WHERE merchant_id=? AND store_id=? AND status='PROPOSED_UNVERIFIED'
            """, Integer.class, owner.merchant(), owner.store()));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_source_policy_review_claims
            WHERE merchant_id=? AND store_id=?
            """, Integer.class, owner.merchant(), owner.store()));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id=? AND store_id=? AND action='SOURCE_POLICY_PROPOSED'
            """, Integer.class, owner.merchant(), owner.store()));
    }

    @Test void otherStoreAndMerchantCannotReadCandidateOutageAssessment() {
        var owner = scope(MerchantRole.OWNER);
        var proposal = proposals.propose(owner.identity(), owner.merchant(), owner.store(),
            Capability.INVENTORY, SourceType.EXTERNAL, "erp_x", 1,
            Instant.parse("2027-01-01T00:00:00Z"),
            Instant.parse("2027-06-01T00:00:00Z"));
        UUID siblingStore = UUID.randomUUID();
        stores.saveAndFlush(new Store(siblingStore, owner.merchant(),
            "OUTAGE-SIB", "Sibling", Instant.now()));
        assertThrows(NoSuchElementException.class, () ->
            assessments.inspect(owner.identity(), owner.merchant(), siblingStore,
                proposal.id(), Observation.TRANSPORT_UNKNOWN));
        var foreign = scope(MerchantRole.OWNER);
        assertThrows(NoSuchElementException.class, () ->
            assessments.inspect(foreign.identity(), foreign.merchant(), foreign.store(),
                proposal.id(), Observation.TRANSPORT_UNKNOWN));
        var hold = assessments.inspect(owner.identity(), owner.merchant(), owner.store(),
            proposal.id(), Observation.TRANSPORT_UNKNOWN);
        assertEquals(SafeState.HOLD, hold.state());
        assertEquals(NextAction.MANUAL_RECONCILIATION, hold.nextAction());
        assertFalse(hold.automaticCommandRetryAllowed());
    }

    @Test void unauthorizedManagerAndCashierCannotReadOutageDiagnostics() {
        var manager = scope(MerchantRole.MANAGER);
        assertThrows(AccessDeniedException.class, () ->
            assessments.inspect(manager.identity(), manager.merchant(), manager.store(),
                UUID.randomUUID(), Observation.TIMEOUT));
        var cashier = scope(MerchantRole.CASHIER);
        assertThrows(AccessDeniedException.class, () ->
            assessments.inspect(cashier.identity(), cashier.merchant(), cashier.store(),
                UUID.randomUUID(), Observation.TIMEOUT));
    }
}
