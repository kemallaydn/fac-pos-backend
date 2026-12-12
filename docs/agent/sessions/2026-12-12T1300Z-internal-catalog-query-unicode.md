# Reject malformed UTF-16 surrogate sequences before manager or terminal identity search can reach authorization/database

## STARTED 2026-12-12T13:00Z

Connected GitHub editor; no local checkout. Repo kemallaydn/fac-pos-backend; branch fix/internal-catalog-query-unicode-20261212; observed main 6c2f14a672abc85bf05e0f91b1225102ac9c6295; partner main 7dafc4992685756547e5fbc18514ab4d6f986bd5. Main CI 48970822494 SUCCESS. Both repos had no open PRs at baseline. Refs #101. Resumed from current main and latest committed session notes.

Reject malformed UTF-16 surrogate sequences before manager or terminal identity search can reach authorization/database. Retain existing length, strip, control rules and valid Unicode literals. Legacy ProductSearchModal/index.js supplies free text (OBSERVED); Unicode admission is a modern boundary. No schema, permissions, flags, pricing, stock, payment or production changes.

Full app/Java/PG and device/staging/provider tests NOT RUN locally. Existing financial and device release gates remain closed. Next: narrow implementation and regressions, status checkpoint, exact-head CI before squash.

## PAUSED_CI

Shared InternalCatalogSearchText admits existing optional/required query shapes and rejects isolated/reversed UTF-16 surrogates before controller identity resolution or service authorization/database. Valid paired supplementary code points and literal Turkish text preserved. Three new unit tests and existing controller/service negative cases extended. Local Maven/PG16 NOT RUN; require complete exact-head Verify before squash. No API shape, data migration, flags, provider or finance changes. Next: PR CI and exact head verification, then final checkpoint comment.
