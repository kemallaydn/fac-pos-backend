# Backend issue brief’leri: Müşteri, onay ve iade

> Backend main `36bb14a517f2e0b0d4bd6d380457cc8593a789ba`, 17 Aralık 2026 açık issue ve kaynak denetimi. Brief tamamlanmış iş, canlı sözleşme veya üretim izni değildir.

[Envanter](README.md) · [Kararlar](../DECISION_INDEX.md) · [Çapraz depo sırası](../CROSS_REPO_DEPENDENCIES.md)

<a id="issue-126"></a>

## [#126](https://github.com/kemallaydn/fac-pos-backend/issues/126) LEG-080 [CUSTOMER]: KVKK açık rıza server OTP ve audit

**Amaç ve iş kuralları.** Treat optional legacy KVKK SMS UI as observed, not a valid consent procedure. Privacy/legal owner must approve purpose, notice version, channel, retention and lawful proof. A future server challenge is scoped to identity, contact destination and purpose; do not store OTP or raw PII in logs.

**Kod ve kaynak kanıtı.** `customer consent` alanında önce `docs/legacy-parity/BEHAVIOR_AND_CONTRACTS.md`, `docs/LEG_138_AUDIT_INPUT_SAFETY.md`, `src/main/java/com/fac/pos/authorization/service/PosAuthorizationService.java` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/screens/CustomerOperations/CustomerAddScreen.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/screens/CustomerOperations/CustomerAddScreen.js); ledger sınıfı `N`, kapı `privacy-policy`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V3__pos_audit_events.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#94](https://github.com/kemallaydn/fac-pos-backend/issues/94); [#143](https://github.com/kemallaydn/fac-pos-backend/issues/143); [#127](https://github.com/kemallaydn/fac-pos-backend/issues/127) (consumer). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Check wrong account, expired/replayed challenge, throttle, change destination/notice, withdrawal, partial verification and logout/restart. Test with synthetic identities only; no real SMS or customer writes. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-127"></a>

## [#127](https://github.com/kemallaydn/fac-pos-backend/issues/127) LEG-081 [CUSTOMER]: Müşteri ekleme yetkili servis adaptörü

**Amaç ve iş kuralları.** Characterize sanctioned addCustomer form/envelope, purpose-limited fields, consent/identity requirement and tenant permissions. No approved public API/table known; do not copy illustrated address or customer payload. Backend contract and field policy first, then mobile form.

**Kod ve kaynak kanıtı.** `customer management` alanında önce `src/main/java/com/fac/pos/authorization/service/PosAuthorizationService.java`, `docs/legacy-parity/BEHAVIOR_AND_CONTRACTS.md`, `docs/LEG_138_AUDIT_INPUT_SAFETY.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/ServiceBusApi.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/ServiceBusApi.js); ledger sınıfı `N`, kapı `crm-contract`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V3__pos_audit_events.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#94](https://github.com/kemallaydn/fac-pos-backend/issues/94); [#126](https://github.com/kemallaydn/fac-pos-backend/issues/126); [#143](https://github.com/kemallaydn/fac-pos-backend/issues/143); [#134](https://github.com/kemallaydn/fac-pos-backend/issues/134) when identity is required by the approved use. Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Cover duplicate customer, invalid authorized identity, revoked role, conflict under stable request, private field redaction and atomic record/audit or no write. Do not create a customer on uncertain response. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-128"></a>

## [#128](https://github.com/kemallaydn/fac-pos-backend/issues/128) LEG-088 [REFUND]: Manuel iade uygunluk servis zarfı

**Amaç ve iş kuralları.** Model eligibility as a read-only authoritative result, not authorization to return money. Identify originating sale, original tender, operator and exact store; verify manually entered return inputs without treating them as original sale evidence.

**Kod ve kaynak kanıtı.** `manual refund eligibility` alanında önce `src/main/java/com/fac/pos/refund/model/RefundLedger.java`, `docs/REFUND_LEDGER_V1.md`, `docs/FINANCIAL_ACTION_APPROVAL_V1.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/Refund.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/Refund.js); ledger sınıfı `N`, kapı `refund-policy`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V26__refund_event_journal.sql`, `V30__financial_action_approvals.sql`, `V31__financial_action_review_details.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. İç `RefundLedger` harici sorgu değildir; uygunluk okuması para iadesi izni değildir.

**Sıra ve yetki.** [#94](https://github.com/kemallaydn/fac-pos-backend/issues/94); [#129](https://github.com/kemallaydn/fac-pos-backend/issues/129); [#130](https://github.com/kemallaydn/fac-pos-backend/issues/130). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Wrong store or user, already refunded, stale decision, missing origin, provider unavailable and unknown policy => do not proceed; authorized preview never creates refund or prints. Distinguish unavailable/denied in UI. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-129"></a>

## [#129](https://github.com/kemallaydn/fac-pos-backend/issues/129) LEG-090 [REFUND]: Orijinal ödeme yöntemine göre iade tutar kapasitesi

**Amaç ve iş kuralları.** Calculate bounded remaining refund capacity per original confirmed tender in exact money. Pending/unknown reservations consume capacity until resolved; do not reroute to cash on unknown or infer policy for noncash methods.

**Kod ve kaynak kanıtı.** `refund amount` alanında önce `src/main/java/com/fac/pos/refund/model/RefundLedger.java`, `docs/REFUND_LEDGER_V1.md`, `src/main/java/com/fac/pos/sales/model/SplitTender.java` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/PosPayApi.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/PosPayApi.js); ledger sınıfı `P`, kapı `provider-evidence`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V21__split_tender_event_journal.sql`, `V26__refund_event_journal.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. İç `RefundLedger.Attempt`: originalTenderId ve amountMinor; yeni finansal HTTP uç noktası yok.

**Sıra ve yetki.** [#106](https://github.com/kemallaydn/fac-pos-backend/issues/106); [#112](https://github.com/kemallaydn/fac-pos-backend/issues/112); [#114](https://github.com/kemallaydn/fac-pos-backend/issues/114); [#145](https://github.com/kemallaydn/fac-pos-backend/issues/145). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Split tender exact remainder, over-limit, parallel partial refunds, decline release, lost response holds budget, mismatched currency/reference and original tender not confirmed; no reuse of already-refunded amount. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-130"></a>

## [#130](https://github.com/kemallaydn/fac-pos-backend/issues/130) LEG-091 [REFUND]: Kısmi/tam iade ve item eşleme politikası

**Amaç ve iş kuralları.** Key quantity/money allocation by original quote ID + digest + ordinal, not barcode. Match authorized canonical line, signed unit, tax, discounts and rounding; preserve original sale versus partial-return evidence. Do not use product-level aliases to collapse lines.

**Kod ve kaynak kanıtı.** `refund items` alanında önce `src/main/java/com/fac/pos/refund/model/ItemRefundLedger.java`, `docs/ITEM_REFUND_ALLOCATION_V1.md`, `docs/ITEM_REFUND_JOURNAL_V1.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/PosPayApi.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/PosPayApi.js); ledger sınıfı `N`, kapı `tax-refund`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V20__canonical_sale_quote_storage.sql`, `V26__refund_event_journal.sql`, `V27__item_refund_allocations.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#106](https://github.com/kemallaydn/fac-pos-backend/issues/106); [#129](https://github.com/kemallaydn/fac-pos-backend/issues/129); [#159](https://github.com/kemallaydn/fac-pos-backend/issues/159); [#105](https://github.com/kemallaydn/fac-pos-backend/issues/105). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Two same barcodes/different prices; partial→full; concurrent refund beyond remaining units or amount; stale digest; unknown first attempt retains allocation. Verify inventory/fiscal treatment separately from source tests. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-131"></a>

## [#131](https://github.com/kemallaydn/fac-pos-backend/issues/131) LEG-094 [REFUND]: Üçüncü taraf ödemelerde iade ve provizyon release

**Amaç ve iş kuralları.** Separate post-settlement refund from pre-settlement release per provider, bind approved original leg reference and authorized operation. Preserve reconciliation evidence for UNKNOWN; no cross-tender refund or general release shortcut.

**Kod ve kaynak kanıtı.** `third-party refund` alanında önce `docs/REFUND_FOLLOWUP_INTENT_V1.md`, `docs/PROVIDER_REFERENCE_BINDING_V1.md`, `src/main/java/com/fac/pos/refund/model/RefundLedger.java` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/HopiPayApi.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/HopiPayApi.js); ledger sınıfı `B`, kapı `provider-evidence`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V10__sale_provider_reference_bindings.sql`, `V26__refund_event_journal.sql`, `V28__refund_followup_intents.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#114](https://github.com/kemallaydn/fac-pos-backend/issues/114); [#115](https://github.com/kemallaydn/fac-pos-backend/issues/115); [#129](https://github.com/kemallaydn/fac-pos-backend/issues/129); [#130](https://github.com/kemallaydn/fac-pos-backend/issues/130). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Test transport timeout after provider received action, one re-query by original ID, authenticated completed evidence, duplicated callback, declined release and prior partial refunds. Production requires provider-specific sign-off. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.
