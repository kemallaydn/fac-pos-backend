package com.fac.pos.sales.repository;

import com.fac.pos.sales.entity.SaleIdempotencyKey;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Conflict-safe PostgreSQL insertion. A competing transaction waits for the
 * original unique-key insert; READ COMMITTED can then read the committed row.
 * Avoid catching DataIntegrityViolationException in an already-aborted TX.
 */
public interface SaleIdempotencyKeyRepository extends JpaRepository<SaleIdempotencyKey, UUID> {
    Optional<SaleIdempotencyKey> findByMerchantIdAndClientTransactionId(
        UUID merchantId, UUID clientTransactionId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
        INSERT INTO pos_sale_idempotency_keys
          (id, merchant_id, store_id, terminal_id, client_transaction_id,
           payload_sha256, created_by_user_id, state, created_at, updated_at)
        VALUES (:id, :merchantId, :storeId, :terminalId, :clientTransactionId,
                :payloadSha256, :userId, 'RESERVED', :createdAt, :createdAt)
        ON CONFLICT (merchant_id, client_transaction_id) DO NOTHING
        """, nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id,
        @Param("merchantId") UUID merchantId,
        @Param("storeId") UUID storeId,
        @Param("terminalId") UUID terminalId,
        @Param("clientTransactionId") UUID clientTransactionId,
        @Param("payloadSha256") String payloadSha256,
        @Param("userId") UUID userId,
        @Param("createdAt") Instant createdAt);
}
