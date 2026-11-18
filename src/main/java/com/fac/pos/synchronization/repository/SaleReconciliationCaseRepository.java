package com.fac.pos.synchronization.repository;

import com.fac.pos.synchronization.entity.SaleReconciliationCase;
import java.time.Instant;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** First-writer-wins case creation under PostgreSQL UNIQUE constraints. */
public interface SaleReconciliationCaseRepository extends JpaRepository<SaleReconciliationCase, UUID> {
    Optional<SaleReconciliationCase> findByMerchantIdAndSaleKeyId(UUID merchantId, UUID saleKeyId);
    Optional<SaleReconciliationCase> findByMerchantIdAndStoreIdAndId(
        UUID merchantId, UUID storeId, UUID id);

    Slice<SaleReconciliationCase> findByMerchantIdAndStoreIdAndStatus(
        UUID merchantId, UUID storeId, SaleReconciliationCase.Status status, Pageable pageable);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
        INSERT INTO pos_sale_reconciliation_cases
          (id, merchant_id, store_id, terminal_id, sale_key_id,
           opened_by_user_id, reason_code, status, created_at)
        VALUES (:id, :merchantId, :storeId, :terminalId, :saleKeyId,
                :actorId, :reason, 'OPEN', :createdAt)
        ON CONFLICT (merchant_id, sale_key_id) DO NOTHING
        """, nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id,
        @Param("merchantId") UUID merchantId,
        @Param("storeId") UUID storeId,
        @Param("terminalId") UUID terminalId,
        @Param("saleKeyId") UUID saleKeyId,
        @Param("actorId") UUID actorId,
        @Param("reason") String reason,
        @Param("createdAt") Instant createdAt);
}
