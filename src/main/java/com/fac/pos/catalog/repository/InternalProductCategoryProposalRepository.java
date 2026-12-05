package com.fac.pos.catalog.repository;

import com.fac.pos.catalog.entity.InternalProductCategoryProposal;
import com.fac.pos.catalog.entity.InternalProductCategoryProposal.Status;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;

/** Merchant AND product scoped immutable mapping history. */
public interface InternalProductCategoryProposalRepository
        extends JpaRepository<InternalProductCategoryProposal, UUID> {
    Slice<InternalProductCategoryProposal> findByMerchantIdAndProductIdAndStatus(
        UUID merchantId, UUID productId, Status status, Pageable pageable);
}
