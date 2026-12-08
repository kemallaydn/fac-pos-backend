package com.fac.pos.catalog.repository;

import com.fac.pos.catalog.entity.InternalProductCategoryProposal;
import com.fac.pos.catalog.entity.InternalProductCategoryProposal.Status;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;

/** Merchant AND product scoped immutable mapping history. */
public interface InternalProductCategoryProposalRepository
        extends JpaRepository<InternalProductCategoryProposal, UUID> {
    Slice<InternalProductCategoryProposal> findByMerchantIdAndProductIdAndStatus(
        UUID merchantId, UUID productId, Status status, Pageable pageable);

    /**
     * Bound merchant and category, exclude disabled product identities BEFORE pagination.
     * A proposal is never a published cashier product/category relationship.
     */
    @Query("""
        select link from InternalProductCategoryProposal link
        where link.merchantId = :merchantId and link.categoryId = :categoryId
          and link.status = :status
          and exists (
            select product.id from InternalCatalogProduct product
            where product.id = link.productId
              and product.merchantId = link.merchantId
              and product.active = true)
        """)
    Slice<InternalProductCategoryProposal> findActiveProductHistoryForCategory(
        @Param("merchantId") UUID merchantId, @Param("categoryId") UUID categoryId,
        @Param("status") Status status, Pageable pageable);
}
