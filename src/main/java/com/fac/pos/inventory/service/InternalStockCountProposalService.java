package com.fac.pos.inventory.service;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.catalog.entity.InternalUnitDefinitionProposal;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import com.fac.pos.catalog.repository.InternalUnitDefinitionProposalRepository;
import com.fac.pos.inventory.entity.InternalStockCountProposal;
import com.fac.pos.inventory.entity.InternalStockCountProposal.Status;
import com.fac.pos.inventory.repository.InternalStockCountProposalRepository;
import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Historical store stock-count proposals ONLY. Default OFF, no HTTP endpoint.
 * This does not calculate available stock, issue an adjustment, reserve goods,
 * authorize units, or participate in sale, quote, payment or fiscal flows.
 */
@Service
@ConditionalOnProperty(prefix = "fac.pos.inventory",
    name = "stock-count-proposal-enabled", havingValue = "true")
public class InternalStockCountProposalService {
    private final PosAuthorizationService authorization;
    private final InternalCatalogProductRepository products;
    private final InternalUnitDefinitionProposalRepository units;
    private final InternalStockCountProposalRepository observations;
    private final PosAuditService audit;
    private final Clock clock;

    public InternalStockCountProposalService(PosAuthorizationService authorization,
            InternalCatalogProductRepository products,
            InternalUnitDefinitionProposalRepository units,
            InternalStockCountProposalRepository observations, PosAuditService audit) {
        this.authorization = authorization;
        this.products = products;
        this.units = units;
        this.observations = observations;
        this.audit = audit;
        this.clock = Clock.systemUTC();
    }

    /**
     * Quantity atoms mean integer subunits at the explicitly proposed unit's
     * fractional-digit scale. The unit proposal is NOT certified measurement.
     * Repeated observations are separate history, never replacements/balances.
     */
    @Transactional
    public Receipt propose(String verifiedActor, UUID merchantId, UUID storeId,
            UUID productId, UUID unitProposalId, long quantityAtoms) {
        if (merchantId == null || storeId == null || productId == null
                || unitProposalId == null || quantityAtoms < 0
                || quantityAtoms > InternalStockCountProposal.MAX_QUANTITY_ATOMS) {
            throw new IllegalArgumentException("Invalid unverified stock count proposal");
        }
        var scope = authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        var product = products.findByIdAndMerchantIdAndActiveTrue(productId, merchantId)
            .orElseThrow(() -> new NoSuchElementException("Internal product unavailable"));
        if (!productId.equals(product.getId()) || !merchantId.equals(product.getMerchantId())
                || !product.isActive()) {
            throw new IllegalStateException("Inconsistent internal product scope");
        }
        var unit = units.findByIdAndMerchantIdAndStatus(unitProposalId, merchantId,
            InternalUnitDefinitionProposal.Status.PROPOSED_UNVERIFIED)
            .orElseThrow(() -> new NoSuchElementException("Unit proposal unavailable"));
        if (!unitProposalId.equals(unit.getId()) || !merchantId.equals(unit.getMerchantId())
                || unit.getStatus() != InternalUnitDefinitionProposal.Status.PROPOSED_UNVERIFIED) {
            throw new IllegalStateException("Inconsistent unit proposal scope");
        }
        var candidate = new InternalStockCountProposal(UUID.randomUUID(),
            merchantId, storeId, productId, unitProposalId,
            quantityAtoms, scope.userId(), clock.instant());
        var saved = observations.saveAndFlush(candidate);
        var receipt = receiptExact(saved, merchantId, storeId, candidate.getId());
        if (!productId.equals(receipt.productId())
                || !unitProposalId.equals(receipt.unitProposalId())
                || receipt.quantityAtoms() != quantityAtoms
                || !scope.userId().equals(saved.getObservedBy())) {
            throw new IllegalStateException("Inconsistent saved count proposal evidence");
        }
        audit.record(merchantId, storeId, null, scope.userId(),
            "INTERNAL_STOCK_COUNT_PROPOSED", receipt.id(), null);
        return receipt;
    }

    /** A different store must not read this store's count history. */
    @Transactional(readOnly = true)
    public Receipt read(String verifiedActor, UUID merchantId, UUID storeId, UUID id) {
        if (merchantId == null || storeId == null || id == null) {
            throw new IllegalArgumentException("Missing count proposal scope or ID");
        }
        authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        return findExact(merchantId, storeId, id);
    }


    /**
     * Compare TWO historical, independently UNVERIFIED store observations.
     * No availability, reserved quantity, adjustment, approval or sale authority.
     * Orientation is caller-selected: signed toAtoms - fromAtoms (not stock movement).
     */
    @Transactional(readOnly = true)
    public Comparison compare(String verifiedActor, UUID merchantId, UUID storeId,
            UUID fromId, UUID toId) {
        if (merchantId == null || storeId == null || fromId == null || toId == null
                || fromId.equals(toId)) {
            throw new IllegalArgumentException("Invalid unverified observation comparison");
        }
        authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        var from = findExact(merchantId, storeId, fromId);
        var to = findExact(merchantId, storeId, toId);
        if (!from.productId().equals(to.productId())
                || !from.unitProposalId().equals(to.unitProposalId())) {
            // Mismatched product or unapproved unit dimensions cannot be subtracted.
            throw new NoSuchElementException("Incompatible count proposal identities");
        }
        return new Comparison(merchantId, storeId, from.productId(),
            from.unitProposalId(), fromId, toId, from.quantityAtoms(),
            to.quantityAtoms(), Math.subtractExact(to.quantityAtoms(),
                from.quantityAtoms()), ComparisonStatus.COMPARISON_ONLY_UNVERIFIED);
    }

    /** Bounded store-only historical reads; no aggregation into current stock. */
    @Transactional(readOnly = true)
    public Page list(String verifiedActor, UUID merchantId, UUID storeId,
            int page, int limit) {
        return listHistory(verifiedActor, merchantId, storeId, null, null, page, limit);
    }

    /** Exact historical pair, not a claim about current product or approved unit. */
    @Transactional(readOnly = true)
    public Page listByDimension(String verifiedActor, UUID merchantId, UUID storeId,
            UUID productId, UUID unitProposalId, int page, int limit) {
        if (productId == null || unitProposalId == null) {
            throw new IllegalArgumentException("Missing stock observation filter pair");
        }
        return listHistory(verifiedActor, merchantId, storeId, productId, unitProposalId,
            page, limit);
    }

    private Page listHistory(String verifiedActor, UUID merchantId, UUID storeId,
            UUID productId, UUID unitProposalId, int page, int limit) {
        if (merchantId == null || storeId == null || page < 0
                || page > 1000 || limit < 1 || limit > 50) {
            throw new IllegalArgumentException("Invalid count proposal page");
        }
        authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        var pageable = PageRequest.of(page, limit, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        var slice = productId == null
            ? observations.findByMerchantIdAndStoreIdAndStatus(
                merchantId, storeId, Status.PROPOSED_UNVERIFIED, pageable)
            : observations.findByMerchantIdAndStoreIdAndProductIdAndUnitProposalIdAndStatus(
                merchantId, storeId, productId, unitProposalId, Status.PROPOSED_UNVERIFIED, pageable);
        var content = slice.getContent();
        boolean next = slice.hasNext();
        if (content.size() > limit || (next && content.size() != limit)) {
            throw new IllegalStateException("Inconsistent stock observation page size");
        }
        var ids = new HashSet<UUID>();
        var rows = content.stream().map(row -> {
            var receipt = receiptScoped(row, merchantId, storeId);
            if (productId != null && (!productId.equals(receipt.productId())
                    || !unitProposalId.equals(receipt.unitProposalId()))) {
                throw new IllegalStateException("Inconsistent stock observation filter pair");
            }
            if (!ids.add(receipt.id())) {
                throw new IllegalStateException("Duplicate stock observation identity");
            }
            return receipt;
        }).toList();
        return new Page(merchantId, storeId, page, limit,
            page < 1000 && next, List.copyOf(rows));
    }

    private Receipt findExact(UUID merchantId, UUID storeId, UUID id) {
        return receiptExact(observations.findByIdAndMerchantIdAndStoreIdAndStatus(
            id, merchantId, storeId, Status.PROPOSED_UNVERIFIED)
            .orElseThrow(() -> new NoSuchElementException("Count proposal unavailable")),
            merchantId, storeId, id);
    }

    private static Receipt receiptExact(InternalStockCountProposal proposal,
            UUID merchantId, UUID storeId, UUID id) {
        var receipt = receiptScoped(proposal, merchantId, storeId);
        if (!id.equals(receipt.id())) {
            throw new IllegalStateException("Inconsistent unverified count identity");
        }
        return receipt;
    }

    private static Receipt receiptScoped(InternalStockCountProposal proposal,
            UUID merchantId, UUID storeId) {
        if (proposal == null || !merchantId.equals(proposal.getMerchantId())
                || !storeId.equals(proposal.getStoreId())
                || proposal.getStatus() != Status.PROPOSED_UNVERIFIED) {
            throw new IllegalStateException("Inconsistent unverified count scope");
        }
        if (proposal.getId() == null || proposal.getProductId() == null
                || proposal.getUnitProposalId() == null || proposal.getQuantityAtoms() < 0
                || proposal.getQuantityAtoms() > InternalStockCountProposal.MAX_QUANTITY_ATOMS) {
            throw new IllegalStateException("Invalid persisted observation evidence");
        }
        return new Receipt(proposal.getId(), proposal.getMerchantId(),
            proposal.getStoreId(), proposal.getProductId(),
            proposal.getUnitProposalId(), proposal.getQuantityAtoms(),
            proposal.getStatus());
    }

    /** Not a stock ledger adjustment, reserved stock, quote or certified unit. */
    public enum ComparisonStatus { COMPARISON_ONLY_UNVERIFIED }

    public record Comparison(UUID merchantId, UUID storeId, UUID productId,
        UUID unitProposalId, UUID fromId, UUID toId, long fromCountAtoms,
        long toCountAtoms, long deltaCountAtoms, ComparisonStatus status) {}

    /** Explicitly no sellable quantity, balance, availability or approver. */
    public record Receipt(UUID id, UUID merchantId, UUID storeId,
        UUID productId, UUID unitProposalId, long quantityAtoms, Status status) {}

    public record Page(UUID merchantId, UUID storeId, int page, int limit,
        boolean hasNext, List<Receipt> observations) {}
}
