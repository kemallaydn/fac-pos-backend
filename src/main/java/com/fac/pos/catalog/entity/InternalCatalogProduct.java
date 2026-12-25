package com.fac.pos.catalog.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Merchant-scoped, unpriced INTERNAL product master. */
@Entity
@Table(name = "pos_internal_catalog_products", uniqueConstraints = {
    @UniqueConstraint(name = "uk_pos_internal_product_merchant_id",
        columnNames = {"merchant_id", "id"}),
    @UniqueConstraint(name = "uk_pos_internal_product_merchant_sku",
        columnNames = {"merchant_id", "sku"})
})
public class InternalCatalogProduct {
    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;

    @Column(nullable = false, length = 64, updatable = false)
    private String sku;

    @Column(nullable = false, length = 200)
    private String description;

    @Column(nullable = false)
    private boolean active;

    @Version
    @Column(name = "row_version", nullable = false)
    private Long rowVersion;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected InternalCatalogProduct() {}

    public InternalCatalogProduct(UUID id, UUID merchantId,
            String sku, String description, Instant now) {
        this.id = Objects.requireNonNull(id);
        this.merchantId = Objects.requireNonNull(merchantId);
        this.sku = Objects.requireNonNull(sku);
        this.description = Objects.requireNonNull(description);
        this.active = true;
        this.createdAt = Objects.requireNonNull(now);
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getMerchantId() { return merchantId; }
    public String getSku() { return sku; }
    public String getDescription() { return description; }
    public boolean isActive() { return active; }
    public Long getRowVersion() { return rowVersion; }
    public Instant getCreatedAt() { return createdAt; }

    /** Keep SKU, merchant, product UUID and all exact barcode aliases immutable. */
    public void renameDescription(String nextDescription, Instant now) {
        this.description = Objects.requireNonNull(nextDescription);
        this.updatedAt = Objects.requireNonNull(now);
    }

    /**
     * An immutable barcode alias was appended to this active product.
     * Dirty the versioned parent row before alias insertion so two managers
     * cannot each commit a barcode under the same expected product version.
     * Never edits the SKU, existing aliases or product identity.
     */
    public void markBarcodeAliasAdded(Instant now) {
        Objects.requireNonNull(now);
        // Force a dirty versioned row even when the platform clock returns
        // the exact previous timestamp. JPA @Version only increments if an
        // UPDATE is actually issued, and a same-tick alias add must CAS too.
        this.updatedAt = now.isAfter(updatedAt)
            ? now : updatedAt.plusNanos(1_000);
    }

    /** Disable only; no method silently reactivates an archived product. */
    public void disable(Instant now) {
        this.active = false;
        this.updatedAt = Objects.requireNonNull(now);
    }
}
