package com.fac.pos.authorization.repository;

import com.fac.pos.authorization.entity.MerchantMembership;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MerchantMembershipRepository extends JpaRepository<MerchantMembership, UUID> {
    Optional<MerchantMembership> findByMerchantIdAndUserIdAndActiveTrue(UUID merchantId, UUID userId);
}
