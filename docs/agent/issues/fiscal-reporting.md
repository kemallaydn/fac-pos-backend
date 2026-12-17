# Backend issue brief’leri: Mali belge, rapor ve yazıcı

> Backend main `36bb14a517f2e0b0d4bd6d380457cc8593a789ba`, 17 Aralık 2026 açık issue ve kaynak denetimi. Brief tamamlanmış iş, canlı sözleşme veya üretim izni değildir.

[Envanter](README.md) · [Kararlar](../DECISION_INDEX.md) · [Çapraz depo sırası](../CROSS_REPO_DEPENDENCIES.md)

<a id="issue-132"></a>

## [#132](https://github.com/kemallaydn/fac-pos-backend/issues/132) LEG-097 [REPORT]: TMS getDailyClosureReport X-Z sözleşmesi

**Amaç ve iş kuralları.** Source-observed X/Z reporting must distinguish read-only preview versus irreversible fiscal closing. Existing gated day-sales reports are not Z-close or printer/terminal certification. Capture merchant/store terminal local day and issuer definitions independently.

**Kod ve kaynak kanıtı.** `reporting and fiscal` alanında önce `src/main/java/com/fac/pos/reporting/controller/DaySalesReportController.java`, `docs/DAY_SALES_REPORT_API_V1.md`, `docs/legacy-parity/BEHAVIOR_AND_CONTRACTS.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/TransactionService.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/TransactionService.js); ledger sınıfı `P`, kapı `verified-tms`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V18__sale_lifecycle_event_journal.sql`, `V23__tms_recording_intent.sql`, `V24__fiscal_receipt_intent.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#117](https://github.com/kemallaydn/fac-pos-backend/issues/117); [#137](https://github.com/kemallaydn/fac-pos-backend/issues/137); [#133](https://github.com/kemallaydn/fac-pos-backend/issues/133). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** At local day boundary, repeat X is read-only, prevent duplicate Z after timeout, unknown fiscal close does not render success, disabled device/tenant scope deny; use sandbox simulation until formal device/issuer acceptance. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-133"></a>

## [#133](https://github.com/kemallaydn/fac-pos-backend/issues/133) LEG-102 [REPORT]: Rapor verisi ile satış-iade-iskonto mutabakatı

**Amaç ve iş kuralları.** Current gated GET day-sales-with-refunds-and-cash represents one scoped Istanbul-day snapshot; differentiate confirmed funding versus missing detail, pending/reconciliation from booked sale and net refunds; not physical cash or fiscal close. Define reviewed discount and reversal cutoff rules before expanding.

**Kod ve kaynak kanıtı.** `reporting` alanında önce `src/main/java/com/fac/pos/reporting/controller/DaySalesReportController.java`, `src/main/java/com/fac/pos/sales/service/DaySalesReportService.java`, `docs/DAY_SALES_REFUND_REPORT_API_V1.md`, `API_CONTRACTS.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/Logging.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/Logging.js); ledger sınıfı `P`, kapı `provider-evidence`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V18__sale_lifecycle_event_journal.sql`, `V22__split_tender_funding_seal.sql`, `V26__refund_event_journal.sql`, `V61__cash_confirmation_detail.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Default-off `GET /api/v1/reports/day-sales-with-refunds-and-cash?merchantId&storeId&day`; `VIEW_REPORTS` ve no-store; `{sales,refunds,cashFunding}`. [API sözleşmesi](../../../API_CONTRACTS.md).

**Sıra ve yetki.** [#118](https://github.com/kemallaydn/fac-pos-backend/issues/118); [#129](https://github.com/kemallaydn/fac-pos-backend/issues/129); [#130](https://github.com/kemallaydn/fac-pos-backend/issues/130); [#105](https://github.com/kemallaydn/fac-pos-backend/issues/105). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Synthetic closed, open, unknown refunds, missing cash evidence and returned partial lines. Verify identity and VIEW_REPORTS before and after scoped reads, exact canonical amounts and reconciliation without inventing values; use same data snapshot. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-134"></a>

## [#134](https://github.com/kemallaydn/fac-pos-backend/issues/134) LEG-105 [FISCAL]: Alıcı VKN ve TCKN kimlik doğrulama

**Amaç ve iş kuralları.** Existing VKN/TCKN checksum is syntax evidence only; separate payer vs receiver, requiredness, approved exemptions and current external validation provider. No hardcoded thresholds or silent placeholder identifier. Keep typed validation separate from issuer claim.

**Kod ve kaynak kanıtı.** `fiscal identity` alanında önce `docs/LEG_105_RECIPIENT_CHECKSUM_OBSERVATION.md`, `docs/FISCAL_RECEIPT_INTENT_V1.md`, `docs/LEG_138_AUDIT_INPUT_SAFETY.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/screens/EArchiveInvoice/index.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/screens/EArchiveInvoice/index.js); ledger sınıfı `P`, kapı `fiscal-policy`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V24__fiscal_receipt_intent.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#143](https://github.com/kemallaydn/fac-pos-backend/issues/143); [#136](https://github.com/kemallaydn/fac-pos-backend/issues/136) and [#135](https://github.com/kemallaydn/fac-pos-backend/issues/135) consumers. Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Synthetic 10/11 digits, malformed checksum, whitespace/leading zero, absent optional case, valid checksum but rejected issuer and provider unavailable. No raw IDs logged; verify current policy independently before release. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-135"></a>

## [#135](https://github.com/kemallaydn/fac-pos-backend/issues/135) LEG-106 [FISCAL]: E-arşiv belge numarası ayırma ve iptal

**Amaç ve iş kuralları.** Characterize EArchive service reservation/cancel and final issue separately. Model document series/issuer/source version through approved fiscal provider only; cannot assume locally reserved number is legal or reusable. Establish durable phase/idempotency before transport.

**Kod ve kaynak kanıtı.** `fiscal document number` alanında önce `src/main/java/com/fac/pos/sales/service/FiscalReceiptIntent.java`, `docs/FISCAL_RECEIPT_INTENT_V1.md`, `docs/SALE_IDEMPOTENCY_V1.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/EArchiveService.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/EArchiveService.js); ledger sınıfı `N`, kapı `fiscal-provider`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V8__sale_idempotency_reservations.sql`, `V24__fiscal_receipt_intent.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#134](https://github.com/kemallaydn/fac-pos-backend/issues/134); [#136](https://github.com/kemallaydn/fac-pos-backend/issues/136); [#137](https://github.com/kemallaydn/fac-pos-backend/issues/137); [#145](https://github.com/kemallaydn/fac-pos-backend/issues/145). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Lost reservation response, duplicate reservation/cancel, expiry, unauthorized cancellation after issue, series/date rollover and conflicting evidence. No new issue number until independent original outcome reconciled. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-136"></a>

## [#136](https://github.com/kemallaydn/fac-pos-backend/issues/136) LEG-107 [FISCAL]: E-arşiv müşteri sorgu yöntemi ve e-fatura ayrımı

**Amaç ve iş kuralları.** Provider-direct distinction e-Arşiv versus e-Fatura requires authoritative current registry/scope evidence, not local checksum or UI checkbox. Define minimal recipient lookup envelope, freshness, unavailable behavior and privacy before connector/API work.

**Kod ve kaynak kanıtı.** `fiscal customer lookup` alanında önce `docs/LEG_105_RECIPIENT_CHECKSUM_OBSERVATION.md`, `docs/FISCAL_RECEIPT_INTENT_V1.md`, `docs/legacy-parity/BEHAVIOR_AND_CONTRACTS.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/screens/EArchiveInvoice/index.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/screens/EArchiveInvoice/index.js); ledger sınıfı `N`, kapı `fiscal-provider`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V24__fiscal_receipt_intent.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#134](https://github.com/kemallaydn/fac-pos-backend/issues/134); [#143](https://github.com/kemallaydn/fac-pos-backend/issues/143). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Identical valid identifiers with distinct legal status, unknown/timeout, stale cache, wrong merchant, user mismatch and supported negative fixture; never reveal tax identifier or emit document on classification failure. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-137"></a>

## [#137](https://github.com/kemallaydn/fac-pos-backend/issues/137) LEG-110 [FISCAL]: Mali fiş idempotency ve imza-seri bütünlüğü

**Amaç ve iş kuralları.** Require one approved document intent for exact sale and fiscal issuer/terminal series, signed payload and final reference. Distinguish receipt preparation, issue and printer delivery. Existing internal intent is not monetary or fiscal authorization.

**Kod ve kaynak kanıtı.** `fiscal receipt` alanında önce `src/main/java/com/fac/pos/sales/service/FiscalReceiptIntent.java`, `docs/FISCAL_RECEIPT_INTENT_V1.md`, `docs/SALE_LIFECYCLE_RECONCILIATION_V1.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/Logging.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/Logging.js); ledger sınıfı `B`, kapı `fiscal-certification`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V8__sale_idempotency_reservations.sql`, `V18__sale_lifecycle_event_journal.sql`, `V24__fiscal_receipt_intent.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#106](https://github.com/kemallaydn/fac-pos-backend/issues/106); [#114](https://github.com/kemallaydn/fac-pos-backend/issues/114); [#135](https://github.com/kemallaydn/fac-pos-backend/issues/135); [#145](https://github.com/kemallaydn/fac-pos-backend/issues/145); [#146](https://github.com/kemallaydn/fac-pos-backend/issues/146). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Concurrent same operation, signed evidence mismatched sale/issuer digest, expiry, print failed after valid issue, timeout after acceptance with signed enquiry, no duplicate fiscal issuance. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-142"></a>

## [#142](https://github.com/kemallaydn/fac-pos-backend/issues/142) LEG-128 [DEVICE]: Native slip printer ve kesinti sonrası sonucu sorgulama

**Amaç ve iş kuralları.** Differentiate application print request, driver accepted, physically printed and unknown after disconnect. Use original approved receipt identity; no backend claim of a new fiscal receipt or reprint without explicit copy policy and hardware contract.

**Kod ve kaynak kanıtı.** `slip printing hardware` alanında önce `src/main/java/com/fac/pos/sales/service/FiscalReceiptIntent.java`, `docs/FISCAL_RECEIPT_INTENT_V1.md`, `docs/legacy-parity/BEHAVIOR_AND_CONTRACTS.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/Logging.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/Logging.js); ledger sınıfı `B`, kapı `printer-contract`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V24__fiscal_receipt_intent.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#95](https://github.com/kemallaydn/fac-pos-backend/issues/95); [#137](https://github.com/kemallaydn/fac-pos-backend/issues/137); [#146](https://github.com/kemallaydn/fac-pos-backend/issues/146); mobile physical printer acceptance. Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Disconnect between submission/print, unintended double print on reconnect, wrong device, out-of-paper, lost acknowledgement and confirmed reprint indicator. Record model/firmware and physical staging witness. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.
