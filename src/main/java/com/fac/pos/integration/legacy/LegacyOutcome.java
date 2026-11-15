package com.fac.pos.integration.legacy;

/**
 * External response interpretation only, NOT a confirmed financial settlement.
 * UNKNOWN must trigger provider reconciliation, never an automatic new charge.
 */
public enum LegacyOutcome {
    SUCCESS,
    REJECTED,
    PENDING,
    UNKNOWN
}
