# POS-CAT-009 | Explicit unit-labelled exact quantity conservation

## STARTED 2026-12-01 (GitHub-connected assistant)

- Repo: `kemallaydn/fac-pos-backend`, branch `feat/pos-cat-009-unit-labelled-rational-conservation`, based on verified backend main `952ca9c99d7b0dae546d489c5cece2ad83a05ad5`. Partner mobile main verified `edfb2b14e77c087f13f49c0096ebda3285be761b`. Both repos had zero open PRs before this task.
- Issue: https://github.com/kemallaydn/fac-pos-backend/issues/174; partial parents #161 (PMS weighted unit semantics) and #159 (draft-to-quote allocation) remain OPEN.
- Root AGENTS, AI_HANDOFF, SESSION_STATE and session protocol, architecture and backend delivery playbook reviewed. Current GitHub SHA overrides historical status. No local checkout or uncommitted work inspected (GitHub connector only).
- Frozen observed legacy: `mobile-sales-new@6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/Utils.js:778-806` describes unit, unitDesc default AD, unitMultiplier, unitDivisor. Its multiplier/divisor conditional uses assignment expressions; no approved physical quantity conversions, and the bug must not be copied.
- Current backend model: `ProposedUnitRatio.ExactQuantity` is a positive canonical `BigInteger` rational, and `ProposedRationalQuantityConservation.requireConserved` ensures numerical sum but has no unit dimension.
- Goal: add a pure **PROPOSED** explicit unit-tag wrapper that rejects allocation across different tags even if numerical sum matches. Preserve arbitrary exact canonical fractions and current no-rounding conservation, avoid converting vendor units or treating legacy `AD` as approved sale unit. No runtime caller/DTO/endpoint changes.
- Expected: new class and JUnit tests under `catalog/domain`, design contract `docs/POS_CAT_009_PROPOSED_UNIT_LABELLED_CONSERVATION.md`, status and session update. Related issue #174 documents source/non-goals.
- Local Java/Maven/JUnit NOT RUN at authoring. Exact current PR HEAD `FAC POS Backend Verify` Java 25/PostgreSQL CI SUCCESS + clean SHA-locked squash required. Physical scanner/scale, provider staging, signed pricing/quote, fiscal/PSP/payment, stock, partial refunds NOT RUN or authorized; no flags, SDK, Flyway, API or DB edits.
- FIRST ACTION: commit this START before implementation.

## NEXT
1. Implement explicit UnitTag + UnitQuantity, positive and negative tests, no implicit unit conversion.
2. Update docs/status and agent checkpoint; create issue-linked PR.
3. Verify exact PR head CI, inspect failures, squash only if green. Keep #161/#159 and hardware/provider gates OPEN.

## CHECKPOINT 2026-12-01 | IN_PROGRESS BEFORE CI

- Source class `src/main/java/com/fac/pos/catalog/domain/ProposedUnitTaggedConservation.java`: explicit tag, no conversion, exact fraction conservation.
- JUnit `src/test/java/com/fac/pos/catalog/domain/ProposedUnitTaggedConservationTest.java`: same-unit fractional sums; negative mix/invalid/oversized/null and list-order tests. No local Maven/JUnit run. No changes to endpoints, DTOs, DB or payments.
- Docs `docs/POS_CAT_009_PROPOSED_UNIT_TAGGED_CONSERVATION.md`; PROJECT_STATUS.md and IMPLEMENTATION_PLAN.md updated. All changes connector-authored; exact PR HEAD Java25/PostgreSQL verification required.
- NEXT: push code, open PR linked to #174, inspect precise HEAD CI. Keep #161 and #159 OPEN.
