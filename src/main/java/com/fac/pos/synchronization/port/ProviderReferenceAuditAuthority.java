package com.fac.pos.synchronization.port;

/**
 * Independent fleet-wide security auditor, NOT a merchant OWNER permission.
 * Identity must come from a server-verified principal, never a client header.
 * Real operator approval/control-plane integration is deliberately absent.
 */
@FunctionalInterface
public interface ProviderReferenceAuditAuthority {
    void requireSecurityAuditor(String verifiedIdentityId);
}
