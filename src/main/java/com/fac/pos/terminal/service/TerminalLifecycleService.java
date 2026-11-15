package com.fac.pos.terminal.service;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.terminal.entity.Terminal;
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
        var scope = authorization.requireStorePermission(
            verifiedIdentityId, merchantId, storeId, PosPermission.MANAGE_TERMINALS);
        Terminal terminal = terminals.save(new Terminal(UUID.randomUUID(), merchantId,
            storeId, terminalCode, clock.instant()));
        audit.record(merchantId, storeId, terminal.getId(), scope.userId(),
            "TERMINAL_REGISTERED", terminal.getId(), null);
        return terminal.getId();
    }

    @Transactional
    public void suspend(String verifiedIdentityId, UUID merchantId, UUID storeId, UUID terminalId) {
        var scope = authorization.requireStorePermission(
            verifiedIdentityId, merchantId, storeId, PosPermission.MANAGE_TERMINALS);
        Terminal terminal = findScopedAndLocked(merchantId, storeId, terminalId);
        terminal.suspend(clock.instant());
        audit.record(merchantId, storeId, terminalId, scope.userId(),
            "TERMINAL_SUSPENDED", terminalId, null);
    }

    @Transactional
    public void revoke(String verifiedIdentityId, UUID merchantId, UUID storeId, UUID terminalId) {
        var scope = authorization.requireStorePermission(
            verifiedIdentityId, merchantId, storeId, PosPermission.MANAGE_TERMINALS);
        Terminal terminal = findScopedAndLocked(merchantId, storeId, terminalId);
        var now = clock.instant();
        terminal.revoke(now);

        // Same DB transaction, under a tenant-scoped terminal row lock:
        // local terminal + trust key are denied immediately and the remote
        // provider cleanup obligation survives a crash or network outage.
        trustedKeys.findByMerchantIdAndStoreIdAndTerminalIdAndRevokedAtIsNull(
            merchantId, storeId, terminalId).ifPresent(key -> {
                key.revoke(now);
                audit.record(merchantId, storeId, terminalId, scope.userId(),
                    "DEVICE_KEY_REVOKED", terminalId, null);
            });
        revocations.saveAndFlush(new TerminalCredentialRevocation(
            UUID.randomUUID(), merchantId, storeId, terminalId, scope.userId(), now));
        audit.record(merchantId, storeId, terminalId, scope.userId(),
            "TERMINAL_REVOKED", terminalId, null);
    }

    private Terminal findScopedAndLocked(UUID merchantId, UUID storeId, UUID terminalId) {
        if (terminalId == null) throw new AccessDeniedException("POS access denied");
        return terminals.lockByIdAndMerchantIdAndStoreId(terminalId, merchantId, storeId)
            .orElseThrow(() -> new AccessDeniedException("POS access denied"));
    }
}
