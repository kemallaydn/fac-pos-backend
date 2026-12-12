# POS-ARCH-003 #178 | Bound stock observation history continuation

## STARTED 2026-12-12 UTC

Connected GitHub editor, no local checkout. Backend main 98dc13c5dfdabeae9eeb392d69381ccdb176664b after #291/#292 exact-head Verify SUCCESS; main runs 48980089884/48980058485 not complete. Mobile main 3aee378829c84a7362926a971995b5a7e7bb2a2a after #411; JS/source main CI pending. Zero open PRs at baseline. Refs historical internal stock scope #178 and open unit evidence #161; related mobile #327. The store-scoped unverified historical list rejects page >1000 but advertises Slice.hasNext at page 1000, which current mobile client rejects. Align permitted continuation; preserve returned row identities, exact quantity and scope. No claim of active stock, unit approval, legacy provider semantics, financial authority, schema or flag changes. Next: regression, OpenAPI, PR exact-head Java/PostgreSQL CI. Local full/device/staging NOT RUN.

## PAUSED_CI

Refs #178, #161; mobile #327. Match existing mobile page ceiling without changing data or flags. Regression preserves scoped unverified rows and proves page 1001 rejected before any lookup. OpenAPI clarifies admissible continuation. No actual stock balance, price, reserve, payment or measurement authority. Local full suite NOT RUN; exact-head Java/PostgreSQL CI required.
Changes and regressions committed together; check exact PR head, required workflows and mergeability before squash. Post-merge main checks separate. Physical device/staging/provider/finance gates remain open.
