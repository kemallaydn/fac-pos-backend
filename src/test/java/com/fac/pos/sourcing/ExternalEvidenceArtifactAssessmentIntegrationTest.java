package com.fac.pos.sourcing;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission.Kind;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.SourceType;
import com.fac.pos.sourcing.port.ExternalEvidenceArtifactPort;
import com.fac.pos.sourcing.port.ExternalEvidenceArtifactPort.Artifact;
import com.fac.pos.sourcing.port.ExternalEvidenceArtifactPort.ArtifactKey;
import com.fac.pos.sourcing.service.ExternalEvidenceArtifactAssessmentService;
import com.fac.pos.sourcing.service.ExternalEvidenceArtifactAssessmentService.OutcomeKind;
import com.fac.pos.sourcing.service.ExternalEvidenceArtifactAssessmentService.Verdict;
import com.fac.pos.sourcing.service.ExternalProviderEvidenceSubmissionService;
import com.fac.pos.sourcing.service.SourcePolicyProposalService;
import com.fac.pos.store.entity.Store;
import com.fac.pos.store.repository.StoreRepository;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * V51 real database plus test-only in-memory artifact port.
 * No real provider, approved file store, attestor or staging contract is used.
 */
@Testcontainers
@Import(ExternalEvidenceArtifactAssessmentIntegrationTest.FixturePortConfig.class)
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false",
    "fac.pos.sources.policy-proposal-enabled=true",
    "fac.pos.sources.external-evidence-intake-enabled=true",
    "fac.pos.sources.external-artifact-digest-assessment-enabled=true"
})
class ExternalEvidenceArtifactAssessmentIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES =
        new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @TestConfiguration
    static class FixturePortConfig {
        @Bean
        FixtureArtifactPort testOnlyArtifactPort() {
            return new FixtureArtifactPort();
        }
    }

    static final class FixtureArtifactPort implements ExternalEvidenceArtifactPort {
        final ConcurrentHashMap<UUID, byte[]> fixtures = new ConcurrentHashMap<>();

        @Override
        public Optional<Artifact> open(ArtifactKey key) {
            byte[] bytes = fixtures.get(key.submissionId());
            if (bytes == null) return Optional.empty();
            InputStream stream = new ByteArrayInputStream(bytes);
            return Optional.of(new Artifact(key, stream));
        }

        void put(UUID submissionId, byte[] bytes) {
            fixtures.put(submissionId, bytes.clone());
        }
    }

    @Autowired SourcePolicyProposalService proposals;
    @Autowired ExternalProviderEvidenceSubmissionService submissions;
    @Autowired ExternalEvidenceArtifactAssessmentService assessments;
    @Autowired FixtureArtifactPort fixturePort;
    @Autowired MerchantRepository merchants;
    @Autowired StoreRepository stores;
    @Autowired PosUserRepository users;
    @Autowired MerchantMembershipRepository memberships;
    @Autowired JdbcTemplate jdbc;

    private record Actor(UUID id, String identity) {}
    private record Scope(UUID merchant, UUID store, Actor submitter, Actor reviewer) {}

    @BeforeEach
    void resetFixture() {
        fixturePort.fixtures.clear();
    }

    private Actor actor(UUID merchant, MerchantRole role) {
        UUID userId = UUID.randomUUID();
        String identity = "evidence-byte-" + UUID.randomUUID();
        Instant now = Instant.now();
        users.saveAndFlush(new PosUser(userId, identity, role.name(), now));
        memberships.saveAndFlush(new MerchantMembership(
            UUID.randomUUID(), merchant, userId, role, now));
        return new Actor(userId, identity);
    }

    private Scope scope() {
        UUID merchantId = UUID.randomUUID(), storeId = UUID.randomUUID();
        Instant now = Instant.now();
        merchants.saveAndFlush(new Merchant(merchantId,
            "EVBY-" + merchantId.toString().substring(0, 8), "Byte Digest Test", now));
        stores.saveAndFlush(new Store(storeId, merchantId, "EVBY-STORE", "Byte Test Store", now));
        return new Scope(merchantId, storeId,
            actor(merchantId, MerchantRole.OWNER),
            actor(merchantId, MerchantRole.OWNER));
    }

    private String sha(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception impossible) {
            throw new AssertionError(impossible);
        }
    }

    @Test void exactStoreIndependentReviewerMayCheckFixtureBytesButNeverApprove() {
        var s = scope();
        Instant start = Instant.now().minus(Duration.ofDays(2));
        Instant until = Instant.now().plus(Duration.ofDays(5));
        var proposal = proposals.propose(s.submitter().identity(), s.merchant(), s.store(),
            Capability.PRICE_QUOTE, SourceType.EXTERNAL, "erp_x", 1, start, until);
        byte[] bytes = "fixture-only-no-provider-certification".getBytes(StandardCharsets.UTF_8);
        var evidence = submissions.submitUnverified(s.submitter().identity(),
            s.merchant(), s.store(), proposal.id(), 1, "erp_x", Kind.CONTRACT_FIXTURE,
            "v2.1", sha(bytes), "CASE-BYTES-000001", start, until);
        fixturePort.put(evidence.id(), bytes);

        assertThrows(AccessDeniedException.class, () ->
            assessments.inspect(s.submitter().identity(), s.merchant(), s.store(), evidence.id()));

        var result = assessments.inspect(
            s.reviewer().identity(), s.merchant(), s.store(), evidence.id());
        assertEquals(OutcomeKind.CONTENT_HASH_MATCHED_UNATTESTED, result.outcome());
        assertEquals(Verdict.UNVERIFIED_NOT_ADMISSIBLE, result.verdict());
        assertFalse(result.sourceSwitchAllowed());
        assertFalse(result.quoteAllowed());
        assertFalse(result.stockCommitAllowed());
        assertFalse(result.paymentAllowed());
        assertEquals(evidence.id(), result.submissionId());

        // Assessment is read-only; it must not create proof, mutate metadata or audit approval.
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_external_provider_evidence_submissions
            WHERE merchant_id=? AND store_id=? AND status='SUBMITTED_UNVERIFIED'
            """, Integer.class, s.merchant(), s.store()));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id=? AND store_id=?
              AND action IN ('EXTERNAL_EVIDENCE_APPROVED', 'SOURCE_POLICY_ACTIVATED')
            """, Integer.class, s.merchant(), s.store()));
    }

    @Test void mismatchAndMissingArtifactNeverBecomeReady() {
        var s = scope();
        Instant start = Instant.now().minus(Duration.ofDays(1));
        Instant until = Instant.now().plus(Duration.ofDays(1));
        var proposal = proposals.propose(s.submitter().identity(), s.merchant(), s.store(),
            Capability.INVENTORY, SourceType.EXTERNAL, "erp_x", 3, start, until);
        byte[] expected = "expected-content".getBytes(StandardCharsets.UTF_8);
        var evidence = submissions.submitUnverified(s.submitter().identity(),
            s.merchant(), s.store(), proposal.id(), 3, "erp_x", Kind.STOCK_READ_SEMANTICS,
            "v2", sha(expected), "CASE-BYTES-000002", start, until);

        assertEquals(OutcomeKind.ARTIFACT_NOT_AVAILABLE,
            assessments.inspect(s.reviewer().identity(), s.merchant(), s.store(),
                evidence.id()).outcome());
        fixturePort.put(evidence.id(), "different-content".getBytes(StandardCharsets.UTF_8));
        var mismatch = assessments.inspect(s.reviewer().identity(), s.merchant(),
            s.store(), evidence.id());
        assertEquals(OutcomeKind.DIGEST_MISMATCH, mismatch.outcome());
        assertEquals(Verdict.UNVERIFIED_NOT_ADMISSIBLE, mismatch.verdict());
    }

    @Test void crossTenantCrossStoreAndNonOwnerCannotAccessArtifact() {
        var s = scope();
        Instant start = Instant.now().minus(Duration.ofDays(1));
        Instant until = Instant.now().plus(Duration.ofDays(1));
        var proposal = proposals.propose(s.submitter().identity(), s.merchant(), s.store(),
            Capability.UNIT_DEFINITION, SourceType.EXTERNAL, "erp_x", 1, start, until);
        byte[] bytes = "unit-fixture".getBytes(StandardCharsets.UTF_8);
        var evidence = submissions.submitUnverified(s.submitter().identity(),
            s.merchant(), s.store(), proposal.id(), 1, "erp_x", Kind.UNIT_MAPPING,
            "v2", sha(bytes), "CASE-BYTES-000003", start, until);
        fixturePort.put(evidence.id(), bytes);

        UUID siblingStore = UUID.randomUUID();
        stores.saveAndFlush(new Store(siblingStore, s.merchant(),
            "EVBY-SIB", "Sibling", Instant.now()));
        assertThrows(NoSuchElementException.class, () ->
            assessments.inspect(s.reviewer().identity(), s.merchant(),
                siblingStore, evidence.id()));

        var foreign = scope();
        assertThrows(NoSuchElementException.class, () ->
            assessments.inspect(foreign.reviewer().identity(),
                foreign.merchant(), foreign.store(), evidence.id()));

        var manager = actor(s.merchant(), MerchantRole.MANAGER);
        assertThrows(AccessDeniedException.class, () ->
            assessments.inspect(manager.identity(), s.merchant(), s.store(), evidence.id()));
        var cashier = actor(s.merchant(), MerchantRole.CASHIER);
        assertThrows(AccessDeniedException.class, () ->
            assessments.inspect(cashier.identity(), s.merchant(), s.store(), evidence.id()));
    }
}
