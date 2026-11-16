# FAC POS backend | PR #19–28 merge-readiness review

**Review date:** 2026-11-16
**Repository:** `kemallaydn/fac-pos-backend`
**Status:** PRE-MERGE REVIEW / ALL TEN PRs DRAFT / NO PRODUCTION RELEASE

This is an integration/readiness handoff, **not** a decision to enable
payments, rotate live keys, merge automatically, or close the V1 fence.
Always refresh the live GitHub PR graph and exact-head CI before changing
a branch: snapshots and CI badges can become stale.

## Exact stacked order

| Order | PR | Feature | Parent branch |
| --- | --- | --- | --- |
| 1 | #19 | POS-BE-006: scoped sale idempotency reservation | `main` |
| 2 | #20 | POS-BE-007: reconciliation case and pending outbox foundation | #19 |
| 3 | #21 | POS-BE-007B: read-only case inventory + provider probe ports | #20 |
| 4 | #22 | POS-BE-007C: verified provider-origin HMAC reference binding | #21 |
| 5 | #23 | POS-BE-007D: AES-GCM V1 encrypted reference vault | #22 |
| 6 | #24 | POS-BE-007E: append-only V2 rewrap, Flyway V12 | #23 |
| 7 | #25 | POS-BE-007F: explicit V2 new-write mode and OWNER inventory | #24 |
| 8 | #26 | POS-BE-007G: one-way DB V1 INSERT fence and startup preflight | #25 |
| 9 | #27 | POS-BE-007H: default-DENY global V2 decryptability audit | #26 |
| 10 | #28 | POS-BE-007I: HMAC-pseudonymous immutable scan audit, Flyway V14 | #27 |

At review time, all ten PRs were open, Draft and GitHub reported mergeable.
The stacked head was **174 commits ahead of main and 0 behind**, changing
**76 files** cumulatively. GitHub 'mergeable' indicates Git conflict
compatibility, NOT that migrations, financial semantics or production are
approved.

## Latest verified CI evidence

- Parent PR #27, exact code SHA `934e1dc683c0b0593acaae87e4ed6d0f1bed9281`:
  [CI #43851058084, attempt 2](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43851058084),
  **229 tests / 0 failures / 0 errors / 0 skipped**, Java 25,
  PostgreSQL 16 Flyway V1–V13 PASS.
- PR #28 V14 code SHA `b473215e0b99f354a1bc0f1fa11d890592977069`:
  [CI #43855462265](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43855462265),
  **239 tests / 0 failures / 0 errors / 0 skipped**, Java 25,
  PostgreSQL 16 Flyway V1–V14 PASS.
- Later documentation HEAD `4842b8561c1227a33e8f8e0fad308410318db7bc`
  had [CI #43857070021](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43857070021)
  still running at the start of this review. Refresh the result.
- `FinancialSafetyDefaultsTest` adds a regression gate on the actual
  `application.yml`: financial, provider, V2 audit, PMS, terminal activation
  and device-trust defaults must remain OFF, V2 writes default to V1.
  This new test needs its own HEAD CI PASS.

**Do not equate a child branch's green CI to individual production approval
of every ancestor PR.** Prior code tests passed on stacked parent versions;
refresh each parent head before attempting to merge it.

## Code-merge conditions (NOT production activation)

1. Full security review of changes versus `main`, including idempotency
   table uniqueness, merchant/store/terminal authorization, old client
   replay, and outbox/reconciliation behavior. No automatic money retry.
2. Test all enabled code paths against one clean PostgreSQL16 Flyway
   V1–V14 database, Hibernate `ddl-auto=validate`, and migrations on
   restored non-production data where applicable.
3. Validate V10–V14 FKs, unique/partial unique indexes, immutable triggers,
   the one-way V1 fence's row-locking behavior, and rollback when audit
   persistence fails. Avoid making V13's policy change in a migration;
   V13 must leave `v1_writes_allowed=true`.
4. Review the independent default-DENY provider evidence verifier and global
   auditor ports. The read-only status probes still return UNKNOWN without
   provider contracts; 'has reference' is not 'payment captured'.
5. Confirm actual `application.yml` defaults remain disabled. Avoid
   changing Identity Login/shared-library code or legacy
   `mobile-sales-new` files as part of these PRs.
6. Verify each PR's **exact** head SHA CI. Require branch protection, at
   least one human financial/security review and a clean secret scan.
7. A stacked-PR merge must be performed **bottom-up**, #19 through #28.
   Preserve parent branches while children still target them. When
   retargeting/rebasing a child onto `main`, check its diff and rerun
   full CI; squash-merge + branch deletion can change PR bases or history.
   Reconcile migrations and approval gates after each step.
8. Check `main` CI after EACH merge. A merge approval is separate from
   production feature enablement. Do not merge solely because GitHub says
   `mergeable=true`.

## Production-release blockers (OPEN)

**Identity/authorization**
- `identity.login.web.enabled=false` and
  `identity.login.security.filter-enabled=false` currently remain
  in `application.yml`. The real authenticated actor path and global
  security officer privilege must be reviewed before any financial or
  global audit route is exposed. Merchant OWNER does NOT imply global
  security audit authority.
- Provider-signed transaction reference verifier, root key management,
  real trusted terminal key/enrollment and revocation authority are OPEN.

**Financial safety**
- No bank/acquirer or TMS signed reference/READ-ONLY status API contract,
  no settlement/capture verification, money/currency precision policy,
  fiscal certification, or actual payment/refund/retry approval.
- No safe automatic reconciliation decision or outbox worker is enabled.
  UNKNOWN status stays UNKNOWN, never duplicate-charge.
- No verified `fac-pos-mobile` / legacy-client end-to-end staging receipt
  correlation and offline replay acceptance test.

**Secrets, data, operations**
- DB roles need separate migrator owner and non-owner application role
  with minimum grants; triggers do NOT protect against a privileged DBA.
- AES V1/V2 and audit-HMAC secrets need KMS/HSM-backed generation,
  versioning, backup, recovery rehearsal, signing and rotation.
- External immutable audit replication, access evidence retention and
  alerting for STARTED-without-terminal outcomes are OPEN.
- No complete multi-region, fleet-wide V2 migration coverage/snapshot,
  dual-control approval or global V1-key retirement permission.
  **Never delete or revoke V1 keys based only on a successful page scan.**

## What is deliberately left OFF

In `application.yml`, the following are default OFF: sale reservation,
reconciliation, read-only provider status probes, provider reference
binding/vault, V1 safety preflight, global V2 audit, provider rotation,
provider reference resolution, owner readiness, PMS, terminal activation and
device trust. The vault's write-version remains V1 by default. V13's
database policy is initially OPEN and is NEVER closed by this PR series.

## Next isolated work

1. Finish exact-head CI for this safety regression test and this review.
2. Review live PR #19–28 diffs bottom-up, record approved reviewers and
   security exceptions per PR; do NOT silently enable features or merge.
3. Prototype an independently authenticated server-side security officer
   authority, without exposing a global audit HTTP endpoint by default.
4. Introduce properly separated production DB roles and immutable audit
   off-DB replication in a deployment-specific, reviewed ops plan.
5. Obtain official signed provider evidence and readonly status contracts
   before implementing real adapters.

**NO live transaction, no global key deletion, no V1 fence closure, no PR
merge in this review.**
