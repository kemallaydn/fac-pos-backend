# POS-ARCH-003 B3.2 | Read-only source policy candidate diagnostics

Date: 2026-12-05 | State: STARTED
Repo: kemallaydn/fac-pos-backend
Branch: feat/pos-arch-003-b32-policy-readiness-diagnostics-20261205
Baseline backend main: 2a9774b3f220a1245af24639a0fceb8fb3c3294f
Companion mobile main: d39ecaa2237d8aa92550a54e3e55f35bd533886f
Epic backend #178 and mobile #327 remain OPEN.

## Live facts at start
PR #224 squash-merged to main; backend main CI run #47523038585 completed SUCCESS. Backend and mobile have no open PR at baseline. V49 proposals are immutable and **PROPOSED_UNVERIFIED**, have no active policy resolver and production proposal service is OFF. Review backend ADR and companion mobile source-cashier ADR; never infer product/price/stock from this history.

## B3.2 narrow outcome
- Separate default-OFF owner-only read-only diagnostics for one exact merchant/store/capability proposal, using an exact-store scoped snapshot.
- Report overlapping proposed effective windows, adjacent non-overlap, newest candidate versions, future/expired window and unverified provider/readiness without scheduling or approving activation.
- Bounded 250-row snapshot; incomplete pages must *fail closed*, never pronounce absence of conflicts. Verify every repository row scope and status before deriving findings.
- Unit and PostgreSQL16 integration regression, config production hard-OFF and production service-bean absence checks; no new migration because V49 remains unchanged.
- No HTTP route, provider SDK, active source switch, financial quote, inventory balance, reservation, PSP/TMS/fiscal or staging authorization. No device validation.
- Local Java25/PostgreSQL tests NOT RUN. Require exact-head CI SUCCESS before merge; add PR/issue checkpoint at end.
