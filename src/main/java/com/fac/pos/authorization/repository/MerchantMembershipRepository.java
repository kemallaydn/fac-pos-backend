package com.fac.pos.authorization.repository;

import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.entity.MerchantRole;
import java.util.Optional;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MerchantMembershipRepository extends JpaRepository<MerchantMembership, UUID> {
    List<MerchantMembership> findAllByUserIdAndActiveTrue(UUID userId);
    /** Read-only OWNER roster: bounded results and stable opaque UUID cursor. */
    List<MerchantMembership> findByMerchantIdAndActiveTrueOrderByUserIdAsc(
        UUID merchantId, Pageable pageable);
    List<MerchantMembership> findByMerchantIdAndActiveTrueAndUserIdGreaterThanOrderByUserIdAsc(
        UUID merchantId, UUID afterUserId, Pageable pageable);
    Optional<MerchantMembership> findByMerchantIdAndUserIdAndActiveTrue(UUID merchantId, UUID userId);
    Optional<MerchantMembership> findByMerchantIdAndUserId(UUID merchantId, UUID userId);
    long countByMerchantIdAndRoleAndActiveTrue(UUID merchantId, MerchantRole role);
}
