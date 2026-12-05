package com.fac.pos.sourcing.model;

import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission;
import com.fac.pos.sourcing.entity.SourcePolicyProposal;
import com.fac.pos.sourcing.port.ExternalEvidenceArtifactPort;
import com.fac.pos.sourcing.port.ExternalEvidenceArtifactPort.ArtifactKey;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.util.Objects;

/**
 * B3.8 offline composition of three source-only assessment primitives against
 * the SAME V49/V51 snapshot and backend artifact key. No trusted production
 * storage implementation, provider issuer registry, official certification,
 * Spring bean or public endpoint exists. Never supply any input from mobile.
 */
public final class ExternalEvidenceChainAssessment {
    private ExternalEvidenceChainAssessment() {}

    public enum Outcome {
        CUSTODY_REJECTED,
        ARTIFACT_NOT_FOUND,
        ARTIFACT_ORIGIN_REJECTED,
        ARTIFACT_UNREADABLE,
        DIGEST_REJECTED,
        ARTIFACT_LENGTH_REJECTED,
        SIGNATURE_REJECTED,
        CONSISTENT_BUT_PROVIDER_UNVERIFIED
    }
    public enum Verdict { NOT_APPROVED_NOT_ACTIVATABLE }

    public record Assessment(Outcome outcome, Verdict verdict,
            boolean sourceSwitchAllowed, boolean quoteAllowed,
            boolean stockAllowed, boolean paymentAllowed) {}

    /** Candidate manifest and signature are separate infrastructure-supplied data. */
    public static Assessment inspect(
            ExternalProviderEvidenceSubmission submission,
            SourcePolicyProposal proposal,
            ExternalEvidenceCustodyAssessment.CandidateManifest manifest,
            ExternalEvidenceArtifactPort storage,
            SignedExternalEvidenceEnvelope signedEnvelope,
            byte[] detachedSignature,
            ExternalEvidenceSignatureAssessment verifier,
            Clock clock) {
        Objects.requireNonNull(submission);
        Objects.requireNonNull(proposal);
        Objects.requireNonNull(storage);
        Objects.requireNonNull(verifier);
        Objects.requireNonNull(clock);
        ArtifactKey key = new ArtifactKey(submission.getMerchantId(),
            submission.getStoreId(), submission.getCapability(), submission.getProposalId(),
            submission.getProposalVersion(), submission.getId(),
            submission.getProviderKey(), submission.getDeclaredSha256());
        var custody = ExternalEvidenceCustodyAssessment.inspect(
            submission, proposal, key, manifest, clock);
        if (custody != ExternalEvidenceCustodyAssessment.Outcome.CUSTODY_METADATA_MATCHED_UNATTESTED) {
            return denied(Outcome.CUSTODY_REJECTED);
        }
        // The signed envelope is compared with the exact stored V51/V49
        // snapshot after independently hashing actual bytes. Null is DENY.
        if (signedEnvelope == null) return denied(Outcome.SIGNATURE_REJECTED);
        try {
            var optional = storage.open(key);
            if (optional == null || optional.isEmpty()) {
                return denied(Outcome.ARTIFACT_NOT_FOUND);
            }
            var artifact = optional.get();
            // On mismatched origin, close the stream without reading it.
            if (!key.equals(artifact.origin())) {
                try { artifact.bytes().close(); } catch (IOException ignored) {
                    // A close failure never changes a denial to success.
                }
                return denied(Outcome.ARTIFACT_ORIGIN_REJECTED);
            }
            var digest = ExternalEvidenceDigestAssessment.compareExactLength(
                artifact.bytes(), submission.getDeclaredSha256(), manifest.contentLength());
            if (digest == ExternalEvidenceDigestAssessment.Outcome.READ_FAILED) {
                return denied(Outcome.ARTIFACT_UNREADABLE);
            }
            if (digest == ExternalEvidenceDigestAssessment.Outcome.LENGTH_MISMATCH) {
                return denied(Outcome.ARTIFACT_LENGTH_REJECTED);
            }
            if (digest != ExternalEvidenceDigestAssessment.Outcome.CONTENT_HASH_MATCHED_UNATTESTED) {
                return denied(Outcome.DIGEST_REJECTED);
            }
            var signature = verifier.inspect(
                new ExternalEvidenceSignatureAssessment.StoredEvidence(submission, proposal),
                signedEnvelope, detachedSignature, digest);
            if (signature != ExternalEvidenceSignatureAssessment.Outcome.SIGNATURE_VALID_ORIGIN_UNVERIFIED) {
                return denied(Outcome.SIGNATURE_REJECTED);
            }
            // A successful computed hash and valid candidate signature do NOT
            // establish real ERP custody/key ownership or transaction authority.
            return denied(Outcome.CONSISTENT_BUT_PROVIDER_UNVERIFIED);
        } catch (IOException | UncheckedIOException storageFailure) {
            return denied(Outcome.ARTIFACT_UNREADABLE);
        }
    }

    private static Assessment denied(Outcome outcome) {
        return new Assessment(outcome, Verdict.NOT_APPROVED_NOT_ACTIVATABLE,
            false, false, false, false);
    }
}
