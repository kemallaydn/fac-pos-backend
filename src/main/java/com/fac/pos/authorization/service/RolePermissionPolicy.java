package com.fac.pos.authorization.service;

import com.fac.pos.authorization.entity.MerchantRole;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;

/**
 * Provisional POS permissions; must be reviewed against final business rules.
 * Deny by default if a role/permission is absent.
 */
public final class RolePermissionPolicy {
    private static final Map<MerchantRole, EnumSet<PosPermission>> PERMISSIONS = Map.of(
        MerchantRole.OWNER, EnumSet.allOf(PosPermission.class),
        MerchantRole.MANAGER, EnumSet.allOf(PosPermission.class),
        MerchantRole.CASHIER, EnumSet.of(PosPermission.READ_CATALOG, PosPermission.SELL),
        MerchantRole.AUDITOR, EnumSet.of(PosPermission.READ_CATALOG, PosPermission.VIEW_REPORTS)
    );

    private RolePermissionPolicy() {}

    public static boolean allows(MerchantRole role, PosPermission permission) {
        return role != null && permission != null && PERMISSIONS.getOrDefault(
            role, EnumSet.noneOf(PosPermission.class)).contains(permission);
    }

    public static boolean requiresStoreAssignment(MerchantRole role) {
        return Objects.equals(role, MerchantRole.CASHIER)
            || Objects.equals(role, MerchantRole.AUDITOR);
    }
}
