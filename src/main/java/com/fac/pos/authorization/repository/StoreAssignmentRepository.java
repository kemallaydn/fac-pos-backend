package com.fac.pos.authorization.repository;

import com.fac.pos.authorization.entity.StoreAssignment;
import java.util.UUID;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StoreAssignmentRepository extends JpaRepository<StoreAssignment, UUID> {
    /** Batch only same-merchant active assignments for the requested roster page. */
    List<StoreAssignment> findAllByMerchantIdAndUserIdInAndActiveTrue(
        UUID merchantId, Collection<UUID> userIds);

    boolean existsByMerchantIdAndStoreIdAndUserIdAndActiveTrue(
        UUID merchantId, UUID storeId, UUID userId);
}
