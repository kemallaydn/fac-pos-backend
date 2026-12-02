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
import com.fac.pos.pricing.service.InternalEvidenceVaultService;
import com.fac.pos.pricing.service.InternalPriceDraftService;
import com.fac.pos.pricing.service.InternalPricePolicyEvidenceService;
import com.fac.pos.pricing.service.InternalPriceReviewProposalService;
import com.fac.pos.pricing.service.InternalPriceReviewProposalService.ReviewTerms;
import com.fac.pos.pricing.service.InternalPriceReviewReadinessService;
import com.fac.pos.store.entity.Store;
import com.fac.pos.store.repository.StoreRepository;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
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

/** Real V41 PostgreSQL16 encrypted bytes, still no issuer or price authority. */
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
    "fac.pos.pricing.internal-review-readiness-enabled=true",
    "fac.pos.pricing.internal-evidence-vault-enabled=true",
    "fac.pos.pricing.internal-evidence-vault-key-v1=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
})
class InternalEvidenceVaultIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES=new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url",POSTGRES::getJdbcUrl);
        properties.add("spring.datasource.username",POSTGRES::getUsername);
        properties.add("spring.datasource.password",POSTGRES::getPassword);
    }

    @Autowired InternalCatalogMasterService catalog;
    @Autowired InternalPriceDraftService drafts;
    @Autowired InternalPriceReviewProposalService proposals;
    @Autowired InternalPricePolicyEvidenceService evidence;
    @Autowired InternalEvidenceVaultService vault;
    @Autowired InternalPriceReviewReadinessService readiness;
    @Autowired MerchantRepository merchants;
    @Autowired StoreRepository stores;
    @Autowired PosUserRepository users;
    @Autowired MerchantMembershipRepository memberships;
    @Autowired JdbcTemplate jdbc;

    private static final byte[] BYTES="pricing evidence without provenance"
        .getBytes(StandardCharsets.UTF_8);

    private record Actor(UUID userId,String identity) {}
    private record Scope(UUID merchant,UUID store,Actor manager,Actor owner) {}
    private record Claim(UUID id,UUID proposalId,InternalPriceDraftService.DraftReceipt draft) {}

    private Actor actor(UUID merchant,MerchantRole role) {
        UUID user=UUID.randomUUID();
        String identity="vault-"+UUID.randomUUID();
        Instant now=Instant.now();
        users.saveAndFlush(new PosUser(user,identity,role.name(),now));
        memberships.saveAndFlush(new MerchantMembership(
            UUID.randomUUID(),merchant,user,role,now));
        return new Actor(user,identity);
    }

    private Scope scope() {
        Instant now=Instant.now();
        UUID merchant=UUID.randomUUID(),store=UUID.randomUUID();
        merchants.saveAndFlush(new Merchant(merchant,
            "VA-"+merchant.toString().substring(0,8),"Encrypted Evidence Merchant",now));
        stores.saveAndFlush(new Store(store,merchant,"S-1","Evidence Store",now));
        return new Scope(merchant,store,actor(merchant,MerchantRole.MANAGER),
            actor(merchant,MerchantRole.OWNER));
    }

    private Claim claim(Scope scope) {
        String sku="VA-"+UUID.randomUUID().toString().substring(0,8);
        UUID product=catalog.register(scope.manager().identity(),scope.merchant(),
            scope.store(),sku,"Sample product","BAR-"+sku).id();
        var draft=drafts.createDraft(scope.manager().identity(),scope.merchant(),
            scope.store(),product,"TRY",2,9_007_199_254_740_993L);
        var review=proposals.propose(scope.manager().identity(),scope.merchant(),
            scope.store(),draft.id(),draft.version(),new ReviewTerms(
                "EA",TaxTreatment.INCLUDED,TaxRounding.HALF_UP,2000,
                Instant.parse("2027-01-01T00:00:00Z"),
                Instant.parse("2027-02-01T00:00:00Z")));
        var claim=evidence.submitClaim(scope.manager().identity(),scope.merchant(),
            scope.store(),review.id(),Category.TAX,BoundedEvidenceDigest.sha256(BYTES));
        return new Claim(claim.id(),review.id(),draft);
    }

    @Test
    void encryptedDatabaseBytesCanOnlyYieldOwnerIntegrityFindingAndBlockedPrice() {
        var s=scope();var c=claim(s);
        var stored=vault.storeClaim(s.manager().identity(),s.merchant(),s.store(),c.id(),BYTES);
        assertEquals("STORED_UNVERIFIED",stored.status());
        byte[] ciphertext=jdbc.queryForObject("""
            SELECT sealed_content FROM pos_internal_price_policy_evidence_vault
            WHERE claim_id=?
            """,byte[].class,c.id());
        assertNotNull(ciphertext);
        assertEquals(BYTES.length+16,ciphertext.length);
        assertFalse(Arrays.equals(BYTES,ciphertext));
        assertEquals("STORED_UNVERIFIED",jdbc.queryForObject("""
            SELECT status FROM pos_internal_price_policy_evidence_vault WHERE claim_id=?
            """,String.class,c.id()));
        assertEquals(12,jdbc.queryForObject("""
            SELECT octet_length(nonce) FROM pos_internal_price_policy_evidence_vault WHERE claim_id=?
            """,Integer.class,c.id()));
        assertEquals(1,jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events
            WHERE merchant_id=? AND store_id=? AND subject_id=?
              AND action='INTERNAL_PRICE_EVIDENCE_ENCRYPTED'
            """,Integer.class,s.merchant(),s.store(),c.id()));
        var result=vault.verifyStoredClaim(
            s.owner().identity(),s.merchant(),s.store(),c.id());
        assertEquals(Outcome.MATCHED_UNVERIFIED,result.outcome());
        assertEquals(Status.INTEGRITY_ONLY,result.status());
        var status=readiness.assess(s.owner().identity(),s.merchant(),
            s.store(),c.proposalId());
        assertEquals(InternalPriceReviewReadinessService.Status.BLOCKED,status.status());
        assertEquals(5L,status.blockers().stream()
            .filter(v->v.name().endsWith("_UNVERIFIED")).count());
    }

    @Test
    void otherManagerOwnerAndForeignMerchantCannotOverwriteClaim() {
        var s=scope();var c=claim(s);var foreign=scope();
        assertThrows(AccessDeniedException.class,()->vault.storeClaim(
            s.owner().identity(),s.merchant(),s.store(),c.id(),BYTES));
        assertThrows(AccessDeniedException.class,()->vault.storeClaim(
            foreign.manager().identity(),s.merchant(),s.store(),c.id(),BYTES));
        assertThrows(java.util.NoSuchElementException.class,()->vault.storeClaim(
            foreign.manager().identity(),foreign.merchant(),foreign.store(),c.id(),BYTES));
        var sealed=vault.storeClaim(s.manager().identity(),s.merchant(),s.store(),c.id(),BYTES);
        assertEquals("STORED_UNVERIFIED",sealed.status());
        assertThrows(DataIntegrityViolationException.class,()->vault.storeClaim(
            s.manager().identity(),s.merchant(),s.store(),c.id(),BYTES));
        assertThrows(AccessDeniedException.class,()->vault.verifyStoredClaim(
            s.manager().identity(),s.merchant(),s.store(),c.id()));
        assertEquals(1,jdbc.queryForObject(
            "SELECT count(*) FROM pos_internal_price_policy_evidence_vault WHERE claim_id=?",
            Integer.class,c.id()));
    }

    @Test
    void tamperedCiphertextIsRejectedBeforeAnyIntegrityFinding() {
        var s=scope();var c=claim(s);
        vault.storeClaim(s.manager().identity(),s.merchant(),s.store(),c.id(),BYTES);
        jdbc.update("""
            UPDATE pos_internal_price_policy_evidence_vault
            SET sealed_content=set_byte(sealed_content,0,
                (get_byte(sealed_content,0) # 1))
            WHERE claim_id=?
            """,c.id());
        assertThrows(IllegalStateException.class,()->vault.verifyStoredClaim(
            s.owner().identity(),s.merchant(),s.store(),c.id()));
        assertEquals(0,jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_price_policy_integrity_findings WHERE claim_id=?
            """,Integer.class,c.id()));
    }

    @Test
    void staleDraftRejectsStoreOrVerifyAndNoPriceIsEverPublished() {
        var s=scope();var c=claim(s);
        vault.storeClaim(s.manager().identity(),s.merchant(),s.store(),c.id(),BYTES);
        drafts.reviseDraft(s.manager().identity(),s.merchant(),
            s.store(),c.draft().id(),c.draft().version(),200L);
        assertThrows(OptimisticLockingFailureException.class,()->vault.verifyStoredClaim(
            s.owner().identity(),s.merchant(),s.store(),c.id()));
        assertThrows(OptimisticLockingFailureException.class,()->vault.storeClaim(
            s.manager().identity(),s.merchant(),s.store(),c.id(),BYTES));
        assertEquals(0,jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_price_policy_integrity_findings WHERE claim_id=?
            """,Integer.class,c.id()));
    }

    @Test
    void v41ConstraintsRejectCrossTenantAndApprovalStates() {
        var s=scope();var c=claim(s);var foreign=scope();
        String sql="""
            INSERT INTO pos_internal_price_policy_evidence_vault
            (claim_id,merchant_id,store_id,claim_version,claim_fingerprint,
             submitted_by,sealed_by,key_version,nonce,sealed_content,status,created_at)
            VALUES (?,?,?,?,?,?,?,1,?,?,'STORED_UNVERIFIED',now())
            """;
        byte[] nonce=new byte[12],ciphertext=new byte[17];
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update(sql,
            c.id(),foreign.merchant(),foreign.store(),0L,BoundedEvidenceDigest.sha256(BYTES),
            s.manager().userId(),s.manager().userId(),nonce,ciphertext));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("""
            INSERT INTO pos_internal_price_policy_evidence_vault
            (claim_id,merchant_id,store_id,claim_version,claim_fingerprint,
             submitted_by,sealed_by,key_version,nonce,sealed_content,status,created_at)
            VALUES (?,?,?,?,?,?,?,1,?,?,'APPROVED',now())
            """,c.id(),s.merchant(),s.store(),0L,BoundedEvidenceDigest.sha256(BYTES),
            s.manager().userId(),s.manager().userId(),nonce,ciphertext));
        assertEquals(0,jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_price_policy_evidence_vault WHERE claim_id=?
            """,Integer.class,c.id()));
    }

    @Test
    void forcedAuditFailureRollsBackEncryptedInsert() {
        var s=scope();var c=claim(s);
        jdbc.execute("""
            ALTER TABLE pos_audit_events
            ADD CONSTRAINT ck_evidence_vault_audit_fail
            CHECK (action <> 'INTERNAL_PRICE_EVIDENCE_ENCRYPTED'
                   OR store_id <> '%s'::uuid)
            """.formatted(s.store()));
        try {
            assertThrows(RuntimeException.class,()->vault.storeClaim(
                s.manager().identity(),s.merchant(),s.store(),c.id(),BYTES));
        } finally {
            jdbc.execute("""
                ALTER TABLE pos_audit_events DROP CONSTRAINT ck_evidence_vault_audit_fail
                """);
        }
        assertEquals(0,jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_price_policy_evidence_vault WHERE claim_id=?
            """,Integer.class,c.id()));
    }

    @Test
    void v42VaultCannotForgeClaimVersionDigestOrAuthorEvenWithValidEnvelopeShape() {
        var s=scope();var c=claim(s);
        var original=BoundedEvidenceDigest.sha256(BYTES);
        String fake=original.equals("0".repeat(64))
            ? "1".repeat(64) : "0".repeat(64);
        String insert="""
            INSERT INTO pos_internal_price_policy_evidence_vault
            (claim_id,merchant_id,store_id,claim_version,claim_fingerprint,
             submitted_by,sealed_by,key_version,nonce,sealed_content,status,created_at)
            VALUES (?,?,?,?,?,?,?,1,?,?,'STORED_UNVERIFIED',now())
            """;
        var nonce=new byte[12];
        var sealed=new byte[17];
        var version=c.draft().version();

        // Every V41 CHECK and old scoped UUID FK passes. V42 must reject
        // forged duplication of the V39 draft version, fingerprint, actor.
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update(insert,
            c.id(),s.merchant(),s.store(),version+1,original,
            s.manager().userId(),s.manager().userId(),nonce,sealed));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update(insert,
            c.id(),s.merchant(),s.store(),version,fake,
            s.manager().userId(),s.manager().userId(),nonce,sealed));
        var fakeUser=UUID.randomUUID();
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update(insert,
            c.id(),s.merchant(),s.store(),version,original,
            fakeUser,fakeUser,nonce,sealed));
        assertEquals(0,jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_price_policy_evidence_vault WHERE claim_id=?
            """,Integer.class,c.id()));

        // The legitimate encrypted submission remains valid under V42.
        assertEquals("STORED_UNVERIFIED",
            vault.storeClaim(s.manager().identity(),s.merchant(),s.store(),
                c.id(),BYTES).status());
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("""
            UPDATE pos_internal_price_policy_evidence_vault
            SET claim_version=claim_version+1 WHERE claim_id=?
            """,c.id()));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("""
            UPDATE pos_internal_price_policy_evidence_vault
            SET claim_fingerprint=? WHERE claim_id=?
            """,fake,c.id()));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("""
            UPDATE pos_internal_price_policy_evidence_vault
            SET submitted_by=?, sealed_by=? WHERE claim_id=?
            """,fakeUser,fakeUser,c.id()));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("""
            UPDATE pos_internal_price_policy_evidence_submissions
            SET draft_version=draft_version+1 WHERE id=?
            """,c.id()));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("""
            UPDATE pos_internal_price_policy_evidence_submissions
            SET submitted_by=? WHERE id=?
            """,fakeUser,c.id()));
        assertEquals(1,jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_price_policy_evidence_vault WHERE claim_id=?
              AND status='STORED_UNVERIFIED'
            """,Integer.class,c.id()));
        var diagnosis=readiness.assess(s.owner().identity(),s.merchant(),
            s.store(),c.proposalId());
        assertEquals(InternalPriceReviewReadinessService.Status.BLOCKED,diagnosis.status());
    }
}
