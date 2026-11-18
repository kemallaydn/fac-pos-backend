package com.fac.pos.synchronization.repository;

import com.fac.pos.synchronization.entity.SaleSyncOutbox;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SaleSyncOutboxRepository extends JpaRepository<SaleSyncOutbox, UUID> {
    Optional<SaleSyncOutbox> findByMerchantIdAndReconciliationCaseIdAndEventType(
        UUID merchantId, UUID reconciliationCaseId, SaleSyncOutbox.EventType eventType);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
        INSERT INTO pos_sale_sync_outbox
          (id, merchant_id, store_id, terminal_id, reconciliation_case_id,
           event_type, delivery_state, created_at)
        VALUES (:id, :merchantId, :storeId, :terminalId, :caseId,
                'RECONCILIATION_REQUESTED', 'PENDING', :createdAt)
        ON CONFLICT (merchant_id, reconciliation_case_id, event_type) DO NOTHING
        """, nativeQuery = true)
    int insertPendingIfAbsent(@Param("id") UUID id,
        @Param("merchantId") UUID merchantId,
        @Param("storeId") UUID storeId,
        @Param("terminalId") UUID terminalId,
        @Param("caseId") UUID caseId,
        @Param("createdAt") Instant createdAt);
}
