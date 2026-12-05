package com.fac.pos.sourcing.repository;

import com.fac.pos.sourcing.entity.SourcePolicyProposal;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Status;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;

/** Exact merchant/store scoped history only, no active-policy resolver. */
public interface SourcePolicyProposalRepository
        extends JpaRepository<SourcePolicyProposal, UUID> {
    Optional<SourcePolicyProposal> findByIdAndMerchantIdAndStoreIdAndStatus(
        UUID id, UUID merchantId, UUID storeId, Status status);

    Slice<SourcePolicyProposal> findByMerchantIdAndStoreIdAndCapabilityAndStatus(
        UUID merchantId, UUID storeId, Capability capability,
        Status status, Pageable pageable);
}
