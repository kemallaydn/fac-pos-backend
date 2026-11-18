package com.fac.pos.synchronization.repository;

import com.fac.pos.synchronization.entity.SaleProviderReferenceBinding;
import com.fac.pos.synchronization.port.ProviderReferenceAttestation.Kind;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Immutable first-writer-wins INSERT, never an update to provider evidence. */
public interface SaleProviderReferenceBindingRepository
        extends JpaRepository<SaleProviderReferenceBinding, UUID> {

    Optional<SaleProviderReferenceBinding> findByMerchantIdAndSaleKeyIdAndProviderKind(
        UUID merchantId, UUID saleKeyId, Kind kind);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
        INSERT INTO pos_sale_provider_reference_bindings
          (id, merchant_id, store_id, terminal_id, sale_key_id,
           provider_kind, provider_issuer, reference_hmac_sha256, evidence_sha256,
           verified_at, registered_by_user_id, created_at)
        VALUES (:id, :merchantId, :storeId, :terminalId, :saleKeyId,
                :kind, :issuer, :referenceHmacSha256, :evidenceSha256,
                :verifiedAt, :userId, :createdAt)
        ON CONFLICT (merchant_id, sale_key_id, provider_kind) DO NOTHING
        """, nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id,
        @Param("merchantId") UUID merchantId,
        @Param("storeId") UUID storeId,
        @Param("terminalId") UUID terminalId,
        @Param("saleKeyId") UUID saleKeyId,
        @Param("kind") String kind,
        @Param("issuer") String issuer,
        @Param("referenceHmacSha256") String referenceHmacSha256,
        @Param("evidenceSha256") String evidenceSha256,
        @Param("verifiedAt") Instant verifiedAt,
        @Param("userId") UUID userId,
        @Param("createdAt") Instant createdAt);
}
