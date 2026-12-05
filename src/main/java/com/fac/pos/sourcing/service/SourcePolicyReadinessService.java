package com.fac.pos.sourcing.service;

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
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Advisory, strictly read-only checks of UNVERIFIED V49 proposals.
 * Not an approval engine, source resolver, provider validator or switch gate.
 * Regardless of findings, NO proposal can authorize price/stock/checkout.
 */
@Service
@ConditionalOnProperty(prefix = "fac.pos.sources",
    name = "policy-readiness-enabled", havingValue = "true")
public class SourcePolicyReadinessService {
    public static final int MAX_SNAPSHOT = 250;

    public enum Verdict { NOT_APPROVED_NOT_ACTIVATABLE }

    public enum Finding {
        HUMAN_APPROVAL_REQUIRED,
        PROVIDER_READINESS_NOT_VERIFIED,
        EFFECTIVE_WINDOW_IN_FUTURE,
        EFFECTIVE_WINDOW_EXPIRED,
        OVERLAPPING_PROPOSAL_WINDOW,
        NEWER_PROPOSAL_VERSION_EXISTS,
        DUPLICATE_PROPOSED_VERSION,
        INCOMPLETE_HISTORY_SNAPSHOT
    }

    private final PosAuthorizationService authorization;
    private final SourcePolicyProposalRepository proposals;
    private final Clock clock;

    @Autowired
    public SourcePolicyReadinessService(PosAuthorizationService authorization,
            SourcePolicyProposalRepository proposals) {
        this(authorization, proposals, Clock.systemUTC());
    }

    // Inject a fixed clock only in unit tests; never trust a client-supplied evaluation date.
    SourcePolicyReadinessService(PosAuthorizationService authorization,
            SourcePolicyProposalRepository proposals, Clock clock) {
        this.authorization = Objects.requireNonNull(authorization);
        this.proposals = Objects.requireNonNull(proposals);
        this.clock = Objects.requireNonNull(clock);
    }

    /**
     * A repeatable-read snapshot protects the comparison against in-transaction
     * phantoms. Future approval must still repeat all checks under its own lock.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Review review(String verifiedActor, UUID merchantId, UUID storeId, UUID proposalId) {
        if (merchantId == null || storeId == null || proposalId == null) {
            throw new IllegalArgumentException("Missing source policy scope or proposal");
        }
        var scope = authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        if (scope.role() != MerchantRole.OWNER) {
            throw new AccessDeniedException("Only OWNER can inspect source policy readiness");
        }
        var target = proposals.findByIdAndMerchantIdAndStoreIdAndStatus(
            proposalId, merchantId, storeId, Status.PROPOSED_UNVERIFIED)
            .orElseThrow(() -> new NoSuchElementException("Source policy proposal unavailable"));
        validateRow(target, merchantId, storeId, target.getCapability());
        if (!proposalId.equals(target.getId())) {
            throw new IllegalStateException("Inconsistent source policy proposal ID");
        }

        // Query one bounded page only, never infer complete history from truncation.
        var slice = proposals.findByMerchantIdAndStoreIdAndCapabilityAndStatus(
            merchantId, storeId, target.getCapability(), Status.PROPOSED_UNVERIFIED,
            PageRequest.of(0, MAX_SNAPSHOT,
                Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        if (slice.getNumberOfElements() > MAX_SNAPSHOT) {
            throw new IllegalStateException("Unbounded source policy history result");
        }

        EnumSet<Finding> findings = EnumSet.of(Finding.HUMAN_APPROVAL_REQUIRED);
        if (target.getSourceType() == SourceType.EXTERNAL) {
            // No provider registry/readiness attestation is connected to V49.
            findings.add(Finding.PROVIDER_READINESS_NOT_VERIFIED);
        }
        Instant now = clock.instant();
        if (now.isBefore(target.getEffectiveFrom())) {
            findings.add(Finding.EFFECTIVE_WINDOW_IN_FUTURE);
        }
        if (!now.isBefore(target.getEffectiveUntil())) {
            findings.add(Finding.EFFECTIVE_WINDOW_EXPIRED);
        }

        boolean seenTarget = false;
        Set<UUID> seenIds = new HashSet<>();
        Set<Long> seenVersions = new HashSet<>();
        for (var row : slice.getContent()) {
            validateRow(row, merchantId, storeId, target.getCapability());
            if (!seenIds.add(row.getId())) {
                throw new IllegalStateException("Duplicated proposal row in history snapshot");
            }
            if (!seenVersions.add(row.getProposedVersion())) {
                findings.add(Finding.DUPLICATE_PROPOSED_VERSION);
            }
            if (proposalId.equals(row.getId())) {
                seenTarget = true;
                continue;
            }
            if (row.getProposedVersion() > target.getProposedVersion()) {
                findings.add(Finding.NEWER_PROPOSAL_VERSION_EXISTS);
            }
            // Half-open [from, until): touching boundaries do not overlap.
            if (row.getEffectiveFrom().isBefore(target.getEffectiveUntil())
                    && target.getEffectiveFrom().isBefore(row.getEffectiveUntil())) {
                findings.add(Finding.OVERLAPPING_PROPOSAL_WINDOW);
            }
        }
        boolean complete = !slice.hasNext();
        if (!complete) {
            findings.add(Finding.INCOMPLETE_HISTORY_SNAPSHOT);
        } else if (!seenTarget) {
            // Exact-store/capability query should contain this confirmed row.
            throw new IllegalStateException("Source policy history omitted requested proposal");
        }
        return new Review(proposalId, merchantId, storeId, target.getCapability(),
            target.getProposedVersion(), Verdict.NOT_APPROVED_NOT_ACTIVATABLE,
            complete, List.copyOf(findings));
    }

    private static void validateRow(SourcePolicyProposal row, UUID merchantId,
            UUID storeId, Capability capability) {
        if (row == null || row.getId() == null || row.getStatus() != Status.PROPOSED_UNVERIFIED
                || !merchantId.equals(row.getMerchantId())
                || !storeId.equals(row.getStoreId()) || capability == null
                || row.getCapability() != capability) {
            throw new IllegalStateException("Untrusted source policy proposal scope");
        }
        try {
            SourcePolicyProposal.validate(row.getCapability(), row.getSourceType(),
                row.getProviderKey(), row.getProposedVersion(),
                row.getEffectiveFrom(), row.getEffectiveUntil());
        } catch (IllegalArgumentException invalid) {
            throw new IllegalStateException("Invalid stored source policy proposal", invalid);
        }
    }

    /** No READY or APPROVED verdict is exposed: a report is never an admission. */
    public record Review(UUID proposalId, UUID merchantId, UUID storeId,
        Capability capability, long proposedVersion, Verdict verdict,
        boolean completeHistory, List<Finding> findings) {}
}
