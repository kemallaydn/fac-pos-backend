# LEG-034 B1.41 | Candidate reservation consistency (SOURCE ONLY)

V56–V60 simulate atomic stock admission and settlement. Individual database constraints do not prove that the reserved balance equals the sum of every outstanding hold in its exact merchant/store/product/unit scope.

The unregistered JDBC InternalStockHoldCandidateConsistency.inspect(Scope) returns:
- MISSING_BALANCE when the exact scope has no synthetic balance (not a verified zero-stock conclusion).
- INCONSISTENT when the balance disagrees with the numeric SUM of remaining HELD quantities, a committed PENDING receipt exists, a HELD state is missing or its original quantity differs, or a non-HELD receipt has a state.
- CONSISTENT when these specific invariants hold in one PostgreSQL statement snapshot.

Uses the existing scope index and PostgreSQL numeric sum, avoiding Java/bigint sum overflow. No mutation, auto-repair, reservation, available stock exposure, merchant authorization, Spring registration, endpoint or migration. This does NOT certify movement history, event audit, actual inventory, stock/unit authority, PSP, fiscal or device acceptance. It is not a payment decision. The historical LEG-034 #104 closure is not actual stock acceptance; independent gates #207 and mobile #327 remain.

Three real PostgreSQL16 regression cases cover valid partial settlement and denied receipts, exact scope/missing balance, mismatch without repair and missing/PENDING state even at zero reserved quantity. Local tests NOT RUN; require exact-head complete Java25/PG16 CI before merging.

## 2026-12-12 | Per-hold settlement journal reconciliation

The same unregistered read-only diagnostic now checks each HELD state's released/fulfilled atoms against numeric sums of APPLIED V57 events, verifies that their distinct expected versions form exactly 0..hold_version-1, and rejects committed PENDING settlement events. The lateral aggregate is per hold, avoiding multiplied remaining-quantity totals when multiple events exist. All checks share one PostgreSQL statement snapshot; the four-dimensional scope and MISSING_BALANCE semantics are unchanged. This detects these specific inconsistencies, not authenticity of an entire movement history or actual stock. Three additional real PostgreSQL regression cases cover amount drift, duplicate/gapped versions, committed PENDING/missing evidence, and absence of repair. Local full suite NOT RUN; exact-head Verify required. No schema, bean, endpoint, grant or authority changes.
