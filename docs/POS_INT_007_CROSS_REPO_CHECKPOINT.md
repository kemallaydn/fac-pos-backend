# POS-INT-007 | Cross-repository verification and release blockers

Snapshot: 2026-11-28 (GitHub API). This record is a shared coordination snapshot, NOT a release certificate. Source of truth for execution is exact-head GitHub Actions plus backend/mobile PROJECT_STATUS.md, IMPLEMENTATION_PLAN.md and the linked PRs. When a CI result changes, edit this record in BOTH repositories in the same coordination cycle.

## Verified backend baseline
- Repo: [fac-pos-backend](https://github.com/kemallaydn/fac-pos-backend).
- PR [#88](https://github.com/kemallaydn/fac-pos-backend/pull/88) merged. Exact-main workflow [45787548525](https://github.com/kemallaydn/fac-pos-backend/actions/runs/45787548525) succeeded on code baseline `02bdde23ac9588db4f9744fb5c833de6282e535b`: 453 Java 25/PostgreSQL Testcontainers tests with zero errors/failures/skips (including the 108-test pre-Docker unit stage; do NOT add the counts).
- Documentation-only PR [#89](https://github.com/kemallaydn/fac-pos-backend/pull/89) merged; latest observed backend main `a11e07fcf9d52a32c3f845b8e82086573b1c424b`. The successful verification belongs to the stated code baseline; do not imply that later documentation commits have been separately tested.
- Backend has 0 OPEN PRs at snapshot. Internal independent-session HOLD review coordinator is dormant. No public financial decision endpoint, authenticated independent reauthentication policy, provider evidence, production grants, financial release, case closure or device release is approved by this checkpoint.

## Mobile PR queue and strict dependencies
| PR | Head at snapshot | Required gate / disposition |
| --- | --- | --- |
| [#63 HTTPS recovery](https://github.com/kemallaydn/fac-pos-mobile/pull/63) | `397503bed2ffa58cf99b0f7d1136c774d91828f6` | Base main; source contracts SUCCESS [46017629606](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46017629606); exact-head JavaScript/TLS workflow [46017629725](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46017629725) QUEUED. Must PASS before merge. |
| [#64 day-close review](https://github.com/kemallaydn/fac-pos-mobile/pull/64) | `82fc0af48dc8c6eaa52d98893a645b5723738235` | Stacked on #63; exact-head JS [46018678796](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46018678796) and source [46018678775](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46018678775) QUEUED. Read-only review is not settlement/closure. |
| [#65 native SQLite recovery](https://github.com/kemallaydn/fac-pos-mobile/pull/65) | `5add6d028606d4c1fb34e4056b7bd6a9f3cb7882` | Stacked on #64; source SUCCESS [46018705391](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46018705391), JS [46018705403](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46018705403) QUEUED and Android [46018705422](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46018705422) attempt 2 COMPLETED SUCCESS: native compile, lint, debug APK build, package/signature/ABI script and APK/report artifact upload steps successful in job 140952915949. First attempt failed without available diagnostic job logs: do not label it a code compilation error. Actual opt-in emulator process-death instrumentation NOT RUN; Android build success is NOT instrumented process-death evidence. |
| [#66 release guard](https://github.com/kemallaydn/fac-pos-mobile/pull/66) | `8ca82c277035ac21670f779ab2ea5efeb16bc227` | Independent base main; source [46019024405](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46019024405), JS [46019024194](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46019024194), Android [46019024345](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46019024345) QUEUED. No release APK may be claimed. |

All statuses are snapshots, not continuous monitoring. Re-fetch live checks before merging; use expected head SHA and check the base changed after each merge. The order of stacked integration is #63 then #64 then #65, retargeting the next PR to main only after its parent is merged. #66 is independent but must be revalidated against the new main when applicable. Do not merge any PR with a queued, failed, missing or unverified required check.

## Infrastructure and release blockers
1. Self-hosted macOS ARM64 `fac-pos-mobile` runner queue, Node 24 runtime availability, disk and network/DNS/HTTPS access to Maven Central (`repo.maven.apache.org`). Check runner host/Actions job logs and the relevant exact-head workflow. A prior `UnknownHostException` is infrastructure evidence, not a native compilation PASS or conclusive source failure.
2. Verify the trusted local SAMPLE HTTPS integration with TLS verification, not only source-contract PASS. Separate staging E2E requires provisioned credentials, scoped merchant/store/terminal and real HTTPS deployment. Never use production credentials in PR jobs.
3. Run opt-in Android instrumentation on an isolated emulator (real process-kill and durable journal restoration), then user-led physical POS hardware acceptance. Device, printer, fiscal and banking provider SDK/certification and approved API/amount/tax contracts remain unverified.
4. Keep production financial mutations/HOLD submission default-OFF, do not generate a production release or enable banking, fiscal, settlement, stock movement, case closure or refund dispatch based on source tests.
5. The two repo documents are tracking artifacts. A documentation merge is not itself evidence of successful native, staging, emulator, financial or hardware execution.

## Next integration actions
- Unblock the self-hosted runner and obtain successful exact-head JS/TLS/source/native checks.
- Merge #63 -> #64 -> #65 only once each required gate is green, and independently merge #66 only once its gates and updated main compatibility are green.
- After each merge, record exact main SHA, date, workflow run/job IDs, artifact availability and unresolved external gates in BOTH repos.
- Keep implementation-plan task state divided into code merged, CI verified, staging verified, hardware verified, external approval, and production release. Never convert the historical backlog to completed merely because its source is on main.
