# LEG-140 | PMS read-only single-source admission | START

| Field | Verified fact |
| --- | --- |
| Agent / tool | ChatGPT via connected GitHub source connector |
| State | STARTED |
| UTC | 2026-11-29T12:57:53.949Z |
| Repo / branch | kemallaydn/fac-pos-backend / feat/leg-140-pms-source-admission |
| Backend main | bd32444b4d0d7fa699ac8655b135a68cc734156d (verified GitHub, branch starts there) |
| Mobile main | 8f5d24e09bfa38d1912b573cba251333f772f3a1 (verified GitHub) |
| Open PRs | 0 backend / 0 mobile (before branch) |
| Issue | https://github.com/kemallaydn/fac-pos-backend/issues/144 LEG-140; stays OPEN |
| Pinned legacy | read-only kemallaydn/mobile-sales-new@6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/ServiceBusApi.js |
| Reference | AGENTS.md -> AI_HANDOFF.md -> SESSION_STATE.md -> docs/agent/SESSION_PROTOCOL.md -> backend main and legacy code |
| Previous | Mobile #216 merged, backend #169 merged |

## OBSERVED legacy and live code

- Frozen `ServiceBusApi.js` dynamically POSTs `apikey`, inserts store/pos request headers, logs full request and response, toggles online state, and has no explicit source-level bounded request deadline, per-service rate cap, interrupt/cancellation or safely classified ambiguous financial result. The raw Basic credential and URL are sensitive and MUST NOT be copied.
- New internal `LegacyHttpPmsCatalogPort` uses fixed vetted HTTPS /getItem with protected auth, catches IOException/InterruptedException => `UNKNOWN` and no retry. `JdkPmsJsonTransport` sets 2s connect + 5s HttpRequest timeout and a 256KiB response-size cap. Existing PMS connector is default OFF and no real provider contract has been approved.
- No source-level cap currently prevents a burst of overlapping *read-only PMS getItem* calls from one backend process. This is the safe partial target: do not generalize a bound PMS result to financial ServiceBus/TMS/PSP operations.

## Planned bounded behavior

- Add a thread-safe **per configured PMS connector instance** local gate for up to 4 concurrent reads and 32 call starts per monotonic 1s window. No wait queue, sleep or retries; immediately report UNKNOWN on budget exhaustion or pre-existing interruption. Always release concurrency permit on success/error/interrupt. Do not consume a rate slot for denied concurrency; never echo source URL, token, barcode or input in error.
- Apply only inside `LegacyHttpPmsCatalogPort.lookup` after request validation and before existing `PmsJsonTransport.post`. Keep HTTPS origin/serialization, authorization, catalog semantics and response mapping untouched.
- Pure deterministic clock/concurrency tests plus integration tests for source cap, fail-closed interrupted call and permit release. No new HTTP route, database/Flyway, auth, pricing/stock authority, payment, refund, cancellation of money or actual provider call.
- Document exactly: local per-process source cap is NOT distributed rate limiting, cannot stop a slow response body by itself, and cannot establish full LEG-140 timeout/abort provider policy. Provider-specific verified contracts/staging/security review required for acceptance. Matrix P (partial) only. No leak of old logs or secrets.
- Local Java/PostgreSQL tests NOT RUN via connected source API; exact current PR HEAD required FAC POS Backend Verify Java 25 + PostgreSQL16/Testcontainers completed SUCCESS before any squash merge.

## NEXT
1. Implement self-contained per-instance gate + port wiring.
2. Add pure and adapter tests; update status/matrix/docs; open Refs #144 PR.
3. Verify exact-head CI and mergeability, repair on red, squash only if green; persist end/paused evidence.

## CHECKPOINT | 2026-11-29T12:59:23.661Z | IN_PROGRESS, before PR

- Implemented `src/main/java/com/fac/pos/integration/pms/adapter/PmsReadOnlyRequestGate.java` as a local per-source 4 concurrent / 32 starts per monotonic second gate. Reject immediately on saturation/preexisting thread interrupt and preserve interruption. `Permit` idempotently releases concurrency once.
- Wired only `src/main/java/com/fac/pos/integration/pms/adapter/LegacyHttpPmsCatalogPort.java` for read-only getItem transport. No changes to fixed HTTPS host, auth, response mapper, server authorization or financial modules. IOException/InterruptedException remain UNKNOWN, no retry.
- Added pure `PmsReadOnlyRequestGateTest.java` and appended `LegacyHttpPmsCatalogPortTest.java`: clock/rate/concurrency limits, no extra transport calls on saturation, timeout slot cleanup, already-interrupted no-call, deterministic blocked concurrent source.
- Added `docs/LEG_140_PMS_SOURCE_ADMISSION.md`; appended PMS_CATALOG_CONNECTOR, PROJECT_STATUS and IMPLEMENTATION_PLAN; backend LEG-140 matrix N→P for this one source only. Latest pre-PR commit `84a69f2caa1b8c621e3f0a85d088b37b97bb2333`.
- Local Java/Maven/PostgreSQL 16/Testcontainers NOT RUN via connected GitHub source API. After PR creation require exact HEAD FAC POS Backend Verify completed SUCCESS, review diff and conflict-free PR before merging.
- Real provider-staging, physical device, production/WAF/distributed source cap, stream-body timeout/force cancellation, financial ServiceBus/PSP/TMS/fiscal approval NOT RUN; issue #144 OPEN.
- NEXT: open Refs #144 PR and inspect CI; if failed repair same branch, verify new SHA.
