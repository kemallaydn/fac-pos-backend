package com.fac.pos.pricing.repository;

import com.fac.pos.pricing.entity.InternalPricePolicyIntegrityFinding;
import com.fac.pos.pricing.entity.InternalPricePolicyIntegrityFinding.Status;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Scoped independent digest-only audit; never an approved tax/price resolver. */
public interface InternalPricePolicyIntegrityFindingRepository
        extends JpaRepository<InternalPricePolicyIntegrityFinding, UUID> {
    Optional<InternalPricePolicyIntegrityFinding> findByIdAndMerchantIdAndStoreIdAndStatus(
        UUID id, UUID merchantId, UUID storeId, Status status);
}
