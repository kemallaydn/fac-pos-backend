# POS-ARCH-003 B3.7a | Detached EXTERNAL evidence signature candidate boundary

Date: 2026-12-05 | Backend epic [#178](https://github.com/kemallaydn/fac-pos-backend/issues/178) / mobile epic [#327](https://github.com/kemallaydn/fac-pos-mobile/issues/327)

## What this slice actually does

- Source-only pure Java `SignedExternalEvidenceEnvelope` produces deterministic, version/domain-separated, length-prefixed bytes for an **illustrative**, proposed Ed25519 signature. It binds merchant, store, capability, V49 proposal/version, V51 submission, provider identity, evidence kind, contract version, declared SHA-256, case ref, evidence dates, issuer key ID and signature validity.
- `ExternalEvidenceSignatureAssessment` compares all signed V51 fields against an independently loaded **trusted database snapshot** and checks the V49 EXTERNAL candidate matches exact merchant/store/capability/provider/proposal/version. Requires the separate B3.6 digest outcome `CONTENT_HASH_MATCHED_UNATTESTED`; rejects absent/mismatched bytes, key, scope, expired/revoked key, wrong signing window or altered detached Ed25519 signature. Candidate keys must be **server-side pre-provisioned**, with strict merchant/provider/capability, time and revocation restrictions. Duplicate key IDs are rejected.
- Successful crypto can return only `SIGNATURE_VALID_ORIGIN_UNVERIFIED`. **That outcome is not an issuer trust decision**, not legal/provider contract approval, not source-policy authorization, not staging acceptance and never grants quote, stock, payment or fiscal authority.

## Explicitly absent / non-negotiable release gates

There is **no trust anchor source, official ERP issuer verification, certificate chain or revocation feed**, production artifact storage, backend service wiring, database migration, HTTP endpoint, mobile DTO, runtime feature flag or source activation; the pure helper cannot independently execute in production. There are no keys, signatures or real provider contract fixtures in Git. The existing V51 submission ledger remains `SUBMITTED_UNVERIFIED`, source-policy proposals stay `PROPOSED_UNVERIFIED`, and all financial/provider/terminal gates remain OFF.

**Important**: a digest outcome provided to this isolated helper is not an authenticated runtime proof. Before production-facing use, an audited server-side orchestrator must obtain the exact V51/V49 scoped immutable snapshot, stream bytes from a separately reviewed immutable object store (same digest and origin key), perform the B3.6 hash inside the same snapshot/custody boundary, load provider-validated public keys from separately managed trust infrastructure, and log bounded review decisions without retaining document contents. Do not accept client-provided signed envelopes, keys, URLs, paths or precomputed digest outcomes as trust.

Real ERP staging must independently verify authenticated TLS, signed vendor-issued successful/not-found/error fixtures, contract and identity/currency/unit/tax/stock semantics, expiry, idempotency, outage/UNKNOWN/HOLD, audit and manually reviewed source-switch safety. Never silently fall back to INTERNAL price or stock if EXTERNAL authority is down.

## Verification

- Pure regression tests: `src/test/java/com/fac/pos/sourcing/model/ExternalEvidenceSignatureAssessmentTest.java`.
- Required: exact PR HEAD Java 25 compile/unit + PostgreSQL16 Testcontainers full GitHub Actions SUCCESS before merging.
- Local Java 25/Maven/PostgreSQL: NOT RUN in the GitHub-connector environment. No real ERP staging, production vault, operator certificate, Android or fiscal test performed.
