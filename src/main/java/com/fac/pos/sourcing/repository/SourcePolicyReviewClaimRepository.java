package com.fac.pos.sourcing.repository;

import com.fac.pos.sourcing.entity.SourcePolicyReviewClaim;
import com.fac.pos.sourcing.entity.SourcePolicyReviewClaim.Status;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Exact tenant/store-scoped access only; never used as active source authority. */
public interface SourcePolicyReviewClaimRepository
        extends JpaRepository<SourcePolicyReviewClaim, UUID> {
    Optional<SourcePolicyReviewClaim> findByIdAndMerchantIdAndStoreIdAndStatus(
        UUID id, UUID merchantId, UUID storeId, Status status);
}
