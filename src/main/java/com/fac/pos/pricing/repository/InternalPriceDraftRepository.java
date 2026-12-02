package com.fac.pos.pricing.repository;

import com.fac.pos.pricing.entity.InternalPriceDraft;
import com.fac.pos.pricing.entity.InternalPriceDraft.State;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Use only tenant + store scoped reads after authorization; no checkout port. */
public interface InternalPriceDraftRepository extends JpaRepository<InternalPriceDraft, UUID> {
    Optional<InternalPriceDraft> findByIdAndMerchantIdAndStoreIdAndState(
        UUID id, UUID merchantId, UUID storeId, State state);
}
