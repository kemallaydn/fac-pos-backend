package com.fac.pos.sourcing.repository;

import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission;
import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission.Status;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;

/** Exact tenant/store/proposal filtering; no active source lookup. */
public interface ExternalProviderEvidenceSubmissionRepository
        extends JpaRepository<ExternalProviderEvidenceSubmission, UUID> {
    Optional<ExternalProviderEvidenceSubmission> findByIdAndMerchantIdAndStoreIdAndStatus(
        UUID id, UUID merchantId, UUID storeId, Status status);

    Slice<ExternalProviderEvidenceSubmission> findByMerchantIdAndStoreIdAndProposalIdAndStatus(
        UUID merchantId, UUID storeId, UUID proposalId, Status status, Pageable pageable);
}
