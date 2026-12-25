package com.fac.pos.catalog;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.catalog.entity.InternalCatalogBarcode;
import com.fac.pos.catalog.entity.InternalCatalogProduct;
import com.fac.pos.catalog.repository.InternalCatalogBarcodeRepository;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.repository.MerchantRepository;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** PostgreSQL 16 migration, tenant constraints and exact barcode regression. */
@Testcontainers
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false"
})
class InternalCatalogMasterIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired MerchantRepository merchants;
    @Autowired InternalCatalogProductRepository products;
    @Autowired InternalCatalogBarcodeRepository barcodes;

    private UUID merchant() {
        UUID id = UUID.randomUUID();
        merchants.saveAndFlush(new Merchant(
            id, "CAT-" + id.toString().substring(0, 8), "Catalog Test", Instant.now()));
        return id;
    }

    private InternalCatalogProduct product(UUID merchant, String sku) {
        return products.saveAndFlush(new InternalCatalogProduct(
            UUID.randomUUID(), merchant, sku, "Identity only", Instant.now()));
    }

    @Test
    void twoMerchantsCanUseSameExactLeadingZeroBarcode() {
        UUID m1 = merchant();
        UUID m2 = merchant();
        var one = product(m1, "SKU-1");
        var two = product(m2, "SKU-1");
        barcodes.saveAndFlush(new InternalCatalogBarcode(
            UUID.randomUUID(), m1, one.getId(), "00000123", Instant.now()));
        barcodes.saveAndFlush(new InternalCatalogBarcode(
            UUID.randomUUID(), m2, two.getId(), "00000123", Instant.now()));
        assertEquals(one.getId(), barcodes.findByMerchantIdAndBarcode(m1, "00000123")
            .orElseThrow().getProductId());
        assertEquals(two.getId(), barcodes.findByMerchantIdAndBarcode(m2, "00000123")
            .orElseThrow().getProductId());
        assertTrue(barcodes.findByMerchantIdAndBarcode(m1, "123").isEmpty());
        assertTrue(products.findByIdAndMerchantIdAndActiveTrue(one.getId(), m2).isEmpty());
    }

    @Test
    void databaseRejectsDuplicateSkuBarcodeAndCrossTenantProduct() {
        UUID m1 = merchant();
        UUID m2 = merchant();
        var product = product(m1, "SKU-1");
        assertThrows(DataIntegrityViolationException.class, () -> product(m1, "SKU-1"));
        barcodes.saveAndFlush(new InternalCatalogBarcode(
            UUID.randomUUID(), m1, product.getId(), "00000123", Instant.now()));
        assertThrows(DataIntegrityViolationException.class, () ->
            barcodes.saveAndFlush(new InternalCatalogBarcode(
                UUID.randomUUID(), m1, product.getId(), "00000123", Instant.now())));
        assertThrows(DataIntegrityViolationException.class, () ->
            barcodes.saveAndFlush(new InternalCatalogBarcode(
                UUID.randomUUID(), m2, product.getId(), "00000456", Instant.now())));
    }


    @Test
    void skuUniquenessIsExactAcrossAllMerchantRowsIncludingInactive() {
        UUID m1 = merchant(), m2 = merchant();
        var first = product(m1, "SKU-01");
        var otherCase = product(m1, "sku-01");
        var otherZero = product(m1, "SKU-1");
        var otherMerchant = product(m2, "SKU-01");
        assertEquals(4, java.util.Set.of(first.getId(), otherCase.getId(), otherZero.getId(), otherMerchant.getId()).size());
        first.disable(Instant.now().plusSeconds(1));
        products.saveAndFlush(first);
        assertThrows(DataIntegrityViolationException.class, () -> product(m1, "SKU-01"));
    }

    @Test
    void literalSearchNeverLeaksCrossMerchantOrDisabledProducts() {
        UUID m1 = merchant();
        UUID m2 = merchant();
        var matching = products.saveAndFlush(new InternalCatalogProduct(
            UUID.randomUUID(), m1, "SKU-ALPHA", "Fresh apple", Instant.now()));
        var otherMerchant = products.saveAndFlush(new InternalCatalogProduct(
            UUID.randomUUID(), m2, "SKU-ALPHA", "Fresh apple", Instant.now()));
        var disabled = products.saveAndFlush(new InternalCatalogProduct(
            UUID.randomUUID(), m1, "SKU-DISABLED", "Fresh apple", Instant.now()));
        disabled.disable(Instant.now());
        products.saveAndFlush(disabled);
        barcodes.saveAndFlush(new InternalCatalogBarcode(
            UUID.randomUUID(), m1, matching.getId(), "00000123", Instant.now()));
        barcodes.saveAndFlush(new InternalCatalogBarcode(
            UUID.randomUUID(), m2, otherMerchant.getId(), "00000999", Instant.now()));
        var paging = org.springframework.data.domain.PageRequest.of(0, 20,
            org.springframework.data.domain.Sort.by("createdAt", "id"));
        var byDescription = products.searchActiveMerchantIdentity(m1, "apple", paging);
        assertEquals(1, byDescription.getContent().size());
        assertEquals(matching.getId(), byDescription.getContent().get(0).getId());
        var bySku = products.searchActiveMerchantIdentity(m1, "alpha", paging);
        assertEquals(1, bySku.getContent().size());
        assertEquals(matching.getId(), bySku.getContent().get(0).getId());
        var byExactBarcode = products.searchActiveMerchantIdentity(m1, "00000123", paging);
        assertEquals(1, byExactBarcode.getContent().size());
        assertEquals(matching.getId(), byExactBarcode.getContent().get(0).getId());
        assertTrue(products.searchActiveMerchantIdentity(m1, "123", paging)
            .getContent().isEmpty());
        assertTrue(products.searchActiveMerchantIdentity(m1, "00000999", paging)
            .getContent().isEmpty());
    }

    @Test
    void databaseRejectsInvalidBarcodeCharacters() {
        UUID m = merchant();
        var p = product(m, "SKU-1");
        assertThrows(DataIntegrityViolationException.class, () ->
            barcodes.saveAndFlush(new InternalCatalogBarcode(
                UUID.randomUUID(), m, p.getId(), "ABC 123", Instant.now())));
    }
}
