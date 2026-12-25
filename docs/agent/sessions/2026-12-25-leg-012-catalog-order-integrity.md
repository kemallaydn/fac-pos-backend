# 2026-12-25 | LEG-012 #98 / LEG-018 #101 | Stable catalog page ordering

- Preserve admitted page-number contract and existing deterministic SQL order createdAt DESC, id DESC. Validate each returned row has its immutable created timestamp and is strictly descending by PostgreSQL UUID byte ordering across tied timestamps (Java signed UUID compare differs). No query scope, collation, price/stock, schema or DTO changes.
- Synthetic service regression wrong timestamp/UUID order denied before alias lookup. Actual HTTP/JWT/PostgreSQL tests with tied timestamp across signed UUID boundary and page limit 2: full/filtered list stable and no duplicates on unchanged dataset, preserve exact leading-zero/case SKU/alias semantics. Concurrent insert across requests not a snapshot guarantee.
- No mobile contract change / real product data / provider / release.
