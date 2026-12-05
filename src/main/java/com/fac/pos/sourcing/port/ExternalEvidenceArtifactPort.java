package com.fac.pos.sourcing.port;

import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Future backend-owned, authorized immutable-artifact retrieval boundary.
 * NO production implementation exists; intentionally prevents feature
 * activation without a separately reviewed storage/access integration.
 * Never accept client-supplied URLs, paths or bytes as trusted evidence.
 */
public interface ExternalEvidenceArtifactPort {
    Optional<Artifact> open(ArtifactKey key) throws IOException;

    record ArtifactKey(UUID merchantId, UUID storeId, Capability capability,
            UUID proposalId, long proposalVersion, UUID submissionId,
            String providerKey, String declaredSha256) {
        public ArtifactKey {
            Objects.requireNonNull(merchantId);
            Objects.requireNonNull(storeId);
            Objects.requireNonNull(capability);
            Objects.requireNonNull(proposalId);
            Objects.requireNonNull(submissionId);
            Objects.requireNonNull(providerKey);
            Objects.requireNonNull(declaredSha256);
        }
    }

    /** Stream ownership transfers to the digest assessor and is closed there. */
    record Artifact(ArtifactKey origin, InputStream bytes) {
        public Artifact {
            Objects.requireNonNull(origin);
            Objects.requireNonNull(bytes);
        }
    }
}
