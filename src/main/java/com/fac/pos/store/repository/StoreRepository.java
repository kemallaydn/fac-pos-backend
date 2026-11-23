package com.fac.pos.store.repository;

import com.fac.pos.store.entity.Store;
import com.fac.pos.store.entity.StoreStatus;
import java.util.Collection;
import java.util.Optional;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StoreRepository extends JpaRepository<Store, UUID> {
    Optional<Store> findByIdAndMerchantIdAndStatus(UUID id, UUID merchantId, StoreStatus status);
    List<Store> findAllByMerchantIdAndStatus(UUID merchantId, StoreStatus status);
    /** Roster batches only stores referred to by active assignments on its page. */
    List<Store> findAllByMerchantIdAndIdInAndStatus(
        UUID merchantId, Collection<UUID> ids, StoreStatus status);

    @Query("""
        select s from Store s where s.merchantId = :merchantId and s.status = :status
          and exists (
              select a.id from StoreAssignment a
              where a.merchantId = s.merchantId and a.storeId = s.id
                and a.userId = :userId and a.active = true
          )
        """)
    List<Store> findActiveAssignedStores(
        @Param("merchantId") UUID merchantId,
        @Param("userId") UUID userId,
        @Param("status") StoreStatus status);
}
