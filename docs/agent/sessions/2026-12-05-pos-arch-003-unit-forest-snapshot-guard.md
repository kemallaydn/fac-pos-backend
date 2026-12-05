# POS-ARCH-003 | Unverified unit conversion forest snapshot validation

Date: 2026-12-05 | State: PAUSED_CI until exact-head checks succeed
Repo: kemallaydn/fac-pos-backend
Branch: fix/pos-arch-003-unit-forest-snapshot-validation-20261205
Baseline backend main: b177407a34a96a1dee88294677714865698de57e
Partner mobile main: d39ecaa2237d8aa92550a54e3e55f35bd533886f
Issue: https://github.com/kemallaydn/fac-pos-backend/issues/178 (partial, KEEP OPEN)

## Finding and change
Before this change, `UnitConversionForestGuard.requireNoCycle` inspected only the component reachable from newly proposed endpoints. A pre-existing disconnected cycle or duplicated persisted edge could be silently accepted as long as proposed units were disconnected. The merchant-wide locked candidate snapshot now undergoes full disjoint-set validation, rejecting malformed endpoints, duplicate edges and cycles anywhere in the snapshot. It retains the existing 2000-edge bound and rejects a proposed edge closing a valid existing path.

Tests added for a disconnected pre-existing 3-edge cycle, repeated pair, valid independent components, and an already-connected proposed pair. Existing unit proposal feature remains default OFF. No endpoint, migration, currency, inventory, tax, live quote or sale behavior changed.

## Acceptance
Local Java/PostgreSQL tests NOT RUN. Exact PR-head backend GitHub Actions verification required before merge. Physical scanner/scale, provider metrology, production stock, PSP/TMS/fiscal and staging acceptance NOT RUN. This is source-only fail-closed hardening, not an approved unit master. Backend epic #178 remains OPEN.
