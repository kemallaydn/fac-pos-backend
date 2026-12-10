package com.fac.pos.catalog.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

/**
 * OWNER maker-checker review observation on a PROPOSED_UNVERIFIED category.
 * A ready-for-verification decision cannot authorize published taxonomy,
 * price, stock, sale, payment, tax or fiscal operations.
 */
@Entity
@Table(name = "pos_internal_category_review_events")
public class InternalCategoryReviewEvent implements Persistable<UUID> {
    public enum Decision { READY_FOR_FURTHER_VERIFICATION, NEEDS_REVISION }

    @Id
    @Column(name = "request_id", nullable = false, updatable = false)
    private UUID requestId;
    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;
    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;
    @Column(name = "category_id", nullable = false, updatable = false)
    private UUID categoryId;
    @Column(name = "reviewer_id", nullable = false, updatable = false)
    private UUID reviewerId;
    @Column(name = "review_version", nullable = false, updatable = false)
    private long version;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32, updatable = false)
    private Decision decision;
    @Column(name = "recorded_at", nullable = false, updatable = false)
    private Instant recordedAt;

    // The caller assigns the request UUID before persist. Never merge a new
    // append-only event into an existing row after the service's replay read.
    @Transient
    private boolean newEntity = true;

    @Override
    public UUID getId() { return requestId; }

    @Override
    public boolean isNew() { return newEntity; }

    @PostLoad
    @PostPersist
    private void markPersisted() { newEntity = false; }

    protected InternalCategoryReviewEvent() {}

    public InternalCategoryReviewEvent(UUID requestId, UUID merchantId, UUID storeId,
            UUID categoryId, UUID reviewerId, long version,
            Decision decision, Instant recordedAt) {
        if (version < 1 || version > 1_000_000_000_000L) {
            throw new IllegalArgumentException("Invalid internal category review version");
        }
        this.requestId = Objects.requireNonNull(requestId);
        this.merchantId = Objects.requireNonNull(merchantId);
        this.storeId = Objects.requireNonNull(storeId);
        this.categoryId = Objects.requireNonNull(categoryId);
        this.reviewerId = Objects.requireNonNull(reviewerId);
        this.version = version;
        this.decision = Objects.requireNonNull(decision);
        this.recordedAt = Objects.requireNonNull(recordedAt);
    }

    public UUID getRequestId() { return requestId; }
    public UUID getMerchantId() { return merchantId; }
    public UUID getStoreId() { return storeId; }
    public UUID getCategoryId() { return categoryId; }
    public UUID getReviewerId() { return reviewerId; }
    public long getVersion() { return version; }
    public Decision getDecision() { return decision; }
    public Instant getRecordedAt() { return recordedAt; }
}
