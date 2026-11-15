package com.fac.pos.terminal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Approved PUBLIC key only; private keys and raw attestation evidence are never stored. */
@Entity
@Table(name = "pos_terminal_trusted_device_keys")
public class TrustedTerminalDeviceKey {
    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;
    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;
    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;
    @Column(name = "terminal_id", nullable = false, updatable = false)
    private UUID terminalId;
    @Column(name = "public_key_spki_base64", nullable = false, length = 256, updatable = false)
    private String publicKeySpkiBase64;
    @Column(name = "key_fingerprint_sha256", nullable = false, length = 64, updatable = false)
    private String keyFingerprintSha256;
    @Column(name = "attestation_issuer", nullable = false, length = 100, updatable = false)
    private String attestationIssuer;
    @Column(name = "attestation_evidence_sha256", nullable = false, length = 64, updatable = false)
    private String attestationEvidenceSha256;
    @Column(name = "approved_by_user_id", nullable = false, updatable = false)
    private UUID approvedByUserId;
    @Column(name = "attested_at", nullable = false, updatable = false)
    private Instant attestedAt;
    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected TrustedTerminalDeviceKey() {}

    public TrustedTerminalDeviceKey(UUID id, UUID merchantId, UUID storeId, UUID terminalId,
            String publicKeySpkiBase64, String keyFingerprintSha256, String attestationIssuer,
            String attestationEvidenceSha256, UUID approvedByUserId,
            Instant attestedAt, Instant expiresAt, Instant createdAt) {
        this.id = Objects.requireNonNull(id);
        this.merchantId = Objects.requireNonNull(merchantId);
        this.storeId = Objects.requireNonNull(storeId);
        this.terminalId = Objects.requireNonNull(terminalId);
        this.publicKeySpkiBase64 = Objects.requireNonNull(publicKeySpkiBase64);
        this.keyFingerprintSha256 = requireDigest(keyFingerprintSha256);
        if (attestationIssuer == null || !attestationIssuer.matches("[A-Za-z0-9._:-]{1,100}")) {
            throw new IllegalArgumentException("Invalid issuer");
        }
        this.attestationIssuer = attestationIssuer;
        this.attestationEvidenceSha256 = requireDigest(attestationEvidenceSha256);
        this.approvedByUserId = Objects.requireNonNull(approvedByUserId);
        this.attestedAt = Objects.requireNonNull(attestedAt);
        this.expiresAt = Objects.requireNonNull(expiresAt);
        this.createdAt = Objects.requireNonNull(createdAt);
        if (!expiresAt.isAfter(attestedAt)) {
            throw new IllegalArgumentException("Invalid attestation interval");
        }
    }

    private static String requireDigest(String digest) {
        if (digest == null || !digest.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Invalid SHA-256 digest");
        }
        return digest;
    }

    public void revoke(Instant now) {
        Objects.requireNonNull(now);
        if (revokedAt != null || now.isBefore(createdAt)) {
            throw new IllegalStateException("Device key already revoked or invalid clock");
        }
        revokedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getMerchantId() { return merchantId; }
    public UUID getStoreId() { return storeId; }
    public UUID getTerminalId() { return terminalId; }
    public String getPublicKeySpkiBase64() { return publicKeySpkiBase64; }
    public String getKeyFingerprintSha256() { return keyFingerprintSha256; }
    public String getAttestationIssuer() { return attestationIssuer; }
    public String getAttestationEvidenceSha256() { return attestationEvidenceSha256; }
    public UUID getApprovedByUserId() { return approvedByUserId; }
    public Instant getAttestedAt() { return attestedAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getRevokedAt() { return revokedAt; }
}
