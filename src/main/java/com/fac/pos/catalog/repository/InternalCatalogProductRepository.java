package com.fac.pos.catalog.repository;

import com.fac.pos.catalog.entity.InternalCatalogProduct;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Only scoped read methods may be used by the catalog application service. */
public interface InternalCatalogProductRepository
        extends JpaRepository<InternalCatalogProduct, UUID> {
    Optional<InternalCatalogProduct> findByIdAndMerchantIdAndActiveTrue(
        UUID id, UUID merchantId);

    /** Page only currently active products; sort supplied by the trusted service. */
    Slice<InternalCatalogProduct> findByMerchantIdAndActiveTrue(
        UUID merchantId, Pageable pageable);
}
