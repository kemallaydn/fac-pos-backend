# Backend issue brief’leri: Fiyat, ölçü, teklif ve kampanyalar

> Backend main `36bb14a517f2e0b0d4bd6d380457cc8593a789ba`, 17 Aralık 2026 açık issue ve kaynak denetimi. Brief tamamlanmış iş, canlı sözleşme veya üretim izni değildir.

[Envanter](README.md) · [Kararlar](../DECISION_INDEX.md) · [Çapraz depo sırası](../CROSS_REPO_DEPENDENCIES.md)

<a id="issue-103"></a>

## [#103](https://github.com/kemallaydn/fac-pos-backend/issues/103) LEG-033 [PRICE]: Doğrulanmış mağaza-bağımlı fiyat okuma

**Amaç ve iş kuralları.** Keep current identity lookup separate from independently authenticated store-price source. Stock price array, stockPriceNo, currency and effective list version require validated authority. No default row, decimal scale, free product claim or HOPI eligibility from a local example.

**Kod ve kaynak kanıtı.** `pricing` alanında önce `src/main/java/com/fac/pos/catalog/controller/CatalogLookupController.java`, `src/main/java/com/fac/pos/pricing/model/CanonicalSaleQuote.java`, `docs/POS_PRICE_007_LEGACY_PRICE_LIST_PRECEDENCE.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/NetworkProxy.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/NetworkProxy.js); ledger sınıfı `N`, kapı `authoritative-price`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V36__internal_catalog_identity_master.sql`, `V37__internal_price_draft_master.sql`, `V38__internal_price_review_proposals.sql`, `V39__internal_price_policy_evidence_submissions.sql`, `V40__internal_price_policy_integrity_findings.sql`, `V41__internal_price_policy_evidence_encrypted_vault.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Kimlik lookup yalnız barcode/stockCode/description; yeni etkin `stockPriceNo`/fiyat wire sözleşmesi **AÇIK**.

**Sıra ve yetki.** [#97](https://github.com/kemallaydn/fac-pos-backend/issues/97); [#160](https://github.com/kemallaydn/fac-pos-backend/issues/160); [#105](https://github.com/kemallaydn/fac-pos-backend/issues/105); [#207](https://github.com/kemallaydn/fac-pos-backend/issues/207). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Fixtures differentiate absent/null/string/multiple stockPriceNo, empty prices, duplicate numbers, foreign store, expiry, timeout and zero with/without explicit free eligibility. Keep unknown separate from invalid and avoid downstream price rendering before approved evidence. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-105"></a>

## [#105](https://github.com/kemallaydn/fac-pos-backend/issues/105) LEG-035 [PRICE]: Brüt/net/vergi ve yuvarlama paritesi

**Amaç ve iş kuralları.** Document exact unit/currency scale, VAT included/excluded, line versus document rounding, rates and discount ordering with competent approval. Current calculator is candidate math only; old floating math not a legally approved policy. No new HTTP route or schema unless named by approved contract.

**Kod ve kaynak kanıtı.** `pricing` alanında önce `src/main/java/com/fac/pos/pricing/model/QuoteAmountCalculator.java`, `docs/QUOTE_AMOUNT_CALCULATOR_V1.md`, `docs/POS_PRICE_002_EXACT_MINOR_UNIT_BOUNDARY.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/Logging.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/Logging.js); ledger sınıfı `P`, kapı `tax-policy`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V20__canonical_sale_quote_storage.sql`, `V37__internal_price_draft_master.sql`, `V38__internal_price_review_proposals.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. `QuoteAmountCalculator` iç model; vergi politikası/wire alanları onaylanmış değil.

**Sıra ve yetki.** [#161](https://github.com/kemallaydn/fac-pos-backend/issues/161); [#207](https://github.com/kemallaydn/fac-pos-backend/issues/207); [#107](https://github.com/kemallaydn/fac-pos-backend/issues/107); [#108](https://github.com/kemallaydn/fac-pos-backend/issues/108). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Golden fixtures test half ties, weighted rational units, discount allocation reconciliation, mixed VAT, zero/overflow/minor precision, negative correction separately; specify approval owner, policy version and eligible scope. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-106"></a>

## [#106](https://github.com/kemallaydn/fac-pos-backend/issues/106) LEG-036 [PRICE]: Sunucu imzalı kanonik satış teklifi

**Amaç ve iş kuralları.** Separate digest-bound archive from signed issuer authentication. Quote inputs include authoritative price/tax/stock metadata, merchant/store/terminal/actor, draft version and expiry; line identity is quote ID plus digest plus ordinal. No signing/production endpoint enabled in this brief.

**Kod ve kaynak kanıtı.** `pricing` alanında önce `src/main/java/com/fac/pos/pricing/model/CanonicalSaleQuote.java`, `src/main/java/com/fac/pos/pricing/service/SaleQuoteArchive.java`, `docs/CANONICAL_SALE_QUOTE_V1.md`, `docs/SALE_QUOTE_ARCHIVE_V1.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/screens/SalesMain/TotalPriceItem.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/screens/SalesMain/TotalPriceItem.js); ledger sınıfı `N`, kapı `quote-authority`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V8__sale_idempotency_reservations.sql`, `V20__canonical_sale_quote_storage.sql`, `V37__internal_price_draft_master.sql`, `V38__internal_price_review_proposals.sql`, `V42__price_evidence_exact_claim_identity.sql`, `V43__price_evidence_exact_proposal_version.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. İç `CanonicalSaleQuote.Scope`, `DraftRef`, `PricedLine`, `LineReference`; dış sağlayıcı model/endpoint **AÇIK**.

**Sıra ve yetki.** [#103](https://github.com/kemallaydn/fac-pos-backend/issues/103); [#105](https://github.com/kemallaydn/fac-pos-backend/issues/105); [#159](https://github.com/kemallaydn/fac-pos-backend/issues/159); [#207](https://github.com/kemallaydn/fac-pos-backend/issues/207); [#145](https://github.com/kemallaydn/fac-pos-backend/issues/145). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Reject untrusted issuer even if signature verifies, stale policy, unknown unit, cross-draft and modified bytes, repeated one-time reservation and same-barcode split with distinct ordinals retained. Validate rollover/revocation and exact durable source before authority. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-107"></a>

## [#107](https://github.com/kemallaydn/fac-pos-backend/issues/107) LEG-037 [PRICE]: Satır bazında kampanya indirimi hesaplama

**Amaç ve iş kuralları.** Characterize legacy GetInLineOffers with sanctioned fixture and determine whether its returned promotion attaches to exact quote line ordinal. Document line eligibility, unit rounding, cancellation and priority; approval needed for stacking and tax order. No legacy fallback API or client-supplied discount authority.

**Kod ve kaynak kanıtı.** `campaign and pricing` alanında önce `src/main/java/com/fac/pos/pricing/model/QuoteAmountCalculator.java`, `docs/QUOTE_AMOUNT_CALCULATOR_V1.md`, `docs/legacy-parity/BEHAVIOR_AND_CONTRACTS.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/OffersApi.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/OffersApi.js); ledger sınıfı `N`, kapı `verified-offer`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V20__canonical_sale_quote_storage.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#103](https://github.com/kemallaydn/fac-pos-backend/issues/103); [#105](https://github.com/kemallaydn/fac-pos-backend/issues/105); [#106](https://github.com/kemallaydn/fac-pos-backend/issues/106). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Cover same barcode two line prices, ineligible quantity, expired promo, order nondeterminism, partial return and discount/VAT reconciliation. Changed line must invalidate stale quote rather than carry promo across scope. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-108"></a>

## [#108](https://github.com/kemallaydn/fac-pos-backend/issues/108) LEG-038 [PRICE]: Sepet geneli kampanya indirimi hesaplama

**Amaç ve iş kuralları.** Characterize GetTransactionOffers as basket-level discount. Approve deterministic allocation across eligible line ordinals and remainder handling under mixed VAT; preserve pre-discount, allocation and payable bounds. No first-line or proportional rule assumed authoritative.

**Kod ve kaynak kanıtı.** `campaign and pricing` alanında önce `src/main/java/com/fac/pos/pricing/model/QuoteAmountCalculator.java`, `src/main/java/com/fac/pos/pricing/model/CanonicalSaleQuote.java`, `docs/CANONICAL_SALE_QUOTE_V1.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/OffersApi.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/OffersApi.js); ledger sınıfı `N`, kapı `verified-offer`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V20__canonical_sale_quote_storage.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#105](https://github.com/kemallaydn/fac-pos-backend/issues/105); [#107](https://github.com/kemallaydn/fac-pos-backend/issues/107); [#106](https://github.com/kemallaydn/fac-pos-backend/issues/106). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Verify basket-wide voucher with excluded line, zero/negative candidate, split VAT and residual cent, insertion-order independence where policy requires it, and exact total allocation after cancel/return. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-109"></a>

## [#109](https://github.com/kemallaydn/fac-pos-backend/issues/109) LEG-039 [PRICE]: Ödeme yöntemi temelli kampanya hesaplama

**Amaç ve iş kuralları.** Payment promotion is a new quote evidence decision for a verified configured tender, not proof that tender has already charged. Define requote on selection or split changes; conflicting campaign precedence remains OPEN. No initial automatic payment allowed.

**Kod ve kaynak kanıtı.** `campaign and pricing` alanında önce `src/main/java/com/fac/pos/sales/model/SplitTender.java`, `docs/SPLIT_TENDER_V1.md`, `docs/legacy-parity/BEHAVIOR_AND_CONTRACTS.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/OffersApi.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/OffersApi.js); ledger sınıfı `N`, kapı `verified-offer`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V20__canonical_sale_quote_storage.sql`, `V21__split_tender_event_journal.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#108](https://github.com/kemallaydn/fac-pos-backend/issues/108); [#111](https://github.com/kemallaydn/fac-pos-backend/issues/111); [#112](https://github.com/kemallaydn/fac-pos-backend/issues/112); [#106](https://github.com/kemallaydn/fac-pos-backend/issues/106). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Cover method A→B, revoked method, split re-evaluation, promotion expiry and a stale provider result after draft edit; ensure no payment while quote vs method diverge. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-110"></a>

## [#110](https://github.com/kemallaydn/fac-pos-backend/issues/110) LEG-042 [PRICE]: Puan ve kupon kampanya ön koşulu ve geçersizleme

**Amaç ve iş kuralları.** Tie points/coupon eligibility and any preauthorization to stable operation, verified customer scope, exact quote version and reviewed expiration. Separate eligibility read from hold/spend/release; define invalidation on basket/member changes before dispatch.

**Kod ve kaynak kanıtı.** `campaign and loyalty` alanında önce `src/main/java/com/fac/pos/pricing/model/CanonicalSaleQuote.java`, `docs/legacy-parity/BEHAVIOR_AND_CONTRACTS.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/OffersApi.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/OffersApi.js); ledger sınıfı `N`, kapı `verified-offer`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V20__canonical_sale_quote_storage.sql`, `V21__split_tender_event_journal.sql`, `V26__refund_event_journal.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#107](https://github.com/kemallaydn/fac-pos-backend/issues/107); [#108](https://github.com/kemallaydn/fac-pos-backend/issues/108); [#119](https://github.com/kemallaydn/fac-pos-backend/issues/119); [#120](https://github.com/kemallaydn/fac-pos-backend/issues/120). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Test coupon + points conflict, duplicate admission, expiry after quote, out-of-order provider callback, member swap and lost release; no stale chain reuse or silent spend without independent proof. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-159"></a>

## [#159](https://github.com/kemallaydn/fac-pos-backend/issues/159) POS-PRICE-004: Tekil barkod taslağından çoklu fiyatlı satış satırına güvenli eşleme

**Amaç ve iş kuralları.** Existing exact quote ordinal and pure conservation/witness foundations do not permit archive to accept price splits. Preserve current strict positional write check until authoritative split conditions and witnessed ordered allocation are approved for fixed/weighted units, VAT, lots and scope.

**Kod ve kaynak kanıtı.** `quote allocation` alanında önce `src/main/java/com/fac/pos/pricing/service/SaleQuoteArchive.java`, `src/main/java/com/fac/pos/pricing/model/CanonicalSaleQuote.java`, `src/main/java/com/fac/pos/pricing/model/DraftQuoteQuantityConservation.java`, `src/main/java/com/fac/pos/pricing/model/DraftQuoteLineAllocationWitness.java` dosyalarını kontrol et. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V16__nonmonetary_identity_drafts.sql`, `V20__canonical_sale_quote_storage.sql`, `V27__item_refund_allocations.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Dahili draft kimliğiyle quote `PricedLine` eşleşmesi; yeni multi-price wire sözleşmesi **AÇIK**.

**Sıra ve yetki.** [#103](https://github.com/kemallaydn/fac-pos-backend/issues/103); [#105](https://github.com/kemallaydn/fac-pos-backend/issues/105); [#161](https://github.com/kemallaydn/fac-pos-backend/issues/161); [#207](https://github.com/kemallaydn/fac-pos-backend/issues/207); [#106](https://github.com/kemallaydn/fac-pos-backend/issues/106) and [#130](https://github.com/kemallaydn/fac-pos-backend/issues/130) consume. Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Distinguish legitimate two prices for same barcode from missing/excess or mismatched units. Require exact total conservation, draft version and authorized actor, row ordinal identity, PG transaction rollback/race and refund replay evidence; no endpoint/activation. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-160"></a>

## [#160](https://github.com/kemallaydn/fac-pos-backend/issues/160) POS-PRICE-005: Legacy stockPriceNo ve HOPI fiyat 7 önceliği doğrulama sözleşmesi

**Amaç ve iş kuralları.** Legacy HOPI price 7→stockPriceNo→first row is observed only. Prove approved match/maturity policy, authorized customer proof, scoped merchant/store/terminal and seller/source version; legacy zero is not a valid free offer. No current sellable route.

**Kod ve kaynak kanıtı.** `price list precedence` alanında önce `docs/POS_PRICE_007_LEGACY_PRICE_LIST_PRECEDENCE.md`, `src/main/java/com/fac/pos/pricing/model/CanonicalSaleQuote.java`, `docs/POS_PRICE_002_EXACT_MINOR_UNIT_BOUNDARY.md` dosyalarını kontrol et. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V36__internal_catalog_identity_master.sql`, `V37__internal_price_draft_master.sql`, `V38__internal_price_review_proposals.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#97](https://github.com/kemallaydn/fac-pos-backend/issues/97); [#103](https://github.com/kemallaydn/fac-pos-backend/issues/103) (parent; coordinated, not a dependency cycle); [#105](https://github.com/kemallaydn/fac-pos-backend/issues/105); [#121](https://github.com/kemallaydn/fac-pos-backend/issues/121) for accepted customer context. Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Sanitized fixtures for 7 matched/missing, typed stockPriceNo absent/null/string, overlapping lists, duplicate number, timeout, wrong seller, currency exponent and explicit free decision. Never infer authorization from UI flag. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-161"></a>

## [#161](https://github.com/kemallaydn/fac-pos-backend/issues/161) POS-CAT-006: Eski POS birim çarpanı/böleni ve tartılı ürün semantiği

**Amaç ve iş kuralları.** Legacy AD/default and assignment within legacy factor expressions are observations, not valid canonical unit facts. Define reviewed base unit, exact rational numerator/denominator, weight/encoded barcode and granularity with real evidence; current exact ratio is proposed only.

**Kod ve kaynak kanıtı.** `quantities and weights` alanında önce `docs/POS_CAT_007_PROPOSED_EXACT_UNIT_RATIO.md`, `docs/POS_CAT_008_PROPOSED_RATIONAL_CONSERVATION.md`, `docs/POS_CAT_009_PROPOSED_UNIT_TAGGED_CONSERVATION.md`, `src/main/java/com/fac/pos/pricing/model/DraftQuoteLineAllocationWitness.java` dosyalarını kontrol et. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V44__internal_unit_definition_proposals.sql`, `V45__unverified_unit_conversion_candidates.sql`, `V46__unit_conversion_reduced_ratio_integrity.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#97](https://github.com/kemallaydn/fac-pos-backend/issues/97); [#207](https://github.com/kemallaydn/fac-pos-backend/issues/207); [#105](https://github.com/kemallaydn/fac-pos-backend/issues/105)/[#159](https://github.com/kemallaydn/fac-pos-backend/issues/159) consume; mobile physical scale acceptance. Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Reject zero/missing/negative divisor and unit mismatch; test mixed units, 1/1000, overflow and immutable unit history. Verify physical scanner and scale output and compatible fiscal rounding separately. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-207"></a>

## [#207](https://github.com/kemallaydn/fac-pos-backend/issues/207) POS-ARCH-003: resmî imzacı anahtar sahipliği ve yasal fiyat politikası onayı dış bağımlılığı

**Amaç ve iş kuralları.** Candidate integrity and Ed25519 signature math do not authenticate commercial/regulatory issuer. Obtain independently vetted issuer/key chain, grants, separate evidence reviewer, scope/time/purpose/admission rules and protected key rotation/revocation; tie verified source to immutable claim/evidence version. No deployment or runtime flag changes.

**Kod ve kaynak kanıtı.** `issuer policy evidence` alanında önce `docs/POS_ARCH_003_B18E2B_ISSUER_CANDIDATE_POLICY.md`, `docs/POS_ARCH_003_B18E2C_V42_EXACT_CLAIM_IDENTITY.md`, `docs/POS_ARCH_003_B18E2D_V43_PROPOSAL_EVIDENCE_VERSION.md` dosyalarını kontrol et. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V37__internal_price_draft_master.sql`, `V38__internal_price_review_proposals.sql`, `V39__internal_price_policy_evidence_submissions.sql`, `V40__internal_price_policy_integrity_findings.sql`, `V41__internal_price_policy_evidence_encrypted_vault.sql`, `V42__price_evidence_exact_claim_identity.sql`, `V43__price_evidence_exact_proposal_version.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. V37–V43 aday/evidence sınırları, harici issuer onay API’si veya satış izni değildir.

**Sıra ve yetki.** [#32](https://github.com/kemallaydn/fac-pos-backend/issues/32) is release consumer, no cycle; [#103](https://github.com/kemallaydn/fac-pos-backend/issues/103)/[#105](https://github.com/kemallaydn/fac-pos-backend/issues/105)/[#106](https://github.com/kemallaydn/fac-pos-backend/issues/106)/[#159](https://github.com/kemallaydn/fac-pos-backend/issues/159) consume; legal/merchant independently approved evidence. Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Missing external approval, caller-provided key with valid signature, wrong merchant/category/version, stale/rotated/revoked key, conflict or expired review must stay UNVERIFIED. Real evidence plus separate competent accounting and legal sign-off, not CI by itself. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.
