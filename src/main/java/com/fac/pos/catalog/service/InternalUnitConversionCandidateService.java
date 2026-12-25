package com.fac.pos.catalog.service;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.authorization.service.RolePermissionPolicy;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.catalog.entity.InternalUnitConversionCandidate;
import com.fac.pos.catalog.entity.InternalUnitConversionCandidate.Status;
import com.fac.pos.catalog.entity.InternalUnitDefinitionProposal;
import com.fac.pos.catalog.repository.InternalUnitConversionCandidateRepository;
import com.fac.pos.catalog.repository.InternalUnitDefinitionProposalRepository;
import java.time.Clock;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.List;
import java.util.HashSet;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.security.access.AccessDeniedException;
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
        var scope = requireScope(identity, merchantId, storeId);
        InternalUnitDefinitionProposal from = units.findByIdAndMerchantIdAndStatus(
            fromId, merchantId, InternalUnitDefinitionProposal.Status.PROPOSED_UNVERIFIED)
            .orElseThrow(() -> new NoSuchElementException("Unit proposal unavailable"));
        InternalUnitDefinitionProposal to = units.findByIdAndMerchantIdAndStatus(
            toId, merchantId, InternalUnitDefinitionProposal.Status.PROPOSED_UNVERIFIED)
            .orElseThrow(() -> new NoSuchElementException("Unit proposal unavailable"));
        InternalUnitDefinitionProposalService.requireUnitIdentity(from, merchantId, fromId);
        InternalUnitDefinitionProposalService.requireUnitIdentity(to, merchantId, toId);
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
            "SELECT id FROM pos_merchants WHERE id = ? AND status = 'ACTIVE' FOR UPDATE", UUID.class, merchantId);
        if (!List.of(merchantId).equals(locked)) throw new NoSuchElementException("Merchant unavailable");
        // Owner membership changes serialize on the same merchant row. An
        // already admitted request may have waited while the actor was demoted
        // or removed. Read fresh scalar authority, NOT a managed JPA entity
        // cached by the preflight authorization in this transaction.
        var roles = jdbc.queryForList("""
            SELECT mm.role FROM pos_merchant_memberships mm
            JOIN pos_users u ON u.id=mm.user_id
            JOIN pos_merchants m ON m.id=mm.merchant_id
            JOIN pos_stores s ON s.merchant_id=mm.merchant_id
            WHERE mm.merchant_id=? AND mm.user_id=? AND s.id=? AND u.identity_id=?
                AND mm.active=true AND u.active=true AND m.status='ACTIVE' AND s.status='ACTIVE'
            """, String.class, merchantId, scope.userId(), storeId, identity);
        if (roles.size() != 1 || !permitsCatalog(roles.getFirst())) {
            throw new AccessDeniedException("POS access denied");
        }
        var edges = candidates.findTop2001ByMerchantIdAndStatusOrderByIdAsc(
            merchantId, Status.PROPOSED_UNVERIFIED);
        // Validate bounded graph snapshot before evaluating topology or writing.
        if (edges == null || edges.size() > 2000) {
            throw new IllegalArgumentException("Unsafe candidate conversion graph");
        }
        var graphIds = new HashSet<UUID>();
        for (var edge : edges) {
            requireCandidate(edge, merchantId, null);
            if (!graphIds.add(edge.getId())) {
                throw new IllegalStateException("Repeated conversion graph identity");
            }
        }
        UnitConversionForestGuard.requireNoCycle(lower, upper, edges);
        if (candidates.existsByMerchantIdAndLowerUnitIdAndUpperUnitId(
                merchantId, lower, upper)) {
            throw new IllegalArgumentException("Unit conversion pair already proposed");
        }
        var candidate = new InternalUnitConversionCandidate(UUID.randomUUID(),
            merchantId, storeId, lower, upper, canonical, scope.userId(), clock.instant());
        var saved = candidates.saveAndFlush(candidate);
        var savedReceipt = receipt(saved, merchantId, candidate.getId());
        if (!storeId.equals(savedReceipt.originStoreId()) || !lower.equals(savedReceipt.lowerUnitId())
                || !upper.equals(savedReceipt.upperUnitId()) || canonical.numerator() != savedReceipt.numerator()
                || canonical.denominator() != savedReceipt.denominator()
                || !scope.userId().equals(saved.getProposedBy())) {
            throw new IllegalStateException("Inconsistent saved conversion candidate");
        }
        audit.record(merchantId, storeId, null, scope.userId(),
            "INTERNAL_UNIT_CONVERSION_PROPOSED", saved.getId(), null);
        return savedReceipt;
    }

    @Transactional(readOnly = true)
    public Receipt read(String identity, UUID merchantId, UUID storeId, UUID id) {
        if (id == null) throw new IllegalArgumentException("Missing conversion candidate");
        requireScope(identity, merchantId, storeId);
        return receipt(candidates.findByIdAndMerchantIdAndStatus(id, merchantId,
            Status.PROPOSED_UNVERIFIED)
            .orElseThrow(() -> new NoSuchElementException("Conversion unavailable")),
            merchantId, id);
    }

    @Transactional(readOnly = true)
    public Page list(String identity, UUID merchantId, UUID storeId, int page, int limit) {
        if (page < 0 || page > 1000 || limit < 1 || limit > 50) {
            throw new IllegalArgumentException("Invalid page");
        }
        requireScope(identity, merchantId, storeId);
        var slice = candidates.findByMerchantIdAndStatus(
            merchantId, Status.PROPOSED_UNVERIFIED,
            PageRequest.of(page, limit, Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        var rows = slice.getContent();
        if (rows.size() > limit || (slice.hasNext() && rows.size() != limit)) {
            throw new IllegalStateException("Inconsistent conversion candidate page");
        }
        var ids = new HashSet<UUID>();
        var pairs = new HashSet<List<UUID>>();
        var receipts = rows.stream().map(row -> {
            var value = receipt(row, merchantId, null);
            if (!ids.add(value.id()) || !pairs.add(List.of(value.lowerUnitId(), value.upperUnitId()))) {
                throw new IllegalStateException("Repeated conversion candidate identity");
            }
            return value;
        }).toList();
        return new Page(merchantId, storeId, page, limit, page < 1000 && slice.hasNext(),
            List.copyOf(receipts));
    }

    private PosAuthorizationService.AuthorizedStore requireScope(String identity, UUID merchantId, UUID storeId) {
        var scope = authorization.requireStorePermission(identity, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        if (scope == null || scope.userId() == null || merchantId == null || storeId == null
                || !merchantId.equals(scope.merchantId()) || !storeId.equals(scope.storeId())
                || !RolePermissionPolicy.allows(scope.role(), PosPermission.MANAGE_CATALOG)) {
            throw new AccessDeniedException("POS access denied");
        }
        return scope;
    }

    private static boolean permitsCatalog(String role) {
        if (role == null) return false;
        try {
            return RolePermissionPolicy.allows(MerchantRole.valueOf(role), PosPermission.MANAGE_CATALOG);
        } catch (IllegalArgumentException invalid) {
            return false;
        }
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

    private static void requireCandidate(InternalUnitConversionCandidate c, UUID merchantId,
            UUID expectedId) {
        if (c == null || c.getId() == null || c.getOriginStoreId() == null
                || !merchantId.equals(c.getMerchantId())
                || (expectedId != null && !expectedId.equals(c.getId()))
                || c.getStatus() != Status.PROPOSED_UNVERIFIED
                || c.getLowerUnitId() == null || c.getUpperUnitId() == null
                || comparePostgresUuid(c.getLowerUnitId(), c.getUpperUnitId()) >= 0) {
            throw new IllegalStateException("Inconsistent conversion candidate identity");
        }
        try {
            new UnverifiedUnitRatio(c.getNumerator(), c.getDenominator());
        } catch (IllegalArgumentException invalid) {
            throw new IllegalStateException("Invalid stored conversion ratio");
        }
    }

    private static Receipt receipt(InternalUnitConversionCandidate c, UUID merchantId,
            UUID expectedId) {
        requireCandidate(c, merchantId, expectedId);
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
