# POS-ARCH-003 B1.8e.1 | Encrypted policy evidence without issuer verification

Scoped [#201](https://github.com/kemallaydn/fac-pos-backend/issues/201), part of backend epic #178/mobile epic #327. Based on V39 SUBMITTED_UNVERIFIED claim and V40 independent OWNER INTEGRITY_ONLY review, not an approved price or legal source.

## Data and security contract
Flyway **V41** appends a unique `pos_internal_price_policy_evidence_vault` row per claim (merchant/store/claim composite FK), containing 12-byte random nonce, AES-256-GCM ciphertext with 16-byte authentication tag, key version 1, exact SHA-256 fingerprint and actor/timestamp, with status **STORED_UNVERIFIED** only. The database does not store plaintext.

Separate server key `FAC_POS_INTERNAL_EVIDENCE_VAULT_KEY_V1` must be a Base64-encoded 32-byte secret, not the provider vault key. Cipher uses AES-GCM with domain-separated, exact merchant/store/claim/version/fingerprint authenticated additional data. Missing/wrong key, nonce/tamper, or scope mismatch fails closed. Keep key securely outside repository/database; no rotation or production KMS workflow exists yet.

Feature switch `FAC_POS_INTERNAL_EVIDENCE_VAULT_ENABLED=false` is default OFF and hard OFF in production. With switch ON, missing key causes startup failure. This server-internal service has NO HTTP or mobile route. The active V39 claim submitter alone can store bounded 1..2MiB bytes after exact hash, tenant/store and active draft/proposal/product/version checks. Encrypted insert and audit share a transaction. A distinct active OWNER can invoke server-side `verifyStoredClaim`, decrypt with scope binding, check digest again, pass ephemeral bytes to the existing V40 integrity recorder, and wipe decrypted bytes in finally. Audit/duplicate/cross-tenant/corruption failures prevent any partial financial state.

**A matched hash is NOT a verified issuer, signed source, legally approved VAT/unit/currency policy or sellable price.** B1.8b remains BLOCKED even after owner review. No public file upload, malware scanning, document format validation, retention/deletion, backup/rotation plan, independently trusted issuer, official legal approval, Kasa, quote, stock, provider/PSP/TMS or fiscal route is implemented. Encrypted PostgreSQL bytea is a source-only engineering step and must not be deployed without document privacy/consent and operational key lifecycle approval. Backend #178 and mobile #327 remain OPEN.

Java25 unit/crypto and PostgreSQL16 Testcontainers cover tenant, scope, tampering, missing key, bounded files, distinct reviewer, audit rollback, SQL constraints and permanent BLOCKED. Exact PR-head CI required before squash.
