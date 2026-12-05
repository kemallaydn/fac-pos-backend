# POS-ARCH-003 B3.6a | External artifact byte digest assessment, not provider certification

Date: 2026-12-05 UTC | State: STARTED | Agent: ChatGPT GitHub connector
Backend repo: kemallaydn/fac-pos-backend | branch: feat/pos-arch-003-b36-artifact-digest-assessment-20261205 | baseline backend main: e97560cf80138ca641a4907b1a7e782fe0d503ff
Partner mobile main: d39ecaa2237d8aa92550a54e3e55f35bd533886f
Backend epic #178 and mobile #327: OPEN, partial delivery.

## Start truth
- PR #228 MERGED at e97560cf80138ca641a4907b1a7e782fe0d503ff, exact PR-head GitHub run #47527341029 SUCCESS, 772/772 tests; post-merge backend main run #47527838532 IN_PROGRESS at last inspection. No open backend or mobile PRs at start.
- V51 stores sanitized SUBMITTED_UNVERIFIED digest/case metadata only; no stored artifact, signed attestation, actual provider staging or trusted connector. B3.4 UNKNOWN/HOLD/no-fallback diagnostics and B3.3 review CAS are not activation.
- Canonical backend ADR and mobile counterpart prohibit mobile provider credentials, routing/price/stock authority bypass.

## B3.6a narrow scope
- Pure, streaming SHA-256 verifier computes bytes actually supplied from a trusted backend-only port, bounded to <=1 MiB, safe on empty, oversized, truncated, unreadable or mismatched data. A digest match means only CONTENT_HASH_MATCHED_UNATTESTED, never verified external origin or readiness.
- Define explicit ExternalEvidenceArtifactPort boundary for exact merchant/store/proposal/submission/provider/digest lookup with no untrusted URL, path, uploaded bytes or direct mobile access. No concrete production implementation exists: enabling the separately OFF service without trusted port deliberately FAILS STARTUP. In tests, inject an in-memory fixture port with deterministic bytes only.
- Default-OFF, production hard-OFF OWNER-only assessment service requires different OWNER from metadata submitter, exact V51/V49 scoped EXTERNAL binding, current declared validity, checks artifact origin equals requested key, streams hash, returns non-authoritative result with no persistence and no quote/stock/payment/fallback.
- Unit and PostgreSQL16 Testcontainers regressions for SHA256 match/mismatch/bound, role/scope/version/provider, expiry, port absent/wrong origin/failure, no mutation. Production no-service boundary and default safety tests.
- No migration, new HTTP route, live provider adapter, artifact upload/storage/URL, signature checks, policy switch, financial or stock behavior. No external contract readiness claim. External evidence and device gates OPEN.

## Verification gate
Local tests NOT RUN. Exact PR HEAD Java25 compile/pure unit/full PostgreSQL16 CI SUCCESS required before conflict-free squash; no live provider/device staging acceptance.

## Implementation checkpoint | PAUSED_CI

- Created backend-only ExternalEvidenceArtifactPort exact-scope interface without any concrete production bean, preventing accidental activation without approved storage. No URL, file path, upload or provider credentials. V51 unchanged.
- Added ExternalEvidenceDigestAssessment streaming SHA256 (1 MiB cap, constant-time comparison, typed IO/empty/oversize/mismatch outcomes) and OWNER-only ExternalEvidenceArtifactAssessmentService. The submitter cannot self-assess; rechecks V49/V51 EXTERNAL provider/version/merchant/store and expiry, port origin and closes stream. Match is always UNATTESTED, verdict UNVERIFIED_NOT_ADMISSIBLE, no transaction writes.
- Added 5 SHA pure unit tests, 7 Mockito authorization/port/scope tests and PostgreSQL16 integration tests with exclusively in-memory fixture port for independent OWNER, wrong digest, missing bytes, cross-store/tenant, non-OWNER and no write side effects. Production hard-OFF/absent port+service and static default-off test.
- Local tests NOT RUN; require exact PR head Java25 + PostgreSQL16 Testcontainers CI SUCCESS and no conflicts. No real signed/verified provider artifacts, external network staging, attestation, active source, sale/inventory/payment/fiscal/device acceptance. Epics #178/#327 OPEN.
