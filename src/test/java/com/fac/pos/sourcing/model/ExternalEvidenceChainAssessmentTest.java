package com.fac.pos.sourcing.model;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission;
import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission.Kind;
import com.fac.pos.sourcing.entity.SourcePolicyProposal;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.SourceType;
import com.fac.pos.sourcing.model.ExternalEvidenceChainAssessment.Outcome;
import com.fac.pos.sourcing.model.ExternalEvidenceChainAssessment.Verdict;
import com.fac.pos.sourcing.model.ExternalEvidenceCustodyAssessment.CandidateManifest;
import com.fac.pos.sourcing.model.ExternalEvidenceSignatureAssessment.CandidateKey;
import com.fac.pos.sourcing.port.ExternalEvidenceArtifactPort;
import com.fac.pos.sourcing.port.ExternalEvidenceArtifactPort.Artifact;
import com.fac.pos.sourcing.port.ExternalEvidenceArtifactPort.ArtifactKey;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.Signature;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ExternalEvidenceChainAssessmentTest {
    private final Instant now = Instant.parse("2026-12-05T14:00:00Z");
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    private final Instant observed = now.minusSeconds(3600);
    private final Instant expires = now.plusSeconds(3600);
    private final UUID merchant = UUID.randomUUID(), store = UUID.randomUUID(),
        proposalId = UUID.randomUUID(), submissionId = UUID.randomUUID(),
        submitter = UUID.randomUUID(), ingester = UUID.randomUUID();
    private final byte[] bytes = "SANITIZED-ERP-STAGING-FIXTURE".getBytes(StandardCharsets.UTF_8);
    private final String hash = sha(bytes);

    private static String sha(byte[] source) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(source));
        } catch (Exception error) { throw new AssertionError(error); }
    }

    private ExternalProviderEvidenceSubmission submission() {
        return new ExternalProviderEvidenceSubmission(submissionId, merchant, store,
            Capability.CATALOG_IDENTITY, proposalId, 5, "erp_x",
            Kind.CONTRACT_FIXTURE, "v3", hash, "CASE-CHAIN-000001",
            observed, expires, submitter, observed);
    }

    private SourcePolicyProposal proposal() {
        return new SourcePolicyProposal(proposalId, merchant, store,
            Capability.CATALOG_IDENTITY, SourceType.EXTERNAL, "erp_x", 5,
            observed, expires, submitter, observed);
    }

    private ArtifactKey key() {
        return new ArtifactKey(merchant, store, Capability.CATALOG_IDENTITY,
            proposalId, 5, submissionId, "erp_x", hash);
    }

    private CandidateManifest manifest() {
        return new CandidateManifest(key(), UUID.randomUUID(),
            "opaque_locked_object_version_001", hash, bytes.length, ingester,
            observed.plusSeconds(10), expires.plusSeconds(10), true);
    }

    private SignedExternalEvidenceEnvelope envelope() {
        return new SignedExternalEvidenceEnvelope(merchant, store,
            Capability.CATALOG_IDENTITY, proposalId, 5, submissionId, "erp_x",
            Kind.CONTRACT_FIXTURE, "v3", hash, "CASE-CHAIN-000001",
            observed, expires, "issuer-key-1", now.minusSeconds(300),
            now.plusSeconds(300));
    }

    private ExternalEvidenceSignatureAssessment verifier(KeyPair pair) {
        return new ExternalEvidenceSignatureAssessment(clock,
            Set.of(new CandidateKey("issuer-key-1", pair.getPublic(), merchant,
                "erp_x", Set.of(Capability.CATALOG_IDENTITY),
                observed.minusSeconds(60), expires.plusSeconds(60), null)));
    }

    private static byte[] sign(KeyPair pair, SignedExternalEvidenceEnvelope envelope)
            throws Exception {
        var signer = Signature.getInstance("Ed25519");
        signer.initSign(pair.getPrivate());
        signer.update(envelope.canonicalBytes());
        return signer.sign();
    }

    private KeyPair pair() throws Exception {
        return KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
    }

    private ExternalEvidenceArtifactPort port(byte[] data, AtomicInteger opens) {
        return requested -> {
            opens.incrementAndGet();
            return Optional.of(new Artifact(requested, new ByteArrayInputStream(data)));
        };
    }

    private ExternalEvidenceChainAssessment.Assessment assess(
            CandidateManifest manifest, ExternalEvidenceArtifactPort port,
            SignedExternalEvidenceEnvelope envelope, byte[] signature,
            ExternalEvidenceSignatureAssessment verifier) {
        return ExternalEvidenceChainAssessment.inspect(submission(), proposal(),
            manifest, port, envelope, signature, verifier, clock);
    }

    private static void denied(ExternalEvidenceChainAssessment.Assessment result) {
        assertEquals(Verdict.NOT_APPROVED_NOT_ACTIVATABLE, result.verdict());
        assertFalse(result.sourceSwitchAllowed());
        assertFalse(result.quoteAllowed());
        assertFalse(result.stockAllowed());
        assertFalse(result.paymentAllowed());
    }

    @Test void computedByteHashAndCandidateSignatureStillCannotActivate() throws Exception {
        KeyPair pair = pair();
        var envelope = envelope();
        AtomicInteger opens = new AtomicInteger();
        var result = assess(manifest(), port(bytes, opens), envelope,
            sign(pair, envelope), verifier(pair));
        assertEquals(Outcome.CONSISTENT_BUT_PROVIDER_UNVERIFIED, result.outcome());
        assertEquals(1, opens.get());
        denied(result);
    }

    @Test void wrongCustodyScopeDeniesBeforeAnyStreamOpen() throws Exception {
        KeyPair pair = pair();
        var envelope = envelope();
        AtomicInteger opens = new AtomicInteger();
        var m = manifest();
        var altered = new CandidateManifest(
            new ArtifactKey(merchant, UUID.randomUUID(), Capability.CATALOG_IDENTITY,
                proposalId, 5, submissionId, "erp_x", hash),
            m.objectId(), m.immutableVersionId(), m.storageSha256(), m.contentLength(),
            m.ingestedBy(), m.storedAt(), m.retainedUntil(), true);
        var result = assess(altered, port(bytes, opens), envelope,
            sign(pair, envelope), verifier(pair));
        assertEquals(Outcome.CUSTODY_REJECTED, result.outcome());
        assertEquals(0, opens.get());
        denied(result);
    }

    @Test void sameMetadataButDifferentBytesCannotVerify() throws Exception {
        KeyPair pair = pair();
        var envelope = envelope();
        var result = assess(manifest(), port("X".repeat(bytes.length).getBytes(StandardCharsets.UTF_8),
            new AtomicInteger()), envelope, sign(pair, envelope), verifier(pair));
        assertEquals(Outcome.DIGEST_REJECTED, result.outcome());
        denied(result);
    }

    @Test void mismatchedObjectOriginIsRejectedWithoutReading() throws Exception {
        KeyPair pair = pair();
        var envelope = envelope();
        var other = new ArtifactKey(merchant, UUID.randomUUID(), Capability.CATALOG_IDENTITY,
            proposalId, 5, submissionId, "erp_x", hash);
        AtomicInteger reads = new AtomicInteger();
        InputStream neverRead = new InputStream() {
            @Override public int read() { reads.incrementAndGet(); return -1; }
        };
        ExternalEvidenceArtifactPort port = requested ->
            Optional.of(new Artifact(other, neverRead));
        var result = assess(manifest(), port, envelope, sign(pair, envelope), verifier(pair));
        assertEquals(Outcome.ARTIFACT_ORIGIN_REJECTED, result.outcome());
        assertEquals(0, reads.get());
        denied(result);
    }

    @Test void absentUnreadableOrOversizedObjectNeverPasses() throws Exception {
        KeyPair pair = pair();
        var e = envelope();
        byte[] sig = sign(pair, e);
        denied(assess(manifest(), requested -> Optional.empty(), e, sig, verifier(pair)));
        assertEquals(Outcome.ARTIFACT_NOT_FOUND,
            assess(manifest(), requested -> Optional.empty(), e, sig, verifier(pair)).outcome());
        assertEquals(Outcome.ARTIFACT_UNREADABLE,
            assess(manifest(), requested -> { throw new IOException("offline"); },
                e, sig, verifier(pair)).outcome());
        var tooLarge = new byte[(int) ExternalEvidenceDigestAssessment.MAX_CONTENT_BYTES + 1];
        assertEquals(Outcome.DIGEST_REJECTED,
            assess(manifest(), port(tooLarge, new AtomicInteger()), e, sig, verifier(pair))
                .outcome());
    }

    @Test void changedSignatureAndWrongKeyCannotAdmitSameArtifact() throws Exception {
        KeyPair pair = pair();
        KeyPair foreign = pair();
        var e = envelope();
        assertEquals(Outcome.SIGNATURE_REJECTED,
            assess(manifest(), port(bytes, new AtomicInteger()), e, sign(foreign, e),
                verifier(pair)).outcome());
        assertEquals(Outcome.SIGNATURE_REJECTED,
            assess(manifest(), port(bytes, new AtomicInteger()), null, sign(pair, e),
                verifier(pair)).outcome());
        denied(assess(manifest(), port(bytes, new AtomicInteger()), e, sign(pair, e),
            new ExternalEvidenceSignatureAssessment(clock, Set.of())));
    }

    @Test void matchingHashButFalseStorageLengthCannotPass() throws Exception {
        KeyPair pair = pair();
        var e = envelope();
        var original = manifest();
        var falseLength = new CandidateManifest(original.origin(), original.objectId(),
            original.immutableVersionId(), original.storageSha256(),
            original.contentLength() + 1, original.ingestedBy(),
            original.storedAt(), original.retainedUntil(), true);
        var result = assess(falseLength, port(bytes, new AtomicInteger()), e,
            sign(pair, e), verifier(pair));
        assertEquals(Outcome.ARTIFACT_LENGTH_REJECTED, result.outcome());
        denied(result);
    }
}
