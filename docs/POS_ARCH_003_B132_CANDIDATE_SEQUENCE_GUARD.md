# B1.32 | Database consecutive-version guard for unverified candidate evidence

**Source-only, hypothetical event evidence. Not a real stock ledger or permission to sell.**

V55 adds an INSERT trigger to the V54 `pos_internal_stock_candidate_events` table. The trigger locks the exact existing merchant/product row (`SELECT ... FOR UPDATE`) before examining the maximum candidate version for the same merchant/store/product/proposed-unit scope. Only version `max+1` is accepted, beginning with 1. This aligns the database's fake candidate-event ordering with the pure replay model's ordered-version checks.

The parent product row lock serializes concurrent candidate writers for that product across store/unit scopes. This is intentionally conservative and not a final scalable inventory concurrency strategy. The existing V54 primary-key/unique scoped version, FK, positive quantity, allowed kinds, immutable evidence and unverified-only constraints remain. Production app role has no INSERT/UPDATE/DELETE rights and no Spring writer or runtime feature is created.

## Proof and limitations

PostgreSQL integration tests check first-version admission, gap rejection, consecutive revision, independent sibling-store scope and isolation from real stock count proposals. Production migration boundary tests require Flyway V55, three candidate triggers and unchanged production write denial.

**Not proved:** actual multi-connection concurrency outcome under all isolation modes, authorization to create real entries, product-to-unit approval, opening balance, stock availability, transaction idempotent receipt, reservation TTL, cancellation, prices, payment or fiscal release. These require a separately approved real inventory journal, actual PostgreSQL concurrency tests, operator/terminal validation and sign-off.

This PR is stacked on #256 until its exact-head CI passes and it is merged; retarget/bring forward on new main with full exact-head CI again. Keep backend #178, mobile #327 and issuer/unit #207 OPEN.
