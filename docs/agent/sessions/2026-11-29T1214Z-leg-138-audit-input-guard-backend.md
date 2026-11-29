# LEG-138 | Audit event reference input hardening | START

| Item | Live verified before editing |
| --- | --- |
| Agent | ChatGPT via GitHub connector |
| State | IN_PROGRESS |
| Started UTC | 2026-11-29T12:15:23.462Z |
| Repo / branch | kemallaydn/fac-pos-backend / security/leg-138-audit-reference-input-guard |
| Backend main | 12497075e0dc86341c944021bdd1f64444a725fb, GitHub compare to main IDENTICAL |
| Mobile main | be3772e18bfff5b2b316f8c0e92bc48fef0dd6ee (last verified), independent mobile PR #213 open with source CI running |
| Open PRs at baseline | Backend 0, mobile #213 |
| Issue | https://github.com/kemallaydn/fac-pos-backend/issues/143 (LEG-138), remains OPEN for wider security review |
| Legacy | read-only mobile-sales-new @ 6e58d67e28e2383cfb5152a43b7ae5d874d92718, src/network/Logging.js |
| Evidence inspected | PosAuditService, PosAuditEvent, OwnerAuditHistoryService, OwnerAuditHistoryResponse, OwnerBootstrapService, OperatorProvisioningService and approved tracking reference docs |
| Entry route | AGENTS.md -> AI_HANDOFF.md -> SESSION_STATE.md -> session protocol -> current GitHub code/issue/PR/CI |

## Characterization, security boundary and plan

Legacy Logging.js may send raw cart/customer/discount objects to addLog and include credentials in a configured API header. Do **not** copy that logging behavior or any production data. Modern backend already persists structured UUID-based audit rows, with a 128-char approvalReference; owner audit history SELECT and DTO deliberately **exclude** raw approvalReference/provider metadata. Preserve transaction/tenant and exact audit event shape.

This change enforces a narrow **fail-closed syntactic admission** for internal PosAuditService.record(action, approvalReference): allow only constant-style uppercase action identifiers and compact single-line tracking references, rejecting control chars, email/whitespace/raw JSON/query strings, unsafe prefixes and oversized values **without echoing rejected text**. Preserve existing valid refs such as APPROVAL-REF-001. No hashing/retention claim, no full PII detection/certification; this cannot prove a syntactically valid field contains no secret. No server endpoint, DB migration, producer/consumer field change, new logger or payment operation.

Add unit tests that capture real PosAuditEvent storage, assert rejection with no events.save for malformed inputs, and confirm read-only OwnerAuditHistoryResponse contains no reference/secret fields. Required exact-head Java25/Maven/PostgreSQL self-hosted CI green before merge; no local Maven run via GitHub content connector. Legacy issue #143 remains OPEN pending security review, provider evidence and full logging coverage.

## NEXT

1. Add precise PosAuditService field guard and tests without altering legitimate legacy/approved tracking reference.
2. Commit source/QA docs, update PROJECT_STATUS/IMPLEMENTATION_PLAN, agent checkpoint, open refs #143 PR.
3. Inspect exact-head backend Java CI/test run results and mergeability; fix failures, squash only green, record final main SHA and keep the LEG issue open.

## CHECKPOINT | 2026-11-29T12:17:19.850Z | IN_PROGRESS, implementation/tests committed before PR

- `PosAuditService.record` now guards internal event codes `[A-Z][A-Z0-9_]{0,47}` and non-null short single-line approval references for only OWNER_BOOTSTRAPPED / OPERATOR_PROVISIONED. Common Bearer/Basic/JWT-like/raw email/JSON/URL/control/card-length numeric strings rejected with fixed generic error, no `repository.save`. Existing null refs allowed for other audit events, existing `APPROVAL-REF-001` unchanged.
- Added `src/test/java/com/fac/pos/audit/service/PosAuditServiceTest.java` with valid record capture, null-ref compatibility, illegal action/reference rejection, no rejected payload echoed in errors and owner audit response field whitelist protection. Corrected test empty-string substring trap in separate commit before PR.
- Added `docs/LEG_138_AUDIT_INPUT_SAFETY.md` characterizing pinned legacy Logging.js raw addLog/Authorization risk, existing modern UUID-based immutable audit and guarded OWNER read model. Canonical backend matrix LEG-138 now `P` (partial source), append-only PROJECT_STATUS and IMPLEMENTATION_PLAN. Latest code/docs commit `8052d48df568bb2004dd0821bf9bc283ab36228b`.
- No migration, API, financial/provider flow, logging-to-third-party sink, authorization, Spring bean flag, customer input or shared identity-login modification. Approval references that do not match the new strict ticket syntax now fail closed, requiring reviewed internal operators to use an approved non-PII identifier; this is an intentional behavior restriction and requires independent security/ops review before enabling provisioning.
- Local Maven/Java/PostgreSQL tests **NOT RUN** (GitHub source API). Required exact PR HEAD Java25 Maven / Testcontainers and backend source CI must complete SUCCESS before squash; do not reuse stale green. Full logback/HTTP/access/masking, retention, provider logs and payment certification NOT RUN.
- NEXT (1) open issue-linked backend PR and inspect diff, (2) resolve any compile/test CI errors and validate all exact-head run conclusions, (3) merge only completed green and post actual main SHA; keep #143 OPEN for wider security review.
