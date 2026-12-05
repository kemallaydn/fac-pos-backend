package com.fac.pos.sourcing.model;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission;
import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission.Kind;
import com.fac.pos.sourcing.entity.SourcePolicyProposal;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.SourceType;
import com.fac.pos.sourcing.model.ExternalEvidenceCustodyAssessment.CandidateManifest;
import com.fac.pos.sourcing.model.ExternalEvidenceCustodyAssessment.Outcome;
import com.fac.pos.sourcing.port.ExternalEvidenceArtifactPort.ArtifactKey;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ExternalEvidenceCustodyAssessmentTest {
    private final UUID merchant = UUID.randomUUID(), store = UUID.randomUUID(),
        proposalId = UUID.randomUUID(), submissionId = UUID.randomUUID(),
        submitter = UUID.randomUUID(), ingester = UUID.randomUUID();
    private final Instant now = Instant.parse("2026-12-05T14:00:00Z");
    private final Instant observed = now.minusSeconds(3600);
    private final Instant expires = now.plusSeconds(3600);
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    private static final String DIGEST = "a".repeat(64);

    private ExternalProviderEvidenceSubmission submission() {
        return new ExternalProviderEvidenceSubmission(submissionId, merchant, store,
            Capability.INVENTORY, proposalId, 3, "erp_x",
            Kind.STOCK_READ_SEMANTICS, "v2", DIGEST, "CASE-CUSTODY-000001",
            observed, expires, submitter, observed);
    }

    private SourcePolicyProposal proposal() {
        return new SourcePolicyProposal(proposalId, merchant, store,
            Capability.INVENTORY, SourceType.EXTERNAL, "erp_x", 3,
            observed, expires, submitter, observed);
    }

    private ArtifactKey origin() {
        return new ArtifactKey(merchant, store, Capability.INVENTORY,
            proposalId, 3, submissionId, "erp_x", DIGEST);
    }

    private CandidateManifest manifest() {
        return new CandidateManifest(origin(), UUID.randomUUID(),
            "locked_object_version_0123456789", DIGEST, 1024,
            ingester, observed.plusSeconds(10), expires.plusSeconds(86400), true);
    }

    private Outcome inspect(CandidateManifest candidate) {
        return ExternalEvidenceCustodyAssessment.inspect(submission(), proposal(),
            origin(), candidate, clock);
    }

    @Test void validCandidateMetadataIsNeverArtifactOrIssuerProof() {
        assertEquals(Outcome.CUSTODY_METADATA_MATCHED_UNATTESTED, inspect(manifest()));
    }

    @Test void wrongTenantStoreProviderProposalVersionOrSubmissionCannotPass() {
        var m = manifest();
        var wrong = new ArtifactKey(merchant, UUID.randomUUID(), Capability.INVENTORY,
            proposalId, 3, submissionId, "erp_x", DIGEST);
        assertEquals(Outcome.ARTIFACT_SCOPE_MISMATCH,
            inspect(new CandidateManifest(wrong, m.objectId(), m.immutableVersionId(),
                m.storageSha256(), m.contentLength(), m.ingestedBy(),
                m.storedAt(), m.retainedUntil(), true)));
        var badProposal = new SourcePolicyProposal(proposalId, merchant, store,
            Capability.INVENTORY, SourceType.EXTERNAL, "erp_y", 3,
            observed, expires, submitter, observed);
        assertEquals(Outcome.SOURCE_SCOPE_MISMATCH,
            ExternalEvidenceCustodyAssessment.inspect(submission(), badProposal,
                origin(), m, clock));
        var badVersion = new SourcePolicyProposal(proposalId, merchant, store,
            Capability.INVENTORY, SourceType.EXTERNAL, "erp_x", 4,
            observed, expires, submitter, observed);
        assertEquals(Outcome.SOURCE_SCOPE_MISMATCH,
            ExternalEvidenceCustodyAssessment.inspect(submission(), badVersion,
                origin(), m, clock));
        assertEquals(Outcome.ARTIFACT_SCOPE_MISMATCH,
            ExternalEvidenceCustodyAssessment.inspect(submission(), proposal(),
                new ArtifactKey(merchant, store, Capability.INVENTORY, proposalId,
                    3, UUID.randomUUID(), "erp_x", DIGEST), m, clock));
    }

    @Test void mutableAndUnversionedOrPathLikeStorageRefsAreDenied() {
        var m = manifest();
        assertEquals(Outcome.OBJECT_NOT_IMMUTABLE,
            inspect(new CandidateManifest(m.origin(), m.objectId(),
                m.immutableVersionId(), m.storageSha256(), 1024,
                ingester, m.storedAt(), m.retainedUntil(), false)));
        assertEquals(Outcome.OBJECT_METADATA_INVALID,
            inspect(new CandidateManifest(m.origin(), m.objectId(),
                "../../private/file", m.storageSha256(), 1024,
                ingester, m.storedAt(), m.retainedUntil(), true)));
        assertEquals(Outcome.OBJECT_METADATA_INVALID,
            inspect(new CandidateManifest(m.origin(), m.objectId(),
                "", m.storageSha256(), 1024, ingester,
                m.storedAt(), m.retainedUntil(), true)));
    }

    @Test void digestSizeAndIndependentIngesterMustMatch() {
        var m = manifest();
        assertEquals(Outcome.STORAGE_DIGEST_MISMATCH,
            inspect(new CandidateManifest(m.origin(), m.objectId(),
                m.immutableVersionId(), "b".repeat(64), 1024,
                ingester, m.storedAt(), m.retainedUntil(), true)));
        assertEquals(Outcome.STORAGE_LENGTH_INVALID,
            inspect(new CandidateManifest(m.origin(), m.objectId(),
                m.immutableVersionId(), DIGEST, 0, ingester,
                m.storedAt(), m.retainedUntil(), true)));
        assertEquals(Outcome.STORAGE_LENGTH_INVALID,
            inspect(new CandidateManifest(m.origin(), m.objectId(),
                m.immutableVersionId(), DIGEST,
                ExternalEvidenceDigestAssessment.MAX_CONTENT_BYTES + 1,
                ingester, m.storedAt(), m.retainedUntil(), true)));
        assertEquals(Outcome.SUBMITTER_NOT_INDEPENDENT,
            inspect(new CandidateManifest(m.origin(), m.objectId(),
                m.immutableVersionId(), DIGEST, 1024, submitter,
                m.storedAt(), m.retainedUntil(), true)));
    }

    @Test void retentionAndDeclaredExpiryDenyStaleEvidence() {
        var m = manifest();
        assertEquals(Outcome.RETENTION_NOT_COVERED,
            inspect(new CandidateManifest(m.origin(), m.objectId(),
                m.immutableVersionId(), DIGEST, 1024, ingester,
                m.storedAt(), expires.minusSeconds(1), true)));
        assertEquals(Outcome.EVIDENCE_EXPIRED,
            ExternalEvidenceCustodyAssessment.inspect(submission(), proposal(),
                origin(), m, Clock.fixed(expires, ZoneOffset.UTC)));
    }

    @Test void cannotClaimFutureStorageOrMalformedVersion() {
        var m = manifest();
        assertEquals(Outcome.OBJECT_METADATA_INVALID,
            inspect(new CandidateManifest(m.origin(), m.objectId(),
                m.immutableVersionId(), DIGEST, 1024, ingester,
                now.plusSeconds(10), m.retainedUntil(), true)));
        assertEquals(Outcome.OBJECT_METADATA_INVALID,
            inspect(new CandidateManifest(m.origin(), m.objectId(),
                "bad/remote/url", DIGEST, 1024, ingester,
                m.storedAt(), m.retainedUntil(), true)));
    }
}
