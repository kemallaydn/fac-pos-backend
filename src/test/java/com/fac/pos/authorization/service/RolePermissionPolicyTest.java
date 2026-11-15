package com.fac.pos.authorization.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fac.pos.authorization.entity.MerchantRole;
import org.junit.jupiter.api.Test;

class RolePermissionPolicyTest {
    @Test
    void cashierCanSellButCannotRefundOrManageTerminals() {
        assertTrue(RolePermissionPolicy.allows(MerchantRole.CASHIER, PosPermission.SELL));
        assertFalse(RolePermissionPolicy.allows(MerchantRole.CASHIER, PosPermission.REFUND));
        assertFalse(RolePermissionPolicy.allows(MerchantRole.CASHIER, PosPermission.MANAGE_TERMINALS));
        assertTrue(RolePermissionPolicy.requiresStoreAssignment(MerchantRole.CASHIER));
    }

    @Test
    void auditorCannotSell() {
        assertTrue(RolePermissionPolicy.allows(MerchantRole.AUDITOR, PosPermission.VIEW_REPORTS));
        assertFalse(RolePermissionPolicy.allows(MerchantRole.AUDITOR, PosPermission.SELL));
    }

    @Test
    void unknownRolesOrPermissionsAreDenied() {
        assertFalse(RolePermissionPolicy.allows(null, PosPermission.SELL));
        assertFalse(RolePermissionPolicy.allows(MerchantRole.OWNER, null));
    }
}
