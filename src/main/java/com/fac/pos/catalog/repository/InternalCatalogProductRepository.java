package com.fac.pos.catalog.repository;

import com.fac.pos.catalog.entity.InternalCatalogProduct;
import java.util.Optional;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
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

    /** One bounded, tenant-scoped identity read for a category proposal page. */
    List<InternalCatalogProduct> findByMerchantIdAndIdInAndActiveTrue(
        UUID merchantId, List<UUID> productIds);

    /** Literal substring SKU/description and exact barcode alias, strictly tenant scoped. */
    @Query("""
        select p from InternalCatalogProduct p
        where p.merchantId = :merchantId and p.active = true
          and (locate(lower(:query), lower(p.sku)) > 0
            or locate(lower(:query), lower(p.description)) > 0
            or exists (select b.id from InternalCatalogBarcode b
                where b.merchantId = :merchantId and b.productId = p.id
                  and b.barcode = :query))
        """)
    Slice<InternalCatalogProduct> searchActiveMerchantIdentity(
        @Param("merchantId") UUID merchantId, @Param("query") String query,
        Pageable pageable);
}
