package com.fac.pos.pricing.repository;

import com.fac.pos.pricing.entity.InternalPriceReviewProposal;
import com.fac.pos.pricing.entity.InternalPriceReviewProposal.State;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Scoped review history only. Never inject into a sale price or quote resolver. */
public interface InternalPriceReviewProposalRepository
        extends JpaRepository<InternalPriceReviewProposal, UUID> {
    Optional<InternalPriceReviewProposal> findByIdAndMerchantIdAndStoreIdAndState(
        UUID id, UUID merchantId, UUID storeId, State state);
}
