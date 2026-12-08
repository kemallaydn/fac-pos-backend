# POS-ARCH-003 B1.31 | UNVERIFIED stock candidate evidence, PostgreSQL V54

**Status: SCHEMA/TEST PROOF ONLY. No real inventory journal, sellable balance or release authority.**

## Delivered

V54 creates `pos_internal_stock_candidate_events`, an append-only hypothetical movement evidence table. Each record has immutable request UUID, merchant/store/product/proposed unit identity, candidate version, kind, positive bounded quantity and `SIMULATION_ONLY_UNVERIFIED` status. PostgreSQL enforces exact merchant/store/product/unit foreign keys, unique request ID, unique scoped revision, bounded version/quantity, allowed candidate event kinds and immutability against UPDATE/DELETE/TRUNCATE. The index supports bounded future history reads, not live inventory.

Java PostgreSQL Testcontainers coverage checks FK scoping, exact replay/unique constraints, immutable triggers and boundary denial. Production migration test asserts Flyway V54 and no INSERT/UPDATE/DELETE privileges on the runtime app role. It provides **no** runtime Spring entity, controller, service, repository, writer, approval or grant. The migration-owner may insert test evidence only; production POS cannot write any candidates through an exposed API.

## Not delivered / prohibited inferences

Neither the B1.29/B1.30 arithmetic models nor V54 is a transactional source of truth. The table never contains authoritative opening stock and does not project availability, hold or release reservations. No approved product-to-unit catalog, counted inventory, batch/expiry, movement idempotent receipt, trusted actor, concurrent isolation lock, CAS trigger, reversal journal, audit outbox, TTL, provider, quote, VAT, payment, fiscal acceptance or warehouse reconciliation. `PROPOSED_UNVERIFIED` counts cannot initialize a stock balance. There is no bridge to mobile Kasa.

## Next engineering gates

1. Obtain independently authorized unit and inventory policy, tenant/terminal permissions and signed scope definitions (#178, #207).
2. Design separate *real* stock journal/stock projection with persisted atomic movement and idempotent receipt, per-key transaction locking, revision CAS, exact quantity conservation and PostgreSQL concurrency/insertion conflict tests.
3. Only after authorization, audits, physical/staging acceptance and price/quote contract may real retail stock become sale authority. Keep production features OFF.

CI: require exact PR-head Java25/PostgreSQL16 SUCCESS for source-only merge. Local Maven/Android/staging/device tests NOT RUN.
