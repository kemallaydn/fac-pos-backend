# 2026-12-25 | POS-BE-004 | Offline owner bootstrap integrity

- Existing first-owner bootstrap is offline, explicitly default OFF, no HTTP/CLI. Validate exact active identity and existing global POS user before any merchant creation; reject inactive/wrong identity rather than risk duplicate creation. Check exact saved merchant/user/store/membership receipt before audit/result. Keep existing global display name, roles, transaction and uniqueness semantics.
- Actual PostgreSQL duplicate-merchant contention with synthetic pre-existing identity: two simultaneous internal requests yield one bootstrap, one rejected duplicate, exactly one owner membership/store/audit and no orphan. No real user/merchant/terminal or authorization performed.
- Existing approval reference remains tracking only, no authority extension, migration, payment, provider or release. Full source and local PostgreSQL tests.
