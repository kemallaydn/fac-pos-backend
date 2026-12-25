# POS-INT-001 (#2): Contract evidence index and acceptance gaps

## Session

- Verified backend main baseline: `26bec888163cdedc608522b1bea126a111bfdf8b`.
- Candidate branch: `docs/pos-int-001-contract-evidence-index-20261225`.
- Issue: [#2](https://github.com/kemallaydn/fac-pos-backend/issues/2).
- Scope: documentation-only index of existing repository evidence; identify missing acceptance evidence. No new request examples, provider calls, credentials, external logs, legacy code edits, or production behavior.

## Evidence vocabulary

- **OBSERVED:** identified in frozen legacy source or documented source signature; not a verified live provider contract.
- **MOCK:** synthetic test or UI fixture, never proof of real provider behavior.
- **PROPOSED:** new application contract or planned design; not release or business authority.
- **OPEN:** evidence is missing, ambiguous, external, or has not been independently accepted. Preserve this state; do not substitute a fabricated sample.

The [legacy behavior catalog](../../legacy-parity/BEHAVIOR_AND_CONTRACTS.md) already pins its source observation to [the frozen legacy tree](https://github.com/kemallaydn/mobile-sales-new/tree/6e58d67e28e2383cfb5152a43b7ae5d874d92718). Its names are provenance pointers, not recommended callable workflows. This candidate verifies those repository documents exist; it does not independently inspect or rerun the external legacy service.

## Contract coverage and missing evidence

| Family named by issue #2 | Existing evidence pointer | Evidence status | Missing acceptance evidence |
| --- | --- | --- | --- |
| Identity / store selection | [Identity and catalog brief](../issues/identity-catalog.md), legacy catalog | OBSERVED / OPEN | Independently accepted identity/store provider contract, sanitized approved fixtures and actual supported staging/device evidence |
| Catalog lookup and search | [Catalog mapping](../../CATALOG_LEGACY_MAPPING.md), [identity and catalog brief](../issues/identity-catalog.md) | OBSERVED source; existing local synthetic characterization | Verified provider behavior, approved examples, evidence of current product availability and source authority |
| Sales and transaction lifecycle | [Payment and sale brief](../issues/payment-sale.md), legacy catalog | OBSERVED / OPEN | Approved lifecycle, provider contract, independent business/device/staging evidence |
| Offers and campaigns | [Pricing and offers brief](../issues/pricing-offers.md), legacy catalog | OBSERVED / OPEN | Authoritative campaign applicability and policy, verified provider examples |
| Payments and uncertain outcomes | [Payment and sale brief](../issues/payment-sale.md), legacy catalog | OBSERVED / OPEN | Independently verified provider and fiscal/business acceptance |
| Reports | [Fiscal and reporting brief](../issues/fiscal-reporting.md), [day report](../../DAY_SALES_REPORT_API_V1.md), [refund-aware report](../../DAY_SALES_REFUND_REPORT_API_V1.md) | OBSERVED legacy source; PROPOSED disabled new reports | Verified provider/fiscal meaning, approved report labels/period and actual staging/client acceptance |
| Customer and fiscal document interfaces | [Customer/refund brief](../issues/customer-refund.md), [fiscal/reporting brief](../issues/fiscal-reporting.md) | OBSERVED / OPEN | Approved privacy/identity and tax/fiscal provider scope; no real personal records |
| Loyalty and collections | [Loyalty and collections brief](../issues/loyalty-collections.md) | OBSERVED / OPEN | Approved integration/provider, device and business verification |

Each family should link existing evidence rather than duplicate operational interface details. The current [API contracts](../../../API_CONTRACTS.md) and [business rules](../../../BUSINESS_RULES.md) describe project contracts/rules; the [status history](../../../PROJECT_STATUS.md) tracks verification scope. Their presence does not prove a live legacy contract. Keep [execution queue](../EXECUTION_QUEUE.md) and [cross-repo dependencies](../CROSS_REPO_DEPENDENCIES.md) as the source for choosing independently ready work.

## Acceptance disposition

- Existing evidence location and status per family: documented above.
- Exact complete source line coverage and approved redacted positive/negative fixtures for all requested interfaces: OPEN.
- Independently confirmed contract and approved actual error semantics, numeric scale, timezone and fiscal meaning: OPEN.
- Test execution/CI for this documentation-only candidate: NOT RUN. No code, runtime, external provider, security, financial action, staging or device changes.
- Full issue closure: not warranted. Do not create synthetic samples masquerading as observed responses, activate a provider, or infer a contract from a UI. Next: request the applicable approved sanitized evidence for one family when an authorized operator can provide it, independently review its provenance and use existing contract briefs.
