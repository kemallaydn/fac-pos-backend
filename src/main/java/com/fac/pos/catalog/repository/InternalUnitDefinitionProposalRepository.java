package com.fac.pos.catalog.repository;

import com.fac.pos.catalog.entity.InternalUnitDefinitionProposal;
import com.fac.pos.catalog.entity.InternalUnitDefinitionProposal.Status;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;

/** Only tenant-filtered reads belong in the proposal service. */
public interface InternalUnitDefinitionProposalRepository
        extends JpaRepository<InternalUnitDefinitionProposal, UUID> {
    Optional<InternalUnitDefinitionProposal> findByIdAndMerchantIdAndStatus(
        UUID id, UUID merchantId, Status status);

    Slice<InternalUnitDefinitionProposal> findByMerchantIdAndStatus(
        UUID merchantId, Status status, Pageable pageable);
}
