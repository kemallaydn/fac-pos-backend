package com.fac.pos.drafts.model;

/** Untrusted operator-entered display identity, never an authorized price or stock. */
public record IdentityDraftLine(
    String barcode, String stockCode, String description, Integer quantity) {}
