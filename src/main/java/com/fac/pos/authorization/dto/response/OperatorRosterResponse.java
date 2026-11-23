package com.fac.pos.authorization.dto.response;

import com.fac.pos.authorization.entity.MerchantRole;
import java.util.List;
import java.util.UUID;

/** Safe read-only merchant staff projection; no identity/email or credentials. */
public record OperatorRosterResponse(
    UUID merchantId, List<OperatorRosterEntry> operators, UUID nextAfterUserId) {
    public OperatorRosterResponse {
        operators = List.copyOf(operators);
    }

    public record OperatorRosterEntry(
        UUID userId, String displayName, MerchantRole role,
        boolean posUserActive, boolean allActiveStores, List<UUID> assignedStoreIds) {
        public OperatorRosterEntry {
            assignedStoreIds = List.copyOf(assignedStoreIds);
        }
    }
}
