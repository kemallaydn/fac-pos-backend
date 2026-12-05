package com.fac.pos.catalog.repository;

import com.fac.pos.catalog.entity.InternalCategoryProposal;
import com.fac.pos.catalog.entity.InternalCategoryProposal.Status;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;

/** Merchant-filtered category proposals; no cross-tenant repository read path. */
public interface InternalCategoryProposalRepository
        extends JpaRepository<InternalCategoryProposal, UUID> {
    Optional<InternalCategoryProposal> findByIdAndMerchantIdAndStatus(
        UUID id, UUID merchantId, Status status);

    Slice<InternalCategoryProposal> findByMerchantIdAndStatus(
        UUID merchantId, Status status, Pageable pageable);
}
