package com.fac.pos.drafts.model;

import java.util.List;
import java.util.UUID;

/** No monetary, tax, inventory or payment fields are accepted. */
public record IdentityDraftCommand(
    UUID draftId,
    UUID merchantId,
    UUID storeId,
    UUID terminalId,
    Integer expectedVersion,
    List<IdentityDraftLine> items) {}
