package com.fac.pos.sourcing.model;

import com.fac.pos.sourcing.entity.SourcePolicyProposal;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.SourceType;
import java.util.Objects;
import java.util.UUID;

/**
 * A pure, non-authoritative diagnostic for failures observed while evaluating
 * an UNVERIFIED source candidate. Observations are NOT certified provider
 * responses. No result permits monetary quote, stock reservation, commit,
 * payment, policy activation, command retry or fallback to another source.
 */
public final class SourceCandidateFailureAssessment {
    private SourceCandidateFailureAssessment() {}

    /** Reported condition is an UNTRUSTED diagnostic hint, never a provider proof. */
    public enum Observation {
        PROVIDER_NOT_CONFIGURED,
        AUTH_REJECTED,
        TLS_REJECTED,
        TIMEOUT,
        RATE_LIMITED,
        TRANSPORT_UNKNOWN,
        MALFORMED_RESPONSE,
        STALE_RESPONSE,
        CROSS_SCOPE_RESPONSE,
        UNVERIFIED_RESPONSE
    }

    public enum SafeState { UNKNOWN, HOLD, SOURCE_UNAVAILABLE }

    public enum NextAction {
        REVIEW_CONFIGURATION,
        MANUAL_RECONCILIATION,
        READ_ONLY_RECHECK_MAY_BE_REQUESTED,
        REQUIRE_INDEPENDENT_VERIFICATION
    }

    public enum AuthorityVerdict { NOT_APPROVED_NOT_ACTIVATABLE }
    public enum Fallback { NONE }

    /**
     * No ready/available/payable outcome exists by design. A future live
     * adapter/resolver must implement its OWN audited, verified contract.
     */
    public record Decision(UUID proposalId, UUID merchantId, UUID storeId,
            Capability capability, SourceType proposedSource, long proposedVersion,
            Observation observation, SafeState state, NextAction nextAction,
            AuthorityVerdict verdict, Fallback fallback,
            boolean quoteAllowed, boolean stockReservationAllowed,
            boolean stockCommitAllowed, boolean paymentAllowed,
            boolean automaticCommandRetryAllowed) {}

    public static Decision evaluate(SourcePolicyProposal candidate, Observation observation) {
        if (candidate == null || observation == null) {
            throw new IllegalArgumentException("Missing candidate or outage observation");
        }
        if (candidate.getId() == null || candidate.getMerchantId() == null
                || candidate.getStoreId() == null
                || candidate.getStatus() != SourcePolicyProposal.Status.PROPOSED_UNVERIFIED) {
            throw new IllegalStateException("Untrusted source candidate status or scope");
        }
        try {
            SourcePolicyProposal.validate(candidate.getCapability(),
                candidate.getSourceType(), candidate.getProviderKey(),
                candidate.getProposedVersion(), candidate.getEffectiveFrom(),
                candidate.getEffectiveUntil());
        } catch (IllegalArgumentException invalid) {
            throw new IllegalStateException("Invalid stored source candidate", invalid);
        }

        final Capability capability = candidate.getCapability();
        final SourceType source = candidate.getSourceType();
        final SafeState state;
        final NextAction action;

        if (source == SourceType.INTERNAL) {
            // An internal candidate is no more approved than an external one.
            // Do NOT choose INTERNAL as fallback based on external failure.
            state = capability == Capability.CATALOG_IDENTITY
                ? SafeState.UNKNOWN : SafeState.HOLD;
            action = NextAction.REQUIRE_INDEPENDENT_VERIFICATION;
        } else {
            state = switch (observation) {
                case PROVIDER_NOT_CONFIGURED, AUTH_REJECTED, TLS_REJECTED ->
                    SafeState.SOURCE_UNAVAILABLE;
                case TIMEOUT, RATE_LIMITED, TRANSPORT_UNKNOWN ->
                    capability == Capability.INVENTORY || capability == Capability.UNIT_DEFINITION
                        ? SafeState.HOLD : SafeState.UNKNOWN;
                case MALFORMED_RESPONSE, STALE_RESPONSE, CROSS_SCOPE_RESPONSE,
                        UNVERIFIED_RESPONSE ->
                    capability == Capability.CATALOG_IDENTITY
                        ? SafeState.UNKNOWN : SafeState.HOLD;
            };
            action = switch (state) {
                case SOURCE_UNAVAILABLE -> NextAction.REVIEW_CONFIGURATION;
                case HOLD -> capability == Capability.INVENTORY
                    ? NextAction.MANUAL_RECONCILIATION
                    : NextAction.REQUIRE_INDEPENDENT_VERIFICATION;
                case UNKNOWN -> capability == Capability.CATALOG_IDENTITY
                    && (observation == Observation.TIMEOUT
                        || observation == Observation.RATE_LIMITED
                        || observation == Observation.TRANSPORT_UNKNOWN)
                    ? NextAction.READ_ONLY_RECHECK_MAY_BE_REQUESTED
                    : NextAction.REQUIRE_INDEPENDENT_VERIFICATION;
            };
        }

        return new Decision(candidate.getId(), candidate.getMerchantId(),
            candidate.getStoreId(), capability, source,
            candidate.getProposedVersion(), observation, state, action,
            AuthorityVerdict.NOT_APPROVED_NOT_ACTIVATABLE, Fallback.NONE,
            false, false, false, false, false);
    }
}
