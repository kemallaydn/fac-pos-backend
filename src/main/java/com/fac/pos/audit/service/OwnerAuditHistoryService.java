package com.fac.pos.audit.service;

import com.aes.identitylogin.core.model.LoginIdentity;
import com.aes.identitylogin.core.port.IdentityStore;
import com.fac.pos.audit.dto.response.OwnerAuditHistoryResponse;
import com.fac.pos.audit.dto.response.OwnerAuditHistoryResponse.Entry;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.merchant.entity.MerchantStatus;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import java.time.ZoneOffset;
import java.time.Instant;
import java.util.List;
import java.util.HashSet;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Strictly nonfinancial, same-merchant OWNER audit reading.
 * Never emit approval_reference or arbitrary action classes. Use a composite
 * keyset (timestamp + id) so same-timestamp events are not skipped.
 */
@Service
public class OwnerAuditHistoryService {
    private static final List<String> VISIBLE_ACTIONS = List.of(
        "MEMBERSHIP_GRANTED", "MEMBERSHIP_ROLE_CHANGED", "MEMBERSHIP_DEACTIVATED",
        "OPERATOR_PROVISIONED", "STORE_ASSIGNED",
        "TERMINAL_REGISTERED", "TERMINAL_SUSPENDED", "TERMINAL_REVOKED",
        "TERMINAL_ACTIVATED", "DEVICE_KEY_ADMITTED", "DEVICE_KEY_REVOKED"
    );
    private static final String COLUMNS = """
        SELECT id, action, created_at, actor_user_id, subject_id, store_id, terminal_id
        FROM pos_audit_events
        WHERE merchant_id = :merchantId AND action IN (:actions)
        """;
    private static final String CURSOR = """
          AND (created_at < :beforeAt
            OR (created_at = :beforeAt AND id < :beforeId))
        """;
    private static final String ORDER = """
        ORDER BY created_at DESC, id DESC LIMIT :fetchLimit
        """;

    private final IdentityStore identities;
    private final PosUserRepository users;
    private final MerchantRepository merchants;
    private final MerchantMembershipRepository memberships;
    private final NamedParameterJdbcTemplate jdbc;

    public OwnerAuditHistoryService(IdentityStore identities, PosUserRepository users,
            MerchantRepository merchants, MerchantMembershipRepository memberships,
            NamedParameterJdbcTemplate jdbc) {
        this.identities = identities;
        this.users = users;
        this.merchants = merchants;
        this.memberships = memberships;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public OwnerAuditHistoryResponse list(String verifiedIdentity, UUID merchantId,
            Instant beforeAt, UUID beforeId, int limit) {
        if (merchantId == null || limit < 1 || limit > 50 ||
                ((beforeAt == null) != (beforeId == null))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid audit cursor or limit");
        }
        if (verifiedIdentity == null || verifiedIdentity.isBlank()) throw denied();
        identities.findById(verifiedIdentity).filter(LoginIdentity::isActive)
            .filter(identity -> verifiedIdentity.equals(identity.id()))
            .orElseThrow(OwnerAuditHistoryService::denied);
        PosUser actor = users.findByIdentityIdAndActiveTrue(verifiedIdentity)
            .orElseThrow(OwnerAuditHistoryService::denied);
        if (actor.getId() == null || !actor.isActive() || !verifiedIdentity.equals(actor.getIdentityId())) {
            throw denied();
        }
        var merchant = merchants.findByIdAndStatus(merchantId, MerchantStatus.ACTIVE)
            .orElseThrow(OwnerAuditHistoryService::denied);
        if (!merchantId.equals(merchant.getId()) || !merchant.isActive()) throw denied();
        var membership = memberships.findByMerchantIdAndUserIdAndActiveTrue(
            merchantId, actor.getId()).orElseThrow(OwnerAuditHistoryService::denied);
        if (!membership.isActive() || !merchantId.equals(membership.getMerchantId())
                || !actor.getId().equals(membership.getUserId())
                || membership.getRole() != MerchantRole.OWNER) throw denied();

        var parameters = new MapSqlParameterSource()
            .addValue("merchantId", merchantId)
            .addValue("actions", VISIBLE_ACTIONS)
            .addValue("fetchLimit", limit + 1);
        if (beforeAt != null) {
            // Bind an explicit TIMESTAMPTZ UTC value. java.sql.Timestamp may
            // otherwise depend on JVM/session timezone when a driver infers
            // the comparison parameter type.
            parameters.addValue("beforeAt", beforeAt.atOffset(ZoneOffset.UTC));
            parameters.addValue("beforeId", beforeId);
        }
        List<Entry> fetched = jdbc.query(
            COLUMNS + (beforeAt == null ? "" : CURSOR) + ORDER,
            parameters,
            (rs, row) -> new Entry(
                rs.getObject("id", UUID.class),
                rs.getString("action"),
                rs.getTimestamp("created_at").toInstant(),
                rs.getObject("actor_user_id", UUID.class),
                rs.getObject("subject_id", UUID.class),
                rs.getObject("store_id", UUID.class),
                rs.getObject("terminal_id", UUID.class)));
        validateRows(fetched, limit + 1, beforeAt, beforeId);
        List<Entry> page = fetched.stream().limit(limit).toList();
        Entry last = fetched.size() > limit ? page.getLast() : null;
        return new OwnerAuditHistoryResponse(
            merchantId, page,
            last == null ? null : last.occurredAt(),
            last == null ? null : last.eventId());
    }

    private static void validateRows(List<Entry> rows, int fetchLimit, Instant before, UUID beforeId) {
        if (rows == null || rows.size() > fetchLimit) throw invalidPage();
        var seen = new HashSet<UUID>();
        Instant previous = before;
        UUID previousId = beforeId;
        for (var row : rows) {
            if (row == null || row.eventId() == null || row.subjectId() == null || row.occurredAt() == null
                    || row.action() == null || !VISIBLE_ACTIONS.contains(row.action())
                    || !seen.add(row.eventId())) throw invalidPage();
            if (previous != null) {
                int compare = row.occurredAt().compareTo(previous);
                if (compare > 0 || (compare == 0 && uuidCompare(row.eventId(), previousId) >= 0)) {
                    throw invalidPage();
                }
            }
            previous = row.occurredAt();
            previousId = row.eventId();
        }
    }

    private static int uuidCompare(UUID left, UUID right) {
        int upper = Long.compareUnsigned(left.getMostSignificantBits(), right.getMostSignificantBits());
        return upper != 0 ? upper : Long.compareUnsigned(left.getLeastSignificantBits(), right.getLeastSignificantBits());
    }

    private static IllegalStateException invalidPage() {
        return new IllegalStateException("Inconsistent audit history");
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("POS access denied");
    }
}
