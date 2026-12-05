package com.fac.pos.sourcing.model;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission;
import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission.Kind;
import com.fac.pos.sourcing.entity.SourcePolicyProposal;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.SourceType;
import com.fac.pos.sourcing.model.ExternalEvidenceSignatureAssessment.CandidateKey;
import com.fac.pos.sourcing.model.ExternalEvidenceSignatureAssessment.Outcome;
import com.fac.pos.sourcing.model.ExternalEvidenceSignatureAssessment.StoredEvidence;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ExternalEvidenceSignatureAssessmentTest {
    private static final Instant NOW = Instant.parse("2026-12-05T12:00:00Z");
    private static final String HASH = "a".repeat(64);
    private static final String PROVIDER = "erp_x";
    private final UUID merchant = UUID.randomUUID(), store = UUID.randomUUID(),
        proposalId = UUID.randomUUID(), submissionId = UUID.randomUUID(),
        submittingActor = UUID.randomUUID();
    private final Instant observed = NOW.minusSeconds(3600);
    private final Instant expiry = NOW.plusSeconds(3600);

    private KeyPair pair() throws Exception {
        return KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
    }

    private SignedExternalEvidenceEnvelope envelope() {
        return new SignedExternalEvidenceEnvelope(merchant, store, Capability.PRICE_QUOTE,
            proposalId, 4, submissionId, PROVIDER, Kind.CONTRACT_FIXTURE,
            "v2.1", HASH, "CASE-EXTERNAL-000001", observed, expiry,
            "erp-key-1", NOW.minusSeconds(1800), NOW.plusSeconds(1800));
    }

    private StoredEvidence evidence() {
        return new StoredEvidence(
            new ExternalProviderEvidenceSubmission(submissionId, merchant, store,
                Capability.PRICE_QUOTE, proposalId, 4, PROVIDER,
                Kind.CONTRACT_FIXTURE, "v2.1", HASH, "CASE-EXTERNAL-000001",
                observed, expiry, submittingActor, observed),
            new SourcePolicyProposal(proposalId, merchant, store, Capability.PRICE_QUOTE,
                SourceType.EXTERNAL, PROVIDER, 4, observed, expiry,
                submittingActor, observed));
    }

    private CandidateKey key(KeyPair pair) {
        return new CandidateKey("erp-key-1", pair.getPublic(), merchant, PROVIDER,
            Set.of(Capability.PRICE_QUOTE), observed.minusSeconds(1),
            expiry.plusSeconds(1), null);
    }

    private ExternalEvidenceSignatureAssessment verifier(CandidateKey... keys) {
        return new ExternalEvidenceSignatureAssessment(Clock.fixed(NOW, ZoneOffset.UTC),
            List.of(keys));
    }

    private byte[] sign(KeyPair pair, SignedExternalEvidenceEnvelope envelope)
            throws Exception {
        Signature signer = Signature.getInstance("Ed25519");
        signer.initSign(pair.getPrivate());
        signer.update(envelope.canonicalBytes());
        return signer.sign();
    }

    private Outcome assess(ExternalEvidenceSignatureAssessment v, StoredEvidence stored,
            SignedExternalEvidenceEnvelope env, byte[] signature) {
        return v.inspect(stored, env, signature,
            ExternalEvidenceDigestAssessment.Outcome.CONTENT_HASH_MATCHED_UNATTESTED);
    }

    @Test void signedFixtureOnlyProvesCandidateMathNotProviderOrigin() throws Exception {
        KeyPair kp = pair();
        var e = envelope();
        assertEquals(Outcome.SIGNATURE_VALID_ORIGIN_UNVERIFIED,
            assess(verifier(key(kp)), evidence(), e, sign(kp, e)));
        assertEquals(Outcome.DIGEST_NOT_MATCHED,
            verifier(key(kp)).inspect(evidence(), e, sign(kp, e),
                ExternalEvidenceDigestAssessment.Outcome.DIGEST_MISMATCH));
        assertArrayEquals(e.canonicalBytes(), e.canonicalBytes());
    }

    @Test void mismatchedV51OrV49SnapshotNeverPassesEvenWithValidSignature()
            throws Exception {
        KeyPair kp = pair();
        var e = envelope();
        var changedStore = new SignedExternalEvidenceEnvelope(merchant, UUID.randomUUID(),
            e.capability(), e.proposalId(), e.proposalVersion(), e.submissionId(),
            e.providerKey(), e.kind(), e.contractVersion(), e.declaredSha256(),
            e.caseReference(), e.observedAt(), e.evidenceExpiresAt(),
            e.issuerKeyId(), e.signedAt(), e.signatureExpiresAt());
        assertEquals(Outcome.STORED_EVIDENCE_MISMATCH,
            assess(verifier(key(kp)), evidence(), changedStore, sign(kp, changedStore)));
        var changedProvider = new SourcePolicyProposal(proposalId, merchant, store,
            Capability.PRICE_QUOTE, SourceType.EXTERNAL, "erp_y", 4,
            observed, expiry, submittingActor, observed);
        assertEquals(Outcome.STORED_EVIDENCE_MISMATCH,
            assess(verifier(key(kp)),
                new StoredEvidence(evidence().submission(), changedProvider), e, sign(kp, e)));
        var changedVersion = new SourcePolicyProposal(proposalId, merchant, store,
            Capability.PRICE_QUOTE, SourceType.EXTERNAL, PROVIDER, 5,
            observed, expiry, submittingActor, observed);
        assertEquals(Outcome.STORED_EVIDENCE_MISMATCH,
            assess(verifier(key(kp)),
                new StoredEvidence(evidence().submission(), changedVersion), e, sign(kp, e)));
    }

    @Test void anyChangedEnvelopeFieldInvalidatesDetachedSignature() throws Exception {
        KeyPair kp = pair();
        var e = envelope();
        byte[] signature = sign(kp, e);
        var tampered = new SignedExternalEvidenceEnvelope(merchant, store,
            e.capability(), e.proposalId(), e.proposalVersion(), e.submissionId(),
            e.providerKey(), e.kind(), e.contractVersion(), e.declaredSha256(),
            e.caseReference(), e.observedAt(), e.evidenceExpiresAt(),
            e.issuerKeyId(), e.signedAt().plusNanos(1), e.signatureExpiresAt());
        // Valid V51 storage does not validate a changed signature time.
        assertEquals(Outcome.INVALID_SIGNATURE,
            assess(verifier(key(kp)), evidence(), tampered, signature));
        assertEquals(Outcome.INVALID_SIGNATURE,
            assess(verifier(key(kp)), evidence(), e, new byte[64]));
        assertEquals(Outcome.INVALID_SIGNATURE,
            assess(verifier(key(kp)), evidence(), e, new byte[63]));
        assertEquals(Outcome.INVALID_SIGNATURE,
            assess(verifier(key(kp)), evidence(), e, null));
    }

    @Test void unknownWrongScopedRevokedAndDuplicateKeysFailClosed() throws Exception {
        KeyPair kp = pair();
        var e = envelope();
        byte[] signature = sign(kp, e);
        assertEquals(Outcome.KEY_NOT_PROVISIONED,
            assess(verifier(), evidence(), e, signature));
        assertEquals(Outcome.KEY_SCOPE_DENIED,
            assess(verifier(new CandidateKey("erp-key-1", kp.getPublic(),
                UUID.randomUUID(), PROVIDER, Set.of(Capability.PRICE_QUOTE),
                observed, expiry, null)), evidence(), e, signature));
        assertEquals(Outcome.KEY_SCOPE_DENIED,
            assess(verifier(new CandidateKey("erp-key-1", kp.getPublic(),
                merchant, "erp_y", Set.of(Capability.PRICE_QUOTE),
                observed, expiry, null)), evidence(), e, signature));
        assertEquals(Outcome.KEY_SCOPE_DENIED,
            assess(verifier(new CandidateKey("erp-key-1", kp.getPublic(),
                merchant, PROVIDER, Set.of(Capability.INVENTORY),
                observed, expiry, null)), evidence(), e, signature));
        assertEquals(Outcome.KEY_REVOKED,
            assess(verifier(new CandidateKey("erp-key-1", kp.getPublic(),
                merchant, PROVIDER, Set.of(Capability.PRICE_QUOTE),
                observed, expiry, NOW)), evidence(), e, signature));
        assertThrows(IllegalArgumentException.class,
            () -> verifier(key(kp), key(kp)));
    }

    @Test void issuerWindowAndSignatureExpiryDenyReplays() throws Exception {
        KeyPair kp = pair();
        var e = envelope();
        byte[] signature = sign(kp, e);
        assertEquals(Outcome.KEY_WINDOW_DENIED,
            assess(verifier(new CandidateKey("erp-key-1", kp.getPublic(),
                merchant, PROVIDER, Set.of(Capability.PRICE_QUOTE),
                NOW, expiry, null)), evidence(), e, signature));
        var future = new SignedExternalEvidenceEnvelope(merchant, store,
            e.capability(), e.proposalId(), e.proposalVersion(), e.submissionId(),
            e.providerKey(), e.kind(), e.contractVersion(), e.declaredSha256(),
            e.caseReference(), e.observedAt(), e.evidenceExpiresAt(),
            e.issuerKeyId(), NOW.plusSeconds(10), expiry);
        assertEquals(Outcome.SIGNATURE_NOT_YET_VALID,
            assess(verifier(key(kp)), evidence(), future, sign(kp, future)));
        var expired = new SignedExternalEvidenceEnvelope(merchant, store,
            e.capability(), e.proposalId(), e.proposalVersion(), e.submissionId(),
            e.providerKey(), e.kind(), e.contractVersion(), e.declaredSha256(),
            e.caseReference(), e.observedAt(), e.evidenceExpiresAt(),
            e.issuerKeyId(), observed.plusSeconds(1), NOW);
        assertEquals(Outcome.SIGNATURE_EXPIRED,
            assess(verifier(key(kp)), evidence(), expired, sign(kp, expired)));
    }

    @Test void invalidEnvelopeAndNonEd25519KeysAreRejected() throws Exception {
        var e = envelope();
        assertThrows(IllegalArgumentException.class,
            () -> new SignedExternalEvidenceEnvelope(e.merchantId(), e.storeId(),
                e.capability(), e.proposalId(), e.proposalVersion(), e.submissionId(),
                e.providerKey(), e.kind(), e.contractVersion(), "ABC",
                e.caseReference(), e.observedAt(), e.evidenceExpiresAt(),
                e.issuerKeyId(), e.signedAt(), e.signatureExpiresAt()));
        var rsa = KeyPairGenerator.getInstance("RSA");
        rsa.initialize(2048);
        var badKey = rsa.generateKeyPair();
        assertThrows(IllegalArgumentException.class,
            () -> new CandidateKey("erp-key-1", badKey.getPublic(), merchant,
                PROVIDER, Set.of(Capability.PRICE_QUOTE), observed, expiry, null));
    }
}
