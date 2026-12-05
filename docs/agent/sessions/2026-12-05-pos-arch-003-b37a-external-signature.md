# POS-ARCH-003 B3.7a | External provider evidence detached-signature guard (source-only)

State: PAUSED_CI | Date: 2026-12-05 UTC | Agent: ChatGPT GitHub connector
Repo: kemallaydn/fac-pos-backend | Branch: feat/pos-arch-003-b37a-external-signature-20261205
Baseline backend main: 5725427859b3ae7551777a171587b616043051b2
Partner mobile main: d39ecaa2237d8aa92550a54e3e55f35bd533886f
Backend epic #178 and mobile epic #327: OPEN | Existing open PRs at START: 0 in both repos

## Goal, safety and START verification
- Continue B3.6 byte SHA-256 comparison with an isolated, deterministic Ed25519 detached-signature **consistency and issuer-candidate scope** check over exact V51 EXTERNAL submission metadata and B3.6 digest outcome.
- Baseline backend main verify #47528588697 SUCCESS on exact 5725427859b3ae7551777a171587b616043051b2. Mobile main verify #47113678778 and source contracts #47113678766 SUCCESS on d39ecaa2237d8aa92550a54e3e55f35bd533886f.
- Prior backend PR #229 merged. Existing B3.6 has NO trusted production artifact storage, no issuer-authority registry, no ERP staging fixture and no provider API. No local checkout or uncommitted work is assumed (GitHub-connected branch work).
- No HTTP endpoint, DB migration, active policy resolver, storage implementation, price quote, stock mutation, payment/PSP/TMS/fiscal or mobile runtime change; production remains closed.
- Needed external dependencies: authenticated provider-specific artifacts/custody, independently verified issuer key and revocation authority, certificate/contract approval and real ERP staging tests.

## START
- Files planned: pure model verifier + tests, documentation and PROJECT_STATUS.md.
- Tests: local Java25/Maven/PostgreSQL NOT RUN (connector only); verify exact new PR HEAD via self-hosted GitHub Actions before any merge.
- First action: implement narrow scoped signing envelope and fail-closed candidate-key consistency test; never accept a signed fixture as ERP authorization.

## CHECKPOINT

- Created source-only Ed25519 envelope and candidate-key assessment with scope, timestamp, revocation, DB snapshot binding and B3.6 digest gate. Added unit tests, detailed non-approval gates and updated PROJECT_STATUS.md.
- All changes committed through GitHub connector; exact head will be obtained with PR. Java25/Maven/PostgreSQL NOT RUN locally; no real ERP staging/artifact custody/provider verification performed.
- Existing source, stock, payment, financial, terminal and fiscal default-OFF boundaries preserved. No runtime bean/API/DB/storage wiring or mobile change.
- Next: open PR, verify exact-head CI. If queued, leave PAUSED_CI and do not merge; only merge when all required checks SUCCESS.
