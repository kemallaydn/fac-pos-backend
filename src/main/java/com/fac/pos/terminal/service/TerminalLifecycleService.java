package com.fac.pos.terminal.service;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.authorization.service.RolePermissionPolicy;
import com.fac.pos.terminal.entity.Terminal;
import com.fac.pos.terminal.entity.TerminalStatus;
import com.fac.pos.terminal.entity.TerminalCredentialRevocation;
import com.fac.pos.terminal.repository.TerminalRepository;
import com.fac.pos.terminal.repository.TrustedTerminalDeviceKeyRepository;
import com.fac.pos.terminal.repository.TerminalCredentialRevocationRepository;
import java.time.Clock;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registered terminal stays PENDING until a separate verified device attestation
 * and credential enrollment process is implemented. No direct activation here.
 */
@Service
public class TerminalLifecycleService {
    private final TerminalRepository terminals;
    private final TrustedTerminalDeviceKeyRepository trustedKeys;
    private final TerminalCredentialRevocationRepository revocations;
    private final PosAuthorizationService authorization;
    private final PosAuditService audit;
    private final Clock clock;

    public TerminalLifecycleService(TerminalRepository terminals,
            TrustedTerminalDeviceKeyRepository trustedKeys,
            TerminalCredentialRevocationRepository revocations,
            PosAuthorizationService authorization, PosAuditService audit) {
        this.terminals = terminals;
        this.trustedKeys = trustedKeys;
        this.revocations = revocations;
        this.authorization = authorization;
        this.audit = audit;
        this.clock = Clock.systemUTC();
    }

    @Transactional
    public UUID registerPending(String verifiedIdentityId, UUID merchantId, UUID storeId, String terminalCode) {
        if (terminalCode == null || !terminalCode.matches("[A-Za-z0-9_-]{1,40}")) {
            throw new IllegalArgumentException("Invalid terminal code");
        }
        var scope = requireScope(verifiedIdentityId, merchantId, storeId);
        UUID terminalId = UUID.randomUUID();
        Terminal terminal = terminals.save(new Terminal(terminalId, merchantId,
            storeId, terminalCode, clock.instant()));
        if (!exactTerminal(terminal, merchantId, storeId, terminalId)
                || terminal.getStatus() != TerminalStatus.PENDING
                || !terminalCode.equals(terminal.getCode())) throw integrityFailure();
        audit.record(merchantId, storeId, terminal.getId(), scope.userId(),
            "TERMINAL_REGISTERED", terminal.getId(), null);
        return terminal.getId();
    }

    @Transactional
    public void suspend(String verifiedIdentityId, UUID merchantId, UUID storeId, UUID terminalId) {
        var scope = requireScope(verifiedIdentityId, merchantId, storeId);
        Terminal terminal = findScopedAndLocked(merchantId, storeId, terminalId);
        terminal.suspend(clock.instant());
        audit.record(merchantId, storeId, terminalId, scope.userId(),
            "TERMINAL_SUSPENDED", terminalId, null);
    }

    @Transactional
    public void revoke(String verifiedIdentityId, UUID merchantId, UUID storeId, UUID terminalId) {
        var scope = requireScope(verifiedIdentityId, merchantId, storeId);
        Terminal terminal = findScopedAndLocked(merchantId, storeId, terminalId);
        var now = clock.instant();
        terminal.revoke(now);

        // Same DB transaction, under a tenant-scoped terminal row lock:
        // local terminal + trust key are denied immediately and the remote
        // provider cleanup obligation survives a crash or network outage.
        trustedKeys.findByMerchantIdAndStoreIdAndTerminalIdAndRevokedAtIsNull(
            merchantId, storeId, terminalId).ifPresent(key -> {
                if (key.getId() == null || !merchantId.equals(key.getMerchantId())
                        || !storeId.equals(key.getStoreId()) || !terminalId.equals(key.getTerminalId())
                        || key.getRevokedAt() != null) throw integrityFailure();
                key.revoke(now);
                audit.record(merchantId, storeId, terminalId, scope.userId(),
                    "DEVICE_KEY_REVOKED", terminalId, null);
            });
        UUID intentId = UUID.randomUUID();
        var intent = revocations.saveAndFlush(new TerminalCredentialRevocation(
            intentId, merchantId, storeId, terminalId, scope.userId(), now));
        if (intent == null || !intentId.equals(intent.getId())
                || !merchantId.equals(intent.getMerchantId()) || !storeId.equals(intent.getStoreId())
                || !terminalId.equals(intent.getTerminalId()) || !scope.userId().equals(intent.getRequestedByUserId())
                || intent.getStatus() != TerminalCredentialRevocation.Status.PENDING
                || intent.getRequestedAt() == null || intent.getAcknowledgedAt() != null) throw integrityFailure();
        audit.record(merchantId, storeId, terminalId, scope.userId(),
            "TERMINAL_REVOKED", terminalId, null);
    }

    private Terminal findScopedAndLocked(UUID merchantId, UUID storeId, UUID terminalId) {
        if (terminalId == null) throw new AccessDeniedException("POS access denied");
        return terminals.lockByIdAndMerchantIdAndStoreId(terminalId, merchantId, storeId)
            .filter(terminal -> exactTerminal(terminal, merchantId, storeId, terminalId))
            .orElseThrow(() -> new AccessDeniedException("POS access denied"));
    }

    private PosAuthorizationService.AuthorizedStore requireScope(
            String verifiedIdentityId, UUID merchantId, UUID storeId) {
        var scope = authorization.requireStorePermission(
            verifiedIdentityId, merchantId, storeId, PosPermission.MANAGE_TERMINALS);
        if (scope == null || scope.userId() == null || merchantId == null || storeId == null
                || !merchantId.equals(scope.merchantId()) || !storeId.equals(scope.storeId())
                || !RolePermissionPolicy.allows(scope.role(), PosPermission.MANAGE_TERMINALS)) {
            throw new AccessDeniedException("POS access denied");
        }
        return scope;
    }

    private static boolean exactTerminal(Terminal terminal, UUID merchantId, UUID storeId, UUID terminalId) {
        return terminal != null && terminalId.equals(terminal.getId())
            && merchantId.equals(terminal.getMerchantId()) && storeId.equals(terminal.getStoreId())
            && terminal.getStatus() != null;
    }

    private static IllegalStateException integrityFailure() {
        return new IllegalStateException("Terminal lifecycle integrity check failed");
    }
}
