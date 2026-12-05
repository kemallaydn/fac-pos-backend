package com.fac.pos.sourcing.model;

import com.fac.pos.sourcing.entity.SourcePolicyProposal;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.SourceType;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Offline, non-authoritative inventory of proposed ERP staging fixtures.
 * No host, credentials, provider transport, signature trust, source resolver,
 * financial authority or Spring bean. A complete matrix is still NOT approved.
 */
public final class ExternalStagingFixtureReadiness {
    private ExternalStagingFixtureReadiness() {}

    public enum Scenario {
        AUTHENTICATED_FOUND,
        AUTHENTICATED_NOT_FOUND,
        AUTH_REJECTED,
        TLS_REJECTED,
        TIMEOUT_UNKNOWN,
        MALFORMED_UNKNOWN,
        CROSS_SCOPE_REJECTED,
        STALE_REJECTED
    }
    public enum Claim { SUBMITTED_UNVERIFIED, MISSING, FAILED, INCONCLUSIVE }
    public enum Finding {
        MISSING_REQUIRED_SCENARIOS,
        DUPLICATE_SCENARIO,
        FOREIGN_SCOPE,
        INVALID_CONTRACT_VERSION,
        EXPIRED_OR_FUTURE_OBSERVATION,
        UNVERIFIED_OR_FAILED_RESULT
    }
    public enum Verdict { NOT_APPROVED_NOT_ACTIVATABLE }

    /**
     * These rows are claimant metadata, not independently authenticated network
     * results. No provider response JSON or customer/credential data is stored.
     */
    public record FixtureClaim(UUID merchantId, UUID storeId, UUID proposalId,
            long proposalVersion, Capability capability, String providerKey,
            String contractVersion, Scenario scenario, Claim claim,
            Instant observedAt, Instant expiresAt) {
        public FixtureClaim {
            Objects.requireNonNull(merchantId);
            Objects.requireNonNull(storeId);
            Objects.requireNonNull(proposalId);
            Objects.requireNonNull(capability);
            Objects.requireNonNull(scenario);
            Objects.requireNonNull(claim);
            Objects.requireNonNull(observedAt);
            Objects.requireNonNull(expiresAt);
        }
    }
    public record Assessment(Set<Finding> findings, Set<Scenario> missingScenarios,
            Verdict verdict, boolean sourceSwitchAllowed, boolean quoteAllowed,
            boolean stockAllowed, boolean paymentAllowed) {
        public Assessment {
            findings = Set.copyOf(findings);
            missingScenarios = Set.copyOf(missingScenarios);
        }
    }

    public static Assessment inspect(SourcePolicyProposal proposal,
            String requiredContractVersion, List<FixtureClaim> claims, Clock clock) {
        Objects.requireNonNull(proposal);
        Objects.requireNonNull(claims);
        Objects.requireNonNull(clock);
        if (proposal.getSourceType() != SourceType.EXTERNAL
                || proposal.getStatus() != SourcePolicyProposal.Status.PROPOSED_UNVERIFIED) {
            throw new IllegalArgumentException("Only unverified EXTERNAL candidates may be inspected");
        }
        SourcePolicyProposal.validate(proposal.getCapability(), proposal.getSourceType(),
            proposal.getProviderKey(), proposal.getProposedVersion(),
            proposal.getEffectiveFrom(), proposal.getEffectiveUntil());
        if (requiredContractVersion == null
                || !requiredContractVersion.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,39}")
                || claims.size() > 64) {
            throw new IllegalArgumentException("Invalid staging fixture contract or bounded input");
        }

        Set<Scenario> required = EnumSet.allOf(Scenario.class);
        Set<Scenario> observed = EnumSet.noneOf(Scenario.class);
        Set<Scenario> covered = EnumSet.noneOf(Scenario.class);
        Set<Finding> findings = EnumSet.noneOf(Finding.class);
        Instant now = clock.instant();

        for (FixtureClaim claim : claims) {
            if (claim == null) throw new IllegalArgumentException("Null fixture claim");
            if (!observed.add(claim.scenario())) findings.add(Finding.DUPLICATE_SCENARIO);
            boolean validScope = claim.merchantId().equals(proposal.getMerchantId())
                    && claim.storeId().equals(proposal.getStoreId())
                    && claim.proposalId().equals(proposal.getId())
                    && claim.proposalVersion() == proposal.getProposedVersion()
                    && claim.capability() == proposal.getCapability()
                    && Objects.equals(claim.providerKey(), proposal.getProviderKey());
            boolean validContract = requiredContractVersion.equals(claim.contractVersion());
            boolean validWindow = !claim.observedAt().isAfter(now)
                    && claim.expiresAt().isAfter(now)
                    && claim.expiresAt().isAfter(claim.observedAt());
            boolean proposedOnly = claim.claim() == Claim.SUBMITTED_UNVERIFIED;
            if (!validScope) findings.add(Finding.FOREIGN_SCOPE);
            if (!validContract) findings.add(Finding.INVALID_CONTRACT_VERSION);
            if (!validWindow) findings.add(Finding.EXPIRED_OR_FUTURE_OBSERVATION);
            if (!proposedOnly) findings.add(Finding.UNVERIFIED_OR_FAILED_RESULT);
            // Only a strictly scoped, fresh, syntactically valid submitted
            // claim contributes to PROVISIONAL checklist coverage.
            // It is still not an authenticated ERP response or acceptance.
            if (validScope && validContract && validWindow && proposedOnly) {
                covered.add(claim.scenario());
            }
        }
        required.removeAll(covered);
        if (!required.isEmpty()) findings.add(Finding.MISSING_REQUIRED_SCENARIOS);
        // Even all submitted claims, without an independently authenticated
        // staging provider and signer, do NOT produce an admissible verdict.
        return new Assessment(findings, required, Verdict.NOT_APPROVED_NOT_ACTIVATABLE,
            false, false, false, false);
    }
}
