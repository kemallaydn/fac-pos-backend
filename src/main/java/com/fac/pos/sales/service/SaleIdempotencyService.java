package com.fac.pos.sales.service;

import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.authorization.service.RolePermissionPolicy;
import com.fac.pos.sales.entity.SaleIdempotencyKey;
import com.fac.pos.sales.entity.SaleReservationState;
import com.fac.pos.sales.repository.SaleIdempotencyKeyRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Internal-only POS-BE-006. No HTTP controller and NO call to an acquiring or
 * TMS provider. This step reserves a transaction identifier, NOT a sale.
 *
 * A future controller may call this only after it has authenticated the caller,
 * validated the entire sale payload and calculated the SHA-256 digest of the
 * server-canonical payload. Never accept a client-claimed digest as authority.
 */
@Service
public class SaleIdempotencyService {
    private final PosAuthorizationService authorization;
    private final SaleIdempotencyKeyRepository keys;
    private final boolean enabled;
    private final Clock clock;

    @Autowired
    public SaleIdempotencyService(PosAuthorizationService authorization,
            SaleIdempotencyKeyRepository keys,
            @Value("${fac.pos.sales.reservation-enabled:false}") boolean enabled) {
        this(authorization, keys, enabled, Clock.systemUTC());
    }

    SaleIdempotencyService(PosAuthorizationService authorization,
            SaleIdempotencyKeyRepository keys, boolean enabled, Clock clock) {
        this.authorization = Objects.requireNonNull(authorization);
        this.keys = Objects.requireNonNull(keys);
        this.enabled = enabled;
        this.clock = Objects.requireNonNull(clock);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Reservation reserve(String verifiedIdentityId, UUID merchantId, UUID storeId,
            UUID terminalId, UUID clientTransactionId, String canonicalPayloadSha256) {
        if (!enabled) throw new AccessDeniedException("Sale reservation disabled");
        if (merchantId == null || storeId == null || terminalId == null
                || clientTransactionId == null || canonicalPayloadSha256 == null
                || !canonicalPayloadSha256.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Invalid idempotency reservation");
        }

        var authorized = authorization.requireActiveTerminalForSale(
            verifiedIdentityId, merchantId, storeId, terminalId);
        if (authorized == null || authorized.userId() == null
                || !merchantId.equals(authorized.merchantId())
                || !storeId.equals(authorized.storeId())
                || !RolePermissionPolicy.allows(authorized.role(), PosPermission.SELL)) {
            throw new AccessDeniedException("POS access denied");
        }
        Instant now = clock.instant();
        UUID proposedId = UUID.randomUUID();
        int inserted = keys.insertIfAbsent(proposedId, merchantId, storeId, terminalId,
            clientTransactionId, canonicalPayloadSha256, authorized.userId(), now);
        if (inserted < 0 || inserted > 1) {
            throw new IllegalStateException("Sale key persistence did not complete");
        }

        // A second request never changes the owner/store/terminal/digest of an
        // existing key. In PostgreSQL READ COMMITTED, the SELECT after
        // INSERT...ON CONFLICT sees the winning committed row.
        SaleIdempotencyKey stored = keys
            .findByMerchantIdAndClientTransactionId(merchantId, clientTransactionId)
            .orElseThrow(() -> new IllegalStateException("Sale key unavailable"));
        // The first authorized actor owns the reservation. A different
        // cashier at the SAME store and terminal may have SELL permission,
        // but that is not authority to adopt another actor's stable UUID.
        // Reconciliation/handover must be a separately reviewed read-only flow.
        // Validate the full returned identity as defense-in-depth even though
        // the repository SELECT already filters merchant + transaction.
        if (stored.getId() == null || (inserted == 1 && !proposedId.equals(stored.getId()))
                || stored.getCreatedByUserId() == null
                || !stored.getCreatedByUserId().equals(authorized.userId())
                || !merchantId.equals(stored.getMerchantId())
                || !clientTransactionId.equals(stored.getClientTransactionId())
                || !storeId.equals(stored.getStoreId())
                || !terminalId.equals(stored.getTerminalId())
                || !canonicalPayloadSha256.equals(stored.getPayloadSha256())
                || stored.getState() != SaleReservationState.RESERVED) {
            // Identical generic conflict for any mismatch: never disclose
            // another actor, tenant, store, terminal or document fingerprint.
            throw new SaleIdempotencyConflictException();
        }
        return new Reservation(stored.getId(), clientTransactionId, stored.getState(), inserted == 0);
    }

    public record Reservation(UUID reservationId, UUID clientTransactionId,
                              SaleReservationState state, boolean duplicate) {}
}
