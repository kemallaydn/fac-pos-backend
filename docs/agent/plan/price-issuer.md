# FAC POS uygulama planı: Fiyat ve issuer kanıtı

[Uygulama planı dizini](../../../IMPLEMENTATION_PLAN.md) · [Güncel iş sırası](../EXECUTION_QUEUE.md) · [Karar dizini](../DECISION_INDEX.md)

Aşağıdaki tarihlenmiş bölümler orijinal plan metnini korur. Güncel scope/izin için karar dizini ve canlı issue/CI esas.

## POS-PRICE-008 | Digest-bound quote ordinal allocation candidate (2026-12-09)

- [x] Add pure proposed one-to-many `DraftQuoteLineAllocationWitness`, linking immutable quote digest/draft version, original draft-row index, each distinct quote-row ordinal and exact integer count. No active routes, database write, quantity conversion, financial state or quote issuance.
- [x] Add adversarial synthetic JUnit for exact quantity conservation, mixed price/VAT/evidence on one barcode, wrong source identity, repeated/missing/out-of-range ordinals, wrong scope/digest/draft version and no source mutation; document in [POS-PRICE-008](../../../docs/POS_PRICE_008_DRAFT_QUOTE_LINE_WITNESS.md). These check implementation code, not verified vendor behavior.
- [ ] Same exact PR HEAD full Java25/PostgreSQL16/Testcontainers CI SUCCESS then SHA-locked squash merge; local tests and native staging NOT RUN at authoring.
- [ ] Official source/issuer and legally competent price/tax/unit authorization; inventory reservations, split allocation business rules, signed quote, refund ordinal/replay policy, PSP/TMS/fiscal/hardware staging. #159 / #207 / #178 and LEG-033/034/035/036 remain OPEN; **DO NOT wire the proposed witness into `SaleQuoteArchive.store` or payment.**


## POS-ARCH-003 B1.8e.2d | V43 exact V38 proposal↔V39 claim version boundary (2026-12-02)

- [ ] [Scoped backend #210](https://github.com/kemallaydn/fac-pos-backend/issues/210): Flyway V43 adds a scoped V38 proposal `(merchant_id,store_id,id,draft_version)` UNIQUE and **validated** V39 FK on `(merchant_id,store_id,proposal_id,draft_version)`; no historical data rewrite. Prevent forged claim version and retroactive historical version rewrite while allowing mutable V37 draft CAS revisions. Real PostgreSQL16 tests and production migration max 43 / validated FK, existing audit and BLOCKED unchanged. [Contract](../../../docs/POS_ARCH_003_B18E2D_V43_PROPOSAL_EVIDENCE_VERSION.md). Exact PR-head full Java25/PostgreSQL CI SUCCESS and SHA-locked squash before closing #210.
- [ ] Independently verified real issuer key/legally competent policy approvals still external [#207](https://github.com/kemallaydn/fac-pos-backend/issues/207) and main backend epic #178/mobile epic #327 remain OPEN. No approved price/stock/quote, production feature switch or Kasa payment.


## POS-ARCH-003 B1.8e.2c | PostgreSQL V42 exact evidence identity FKs (2026-12-02)

- [ ] [Scoped #208](https://github.com/kemallaydn/fac-pos-backend/issues/208): Flyway V42 **validated** V39-to-V40/V41 composite foreign keys on repeated merchant/store/claim/fingerprint/submitter and (V41) draft version; no data repair, approval or policy status transition. Two extra parent UNIQUE keys permit exact FK references. Real PostgreSQL16 tests reject direct SQL forged metadata and retroactive V39 source mutation; legitimate owner/submission services still work, readiness stays BLOCKED. Prod migration gate raises version 41 -> 42 and confirms both FKs convalidated, restricted app role still no INSERT. [Contract](../../../docs/POS_ARCH_003_B18E2C_V42_EXACT_CLAIM_IDENTITY.md). Full exact PR-head Java25/PostgreSQL16 CI required before SHA-locked merge.
- [ ] Separately verified external issuer key provenance and legal tax/merchant price approval remain open under [#207](https://github.com/kemallaydn/fac-pos-backend/issues/207), backend #178/mobile #327. Existing V39 SUBMITTED_UNVERIFIED, V40 INTEGRITY_ONLY, V41 STORED_UNVERIFIED unchanged. No Kasa/quote/stock/payment or production activation.


## POS-ARCH-003 B1.8e.2b | Deny-by-default issuer candidate key policy (2026-12-02)

- [ ] [Scoped backend #205](https://github.com/kemallaydn/fac-pos-backend/issues/205), partial issuer trust #203: immutable source-only `IssuerKeyCandidatePolicy` using operator-installed Ed25519 public key candidates, exact merchant/category authorization, not-before/until + revocation checks and trusted V39/V41 snapshot matching of store/claim/version/digest before detached cryptographic verification. No request key, no service route, no Flyway; positive is `SIGNATURE_VALID_POLICY_UNVERIFIED` only. [Contract](../../../docs/POS_ARCH_003_B18E2B_ISSUER_CANDIDATE_POLICY.md). Exact Java25/Postgres CI required before scoped PR merge.
- [ ] Actual official source/issuer provenance, vetted key distribution/updates and signoff, active protected trust-anchor store, revocation event feed, legal approvals and price activation are NOT implemented. Main issue #203/backend #178/mobile #327 remain OPEN; B1.8b price readiness always BLOCKED.


## POS-ARCH-003 B1.8e.2a | Detached Ed25519 unverified signature envelope (2026-12-02)

- [ ] Partial [backend #203](https://github.com/kemallaydn/fac-pos-backend/issues/203): pure Java25, immutable length-prefixed issuer signature message for merchant/store/claim/draft version/category/SHA-256/key ID/time, pinned-key Ed25519 mathematical check with explicit `SIGNATURE_VALID_POLICY_UNVERIFIED` result. Tests for domain replay, scope mismatch, tampered digest, key/algorithm/time mismatch. **No official issuer key registry, verified authority or pricing permission.** [Contract](../../../docs/POS_ARCH_003_B18E2A_DETACHED_SIGNATURE_BOUNDARY.md); full exact PR-head CI and SHA-locked squash before scoped PR merge.
- [ ] Source key provenance/attestation, revocation, V41 bytes and real issuer key binding, independent legal/merchant policy review remain open as B1.8e.2b+ under #203. B1.8b BLOCKED and backend epic #178/mobile epic #327 remain OPEN.


## POS-ARCH-003 B1.8e.1 | Internal encrypted evidence vault (2026-12-02)

- [ ] [Backend #201](https://github.com/kemallaydn/fac-pos-backend/issues/201): Flyway V41 one-per-claim append-only AES-256-GCM ciphertext with scoped tenant/store claim FK, random nonce, max 2MiB, versioned independent base64 key, AAD scope binding and claim hash verification, submitter-only store and different OWNER-only server-side V40 integrity review. Default/production OFF, no HTTP/mobile. Tests: JVM cryptography/permissions and real PostgreSQL16, production migrator only, exact PR-head CI before merge. [Contract](../../../docs/POS_ARCH_003_B18E1_ENCRYPTED_EVIDENCE_VAULT.md).
- [ ] Independently authenticated real source/issuer, document security controls, legal tax/merchant approvals, pricebook, quote and stock remain B1.8e.2+ and backend #178 / mobile #327 remain OPEN.


## POS-ARCH-003 B1.8d | Independent OWNER-only SHA-256 integrity findings (2026-12-02)

- [ ] [Backend #199](https://github.com/kemallaydn/fac-pos-backend/issues/199): V40 append-only `INTEGRITY_ONLY` byte-consistency findings over V39 `SUBMITTED_UNVERIFIED` claims; only separately authenticated active store OWNER different from submitter; fixed max 2 MiB transient bytes and server-computed SHA-256 (never stored), outcomes MATCHED_UNVERIFIED/MISMATCH with DB consistency, duplicate, composite scoped FK and audit. Separate default-OFF source-only service; explicit prod OFF and migrator/app DB role boundary. [Contract](../../../docs/POS_ARCH_003_B18D_POLICY_INTEGRITY_FINDINGS.md). Unit + real PostgreSQL16 tests required, exact-head Java25 CI before SHA-locked merge.
- [ ] A digest match proves **bytes match only**, not original document issuer, trust, legal/tax correctness, verified policy, approved unit/currency or effective sellable price. No change to B1.8b BLOCKED, mobile, checkout, stock or payment. Backend epic #178/mobile #327 OPEN; secure intake/issuer validation and independent policy approval remain B1.8e+.


## POS-ARCH-003 B1.8c | Append-only unverified policy fingerprint submissions (2026-12-02)

- [ ] [Backend #197](https://github.com/kemallaydn/fac-pos-backend/issues/197): Flyway V39 composite scoped immutable `SUBMITTED_UNVERIFIED` policy claim ledger for CURRENCY/UNIT/TAX/ROUNDING/VALIDITY, source-only separately default OFF service and production OFF, OWNER/MANAGER MANAGE_CATALOG, exact V38 review/V37 draft match, trusted user audit and PostgreSQL transaction rollback, no raw evidence or automatically trusted sources. [Contract](../../../docs/POS_ARCH_003_B18C_POLICY_EVIDENCE_CLAIMS.md); unit and PostgreSQL16 CI before SHA-locked merge.
- [ ] Real evidence receipt/issuer signature verification, independent audit/approval separation, legally approved tax/currency/unit/validity and signed quote/publication remain B1.8d+ and external authority dependencies. Even with all five claims, B1.8b readiness remains BLOCKED; backend #178/mobile #327 stay OPEN.


## POS-ARCH-003 B1.8b | Administrative BLOCKED review readiness (2026-12-02)

- [ ] [Backend #195](https://github.com/kemallaydn/fac-pos-backend/issues/195): default-OFF GET-only OWNER/MANAGER review diagnostic, signed JWT and strict scope, current V38 PROPOSED snapshot vs V37 active DRAFT version/amount/currency/scale, proposed window check; always BLOCKED with independently missing currency/unit/tax/rounding/validity approvals. No amount, tax, quote, publish or source inference. [Contract](../../../docs/POS_ARCH_003_B18B_REVIEW_READINESS.md), real JWT/PostgreSQL16 tests, OpenAPI and default-OFF/production gates. Same PR-head Java25/PostgreSQL CI and SHA-locked merge before closing.
- [ ] Real merchant-approved price publication, legal tax policy, verified unit master and sale quote authority remain separate B1.8c+ work; backend epic #178/mobile #327 OPEN.


## POS-ARCH-003 B1.8a | Immutable UNAPPROVED price review proposal (2026-12-02)

- [ ] [Backend #193](https://github.com/kemallaydn/fac-pos-backend/issues/193): Flyway V38 scoped immutable `PROPOSED` review snapshot linked to V37 draft and version, separately default-OFF source-only service, explicit **proposed** unit/tax/rounding/validity metadata, active OWNER/MANAGER authorization, audit rollback, unit + real PostgreSQL integration and production migrator role test; [contract](../../../docs/POS_ARCH_003_B18A_PRICE_REVIEW_PROPOSALS.md). Exact-head Java25/Postgres CI before SHA-locked merge.
- [ ] B1.8b+ requires separately approved merchant currency, product/unit mapping, legal tax/rounding and price policy before creating any published/current effective price, checkout price read, quote or stock reservation. Backend #178/mobile #327 remain OPEN; no mobile API changes or production flag.


## POS-ARCH-003 B1.7 | Admin HTTP for unapproved DRAFT only (2026-12-02)

- [ ] [Backend issue #191](https://github.com/kemallaydn/fac-pos-backend/issues/191): guarded default-OFF create/read/revise price draft, owner/manager trusted JWT, strict canonical decimal STRING 64-bit amount/version and CAS, safe 201/200 no-store, 400/401/403/404/409, OpenAPI and real JWT/Postgres/CSRF/default-off tests; [contract](../../../docs/POS_ARCH_003_B17_PRICE_DRAFT_ADMIN_HTTP.md). Exact PR HEAD Java25/Postgres SUCCESS + SHA-locked merge needed before close.
- [ ] Mobile M4 separate owner-manager draft form only after backend success (not cashier display).
- [ ] B1.8+: approved POS currency/tax/rounding/units/current price versions, signed quote authority, internal store inventory ledger, hardware and payment staging. EXTERNAL ERP/HYBRID source policy is withdrawn.


## POS-ARCH-003 B1.6 | Default-OFF store price DRAFT master (2026-12-02)

- [ ] [Backend #189](https://github.com/kemallaydn/fac-pos-backend/issues/189): Flyway V37 tenant-scoped draft amount row, versioned CAS + audit, source-only authorized OWNER/MANAGER service, no HTTP/sale authority, PostgreSQL constraint/rollback tests. [Contract and gate](../../../docs/POS_ARCH_003_B16_STORE_PRICE_DRAFTS.md). Exact PR HEAD full Java25/PostgreSQL workflow then SHA-locked merge; backend epic #178 stays OPEN.
- [ ] B1.7 separate admin draft REST (non-sellable), then approved currency/tax/rounding/units/effective price publication and quote/stock gates B1.8+. Keep mobile #327 OPEN, external PMS optional only when sanctioned contracts are available.


## POS-PRICE-006 draft-to-quote quantity conservation (2026-11-28)

- [ ] [Issue #162](https://github.com/kemallaydn/fac-pos-backend/issues/162) pure proposed exact identity quantity conservation for 1:N distinct priced quote lines, backed by JUnit and [constraints](../../../docs/POS_PRICE_006_QUANTITY_CONSERVATION.md). Full exact-head Java25/PostgreSQL CI before merge. Never relax `SaleQuoteArchive.store` or expose issuer without approved PMS stock/price/discount/tax/lot allocation and durable device acceptance; #159 remains OPEN.


## POS-PRICE-003 canonical minor-unit formatting (2026-11-28)

- [ ] [Issue #157](https://github.com/kemallaydn/fac-pos-backend/issues/157) pure exact integer-to-decimal display conversion with explicit currency scale, 0–3 digits and roundtrip tests; dependency #156 merged following full CI; now targets `main` and requires separate exact-head Java 25/PostgreSQL CI before merge. Source distinction: old JS floating conversions are not price authority. LEG-033/034/035/036 still OPEN; no payment readiness claimed.


## POS-PRICE-002 canonical decimal to minor units (2026-11-28)

- [ ] [Issue #155](https://github.com/kemallaydn/fac-pos-backend/issues/155): pure exact decimal-text conversion with explicit currency/minor-digit policy and fail-closed input validation. Tests and [contract](../../../docs/POS_PRICE_002_EXACT_MINOR_UNIT_BOUNDARY.md) in implementation PR; exact-head Java 25/PostgreSQL CI required. `LEG-033/034/035/036` provider, authoritative price/stock/tax and signed quote gates remain OPEN. No payment or fiscal enablement.


## POS-PRICE-001 line identity distinct from barcode (2026-11-28)

- [ ] [Issue #153](https://github.com/kemallaydn/fac-pos-backend/issues/153): preserve legitimate same-barcode quote rows as separate price/tax/refund line instances, expose quote digest + ordinal line references. First source assumption (Home catalog `uniqBy`) was disproven for sale lines by ItemRefundLedger CI; tests now protect the intended refund model rather than suppressing it. Full exact-head Java 25/PostgreSQL CI still required. LEG-033/034/035/036 remain OPEN; no financial activation.
