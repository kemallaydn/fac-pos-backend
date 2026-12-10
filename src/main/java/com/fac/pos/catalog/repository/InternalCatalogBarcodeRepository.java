package com.fac.pos.catalog.repository;

import com.fac.pos.catalog.entity.InternalCatalogBarcode;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Barcode identity belongs to exactly one product within a merchant. */
public interface InternalCatalogBarcodeRepository
        extends JpaRepository<InternalCatalogBarcode, UUID> {
    Optional<InternalCatalogBarcode> findByMerchantIdAndBarcode(
        UUID merchantId, String barcode);

    long countByMerchantIdAndProductId(UUID merchantId, UUID productId);

    /** Bounded scoped alias read; callers must reject the overflow witness row. */
    List<InternalCatalogBarcode> findByMerchantIdAndProductIdInOrderByBarcodeAsc(
        UUID merchantId, Collection<UUID> productIds, Pageable pageable);
}
