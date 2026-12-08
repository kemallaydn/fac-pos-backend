# POS-ARCH-003 B1.32 | Candidate evidence version sequence guard
State: PAUSED_CI
As-of: 2026-12-08 UTC
Repo: kemallaydn/fac-pos-backend
Branch: feat/pos-arch-003-b132-candidate-version-guard-20261208
Stack base: B1.31 PR #256 exact head 7f0adfd9a5ecb9cd53cf56f1541ceb6dfb92b483
Base GitHub main: 24a419602c216162e05a5e695a9fe5f37487cf90
Refs: backend #178, mobile #327, issuer/unit #207

## Why this is necessary
V54 ensures unique version per exact merchant/store/product/proposed-unit but permits direct migration-owner SQL to skip candidate revisions or start from an arbitrary number. Pure B1.30 replay rejects gaps. B1.32 aligns this unverified database evidence with an insertion-only consecutive revision contract.

## Scope
V55 insert guard serializes on the existing merchant-scoped product FK row and accepts only candidate_version=max+1, starting at 1, with an immutable evidence status. Preserve V54's no runtime INSERT rights and append-only triggers. Explicitly not a stock balance, reservation, authority, or checkout.

## Gate
Stacked PR targets B1.31 branch until #256 merges, then rebase against new main as required. Exact-head Java25/PostgreSQL16 Testcontainers full CI SUCCESS required for merge. Local Java, Android and staging NOT RUN.

## Implemented
- V55 SQL trigger with exact product row serialization and per-scope version guard.
- PostgreSQL integration and production migration source tests.
- B1.32 design limits and PROJECT_STATUS updated.
- No runtime API/writer, production role grant or sale inventory acceptance.

## Handoff
1. Require parent #256 exact-head CI success and merge.
2. Run exact stacked branch CI, address failures; after #256 merge change base to main/reconcile commits and rerun exact-head CI if needed.
3. Retain backend #178, mobile #327, issuer/unit #207 OPEN and real inventory OFF.
