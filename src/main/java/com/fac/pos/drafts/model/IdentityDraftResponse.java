package com.fac.pos.drafts.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Persisted identity-only draft. Status UNPRICED explicitly forbids checkout. */
public record IdentityDraftResponse(
    UUID draftId, UUID merchantId, UUID storeId, UUID terminalId,
    int version, String status, List<IdentityDraftLine> items, Instant updatedAt) {
    public IdentityDraftResponse {
        if (!"UNPRICED".equals(status)) throw new IllegalArgumentException("Draft is not monetary");
        items = List.copyOf(items);
    }
}
