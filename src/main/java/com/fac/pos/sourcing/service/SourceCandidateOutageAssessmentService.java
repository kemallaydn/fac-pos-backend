package com.fac.pos.sourcing.service;

import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.sourcing.entity.SourcePolicyProposal;
import com.fac.pos.sourcing.model.SourceCandidateFailureAssessment;
import com.fac.pos.sourcing.model.SourceCandidateFailureAssessment.Decision;
import com.fac.pos.sourcing.model.SourceCandidateFailureAssessment.Observation;
import com.fac.pos.sourcing.repository.SourcePolicyProposalRepository;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * B3.4a diagnostic for a store-scoped, unverified V49 proposal only.
 * A caller's outage observation is NEVER treated as verified provider evidence.
 * No sale/stock/price API or active source resolver consumes this service.
 */
@Service
@ConditionalOnProperty(prefix = "fac.pos.sources",
    name = "outage-assessment-enabled", havingValue = "true")
public class SourceCandidateOutageAssessmentService {
    private final PosAuthorizationService authorization;
    private final SourcePolicyProposalRepository proposals;

    public SourceCandidateOutageAssessmentService(
            PosAuthorizationService authorization,
            SourcePolicyProposalRepository proposals) {
        this.authorization = authorization;
        this.proposals = proposals;
    }

    /** Read-only assessment is always non-authoritative, including on success. */
    @Transactional(readOnly = true)
    public Decision inspect(String verifiedActor, UUID merchantId, UUID storeId,
            UUID proposalId, Observation unverifiedObservation) {
        if (merchantId == null || storeId == null || proposalId == null
                || unverifiedObservation == null) {
            throw new IllegalArgumentException("Missing outage diagnostic scope or observation");
        }
        var viewer = authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        if (viewer.role() != MerchantRole.OWNER) {
            throw new AccessDeniedException("Only OWNER can inspect source outage candidates");
        }
        var candidate = proposals.findByIdAndMerchantIdAndStoreIdAndStatus(
            proposalId, merchantId, storeId,
            SourcePolicyProposal.Status.PROPOSED_UNVERIFIED)
            .orElseThrow(() -> new NoSuchElementException("Source candidate unavailable"));
        if (!merchantId.equals(candidate.getMerchantId())
                || !storeId.equals(candidate.getStoreId())
                || !proposalId.equals(candidate.getId())) {
            throw new IllegalStateException("Untrusted source candidate repository scope");
        }
        return SourceCandidateFailureAssessment.evaluate(candidate, unverifiedObservation);
    }
}
