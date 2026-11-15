package com.fac.pos.authorization.repository;

import com.fac.pos.authorization.entity.StoreAssignment;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StoreAssignmentRepository extends JpaRepository<StoreAssignment, UUID> {
    boolean existsByMerchantIdAndStoreIdAndUserIdAndActiveTrue(
        UUID merchantId, UUID storeId, UUID userId);
}
