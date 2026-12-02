# POS-ARCH-003 B1.8e.2d | Exact V38/V39 historical proposal version link (V43)

Scoped [backend issue #210](https://github.com/kemallaydn/fac-pos-backend/issues/210) under backend epic #178/mobile epic #327. Extends previous V42 V39→V40/V41 identity metadata FK work. Official signer ownership and independent legal policy [#207](https://github.com/kemallaydn/fac-pos-backend/issues/207) remain unverified and OPEN.

## Observed gap
V38 `pos_internal_price_review_proposals` is an immutable intended `PROPOSED` snapshot of a V37 price draft version, money/currency/units/tax/validity, not an approved live price. V39 `pos_internal_price_policy_evidence_submissions` stores a `SUBMITTED_UNVERIFIED` claim with `proposal_id` and a duplicated `draft_version`. V39 previously had a scoped FK only on merchant/store/proposal UUID, NOT on its repeated proposal draft version, so a direct SQL writer could forge a mismatched version. V42 binds V40/V41 to V39 but cannot correct the earlier V38→V39 gap.

## V43 and tests
- Add scoped V38 UNIQUE key `(merchant_id,store_id,id,draft_version)`. This is for PostgreSQL FK referencing, not a second approval state.
- Add **validated** V39 FK `fk_price_evidence_v43_exact_proposal_version`: `(merchant_id,store_id,proposal_id,draft_version)` → V38 `(merchant_id,store_id,id,draft_version)`, with `ON UPDATE/DELETE RESTRICT`. Old scoped FK remains.
- Migrator validates all historical V39 rows immediately. If historical claims disagree with their V38 snapshot, migration **fails** and does not relabel/correct evidence. V43 does not modify existing rows.
- Real PostgreSQL16 Testcontainers: direct forged V39 version INSERT rejected while otherwise valid V39 checks pass; legitimate user claim still accepted/audited; later direct V38 proposal version or V39 claim version UPDATE rejected; unrelated legitimate V37 draft CAS `reviseDraft` succeeds while V38/V39 historical version remains fixed and B1.8b readiness stays `BLOCKED`.
- Production migrator verifies maximum version 43 and `pg_constraint.convalidated=true` on this FK. Application restricted runtime remains unable to insert evidence and source-only production features remain OFF. Full Java25/PostgreSQL16 exact PR HEAD CI SUCCESS required before merge.

## Not a financial authorization
Do **not** add a direct FK to `V37.row_version`, because an editable DRAFT has a mutable CAS version and historical proposals would incorrectly block valid revisions. This FK only strengthens the immutable proposal/evidence history relationship; it cannot authenticate an issuer, verify legal tax/currency/unit rights or make a price sellable. No new HTTP API, mobile UI, provider, device, Kasa price/stock, PSP/TMS/fiscal or production activation. V38 PROPOSED, V39 SUBMITTED_UNVERIFIED, V40 INTEGRITY_ONLY, V41 STORED_UNVERIFIED and readiness BLOCKED remain unchanged.
