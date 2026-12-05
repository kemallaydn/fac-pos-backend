package com.fac.pos.sourcing.repository;

import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * PostgreSQL compare-and-swap for review-CLAIM revision only.
 * This revision is not active SourcePolicy revision and cannot switch sources.
 * Caller transaction holds init/update/claim/audit atomically.
 */
@Repository
public class SourcePolicyReviewRevisionRepository {
    private final JdbcTemplate jdbc;

    public SourcePolicyReviewRevisionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean advance(UUID merchantId, UUID storeId, Capability capability,
            long expectedRevision) {
        if (merchantId == null || storeId == null || capability == null
                || expectedRevision < 0 || expectedRevision >= 1_000_000_000L) {
            throw new IllegalArgumentException("Invalid source review CAS scope or version");
        }
        jdbc.update("""
            INSERT INTO pos_source_policy_review_revisions
              (merchant_id,store_id,capability,review_revision)
            VALUES (?,?,?,0)
            ON CONFLICT (merchant_id,store_id,capability) DO NOTHING
            """, merchantId, storeId, capability.name());
        int count = jdbc.update("""
            UPDATE pos_source_policy_review_revisions
            SET review_revision = review_revision + 1
            WHERE merchant_id=? AND store_id=? AND capability=?
              AND review_revision=? AND review_revision < 1000000000
            """, merchantId, storeId, capability.name(), expectedRevision);
        return count == 1;
    }
}
