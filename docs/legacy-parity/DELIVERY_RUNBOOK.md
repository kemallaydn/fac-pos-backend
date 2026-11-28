# Atomic parity delivery plan & definition of done

## Scope

Source: `mobile-sales-new@6e58d67e` (read-only). Targets: `fac-pos-mobile` and `fac-pos-backend`. [Atomic feature matrix](FEATURE_MATRIX.md) and [rule catalog](BEHAVIOR_AND_CONTRACTS.md) are **canonical**; each `LEG-###` becomes an independently scoped GitHub issue. Never mark a source-only model or placeholder API as full production parity. Preserve prior POS-* task IDs; these are an **additional migration evidence namespace**.

## Sequence (independent CI per feature)

1. **P0 inventory and design:** mark all legacy UI routes, modal/SDK/network callsites, create missing fixtures, approve the modern [cashier UX brief](../design/MODERN_CASHIER_BRIEF.md) (mobile). This PR ships **documentation only**, no financial activation.
2. **P1 checkout foundation:** fresh POS session, scoped catalog, authoritative price/stock/tax and signed quote, basket controls, cashier screen. Keep payment UI in demo/non-executing state until the contract is reviewed.
3. **P2 durable payment:** provider-specific status/reconciliation, one-time funding intent, split tender, fiscal intent, confirmed receipt, TMS; use sandbox & signed proof before any runtime enablement.
4. **P3 post-sale:** original tender/item refunds, X/Z reports, bank/device day-close, secure receipts and e-archive; separate irreversible operations from previews.
5. **P4 extended parity:** campaigns, Hopi/Promni/TomPay/FastPay, customers/KVKK, advance/withdrawal, collections, web and terminal tools. An integration with no license/contract is marked BLOCKED, never DONE.
6. **P5 acceptance:** strict staging CA/auth E2E, Android process-death instrumentation, real POS + scanner + printer, fiscal/PSP approval, accessibility and performance. Production release is separately authorized.

## Issue/PR rules

- One issue per smallest observable or independently testable behavior, ID `LEG-###`, linked to frozen legacy file and this matrix. Ownership M or B in the table.
- One small implementation PR per issue (or explicitly documented inseparable atomic group). **Do not open empty implementation PRs**: docs-only PRs establish plan, code PRs accompany real implementation.
- PR body includes `LEG-###`, exact legacy behavior reference, shipped source path, API contract and status classification, source characterization fixtures, negative/rollback/restart scenarios, CI run IDs and screenshot/device evidence as applicable.
- On green exact-head CI, review consistency with authorization and safety constraints before merge; update status and matrix state in the **same PR**. A green unit workflow is not a release sign-off.
- Review gate: no vendor SDK copied from old app, no unauthorized provider endpoints, no production secrets or card data, no auto repeat charge after UNKNOWN, no financial mutation from UI until approved.

## Status advancement

`N/B -> P` after source implementation and gate isolation. `P -> SOURCE_VERIFIED` after exact-head CI + contracts/negative tests. `SOURCE_VERIFIED -> E2E_VERIFIED` after authenticated staging/hardware proof. `E2E_VERIFIED -> ACCEPTED` after provider/fiscal/security business approval. Keep BLOCKED independently visible.

## Open release proof still required

Current legacy parity gaps include functional checkout with authoritative price and stock; licensed native device SDK; provider payment, reversal and fiscal e-archive; production approved login/merchant/terminal activation; secure staging E2E; Android emulator reboot/process-kill and physical-device acceptance.
