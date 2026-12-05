package com.fac.pos.sourcing;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission.Kind;
import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission.Status;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.SourceType;
import com.fac.pos.sourcing.service.ExternalProviderEvidenceSubmissionService;
import com.fac.pos.sourcing.service.ExternalProviderEvidenceSubmissionService.Verdict;
import com.fac.pos.sourcing.service.SourcePolicyProposalService;
import com.fac.pos.store.entity.Store;
import com.fac.pos.store.repository.StoreRepository;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** V51 tenant/candidate/provider-bound metadata. A hash is never attestation. */
@Testcontainers
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false",
    "fac.pos.sources.policy-proposal-enabled=true",
    "fac.pos.sources.external-evidence-intake-enabled=true"
})
class ExternalProviderEvidenceSubmissionIntegrationTest {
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
    @Autowired ExternalProviderEvidenceSubmissionService evidence;
    @Autowired MerchantRepository merchants;
    @Autowired StoreRepository stores;
    @Autowired PosUserRepository users;
    @Autowired MerchantMembershipRepository memberships;
    @Autowired JdbcTemplate jdbc;

    private static final String HASH = "b".repeat(64);
    private static final String CASE = "CASE-EXT-0000001";

    private record Scope(UUID merchant, UUID store, String identity, UUID actor) {}

    private Scope scope(MerchantRole role) {
        UUID merchant = UUID.randomUUID(), store = UUID.randomUUID(), user = UUID.randomUUID();
        String identity = "ext-evidence-" + UUID.randomUUID();
        Instant now = Instant.now();
        merchants.saveAndFlush(new Merchant(merchant,
            "EVID-" + merchant.toString().substring(0, 8), "Evidence Test", now));
        stores.saveAndFlush(new Store(store, merchant, "EVID-STORE", "Evidence Store", now));
        users.saveAndFlush(new PosUser(user, identity, role.name(), now));
        memberships.saveAndFlush(new MerchantMembership(
            UUID.randomUUID(), merchant, user, role, now));
        return new Scope(merchant, store, identity, user);
    }

    private Instant observed() { return Instant.now().minus(Duration.ofDays(2)); }
    private Instant expires() { return Instant.now().plus(Duration.ofDays(3)); }

    @Test void externalOwnerCanAppendDigestButNoCertificationOrActivePolicy() {
        var owner = scope(MerchantRole.OWNER);
        var candidate = proposals.propose(owner.identity(), owner.merchant(), owner.store(),
            Capability.PRICE_QUOTE, SourceType.EXTERNAL, "erp_x", 1,
            observed(), expires());
        var receipt = evidence.submitUnverified(owner.identity(), owner.merchant(),
            owner.store(), candidate.id(), 1, "erp_x", Kind.CONTRACT_FIXTURE,
            "v2.1", HASH, CASE, observed(), expires());
        assertEquals(Status.SUBMITTED_UNVERIFIED, receipt.status());
        assertEquals(Verdict.UNVERIFIED_NOT_ADMISSIBLE, receipt.verdict());
        assertEquals(candidate.id(), receipt.proposalId());
        assertEquals(receipt, evidence.read(owner.identity(), owner.merchant(),
            owner.store(), receipt.id()));
        var history = evidence.list(owner.identity(), owner.merchant(),
            owner.store(), candidate.id(), 0, 20);
        assertEquals(1, history.submissions().size());
        assertEquals(receipt.id(), history.submissions().getFirst().id());

        // Same digest/type is not a second independent piece of evidence.
        assertThrows(DataIntegrityViolationException.class, () ->
            evidence.submitUnverified(owner.identity(), owner.merchant(),
                owner.store(), candidate.id(), 1, "erp_x", Kind.CONTRACT_FIXTURE,
                "v2.1", HASH, CASE, observed(), expires()));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_external_provider_evidence_submissions
            WHERE merchant_id=? AND store_id=? AND proposal_id=?
              AND status='SUBMITTED_UNVERIFIED'
            """, Integer.class, owner.merchant(), owner.store(), candidate.id()));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id=? AND store_id=? AND action='EXTERNAL_EVIDENCE_METADATA_SUBMITTED'
            """, Integer.class, owner.merchant(), owner.store()));
    }

    @Test void foreignStoreMerchantInternalCandidateAndWrongProviderFailClosed() {
        var owner = scope(MerchantRole.OWNER);
        var candidate = proposals.propose(owner.identity(), owner.merchant(), owner.store(),
            Capability.INVENTORY, SourceType.EXTERNAL, "erp_x", 4,
            observed(), expires());
        assertThrows(IllegalStateException.class, () ->
            evidence.submitUnverified(owner.identity(), owner.merchant(),
                owner.store(), candidate.id(), 4, "erp_y", Kind.STOCK_READ_SEMANTICS,
                "v2", HASH, CASE, observed(), expires()));
        UUID sibling = UUID.randomUUID();
        stores.saveAndFlush(new Store(sibling, owner.merchant(),
            "EVID-SIB", "Sibling Store", Instant.now()));
        assertThrows(NoSuchElementException.class, () ->
            evidence.submitUnverified(owner.identity(), owner.merchant(),
                sibling, candidate.id(), 4, "erp_x", Kind.STOCK_READ_SEMANTICS,
                "v2", HASH, CASE, observed(), expires()));
        var foreign = scope(MerchantRole.OWNER);
        assertThrows(NoSuchElementException.class, () ->
            evidence.submitUnverified(foreign.identity(), foreign.merchant(),
                foreign.store(), candidate.id(), 4, "erp_x",
                Kind.STOCK_READ_SEMANTICS, "v2", HASH, CASE, observed(), expires()));

        var internal = proposals.propose(owner.identity(), owner.merchant(), owner.store(),
            Capability.INVENTORY, SourceType.INTERNAL, null, 5,
            observed(), expires());
        assertThrows(IllegalStateException.class, () ->
            evidence.submitUnverified(owner.identity(), owner.merchant(),
                owner.store(), internal.id(), 5, "erp_x", Kind.STOCK_READ_SEMANTICS,
                "v2", HASH, CASE, observed(), expires()));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_external_provider_evidence_submissions
            WHERE merchant_id=?
            """, Integer.class, owner.merchant()));
    }

    @Test void databaseRejectsDirectSqlForgeryAndImmutability() {
        var owner = scope(MerchantRole.OWNER);
        var foreign = scope(MerchantRole.OWNER);
        var external = proposals.propose(owner.identity(), owner.merchant(), owner.store(),
            Capability.INVENTORY, SourceType.EXTERNAL, "erp_x", 2,
            observed(), expires());
        var internal = proposals.propose(owner.identity(), owner.merchant(), owner.store(),
            Capability.INVENTORY, SourceType.INTERNAL, null, 3,
            observed(), expires());
        var valid = evidence.submitUnverified(owner.identity(), owner.merchant(),
            owner.store(), external.id(), 2, "erp_x", Kind.STOCK_COMMIT_IDEMPOTENCY,
            "v2", HASH, CASE, observed(), expires());

        String insert = """
            INSERT INTO pos_external_provider_evidence_submissions
            (id, merchant_id, store_id, capability, proposal_id, proposal_version,
             provider_key, evidence_kind, contract_version, artifact_sha256,
             review_case_ref, observed_at, expires_at, submitted_by, status, created_at)
            VALUES (?, ?, ?, 'INVENTORY', ?, ?, ?, 'AUTH_SCOPE_MATRIX', 'v2',
                    ?, ?, ?, ?, ?, 'SUBMITTED_UNVERIFIED', now())
            """;
        Timestamp fromSql = Timestamp.from(observed());
        Timestamp untilSql = Timestamp.from(expires());
        assertThrows(DataAccessException.class, () ->
            jdbc.update(insert, UUID.randomUUID(), owner.merchant(), owner.store(),
                external.id(), 2L, "erp_y", "c".repeat(64), CASE,
                fromSql, untilSql, owner.actor()));
        assertThrows(DataAccessException.class, () ->
            jdbc.update(insert, UUID.randomUUID(), owner.merchant(), owner.store(),
                internal.id(), 3L, "erp_x", "c".repeat(64), CASE,
                fromSql, untilSql, owner.actor()));
        assertThrows(DataAccessException.class, () ->
            jdbc.update(insert, UUID.randomUUID(), foreign.merchant(), foreign.store(),
                external.id(), 2L, "erp_x", "c".repeat(64), CASE,
                fromSql, untilSql, foreign.actor()));
        assertThrows(DataAccessException.class, () ->
            jdbc.update(insert, UUID.randomUUID(), owner.merchant(), owner.store(),
                external.id(), 7L, "erp_x", "c".repeat(64), CASE,
                fromSql, untilSql, owner.actor()));
        assertThrows(DataAccessException.class, () ->
            jdbc.update("UPDATE pos_external_provider_evidence_submissions SET contract_version=? WHERE id=?",
                "v99", valid.id()));
        assertThrows(DataAccessException.class, () ->
            jdbc.update("DELETE FROM pos_external_provider_evidence_submissions WHERE id=?",
                valid.id()));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_external_provider_evidence_submissions WHERE merchant_id=?
            """, Integer.class, owner.merchant()));
    }

    @Test void nonOwnersCannotInspectOrSubmitEvidence() {
        var manager = scope(MerchantRole.MANAGER);
        assertThrows(AccessDeniedException.class, () ->
            evidence.submitUnverified(manager.identity(), manager.merchant(),
                manager.store(), UUID.randomUUID(), 1, "erp_x",
                Kind.CONTRACT_FIXTURE, "v1", HASH, CASE, observed(), expires()));
        assertThrows(AccessDeniedException.class, () ->
            evidence.list(manager.identity(), manager.merchant(),
                manager.store(), UUID.randomUUID(), 0, 20));
        var cashier = scope(MerchantRole.CASHIER);
        assertThrows(AccessDeniedException.class, () ->
            evidence.submitUnverified(cashier.identity(), cashier.merchant(),
                cashier.store(), UUID.randomUUID(), 1, "erp_x",
                Kind.CONTRACT_FIXTURE, "v1", HASH, CASE, observed(), expires()));
    }
}
