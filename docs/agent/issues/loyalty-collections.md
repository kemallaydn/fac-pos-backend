# Backend issue brief’leri: Sadakat, kupon ve tahsilat

> Backend main `36bb14a517f2e0b0d4bd6d380457cc8593a789ba`, 17 Aralık 2026 açık issue ve kaynak denetimi. Brief tamamlanmış iş, canlı sözleşme veya üretim izni değildir.

[Envanter](README.md) · [Kararlar](../DECISION_INDEX.md) · [Çapraz depo sırası](../CROSS_REPO_DEPENDENCIES.md)

<a id="issue-119"></a>

## [#119](https://github.com/kemallaydn/fac-pos-backend/issues/119) LEG-065 [LOYALTY]: Hediye çeki provizyon alma ve serbest bırakma

**Amaç ve iş kuralları.** Characterize approved gift voucher provision, hold, release and redemption separately. Preserve voucher/account identity without copying sensitive identifiers into public response; verify product/time/tenant use restrictions, not a modern endpoint today.

**Kod ve kaynak kanıtı.** `voucher/loyalty` alanında önce `docs/PROVIDER_REFERENCE_BINDING_V1.md`, `docs/REFUND_FOLLOWUP_INTENT_V1.md`, `docs/legacy-parity/BEHAVIOR_AND_CONTRACTS.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/ChequePoints.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/ChequePoints.js); ledger sınıfı `N`, kapı `voucher-contract`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V10__sale_provider_reference_bindings.sql`, `V11__provider_reference_vault.sql`, `V21__split_tender_event_journal.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#120](https://github.com/kemallaydn/fac-pos-backend/issues/120); [#114](https://github.com/kemallaydn/fac-pos-backend/issues/114); [#145](https://github.com/kemallaydn/fac-pos-backend/issues/145). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Same voucher two tills, expired voucher, ambiguous reserve, duplicate release, provider reports already consumed and app crash before confirmation. Never reauthorize a second hold during UNKNOWN. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-120"></a>

## [#120](https://github.com/kemallaydn/fac-pos-backend/issues/120) LEG-066 [LOYALTY]: Puan harcama ve tekil provizyon kayıtları

**Amaç ve iş kuralları.** Define per-provider points denomination, immutable provision key, account authorization and reserve/spend/release lifecycle. Do not mix points units with currency or assume a confirmed money tender from a points response.

**Kod ve kaynak kanıtı.** `loyalty` alanında önce `docs/PROVIDER_REFERENCE_BINDING_V1.md`, `docs/SPLIT_TENDER_JOURNAL_V1.md`, `docs/RECONCILIATION_EVIDENCE_JOURNAL_V1.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/ChequePoints.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/ChequePoints.js); ledger sınıfı `N`, kapı `loyalty-contract`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V10__sale_provider_reference_bindings.sql`, `V11__provider_reference_vault.sql`, `V21__split_tender_event_journal.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#112](https://github.com/kemallaydn/fac-pos-backend/issues/112); [#114](https://github.com/kemallaydn/fac-pos-backend/issues/114); [#145](https://github.com/kemallaydn/fac-pos-backend/issues/145). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Two spends against last balance, fractional/overflow points, repeated provision, release and spend race, unknown callback/lost response; preserve one durable effect and no guessed provider mapping. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-121"></a>

## [#121](https://github.com/kemallaydn/fac-pos-backend/issues/121) LEG-067 [LOYALTY]: Hopi puan provizyonu ve harcama

**Amaç ve iş kuralları.** Distinguish approved Hopi customer eligibility, points hold/spend and HOPI price-list eligibility; client flag does not prove any of these. Require sanctioned HopiPoints fixtures, authorized customer binding, amounts/units and release rules before adapter work.

**Kod ve kaynak kanıtı.** `Hopi points` alanında önce `docs/PROVIDER_REFERENCE_BINDING_V1.md`, `docs/POS_PRICE_007_LEGACY_PRICE_LIST_PRECEDENCE.md`, `docs/legacy-parity/BEHAVIOR_AND_CONTRACTS.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/HopiPoints.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/HopiPoints.js); ledger sınıfı `N`, kapı `hopi-contract`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V10__sale_provider_reference_bindings.sql`, `V11__provider_reference_vault.sql`, `V21__split_tender_event_journal.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#120](https://github.com/kemallaydn/fac-pos-backend/issues/120); [#110](https://github.com/kemallaydn/fac-pos-backend/issues/110); [#160](https://github.com/kemallaydn/fac-pos-backend/issues/160). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Customer swap/consent loss, exhausted provision, version change, replay/release race and missing status proof. No upgrade from points success to quote or card-payment authorization. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-122"></a>

## [#122](https://github.com/kemallaydn/fac-pos-backend/issues/122) LEG-068 [LOYALTY]: HopiPay başlatma durum iptal ve bitirme

**Amaç ve iş kuralları.** Characterize HopiPay start/status/cancel/end with sanctioned contract and resolve 11/13 code ambiguity without equating provider with Hopi points. Keep auth/references separate and transactional identity stable; no live adapter activation.

**Kod ve kaynak kanıtı.** `HopiPay` alanında önce `docs/SALE_RECOVERY_STATUS_V1.md`, `docs/PROVIDER_REFERENCE_VAULT_V1.md`, `docs/legacy-parity/BEHAVIOR_AND_CONTRACTS.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/HopiPayApi.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/HopiPayApi.js); ledger sınıfı `N`, kapı `hopipay-contract`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V9__sale_reconciliation_outbox.sql`, `V10__sale_provider_reference_bindings.sql`, `V18__sale_lifecycle_event_journal.sql`, `V21__split_tender_event_journal.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#112](https://github.com/kemallaydn/fac-pos-backend/issues/112); [#113](https://github.com/kemallaydn/fac-pos-backend/issues/113); [#114](https://github.com/kemallaydn/fac-pos-backend/issues/114); [#115](https://github.com/kemallaydn/fac-pos-backend/issues/115); [#121](https://github.com/kemallaydn/fac-pos-backend/issues/121) is related but separate. Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Rejected start, lost response and recover one original, displayed code mismatch, stale status after cancel, duplicate end and token revocation. No second financial dispatch on timeout. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-123"></a>

## [#123](https://github.com/kemallaydn/fac-pos-backend/issues/123) LEG-069 [LOYALTY]: Promni puan provizyonu ve harcama

**Amaç ve iş kuralları.** Determine Promni source states for provision and consumption/release, balance denomination, customer authorization and verified effect. Do not reuse Hopi codes or infer value conversion; separate quote discount from points settlement.

**Kod ve kaynak kanıtı.** `Promni points` alanında önce `docs/PROVIDER_REFERENCE_BINDING_V1.md`, `docs/SPLIT_TENDER_JOURNAL_V1.md`, `docs/legacy-parity/BEHAVIOR_AND_CONTRACTS.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/PromniPoints.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/PromniPoints.js); ledger sınıfı `N`, kapı `promni-contract`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V10__sale_provider_reference_bindings.sql`, `V11__provider_reference_vault.sql`, `V21__split_tender_event_journal.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#120](https://github.com/kemallaydn/fac-pos-backend/issues/120); [#110](https://github.com/kemallaydn/fac-pos-backend/issues/110); [#114](https://github.com/kemallaydn/fac-pos-backend/issues/114). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Fixtures for partial points + cash, expired hold, duplicate spend, response unclear and conflicting authenticated read, release racing commit. No charge or balance mutation on untrusted result. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-124"></a>

## [#124](https://github.com/kemallaydn/fac-pos-backend/issues/124) LEG-070 [LOYALTY]: FastPay başlatma durum ve iptal akışı

**Amaç ve iş kuralları.** Capture FastPay-specific start/status/cancel contract, response status mapping, original UUID and timeouts. Do not transplant legacy recursive poll/cancel defaults or let status/read imply money movement.

**Kod ve kaynak kanıtı.** `FastPay` alanında önce `docs/SALE_RECOVERY_STATUS_V1.md`, `docs/RECONCILIATION_INQUIRY_V1.md`, `docs/legacy-parity/BEHAVIOR_AND_CONTRACTS.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/FastPay.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/FastPay.js); ledger sınıfı `N`, kapı `fastpay-contract`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V9__sale_reconciliation_outbox.sql`, `V10__sale_provider_reference_bindings.sql`, `V18__sale_lifecycle_event_journal.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#112](https://github.com/kemallaydn/fac-pos-backend/issues/112); [#113](https://github.com/kemallaydn/fac-pos-backend/issues/113); [#114](https://github.com/kemallaydn/fac-pos-backend/issues/114); [#115](https://github.com/kemallaydn/fac-pos-backend/issues/115). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Disconnect after successful dispatch, contradictory late cancel response, duplicate webhook, unknown status with operator follow-up, active terminal revocation; bound retry to an authorized status-only read. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-125"></a>

## [#125](https://github.com/kemallaydn/fac-pos-backend/issues/125) LEG-071 [LOYALTY]: TomPay/EasyBO işlem açma kilitleme ve tamamlama

**Amaç ve iş kuralları.** Distinguish EasyBO init/get/release/commit/endOfDay evidence for TomPay. Bind locked transaction and operator to one approved provider/merchant scope; finish only on authenticated proof with explicit lock expiry. No test other than mock/sandbox before approval.

**Kod ve kaynak kanıtı.** `TomPay/EasyBO` alanında önce `docs/PROVIDER_REFERENCE_BINDING_V1.md`, `docs/RECONCILIATION_EVIDENCE_JOURNAL_V1.md`, `docs/legacy-parity/BEHAVIOR_AND_CONTRACTS.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/EasyboService.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/EasyboService.js); ledger sınıfı `N`, kapı `tompay-contract`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V9__sale_reconciliation_outbox.sql`, `V10__sale_provider_reference_bindings.sql`, `V33__reconciliation_review_evidence.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#114](https://github.com/kemallaydn/fac-pos-backend/issues/114); [#139](https://github.com/kemallaydn/fac-pos-backend/issues/139); [#146](https://github.com/kemallaydn/fac-pos-backend/issues/146). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Lock collision, repeated init, commit succeeded but response lost, restart, sporadic endOfDay unavailable and asynchronous version conflict; no compensating release of a confirmed commit. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-138"></a>

## [#138](https://github.com/kemallaydn/fac-pos-backend/issues/138) LEG-114 [COLLECT]: Tahsilat getTransaction durum ve kapanış

**Amaç ve iş kuralları.** Define authorized getTransaction read: exact external original reference, actor/merchant/customer, amount and terminal/version; differentiate open/locked/committed/released/unavailable. Do not trust matching string id if scope/amount wrong.

**Kod ve kaynak kanıtı.** `third-party collections` alanında önce `docs/RECONCILIATION_INQUIRY_V1.md`, `docs/PROVIDER_REFERENCE_BINDING_V1.md`, `docs/legacy-parity/BEHAVIOR_AND_CONTRACTS.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/EasyboService.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/EasyboService.js); ledger sınıfı `N`, kapı `tompay-contract`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V9__sale_reconciliation_outbox.sql`, `V10__sale_provider_reference_bindings.sql`, `V33__reconciliation_review_evidence.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#114](https://github.com/kemallaydn/fac-pos-backend/issues/114); [#145](https://github.com/kemallaydn/fac-pos-backend/issues/145); [#139](https://github.com/kemallaydn/fac-pos-backend/issues/139) (consume verified state). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Missing/foreign reference, stale status, status changed during close, transport timeout and interrupted process; refuse commit/release until definitive exact provider reference. No guessed close or balance. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-139"></a>

## [#139](https://github.com/kemallaydn/fac-pos-backend/issues/139) LEG-115 [COLLECT]: Tahsilat commit veya release tutarlılığı

**Amaç ve iş kuralları.** Commit and release are mutually exclusive effects of the same verified hold unless documented provider transition says otherwise. Persist stable action ID and current authoritative evidence before effect, model ambiguous state as unresolved. No payment or till mutation authority here.

**Kod ve kaynak kanıtı.** `third-party collections` alanında önce `docs/RECONCILIATION_EVIDENCE_JOURNAL_V1.md`, `docs/REFUND_FOLLOWUP_INTENT_V1.md`, `docs/legacy-parity/BEHAVIOR_AND_CONTRACTS.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/EasyboService.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/EasyboService.js); ledger sınıfı `N`, kapı `tompay-contract`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V9__sale_reconciliation_outbox.sql`, `V10__sale_provider_reference_bindings.sql`, `V33__reconciliation_review_evidence.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#138](https://github.com/kemallaydn/fac-pos-backend/issues/138); [#145](https://github.com/kemallaydn/fac-pos-backend/issues/145); [#146](https://github.com/kemallaydn/fac-pos-backend/issues/146). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Simultaneous commit/release, callback out of order, lost response after remote commit, idempotent duplicate and fresh state after app restart; common synthetic tests cannot approve supplier transport. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-140"></a>

## [#140](https://github.com/kemallaydn/fac-pos-backend/issues/140) LEG-119 [ADVANCE]: Avans/çekme muhasebe kayıt sözleşmesi

**Amaç ve iş kuralları.** Separate till cash advance/withdrawal from refund, sale change and third-party collection. Obtain approved accounting direction/source of funds/operator authority and reconciliation policies; no asset movement, fiscal adapter or DB table merely to mimic legacy UI.

**Kod ve kaynak kanıtı.** `advance/withdrawal` alanında önce `docs/FINANCIAL_ACTION_APPROVAL_V1.md`, `docs/SPLIT_TENDER_JOURNAL_V1.md`, `docs/legacy-parity/BEHAVIOR_AND_CONTRACTS.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/screens/AdvanceWithdrawal/Tablet/BasketItems.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/screens/AdvanceWithdrawal/Tablet/BasketItems.js); ledger sınıfı `N`, kapı `accounting-policy`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V3__pos_audit_events.sql`, `V18__sale_lifecycle_event_journal.sql`, `V21__split_tender_event_journal.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#94](https://github.com/kemallaydn/fac-pos-backend/issues/94); [#137](https://github.com/kemallaydn/fac-pos-backend/issues/137); [#143](https://github.com/kemallaydn/fac-pos-backend/issues/143); [#146](https://github.com/kemallaydn/fac-pos-backend/issues/146). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Validate positive exact amount, insufficient/unknown till evidence, approvals and distinct actor, duplicate/lost-response and unsupported terminal. Prove signed accounting/fiscal evidence separate from fixture balances. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.
