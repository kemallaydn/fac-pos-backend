-- POS-ARCH-003 B1.8e.2c: strengthen V39 -> V40/V41 evidence identity chain.
-- Each child repeats unverified V39 metadata for historical diagnostics only.
-- Do NOT rewrite existing rows, infer official issuer, or authorize any price.
--
-- UNIQUE keys are necessary PostgreSQL referenced-column constraints.
-- Existing scoped UUID FKs are intentionally retained; the new validated
-- composite FKs also bind each repeated fingerprint/submitter/version.
ALTER TABLE pos_internal_price_policy_evidence_submissions
    ADD CONSTRAINT uk_price_claim_v42_integrity_parent
        UNIQUE (merchant_id, store_id, id, evidence_fingerprint, submitted_by);

ALTER TABLE pos_internal_price_policy_evidence_submissions
    ADD CONSTRAINT uk_price_claim_v42_vault_parent
        UNIQUE (merchant_id, store_id, id, draft_version,
                evidence_fingerprint, submitted_by);

-- Default PostgreSQL ADD FOREIGN KEY validates all existing child rows.
-- If a historical integrity finding has forged claim metadata, FAIL migration
-- rather than "fixing" its evidence or silently accepting counterfeit data.
ALTER TABLE pos_internal_price_policy_integrity_findings
    ADD CONSTRAINT fk_price_integrity_v42_exact_claim
        FOREIGN KEY (merchant_id, store_id, claim_id,
                     claim_fingerprint, submitted_by)
        REFERENCES pos_internal_price_policy_evidence_submissions
                   (merchant_id, store_id, id,
                    evidence_fingerprint, submitted_by)
        ON UPDATE RESTRICT ON DELETE RESTRICT;

-- The encrypted V41 row must also bind the exact V39 snapshot version.
ALTER TABLE pos_internal_price_policy_evidence_vault
    ADD CONSTRAINT fk_price_vault_v42_exact_claim
        FOREIGN KEY (merchant_id, store_id, claim_id, claim_version,
                     claim_fingerprint, submitted_by)
        REFERENCES pos_internal_price_policy_evidence_submissions
                   (merchant_id, store_id, id, draft_version,
                    evidence_fingerprint, submitted_by)
        ON UPDATE RESTRICT ON DELETE RESTRICT;

-- No new VERIFIED, APPROVED, LIVE or price/quote state exists.
-- A matching SHA-256 remains SUBMITTED_UNVERIFIED / INTEGRITY_ONLY.
