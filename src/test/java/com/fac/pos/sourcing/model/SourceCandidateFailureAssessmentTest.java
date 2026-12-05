package com.fac.pos.sourcing.model;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.sourcing.entity.SourcePolicyProposal;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.SourceType;
import com.fac.pos.sourcing.model.SourceCandidateFailureAssessment.AuthorityVerdict;
import com.fac.pos.sourcing.model.SourceCandidateFailureAssessment.Fallback;
import com.fac.pos.sourcing.model.SourceCandidateFailureAssessment.NextAction;
import com.fac.pos.sourcing.model.SourceCandidateFailureAssessment.Observation;
import com.fac.pos.sourcing.model.SourceCandidateFailureAssessment.SafeState;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;

class SourceCandidateFailureAssessmentTest {
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final Instant from = Instant.parse("2027-01-01T00:00:00Z");
    private final Instant until = Instant.parse("2027-06-01T00:00:00Z");

    private SourcePolicyProposal candidate(Capability capability, SourceType source) {
        return new SourcePolicyProposal(UUID.randomUUID(), merchant, store, capability,
            source, source == SourceType.EXTERNAL ? "erp_x" : null, 5, from, until,
            UUID.randomUUID(), Instant.now());
    }

    @Test void everySourceAndObservedConditionNeverGrantsFinancialOrFallbackAuthority() {
        int checks = 0;
        for (SourceType source : SourceType.values()) {
            for (Capability capability : Capability.values()) {
                for (Observation observation : Observation.values()) {
                    var candidate = candidate(capability, source);
                    var decision = SourceCandidateFailureAssessment.evaluate(
                        candidate, observation);
                    assertEquals(candidate.getId(), decision.proposalId());
                    assertEquals(merchant, decision.merchantId());
                    assertEquals(store, decision.storeId());
                    assertEquals(source, decision.proposedSource());
                    assertEquals(5, decision.proposedVersion());
                    assertNotNull(decision.state());
                    assertNotNull(decision.nextAction());
                    assertEquals(AuthorityVerdict.NOT_APPROVED_NOT_ACTIVATABLE,
                        decision.verdict());
                    assertEquals(Fallback.NONE, decision.fallback());
                    assertFalse(decision.quoteAllowed());
                    assertFalse(decision.stockReservationAllowed());
                    assertFalse(decision.stockCommitAllowed());
                    assertFalse(decision.paymentAllowed());
                    assertFalse(decision.automaticCommandRetryAllowed());
                    checks++;
                }
            }
        }
        assertEquals(80, checks);
    }

    @Test void externalCredentialAndTlsFailuresAreExplicitlyUnavailable() {
        var external = candidate(Capability.PRICE_QUOTE, SourceType.EXTERNAL);
        for (Observation reason : new Observation[]{
                Observation.PROVIDER_NOT_CONFIGURED, Observation.AUTH_REJECTED,
                Observation.TLS_REJECTED}) {
            var d = SourceCandidateFailureAssessment.evaluate(external, reason);
            assertEquals(SafeState.SOURCE_UNAVAILABLE, d.state());
            assertEquals(NextAction.REVIEW_CONFIGURATION, d.nextAction());
            assertEquals(Fallback.NONE, d.fallback());
        }
    }

    @Test void timeoutAndUnknownCannotBecomeNotFoundOrZeroPriced() {
        var quote = candidate(Capability.PRICE_QUOTE, SourceType.EXTERNAL);
        var stock = candidate(Capability.INVENTORY, SourceType.EXTERNAL);
        for (Observation reason : new Observation[]{
                Observation.TIMEOUT, Observation.RATE_LIMITED,
                Observation.TRANSPORT_UNKNOWN}) {
            assertEquals(SafeState.UNKNOWN,
                SourceCandidateFailureAssessment.evaluate(quote, reason).state());
            var hold = SourceCandidateFailureAssessment.evaluate(stock, reason);
            assertEquals(SafeState.HOLD, hold.state());
            assertEquals(NextAction.MANUAL_RECONCILIATION, hold.nextAction());
            assertFalse(hold.automaticCommandRetryAllowed());
        }
        var identity = SourceCandidateFailureAssessment.evaluate(
            candidate(Capability.CATALOG_IDENTITY, SourceType.EXTERNAL),
            Observation.TIMEOUT);
        assertEquals(SafeState.UNKNOWN, identity.state());
        assertEquals(NextAction.READ_ONLY_RECHECK_MAY_BE_REQUESTED,
            identity.nextAction());
    }

    @Test void unverifiedSuccessAndStaleOrForeignResultsAreHeld() {
        var stock = candidate(Capability.INVENTORY, SourceType.EXTERNAL);
        for (Observation reason : new Observation[]{
                Observation.UNVERIFIED_RESPONSE, Observation.STALE_RESPONSE,
                Observation.CROSS_SCOPE_RESPONSE, Observation.MALFORMED_RESPONSE}) {
            var d = SourceCandidateFailureAssessment.evaluate(stock, reason);
            assertEquals(SafeState.HOLD, d.state());
            assertEquals(AuthorityVerdict.NOT_APPROVED_NOT_ACTIVATABLE, d.verdict());
        }
        var identity = SourceCandidateFailureAssessment.evaluate(
            candidate(Capability.CATALOG_IDENTITY, SourceType.EXTERNAL),
            Observation.UNVERIFIED_RESPONSE);
        assertEquals(SafeState.UNKNOWN, identity.state());
        assertFalse(identity.quoteAllowed());
    }

    @Test void internalCandidateIsNotAuthorizedByExternalOutageSignal() {
        for (Observation reason : Observation.values()) {
            var internal = SourceCandidateFailureAssessment.evaluate(
                candidate(Capability.PRICE_QUOTE, SourceType.INTERNAL), reason);
            assertEquals(SafeState.HOLD, internal.state());
            assertEquals(Fallback.NONE, internal.fallback());
            assertEquals(NextAction.REQUIRE_INDEPENDENT_VERIFICATION,
                internal.nextAction());
        }
    }

    @Test void emptyOrCorruptRepositoryCandidateFailsClosed() {
        assertThrows(IllegalArgumentException.class, () ->
            SourceCandidateFailureAssessment.evaluate(null, Observation.TIMEOUT));
        assertThrows(IllegalArgumentException.class, () ->
            SourceCandidateFailureAssessment.evaluate(
                candidate(Capability.INVENTORY, SourceType.EXTERNAL), null));

        var corrupt = mock(SourcePolicyProposal.class);
        when(corrupt.getId()).thenReturn(UUID.randomUUID());
        when(corrupt.getMerchantId()).thenReturn(merchant);
        when(corrupt.getStoreId()).thenReturn(store);
        when(corrupt.getStatus()).thenReturn(SourcePolicyProposal.Status.PROPOSED_UNVERIFIED);
        when(corrupt.getCapability()).thenReturn(Capability.PRICE_QUOTE);
        when(corrupt.getSourceType()).thenReturn(SourceType.EXTERNAL);
        when(corrupt.getProviderKey()).thenReturn("https://secret");
        when(corrupt.getProposedVersion()).thenReturn(1L);
        when(corrupt.getEffectiveFrom()).thenReturn(from);
        when(corrupt.getEffectiveUntil()).thenReturn(until);
        assertThrows(IllegalStateException.class, () ->
            SourceCandidateFailureAssessment.evaluate(corrupt, Observation.TIMEOUT));
        when(corrupt.getStatus()).thenReturn(null);
        assertThrows(IllegalStateException.class, () ->
            SourceCandidateFailureAssessment.evaluate(corrupt, Observation.TIMEOUT));
    }
}
