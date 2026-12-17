# Backend issue brief’leri: Ödeme, satış ve TMS

> Backend main `36bb14a517f2e0b0d4bd6d380457cc8593a789ba`, 17 Aralık 2026 açık issue ve kaynak denetimi. Brief tamamlanmış iş, canlı sözleşme veya üretim izni değildir.

[Envanter](README.md) · [Kararlar](../DECISION_INDEX.md) · [Çapraz depo sırası](../CROSS_REPO_DEPENDENCIES.md)

<a id="issue-102"></a>

## [#102](https://github.com/kemallaydn/fac-pos-backend/issues/102) LEG-031 [BASKET]: Satış satırlarını TMS kaydına dönüştürme kontratı

**Amaç ve iş kuralları.** Specify versioned sale-to-TMS mapping with original quote digest and line ordinals, exact quantities/rate/amounts, fully funded sale evidence and separate TMS result. The current intent foundation is not a TMS adapter or authorization.

**Kod ve kaynak kanıtı.** `basket and TMS` alanında önce `docs/TMS_RECORDING_INTENT_V1.md`, `src/main/java/com/fac/pos/sales/service/TmsRecordingIntent.java`, `src/main/java/com/fac/pos/pricing/model/CanonicalSaleQuote.java` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/Logging.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/Logging.js); ledger sınıfı `P`, kapı `verified-tms`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V20__canonical_sale_quote_storage.sql`, `V21__split_tender_event_journal.sql`, `V23__tms_recording_intent.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#106](https://github.com/kemallaydn/fac-pos-backend/issues/106); [#117](https://github.com/kemallaydn/fac-pos-backend/issues/117); [#118](https://github.com/kemallaydn/fac-pos-backend/issues/118). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Preserve two equal barcodes with different tax/price, duplicate request exact replay, unrelated scope, unknown TMS response and post-commit restart. No auto-resend or balancing by rounding a line. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-111"></a>

## [#111](https://github.com/kemallaydn/fac-pos-backend/issues/111) LEG-051 [PAY]: Ürüne göre yasak ödeme yöntemi kuralı

**Amaç ve iş kuralları.** Treat legacy product param7 and always-true disjunction as observations, not policy. Obtain approved tender allow/deny result by product, store, quote version and method. Enforce at server financial boundary, not UI-only code.

**Kod ve kaynak kanıtı.** `tender eligibility` alanında önce `src/main/java/com/fac/pos/sales/model/SplitTender.java`, `docs/SPLIT_TENDER_V1.md`, `docs/LEG_145_TENDER_GOLDEN_FIXTURES.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/screens/Payment/utils.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/screens/Payment/utils.js); ledger sınıfı `N`, kapı `verified-policy`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V20__canonical_sale_quote_storage.sql`, `V21__split_tender_event_journal.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#103](https://github.com/kemallaydn/fac-pos-backend/issues/103); [#105](https://github.com/kemallaydn/fac-pos-backend/issues/105); [#112](https://github.com/kemallaydn/fac-pos-backend/issues/112); [#147](https://github.com/kemallaydn/fac-pos-backend/issues/147). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Golden cases: missing/null/unknown restriction, disabled tender, mixed eligible/ineligible lines, changed restriction after quote and alternate split; all denied paths leave reservation/dispatch unchanged. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-112"></a>

## [#112](https://github.com/kemallaydn/fac-pos-backend/issues/112) LEG-052 [PAY]: Ödeme türü konfigürasyon kodu ve mapping

**Amaç ve iş kuralları.** Map authorized UI/config labels to typed provider methods only after staged fixtures. Existing SplitTender CASH/CARD is not support for the old ten code list; code 11/13 ambiguity is OPEN, no implicit cash mapping.

**Kod ve kaynak kanıtı.** `tender configuration` alanında önce `src/main/java/com/fac/pos/sales/model/SplitTender.java`, `docs/SPLIT_TENDER_V1.md`, `docs/LEG_145_TENDER_GOLDEN_FIXTURES.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/screens/Payment/utils.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/screens/Payment/utils.js); ledger sınıfı `N`, kapı `verified-contract`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V21__split_tender_event_journal.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#96](https://github.com/kemallaydn/fac-pos-backend/issues/96); [#147](https://github.com/kemallaydn/fac-pos-backend/issues/147); [#111](https://github.com/kemallaydn/fac-pos-backend/issues/111) (consumer). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Check unknown code, inactive/mismatched terminal configuration, duplicate mappings, same numeric code different provider, map version change during quote, and unsupported method shown as disabled/unavailable. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-113"></a>

## [#113](https://github.com/kemallaydn/fac-pos-backend/issues/113) LEG-053 [PAY]: Ödeme başlatma isteği ve response decode

**Amaç ve iş kuralları.** Model start request and evidence decode behind a provider-specific future admitted adapter; prebind scope, exact amount/currency and stable operation UUID. Current lifecycle is not an enabled PSP endpoint. On uncertain response persist/hold and reconcile, never retry charge.

**Kod ve kaynak kanıtı.** `payment` alanında önce `src/main/java/com/fac/pos/sales/model/SaleLifecycle.java`, `docs/SALE_LIFECYCLE_MODEL_V1.md`, `docs/SALE_IDEMPOTENCY_V1.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/PosPayApi.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/PosPayApi.js); ledger sınıfı `P`, kapı `psp-contract`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V8__sale_idempotency_reservations.sql`, `V18__sale_lifecycle_event_journal.sql`, `V21__split_tender_event_journal.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Dahili `SaleLifecycle.Outcome`: `NOT_STARTED`, `IN_FLIGHT`, `UNKNOWN`, `CONFIRMED`, `REJECTED`; sağlayıcı eşlemesi ayrı.

**Sıra ve yetki.** [#106](https://github.com/kemallaydn/fac-pos-backend/issues/106); [#112](https://github.com/kemallaydn/fac-pos-backend/issues/112); [#145](https://github.com/kemallaydn/fac-pos-backend/issues/145); [#114](https://github.com/kemallaydn/fac-pos-backend/issues/114) (recovery contract before write). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Fake success with wrong amount, rejected request, connect/read timeout, malformed response, duplicate same UUID, conflict under same UUID, reboot after provider committed. Exact contract and provider admission before any dispatch. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-114"></a>

## [#114](https://github.com/kemallaydn/fac-pos-backend/issues/114) LEG-054 [PAY]: Ödeme durum sorgusu ve belirsiz sonuç HOLD

**Amaç ve iş kuralları.** Unknown, pending, confirmed and declined cannot be conflated. Recover one original start using authoritative exact-reference evidence; bound time/cancellation and distinguish UI retry of status read from original payment start. Current internal unknown-state model, not approved reconciling provider call.

**Kod ve kaynak kanıtı.** `payment recovery` alanında önce `src/main/java/com/fac/pos/sales/model/SaleLifecycle.java`, `docs/SALE_RECOVERY_STATUS_V1.md`, `docs/RECONCILIATION_INQUIRY_V1.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/PosPayApi.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/PosPayApi.js); ledger sınıfı `P`, kapı `psp-contract`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V9__sale_reconciliation_outbox.sql`, `V10__sale_provider_reference_bindings.sql`, `V18__sale_lifecycle_event_journal.sql`, `V19__sale_reconciliation_lifecycle_reasons.sql`, `V33__reconciliation_review_evidence.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. İç state/recovery modeli var; harici durum sorgusunun istek/yanıt/kanıt zarfı **AÇIK**.

**Sıra ve yetki.** [#145](https://github.com/kemallaydn/fac-pos-backend/issues/145); [#113](https://github.com/kemallaydn/fac-pos-backend/issues/113); [#143](https://github.com/kemallaydn/fac-pos-backend/issues/143). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Status unavailable/unknown keeps HOLD, late result after timeout is admitted only for matching operation/currency/scope, terminal reconnect cannot double start, expired context cannot finalize; require evidence journal and staged provider response. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-115"></a>

## [#115](https://github.com/kemallaydn/fac-pos-backend/issues/115) LEG-055 [PAY]: Ödeme iptali ve VOID-REFUND ayrımı

**Amaç ve iş kuralları.** Choose provider-specific pre-settlement void vs post-settlement refund from verified tender outcome. Local abandoned sale cancellation is not bank reversal; no assumed status or parallel compensator. Store one operation identity per reversal and reconcile unknown.

**Kod ve kaynak kanıtı.** `payment reversal` alanında önce `docs/LOCAL_SALE_CANCELLATION_V1.md`, `docs/REFUND_FOLLOWUP_INTENT_V1.md`, `src/main/java/com/fac/pos/refund/model/RefundLedger.java` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/PosPayApi.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/PosPayApi.js); ledger sınıfı `N`, kapı `psp-contract`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V26__refund_event_journal.sql`, `V28__refund_followup_intents.sql`, `V29__local_sale_cancellation.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#114](https://github.com/kemallaydn/fac-pos-backend/issues/114); [#129](https://github.com/kemallaydn/fac-pos-backend/issues/129); [#131](https://github.com/kemallaydn/fac-pos-backend/issues/131). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Cancel before send, paid/settled refund only, duplicate cancel, timeout with money already reversed, conflicting original tender, concurrent refund/void, and full recovery without an automatic financial retry. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-116"></a>

## [#116](https://github.com/kemallaydn/fac-pos-backend/issues/116) LEG-056 [PAY]: Ödeme oturumunu sonlandırma

**Amaç ve iş kuralları.** Characterize endPayment as session/resource closure, not confirmation that fund transfer, sale recording or fiscal receipt is complete. Define end prerequisites, remote session owner and open unknown obligations before future transport.

**Kod ve kaynak kanıtı.** `payment session` alanında önce `src/main/java/com/fac/pos/sales/model/SaleLifecycle.java`, `src/main/java/com/fac/pos/sales/service/SaleLifecycleJournal.java`, `docs/SALE_LIFECYCLE_JOURNAL_V1.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/PosPayApi.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/PosPayApi.js); ledger sınıfı `N`, kapı `psp-contract`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V18__sale_lifecycle_event_journal.sql`, `V19__sale_reconciliation_lifecycle_reasons.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#114](https://github.com/kemallaydn/fac-pos-backend/issues/114); [#115](https://github.com/kemallaydn/fac-pos-backend/issues/115); [#117](https://github.com/kemallaydn/fac-pos-backend/issues/117); [#118](https://github.com/kemallaydn/fac-pos-backend/issues/118). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Repeated close with same reference, lost close response, unfinished provider leg or pending fiscal intent, process restart and terminal switched. Closure must not discard open reconciliation/reporting evidence. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-117"></a>

## [#117](https://github.com/kemallaydn/fac-pos-backend/issues/117) LEG-058 [PAY]: TMS beginTransaction kayıt ve yanıt durumu

**Amaç ve iş kuralları.** TMS beginTransaction integration may consume one immutable fully funded sale intent; do not equate local intent creation to TMS write. Verify schema/envelope, canonical quote and original tender, and one stable recording key before dispatch.

**Kod ve kaynak kanıtı.** `sale and TMS` alanında önce `src/main/java/com/fac/pos/sales/service/TmsRecordingIntent.java`, `docs/TMS_RECORDING_INTENT_V1.md`, `docs/SALE_SYNC_INTENT_V1.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/TransactionService.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/TransactionService.js); ledger sınıfı `P`, kapı `verified-tms`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V8__sale_idempotency_reservations.sql`, `V20__canonical_sale_quote_storage.sql`, `V22__split_tender_funding_seal.sql`, `V23__tms_recording_intent.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#102](https://github.com/kemallaydn/fac-pos-backend/issues/102); [#114](https://github.com/kemallaydn/fac-pos-backend/issues/114); [#145](https://github.com/kemallaydn/fac-pos-backend/issues/145); [#143](https://github.com/kemallaydn/fac-pos-backend/issues/143). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Wrong store/amount/digest, lost reply, temporary failure, malformed remote status, retry exact intent without second financial action, denied actor and no receipt inference from TMS success alone. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-118"></a>

## [#118](https://github.com/kemallaydn/fac-pos-backend/issues/118) LEG-059 [PAY]: Satış ödeme fiş mutabakatı ve yanlış tekrar önleme

**Amaç ve iş kuralları.** Require independently observed payment, sale recording and fiscal receipt identities; match verified amount, currency, scope and version, with disputed evidence tracked rather than coercing states. No raw provider/fiscal references in general logs.

**Kod ve kaynak kanıtı.** `payment/sale/fiscal reconciliation` alanında önce `src/main/java/com/fac/pos/sales/model/SaleLifecycle.java`, `src/main/java/com/fac/pos/sales/service/SaleLifecycleReconciliationIntent.java`, `docs/SALE_LIFECYCLE_RECONCILIATION_V1.md`, `docs/RECONCILIATION_EVIDENCE_JOURNAL_V1.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/Logging.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/Logging.js); ledger sınıfı `B`, kapı `provider-evidence`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V18__sale_lifecycle_event_journal.sql`, `V19__sale_reconciliation_lifecycle_reasons.sql`, `V22__split_tender_funding_seal.sql`, `V23__tms_recording_intent.sql`, `V24__fiscal_receipt_intent.sql`, `V25__sale_sync_intent.sql`, `V33__reconciliation_review_evidence.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#114](https://github.com/kemallaydn/fac-pos-backend/issues/114); [#117](https://github.com/kemallaydn/fac-pos-backend/issues/117); [#137](https://github.com/kemallaydn/fac-pos-backend/issues/137); [#146](https://github.com/kemallaydn/fac-pos-backend/issues/146). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Payment accepted + TMS lost reply + missing receipt => unresolved with no repeat charge. May repair exactly the missing leg once with approved authority; also cover conflicting evidence, duplicate callback and print failure after fiscal issue. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-145"></a>

## [#145](https://github.com/kemallaydn/fac-pos-backend/issues/145) LEG-141 [OPER]: İşlem başlatma tekillik ve aynı UUID koruması

**Amaç ve iş kuralları.** V8 pos_sale_idempotency_keys has unique merchant+client transaction UUID with exact authorized store/terminal/digest/original actor. Preserve current internal default-off reservation; this is not a public transaction start endpoint. Define retention/evidence handoff before expansion.

**Kod ve kaynak kanıtı.** `transaction idempotency` alanında önce `docs/LEG_141_ORIGINAL_ACTOR_IDEMPOTENCY.md`, `docs/SALE_IDEMPOTENCY_V1.md`, `src/main/java/com/fac/pos/authorization/service/PosAuthorizationService.java` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/TransactionService.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/TransactionService.js); ledger sınıfı `P`, kapı `transaction-atomicity`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V1__pos_tenant_store_terminal.sql`, `V8__sale_idempotency_reservations.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. `SaleIdempotencyService.reserve` iç sınır; V8 merchant + UUID tekilliği. Public ödeme/satış API’si kapsam dışı.

**Sıra ve yetki.** [#94](https://github.com/kemallaydn/fac-pos-backend/issues/94); [#96](https://github.com/kemallaydn/fac-pos-backend/issues/96); [#106](https://github.com/kemallaydn/fac-pos-backend/issues/106); [#113](https://github.com/kemallaydn/fac-pos-backend/issues/113)/[#117](https://github.com/kemallaydn/fac-pos-backend/issues/117)/[#137](https://github.com/kemallaydn/fac-pos-backend/issues/137) consume, not prereqs. Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Real PG two concurrent starts same UUID, original actor replay returns same reservation, different actor/store/terminal/digest conflicts without exposing previous key, denied role before repo. Lost first response resumes lookup, never second launch. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-147"></a>

## [#147](https://github.com/kemallaydn/fac-pos-backend/issues/147) LEG-145 [OPER]: Legacy ödeme türü ve tutar edge-case golden fixture seti

**Amaç ve iş kuralları.** Extend source-only legacy payment code/amount behavior coverage into separately labeled approved golden examples. Record unsupported types, canonical minor units, change vs tender, partial and threshold rules without implementing legacy fallbacks.

**Kod ve kaynak kanıtı.** `tender fixtures` alanında önce `src/main/java/com/fac/pos/sales/model/SplitTender.java`, `docs/LEG_145_TENDER_GOLDEN_FIXTURES.md`, `src/test/resources/legacy/leg-145-payment-types.csv` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/screens/Payment/utils.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/screens/Payment/utils.js); ledger sınıfı `P`, kapı `characterization`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Yeni tablo/migrasyon gereksinimi doğrulanmadı. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#112](https://github.com/kemallaydn/fac-pos-backend/issues/112); [#111](https://github.com/kemallaydn/fac-pos-backend/issues/111); [#105](https://github.com/kemallaydn/fac-pos-backend/issues/105); [#114](https://github.com/kemallaydn/fac-pos-backend/issues/114). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Check code 11/13 ambiguity, fractional/overflow, zero/NaN and noncash overpay, cash change versus contribution, zero-total separately, no provider call from test. Business owner and provider evidence required for non-cash sign-off. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.
