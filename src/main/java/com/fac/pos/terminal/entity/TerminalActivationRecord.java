package com.fac.pos.terminal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Audit evidence for approved activation; never stores provider credential data. */
@Entity
@Table(name = "pos_terminal_activation_records")
public class TerminalActivationRecord {
    @Id @Column(nullable = false, updatable = false)
    private UUID id;
    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;
    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;
    @Column(name = "terminal_id", nullable = false, updatable = false)
    private UUID terminalId;
    @Column(name = "challenge_id", nullable = false, updatable = false)
    private UUID challengeId;
    @Column(name = "trusted_key_id", nullable = false, updatable = false)
    private UUID trustedKeyId;
    @Column(name = "activated_by_user_id", nullable = false, updatable = false)
    private UUID activatedByUserId;
    @Column(name = "provider_issuer", nullable = false, length = 100, updatable = false)
    private String providerIssuer;
    @Column(name = "provider_receipt_sha256", nullable = false, length = 64, updatable = false)
    private String providerReceiptSha256;
    @Column(name = "credential_expires_at", nullable = false, updatable = false)
    private Instant credentialExpiresAt;
    @Column(name = "activated_at", nullable = false, updatable = false)
    private Instant activatedAt;

    protected TerminalActivationRecord() {}

    public TerminalActivationRecord(UUID id, UUID merchantId, UUID storeId, UUID terminalId,
            UUID challengeId, UUID trustedKeyId, UUID activatedByUserId, String providerIssuer,
            String providerReceiptSha256, Instant credentialExpiresAt, Instant activatedAt) {
        this.id = Objects.requireNonNull(id);
        this.merchantId = Objects.requireNonNull(merchantId);
        this.storeId = Objects.requireNonNull(storeId);
        this.terminalId = Objects.requireNonNull(terminalId);
        this.challengeId = Objects.requireNonNull(challengeId);
        this.trustedKeyId = Objects.requireNonNull(trustedKeyId);
        this.activatedByUserId = Objects.requireNonNull(activatedByUserId);
        if (providerIssuer == null || !providerIssuer.matches("[A-Za-z0-9._:-]{1,100}")
                || providerReceiptSha256 == null || !providerReceiptSha256.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Invalid verified provider receipt");
        }
        this.providerIssuer = providerIssuer;
        this.providerReceiptSha256 = providerReceiptSha256;
        this.credentialExpiresAt = Objects.requireNonNull(credentialExpiresAt);
        this.activatedAt = Objects.requireNonNull(activatedAt);
        if (!credentialExpiresAt.isAfter(activatedAt)) {
            throw new IllegalArgumentException("Credential must outlive activation");
        }
    }

    public UUID getId() { return id; }
    public UUID getMerchantId() { return merchantId; }
    public UUID getStoreId() { return storeId; }
    public UUID getTerminalId() { return terminalId; }
    public UUID getChallengeId() { return challengeId; }
    public UUID getTrustedKeyId() { return trustedKeyId; }
    public UUID getActivatedByUserId() { return activatedByUserId; }
    public String getProviderIssuer() { return providerIssuer; }
    public String getProviderReceiptSha256() { return providerReceiptSha256; }
    public Instant getCredentialExpiresAt() { return credentialExpiresAt; }
    public Instant getActivatedAt() { return activatedAt; }
}
