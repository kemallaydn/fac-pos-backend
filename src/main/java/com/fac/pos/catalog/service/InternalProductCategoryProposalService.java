package com.fac.pos.catalog.service;

import com.fac.pos.catalog.model.InternalCatalogText;
import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.catalog.entity.InternalCategoryProposal;
import com.fac.pos.catalog.entity.InternalCatalogProduct;
import com.fac.pos.catalog.entity.InternalProductCategoryProposal;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import com.fac.pos.catalog.repository.InternalCategoryProposalRepository;
import com.fac.pos.catalog.repository.InternalProductCategoryProposalRepository;
import java.time.Clock;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Default-OFF merchant-owned taxonomy proposals, not approved category facts.
 * No HTTP, price, stock, unit, quote, sale or provider routing integration.
 */
@Service
@ConditionalOnProperty(prefix = "fac.pos.catalog",
    name = "internal-category-proposal-enabled", havingValue = "true")
public class InternalProductCategoryProposalService {
    private final PosAuthorizationService authorization;
    private final InternalCatalogProductRepository products;
    private final InternalCategoryProposalRepository categories;
    private final InternalProductCategoryProposalRepository assignments;
    private final PosAuditService audit;
    private final Clock clock;

    public InternalProductCategoryProposalService(PosAuthorizationService authorization,
            InternalCatalogProductRepository products,
            InternalCategoryProposalRepository categories,
            InternalProductCategoryProposalRepository assignments,
            PosAuditService audit) {
        this.authorization = authorization;
        this.products = products;
        this.categories = categories;
        this.assignments = assignments;
        this.audit = audit;
        this.clock = Clock.systemUTC();
    }

    /** Codes reserve one merchant-wide exact identity; category values are proposals. */
    @Transactional
    public CategoryReceipt proposeCategory(String verifiedActor, UUID merchantId, UUID storeId,
            String code, String displayName) {
        if (merchantId == null || storeId == null) {
            throw new IllegalArgumentException("Missing category proposal scope");
        }
        // Validation is intentionally identical to the immutable JPA constructor.
        if (code == null || !code.matches("[A-Z][A-Z0-9_-]{0,31}")
                || !InternalCatalogText.validLabel(displayName, 120)) {
            throw new IllegalArgumentException("Invalid category proposal");
        }
        var scope = authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        var candidate = new InternalCategoryProposal(UUID.randomUUID(),
            merchantId, storeId, code, displayName, scope.userId(), clock.instant());
        var saved = categories.saveAndFlush(candidate);
        audit.record(merchantId, storeId, null, scope.userId(),
            "INTERNAL_CATEGORY_PROPOSED", saved.getId(), null);
        return categoryReceipt(saved, merchantId);
    }

    /**
     * Same-merchant product and category only, append-only relationship.
     * DB FKs and unique pair reject cross-tenant or duplicate associations.
     */
    @Transactional
    public AssignmentReceipt proposeProductCategory(String verifiedActor,
            UUID merchantId, UUID storeId, UUID productId, UUID categoryId) {
        if (merchantId == null || storeId == null || productId == null || categoryId == null) {
            throw new IllegalArgumentException("Missing product category proposal identity");
        }
        var scope = authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        var product = products.findByIdAndMerchantIdAndActiveTrue(productId, merchantId)
            .orElseThrow(() -> new NoSuchElementException("Internal product unavailable"));
        if (!productId.equals(product.getId()) || !merchantId.equals(product.getMerchantId()) || !product.isActive()) {
            throw new IllegalStateException("Inconsistent internal product scope");
        }
        var category = categories.findByIdAndMerchantIdAndStatus(categoryId, merchantId,
            InternalCategoryProposal.Status.PROPOSED_UNVERIFIED)
            .orElseThrow(() -> new NoSuchElementException("Category proposal unavailable"));
        requireExactCategory(category, merchantId, categoryId);
        var candidate = new InternalProductCategoryProposal(UUID.randomUUID(),
            merchantId, storeId, productId, categoryId, scope.userId(), clock.instant());
        var saved = assignments.saveAndFlush(candidate);
        audit.record(merchantId, storeId, null, scope.userId(),
            "INTERNAL_PRODUCT_CATEGORY_PROPOSED", saved.getId(), null);
        return assignmentReceipt(saved, merchantId, productId);
    }

    /** Merchant-wide category proposals; privileged store authorization first. */
    @Transactional(readOnly = true)
    public CategoryPage listCategories(String verifiedActor, UUID merchantId, UUID storeId,
            int page, int limit) {
        validatePage(merchantId, storeId, page, limit);
        authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        var slice = categories.findByMerchantIdAndStatus(
            merchantId, InternalCategoryProposal.Status.PROPOSED_UNVERIFIED,
            PageRequest.of(page, limit, Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        var rows = checkedPage(slice, limit, InternalCategoryProposal::getId,
            InternalCategoryProposal::getCategoryCode).stream()
            .map(row -> categoryReceipt(row, merchantId)).toList();
        return new CategoryPage(merchantId, storeId, page, limit,
            page < 1000 && slice.hasNext(), List.copyOf(rows));
    }

    /** Assignments are merchant-wide; never authoritative category routing. */
    @Transactional(readOnly = true)
    public AssignmentPage listProductCategories(String verifiedActor, UUID merchantId,
            UUID storeId, UUID productId, int page, int limit) {
        validatePage(merchantId, storeId, page, limit);
        if (productId == null) throw new IllegalArgumentException("Missing product ID");
        authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        var slice = assignments.findByMerchantIdAndProductIdAndStatus(
            merchantId, productId, InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED,
            PageRequest.of(page, limit, Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        var rows = checkedPage(slice, limit, InternalProductCategoryProposal::getId,
            InternalProductCategoryProposal::getCategoryId).stream()
            .map(row -> assignmentReceipt(row, merchantId, productId)).toList();
        return new AssignmentPage(merchantId, storeId, productId, page, limit,
            page < 1000 && slice.hasNext(), List.copyOf(rows));
    }


    /**
     * Reverse category -> active product identity, still only proposal history.
     * A trusted merchant manager is checked BEFORE category, join or product reads.
     * The active links and identities share one request-start snapshot, not
     * a promise of instant revocation or a snapshot across multiple pages.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CategoryProductPage listProposedCategoryProducts(String verifiedActor,
            UUID merchantId, UUID storeId, UUID categoryId, int page, int limit) {
        validatePage(merchantId, storeId, page, limit);
        if (categoryId == null) {
            throw new IllegalArgumentException("Missing category proposal ID");
        }
        authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        var category = categories.findByIdAndMerchantIdAndStatus(
            categoryId, merchantId, InternalCategoryProposal.Status.PROPOSED_UNVERIFIED)
            .orElseThrow(() -> new NoSuchElementException("Category proposal unavailable"));
        requireExactCategory(category, merchantId, categoryId);

        var slice = assignments.findActiveProductHistoryForCategory(
            merchantId, categoryId, InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED,
            PageRequest.of(page, limit, Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        var links = checkedPage(slice, limit, InternalProductCategoryProposal::getId,
            InternalProductCategoryProposal::getProductId);
        for (var link : links) {
            if (!merchantId.equals(link.getMerchantId())
                    || !categoryId.equals(link.getCategoryId())
                    || link.getStatus() != InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED) {
                throw new IllegalStateException("Inconsistent category proposal identity");
            }
        }
        var productIds = links.stream().map(InternalProductCategoryProposal::getProductId).toList();
        var returnedProducts = productIds.isEmpty() ? List.<InternalCatalogProduct>of() :
            products.findByMerchantIdAndIdInAndActiveTrue(merchantId, productIds);
        var requestedIds = new HashSet<>(productIds);
        if (returnedProducts.size() != productIds.size()) {
            throw new IllegalStateException("Inconsistent category product page");
        }
        Map<UUID, InternalCatalogProduct> found = returnedProducts.stream()
            .peek(item -> {
                if (item == null || !requestedIds.contains(item.getId())
                        || !item.isActive() || !merchantId.equals(item.getMerchantId())) {
                    throw new IllegalStateException("Inconsistent category product identity");
                }
            })
            .collect(Collectors.toMap(InternalCatalogProduct::getId, Function.identity(),
                (first, duplicate) -> { throw new IllegalStateException("Repeated category product identity"); }));
        var rows = links.stream().map(link -> {
            var item = found.get(link.getProductId());
            if (item == null || !item.isActive() || !merchantId.equals(item.getMerchantId())) {
                // A coherent snapshot must contain every identity selected by the page.
                throw new IllegalStateException("Category proposal product unavailable");
            }
            if (!InternalCatalogText.validLabel(item.getDescription(), 200)) {
                throw new IllegalStateException("Invalid stored category product description");
            }
            return new CategoryProductEntry(link.getId(), link.getOriginStoreId(),
                item.getId(), item.getSku(), item.getDescription(), link.getStatus());
        }).toList();
        return new CategoryProductPage(merchantId, storeId, categoryId,
            category.getStatus(), page, limit, page < 1000 && slice.hasNext(), List.copyOf(rows));
    }

    /** Reject impossible slices and repeated exact identities before a second repository read. */
    private static <T> List<T> checkedPage(Slice<T> slice, int limit,
            Function<T, UUID> id, Function<T, ?> uniqueLink) {
        var rows = slice.getContent();
        if (rows.size() > limit || (slice.hasNext() && rows.size() != limit)) {
            throw new IllegalStateException("Inconsistent category proposal page");
        }
        Set<UUID> ids = new HashSet<>();
        Set<Object> links = new HashSet<>();
        for (var row : rows) {
            if (row == null || id.apply(row) == null || uniqueLink.apply(row) == null
                    || !ids.add(id.apply(row)) || !links.add(uniqueLink.apply(row))) {
                throw new IllegalStateException("Repeated or incomplete category proposal identity");
            }
        }
        return rows;
    }

    private static void requireExactCategory(InternalCategoryProposal category,
            UUID merchantId, UUID categoryId) {
        if (!categoryId.equals(category.getId())) {
            throw new IllegalStateException("Inconsistent category proposal identity");
        }
        categoryReceipt(category, merchantId);
    }

    private static void validatePage(UUID merchantId, UUID storeId, int page, int limit) {
        if (merchantId == null || storeId == null || page < 0 || page > 1000
                || limit < 1 || limit > 50) {
            throw new IllegalArgumentException("Invalid category proposal page");
        }
    }

    private static CategoryReceipt categoryReceipt(InternalCategoryProposal value,
            UUID merchantId) {
        if (!merchantId.equals(value.getMerchantId())
                || value.getStatus() != InternalCategoryProposal.Status.PROPOSED_UNVERIFIED) {
            throw new IllegalStateException("Inconsistent category proposal identity");
        }
        if (!InternalCatalogText.validLabel(value.getDisplayName(), 120)) {
            throw new IllegalStateException("Invalid stored category display name");
        }
        return new CategoryReceipt(value.getId(), value.getMerchantId(),
            value.getOriginStoreId(), value.getCategoryCode(), value.getDisplayName(),
            value.getStatus());
    }

    private static AssignmentReceipt assignmentReceipt(InternalProductCategoryProposal value,
            UUID merchantId, UUID productId) {
        if (!merchantId.equals(value.getMerchantId())
                || !productId.equals(value.getProductId())
                || value.getStatus() != InternalProductCategoryProposal.Status.PROPOSED_UNVERIFIED) {
            throw new IllegalStateException("Inconsistent product category proposal identity");
        }
        return new AssignmentReceipt(value.getId(), value.getMerchantId(),
            value.getOriginStoreId(), value.getProductId(),
            value.getCategoryId(), value.getStatus());
    }

    public record CategoryReceipt(UUID id, UUID merchantId, UUID originStoreId,
        String code, String displayName, InternalCategoryProposal.Status status) {}
    public record AssignmentReceipt(UUID id, UUID merchantId, UUID originStoreId,
        UUID productId, UUID categoryId, InternalProductCategoryProposal.Status status) {}
    public record CategoryPage(UUID merchantId, UUID storeId,
        int page, int limit, boolean hasNext, List<CategoryReceipt> categories) {}
    public record AssignmentPage(UUID merchantId, UUID storeId, UUID productId,
        int page, int limit, boolean hasNext, List<AssignmentReceipt> assignments) {}
    public record CategoryProductEntry(UUID proposalId, UUID originStoreId,
        UUID productId, String sku, String description,
        InternalProductCategoryProposal.Status status) {}
    public record CategoryProductPage(UUID merchantId, UUID storeId, UUID categoryId,
        InternalCategoryProposal.Status status, int page, int limit,
        boolean hasNext, List<CategoryProductEntry> products) {}
}
