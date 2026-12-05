# POS-ARCH-003 B3.7c | ERP staging evidence readiness matrix (source-only)

Session state: PAUSED_CI | 2026-12-05 UTC | ChatGPT GitHub connector
Backend baseline main: ed6c80672804100c5a4e4fc1bf6c2054e25742c0
Mobile main: d39ecaa2237d8aa92550a54e3e55f35bd533886f
Branch: feat/pos-arch-003-b37c-staging-evidence-matrix-20261205
Backend epic #178 / mobile epic #327 OPEN
Related PR #231 B3.7b OPEN, exact-head #47532508815 QUEUED at start. #230 B3.7a MERGED with PASS.

## Scope
Implement inert offline conformance matrix for sanitized ERP staging evidence. Explicit missing, failed, inconclusive and externally verified states; no fixture can activate EXTERNAL source or give price/stock/payment permission. Validation must tie all evidence to merchant/store/provider/capability/proposal/version/contract version; duplicate and stale records deny. No real staging credentials/provider, runtime beans/HTTP, storage, migration or financial permissions. Avoid overlapping files with #231.

## START
- No local checkout assumed. Use isolated GitHub branch and commit this session first.
- Local Java25/PostgreSQL NOT RUN. Require exact PR-head self-hosted CI success before merging.
- Source: docs/PMS_CATALOG_CONNECTOR.md, canonical POS_ARCH_003 ADR, B3.7a model.
- Implemented and committed pure ExternalStagingFixtureReadiness (eight required cases, bounded rows, exact V49 candidate scope, mandatory contract, duplicate/stale/failed/uncertain findings, always NOT_APPROVED_NOT_ACTIVATABLE).
- Added ExternalStagingFixtureReadinessTest and docs/POS_ARCH_003_B37C_ERP_STAGING_EVIDENCE_MATRIX.md. No real ERP fixtures, staging connections, key material, provider signer, trusted storage or source activation.
- PAUSED_CI pending exact-head GitHub Actions. Local Maven/PostgreSQL NOT RUN. Next: inspect CI, fix failures, merge only after SUCCESS; independently acquire authorized real staging evidence and verified issuer/object custody.
