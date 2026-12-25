package com.fac.pos.catalog.service;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.catalog.entity.InternalUnitDefinitionProposal;
import com.fac.pos.catalog.entity.InternalUnitDefinitionProposal.Dimension;
import com.fac.pos.catalog.entity.InternalUnitDefinitionProposal.Status;
import com.fac.pos.catalog.repository.InternalUnitDefinitionProposalRepository;
import java.time.Clock;
import java.util.List;
import java.util.HashSet;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Source-only unit definition proposal ledger, separately default OFF.
 * No HTTP, checkout, stock, price, weighted barcode or conversion authority.
 */
@Service
@ConditionalOnProperty(prefix = "fac.pos.catalog", name = "internal-unit-proposal-enabled",
        havingValue = "true")
public class InternalUnitDefinitionProposalService {
    private final PosAuthorizationService authorization;
    private final InternalUnitDefinitionProposalRepository proposals;
    private final PosAuditService audit;
    private final Clock clock;

    public InternalUnitDefinitionProposalService(PosAuthorizationService authorization,
            InternalUnitDefinitionProposalRepository proposals, PosAuditService audit) {
        this.authorization = authorization;
        this.proposals = proposals;
        this.audit = audit;
        this.clock = Clock.systemUTC();
    }

    /**
     * Active OWNER or MANAGER only. A code's dimension and proposed precision
     * are operator-provided, NOT inferred or approved conversions.
     * The unique (merchant,code) constraint forbids silent redefinition.
     */
    @Transactional
    public UnitProposalReceipt propose(String verifiedActor, UUID merchantId, UUID storeId,
            String unitCode, Dimension dimension, int proposedFractionalDigits) {
        validate(unitCode, dimension, proposedFractionalDigits);
        var scope = authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        var entity = new InternalUnitDefinitionProposal(UUID.randomUUID(),
            merchantId, storeId, unitCode, dimension, proposedFractionalDigits,
            scope.userId(), clock.instant());
        var saved = proposals.saveAndFlush(entity);
        var savedReceipt = receipt(saved, merchantId, entity.getId());
        audit.record(merchantId, storeId, null, scope.userId(),
            "INTERNAL_UNIT_DEFINITION_PROPOSED", saved.getId(), null);
        return savedReceipt;
    }

    /** Historical proposal only. Authorization always precedes DB read. */
    @Transactional(readOnly = true)
    public UnitProposalReceipt readProposal(String verifiedActor, UUID merchantId, UUID storeId,
            UUID proposalId) {
        if (proposalId == null) throw new IllegalArgumentException("Missing unit proposal ID");
        authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        var entry = proposals.findByIdAndMerchantIdAndStatus(
                proposalId, merchantId, Status.PROPOSED_UNVERIFIED)
            .orElseThrow(() -> new NoSuchElementException("Unit proposal unavailable"));
        return receipt(entry, merchantId, proposalId);
    }

    /**
     * Tenant-filtered bounded historical list, no implicit usable unit tags.
     * A different store within the same merchant sees the shared master proposal.
     */
    @Transactional(readOnly = true)
    public UnitProposalPage listProposals(String verifiedActor, UUID merchantId, UUID storeId,
            int page, int limit) {
        if (page < 0 || page > 1000 || limit < 1 || limit > 50) {
            throw new IllegalArgumentException("Invalid unit proposal page");
        }
        authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        var slice = proposals.findByMerchantIdAndStatus(merchantId,
            Status.PROPOSED_UNVERIFIED,
            PageRequest.of(page, limit,
                Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        var rows = slice.getContent();
        if (rows.size() > limit || (slice.hasNext() && rows.size() != limit)) {
            throw new IllegalStateException("Inconsistent unit proposal page");
        }
        var ids = new HashSet<UUID>();
        var codes = new HashSet<String>();
        List<UnitProposalReceipt> entries = rows.stream().map(entry -> {
            var value = receipt(entry, merchantId, null);
            if (!ids.add(value.id()) || !codes.add(value.unitCode())) {
                throw new IllegalStateException("Repeated unit proposal identity");
            }
            return value;
        }).toList();
        return new UnitProposalPage(merchantId, storeId, page, limit,
            page < 1000 && slice.hasNext(), List.copyOf(entries));
    }

    private static void validate(String code, Dimension dimension, int digits) {
        if (code == null || !code.matches("[A-Z][A-Z0-9_-]{0,15}")
                || dimension == null || digits < 0 || digits > 6) {
            throw new IllegalArgumentException("Invalid unverified unit proposal");
        }
    }

    static void requireUnitIdentity(InternalUnitDefinitionProposal entry, UUID merchantId,
            UUID expectedId) {
        if (entry == null || entry.getId() == null || entry.getOriginStoreId() == null
                || !merchantId.equals(entry.getMerchantId())
                || (expectedId != null && !expectedId.equals(entry.getId()))
                || entry.getStatus() != Status.PROPOSED_UNVERIFIED) {
            throw new IllegalStateException("Inconsistent unverified unit identity");
        }
        try {
            validate(entry.getUnitCode(), entry.getDimension(), entry.getProposedFractionalDigits());
        } catch (IllegalArgumentException invalid) {
            throw new IllegalStateException("Invalid stored unit proposal");
        }
    }

    private static UnitProposalReceipt receipt(InternalUnitDefinitionProposal entry,
            UUID merchantId, UUID expectedId) {
        requireUnitIdentity(entry, merchantId, expectedId);
        return new UnitProposalReceipt(entry.getId(), entry.getMerchantId(),
            entry.getOriginStoreId(), entry.getUnitCode(), entry.getDimension(),
            entry.getProposedFractionalDigits(), entry.getStatus());
    }

    /** Deliberately excludes actor identity, conversion and price/stock flags. */
    public record UnitProposalReceipt(UUID id, UUID merchantId, UUID originStoreId,
            String unitCode, Dimension dimension, int proposedFractionalDigits,
            Status status) {}

    public record UnitProposalPage(UUID merchantId, UUID storeId, int page, int limit,
            boolean hasNext, List<UnitProposalReceipt> units) {}
}
