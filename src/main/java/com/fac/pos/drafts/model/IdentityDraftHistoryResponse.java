package com.fac.pos.drafts.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Read-only metadata for the operator's own UNPRICED drafts, never a sale. */
public record IdentityDraftHistoryResponse(List<IdentityDraftSummary> drafts) {
    public IdentityDraftHistoryResponse {
        drafts = List.copyOf(drafts);
    }

    public record IdentityDraftSummary(
        UUID draftId, int version, int itemCount, String status, Instant updatedAt
    ) {
        public IdentityDraftSummary {
            if (!"UNPRICED".equals(status) || version < 1 || itemCount < 1 || itemCount > 80) {
                throw new IllegalArgumentException("Invalid non-monetary draft summary");
            }
        }
    }
}
