package com.fac.pos.contract;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fac.pos.system.SystemController;
import com.fac.pos.sales.controller.SaleRecoveryStatusController;
import com.fac.pos.reporting.controller.DaySalesReportController;
import com.fac.pos.sales.controller.FinancialActionReviewController;
import com.fac.pos.synchronization.controller.ReconciliationReviewController;
import com.fac.pos.catalog.controller.CatalogLookupController;
import com.fac.pos.catalog.controller.InternalCatalogAdminController;
import com.fac.pos.catalog.controller.InternalCatalogIdentityLookupController;
import com.fac.pos.catalog.controller.InternalCategoryProposalReadController;
import com.fac.pos.catalog.controller.InternalCategoryProposalWriteController;
import com.fac.pos.catalog.controller.InternalCategoryOwnerReviewController;
import com.fac.pos.inventory.controller.InternalStockCountProposalReadController;
import com.fac.pos.inventory.controller.InternalStockCountProposalWriteController;
import com.fac.pos.catalog.controller.InternalUnitProposalReadController;
import com.fac.pos.catalog.controller.InternalUnitConversionProposalReadController;
import com.fac.pos.catalog.controller.InternalUnitProposalWriteController;
import com.fac.pos.pricing.controller.InternalPriceReviewReadinessController;
import com.fac.pos.catalog.controller.InternalCatalogMutationController;
import com.fac.pos.pricing.controller.InternalPriceDraftAdminController;
import com.fac.pos.drafts.controller.IdentityDraftController;
import com.fac.pos.authorization.controller.OperatorRosterController;
import com.fac.pos.audit.controller.OwnerAuditHistoryController;
import java.time.Instant;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import com.fac.pos.terminal.controller.EligibleTerminalController;
import java.util.UUID;
import com.fac.pos.authorization.controller.CurrentPosContextController;
import com.fac.pos.identity.controller.PosPasswordSessionController;
import com.fac.pos.identity.dto.request.PosPasswordLoginRequest;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import com.fac.pos.user.controller.CurrentPosUserController;
import java.io.InputStream;
import java.util.Map;
import java.util.Set;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/**
 * A generated mobile client must only advertise HTTP methods actually shipped.
 * Future schemas are explicitly non-binding and must not become public routes.
 */
class OpenApiV1ContractTest {
    private Map<?, ?> contract() {
        try (InputStream input = getClass().getResourceAsStream("/contracts/openapi/fac-pos-v1.yaml")) {
            assertNotNull(input, "Published OpenAPI file missing from resources");
            return new Yaml().load(input);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void reportAndReconciliationSchemasRemainDistinctAndComplete() {
        var schemas=map(map(contract().get("components")).get("schemas"));
        var amount=map(schemas.get("NonnegativeLongString"));
        assertEquals("string",amount.get("type"));
        assertEquals("^(0|[1-9][0-9]{0,18})$",amount.get("pattern"));
        var fields=map(map(schemas.get("DaySalesCurrencyTotals")).get("properties"));
        assertEquals(Set.of("currency","minorDigits","completedCount","pendingCount","reconciliationCount",
            "completedNetMinor","completedTaxMinor","completedGrossMinor","completedCashMinor","completedCardMinor",
            "pendingConfirmedMinor","reconciliationConfirmedMinor","unresolvedRequestedMinor"),fields.keySet());
        assertEquals(Set.of("sales","refunds","cashFunding"),
            map(map(schemas.get("DaySalesCashReport")).get("properties")).keySet());
        assertEquals(Set.of("currency","minorDigits","bucket","recordedCount","missingCount",
            "recordedAppliedMinor","missingAppliedMinor","recordedReceivedMinor","recordedChangeMinor","detailComplete"),
            map(map(schemas.get("DayCashCurrencyTotals")).get("properties")).keySet());
        assertTrue(map(map(schemas.get("ReconciliationReviewPage")).get("properties")).containsKey("entries"));
    }

    @Test
    void declaresOnlyShippedGetAndStagingSessionEndpoints() {
        Map<?, ?> spec = contract();
        assertEquals("3.1.0", spec.get("openapi"));
        Map<?, ?> paths = map(spec.get("paths"));
        assertEquals(Set.of(
            "/api/v1/system/ping", "/api/v1/auth/me", "/api/v1/auth/context",
            "/api/v1/auth/password-login", "/api/v1/auth/logout",
            "/api/v1/catalog/items/lookup", "/api/v1/internal-catalog/items/lookup",
            "/api/v1/internal-catalog/items/search",
            "/api/v1/internal-catalog/products",
            "/api/v1/internal-category-proposals",
            "/api/v1/internal-category-proposals/products/{productId}",
            "/api/v1/internal-category-proposals/{categoryId}/products",
            "/api/v1/internal-category-proposals/{categoryId}/reviews",
            "/api/v1/internal-category-proposals/{categoryId}/reviews/{requestId}",
            "/api/v1/internal-category-proposals/{categoryId}/reviews/readiness",
            "/api/v1/internal-stock-count-proposals",
            "/api/v1/internal-stock-count-proposals/{id}",
            "/api/v1/internal-stock-count-proposals/compare",
            "/api/v1/internal-unit-proposals",
            "/api/v1/internal-unit-proposals/{id}",
            "/api/v1/internal-unit-conversion-proposals",
            "/api/v1/internal-unit-conversion-proposals/{id}",
            "/api/v1/internal-catalog/products/{productId}",
            "/api/v1/internal-catalog/products/{productId}/barcodes",
            "/api/v1/internal-catalog/products/{productId}/disable",
            "/api/v1/internal-price-drafts",
            "/api/v1/internal-price-drafts/{draftId}",
            "/api/v1/internal-price-reviews/{proposalId}/readiness",
            "/api/v1/terminals/eligible",
            "/api/v1/merchants/{merchantId}/operators",
            "/api/v1/merchants/{merchantId}/audit-events",
            "/api/v1/reconciliation/open-cases", "/api/v1/reports/day-sales", "/api/v1/reports/day-sales-with-refunds", "/api/v1/reports/day-sales-with-refunds-and-cash", "/api/v1/financial-actions/pending", "/api/v1/financial-actions/pending/{requestId}", "/api/v1/financial-actions/pending/{requestId}/reject", "/api/v1/financial-actions/pending/{requestId}/status", "/api/v1/financial-actions/history", "/api/v1/sale-recovery/status", "/api/v1/sale-recovery/reconciliation", "/api/v1/sale-recovery/evidence", "/api/v1/sale-recovery/review-requests", "/api/v1/sale-recovery/review-requests/{requestId}", "/api/v1/sale-recovery/review-requests/{requestId}/submit",
            "/api/v1/identity-drafts", "/api/v1/identity-drafts/{id}",
            "/api/v1/identity-drafts/recent"), paths.keySet());
        for (String path : Set.of("/api/v1/system/ping", "/api/v1/auth/me", "/api/v1/auth/context",
                "/api/v1/catalog/items/lookup", "/api/v1/internal-catalog/items/lookup",
                "/api/v1/terminals/eligible",
                "/api/v1/internal-stock-count-proposals/{id}",
            "/api/v1/internal-stock-count-proposals/compare",
                "/api/v1/internal-unit-proposals/{id}",
                "/api/v1/merchants/{merchantId}/operators",
                "/api/v1/merchants/{merchantId}/audit-events", "/api/v1/reconciliation/open-cases", "/api/v1/reports/day-sales", "/api/v1/reports/day-sales-with-refunds", "/api/v1/reports/day-sales-with-refunds-and-cash", "/api/v1/financial-actions/pending", "/api/v1/financial-actions/pending/{requestId}", "/api/v1/financial-actions/pending/{requestId}/status", "/api/v1/financial-actions/history", "/api/v1/sale-recovery/status", "/api/v1/sale-recovery/reconciliation", "/api/v1/sale-recovery/evidence", "/api/v1/sale-recovery/review-requests", "/api/v1/sale-recovery/review-requests/{requestId}")) {
            Map<?, ?> operations = map(paths.get(path));
            assertEquals(Set.of("get"), operations.keySet());
            assertTrue(map(map(operations.get("get")).get("responses")).containsKey("200"));
        }
        Map<?, ?> internalSearch = map(map(paths
            .get("/api/v1/internal-catalog/items/search")).get("get"));
        assertEquals("fac.pos.catalog.internal-master-enabled",
            internalSearch.get("x-fac-feature-flag"));
        assertEquals(6, ((java.util.List<?>) internalSearch.get("parameters")).size());
        assertTrue(map(internalSearch.get("responses")).containsKey("200"));
        Map<?, ?> searchPage = map(map(map(contract().get("components"))
            .get("schemas")).get("InternalCatalogIdentitySearchPage"));
        assertEquals(Boolean.FALSE, searchPage.get("additionalProperties"));
        assertEquals(java.util.Set.of("merchantId", "storeId", "page", "limit",
            "hasNext", "products"),
            map(searchPage.get("properties")).keySet());
        Map<?, ?> searchProduct = map(map(map(contract().get("components"))
            .get("schemas")).get("InternalCatalogIdentitySearchProduct"));
        assertEquals(Boolean.FALSE, searchProduct.get("additionalProperties"));
        assertEquals(java.util.Set.of("id", "sku", "description", "barcodes"),
            map(searchProduct.get("properties")).keySet());
        Map<?, ?> internalLookup = map(map(paths
            .get("/api/v1/internal-catalog/items/lookup")).get("get"));
        assertEquals("fac.pos.catalog.internal-master-enabled",
            internalLookup.get("x-fac-feature-flag"));
        assertEquals(4, ((java.util.List<?>) internalLookup.get("parameters")).size());
        assertTrue(map(internalLookup.get("responses")).containsKey("200"));
        Map<?, ?> internalLookupSchema = map(map(map(contract().get("components"))
            .get("schemas")).get("InternalCatalogIdentityLookupResult"));
        assertEquals(Boolean.FALSE, internalLookupSchema.get("additionalProperties"));
        assertEquals(java.util.List.of("FOUND", "NOT_FOUND"),
            map(map(internalLookupSchema.get("properties")).get("status")).get("enum"));
        assertFalse(map(internalLookupSchema.get("properties")).containsKey("price"));
        assertFalse(map(internalLookupSchema.get("properties")).containsKey("stock"));
        Map<?, ?> unitOps = map(paths.get("/api/v1/internal-unit-proposals"));
        assertEquals(Set.of("get", "post"), unitOps.keySet());
        Map<?, ?> unitRead = map(unitOps.get("get"));
        Map<?, ?> unitWrite = map(unitOps.get("post"));
        assertEquals("fac.pos.catalog.internal-unit-proposal-enabled",
            unitRead.get("x-fac-feature-flag"));
        assertEquals("fac.pos.catalog.internal-unit-proposal-enabled",
            unitWrite.get("x-fac-feature-flag"));
        assertTrue(map(unitRead.get("responses")).containsKey("200"));
        assertTrue(map(unitWrite.get("responses")).containsKey("201"));
        assertTrue(map(unitWrite.get("responses")).containsKey("409"));
        Map<?, ?> unitCreateSchema = map(map(map(map(unitWrite.get("requestBody"))
            .get("content")).get("application/json")).get("schema"));
        assertEquals(Boolean.FALSE, unitCreateSchema.get("additionalProperties"));
        assertEquals(Set.of("merchantId", "storeId", "unitCode", "dimension",
            "proposedFractionalDigits"),
            Set.copyOf((java.util.List<?>) unitCreateSchema.get("required")));
        Map<?, ?> unitDetailRead = map(map(paths
            .get("/api/v1/internal-unit-proposals/{id}")).get("get"));
        assertEquals("fac.pos.catalog.internal-unit-proposal-enabled",
            unitDetailRead.get("x-fac-feature-flag"));
        assertTrue(map(unitDetailRead.get("responses")).containsKey("200"));
        Map<?, ?> unitPage = map(map(map(map(map(map(paths
            .get("/api/v1/internal-unit-proposals")).get("get"))
            .get("responses")).get("200")).get("content")).get("application/json"));
        Map<?, ?> unitPageFields = map(map(unitPage.get("schema")).get("properties"));
        assertFalse(unitPageFields.containsKey("approved"));
        assertFalse(unitPageFields.containsKey("certifiedScale"));
        assertFalse(unitPageFields.containsKey("unitConversion"));
        Map<?, ?> conversionOps = map(paths.get("/api/v1/internal-unit-conversion-proposals"));
        assertEquals(Set.of("get"), conversionOps.keySet());
        Map<?, ?> conversionGet = map(conversionOps.get("get"));
        assertEquals("fac.pos.catalog.internal-unit-conversion-proposal-enabled",
            conversionGet.get("x-fac-feature-flag"));
        assertEquals(Set.of("200", "400", "401", "403", "404"),
            map(conversionGet.get("responses")).keySet());
        assertEquals(Map.of("bearerAuth", java.util.List.of()),
            ((java.util.List<?>) conversionGet.get("security")).getFirst());
        assertEquals(4, ((java.util.List<?>) conversionGet.get("parameters")).size());
        Map<?, ?> conversionDetailOps =
            map(paths.get("/api/v1/internal-unit-conversion-proposals/{id}"));
        assertEquals(Set.of("get"), conversionDetailOps.keySet());
        Map<?, ?> conversionDetailGet = map(conversionDetailOps.get("get"));
        assertEquals("fac.pos.catalog.internal-unit-conversion-proposal-enabled",
            conversionDetailGet.get("x-fac-feature-flag"));
        Map<?, ?> ratioSchema = map(map(map(contract().get("components"))
            .get("schemas")).get("UnverifiedUnitConversionCandidate"));
        assertEquals(Boolean.FALSE, ratioSchema.get("additionalProperties"));
        assertEquals(Set.of("id", "merchantId", "originStoreId", "lowerUnitId",
            "upperUnitId", "numerator", "denominator", "status"),
            map(ratioSchema.get("properties")).keySet());
        assertEquals("string", map(map(ratioSchema.get("properties"))
            .get("numerator")).get("type"));
        assertEquals("string", map(map(ratioSchema.get("properties"))
            .get("denominator")).get("type"));
        assertEquals(java.util.List.of("PROPOSED_UNVERIFIED"),
            map(map(ratioSchema.get("properties")).get("status")).get("enum"));
        Map<?, ?> stockOperations = map(paths.get("/api/v1/internal-stock-count-proposals"));
        assertEquals(Set.of("get", "post"), stockOperations.keySet());
        Map<?, ?> stockRead = map(stockOperations.get("get"));
        Map<?, ?> stockWrite = map(stockOperations.get("post"));
        assertEquals("fac.pos.inventory.stock-count-proposal-enabled",
            stockRead.get("x-fac-feature-flag"));
        assertEquals("fac.pos.inventory.stock-count-proposal-enabled",
            stockWrite.get("x-fac-feature-flag"));
        assertTrue(map(stockRead.get("responses")).containsKey("200"));
        var stockReadParameters = (java.util.List<?>) stockRead.get("parameters");
        assertEquals(6, stockReadParameters.size());
        for (String dimension : Set.of("productId", "unitProposalId")) {
            var parameter = stockReadParameters.stream().map(OpenApiV1ContractTest::map)
                .filter(value -> dimension.equals(value.get("name"))).findFirst().orElseThrow();
            assertEquals(Boolean.FALSE, parameter.get("required"));
            assertEquals("uuid", map(parameter.get("schema")).get("format"));
        }
        assertTrue(map(stockWrite.get("responses")).containsKey("201"));
        Map<?, ?> stockCreateSchema = map(map(map(map(stockWrite.get("requestBody"))
            .get("content")).get("application/json")).get("schema"));
        assertEquals(Boolean.FALSE, stockCreateSchema.get("additionalProperties"));
        assertEquals(Set.of("merchantId", "storeId", "productId",
            "unitProposalId", "quantityAtoms"),
            Set.copyOf((java.util.List<?>) stockCreateSchema.get("required")));
        Map<?, ?> stockComparison = map(map(paths
            .get("/api/v1/internal-stock-count-proposals/compare")).get("get"));
        assertEquals("fac.pos.inventory.stock-count-proposal-enabled",
            stockComparison.get("x-fac-feature-flag"));
        assertEquals(Map.of("bearerAuth", java.util.List.of()),
            ((java.util.List<?>) stockComparison.get("security")).getFirst());
        assertEquals(4, ((java.util.List<?>) stockComparison.get("parameters")).size());
        assertEquals(Set.of("200", "400", "401", "403", "404"),
            map(stockComparison.get("responses")).keySet());
        Map<?, ?> schema = map(map(map(contract().get("components"))
            .get("schemas")).get("UnverifiedStockObservationComparison"));
        assertEquals(Boolean.FALSE, schema.get("additionalProperties"));
        Map<?, ?> props = map(schema.get("properties"));
        assertEquals(Set.of("merchantId", "storeId", "productId", "unitProposalId",
            "fromId", "toId", "fromCountAtoms", "toCountAtoms",
            "deltaCountAtoms", "status"), props.keySet());
        assertEquals(java.util.List.of("COMPARISON_ONLY_UNVERIFIED"),
            map(props.get("status")).get("enum"));
        for (String forbidden : java.util.List.of("stockBalance", "availableQuantity",
                "reservation", "approvedUnit", "price", "payment")) {
            assertFalse(props.containsKey(forbidden));
        }
        Map<?, ?> stockDetail = map(map(paths
            .get("/api/v1/internal-stock-count-proposals/{id}")).get("get"));
        assertEquals("fac.pos.inventory.stock-count-proposal-enabled",
            stockDetail.get("x-fac-feature-flag"));
        assertTrue(map(stockDetail.get("responses")).containsKey("200"));
        var stockPage = map(map(map(map(map(map(paths
            .get("/api/v1/internal-stock-count-proposals")).get("get"))
            .get("responses")).get("200")).get("content")).get("application/json"));
        var stockProperties = map(map(stockPage.get("schema")).get("properties"));
        assertFalse(stockProperties.containsKey("stockBalance"));
        assertFalse(stockProperties.containsKey("availableQuantity"));
        assertFalse(stockProperties.containsKey("reservation"));
        for (String path : Set.of("/api/v1/internal-category-proposals",
                "/api/v1/internal-category-proposals/products/{productId}")) {
            Map<?, ?> operations = map(paths.get(path));
            assertEquals(Set.of("get", "post"), operations.keySet());
            Map<?, ?> read = map(operations.get("get"));
            Map<?, ?> create = map(operations.get("post"));
            assertEquals("fac.pos.catalog.internal-category-proposal-enabled",
                read.get("x-fac-feature-flag"));
            assertEquals("fac.pos.catalog.internal-category-proposal-enabled",
                create.get("x-fac-feature-flag"));
            assertTrue(map(read.get("responses")).containsKey("200"));
            assertTrue(map(create.get("responses")).containsKey("201"));
            assertTrue(map(create.get("responses")).containsKey("409"));
            assertEquals(Boolean.FALSE, map(map(map(map(create.get("requestBody"))
                .get("content")).get("application/json")).get("schema"))
                .get("additionalProperties"));
        }
        var categoryProductPath = "/api/v1/internal-category-proposals/{categoryId}/products";
        assertEquals(Set.of("get"), map(paths.get(categoryProductPath)).keySet());
        var categoryProducts = map(map(paths.get(categoryProductPath)).get("get"));
        assertEquals("fac.pos.catalog.internal-category-proposal-enabled",
            categoryProducts.get("x-fac-feature-flag"));
        assertEquals(5, ((java.util.List<?>) categoryProducts.get("parameters")).size());
        var categoryProductResponse = map(map(map(map(
            categoryProducts.get("responses")).get("200")).get("content"))
            .get("application/json"));
        var categoryProductProperties = map(map(categoryProductResponse.get("schema"))
            .get("properties"));
        assertEquals(Set.of("merchantId", "storeId", "categoryId", "status",
            "page", "limit", "hasNext", "products"), categoryProductProperties.keySet());
        var categoryProductEntries = map(categoryProductProperties.get("products"));
        var categoryProductFields = map(map(categoryProductEntries.get("items"))
            .get("properties"));
        assertEquals(Set.of("proposalId", "originStoreId", "productId",
            "sku", "description", "status"), categoryProductFields.keySet());
        assertFalse(categoryProductFields.containsKey("unitPriceMinor"));
        assertFalse(categoryProductFields.containsKey("stockBalance"));
        assertFalse(categoryProductFields.containsKey("approvedCategory"));
        var categoryReviewPath = "/api/v1/internal-category-proposals/{categoryId}/reviews";
        assertEquals(Set.of("get", "post"), map(paths.get(categoryReviewPath)).keySet());
        var reviewRead = map(map(paths.get(categoryReviewPath)).get("get"));
        var reviewCreate = map(map(paths.get(categoryReviewPath)).get("post"));
        assertEquals("fac.pos.catalog.internal-category-review-enabled",
            reviewRead.get("x-fac-feature-flag"));
        assertEquals("fac.pos.catalog.internal-category-review-enabled",
            reviewCreate.get("x-fac-feature-flag"));
        assertEquals(5, ((java.util.List<?>) reviewRead.get("parameters")).size());
        assertEquals(Set.of("200", "400", "401", "403", "404"),
            map(reviewRead.get("responses")).keySet());
        assertEquals(Set.of("200", "201", "400", "401", "403", "404", "409"),
            map(reviewCreate.get("responses")).keySet());
        var reviewBody = map(map(map(reviewCreate.get("requestBody"))
            .get("content")).get("application/json"));
        var reviewRequestSchema = map(reviewBody.get("schema"));
        assertEquals(Boolean.FALSE, reviewRequestSchema.get("additionalProperties"));
        assertEquals(Set.of("merchantId", "storeId", "requestId", "expectedVersion",
            "decision"), map(reviewRequestSchema.get("properties")).keySet());
        var exactReviewPath = map(paths.get(categoryReviewPath + "/{requestId}"));
        assertEquals(Set.of("get"), exactReviewPath.keySet());
        var exactReviewGet = map(exactReviewPath.get("get"));
        assertEquals("fac.pos.catalog.internal-category-review-enabled",
            exactReviewGet.get("x-fac-feature-flag"));
        assertEquals(4, ((java.util.List<?>) exactReviewGet.get("parameters")).size());
        assertEquals(Set.of("200", "400", "401", "403", "404"),
            map(exactReviewGet.get("responses")).keySet());
        var exactReviewContent = map(map(map(exactReviewGet.get("responses")).get("200"))
            .get("content"));
        assertEquals("#/components/schemas/InternalCategoryReviewEvidence",
            map(map(exactReviewContent.get("application/json")).get("schema")).get("$ref"));
        var categoryPreflightPath = map(paths.get(categoryReviewPath + "/readiness"));
        assertEquals(Set.of("get"), categoryPreflightPath.keySet());
        var categoryReadinessGet = map(categoryPreflightPath.get("get"));
        assertEquals("fac.pos.catalog.internal-category-review-enabled",
            categoryReadinessGet.get("x-fac-feature-flag"));
        assertEquals(3, ((java.util.List<?>) categoryReadinessGet.get("parameters")).size());
        assertEquals(Set.of("200", "400", "401", "403", "404", "409"),
            map(categoryReadinessGet.get("responses")).keySet());
        var categoryPreflightContent = map(map(map(categoryReadinessGet.get("responses")).get("200"))
            .get("content"));
        var categoryPreflightSchema = map(map(categoryPreflightContent.get("application/json")).get("schema"));
        assertEquals(Boolean.FALSE, categoryPreflightSchema.get("additionalProperties"));
        var categoryPreflightProperties = map(categoryPreflightSchema.get("properties"));
        assertEquals(Set.of("merchantId", "storeId", "categoryId", "expectedVersion", "status"),
            categoryPreflightProperties.keySet());
        assertEquals(java.util.List.of("REVIEW_ONLY_UNVERIFIED"),
            map(categoryPreflightProperties.get("status")).get("enum"));
        var reviewSchemas = map(map(contract().get("components")).get("schemas"));
        var reviewEvidence = map(reviewSchemas.get("InternalCategoryReviewEvidence"));
        assertEquals(Set.of("requestId", "merchantId", "storeId", "categoryId",
            "version", "decision", "status", "recordedAt"),
            map(reviewEvidence.get("properties")).keySet());
        var reviewStatus = map(map(reviewEvidence.get("properties")).get("status"));
        assertEquals(java.util.List.of("REVIEW_ONLY_UNVERIFIED"), reviewStatus.get("enum"));
        assertFalse(map(reviewEvidence.get("properties")).containsKey("approved"));
        assertFalse(map(reviewEvidence.get("properties")).containsKey("stockBalance"));
        assertFalse(map(reviewEvidence.get("properties")).containsKey("unitPriceMinor"));
        assertEquals(Set.of("get", "post"), map(paths.get("/api/v1/internal-catalog/products")).keySet());
        var listing = map(map(paths.get("/api/v1/internal-catalog/products")).get("get"));
        assertEquals("fac.pos.catalog.internal-master-enabled",
            listing.get("x-fac-feature-flag"));
        assertTrue(map(listing.get("responses")).containsKey("200"));
        assertEquals(5, ((java.util.List<?>) listing.get("parameters")).size());
        assertTrue(((java.util.List<?>) listing.get("parameters")).stream()
            .map(OpenApiV1ContractTest::map)
            .anyMatch(parameter -> "query".equals(parameter.get("name"))
                && Boolean.FALSE.equals(parameter.get("required"))));
        var registration = map(map(paths.get("/api/v1/internal-catalog/products")).get("post"));
        assertEquals("fac.pos.catalog.internal-master-enabled",
            registration.get("x-fac-feature-flag"));
        assertTrue(map(registration.get("responses")).containsKey("201"));
        assertFalse(map(map(map(map(registration.get("requestBody")).get("content"))
            .get("application/json")).get("schema")).isEmpty());
        assertEquals(Set.of("get", "patch"),
            map(paths.get("/api/v1/internal-catalog/products/{productId}")).keySet());
        var adminDetail = map(map(paths.get(
            "/api/v1/internal-catalog/products/{productId}")).get("get"));
        assertEquals("fac.pos.catalog.internal-master-enabled",
            adminDetail.get("x-fac-feature-flag"));
        assertTrue(map(adminDetail.get("responses")).containsKey("200"));
        var adminPatch = map(map(paths.get(
            "/api/v1/internal-catalog/products/{productId}")).get("patch"));
        assertEquals("fac.pos.catalog.internal-master-enabled",
            adminPatch.get("x-fac-feature-flag"));
        assertTrue(map(adminPatch.get("responses")).containsKey("409"));
        assertEquals(Set.of("post"), map(paths.get(
            "/api/v1/internal-catalog/products/{productId}/barcodes")).keySet());
        var addBarcode = map(map(paths.get(
            "/api/v1/internal-catalog/products/{productId}/barcodes")).get("post"));
        assertEquals("fac.pos.catalog.internal-master-enabled",
            addBarcode.get("x-fac-feature-flag"));
        assertEquals(Map.of("bearerAuth", java.util.List.of()),
            ((java.util.List<?>) addBarcode.get("security")).getFirst());
        assertTrue(map(addBarcode.get("responses")).containsKey("200"));
        assertTrue(map(addBarcode.get("responses")).containsKey("409"));
        var aliasRequestBody = map(addBarcode.get("requestBody"));
        var aliasContent = map(aliasRequestBody.get("content"));
        var aliasSchema = map(map(aliasContent.get("application/json")).get("schema"));
        assertEquals(Boolean.FALSE, aliasSchema.get("additionalProperties"));
        assertEquals(Set.of("merchantId", "storeId", "expectedVersion", "barcode"),
            Set.copyOf((java.util.List<?>) aliasSchema.get("required")));
        assertEquals(Set.of("post"), map(paths.get(
            "/api/v1/internal-catalog/products/{productId}/disable")).keySet());
        var adminDisable = map(map(paths.get(
            "/api/v1/internal-catalog/products/{productId}/disable")).get("post"));
        assertEquals("fac.pos.catalog.internal-master-enabled",
            adminDisable.get("x-fac-feature-flag"));
        assertTrue(map(adminDisable.get("responses")).containsKey("200"));
        assertEquals(Set.of("get", "post"), map(paths.get("/api/v1/internal-price-drafts")).keySet());
        var priceLookup = map(map(paths.get("/api/v1/internal-price-drafts")).get("get"));
        assertEquals("fac.pos.pricing.internal-draft-enabled",
            priceLookup.get("x-fac-feature-flag"));
        assertEquals(4, ((java.util.List<?>) priceLookup.get("parameters")).size());
        var priceCreate = map(map(paths.get("/api/v1/internal-price-drafts")).get("post"));
        assertEquals("fac.pos.pricing.internal-draft-enabled", priceCreate.get("x-fac-feature-flag"));
        assertTrue(map(priceCreate.get("responses")).containsKey("201"));
        assertEquals(Set.of("get", "patch"),
            map(paths.get("/api/v1/internal-price-drafts/{draftId}")).keySet());
        var priceGet = map(map(paths.get("/api/v1/internal-price-drafts/{draftId}")).get("get"));
        var pricePatch = map(map(paths.get("/api/v1/internal-price-drafts/{draftId}")).get("patch"));
        assertEquals("fac.pos.pricing.internal-draft-enabled", priceGet.get("x-fac-feature-flag"));
        assertEquals("fac.pos.pricing.internal-draft-enabled", pricePatch.get("x-fac-feature-flag"));
        assertTrue(map(pricePatch.get("responses")).containsKey("409"));
        var draftView = map(map(map(contract().get("components")).get("schemas"))
            .get("InternalPriceDraftView"));
        var draftProps = map(draftView.get("properties"));
        assertEquals(Set.of("id", "merchantId", "storeId", "productId",
                "currencyCode", "minorDigits", "unitPriceMinor", "version", "state"),
            draftProps.keySet());
        assertEquals("#/components/schemas/PositivePriceDraftMinorString",
            map(draftProps.get("unitPriceMinor")).get("$ref"));
        assertEquals("#/components/schemas/NonnegativeLongString",
            map(draftProps.get("version")).get("$ref"));
        assertEquals(Set.of("get"),
            map(paths.get("/api/v1/internal-price-reviews/{proposalId}/readiness")).keySet());
        var readiness = map(map(paths.get(
            "/api/v1/internal-price-reviews/{proposalId}/readiness")).get("get"));
        assertEquals("fac.pos.pricing.internal-review-readiness-enabled",
            readiness.get("x-fac-feature-flag"));
        assertEquals(3, ((java.util.List<?>) readiness.get("parameters")).size());
        assertTrue(map(readiness.get("responses")).containsKey("200"));
        var readinessSchema = map(map(map(contract().get("components")).get("schemas"))
            .get("InternalPriceReviewReadinessView"));
        var readinessProps = map(readinessSchema.get("properties"));
        assertEquals(Set.of("proposalId", "status", "snapshotMatchesCurrentDraft",
            "blockers"), readinessProps.keySet());
        assertEquals("BLOCKED", map(readinessProps.get("status")).get("const"));
        assertFalse(readinessProps.containsKey("price"));
        assertEquals(Set.of("get", "post"), map(paths.get("/api/v1/identity-drafts")).keySet());
        assertEquals(Set.of("get", "put", "delete"), map(paths.get("/api/v1/identity-drafts/{id}")).keySet());
        assertTrue(map(map(map(paths.get("/api/v1/identity-drafts/{id}")).get("delete"))
            .get("responses")).containsKey("204"));
        assertEquals(Set.of("get"), map(paths.get("/api/v1/identity-drafts/recent")).keySet());
        for (String action : Set.of("post")) {
            assertTrue(map(map(map(paths.get("/api/v1/identity-drafts")).get(action))
                .get("responses")).containsKey("200"));
        }
        for (String path : Set.of("/api/v1/auth/password-login", "/api/v1/auth/logout", "/api/v1/financial-actions/pending/{requestId}/reject", "/api/v1/sale-recovery/review-requests/{requestId}/submit")) {
            assertEquals(Set.of("post"), map(paths.get(path)).keySet());
        }
        Map<?, ?> loginResponses = map(map(map(paths.get("/api/v1/auth/password-login"))
            .get("post")).get("responses"));
        assertTrue(loginResponses.containsKey("429"), "Login rate limits must be published");
        assertTrue(loginResponses.containsKey("503"), "Login must document fail-closed gates");
        assertTrue(map(map(map(paths.get("/api/v1/auth/logout")).get("post"))
            .get("responses")).containsKey("204"));
    }

    @Test
    void advertisedPathsMatchTheVersionedControllerAnnotations() throws Exception {
        RequestMapping systemRoot = SystemController.class.getAnnotation(RequestMapping.class);
        GetMapping ping = SystemController.class.getMethod("ping").getAnnotation(GetMapping.class);
        RequestMapping authRoot = CurrentPosUserController.class.getAnnotation(RequestMapping.class);
        GetMapping me = CurrentPosUserController.class.getMethod(
            "me", Authentication.class).getAnnotation(GetMapping.class);

        assertNotNull(systemRoot);
        assertNotNull(ping);
        RequestMapping contextRoot = CurrentPosContextController.class.getAnnotation(RequestMapping.class);
        GetMapping context = CurrentPosContextController.class.getMethod(
            "context", Authentication.class).getAnnotation(GetMapping.class);

        assertNotNull(authRoot);
        assertNotNull(me);
        assertNotNull(contextRoot);
        assertNotNull(context);
        RequestMapping sessionRoot = PosPasswordSessionController.class.getAnnotation(RequestMapping.class);
        PostMapping signIn = PosPasswordSessionController.class.getMethod(
            "passwordLogin", PosPasswordLoginRequest.class, HttpServletRequest.class)
            .getAnnotation(PostMapping.class);
        PostMapping logout = PosPasswordSessionController.class.getMethod(
            "logout", Authentication.class).getAnnotation(PostMapping.class);
        assertNotNull(sessionRoot);
        assertNotNull(signIn);
        assertNotNull(logout);
        RequestMapping internalBarcodeRoot = InternalCatalogIdentityLookupController.class
            .getAnnotation(RequestMapping.class);
        GetMapping internalBarcodeGet = InternalCatalogIdentityLookupController.class.getMethod(
            "lookup", Authentication.class, UUID.class, UUID.class, UUID.class, String.class)
            .getAnnotation(GetMapping.class);
        assertNotNull(internalBarcodeRoot);
        assertNotNull(internalBarcodeGet);
        assertEquals("/api/v1/internal-catalog/items/lookup",
            internalBarcodeRoot.value()[0] + internalBarcodeGet.value()[0]);
        GetMapping internalSearchGet = InternalCatalogIdentityLookupController.class
            .getMethod("search", Authentication.class, UUID.class, UUID.class, UUID.class,
                String.class, int.class, int.class).getAnnotation(GetMapping.class);
        assertNotNull(internalSearchGet);
        assertEquals("/api/v1/internal-catalog/items/search",
            internalBarcodeRoot.value()[0] + internalSearchGet.value()[0]);
        RequestMapping adminCatalogRoot = InternalCatalogAdminController.class
            .getAnnotation(RequestMapping.class);
        PostMapping adminCatalogCreate = InternalCatalogAdminController.class.getMethod(
            "register", Authentication.class, Map.class).getAnnotation(PostMapping.class);
        assertNotNull(adminCatalogRoot);
        assertNotNull(adminCatalogCreate);
        GetMapping adminCatalogList = InternalCatalogAdminController.class.getMethod(
            "list", Authentication.class, UUID.class, UUID.class, int.class, int.class,
            String.class)
            .getAnnotation(GetMapping.class);
        assertNotNull(adminCatalogList);
        RequestMapping categoryProposalRoot = InternalCategoryProposalReadController.class
            .getAnnotation(RequestMapping.class);
        GetMapping categoryProposalList = InternalCategoryProposalReadController.class.getMethod(
            "listCategories", Authentication.class, UUID.class, UUID.class, int.class, int.class)
            .getAnnotation(GetMapping.class);
        GetMapping categoryProposalAssignments = InternalCategoryProposalReadController.class.getMethod(
            "listAssignments", Authentication.class, UUID.class, UUID.class,
            UUID.class, int.class, int.class).getAnnotation(GetMapping.class);
        assertNotNull(categoryProposalRoot);
        assertNotNull(categoryProposalList);
        assertNotNull(categoryProposalAssignments);
        GetMapping categoryProposalProducts = InternalCategoryProposalReadController.class
            .getMethod("listProposedCategoryProducts", Authentication.class, UUID.class,
                UUID.class, UUID.class, int.class, int.class)
            .getAnnotation(GetMapping.class);
        assertNotNull(categoryProposalProducts);
        assertEquals("/{categoryId}/products", categoryProposalProducts.value()[0]);
        RequestMapping categoryReviewRoot = InternalCategoryOwnerReviewController.class
            .getAnnotation(RequestMapping.class);
        GetMapping categoryReviewGet = InternalCategoryOwnerReviewController.class
            .getMethod("list", Authentication.class, UUID.class, UUID.class, UUID.class,
                int.class, int.class).getAnnotation(GetMapping.class);
        PostMapping categoryReviewPost = InternalCategoryOwnerReviewController.class
            .getMethod("submit", Authentication.class, UUID.class, Map.class)
            .getAnnotation(PostMapping.class);
        assertNotNull(categoryReviewRoot);
        assertNotNull(categoryReviewGet);
        assertNotNull(categoryReviewPost);
        GetMapping categoryReviewReceiptGet = InternalCategoryOwnerReviewController.class
            .getMethod("ownReceipt", Authentication.class, UUID.class, UUID.class,
                UUID.class, UUID.class).getAnnotation(GetMapping.class);
        GetMapping categoryReviewReadinessGet = InternalCategoryOwnerReviewController.class
            .getMethod("readiness", Authentication.class, UUID.class, UUID.class, UUID.class)
            .getAnnotation(GetMapping.class);
        assertNotNull(categoryReviewReadinessGet);
        assertEquals("/readiness", categoryReviewReadinessGet.value()[0]);
        assertNotNull(categoryReviewReceiptGet);
        assertEquals("/{requestId}", categoryReviewReceiptGet.value()[0]);
        assertEquals("/api/v1/internal-category-proposals/{categoryId}/reviews",
            categoryReviewRoot.value()[0]);
        RequestMapping categoryWriteRoot = InternalCategoryProposalWriteController.class
            .getAnnotation(RequestMapping.class);
        PostMapping categoryCreate = InternalCategoryProposalWriteController.class.getMethod(
            "proposeCategory", Authentication.class, Map.class).getAnnotation(PostMapping.class);
        PostMapping categoryAssign = InternalCategoryProposalWriteController.class.getMethod(
            "proposeProductCategory", Authentication.class, UUID.class, Map.class)
            .getAnnotation(PostMapping.class);
        assertNotNull(categoryWriteRoot);
        assertEquals(categoryProposalRoot.value()[0], categoryWriteRoot.value()[0]);
        assertNotNull(categoryCreate);
        assertNotNull(categoryAssign);
        assertEquals(0, categoryCreate.value().length);
        assertEquals(categoryProposalRoot.value()[0], categoryWriteRoot.value()[0]);
        assertEquals(categoryProposalRoot.value()[0] + categoryProposalAssignments.value()[0],
            categoryWriteRoot.value()[0] + categoryAssign.value()[0]);
        RequestMapping unitRoot = InternalUnitProposalReadController.class
            .getAnnotation(RequestMapping.class);
        GetMapping unitList = InternalUnitProposalReadController.class.getMethod(
            "list", Authentication.class, UUID.class, UUID.class, int.class, int.class)
            .getAnnotation(GetMapping.class);
        GetMapping unitDetail = InternalUnitProposalReadController.class.getMethod(
            "read", Authentication.class, UUID.class, UUID.class, UUID.class)
            .getAnnotation(GetMapping.class);
        assertNotNull(unitRoot);
        assertNotNull(unitList);
        assertNotNull(unitDetail);
        assertEquals(0, unitList.value().length);
        RequestMapping unitWriteRoot = InternalUnitProposalWriteController.class
            .getAnnotation(RequestMapping.class);
        PostMapping unitCreate = InternalUnitProposalWriteController.class.getMethod(
            "propose", Authentication.class, Map.class).getAnnotation(PostMapping.class);
        assertNotNull(unitWriteRoot);
        assertNotNull(unitCreate);
        assertEquals(unitRoot.value()[0], unitWriteRoot.value()[0]);
        assertEquals(0, unitCreate.value().length);
        RequestMapping conversionRoot = InternalUnitConversionProposalReadController.class
            .getAnnotation(RequestMapping.class);
        GetMapping conversionList = InternalUnitConversionProposalReadController.class.getMethod(
            "list", Authentication.class, UUID.class, UUID.class, int.class, int.class)
            .getAnnotation(GetMapping.class);
        GetMapping conversionDetail = InternalUnitConversionProposalReadController.class.getMethod(
            "read", Authentication.class, UUID.class, UUID.class, UUID.class)
            .getAnnotation(GetMapping.class);
        assertNotNull(conversionRoot);
        assertNotNull(conversionList);
        assertNotNull(conversionDetail);
        assertEquals("/api/v1/internal-unit-conversion-proposals",
            conversionRoot.value()[0]);
        assertEquals(0, conversionList.value().length);
        assertEquals("/{id}", conversionDetail.value()[0]);
        RequestMapping stockRoot = InternalStockCountProposalReadController.class
            .getAnnotation(RequestMapping.class);
        GetMapping stockList = InternalStockCountProposalReadController.class.getMethod(
            "list", Authentication.class, UUID.class, UUID.class, int.class, int.class,
            String.class, String.class)
            .getAnnotation(GetMapping.class);
        GetMapping stockDetail = InternalStockCountProposalReadController.class.getMethod(
            "read", Authentication.class, UUID.class, UUID.class, UUID.class)
            .getAnnotation(GetMapping.class);
        GetMapping stockComparisonGet = InternalStockCountProposalReadController.class.getMethod(
            "compare", Authentication.class, UUID.class, UUID.class,
            UUID.class, UUID.class).getAnnotation(GetMapping.class);
        assertNotNull(stockComparisonGet);
        assertEquals("/api/v1/internal-stock-count-proposals/compare",
            stockRoot.value()[0] + stockComparisonGet.value()[0]);
        assertNotNull(stockRoot);
        assertNotNull(stockList);
        assertNotNull(stockDetail);
        assertEquals(0, stockList.value().length);
        RequestMapping stockWriteRoot = InternalStockCountProposalWriteController.class
            .getAnnotation(RequestMapping.class);
        PostMapping stockCreate = InternalStockCountProposalWriteController.class.getMethod(
            "propose", Authentication.class, Map.class).getAnnotation(PostMapping.class);
        assertNotNull(stockWriteRoot);
        assertNotNull(stockCreate);
        assertEquals(stockRoot.value()[0], stockWriteRoot.value()[0]);
        assertEquals(0, stockCreate.value().length);
        RequestMapping mutationRoot = InternalCatalogMutationController.class
            .getAnnotation(RequestMapping.class);
        GetMapping mutationGet = InternalCatalogMutationController.class.getMethod(
            "get", Authentication.class, UUID.class, UUID.class, UUID.class)
            .getAnnotation(GetMapping.class);
        PatchMapping mutationPatch = InternalCatalogMutationController.class.getMethod(
            "rename", Authentication.class, UUID.class, Map.class)
            .getAnnotation(PatchMapping.class);
        PostMapping mutationDisable = InternalCatalogMutationController.class.getMethod(
            "disable", Authentication.class, UUID.class, Map.class)
            .getAnnotation(PostMapping.class);
        PostMapping mutationAddBarcode = InternalCatalogMutationController.class.getMethod(
            "addBarcode", Authentication.class, UUID.class, Map.class)
            .getAnnotation(PostMapping.class);
        assertNotNull(mutationRoot);
        assertNotNull(mutationGet);
        assertNotNull(mutationPatch);
        assertNotNull(mutationDisable);
        assertNotNull(mutationAddBarcode);
        assertEquals("/{productId}/barcodes", mutationAddBarcode.value()[0]);
        assertEquals(mutationGet.value()[0], mutationPatch.value()[0]);
        RequestMapping priceDraftRoot = InternalPriceDraftAdminController.class
            .getAnnotation(RequestMapping.class);
        PostMapping priceDraftCreate = InternalPriceDraftAdminController.class.getMethod(
            "create", Authentication.class, Map.class).getAnnotation(PostMapping.class);
        GetMapping priceDraftGet = InternalPriceDraftAdminController.class.getMethod(
            "get", Authentication.class, UUID.class, UUID.class, UUID.class)
            .getAnnotation(GetMapping.class);
        PatchMapping priceDraftPatch = InternalPriceDraftAdminController.class.getMethod(
            "revise", Authentication.class, UUID.class, Map.class)
            .getAnnotation(PatchMapping.class);
        assertNotNull(priceDraftRoot);
        assertNotNull(priceDraftCreate);
        GetMapping priceDraftLookup = InternalPriceDraftAdminController.class.getMethod(
            "findForProduct", Authentication.class, UUID.class, UUID.class, UUID.class,
            String.class).getAnnotation(GetMapping.class);
        assertNotNull(priceDraftLookup);
        assertNotNull(priceDraftGet);
        assertNotNull(priceDraftPatch);
        assertEquals(priceDraftGet.value()[0], priceDraftPatch.value()[0]);
        RequestMapping readinessRoot = InternalPriceReviewReadinessController.class
            .getAnnotation(RequestMapping.class);
        GetMapping readinessGet = InternalPriceReviewReadinessController.class.getMethod(
            "get", Authentication.class, UUID.class, UUID.class, UUID.class)
            .getAnnotation(GetMapping.class);
        assertNotNull(readinessRoot);
        assertNotNull(readinessGet);
        assertEquals("/api/v1/internal-price-reviews", readinessRoot.value()[0]);
        assertEquals("/{proposalId}/readiness", readinessGet.value()[0]);
        RequestMapping catalogRoot = CatalogLookupController.class.getAnnotation(RequestMapping.class);
        GetMapping catalogLookup = CatalogLookupController.class.getMethod(
            "lookup", Authentication.class, UUID.class, UUID.class, UUID.class, String.class)
            .getAnnotation(GetMapping.class);
        assertNotNull(catalogRoot);
        assertNotNull(catalogLookup);
        RequestMapping auditRoot = OwnerAuditHistoryController.class.getAnnotation(RequestMapping.class);
        GetMapping auditList = OwnerAuditHistoryController.class.getMethod(
            "list", Authentication.class, UUID.class, Instant.class, UUID.class, int.class)
            .getAnnotation(GetMapping.class);
        assertNotNull(auditRoot);
        assertNotNull(auditList);
        RequestMapping rosterRoot = OperatorRosterController.class.getAnnotation(RequestMapping.class);
        GetMapping rosterList = OperatorRosterController.class.getMethod(
            "list", Authentication.class, UUID.class, UUID.class, int.class)
            .getAnnotation(GetMapping.class);
        assertNotNull(rosterRoot);
        assertNotNull(rosterList);
        RequestMapping terminalRoot = EligibleTerminalController.class.getAnnotation(RequestMapping.class);
        GetMapping terminalList = EligibleTerminalController.class.getMethod(
            "eligible", Authentication.class, UUID.class, UUID.class)
            .getAnnotation(GetMapping.class);
        assertNotNull(terminalRoot);
        assertNotNull(terminalList);
        RequestMapping draftRoot = IdentityDraftController.class.getAnnotation(RequestMapping.class);
        GetMapping draftLatest = IdentityDraftController.class.getMethod(
            "latest", Authentication.class, UUID.class, UUID.class, UUID.class)
            .getAnnotation(GetMapping.class);
        assertNotNull(draftLatest);
        GetMapping draftHistory = IdentityDraftController.class.getMethod(
            "historyPage", Authentication.class, UUID.class, UUID.class, UUID.class, int.class,
            String.class, UUID.class)
            .getAnnotation(GetMapping.class);
        assertNotNull(draftHistory);
        PostMapping draftCreate = IdentityDraftController.class.getMethod(
            "create", Authentication.class, JsonNode.class).getAnnotation(PostMapping.class);
        GetMapping draftGet = IdentityDraftController.class.getMethod(
            "get", Authentication.class, UUID.class, UUID.class, UUID.class, UUID.class)
            .getAnnotation(GetMapping.class);
        PutMapping draftUpdate = IdentityDraftController.class.getMethod(
            "update", Authentication.class, UUID.class, JsonNode.class)
            .getAnnotation(PutMapping.class);
        assertNotNull(draftRoot);
        assertNotNull(draftCreate);
        assertNotNull(draftGet);
        assertNotNull(draftUpdate);
        DeleteMapping draftDelete = IdentityDraftController.class.getMethod(
            "delete", Authentication.class, UUID.class, UUID.class, UUID.class,
            UUID.class, int.class).getAnnotation(DeleteMapping.class);
        assertNotNull(draftDelete);
        assertEquals(draftGet.value()[0], draftDelete.value()[0],
            "DELETE must share the ID resource with GET and PUT");
        assertEquals(0, draftHistory.value().length);
        assertEquals(0, draftCreate.value().length,
            "POST maps directly to the controller root, without a subpath");
        assertEquals(draftGet.value()[0], draftUpdate.value()[0],
            "GET and PUT must address the same versioned draft resource");
        RequestMapping reviewRoot = ReconciliationReviewController.class.getAnnotation(RequestMapping.class);
        GetMapping reviewList = ReconciliationReviewController.class.getMethod("list", Authentication.class,
            UUID.class, UUID.class, int.class, int.class).getAnnotation(GetMapping.class);
        assertNotNull(reviewRoot);
        assertNotNull(reviewList);
        RequestMapping reportRoot=DaySalesReportController.class.getAnnotation(RequestMapping.class);
        GetMapping reportGet=DaySalesReportController.class.getMethod("report",Authentication.class,
            UUID.class,UUID.class,String.class).getAnnotation(GetMapping.class);
        assertNotNull(reportRoot);assertNotNull(reportGet);
        GetMapping refundGet=DaySalesReportController.class.getMethod("reportWithRefunds",Authentication.class,
            UUID.class,UUID.class,String.class).getAnnotation(GetMapping.class);
        assertNotNull(refundGet);
        GetMapping cashGet=DaySalesReportController.class.getMethod("reportWithCash",Authentication.class,
            UUID.class,UUID.class,String.class).getAnnotation(GetMapping.class);
        assertNotNull(cashGet);
        var financialRoot=FinancialActionReviewController.class.getAnnotation(RequestMapping.class);
        var financialGet=FinancialActionReviewController.class.getMethod("list",Authentication.class,UUID.class,UUID.class,int.class,int.class).getAnnotation(GetMapping.class);
        assertNotNull(financialRoot);assertNotNull(financialGet);
        var detailGet=FinancialActionReviewController.class.getMethod("detail",Authentication.class,UUID.class,UUID.class,UUID.class).getAnnotation(GetMapping.class);
        var rejectPost=FinancialActionReviewController.class.getMethod("reject",Authentication.class,UUID.class,UUID.class,UUID.class).getAnnotation(PostMapping.class);
        assertNotNull(detailGet);assertNotNull(rejectPost);
        var statusGet=FinancialActionReviewController.class.getMethod("decisionStatus",Authentication.class,UUID.class,UUID.class,UUID.class).getAnnotation(GetMapping.class);
        assertNotNull(statusGet);
        var historyGet=FinancialActionReviewController.class.getMethod("history",Authentication.class,UUID.class,UUID.class,int.class,int.class).getAnnotation(GetMapping.class);
        assertNotNull(historyGet);
        var recoveryRoot=SaleRecoveryStatusController.class.getAnnotation(RequestMapping.class);
        var recoveryGet=SaleRecoveryStatusController.class.getMethod("status",Authentication.class,UUID.class,UUID.class,UUID.class,UUID.class).getAnnotation(GetMapping.class);
        assertNotNull(recoveryRoot);assertNotNull(recoveryGet);
        var recoveryCaseGet=SaleRecoveryStatusController.class.getMethod("reconciliation",Authentication.class,UUID.class,UUID.class,UUID.class,UUID.class).getAnnotation(GetMapping.class);
        assertNotNull(recoveryCaseGet);
        var evidenceGet=SaleRecoveryStatusController.class.getMethod("evidence",Authentication.class,UUID.class,UUID.class,UUID.class,UUID.class,UUID.class,int.class,int.class).getAnnotation(GetMapping.class);
        assertNotNull(evidenceGet);
        var reviewRequestsGet=SaleRecoveryStatusController.class.getMethod("reviewRequests",Authentication.class,UUID.class,UUID.class,UUID.class,UUID.class,UUID.class,int.class,int.class).getAnnotation(GetMapping.class);
        assertNotNull(reviewRequestsGet);
        var reviewStatusGet=SaleRecoveryStatusController.class.getMethod("reviewRequestStatus",Authentication.class,UUID.class,UUID.class,UUID.class,UUID.class,UUID.class,UUID.class).getAnnotation(GetMapping.class);
        assertNotNull(reviewStatusGet);
        var submitReviewPost=SaleRecoveryStatusController.class.getMethod("submitReview",Authentication.class,UUID.class,UUID.class,UUID.class,UUID.class,UUID.class,UUID.class,UUID.class).getAnnotation(PostMapping.class);
        assertNotNull(submitReviewPost);
        Set<String> annotatedRoutes = Set.of(
            recoveryRoot.value()[0]+submitReviewPost.value()[0],
            recoveryRoot.value()[0]+reviewStatusGet.value()[0],
            recoveryRoot.value()[0]+reviewRequestsGet.value()[0],
            recoveryRoot.value()[0]+evidenceGet.value()[0],
            recoveryRoot.value()[0]+recoveryCaseGet.value()[0],
            recoveryRoot.value()[0]+recoveryGet.value()[0],
            financialRoot.value()[0]+historyGet.value()[0],
            financialRoot.value()[0]+statusGet.value()[0],
            financialRoot.value()[0]+detailGet.value()[0],financialRoot.value()[0]+rejectPost.value()[0],
            financialRoot.value()[0]+financialGet.value()[0],
            reportRoot.value()[0]+refundGet.value()[0],
            reportRoot.value()[0]+cashGet.value()[0],
            reportRoot.value()[0]+reportGet.value()[0],
            reviewRoot.value()[0] + reviewList.value()[0],
            systemRoot.value()[0] + ping.value()[0],
            authRoot.value()[0] + me.value()[0],
            contextRoot.value()[0] + context.value()[0],
            sessionRoot.value()[0] + signIn.value()[0],
            sessionRoot.value()[0] + logout.value()[0],
            catalogRoot.value()[0] + catalogLookup.value()[0],
            internalBarcodeRoot.value()[0] + internalBarcodeGet.value()[0],
            internalBarcodeRoot.value()[0] + internalSearchGet.value()[0],
            adminCatalogRoot.value()[0],
            categoryProposalRoot.value()[0],
            categoryProposalRoot.value()[0] + categoryProposalAssignments.value()[0],
            categoryProposalRoot.value()[0] + categoryProposalProducts.value()[0],
            categoryReviewRoot.value()[0],
            categoryReviewRoot.value()[0] + categoryReviewReceiptGet.value()[0],
            categoryReviewRoot.value()[0] + categoryReviewReadinessGet.value()[0],
            stockRoot.value()[0],
            stockRoot.value()[0] + stockDetail.value()[0],
            stockRoot.value()[0] + stockComparisonGet.value()[0],
            unitRoot.value()[0],
            unitRoot.value()[0] + unitDetail.value()[0],
            conversionRoot.value()[0],
            conversionRoot.value()[0] + conversionDetail.value()[0],
            priceDraftRoot.value()[0],
            priceDraftRoot.value()[0] + priceDraftGet.value()[0],
            readinessRoot.value()[0] + readinessGet.value()[0],
            mutationRoot.value()[0] + mutationGet.value()[0],
            mutationRoot.value()[0] + mutationAddBarcode.value()[0],
            mutationRoot.value()[0] + mutationDisable.value()[0],
            terminalRoot.value()[0] + terminalList.value()[0],
            rosterRoot.value()[0] + rosterList.value()[0],
            auditRoot.value()[0] + auditList.value()[0],
            draftRoot.value()[0],
            draftRoot.value()[0] + draftGet.value()[0],
            draftRoot.value()[0] + draftLatest.value()[0]);
        assertEquals(map(contract().get("paths")).keySet(), annotatedRoutes);
    }

    @Test
    void matchesActualIdentityResponseAndSecurityBoundary() {
        Map<?, ?> spec = contract();
        Map<?, ?> paths = map(spec.get("paths"));
        Map<?, ?> me = map(map(paths.get("/api/v1/auth/me")).get("get"));
        Map<?, ?> ping = map(map(paths.get("/api/v1/system/ping")).get("get"));
        Map<?, ?> context = map(map(paths.get("/api/v1/auth/context")).get("get"));
        Map<?, ?> signIn = map(map(paths.get("/api/v1/auth/password-login")).get("post"));
        Map<?, ?> logout = map(map(paths.get("/api/v1/auth/logout")).get("post"));
        Map<?, ?> catalog = map(map(paths.get("/api/v1/catalog/items/lookup")).get("get"));
        Map<?, ?> terminal = map(map(paths.get("/api/v1/terminals/eligible")).get("get"));
        assertEquals(Map.of("bearerAuth", java.util.List.of()),
            ((java.util.List<?>) terminal.get("security")).getFirst());
        assertEquals(Map.of("bearerAuth", java.util.List.of()),
            ((java.util.List<?>) catalog.get("security")).getFirst());
        assertEquals(Map.of("bearerAuth", java.util.List.of()), ((java.util.List<?>) me.get("security")).getFirst());
        assertEquals(java.util.List.of(), ping.get("security"));
        assertEquals(Map.of("bearerAuth", java.util.List.of()),
            ((java.util.List<?>) context.get("security")).getFirst());
        assertEquals(java.util.List.of(), signIn.get("security"));
        assertEquals(Map.of("bearerAuth", java.util.List.of()),
            ((java.util.List<?>) logout.get("security")).getFirst());
        assertEquals("fac.pos.identity.password-login-enabled", signIn.get("x-fac-feature-flag"));

        Map<?, ?> responses = map(me.get("responses"));
        assertEquals(Set.of("200", "401", "403"), responses.keySet());
        assertFalse(map(responses.get("401")).containsKey("content"),
            "Do not claim an error body that current security chain does not implement");
        assertFalse(map(responses.get("403")).containsKey("content"));
        Map<?, ?> schemas = map(map(spec.get("components")).get("schemas"));
        Map<?, ?> user = map(schemas.get("CurrentPosUser"));
        assertEquals(Set.of("id", "displayName"), Set.copyOf((java.util.List<?>) user.get("required")));
        assertEquals("uuid", map(map(user.get("properties")).get("id")).get("format"));
        Map<?, ?> authorized = map(schemas.get("CurrentPosContext"));
        assertEquals(Set.of("userId", "merchants"), Set.copyOf((java.util.List<?>) authorized.get("required")));
        Map<?, ?> terminalSchema = map(schemas.get("EligibleTerminalResponse"));
        assertEquals(Set.of("terminals"),
            Set.copyOf((java.util.List<?>) terminalSchema.get("required")));
        Map<?, ?> terminalItemSchema = map(schemas.get("EligibleTerminalSummary"));
        assertEquals(Set.of("id", "code"),
            Set.copyOf((java.util.List<?>) terminalItemSchema.get("required")));
        assertFalse(map(terminalItemSchema.get("properties")).containsKey("credential"));
        Map<?, ?> lookupSchema = map(schemas.get("CatalogLookupResult"));
        assertEquals(Set.of("status", "item"), Set.copyOf((java.util.List<?>) lookupSchema.get("required")));
        Map<?, ?> catalogStatus = map(map(lookupSchema.get("properties")).get("status"));
        assertEquals(Set.of("FOUND", "NOT_FOUND", "UNKNOWN"),
            Set.copyOf((java.util.List<?>) catalogStatus.get("enum")));
        Map<?, ?> audit = map(schemas.get("OwnerAuditHistoryResponse"));
        assertEquals(Set.of("merchantId", "events", "nextBeforeAt", "nextBeforeId"),
            Set.copyOf((java.util.List<?>) audit.get("required")));
        Map<?, ?> entry = map(schemas.get("OwnerAuditHistoryEntry"));
        var auditFields = map(entry.get("properties"));
        assertFalse(auditFields.containsKey("approvalReference"));
        assertFalse(auditFields.containsKey("providerReference"));
        assertFalse(auditFields.containsKey("payment"));
        assertEquals(11, ((java.util.List<?>) map(auditFields.get("action")).get("enum")).size());
        Map<?, ?> roster = map(schemas.get("OperatorRosterResponse"));
        assertEquals(Set.of("merchantId", "operators", "nextAfterUserId"),
            Set.copyOf((java.util.List<?>) roster.get("required")));
        Map<?, ?> rosterEntry = map(schemas.get("OperatorRosterEntry"));
        assertFalse(map(rosterEntry.get("properties")).containsKey("email"));
        assertFalse(map(rosterEntry.get("properties")).containsKey("identityId"));
        assertFalse(map(rosterEntry.get("properties")).containsKey("passwordHash"));
        Map<?, ?> historySchema = map(schemas.get("IdentityDraftHistoryResponse"));
        assertEquals(Set.of("drafts"), Set.copyOf((java.util.List<?>) historySchema.get("required")));
        Map<?, ?> summarySchema = map(schemas.get("IdentityDraftSummary"));
        assertEquals(Set.of("draftId", "version", "itemCount", "status", "updatedAt"),
            Set.copyOf((java.util.List<?>) summarySchema.get("required")));
        assertFalse(map(summarySchema.get("properties")).containsKey("items"));
        assertFalse(map(summarySchema.get("properties")).containsKey("total"));
        Map<?, ?> draftSchema = map(schemas.get("IdentityDraftResponse"));
        assertEquals(Set.of("draftId", "merchantId", "storeId", "terminalId",
            "version", "status", "items", "updatedAt"),
            Set.copyOf((java.util.List<?>) draftSchema.get("required")));
        assertEquals("UNPRICED",
            map(map(draftSchema.get("properties")).get("status")).get("const"));
        assertFalse(map(draftSchema.get("properties")).containsKey("total"));
        Map<?, ?> lineSchema = map(schemas.get("IdentityDraftLine"));
        assertEquals(Set.of("barcode", "stockCode", "description", "quantity"),
            Set.copyOf((java.util.List<?>) lineSchema.get("required")));
        assertFalse(map(lineSchema.get("properties")).containsKey("price"));
        Map<?, ?> loginSchema = map(schemas.get("PosPasswordLoginResponse"));
        assertEquals(Set.of("accessToken", "accessTokenExpiresAt", "user"),
            Set.copyOf((java.util.List<?>) loginSchema.get("required")));
        assertFalse(map(loginSchema.get("properties")).containsKey("refreshToken"));
    }

    @Test
    void futureErrorAndFinancialSchemasAreExplicitlyNotImplemented() {
        Map<?, ?> schemas = map(map(contract().get("components")).get("schemas"));
        for (String name : Set.of("ApiError", "ExternalOutcome", "FinancialOperationState")) {
            assertEquals("PROPOSED", map(schemas.get(name)).get("x-fac-lifecycle"));
        }
        Map<?, ?> operation = map(schemas.get("FinancialOperationState"));
        assertTrue(((java.util.List<?>) operation.get("enum")).contains("RECONCILIATION_REQUIRED"));
        Map<?, ?> outcome = map(schemas.get("ExternalOutcome"));
        assertTrue(((java.util.List<?>) outcome.get("enum")).contains("UNKNOWN"));
    }

    private static Map<?, ?> map(Object object) {
        assertTrue(object instanceof Map<?, ?>, "Expected a YAML mapping, got: " + object);
        return (Map<?, ?>) object;
    }

    @org.junit.jupiter.api.Test
    void stockHistoryAdvertisesOptionalExactFilterResponseMarker() {
        Map<?, ?> paths = map(contract().get("paths"));
        Map<?, ?> operation = map(map(paths.get("/api/v1/internal-stock-count-proposals")).get("get"));
        Map<?, ?> success = map(map(operation.get("responses")).get("200"));
        Map<?, ?> marker = map(map(success.get("headers")).get("X-POS-Stock-History-Filter"));
        assertEquals(Boolean.FALSE, marker.get("required"));
        assertEquals(java.util.List.of("exact-product-unit-v1"), map(marker.get("schema")).get("enum"));
    }

}
