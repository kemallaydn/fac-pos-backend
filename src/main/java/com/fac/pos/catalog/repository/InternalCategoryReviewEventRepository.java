package com.fac.pos.catalog.repository;

import com.fac.pos.catalog.entity.InternalCategoryReviewEvent;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;

/** Exact merchant/category tenant scope; no unscoped application read route. */
public interface InternalCategoryReviewEventRepository
        extends JpaRepository<InternalCategoryReviewEvent, UUID> {
    Optional<InternalCategoryReviewEvent> findByRequestIdAndMerchantId(
        UUID requestId, UUID merchantId);

    Optional<InternalCategoryReviewEvent> findByRequestIdAndMerchantIdAndStoreIdAndCategoryIdAndReviewerId(
        UUID requestId, UUID merchantId, UUID storeId, UUID categoryId, UUID reviewerId);

    Optional<InternalCategoryReviewEvent>
        findTopByMerchantIdAndCategoryIdOrderByVersionDesc(UUID merchantId, UUID categoryId);

    Slice<InternalCategoryReviewEvent> findByMerchantIdAndCategoryId(
        UUID merchantId, UUID categoryId, Pageable pageable);
}
