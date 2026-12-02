package com.fac.pos.pricing.repository;

import com.fac.pos.pricing.entity.InternalPricePolicyEvidenceSubmission;
import com.fac.pos.pricing.entity.InternalPricePolicyEvidenceSubmission.Status;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Tenant/store-scoped evidence claim history; NOT a trusted policy resolver. */
public interface InternalPricePolicyEvidenceSubmissionRepository
        extends JpaRepository<InternalPricePolicyEvidenceSubmission, UUID> {
    Optional<InternalPricePolicyEvidenceSubmission> findByIdAndMerchantIdAndStoreIdAndStatus(
        UUID id, UUID merchantId, UUID storeId, Status status);
}
