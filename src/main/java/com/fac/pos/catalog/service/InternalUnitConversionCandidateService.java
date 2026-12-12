package com.fac.pos.catalog.service;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.catalog.entity.InternalUnitConversionCandidate;
import com.fac.pos.catalog.entity.InternalUnitConversionCandidate.Status;
import com.fac.pos.catalog.entity.InternalUnitDefinitionProposal;
import com.fac.pos.catalog.repository.InternalUnitConversionCandidateRepository;
import com.fac.pos.catalog.repository.InternalUnitDefinitionProposalRepository;
import java.time.Clock;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Default OFF, no HTTP or checkout binding, proposals only. */
@Service
@ConditionalOnProperty(prefix = "fac.pos.catalog",
    name = "internal-unit-conversion-proposal-enabled", havingValue = "true")
public class InternalUnitConversionCandidateService {
    private final PosAuthorizationService authorization;
    private final InternalUnitDefinitionProposalRepository units;
    private final InternalUnitConversionCandidateRepository candidates;
    private final PosAuditService audit;
    private final Clock clock;
    private final JdbcTemplate jdbc;

    public InternalUnitConversionCandidateService(PosAuthorizationService authorization,
            InternalUnitDefinitionProposalRepository units,
            InternalUnitConversionCandidateRepository candidates, PosAuditService audit,
            JdbcTemplate jdbc) {
        this.authorization = authorization;
        this.units = units;
        this.candidates = candidates;
        this.audit = audit;
        this.jdbc = jdbc;
        this.clock = Clock.systemUTC();
    }

    @Transactional
    public Receipt propose(String identity, UUID merchantId, UUID storeId,
            UUID fromId, UUID toId, long numerator, long denominator) {
        UnverifiedUnitRatio raw = new UnverifiedUnitRatio(numerator, denominator);
        if (fromId == null || toId == null || fromId.equals(toId)) {
            throw new IllegalArgumentException("Distinct proposed unit identities required");
        }
        var scope = authorization.requireStorePermission(
            identity, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        InternalUnitDefinitionProposal from = units.findByIdAndMerchantIdAndStatus(
            fromId, merchantId, InternalUnitDefinitionProposal.Status.PROPOSED_UNVERIFIED)
            .orElseThrow(() -> new NoSuchElementException("Unit proposal unavailable"));
        InternalUnitDefinitionProposal to = units.findByIdAndMerchantIdAndStatus(
            toId, merchantId, InternalUnitDefinitionProposal.Status.PROPOSED_UNVERIFIED)
            .orElseThrow(() -> new NoSuchElementException("Unit proposal unavailable"));
        if (from.getDimension() != to.getDimension()) {
            throw new IllegalArgumentException("Proposed dimensions differ");
        }
        boolean forward = comparePostgresUuid(fromId, toId) < 0;
        UUID lower = forward ? fromId : toId;
        UUID upper = forward ? toId : fromId;
        UnverifiedUnitRatio canonical = forward ? raw : raw.inverted();
        // One merchant-wide PostgreSQL row lock serializes competing graph inserts.
        // The lock is held through the entity and audit transaction commit.
        java.util.List<UUID> locked = jdbc.queryForList(
            "SELECT id FROM pos_merchants WHERE id = ? FOR UPDATE", UUID.class, merchantId);
        if (locked.size() != 1) throw new NoSuchElementException("Merchant unavailable");
        var edges = candidates.findTop2001ByMerchantIdAndStatusOrderByIdAsc(
            merchantId, Status.PROPOSED_UNVERIFIED);
        UnitConversionForestGuard.requireNoCycle(lower, upper, edges);
        if (candidates.existsByMerchantIdAndLowerUnitIdAndUpperUnitId(
                merchantId, lower, upper)) {
            throw new IllegalArgumentException("Unit conversion pair already proposed");
        }
        var candidate = new InternalUnitConversionCandidate(UUID.randomUUID(),
            merchantId, storeId, lower, upper, canonical, scope.userId(), clock.instant());
        var saved = candidates.saveAndFlush(candidate);
        audit.record(merchantId, storeId, null, scope.userId(),
            "INTERNAL_UNIT_CONVERSION_PROPOSED", saved.getId(), null);
        return receipt(saved);
    }

    @Transactional(readOnly = true)
    public Receipt read(String identity, UUID merchantId, UUID storeId, UUID id) {
        if (id == null) throw new IllegalArgumentException("Missing conversion candidate");
        authorization.requireStorePermission(
            identity, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        return receipt(candidates.findByIdAndMerchantIdAndStatus(id, merchantId,
            Status.PROPOSED_UNVERIFIED)
            .orElseThrow(() -> new NoSuchElementException("Conversion unavailable")));
    }

    @Transactional(readOnly = true)
    public Page list(String identity, UUID merchantId, UUID storeId, int page, int limit) {
        if (page < 0 || page > 1000 || limit < 1 || limit > 50) {
            throw new IllegalArgumentException("Invalid page");
        }
        authorization.requireStorePermission(
            identity, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        var slice = candidates.findByMerchantIdAndStatus(
            merchantId, Status.PROPOSED_UNVERIFIED,
            PageRequest.of(page, limit, Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        return new Page(merchantId, storeId, page, limit, page < 1000 && slice.hasNext(),
            List.copyOf(slice.getContent().stream().map(
                InternalUnitConversionCandidateService::receipt).toList()));
    }

    /**
     * PostgreSQL's UUID btree compares UUID bytes in unsigned order.
     * UUID.compareTo uses signed longs and disagrees for high-bit UUIDs.
     */
    static int comparePostgresUuid(UUID left, UUID right) {
        int most = Long.compareUnsigned(
            left.getMostSignificantBits(), right.getMostSignificantBits());
        return most != 0 ? most : Long.compareUnsigned(
            left.getLeastSignificantBits(), right.getLeastSignificantBits());
    }

    private static Receipt receipt(InternalUnitConversionCandidate c) {
        if (c.getStatus() != Status.PROPOSED_UNVERIFIED) {
            throw new IllegalStateException("Conversion not approved");
        }
        return new Receipt(c.getId(), c.getMerchantId(), c.getOriginStoreId(),
            c.getLowerUnitId(), c.getUpperUnitId(), c.getNumerator(),
            c.getDenominator(), c.getStatus());
    }

    public record Receipt(UUID id, UUID merchantId, UUID originStoreId,
        UUID lowerUnitId, UUID upperUnitId, long numerator, long denominator,
        Status status) {}
    public record Page(UUID merchantId, UUID storeId, int page, int limit,
        boolean hasNext, List<Receipt> candidates) {}
}
