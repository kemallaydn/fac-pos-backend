package com.fac.pos.pricing.model;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.pricing.entity.InternalPricePolicyEvidenceSubmission.Category;
import com.fac.pos.pricing.model.DetachedEvidenceSignatureVerifier.Outcome;
import com.fac.pos.pricing.model.DetachedEvidenceSignatureVerifier.PreProvisionedKey;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Only math is tested: no official issuer registry or legal approval exists.
 */
class DetachedEvidenceSignatureVerifierTest {
    private static final Instant NOW = Instant.parse("2026-12-02T11:00:00Z");
    private final DetachedEvidenceSignatureVerifier verifier =
        new DetachedEvidenceSignatureVerifier(Clock.fixed(NOW, ZoneOffset.UTC));

    private SignedEvidenceEnvelope envelope() {
        return new SignedEvidenceEnvelope(UUID.randomUUID(), UUID.randomUUID(),
            UUID.randomUUID(), 4, Category.TAX,
            BoundedEvidenceDigest.sha256("test document".getBytes(StandardCharsets.UTF_8)),
            "issuer-key-1", NOW.minusSeconds(3600), NOW.plusSeconds(3600));
    }

    private static KeyPair pair() throws Exception {
        return KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
    }

    private static byte[] sign(KeyPair pair, SignedEvidenceEnvelope envelope)
            throws Exception {
        var signer = Signature.getInstance("Ed25519");
        signer.initSign(pair.getPrivate());
        signer.update(envelope.canonicalBytes());
        return signer.sign();
    }

    private static PreProvisionedKey key(KeyPair pair) {
        return new PreProvisionedKey("issuer-key-1", pair.getPublic());
    }

    @Test
    void validDetachedSignatureIsNeverPolicyOrIssuerApproval() throws Exception {
        var e = envelope();
        var pair = pair();
        var signature = sign(pair, e);
        assertEquals(64, signature.length);
        assertEquals(Outcome.SIGNATURE_VALID_POLICY_UNVERIFIED,
            verifier.check(e, signature, key(pair)));
        assertArrayEquals(e.canonicalBytes(), e.canonicalBytes());
    }

    @Test
    void anyChangedTenantStoreClaimVersionCategoryDigestOrDateInvalidates() throws Exception {
        var e = envelope();
        var kp = pair();
        var signature = sign(kp, e);
        var expectedKey = key(kp);
        var mutations = java.util.List.of(
            new SignedEvidenceEnvelope(UUID.randomUUID(),e.storeId(),e.claimId(),
                e.draftVersion(),e.category(),e.sha256Fingerprint(),e.issuerKeyId(),
                e.issuedAt(),e.expiresAt()),
            new SignedEvidenceEnvelope(e.merchantId(),UUID.randomUUID(),e.claimId(),
                e.draftVersion(),e.category(),e.sha256Fingerprint(),e.issuerKeyId(),
                e.issuedAt(),e.expiresAt()),
            new SignedEvidenceEnvelope(e.merchantId(),e.storeId(),UUID.randomUUID(),
                e.draftVersion(),e.category(),e.sha256Fingerprint(),e.issuerKeyId(),
                e.issuedAt(),e.expiresAt()),
            new SignedEvidenceEnvelope(e.merchantId(),e.storeId(),e.claimId(),
                e.draftVersion()+1,e.category(),e.sha256Fingerprint(),e.issuerKeyId(),
                e.issuedAt(),e.expiresAt()),
            new SignedEvidenceEnvelope(e.merchantId(),e.storeId(),e.claimId(),
                e.draftVersion(),Category.UNIT,e.sha256Fingerprint(),e.issuerKeyId(),
                e.issuedAt(),e.expiresAt()),
            new SignedEvidenceEnvelope(e.merchantId(),e.storeId(),e.claimId(),
                e.draftVersion(),e.category(),"f".repeat(64),e.issuerKeyId(),
                e.issuedAt(),e.expiresAt()),
            new SignedEvidenceEnvelope(e.merchantId(),e.storeId(),e.claimId(),
                e.draftVersion(),e.category(),e.sha256Fingerprint(),e.issuerKeyId(),
                e.issuedAt().plusSeconds(1),e.expiresAt())
        );
        for (var mutation : mutations) {
            assertEquals(Outcome.INVALID_SIGNATURE,
                verifier.check(mutation, signature, expectedKey));
        }
    }

    @Test
    void unknownOrSwappedKeyCannotBeUsedAsProof() throws Exception {
        var e = envelope();
        var legit = pair();
        var forged = pair();
        byte[] signature = sign(legit, e);
        assertEquals(Outcome.KEY_UNAVAILABLE,
            verifier.check(e, signature, null));
        assertEquals(Outcome.INVALID_SIGNATURE,
            verifier.check(e, signature, key(forged)));
        assertEquals(Outcome.KEY_ID_MISMATCH,
            verifier.check(e, signature, new PreProvisionedKey("issuer-key-2",
                legit.getPublic())));
        byte[] altered = Arrays.copyOf(signature, signature.length);
        altered[0] ^= 1;
        assertEquals(Outcome.INVALID_SIGNATURE,
            verifier.check(e, altered, key(legit)));
    }

    @Test
    void absentMalformedAndWrongAlgorithmNeverValidate() throws Exception {
        var e=envelope();
        var kp=pair();
        assertEquals(Outcome.INVALID_SIGNATURE,verifier.check(e,null,key(kp)));
        assertEquals(Outcome.INVALID_SIGNATURE,verifier.check(e,new byte[1],key(kp)));
        assertThrows(IllegalArgumentException.class,
            ()->new PreProvisionedKey("??",kp.getPublic()));
        var rsa=java.security.KeyPairGenerator.getInstance("RSA");
        rsa.initialize(2048);
        var rsaKey=rsa.generateKeyPair().getPublic();
        assertThrows(IllegalArgumentException.class,
            ()->new PreProvisionedKey("issuer-key-1",rsaKey));
        assertThrows(IllegalArgumentException.class,
            ()->new SignedEvidenceEnvelope(e.merchantId(),e.storeId(),e.claimId(),
                -1,e.category(),e.sha256Fingerprint(),e.issuerKeyId(),
                e.issuedAt(),e.expiresAt()));
    }

    @Test
    void notYetEffectiveAndExpiredAttestationsAreNotCryptographicallyAdmitted()
            throws Exception {
        var kp=pair();
        var e=envelope();
        var future=new SignedEvidenceEnvelope(e.merchantId(),e.storeId(),e.claimId(),
            e.draftVersion(),e.category(),e.sha256Fingerprint(),e.issuerKeyId(),
            NOW.plusSeconds(10),NOW.plusSeconds(3600));
        assertEquals(Outcome.NOT_YET_VALID,
            verifier.check(future,sign(kp,future),key(kp)));
        var past=new SignedEvidenceEnvelope(e.merchantId(),e.storeId(),e.claimId(),
            e.draftVersion(),e.category(),e.sha256Fingerprint(),e.issuerKeyId(),
            NOW.minusSeconds(3600),NOW);
        assertEquals(Outcome.EXPIRED,
            verifier.check(past,sign(kp,past),key(kp)));
    }
}
