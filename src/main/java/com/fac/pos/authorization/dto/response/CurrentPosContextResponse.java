package com.fac.pos.authorization.dto.response;

import com.fac.pos.authorization.entity.MerchantRole;
import java.util.List;
import java.util.UUID;

/**
 * A read-only selection catalog for a verified POS identity.
 * Merchant/store membership is NOT terminal activation, permission to sell,
 * payment readiness or proof that any hardware device is trusted.
 */
public record CurrentPosContextResponse(UUID userId, List<MerchantScope> merchants) {
    public record MerchantScope(
            UUID id,
            String name,
            MerchantRole role,
            List<StoreScope> stores) {}

    public record StoreScope(UUID id, String code, String name) {}
}
