# FAC POS Backend | Current project status

Updated: 2026-11-15
Current development branch: `feat/pos-int-001-legacy-response-contracts`
Package/groupId: `com.fac.pos` (unchanged)

## Merged to main
- PR #1: architecture, Maven/Spring Boot bootstrap.
- PR #4: tenant-scoped merchant, store, terminal and user/membership model.
- PR #7: identity-login published starter 1.0.0 and authenticated /api/v1/auth/me.
- PR #8: guarded first-owner, last-owner, terminal pending/revoke and Flyway V3 audit.
- Integration CI [#43721325523](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43721325523) PASS: 36 tests, PostgreSQL16 Flyway V1-V3, real bearer session checks. The full CI on main, [#43721728289](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43721728289), was queued at initial status check; confirm before declaring main green.

## Staged in current PR (POS-INT-001)
- Source-line-grounded inventory of login, PMS, TMS, offers, payment and end-of-day paths (see `contracts/legacy/OBSERVED_ENDPOINTS.md`).
- Strict provider-status interpreter for observed envelope shapes, with unit tests.
- Missing, malformed and unknown provider outcomes fail closed as `UNKNOWN`. The interpreter is not a payment system and never retries/charges.
- CI for this branch has not yet completed; DO NOT claim successful implementation until it runs.

## Verified constraints and safety
- Legacy `mobile-sales-new` repository read-only; no production URL secrets or signing keys copied.
- Shared `identity-login` code unchanged (documentation was separately corrected previously).
- Owner bootstrap disabled by default, with no public endpoint. Operator approval is not yet an implemented signed workflow.
- Terminal enrollment remains PENDING. No production activation without real device attestation and credential issuance.
- No sale, charge, refund, e-archive, settlement, production DB, or fiscal certification is implemented.

## Next
1. Verify `main` and POS-INT-001 PR CI.
2. Finish sanitized real provider fixture discovery without exposing customer/terminal secrets.
3. Implement normalized API v1 contracts and catalog lookup adapter.
4. Design authenticated operator onboarding, device attestation, idempotent sales and reconciliation before opening money-moving endpoints.

## Contract review refinement
- PMS response errorCode values other than `SUCCESSFUL` now classify as `UNKNOWN`, not `REJECTED`. Legacy app checks only equality against `SUCCESSFUL` and the meanings of other codes have not been verified from provider contracts.
- This prevents misleadingly definitive server outcomes in future adapters. Tests updated. CI rerun required before merge.

- TMS fallback `TMS_0001` is now `UNKNOWN` because the legacy client may synthesize it; it is not verified proof of a provider-declined transaction. Contract unit tests adjusted.

## POS-BE-005: catalog response normalization (2026-11-15)
- PR #9 source-grounded legacy protocol/status interpreter was successfully merged into main (merge commit `be0557dd5a27431fcf48750fe09550033f411291`; run #43722837887 PASS on PR head).
- This feature branch adds pure `catalog/model` + `catalog/adapter/LegacyPmsCatalogMapper` and five unit tests.
- Legacy synthetic not-found body can carry responseHeader.errorCode=SUCCESSFUL; mapper detects explicit null barcode + null stock card code.
- Invalid, missing or unexplained shapes => UNKNOWN. No price/tax amount unit assumed and no live product API/DB mutation exposed.
- New branch CI is NOT YET VERIFIED; implementation awaits Java 25 Maven verify before merge.
