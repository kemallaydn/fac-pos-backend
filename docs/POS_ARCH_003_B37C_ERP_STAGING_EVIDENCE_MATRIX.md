# POS-ARCH-003 B3.7c | ERP staging evidence acceptance checklist

2026-12-05 | Backend #178 / Mobile #327

`ExternalStagingFixtureReadiness` is an **inert pure Java checklist** of proposed staging evidence, not a network transport or provider acceptance workflow. It requires each of eight scenario classes: authenticated FOUND, authenticated NOT_FOUND, auth failure, TLS failure, timeout UNKNOWN, malformed UNKNOWN, cross-scope rejection and stale evidence rejection. Rows must have an exact V49 EXTERNAL merchant/store/capability/proposal/version/provider and expected contract version, validity window and bounded count. Foreign, conflicting, missing, expired, future and inconclusive/failed claims create explicit findings.

All rows are **SUBMITTED_UNVERIFIED** metadata supplied by a claimant, not independently authenticated vendor fixtures. **Even with all 8 entries and zero findings, verdict remains NOT_APPROVED_NOT_ACTIVATABLE**, with no quote, stock, source switch or payment authorization.

## Real staging admission still required

- Obtain independent vendor approval, owned HTTPS staging origin, authenticated access and credential rotation; no real credentials in GitHub.
- Use sanitized genuine success/not-found/error request/response fixtures with trusted timestamps, issuer signatures and independently verified public keys/revocation; prove exact provider/store IDs, contracts, units, money, tax and inventory semantics.
- Prove timeout and UNKNOWN/HOLD never become NOT_FOUND/zero-price, no implicit INTERNAL fallback, and no duplicate payment, reservation or stock command after uncertain response.
- Add an isolated audited runner, with bounded fixture bytes, safe secret handling, strict store/tenant limits, recorded CI/staging/device/security outcomes and independent business sign-off.
- B3.7a signature candidate and B3.7b metadata custody are insufficient by themselves. Actual immutable storage and authenticated provider evidence are not integrated.

No new HTTP, DB migration, Spring bean, credentials, network request, financial authority or mobile changes in this PR. Tests are pure source-only; exact PR-head Java25/PostgreSQL CI required before merge.

## B3.7d invalid-claim coverage guard (2026-12-05)

Scenario coverage now counts only syntactically valid, exactly V49 scoped, matching-contract, nonexpired and `SUBMITTED_UNVERIFIED` fixture claims. Foreign, failed, inconclusive, wrong contract, future/expired rows retain individual findings **and remain missing from provisional coverage**; duplicate scenario rows cannot hide absent valid evidence. This fixes the misleading checklist completeness weakness without claiming real staging authentication, provider approval or financial/source activation. No runtime connector or payment/stock change.
