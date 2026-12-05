# POS-ARCH-003 B3.5a | Unverified external provider evidence metadata

Date: 2026-12-05 UTC | agent: ChatGPT via GitHub app | State: STARTED
Repo: kemallaydn/fac-pos-backend
Branch: feat/pos-arch-003-b35-provider-evidence-intake-20261205
Baseline backend main: 242f9c663d1d3b4a77de8dfa93042b6094a21204
Partner mobile main: d39ecaa2237d8aa92550a54e3e55f35bd533886f
Parent backend #178 / mobile #327: both OPEN.

## Observed facts
- PR #227 squash merged into backend main. Backend merge-side run #47525729290 completed SUCCESS; exact PR HEAD #47525456273 SUCCESS (762/762 tests). No open PRs in either repo.
- V49 source candidates and V50 review CAS are expressly non-authoritative. SourceCandidateFailureAssessment is pure/no-fallback, not a provider attestor. Real authorized provider fixtures, staging, contract version, credential/HTTPS trust, unit/tax and stock semantics remain OPEN.
- Companion mobile ADR prohibits mobile provider credentials and server authority bypass. This work is backend-only, no API/mobile change.

## Narrow deliverable
- Flyway V51 immutable EXTERNAL provider *evidence metadata submissions* for exact V49 merchant/store/capability/candidate version. Evidence categories, bounded opaque case ref and lower-hex SHA-256 content digest, declared contract version, declared observation timestamps. No files, URLs, credentials, raw request/response payloads or secrets stored.
- Strict SQL tenant/store/proposal FK, EXTERNAL candidate + exact provider key check, immutability and duplicate digest constraint. OWNER-only service; proposer may submit evidence but cannot certify it. Same-transaction audit, scoped reads; separately default OFF, hard OFF in production, runtime DB no INSERT/UPDATE and V51 production boundary.
- No certified readiness, no provider call, no signed attestation, no source approval/CAS activation, no quote/stock/payment/fiscal authority. SHA-256 declared digest is NOT a verified artifact.
- Mockito and PostgreSQL16 Testcontainers integrity/tenant/duplicate/immutable/role tests. Local Java/PostgreSQL NOT RUN, exact-head CI SUCCESS required before merge. Provider/device/staging still NOT RUN.

## Implementation checkpoint | PAUSED_CI

- Added additive Flyway V51 provider evidence metadata submissions; scope FK to exact V49 candidate/version and merchant member, EXTERNAL provider comparison guard, append-only SQL triggers, typed categories, canonical SHA-256/contract/case strings, <=180d declared validity and duplicate digest prevention.
- Added JPA immutable `ExternalProviderEvidenceSubmission`, exact-scope Spring Data repository and separately default-OFF OWNER-only `ExternalProviderEvidenceSubmissionService`, same-transaction audit, bounded history, always UNVERIFIED_NOT_ADMISSIBLE.
- Mockito unit and PostgreSQL16 Testcontainers integration tests for duplicates, direct SQL tenant/internal/provider forgery, wrong version, immutable UPDATE/DELETE, roles, valid metadata and audit.
- Production hard OFF / no service bean / runtime DB no INSERT/UPDATE; updated max Flyway V51 and existing static source-feature safety defaults. No changes to mobile, provider network, active policy, checkout or stock.
- Local tests NOT RUN. Exact PR HEAD CI Java25 + PostgreSQL16 SUCCESS required. External artifact verification, signed attestation, real staging and provider security/device/fiscal gates NOT RUN. Epics backend #178/mobile #327 remain OPEN.
