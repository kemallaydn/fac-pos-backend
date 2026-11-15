package com.fac.pos.store.repository;

import com.fac.pos.store.entity.Store;
import com.fac.pos.store.entity.StoreStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StoreRepository extends JpaRepository<Store, UUID> {
    Optional<Store> findByIdAndMerchantIdAndStatus(UUID id, UUID merchantId, StoreStatus status);
}
