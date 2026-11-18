package com.fac.pos.synchronization.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import com.fac.pos.synchronization.port.ProviderReferenceAttestation;

/** Metadata-only evidence anchor; raw provider reference is NOT stored. */
@Entity
@Table(name = "pos_sale_provider_reference_bindings")
public class SaleProviderReferenceBinding {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;
    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;
    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;
    @Column(name = "terminal_id", nullable = false, updatable = false)
    private UUID terminalId;
    @Column(name = "sale_key_id", nullable = false, updatable = false)
    private UUID saleKeyId;
    @Enumerated(EnumType.STRING)
    @Column(name = "provider_kind", nullable = false, length = 24, updatable = false)
    private ProviderReferenceAttestation.Kind providerKind;
    @Column(name = "provider_issuer", nullable = false, length = 100, updatable = false)
    private String providerIssuer;
    @Column(name = "reference_hmac_sha256", nullable = false, length = 64, updatable = false)
    private String referenceHmacSha256;
    @Column(name = "evidence_sha256", nullable = false, length = 64, updatable = false)
    private String evidenceSha256;
    @Column(name = "verified_at", nullable = false, updatable = false)
    private Instant verifiedAt;
    @Column(name = "registered_by_user_id", nullable = false, updatable = false)
    private UUID registeredByUserId;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected SaleProviderReferenceBinding() {}

    public UUID getId() { return id; }
    public UUID getMerchantId() { return merchantId; }
    public UUID getStoreId() { return storeId; }
    public UUID getTerminalId() { return terminalId; }
    public UUID getSaleKeyId() { return saleKeyId; }
    public ProviderReferenceAttestation.Kind getProviderKind() { return providerKind; }
    public String getProviderIssuer() { return providerIssuer; }
    public String getReferenceHmacSha256() { return referenceHmacSha256; }
    public String getEvidenceSha256() { return evidenceSha256; }
    public Instant getVerifiedAt() { return verifiedAt; }
    public UUID getRegisteredByUserId() { return registeredByUserId; }
    public Instant getCreatedAt() { return createdAt; }
}
