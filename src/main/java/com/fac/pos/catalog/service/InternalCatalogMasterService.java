package com.fac.pos.catalog.service;

import com.fac.pos.catalog.model.InternalCatalogText;
import com.fac.pos.catalog.model.InternalCatalogSearchText;
import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.catalog.entity.InternalCatalogBarcode;
import com.fac.pos.catalog.entity.InternalCatalogProduct;
import com.fac.pos.catalog.model.CatalogItemSnapshot;
import com.fac.pos.catalog.model.CatalogLookupResult;
import com.fac.pos.catalog.repository.InternalCatalogBarcodeRepository;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import org.springframework.dao.OptimisticLockingFailureException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Server-internal, default-OFF INTERNAL catalog master foundation.
 * No HTTP endpoint, price, stock, tax, payment or external PMS fallback.
 */
@Service
@ConditionalOnProperty(prefix = "fac.pos.catalog", name = "internal-master-enabled",
    havingValue = "true")
public class InternalCatalogMasterService {
    /** Existing mobile product identity response accepts 1..200 aliases. */
    private static final int MAX_BARCODES_PER_PRODUCT = 200;

    public static final class BarcodeLimitReached extends RuntimeException {
        public BarcodeLimitReached() { super("Internal product barcode limit reached"); }
    }

    private final PosAuthorizationService authorization;
    private final InternalCatalogProductRepository products;
    private final InternalCatalogBarcodeRepository barcodes;
    private final PosAuditService audit;
    private final Clock clock;

    public InternalCatalogMasterService(PosAuthorizationService authorization,
            InternalCatalogProductRepository products, InternalCatalogBarcodeRepository barcodes,
            PosAuditService audit) {
        this.authorization = authorization;
        this.products = products;
        this.barcodes = barcodes;
        this.audit = audit;
        this.clock = Clock.systemUTC();
    }

    /** OWNER/MANAGER only. On duplicate/barcode/audit failure all writes roll back. */
    @Transactional
    public RegisteredProduct register(String verifiedActor, UUID merchantId, UUID storeId,
            String sku, String description, String barcode) {
        validateCode(sku);
        validateCode(barcode);
        validateDescription(description);
        var scope = authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        UUID productId = UUID.randomUUID();
        var now = clock.instant();
        products.saveAndFlush(new InternalCatalogProduct(
            productId, merchantId, sku, description, now));
        barcodes.saveAndFlush(new InternalCatalogBarcode(
            UUID.randomUUID(), merchantId, productId, barcode, now));
        audit.record(merchantId, storeId, null, scope.userId(),
            "INTERNAL_CATALOG_PRODUCT_CREATED", productId, null);
        return new RegisteredProduct(productId, merchantId, sku, description, barcode);
    }

    /** READ_CATALOG authorization for internal callers; no monetary fields. */
    @Transactional(readOnly = true)
    public Optional<CatalogItemSnapshot> findByBarcode(String verifiedActor,
            UUID merchantId, UUID storeId, String barcode) {
        validateCode(barcode);
        authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.READ_CATALOG);
        return findActiveBarcode(merchantId, barcode);
    }

    /**
     * Terminal-scoped INTERNAL identity lookup, independently default OFF.
     * Never falls back to PMS, adds an item to a sale, or grants price/stock.
     * An attested activated terminal and SELL permission are required before
     * any INTERNAL catalog read; terminal IDs in URLs are not credentials.
     */
    @Transactional(readOnly = true)
    public CatalogLookupResult lookupForAttestedTerminal(String verifiedActor,
            UUID merchantId, UUID storeId, UUID terminalId, String barcode) {
        validateCode(barcode);
        authorization.requireActiveTerminalForSale(
            verifiedActor, merchantId, storeId, terminalId);
        return findActiveBarcode(merchantId, barcode)
            .map(CatalogLookupResult::found)
            .orElseGet(CatalogLookupResult::notFound);
    }

    /** Exact merchant-scoped lookup of ACTIVE identity only, after authorization. */
    private Optional<CatalogItemSnapshot> findActiveBarcode(UUID merchantId, String barcode) {
        return barcodes.findByMerchantIdAndBarcode(merchantId, barcode)
            .flatMap(entry -> {
                if (!merchantId.equals(entry.getMerchantId()) || entry.getProductId() == null
                        || !barcode.equals(entry.getBarcode())) {
                    throw new IllegalStateException("Inconsistent catalog barcode identity");
                }
                return products.findByIdAndMerchantIdAndActiveTrue(entry.getProductId(), merchantId)
                    .map(product -> {
                        if (!entry.getProductId().equals(product.getId())
                                || !merchantId.equals(product.getMerchantId()) || !product.isActive()) {
                            throw new IllegalStateException("Inconsistent catalog product identity");
                        }
                        requireValidStoredCode(product.getSku());
                        requireValidStoredDescription(product);
                        return new CatalogItemSnapshot(barcode, product.getSku(), product.getDescription());
                    });
            });
    }

    /**
     * Identity-only admin list. Authorization happens BEFORE any product query.
     * Each product slice and its alias batch share one repeatable-read
     * snapshot. Offset pages are not a cross-request snapshot while
     * concurrent catalog writes occur.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ListedProducts listProducts(String verifiedActor, UUID merchantId, UUID storeId,
            int page, int limit) {
        return listProducts(verifiedActor, merchantId, storeId, page, limit, null);
    }

    /** Optional manager-only literal identity search, never a sale or priced lookup. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ListedProducts listProducts(String verifiedActor, UUID merchantId, UUID storeId,
            int page, int limit, String query) {
        if (merchantId == null || storeId == null || page < 0 || page > 1000
                || limit < 1 || limit > 50) {
            throw new IllegalArgumentException("Invalid catalog page");
        }
        if (!InternalCatalogSearchText.validOptional(query)) {
            throw new IllegalArgumentException("Invalid catalog search");
        }
        authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        return listAuthorizedIdentities(merchantId, storeId, page, limit, query);
    }

    /**
     * Store/operator/terminal-verified INTERNAL text search, never pricing
     * or availability. The terminal is rechecked BEFORE tenant database reads.
     * Reuses the existing literal SKU/description + exact barcode query and
     * deterministic bounded identity-only product paging.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ListedProducts searchForAttestedTerminal(String verifiedActor,
            UUID merchantId, UUID storeId, UUID terminalId,
            String query, int page, int limit) {
        if (merchantId == null || storeId == null || terminalId == null ||
                page < 0 || page > 1000 || limit < 1 || limit > 20 ||
                !InternalCatalogSearchText.validRequired(query)) {
            throw new IllegalArgumentException("Invalid internal identity search");
        }
        authorization.requireActiveTerminalForSale(
            verifiedActor, merchantId, storeId, terminalId);
        return listAuthorizedIdentities(merchantId, storeId, page, limit, query);
    }

    /**
     * Only call AFTER independent administrator or trusted-terminal authorization.
     * No provider, monetary fields, inventory balance or category approval.
     */
    private ListedProducts listAuthorizedIdentities(UUID merchantId, UUID storeId,
            int page, int limit, String query) {
        var sort = Sort.by(Sort.Direction.DESC, "createdAt", "id");
        var pageable = PageRequest.of(page, limit, sort);
        var slice = query == null || query.isBlank()
            ? products.findByMerchantIdAndActiveTrue(merchantId, pageable)
            : products.searchActiveMerchantIdentity(merchantId, query, pageable);
        var rows = slice.getContent();
        boolean next = slice.hasNext();
        if (rows.size() > limit || (next && rows.size() != limit)) {
            throw new IllegalStateException("Inconsistent catalog product page size");
        }
        var seenProductIds = new HashSet<UUID>();
        var seenSkus = new HashSet<String>();
        InternalCatalogProduct previous = null;
        for (var product : rows) {
            if (product == null || product.getId() == null || !merchantId.equals(product.getMerchantId())
                    || !product.isActive() || product.getCreatedAt() == null
                    || !seenProductIds.add(product.getId())) {
                throw new IllegalStateException("Inconsistent catalog product identity");
            }
            if (previous != null && !strictlyOlderProduct(product, previous)) {
                throw new IllegalStateException("Inconsistent catalog product order");
            }
            previous = product;
            requireValidStoredCode(product.getSku());
            if (!seenSkus.add(product.getSku())) {
                throw new IllegalStateException("Inconsistent catalog SKU identity");
            }
        }
        if (rows.isEmpty()) {
            return new ListedProducts(merchantId, storeId, page, limit, false, List.of());
        }
        var ids = rows.stream().map(InternalCatalogProduct::getId).toList();
        // A valid product page contains at most 200 aliases per row.
        // Fetch one extra witness so historical overflow is rejected, never
        // silently truncated. Bound materialization in the database query.
        int maxAliases = ids.size() * MAX_BARCODES_PER_PRODUCT;
        var pageAliases = barcodes.findByMerchantIdAndProductIdInOrderByBarcodeAsc(
            merchantId, ids, PageRequest.of(0, maxAliases + 1));
        if (pageAliases.size() > maxAliases) {
            throw new IllegalStateException("Internal catalog barcode limit exceeded");
        }
        Map<UUID, List<String>> codesByProduct = new HashMap<>();
        var seenBarcodes = new HashSet<String>();
        for (var code : pageAliases) {
            if (code == null || !merchantId.equals(code.getMerchantId()) ||
                    !seenProductIds.contains(code.getProductId()) || code.getBarcode() == null ||
                    !seenBarcodes.add(code.getBarcode())) {
                throw new IllegalStateException("Inconsistent catalog tenant identity");
            }
            requireValidStoredCode(code.getBarcode());
            var aliases = codesByProduct.computeIfAbsent(code.getProductId(), ignored -> new ArrayList<>());
            if (aliases.size() >= MAX_BARCODES_PER_PRODUCT) {
                // Do not truncate historical out-of-contract identities.
                throw new IllegalStateException("Internal catalog barcode limit exceeded");
            }
            aliases.add(code.getBarcode());
        }
        var items = rows.stream().map(product -> {
            requireValidStoredDescription(product);
            var codes = codesByProduct.get(product.getId());
            if (codes == null || codes.isEmpty()) {
                // Never pass an incomplete product/empty barcode as trustworthy.
                throw new IllegalStateException("Incomplete internal catalog identity");
            }
            return new ListedProduct(product.getId(), product.getSku(),
                product.getDescription(), List.copyOf(codes));
        }).toList();
        // hasNext describes an admissible next request, not total catalog completeness.
        return new ListedProducts(merchantId, storeId, page, limit,
            page < 1000 && next, List.copyOf(items));
    }

    private static boolean strictlyOlderProduct(InternalCatalogProduct row, InternalCatalogProduct previous) {
        int time = row.getCreatedAt().compareTo(previous.getCreatedAt());
        if (time != 0) return time < 0;
        // PostgreSQL compares UUID bytes unsigned; java.util.UUID.compareTo
        // uses signed longs and disagrees at the high-bit boundary.
        int high = Long.compareUnsigned(row.getId().getMostSignificantBits(),
            previous.getId().getMostSignificantBits());
        return high < 0 || (high == 0 && Long.compareUnsigned(row.getId().getLeastSignificantBits(),
            previous.getId().getLeastSignificantBits()) < 0);
    }

    /** An INTERNAL identity is NOT a priced/stocked product or sellable quote. */
    public record ListedProduct(UUID id, String sku, String description,
            List<String> barcodes) {}

    public record ListedProducts(UUID merchantId, UUID storeId, int page,
            int limit, boolean hasNext, List<ListedProduct> products) {}

    /** Privileged identity/version read for future explicit edit admissions. */
    @Transactional(readOnly = true)
    public AdminProduct readAdminProduct(String verifiedActor, UUID merchantId,
            UUID storeId, UUID productId) {
        if (productId == null) throw new IllegalArgumentException("Invalid product ID");
        authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        return toAdminProduct(requireActiveProduct(merchantId, productId));
    }

    /**
     * Exact expected row version and Hibernate @Version prevent lost updates.
     * Business mutation + audit share this transaction; no SKU/barcode edit.
     */
    @Transactional
    public AdminProduct renameDescription(String verifiedActor, UUID merchantId,
            UUID storeId, UUID productId, Long expectedVersion, String description) {
        validateProductMutation(productId, expectedVersion);
        validateDescription(description);
        var scope = authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        var product = requireActiveProduct(merchantId, productId);
        requireExpectedVersion(product, expectedVersion);
        if (product.getDescription().equals(description)) {
            throw new IllegalArgumentException("Unchanged product description");
        }
        product.renameDescription(description, clock.instant());
        var saved = products.saveAndFlush(product);
        audit.record(merchantId, storeId, null, scope.userId(),
            "INTERNAL_CATALOG_PRODUCT_UPDATED", productId, null);
        return toAdminProduct(saved);
    }

    /**
     * Append one immutable barcode alias for an active internal product.
     * The existing (merchant,barcode) unique constraint forbids assigning a
     * barcode to another product or re-adding an old/disabled product's alias.
     * A dirty @Version parent row serializes concurrent edits using the exact
     * product version returned by an authenticated detail read.
     *
     * Neither this alias nor its receipt is sellable price or stock evidence.
     */
    @Transactional
    public AdminProduct addBarcodeAlias(String verifiedActor, UUID merchantId,
            UUID storeId, UUID productId, Long expectedVersion, String barcode) {
        validateProductMutation(productId, expectedVersion);
        validateCode(barcode);
        var scope = authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        var product = requireActiveProduct(merchantId, productId);
        requireExpectedVersion(product, expectedVersion);

        if (barcodes.countByMerchantIdAndProductId(merchantId, productId)
                >= MAX_BARCODES_PER_PRODUCT) {
            throw new BarcodeLimitReached();
        }
        // Concurrent alias appends must win the same versioned parent CAS
        // before inserting; two readers of count 199 cannot both commit.
        var now = clock.instant();
        product.markBarcodeAliasAdded(now);
        var saved = products.saveAndFlush(product);
        // Never change or replace an old alias. Transaction rollback includes
        // the version bump when the merchant-scoped unique insert fails.
        barcodes.saveAndFlush(new InternalCatalogBarcode(
            UUID.randomUUID(), merchantId, productId, barcode, now));
        audit.record(merchantId, storeId, null, scope.userId(),
            "INTERNAL_CATALOG_BARCODE_ADDED", productId, null);
        return toAdminProduct(saved);
    }

    /** Soft-disable retains merchant SKU and every exact barcode reservation. */
    @Transactional
    public AdminProduct disableProduct(String verifiedActor, UUID merchantId,
            UUID storeId, UUID productId, Long expectedVersion) {
        validateProductMutation(productId, expectedVersion);
        var scope = authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        var product = requireActiveProduct(merchantId, productId);
        requireExpectedVersion(product, expectedVersion);
        product.disable(clock.instant());
        var saved = products.saveAndFlush(product);
        audit.record(merchantId, storeId, null, scope.userId(),
            "INTERNAL_CATALOG_PRODUCT_DISABLED", productId, null);
        return toAdminProduct(saved);
    }

    private InternalCatalogProduct requireActiveProduct(UUID merchantId, UUID productId) {
        return products.findByIdAndMerchantIdAndActiveTrue(productId, merchantId)
            .orElseThrow(() -> new NoSuchElementException("Internal product not found"));
    }

    private static void validateProductMutation(UUID id, Long expectedVersion) {
        if (id == null || expectedVersion == null || expectedVersion < 0) {
            throw new IllegalArgumentException("Invalid product mutation");
        }
    }

    private static void requireExpectedVersion(InternalCatalogProduct product,
            Long expectedVersion) {
        if (!expectedVersion.equals(product.getRowVersion())) {
            throw new OptimisticLockingFailureException("Stale internal product version");
        }
    }

    private static AdminProduct toAdminProduct(InternalCatalogProduct product) {
        if (product.getRowVersion() == null) {
            throw new IllegalStateException("Missing product row version");
        }
        return new AdminProduct(product.getId(), product.getMerchantId(),
            product.getSku(), product.getDescription(),
            product.isActive(), product.getRowVersion());
    }

    public record AdminProduct(UUID id, UUID merchantId, String sku,
            String description, boolean active, long version) {}

    private static void validateCode(String value) {
        if (value == null || !value.matches("[A-Za-z0-9._-]{1,64}")) {
            throw new IllegalArgumentException("Invalid catalog identity");
        }
    }

    /** Reuse the existing exact code admission without disclosing malformed stored data. */
    private static void requireValidStoredCode(String value) {
        try {
            validateCode(value);
        } catch (IllegalArgumentException invalid) {
            throw new IllegalStateException("Invalid stored catalog code");
        }
    }

    /** Do not publish historical labels that bypassed the current write admission. */
    private static void requireValidStoredDescription(InternalCatalogProduct product) {
        if (!InternalCatalogText.validLabel(product.getDescription(), 200)) {
            throw new IllegalStateException("Invalid stored catalog description");
        }
    }

    private static void validateDescription(String description) {
        if (!InternalCatalogText.validLabel(description, 200)) {
            throw new IllegalArgumentException("Invalid product description");
        }
    }

    public record RegisteredProduct(UUID id, UUID merchantId,
            String sku, String description, String barcode) {
        public RegisteredProduct {
            Objects.requireNonNull(id);
            Objects.requireNonNull(merchantId);
            Objects.requireNonNull(sku);
            Objects.requireNonNull(description);
            Objects.requireNonNull(barcode);
        }
    }
}
