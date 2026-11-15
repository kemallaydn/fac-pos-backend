package com.fac.pos.terminal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** One-time challenge evidence, scoped by a composite tenant/store/terminal FK. */
@Entity
@Table(name = "pos_terminal_enrollment_challenges")
public class TerminalEnrollmentChallenge {
    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "terminal_id", nullable = false, updatable = false)
    private UUID terminalId;

    @Column(name = "issued_by_user_id", nullable = false, updatable = false)
    private UUID issuedByUserId;

    @Column(name = "nonce_sha256", nullable = false, length = 64, updatable = false)
    private String nonceSha256;

    @Column(name = "issued_at", nullable = false, updatable = false)
    private Instant issuedAt;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    // Populated only AFTER verified Ed25519 proof. Legacy consumed
    // challenges have null fingerprint and can never activate a terminal.
    @Column(name = "verified_key_fingerprint_sha256", length = 64)
    private String verifiedKeyFingerprintSha256;

    protected TerminalEnrollmentChallenge() {}

    public TerminalEnrollmentChallenge(UUID id, UUID merchantId, UUID storeId, UUID terminalId,
            UUID issuedByUserId, String nonceSha256, Instant issuedAt, Instant expiresAt) {
        this.id = Objects.requireNonNull(id);
        this.merchantId = Objects.requireNonNull(merchantId);
        this.storeId = Objects.requireNonNull(storeId);
        this.terminalId = Objects.requireNonNull(terminalId);
        this.issuedByUserId = Objects.requireNonNull(issuedByUserId);
        if (nonceSha256 == null || !nonceSha256.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Invalid nonce digest");
        }
        this.nonceSha256 = nonceSha256;
        this.issuedAt = Objects.requireNonNull(issuedAt);
        this.expiresAt = Objects.requireNonNull(expiresAt);
        if (!expiresAt.isAfter(issuedAt)) throw new IllegalArgumentException("Expiry must be after issue");
    }

    public void consume(Instant now, String verifiedKeyFingerprintSha256) {
        Objects.requireNonNull(now);
        if (consumedAt != null || now.isBefore(issuedAt) || !now.isBefore(expiresAt)) {
            throw new IllegalStateException("Challenge already used or expired");
        }
        if (verifiedKeyFingerprintSha256 == null
                || !verifiedKeyFingerprintSha256.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Invalid verified key fingerprint");
        }
        this.verifiedKeyFingerprintSha256 = verifiedKeyFingerprintSha256;
        this.consumedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getMerchantId() { return merchantId; }
    public UUID getStoreId() { return storeId; }
    public UUID getTerminalId() { return terminalId; }
    public UUID getIssuedByUserId() { return issuedByUserId; }
    public String getNonceSha256() { return nonceSha256; }
    public Instant getIssuedAt() { return issuedAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getConsumedAt() { return consumedAt; }
    public String getVerifiedKeyFingerprintSha256() {
        return verifiedKeyFingerprintSha256;
    }
}
