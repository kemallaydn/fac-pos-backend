package com.fac.pos.inventory.model;

import com.fac.pos.inventory.model.InternalStockHoldCandidateSettlement.Action;
import java.util.Objects;
import java.util.UUID;
import javax.sql.DataSource;

/**
 * Dormant, explicit RELEASE-only compatibility facade for candidate stock.
 * The shared V60 transaction owns release/fulfillment exclusion and replay.
 * No payment UNKNOWN decision, expiry, production bean or endpoint.
 */
public final class InternalStockHoldCandidateBasketRelease {
    private final InternalStockHoldCandidateBasketSettlement settlement;

    public InternalStockHoldCandidateBasketRelease(DataSource dataSource) {
        this.settlement = new InternalStockHoldCandidateBasketSettlement(dataSource);
    }

    public record Released(UUID requestId, UUID batchId, UUID merchantId, UUID storeId,
            int lineCount) {
        public Released {
            Objects.requireNonNull(requestId);
            Objects.requireNonNull(batchId);
            Objects.requireNonNull(merchantId);
            Objects.requireNonNull(storeId);
            if (lineCount < 1 || lineCount > 16) {
                throw new IllegalArgumentException("Invalid candidate release count");
            }
        }
    }

    public Released release(UUID requestId, UUID batchId, UUID merchantId, UUID storeId) {
        var result = settlement.settle(requestId, batchId, merchantId, storeId, Action.RELEASE);
        return new Released(result.requestId(), result.batchId(), result.merchantId(),
            result.storeId(), result.lineCount());
    }
}
