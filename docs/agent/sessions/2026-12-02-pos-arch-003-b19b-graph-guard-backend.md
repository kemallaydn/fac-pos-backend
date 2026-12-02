# POS-ARCH-003 B1.9b | Graph-cycle and concurrent writer guard
State: STARTED 2026-12-02 UTC
Base: 08daaa6a67d29358028d275ad52e2f80657850be (#215, merge CI 46966049038 SUCCESS).
Issue: #214 (partial, legal/provider approval remains blocked)
Branch: fix/pos-arch-003-b19b-graph-cycle-guard
Scope: reject any edge closing an existing conversion path, reject cross-dimension paths; serialize merchant conversion proposals under PostgreSQL row lock to avoid parallel graph races. This is deliberately stricter than accepting mathematically matching cycles. No checkout / price / inventory/ HTTP, default/production OFF.
Tests: NOT RUN at start. Full Java25 + PostgreSQL16 exact-head CI required before merge.

## IN_PROGRESS
Added guarded graph insertion (fail closed on any existing path; merchant SQL row lock), bounded candidate snapshot, pure cycle and PostgreSQL acceptance tests, documentation. Local Maven NOT RUN; exact-head CI required.
