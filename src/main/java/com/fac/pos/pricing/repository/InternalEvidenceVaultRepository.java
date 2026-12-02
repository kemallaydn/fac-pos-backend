package com.fac.pos.pricing.repository;

import com.fac.pos.pricing.service.InternalEvidenceVaultCipher.Sealed;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * One append-only tenant/store/claim-bound AES GCM ciphertext. No plaintext
 * exposure, update or delete. All writes join the caller's DB transaction.
 */
@Repository
public class InternalEvidenceVaultRepository {
    private final JdbcTemplate jdbc;
    public InternalEvidenceVaultRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public int insert(UUID merchantId, UUID storeId, UUID claimId, long claimVersion,
            String fingerprint, UUID submitterId, Sealed sealed, Instant createdAt) {
        return jdbc.update("""
            INSERT INTO pos_internal_price_policy_evidence_vault
              (claim_id,merchant_id,store_id,claim_version,claim_fingerprint,
               submitted_by,sealed_by,key_version,nonce,sealed_content,status,created_at)
            VALUES (?,?,?,?,?,?,?,1,?,?,'STORED_UNVERIFIED',?)
            """, claimId, merchantId, storeId, claimVersion, fingerprint,
            submitterId, submitterId, sealed.nonce(), sealed.ciphertext(),
            Timestamp.from(createdAt));
    }

    public Optional<Envelope> findScoped(UUID merchantId, UUID storeId, UUID claimId) {
        List<Envelope> rows = jdbc.query("""
            SELECT claim_version,claim_fingerprint,submitted_by,key_version,nonce,sealed_content
            FROM pos_internal_price_policy_evidence_vault
            WHERE merchant_id=? AND store_id=? AND claim_id=?
              AND status='STORED_UNVERIFIED'
            """, (rs, index) -> new Envelope(rs.getLong(1), rs.getString(2),
                rs.getObject(3, UUID.class), rs.getInt(4),
                new Sealed(rs.getBytes(5), rs.getBytes(6))),
            merchantId, storeId, claimId);
        return rows.stream().findFirst();
    }

    public record Envelope(long claimVersion, String fingerprint,
            UUID submitter, int keyVersion, Sealed sealed) {}
}
