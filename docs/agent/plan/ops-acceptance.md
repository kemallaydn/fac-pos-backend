# FAC POS uygulama planı: Operasyon, yetki ve kabul

[Uygulama planı dizini](../../../IMPLEMENTATION_PLAN.md) · [Güncel iş sırası](../EXECUTION_QUEUE.md) · [Karar dizini](../DECISION_INDEX.md)

Aşağıdaki tarihlenmiş bölümler orijinal plan metnini korur. Güncel scope/izin için karar dizini ve canlı issue/CI esas.

## LEG-143 | HTTP request ID (source-only partial)

- [x] New server-owned UUIDv4 response header and request MDC with exception-safe restore/cleanup; ignore inbound IDs.
- [x] Unit tests for spoof/401/exception/thread cleanup and Spring MVC 200/401 integration tests.
- [ ] Exact-current-head Java25/PostgreSQL16 full CI and SHA-locked merge.
- [ ] Independently approved PSP/TMS/receipt correlation, security/retention policy, physical device tests and staging (issue #146 OPEN).


## Still-open acceptance and authorization

- [ ] Publish and verify approved live staging endpoints/CA chains and run end-to-end authenticated backend/mobile interactions with scoped provisioned identities.
- [ ] Run isolated Android emulator process-death tests and physical POS device/vendor/printer/scanner acceptance.
- [ ] Independently approve provider SDK, PSP/banking/fiscal evidence, financial decision admission, reauthentication and case/financial release, before any real payment or production release.


## POS-INT-008 | AI agent continuity, cross-repo design and LEG delivery

The unified procedure for future agents is [AI_HANDOFF.md](../../../AI_HANDOFF.md) and [backend execution playbook](../../../docs/POS_BACKEND_DELIVERY_PLAYBOOK.md), paired with mobile [AI_DELIVERY_WORKFLOW](https://github.com/kemallaydn/fac-pos-mobile/blob/main/docs/AI_DELIVERY_WORKFLOW.md), [RETAIL_POS_DESIGN_SYSTEM_PLAN](https://github.com/kemallaydn/fac-pos-mobile/blob/main/docs/design/RETAIL_POS_DESIGN_SYSTEM_PLAN.md) and [LEGACY_FEATURE_EXECUTION_PLAYBOOK](https://github.com/kemallaydn/fac-pos-mobile/blob/main/docs/legacy-parity/LEGACY_FEATURE_EXECUTION_PLAYBOOK.md). Four workstreams: reusable Design System; market cashier phone/tablet reference including unsafe/UNKNOWN states; 145-LEG issue-to-mobile/backend capability delivery; separate physical hardware/provider/fiscal/staging acceptance. **Docs only** in POS-INT-008; no runtime route, feature flag or financial operation changes.


## LEG-138 | Audit kayıtlarına serbest metin sızmasını engelle (2026-11-29)

- [ ] [LEG-138 #143](https://github.com/kemallaydn/fac-pos-backend/issues/143): `PosAuditService` action/ref admission fail-closed; sadece OWNER_BOOTSTRAPPED/OPERATOR_PROVISIONED için approval ticket, log injection/Bearer/email/JSON/PAN-looking değerleri reddet, hata içine yazma. [Sözleşme ve aşama sınırı](../../../docs/LEG_138_AUDIT_INPUT_SAFETY.md), yeni `PosAuditServiceTest`, mevcut owner audit ve bootstrap/regression, exact-head backend Java 25 Maven CI şart. P sadece kısmi kaynak, full third-party/logback/HTTP access log/PII retention ve security review **NOT RUN**; ödeme/PSP/fiscal kapalı.



## LEG-140 | PMS salt okunur kaynak çağrısında giriş limiti (2026-11-29)

- [ ] [Backend LEG-140 #144](https://github.com/kemallaydn/fac-pos-backend/issues/144) kısmi kaynak altyapısı: `PmsReadOnlyRequestGate` yalnız mevcut yetkili, default OFF `LegacyHttpPmsCatalogPort.lookup` çağrılarını aynı JVM'de 4 concurrency + 32 start/1s ile sınırlar. Aşım, önceden interrupt veya mevcut taşıma timeout'u UNKNOWN; hiçbir kuyruk/otomatik ikinci provider isteği/payments/finansal POST, eski ServiceBus key/logger/Basic token kopyası YOK. Saat ve permit/release testleri, mevcut HTTPS/2s connect/5s request/256KiB sınırları korunur. [Kaynak doğrulama ve security-review kapsamı](../../../docs/LEG_140_PMS_SOURCE_ADMISSION.md). Java25 + PostgreSQL16 Testcontainers exact-head CI SUCCESS şart; in-JVM cap dağıtık değil, stream body cancel, multi-source ingress/WAF, real provider staging, PSP/TMS/fiscal review **NOT RUN**; issue açık.



## LEG-141 | Server tarafında aynı işlem UUID'sini ilk kasiyere bağla (2026-11-29)

- [ ] [Backend LEG-141 #145](https://github.com/kemallaydn/fac-pos-backend/issues/145) source-only: V8 tenant-scoped DB unique/FK ve `SaleIdempotencyService.reserve` mevcut default OFF atomik key rezervasyonunu koru; aynı UUID+digest+mağaza+terminal yeniden çağrısında ilk `created_by_user_id` ile güncel **server-authorized user** eşleşmezse generic conflict, veri/audit sızması veya row overwrite yok. Stored merchant/client UUID/actor/RESERVED/id uyuşmazlığı fail-closed; ilk kasiyerin doğru replay'i aynı reservation ID'yi döndürür. `SaleIdempotencyServiceTest` ve gerçek Postgres `SaleIdempotencyRepositoryIntegrationTest` eşzamanlılık/owner regression. [Kaynak ve sağlayıcı kabul sınırları](../../../docs/LEG_141_ORIGINAL_ACTOR_IDEMPOTENCY.md). Exact PR HEAD FAC POS Backend Verify Java25/PostgreSQL16 CI tamamlanmadan merge yok. Public financial route, client device idempotency journaling, signed provider/TMS statuses, audit/legal handover, real staging/hardware/fiscal/security review **NOT RUN**; sadece matris N→P, issue açık.


## LEG-145 | Legacy ödeme kodları ve tam tutar golden testleri (2026-11-29)

- [ ] [LEG-145 backend #147](https://github.com/kemallaydn/fac-pos-backend/issues/147): pinned `Payment/utils.js` ödeme kodları 0/1/2/3/5/7/8/9/10/13 ve type4 paraüstü, JS `parseFloat` yuvarlama, NaN/0 fallback, doğrulanmamış provider mapping ve type11/13 çelişkisi OBSERVED. Yalnız `src/test/resources/legacy/leg-145-payment-types.csv` (fixture) ve `LegacyTenderGoldenFixtureTest` (Junit) ekle, üretim kodu değişme: dormant `SplitTender` CASH/CARD minor-unit 0.01, 0.10+0.20, 30+70, sınır, fazla/eksik tutar, currency/scale mismatch, UNKNOWN/HOLD ve no-retry regresyonu. [Kaynak ve kısıtlar](../../../docs/LEG_145_TENDER_GOLDEN_FIXTURES.md). Backend LEG-145 N→P **yalnız kaynak/test fixture**, real PSP/TMS/fiscal/paraüstü tipi, provider fixtures, staging, Android/security **NOT RUN** ve issue açık. Exact current HEAD Java25 Maven/Postgres16 CI SUCCESS olmadan merge yok; backend #171 bağımsız CI kuyruğunda.



## POS-INT-009 | Mobile LEG-075 11/13 HopiPay kaynak çelişkisi kanıtını Backend matrise aynala (2026-11-29)

- [ ] [Mobile LEG-075 #115](https://github.com/kemallaydn/fac-pos-mobile/issues/115): [Mobile #223](https://github.com/kemallaydn/fac-pos-mobile/pull/223) MERGED `ad0a2178b25f05a9a67a8cd1fcc1b02dbde04c12`, exact PR HEAD `42261cfba2c8e72e16cd5f6cdf564b4474a2d4ed`, JS/TypeScript/ESLint/Jest [CI 46270366127](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46270366127) **377/377 PASS**, Source Contracts [46270366200](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46270366200) SUCCESS. Frozen `Payment/utils.js` catalog HopiPay 13, modal switch 11, reducer 13, handler default 13; farklı Hopi points 10. Mobile `legacyHopiPayCodeEvidence.ts` pasif, hem 11 hem 13 `CONFLICT_BLOCKED`, `paymentAllowed:false`. Backend matrix LEG-075 N→P **yalnız Mobile source evidence**, backend LEG-145 P korunur. [Kaynak](https://github.com/kemallaydn/fac-pos-mobile/blob/ad0a2178b25f05a9a67a8cd1fcc1b02dbde04c12/docs/design/LEG_075_HOPIPAY_CODE_CONFLICT.md). Canlı provider code normalization/PSP/TMS/fiscal/Android/staging/security NOT RUN, issue açık, backend/financial production code değişmedi. Backend exact current HEAD Java25/PostgreSQL CI SUCCESS olmadan bu docs PR merge yok.
