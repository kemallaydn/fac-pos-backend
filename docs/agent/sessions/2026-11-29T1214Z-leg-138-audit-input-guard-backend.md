# LEG-138 | Audit event reference input hardening | START

| Item | Live verified before editing |
| --- | --- |
| Agent | ChatGPT via GitHub connector |
| State | STARTED |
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
