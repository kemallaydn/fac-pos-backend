package com.fac.pos.inventory.repository;

import com.fac.pos.inventory.entity.InternalStockCountProposal;
import com.fac.pos.inventory.entity.InternalStockCountProposal.Status;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;

/** All observation reads must include the authenticated merchant AND store. */
public interface InternalStockCountProposalRepository
        extends JpaRepository<InternalStockCountProposal, UUID> {
    Optional<InternalStockCountProposal> findByIdAndMerchantIdAndStoreIdAndStatus(
        UUID id, UUID merchantId, UUID storeId, Status status);

    Slice<InternalStockCountProposal> findByMerchantIdAndStoreIdAndProductIdAndUnitProposalIdAndStatus(
        UUID merchantId, UUID storeId, UUID productId, UUID unitProposalId,
        Status status, Pageable pageable);

    Slice<InternalStockCountProposal> findByMerchantIdAndStoreIdAndStatus(
        UUID merchantId, UUID storeId, Status status, Pageable pageable);
}
