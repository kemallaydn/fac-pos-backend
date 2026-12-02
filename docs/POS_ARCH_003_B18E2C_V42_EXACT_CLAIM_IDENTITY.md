# POS-ARCH-003 B1.8e.2c | Exact V39 evidence metadata foreign keys (Flyway V42)

Partial backend epic #178/mobile epic #327, scoped [#208](https://github.com/kemallaydn/fac-pos-backend/issues/208). External legal and official issuer authority [#207](https://github.com/kemallaydn/fac-pos-backend/issues/207) remains OPEN. This is **database referential integrity** and never approval.

## Previously observed risk
V40 `pos_internal_price_policy_integrity_findings` and V41 `pos_internal_price_policy_evidence_vault` duplicated the V39 submitted claim fingerprint, submitter, and V41 draft version. Existing PostgreSQL FK guaranteed only `(merchant_id,store_id,claim_id)`, allowing mismatched duplicate metadata from direct SQL insertion/update even when the Java service normally checked it. An untrusted DB writer must not be able to forge internal diagnostics with a different original submitter, fingerprint or proposal version.

## V42 contract
- V39 gains scoped UNIQUE reference keys: `(merchant_id,store_id,id,evidence_fingerprint,submitted_by)` and `(merchant_id,store_id,id,draft_version,evidence_fingerprint,submitted_by)`. These duplicate canonical identity fields to support PostgreSQL referencing constraints; no V39 data is rewritten.
- V40 gains validated FK `fk_price_integrity_v42_exact_claim`: `(merchant_id,store_id,claim_id,claim_fingerprint,submitted_by)` references exact V39 claim. V40's independent OWNER reviewer and separate SHA-256 observation remain unmodified; a `MATCHED_UNVERIFIED` status still means byte consistency only.
- V41 gains validated FK `fk_price_vault_v42_exact_claim`: `(merchant_id,store_id,claim_id,claim_version,claim_fingerprint,submitted_by)` references V39 claim and snapshot. AES-256-GCM ciphertext, nonce, AAD, key rotation constraints and `STORED_UNVERIFIED` meaning remain unchanged.
- PostgreSQL `ADD CONSTRAINT FOREIGN KEY` validates historical data immediately, with `ON UPDATE RESTRICT ON DELETE RESTRICT`; inconsistent historical rows block migration, with **no silent data repair and no unverified evidence relabeling**.
- Existing scoped UUID FKs and B1.8b `BLOCKED` readiness are preserved. Production app DB role still cannot INSERT V39/V40/V41. No HTTP, mobile, issuer registry, authenticated government key, price approval or Kasa impact.

## Verification
- PostgreSQL16 Testcontainers: matching V39/V40 and V39/V41 service operations still succeed; forged V40 fingerprint and sender, forged V41 version, digest and sender fail at DB; direct child and parent metadata rewriting fails after valid service inserts; readiness stays BLOCKED.
- Production migration boundary verifies Flyway max version **42**, both exact FKs exist and `pg_constraint.convalidated=true`, and runtime role lacks INSERT on evidence relations. Full exact PR HEAD Java25/PostgreSQL CI must finish SUCCESS before SHA-locked squash.
- Future: externally validated issuer key ownership, source signatures and independent legal tax/merchant authorization are separate **unmet** gates tracked under #207. V42 does not upgrade any SUBMITTED_UNVERIFIED, INTEGRITY_ONLY or STORED_UNVERIFIED record to VERIFIED/APPROVED.
