package com.fac.pos.catalog.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Exact barcode identity mapped to an INTERNAL merchant-owned product. */
@Entity
@Table(name = "pos_internal_catalog_barcodes",
    uniqueConstraints = @UniqueConstraint(name = "uk_pos_internal_barcode_merchant_code",
        columnNames = {"merchant_id", "barcode"}))
public class InternalCatalogBarcode {
    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;

    @Column(name = "product_id", nullable = false, updatable = false)
    private UUID productId;

    @Column(nullable = false, length = 64, updatable = false)
    private String barcode;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected InternalCatalogBarcode() {}

    public InternalCatalogBarcode(UUID id, UUID merchantId,
            UUID productId, String barcode, Instant createdAt) {
        this.id = Objects.requireNonNull(id);
        this.merchantId = Objects.requireNonNull(merchantId);
        this.productId = Objects.requireNonNull(productId);
        this.barcode = Objects.requireNonNull(barcode);
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    public UUID getId() { return id; }
    public UUID getMerchantId() { return merchantId; }
    public UUID getProductId() { return productId; }
    public String getBarcode() { return barcode; }
}
