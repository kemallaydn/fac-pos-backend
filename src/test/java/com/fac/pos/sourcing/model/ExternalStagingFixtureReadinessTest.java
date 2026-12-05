package com.fac.pos.sourcing.model;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.sourcing.entity.SourcePolicyProposal;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.SourceType;
import com.fac.pos.sourcing.model.ExternalStagingFixtureReadiness.Claim;
import com.fac.pos.sourcing.model.ExternalStagingFixtureReadiness.Finding;
import com.fac.pos.sourcing.model.ExternalStagingFixtureReadiness.FixtureClaim;
import com.fac.pos.sourcing.model.ExternalStagingFixtureReadiness.Scenario;
import com.fac.pos.sourcing.model.ExternalStagingFixtureReadiness.Verdict;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ExternalStagingFixtureReadinessTest {
    private final UUID merchant = UUID.randomUUID(), store = UUID.randomUUID(),
        proposalId = UUID.randomUUID(), actor = UUID.randomUUID();
    private final Instant now = Instant.parse("2026-12-05T14:00:00Z");
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);

    private SourcePolicyProposal proposal() {
        return new SourcePolicyProposal(proposalId, merchant, store,
            Capability.CATALOG_IDENTITY, SourceType.EXTERNAL, "erp_x", 7,
            now.minusSeconds(3600), now.plusSeconds(3600), actor, now.minusSeconds(3600));
    }
    private FixtureClaim claim(Scenario scenario) {
        return new FixtureClaim(merchant, store, proposalId, 7,
            Capability.CATALOG_IDENTITY, "erp_x", "v3", scenario,
            Claim.SUBMITTED_UNVERIFIED, now.minusSeconds(60), now.plusSeconds(3600));
    }
    private List<FixtureClaim> all() {
        List<FixtureClaim> values = new ArrayList<>();
        for (Scenario scenario : Scenario.values()) values.add(claim(scenario));
        return values;
    }
    @Test void completeFixtureListStillNeverApprovesStagingOrMoney() {
        var a = ExternalStagingFixtureReadiness.inspect(proposal(), "v3", all(), clock);
        assertTrue(a.findings().isEmpty());
        assertTrue(a.missingScenarios().isEmpty());
        assertEquals(Verdict.NOT_APPROVED_NOT_ACTIVATABLE, a.verdict());
        assertFalse(a.sourceSwitchAllowed());
        assertFalse(a.quoteAllowed());
        assertFalse(a.stockAllowed());
        assertFalse(a.paymentAllowed());
    }
    @Test void missingAndDuplicateCasesAreReportedNotSilentlyIgnored() {
        var claims = all();
        claims.remove(Scenario.values().length - 1);
        claims.add(claim(Scenario.AUTHENTICATED_FOUND));
        var a = ExternalStagingFixtureReadiness.inspect(proposal(), "v3", claims, clock);
        assertTrue(a.findings().contains(Finding.MISSING_REQUIRED_SCENARIOS));
        assertTrue(a.findings().contains(Finding.DUPLICATE_SCENARIO));
        assertTrue(a.missingScenarios().contains(Scenario.STALE_REJECTED));
    }
    @Test void foreignTenantStoreProviderVersionAndContractFailClosed() {
        var claims = all();
        claims.set(0, new FixtureClaim(UUID.randomUUID(), store, proposalId, 7,
            Capability.CATALOG_IDENTITY, "erp_x", "v3", Scenario.AUTHENTICATED_FOUND,
            Claim.SUBMITTED_UNVERIFIED, now.minusSeconds(5), now.plusSeconds(300)));
        claims.set(1, new FixtureClaim(merchant, UUID.randomUUID(), proposalId, 7,
            Capability.CATALOG_IDENTITY, "erp_x", "v3", Scenario.AUTHENTICATED_NOT_FOUND,
            Claim.SUBMITTED_UNVERIFIED, now.minusSeconds(5), now.plusSeconds(300)));
        claims.set(2, new FixtureClaim(merchant, store, proposalId, 999,
            Capability.CATALOG_IDENTITY, "erp_y", "v4", Scenario.AUTH_REJECTED,
            Claim.SUBMITTED_UNVERIFIED, now.minusSeconds(5), now.plusSeconds(300)));
        var a = ExternalStagingFixtureReadiness.inspect(proposal(), "v3", claims, clock);
        assertTrue(a.findings().contains(Finding.FOREIGN_SCOPE));
        assertTrue(a.findings().contains(Finding.INVALID_CONTRACT_VERSION));
        assertEquals(Verdict.NOT_APPROVED_NOT_ACTIVATABLE, a.verdict());
    }
    @Test void staleFutureFailedAndUncertainEvidenceCannotPass() {
        var claims = all();
        claims.set(0, new FixtureClaim(merchant, store, proposalId, 7,
            Capability.CATALOG_IDENTITY, "erp_x", "v3", Scenario.AUTHENTICATED_FOUND,
            Claim.FAILED, now.minusSeconds(3600), now.minusSeconds(1)));
        claims.set(1, new FixtureClaim(merchant, store, proposalId, 7,
            Capability.CATALOG_IDENTITY, "erp_x", "v3", Scenario.AUTHENTICATED_NOT_FOUND,
            Claim.INCONCLUSIVE, now.plusSeconds(1), now.plusSeconds(60)));
        var a = ExternalStagingFixtureReadiness.inspect(proposal(), "v3", claims, clock);
        assertTrue(a.findings().contains(Finding.EXPIRED_OR_FUTURE_OBSERVATION));
        assertTrue(a.findings().contains(Finding.UNVERIFIED_OR_FAILED_RESULT));
        assertFalse(a.quoteAllowed());
    }
    @Test void wrongSourceOrUnboundedInputCannotBeAssessed() {
        var internal = new SourcePolicyProposal(proposalId, merchant, store,
            Capability.CATALOG_IDENTITY, SourceType.INTERNAL, null, 7,
            now.minusSeconds(3600), now.plusSeconds(3600), actor, now.minusSeconds(3600));
        assertThrows(IllegalArgumentException.class,
            () -> ExternalStagingFixtureReadiness.inspect(internal, "v3", all(), clock));
        var many = new ArrayList<FixtureClaim>();
        for (int i = 0; i < 65; i++) many.add(claim(Scenario.AUTHENTICATED_FOUND));
        assertThrows(IllegalArgumentException.class,
            () -> ExternalStagingFixtureReadiness.inspect(proposal(), "v3", many, clock));
        assertThrows(IllegalArgumentException.class,
            () -> ExternalStagingFixtureReadiness.inspect(proposal(), "http://bad", all(), clock));
    }

    @Test void foreignExpiredFailedOrWrongContractClaimsDoNotFillCoverage() {
        var claims = all();
        claims.set(0, new FixtureClaim(UUID.randomUUID(), store, proposalId, 7,
            Capability.CATALOG_IDENTITY, "erp_x", "v3", Scenario.AUTHENTICATED_FOUND,
            Claim.SUBMITTED_UNVERIFIED, now.minusSeconds(5), now.plusSeconds(300)));
        claims.set(1, new FixtureClaim(merchant, store, proposalId, 7,
            Capability.CATALOG_IDENTITY, "erp_x", "v4", Scenario.AUTHENTICATED_NOT_FOUND,
            Claim.SUBMITTED_UNVERIFIED, now.minusSeconds(5), now.plusSeconds(300)));
        claims.set(2, new FixtureClaim(merchant, store, proposalId, 7,
            Capability.CATALOG_IDENTITY, "erp_x", "v3", Scenario.AUTH_REJECTED,
            Claim.FAILED, now.minusSeconds(5), now.plusSeconds(300)));
        claims.set(3, new FixtureClaim(merchant, store, proposalId, 7,
            Capability.CATALOG_IDENTITY, "erp_x", "v3", Scenario.TLS_REJECTED,
            Claim.SUBMITTED_UNVERIFIED, now.minusSeconds(500), now.minusSeconds(1)));
        var a = ExternalStagingFixtureReadiness.inspect(proposal(), "v3", claims, clock);
        assertEquals(java.util.Set.of(Scenario.AUTHENTICATED_FOUND,
            Scenario.AUTHENTICATED_NOT_FOUND, Scenario.AUTH_REJECTED,
            Scenario.TLS_REJECTED), a.missingScenarios());
        assertTrue(a.findings().contains(Finding.MISSING_REQUIRED_SCENARIOS));
        assertTrue(a.findings().contains(Finding.FOREIGN_SCOPE));
        assertTrue(a.findings().contains(Finding.INVALID_CONTRACT_VERSION));
        assertTrue(a.findings().contains(Finding.UNVERIFIED_OR_FAILED_RESULT));
        assertTrue(a.findings().contains(Finding.EXPIRED_OR_FUTURE_OBSERVATION));
        assertFalse(a.sourceSwitchAllowed());
    }

    @Test void malformedDuplicateCannotMaskMissingCleanScenario() {
        var claims = all();
        claims.set(0, new FixtureClaim(UUID.randomUUID(), store, proposalId, 7,
            Capability.CATALOG_IDENTITY, "erp_x", "v3", Scenario.AUTHENTICATED_FOUND,
            Claim.SUBMITTED_UNVERIFIED, now.minusSeconds(5), now.plusSeconds(300)));
        claims.add(claim(Scenario.TIMEOUT_UNKNOWN));
        var a = ExternalStagingFixtureReadiness.inspect(proposal(), "v3", claims, clock);
        assertTrue(a.findings().contains(Finding.DUPLICATE_SCENARIO));
        assertTrue(a.missingScenarios().contains(Scenario.AUTHENTICATED_FOUND));
        assertEquals(Verdict.NOT_APPROVED_NOT_ACTIVATABLE, a.verdict());
    }
}
