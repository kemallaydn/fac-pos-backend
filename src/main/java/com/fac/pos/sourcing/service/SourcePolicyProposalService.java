package com.fac.pos.sourcing.service;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.sourcing.entity.SourcePolicyProposal;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.SourceType;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Status;
import com.fac.pos.sourcing.repository.SourcePolicyProposalRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Strictly default-OFF source configuration PROPOSAL ledger, no live routing.
 * Neither the cashier nor a provider can select an authority from these rows.
 * Requires a separately approved policy/switch protocol before activation.
 */
@Service
@ConditionalOnProperty(prefix = "fac.pos.sources",
        name = "policy-proposal-enabled", havingValue = "true")
public class SourcePolicyProposalService {
    private final PosAuthorizationService authorization;
    private final SourcePolicyProposalRepository proposals;
    private final PosAuditService audit;
    private final Clock clock;

    public SourcePolicyProposalService(PosAuthorizationService authorization,
            SourcePolicyProposalRepository proposals, PosAuditService audit) {
        this.authorization = authorization;
        this.proposals = proposals;
        this.audit = audit;
        this.clock = Clock.systemUTC();
    }

    /** Every candidate is immutable and expressly NOT active at any date. */
    @Transactional
    public Receipt propose(String verifiedActor, UUID merchantId, UUID storeId,
            Capability capability, SourceType sourceType, String providerKey,
            long proposedVersion, Instant from, Instant until) {
        requireScope(merchantId, storeId);
        SourcePolicyProposal.validate(
            capability, sourceType, providerKey, proposedVersion, from, until);
        var owner = requireOwner(verifiedActor, merchantId, storeId);
        var value = new SourcePolicyProposal(UUID.randomUUID(), merchantId, storeId,
            capability, sourceType, providerKey, proposedVersion, from, until,
            owner.userId(), clock.instant());
        var saved = proposals.saveAndFlush(value);
        audit.record(merchantId, storeId, null, owner.userId(),
            "SOURCE_POLICY_PROPOSED", saved.getId(), null);
        return receipt(saved, merchantId, storeId);
    }

    /** A proposal from store A must not leak into store B's policy history. */
    @Transactional(readOnly = true)
    public Receipt read(String verifiedActor, UUID merchantId, UUID storeId, UUID id) {
        requireScope(merchantId, storeId);
        if (id == null) throw new IllegalArgumentException("Missing policy proposal ID");
        requireOwner(verifiedActor, merchantId, storeId);
        return receipt(proposals.findByIdAndMerchantIdAndStoreIdAndStatus(
            id, merchantId, storeId, Status.PROPOSED_UNVERIFIED)
            .orElseThrow(() -> new NoSuchElementException("Policy proposal unavailable")),
            merchantId, storeId);
    }

    /** Bounded history by capability, never an automatic active-source selector. */
    @Transactional(readOnly = true)
    public Page list(String verifiedActor, UUID merchantId, UUID storeId,
            Capability capability, int page, int limit) {
        requireScope(merchantId, storeId);
        if (capability == null || page < 0 || page > 1000 || limit < 1 || limit > 50) {
            throw new IllegalArgumentException("Invalid policy proposal page");
        }
        requireOwner(verifiedActor, merchantId, storeId);
        var slice = proposals.findByMerchantIdAndStoreIdAndCapabilityAndStatus(
            merchantId, storeId, capability, Status.PROPOSED_UNVERIFIED,
            PageRequest.of(page, limit, Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        List<Receipt> rows = slice.getContent().stream()
            .map(row -> receipt(row, merchantId, storeId)).toList();
        for (Receipt row : rows) {
            if (row.capability() != capability) {
                throw new IllegalStateException("Inconsistent policy capability");
            }
        }
        return new Page(merchantId, storeId, capability,
            page, limit, slice.hasNext(), List.copyOf(rows));
    }

    private PosAuthorizationService.AuthorizedStore requireOwner(String actor,
            UUID merchantId, UUID storeId) {
        var scope = authorization.requireStorePermission(
            actor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        if (scope.role() != MerchantRole.OWNER) {
            throw new AccessDeniedException("Only OWNER can propose source policy changes");
        }
        return scope;
    }

    private static void requireScope(UUID merchantId, UUID storeId) {
        if (merchantId == null || storeId == null) {
            throw new IllegalArgumentException("Missing policy proposal scope");
        }
    }

    private static Receipt receipt(SourcePolicyProposal value,
            UUID merchantId, UUID storeId) {
        if (!merchantId.equals(value.getMerchantId())
                || !storeId.equals(value.getStoreId())
                || value.getStatus() != Status.PROPOSED_UNVERIFIED) {
            throw new IllegalStateException("Inconsistent policy proposal identity");
        }
        SourcePolicyProposal.validate(value.getCapability(), value.getSourceType(),
            value.getProviderKey(), value.getProposedVersion(),
            value.getEffectiveFrom(), value.getEffectiveUntil());
        return new Receipt(value.getId(), value.getMerchantId(), value.getStoreId(),
            value.getCapability(), value.getSourceType(), value.getProviderKey(),
            value.getProposedVersion(), value.getEffectiveFrom(),
            value.getEffectiveUntil(), value.getStatus());
    }

    /** Read-only diagnostics, not a routing choice or approved policy. */
    public record Receipt(UUID id, UUID merchantId, UUID storeId,
        Capability capability, SourceType sourceType, String providerKey,
        long proposedVersion, Instant effectiveFrom, Instant effectiveUntil, Status status) {}

    public record Page(UUID merchantId, UUID storeId, Capability capability,
        int page, int limit, boolean hasNext, List<Receipt> proposals) {}
}
