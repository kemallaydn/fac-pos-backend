package com.fac.pos.catalog.repository;

import com.fac.pos.catalog.entity.InternalUnitConversionCandidate;
import com.fac.pos.catalog.entity.InternalUnitConversionCandidate.Status;
import java.util.Optional;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InternalUnitConversionCandidateRepository
        extends JpaRepository<InternalUnitConversionCandidate, UUID> {
    Optional<InternalUnitConversionCandidate> findByIdAndMerchantIdAndStatus(
        UUID id, UUID merchantId, Status status);
    Slice<InternalUnitConversionCandidate> findByMerchantIdAndStatus(
        UUID merchantId, Status status, Pageable pageable);
    List<InternalUnitConversionCandidate> findTop2001ByMerchantIdAndStatusOrderByIdAsc(
        UUID merchantId, Status status);
    boolean existsByMerchantIdAndLowerUnitIdAndUpperUnitId(
        UUID merchantId, UUID lowerUnitId, UUID upperUnitId);
}
