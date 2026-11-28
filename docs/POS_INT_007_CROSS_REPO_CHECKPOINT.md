# POS-INT-007 | Cross-repository verification and release blockers

Snapshot: **2026-11-28 (Europe/Istanbul)**, GitHub API. This replaces the older queued PR table. The referenced commit SHAs are **pre-documentation-sync verified code baselines**. The documentation synchronization itself is not certification or proof of additional execution. Keep the same checkpoint text in both repositories.

## Verified repository baselines

| Repository | Observed `main` before docs update | Exact-main CI | Open PRs before docs update |
| --- | --- | --- | --- |
| [fac-pos-mobile](https://github.com/kemallaydn/fac-pos-mobile) | `06f75bf8402000f73fe3b1eb104466a08926967f` | [Source contracts 46152065517](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46152065517) **SUCCESS**; [JS/TypeScript/ESLint/Jest/SAMPLE HTTPS 46152065497](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46152065497) **SUCCESS** | **0** |
| [fac-pos-backend](https://github.com/kemallaydn/fac-pos-backend) | `1ccf4cca19dfab5dc43220e330cab721bf971129` | [FAC POS Backend Verify 46138347504](https://github.com/kemallaydn/fac-pos-backend/actions/runs/46138347504) **SUCCESS** | **0** |

A prior backend code baseline `02bdde23ac9588db4f9744fb5c833de6282e535b` passed [run 45787548525](https://github.com/kemallaydn/fac-pos-backend/actions/runs/45787548525), including 453 Java 25/PostgreSQL Testcontainers tests (which already include the 108-test unit stage). Do not transfer that exact test count to another commit without its own job evidence.

## Resolved mobile integration PRs

| Change | GitHub disposition | Verified gate/limitation |
| --- | --- | --- |
| [#63 POS-INT-005 HTTPS recovery](https://github.com/kemallaydn/fac-pos-mobile/pull/63) | **MERGED** `06f75bf8402000f73fe3b1eb104466a08926967f` | [Exact-head JS/HTTPS 46151888661](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46151888661) and [source 46151888707](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46151888707) SUCCESS; **10/10 trusted SAMPLE TLS** and **1/1 untrusted peer rejected**, 188/188 Jest. Ephemeral exact-leaf trust is **not** real staging CA verification. |
| [#66 Android release guard](https://github.com/kemallaydn/fac-pos-mobile/pull/66) | **MERGED** `8fc47f2726f4e544519afc9c0ee3a87ce63bbcec` | Release variant disabled, production signing and device/provider approvals remain separate. |
| [#69 POS-MOB-054 read-only day close](https://github.com/kemallaydn/fac-pos-mobile/pull/69) | **MERGED** `44804ba402246a1e6edc844b4c7da6c70f67c871` | [JS 46146478150](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46146478150) and [source 46146478132](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46146478132) SUCCESS. No fiscal close/settlement. |
| [#70 POS-MOB-053 native SQLite instrumentation](https://github.com/kemallaydn/fac-pos-mobile/pull/70) | **MERGED** `216b163f82a8d8d39b156232759eebbef175ec94` | [Exact-head Android build/lint/APK 46146524167](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46146524167) SUCCESS, and [post-merge main Android 46148431897](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46148431897) SUCCESS. **Manual emulator instrumentation NOT RUN.** |
| [#64](https://github.com/kemallaydn/fac-pos-mobile/pull/64), [#65](https://github.com/kemallaydn/fac-pos-mobile/pull/65) | **CLOSED UNMERGED** | Their feature/test files were delivered by #69 and #70; do not merge old stacked ancestors. |

[Issue #68 (Mac local HTTPS TLS)](https://github.com/kemallaydn/fac-pos-mobile/issues/68) is **closed**. The CI gate now requires a strict real local HTTPS handshake with an ephemeral **exact public leaf certificate** pinned only within its trusted test process, and a separate untrusted process that rejects the same peer. TLS verification is not disabled. This demonstrates the SAMPLE transport/contract, **not** live CA chain trust.

## Unfinished acceptance and production blockers

1. Obtain a real staging deployment and provisioned, scoped sessions. Run backend/mobile authenticated HTTPS E2E with actual staging CA validation; no PR SAMPLE token or fake service is staging evidence.
2. Run [manual Android emulator SQLite recovery/process-death instrumentation](https://github.com/kemallaydn/fac-pos-mobile/blob/main/docs/POS_MOB_053_ANDROID_RECOVERY_TESTS.md), then user-led physical-device scanner/printer/terminal testing. A compiled debug APK is not emulator or hardware acceptance.
3. Approve and independently test real provider/bank/PSP SDK binding, amounts, tax/fiscal/receipts, confirmed financial evidence and terminal authorization before any production financial actions.
4. Keep default-off HOLD submission and Android release variants disabled; no financial/case release, automatic uncertain POST retry, payment/fiscal activation or signed production release is approved by this checkpoint.
5. Treat prior PR/CI queues and authoring-time `PENDING` notes as historical. Re-fetch exact-head required CI for any future source change; a documentation-only merge does not revalidate physical/native/staging behavior.

## Next actions

- Complete staging, opt-in emulator, and hardware acceptance independently; record actual run IDs, artifact provenance and outcomes rather than inferring success.
- Keep backend and mobile checkpoint documents matched; update the main SHA references only after separately verifying each new code baseline.
