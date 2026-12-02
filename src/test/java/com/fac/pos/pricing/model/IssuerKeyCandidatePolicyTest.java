package com.fac.pos.pricing.model;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.pricing.entity.InternalPricePolicyEvidenceSubmission.Category;
import com.fac.pos.pricing.model.IssuerKeyCandidatePolicy.Candidate;
import com.fac.pos.pricing.model.IssuerKeyCandidatePolicy.Decision;
import com.fac.pos.pricing.model.IssuerKeyCandidatePolicy.StoredClaim;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class IssuerKeyCandidatePolicyTest {
    private static final Instant NOW = Instant.parse("2026-12-02T14:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String DIGEST = BoundedEvidenceDigest.sha256(
        "example price document".getBytes(StandardCharsets.UTF_8));

    private static KeyPair pair() throws Exception {
        return KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
    }

    private static SignedEvidenceEnvelope envelope() {
        return new SignedEvidenceEnvelope(UUID.randomUUID(), UUID.randomUUID(),
            UUID.randomUUID(), 7L, Category.TAX, DIGEST, "issuer-2026-01",
            NOW.minusSeconds(300), NOW.plusSeconds(300));
    }

    private static StoredClaim stored(SignedEvidenceEnvelope envelope) {
        return new StoredClaim(envelope.merchantId(), envelope.storeId(),
            envelope.claimId(), envelope.draftVersion(), envelope.category(),
            envelope.sha256Fingerprint());
    }

    private static Candidate candidate(KeyPair pair, SignedEvidenceEnvelope envelope) {
        return new Candidate(envelope.issuerKeyId(), pair.getPublic(),
            envelope.merchantId(), Set.of(Category.TAX, Category.UNIT),
            NOW.minusSeconds(3600), NOW.plusSeconds(3600), null);
    }

    private static byte[] signature(KeyPair pair, SignedEvidenceEnvelope envelope)
            throws Exception {
        var s = Signature.getInstance("Ed25519");
        s.initSign(pair.getPrivate());
        s.update(envelope.canonicalBytes());
        return s.sign();
    }

    @Test
    void installedCandidatePlusMatchingStoredClaimStillOnlyProvesUnverifiedSignature()
            throws Exception {
        var e = envelope();
        var k = pair();
        var ring = new IssuerKeyCandidatePolicy(CLOCK, List.of(candidate(k, e)));
        assertEquals(Decision.SIGNATURE_VALID_POLICY_UNVERIFIED,
            ring.evaluate(stored(e), e, signature(k, e)));
    }

    @Test
    void emptyOrUnknownKeyAndAttackersSwappedKeyNeverBecomeIssuerTrust() throws Exception {
        var e = envelope();
        var legitimate = pair();
        var forged = pair();
        assertEquals(Decision.KEY_NOT_PROVISIONED,
            new IssuerKeyCandidatePolicy(CLOCK, List.of())
                .evaluate(stored(e), e, signature(forged, e)));
        var ring = new IssuerKeyCandidatePolicy(CLOCK, List.of(candidate(legitimate, e)));
        assertEquals(Decision.INVALID_SIGNATURE,
            ring.evaluate(stored(e), e, signature(forged, e)));
        assertEquals(Decision.INVALID_SIGNATURE,
            ring.evaluate(stored(e), e, null));
        assertEquals(Decision.INVALID_SIGNATURE,
            ring.evaluate(stored(e), e, new byte[2]));
    }

    @Test
    void storedDatabaseScopeIsMandatoryEvenForValidSignature() throws Exception {
        var e = envelope();
        var k = pair();
        var ring = new IssuerKeyCandidatePolicy(CLOCK, List.of(candidate(k, e)));
        byte[] sig = signature(k, e);
        var db = stored(e);
        var mismatches = List.of(
            new StoredClaim(UUID.randomUUID(), db.storeId(), db.claimId(),
                db.draftVersion(), db.category(), db.sha256Fingerprint()),
            new StoredClaim(db.merchantId(), UUID.randomUUID(), db.claimId(),
                db.draftVersion(), db.category(), db.sha256Fingerprint()),
            new StoredClaim(db.merchantId(), db.storeId(), UUID.randomUUID(),
                db.draftVersion(), db.category(), db.sha256Fingerprint()),
            new StoredClaim(db.merchantId(), db.storeId(), db.claimId(),
                db.draftVersion() + 1, db.category(), db.sha256Fingerprint()),
            new StoredClaim(db.merchantId(), db.storeId(), db.claimId(),
                db.draftVersion(), Category.UNIT, db.sha256Fingerprint()),
            new StoredClaim(db.merchantId(), db.storeId(), db.claimId(),
                db.draftVersion(), db.category(), "f".repeat(64))
        );
        for (var mismatch : mismatches) {
            assertEquals(Decision.CLAIM_SNAPSHOT_MISMATCH,
                ring.evaluate(mismatch, e, sig));
        }
    }

    @Test
    void tenantAndCategoryNotGrantedEvenWhenCryptographicallyValid() throws Exception {
        var e = envelope();
        var k = pair();
        byte[] sig = signature(k, e);
        var otherTenant = new Candidate(e.issuerKeyId(), k.getPublic(), UUID.randomUUID(),
            Set.of(Category.TAX), NOW.minusSeconds(3600), NOW.plusSeconds(3600), null);
        assertEquals(Decision.KEY_SCOPE_DENIED,
            new IssuerKeyCandidatePolicy(CLOCK, List.of(otherTenant))
                .evaluate(stored(e), e, sig));
        var wrongCategory = new Candidate(e.issuerKeyId(), k.getPublic(), e.merchantId(),
            Set.of(Category.VALIDITY), NOW.minusSeconds(3600), NOW.plusSeconds(3600), null);
        assertEquals(Decision.KEY_SCOPE_DENIED,
            new IssuerKeyCandidatePolicy(CLOCK, List.of(wrongCategory))
                .evaluate(stored(e), e, sig));
    }

    @Test
    void revokedOrExpiredOrBackdatedKeysCannotVerifyClaims() throws Exception {
        var e = envelope();
        var k = pair();
        var sig = signature(k, e);
        var revoked = new Candidate(e.issuerKeyId(), k.getPublic(), e.merchantId(),
            Set.of(Category.TAX), NOW.minusSeconds(3600), NOW.plusSeconds(3600),
            NOW.minusSeconds(1));
        assertEquals(Decision.KEY_REVOKED,
            new IssuerKeyCandidatePolicy(CLOCK, List.of(revoked))
                .evaluate(stored(e), e, sig));
        var expired = new Candidate(e.issuerKeyId(), k.getPublic(), e.merchantId(),
            Set.of(Category.TAX), NOW.minusSeconds(3600), NOW.minusSeconds(1), null);
        assertEquals(Decision.KEY_WINDOW_DENIED,
            new IssuerKeyCandidatePolicy(CLOCK, List.of(expired))
                .evaluate(stored(e), e, sig));
        var futureStart = new Candidate(e.issuerKeyId(), k.getPublic(), e.merchantId(),
            Set.of(Category.TAX), NOW.minusSeconds(120), NOW.plusSeconds(3600), null);
        assertEquals(Decision.KEY_WINDOW_DENIED,
            new IssuerKeyCandidatePolicy(CLOCK, List.of(futureStart))
                .evaluate(stored(e), e, sig));
    }

    @Test
    void duplicateIdsUnapprovedAlgorithmsAndMutableGrantsFailClosed() throws Exception {
        var e = envelope();
        var k = pair();
        Candidate candidate = candidate(k, e);
        assertThrows(IllegalArgumentException.class,
            () -> new IssuerKeyCandidatePolicy(CLOCK, List.of(candidate, candidate)));
        var rsa = KeyPairGenerator.getInstance("RSA");
        rsa.initialize(2048);
        var rsaKey = rsa.generateKeyPair().getPublic();
        assertThrows(IllegalArgumentException.class,
            () -> new Candidate("issuer-1", rsaKey, e.merchantId(),
                Set.of(Category.TAX), NOW.minusSeconds(500),
                NOW.plusSeconds(500), null));
        assertThrows(IllegalArgumentException.class,
            () -> new Candidate("issuer-1", k.getPublic(), e.merchantId(),
                Set.of(), NOW.minusSeconds(500), NOW.plusSeconds(500), null));
        var mutable = new HashSet<Category>(Set.of(Category.TAX));
        var pinned = new Candidate("issuer-1", k.getPublic(), e.merchantId(),
            mutable, NOW.minusSeconds(3600), NOW.plusSeconds(3600), null);
        mutable.clear();
        assertEquals(Set.of(Category.TAX), pinned.categories());
        assertThrows(UnsupportedOperationException.class,
            () -> pinned.categories().add(Category.UNIT));
        var source = new ArrayList<Candidate>();
        source.add(candidate);
        var ring = new IssuerKeyCandidatePolicy(CLOCK, source);
        source.clear();
        assertEquals(Decision.SIGNATURE_VALID_POLICY_UNVERIFIED,
            ring.evaluate(stored(e), e, signature(k, e)));
    }

    @Test
    void revokedFromExactInstantAndSignatureWindowEnforced() throws Exception {
        var e = envelope();
        var k = pair();
        var revokedAtNow = new Candidate(e.issuerKeyId(), k.getPublic(), e.merchantId(),
            Set.of(Category.TAX), NOW.minusSeconds(3600), NOW.plusSeconds(3600), NOW);
        assertEquals(Decision.KEY_REVOKED,
            new IssuerKeyCandidatePolicy(CLOCK, List.of(revokedAtNow))
                .evaluate(stored(e), e, signature(k, e)));
        var narrow = new Candidate(e.issuerKeyId(), k.getPublic(), e.merchantId(),
            Set.of(Category.TAX), NOW.minusSeconds(200), NOW.plusSeconds(500), null);
        assertEquals(Decision.KEY_WINDOW_DENIED,
            new IssuerKeyCandidatePolicy(CLOCK, List.of(narrow))
                .evaluate(stored(e), e, signature(k, e)));
    }
}
