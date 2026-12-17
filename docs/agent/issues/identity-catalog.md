# Backend issue brief’leri: Kimlik, terminal ve katalog

> Backend main `36bb14a517f2e0b0d4bd6d380457cc8593a789ba`, 17 Aralık 2026 açık issue ve kaynak denetimi. Brief tamamlanmış iş, canlı sözleşme veya üretim izni değildir.

[Envanter](README.md) · [Kararlar](../DECISION_INDEX.md) · [Çapraz depo sırası](../CROSS_REPO_DEPENDENCIES.md)

<a id="issue-93"></a>

## [#93](https://github.com/kemallaydn/fac-pos-backend/issues/93) LEG-002 [AUTH]: Legacy kullanıcı giriş yanıtı karakterizasyonu

**Amaç ve iş kuralları.** Compare legacy getUser success and error shapes to the published identity-login dependency and existing /api/v1/auth/password-login. Preserve modern token and scope contract; record which legacy fields are discarded or need typed modern mapping. No shared-library changes or new DB fields by default.

**Kod ve kaynak kanıtı.** `identity` alanında önce `src/main/java/com/fac/pos/identity/controller/PosPasswordSessionController.java`, `src/main/java/com/fac/pos/authorization/service/PosAuthorizationService.java`, `docs/IDENTITY_LOGIN_INTEGRATION.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/Login.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/Login.js); ledger sınıfı `P`, kapı `verified-identity`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V1__pos_tenant_store_terminal.sql`, `V2__identity_login_v1_schema.sql`, `V15__pos_login_attempt_throttle.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Mevcut `POST /api/v1/auth/password-login`; `PosPasswordLoginRequest` ve `PosPasswordLoginResponse`. Yeni URL onaylanmaz.

**Sıra ve yetki.** [#96](https://github.com/kemallaydn/fac-pos-backend/issues/96); mobile LEG-001. Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Valid identity lacking POS assignment, suspended operator, expired identity, malformed envelope and revocation fail without exposing credentials. Verify 401 versus role/store denial at actual entrypoint; do not treat source fixtures as identity-provider staging. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-94"></a>

## [#94](https://github.com/kemallaydn/fac-pos-backend/issues/94) LEG-003 [AUTH]: Yönetici yetki yükseltme ve ayrı onay sınırı

**Amaç ve iş kuralları.** Separate authentication, current store permission, and action-specific independent approval. Compare existing POS role and financial review boundaries; do not repurpose terminal/operator login as elevation or extend financial endpoints without approval.

**Kod ve kaynak kanıtı.** `identity` alanında önce `src/main/java/com/fac/pos/authorization/service/PosAuthorizationService.java`, `docs/FINANCIAL_ACTION_APPROVAL_V1.md`, `docs/POS_OPERATOR_PROVISIONING_V1.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/Login.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/Login.js); ledger sınıfı `P`, kapı `reviewed-rbac`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V1__pos_tenant_store_terminal.sql`, `V3__pos_audit_events.sql`, `V30__financial_action_approvals.sql`, `V31__financial_action_review_details.sql`, `V32__financial_action_rejections.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Mevcut servis sınırı `requireStorePermission`; terminal için `requireActiveTerminalForSale`. Ayrı onay bearer/rol yükseltme değildir.

**Sıra ve yetki.** [#93](https://github.com/kemallaydn/fac-pos-backend/issues/93); [#96](https://github.com/kemallaydn/fac-pos-backend/issues/96); [#143](https://github.com/kemallaydn/fac-pos-backend/issues/143). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Cover revoked role between preparation and use, foreign store, same actor attempting self-approval, scope/action mismatch, expiry and one-use; prove no approval write or action when authorization is denied. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-95"></a>

## [#95](https://github.com/kemallaydn/fac-pos-backend/issues/95) LEG-005 [AUTH]: Cihaz lisans doğrulaması ve güvenli attestation

**Amaç ve iş kuralları.** Separate current terminal activation/proof foundation from approved vendor license and hardware evidence. Document challenge/key binding, audience/store/terminal context, expiry/revocation, and approved credential ownership; do not log keys or infer attestation from a registered ID.

**Kod ve kaynak kanıtı.** `identity and terminal` alanında önce `src/main/java/com/fac/pos/terminal/service/TerminalActivationService.java`, `docs/TERMINAL_PROOF_PROTOCOL_V1.md`, `docs/DEVICE_KEY_TRUST_V1.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/screens/Verification/index.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/screens/Verification/index.js); ledger sınıfı `B`, kapı `vendor-licence`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V4__terminal_enrollment_proofs.sql`, `V5__terminal_trusted_device_keys.sql`, `V6__terminal_credential_revocation_outbox.sql`, `V7__terminal_activation_evidence.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. `TerminalActivationService` ve terminal proof mevcut; vendor lisans endpoint/model **AÇIK**.

**Sıra ve yetki.** [#93](https://github.com/kemallaydn/fac-pos-backend/issues/93); [#96](https://github.com/kemallaydn/fac-pos-backend/issues/96); mobile LEG-004. Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Cover wrong audience or terminal, replay, expired or rotated key, clock tolerance and missing attestation. Real activation requires approved hardware/vendor test; failure stays untrusted, not offline override. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-96"></a>

## [#96](https://github.com/kemallaydn/fac-pos-backend/issues/96) LEG-008 [AUTH]: Yetkili mağaza listesi ve yapılandırma eşleme sözleşmesi

**Amaç ve iş kuralları.** Map old getStoresMobile output only to scoped active assignment/session and trusted current terminal, not client-supplied provider store numbers. Verify current store list transport before deciding any API change; no cross-tenant enumeration or missing-config fallback.

**Kod ve kaynak kanıtı.** `identity and terminal` alanında önce `src/main/java/com/fac/pos/authorization/service/PosAuthorizationService.java`, `docs/POS_TERMINAL_SELECTION_V1.md`, `docs/POS_OPERATOR_ROSTER_V1.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/ConfigService.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/ConfigService.js); ledger sınıfı `P`, kapı `verified-contract`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V1__pos_tenant_store_terminal.sql`, `V4__terminal_enrollment_proofs.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. `AuthorizedStore(userId, merchantId, storeId, role)` iç servis tipi; public response değil.

**Sıra ve yetki.** [#93](https://github.com/kemallaydn/fac-pos-backend/issues/93); [#95](https://github.com/kemallaydn/fac-pos-backend/issues/95); [#94](https://github.com/kemallaydn/fac-pos-backend/issues/94). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Test zero/multiple stores, inactive assignment, duplicate display names with distinct IDs, selection revoked during request, cached selection after restart, merchant mismatch and no legacy internal IDs in response. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-97"></a>

## [#97](https://github.com/kemallaydn/fac-pos-backend/issues/97) LEG-011 [CAT]: PMS getItem kaynak ve hata zarfı sözleşmesi

**Amaç ve iş kuralları.** Current /api/v1/catalog/items/lookup yields identity-only FOUND/NOT_FOUND/UNKNOWN; capability and transport are default-off where applicable. An OBSERVED legacy getItem envelope does not establish provider status semantics or price, stock, tax authority. Preserve scope on IDs and request mapping.

**Kod ve kaynak kanıtı.** `catalog` alanında önce `src/main/java/com/fac/pos/catalog/service/PmsCatalogLookupService.java`, `src/main/java/com/fac/pos/catalog/controller/CatalogLookupController.java`, `docs/PMS_CATALOG_CONNECTOR.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/NetworkProxy.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/NetworkProxy.js); ledger sınıfı `P`, kapı `verified-provider`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V1__pos_tenant_store_terminal.sql`, `V36__internal_catalog_identity_master.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Mevcut `GET /api/v1/catalog/items/lookup` merchant/store/terminal UUID + `barcode`; `FOUND | NOT_FOUND | UNKNOWN` ve sadece kimlik alanları.

**Sıra ve yetki.** [#96](https://github.com/kemallaydn/fac-pos-backend/issues/96); [#144](https://github.com/kemallaydn/fac-pos-backend/issues/144); [#103](https://github.com/kemallaydn/fac-pos-backend/issues/103). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Assert exact leading-zero barcode, vetted provider found/not-found, malformed or timeout => UNKNOWN not 0-price or not-found, wrong store/terminal checked before adapter use, and no fallback to local fabricated price. No external PMS enablement. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-98"></a>

## [#98](https://github.com/kemallaydn/fac-pos-backend/issues/98) LEG-012 [CAT]: Ürün açıklaması ile arama ve sayfalama

**Amaç ve iş kuralları.** Separate privileged internal product admin list/search from the requested cashier description search; no inferred endpoint sharing. Specify approved normalization/collation, bounded pagination and stable tie-breaker against existing catalog identity; agree response with mobile before additions.

**Kod ve kaynak kanıtı.** `catalog` alanında önce `src/main/java/com/fac/pos/catalog/controller/InternalCatalogAdminController.java`, `src/main/java/com/fac/pos/catalog/service/InternalCatalogMasterService.java`, `docs/POS_ARCH_003_B13_INTERNAL_PRODUCT_LIST.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/ProductsApi.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/ProductsApi.js); ledger sınıfı `N`, kapı `verified-provider`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V36__internal_catalog_identity_master.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Mevcut gated `GET /api/v1/internal-catalog/products` yönetim sözleşmesi; kasiyer açıklama arama sözleşmesi **AÇIK**.

**Sıra ve yetki.** [#96](https://github.com/kemallaydn/fac-pos-backend/issues/96); [#100](https://github.com/kemallaydn/fac-pos-backend/issues/100); [#101](https://github.com/kemallaydn/fac-pos-backend/issues/101); [mobil #327](https://github.com/kemallaydn/fac-pos-mobile/issues/327); güncel statüyü kontrol et. Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Empty/single/limit+1 pages, equal description keys, repeated whitespace or Turkish characters, revoked assignment, foreign store and stale cursor. Mobile renders empty vs unavailable distinctly; do not copy live prices into search results. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-99"></a>

## [#99](https://github.com/kemallaydn/fac-pos-backend/issues/99) LEG-015 [CAT]: Native DB çevrimdışı stok/ürün okuma adaptörü

**Amaç ve iş kuralları.** Legacy Android DBModule offline browse is source evidence only; current server identity need not gain stock authority from a cache. Specify offline identity versus timestamped stock observations, freshness/provenance and sync conflict before any backend representation. Do not reintroduce withdrawn external/hybrid source.

**Kod ve kaynak kanıtı.** `catalog and device` alanında önce `src/main/java/com/fac/pos/catalog/port/PmsCatalogPort.java`, `docs/CATALOG_LEGACY_MAPPING.md`, `docs/POS_INTERNAL_CATALOG_DELIVERY.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/NetworkProxy.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/NetworkProxy.js); ledger sınıfı `B`, kapı `vendor-sdk`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V36__internal_catalog_identity_master.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#97](https://github.com/kemallaydn/fac-pos-backend/issues/97); [#101](https://github.com/kemallaydn/fac-pos-backend/issues/101); [#141](https://github.com/kemallaydn/fac-pos-backend/issues/141). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Test no native module/permission, device restart, stale or mismatched store cache, terminal reassignment and partially loaded database; preserve typed unavailable rather than fabricating stock, price or a default unit. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-100"></a>

## [#100](https://github.com/kemallaydn/fac-pos-backend/issues/100) LEG-016 [CAT]: Ürün kategori listesini sunucu üzerinden alma

**Amaç ve iş kuralları.** Separate default-off PROPOSED_UNVERIFIED category evidence from published cashier categories. Current review/preflight/receipt schemas are not publication contracts. Decide category scope, ordering, nullability, lineage and role visibility; no catalog publication in this ticket without owner approval.

**Kod ve kaynak kanıtı.** `catalog` alanında önce `src/main/java/com/fac/pos/catalog/service/InternalCatalogMasterService.java`, `docs/POS_INTERNAL_CATALOG_DELIVERY.md`, `API_CONTRACTS.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/screens/Home/Small/index.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/screens/Home/Small/index.js); ledger sınıfı `N`, kapı `verified-catalog`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V48__internal_product_category_proposals.sql`, `V52__category_proposal_product_history_index.sql`, `V53__internal_category_owner_review_evidence.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Mevcut `GET /api/v1/internal-category-proposals/{categoryId}/reviews/readiness` ayrı iç operasyon; kategori yayını değildir.

**Sıra ve yetki.** [#96](https://github.com/kemallaydn/fac-pos-backend/issues/96); [#98](https://github.com/kemallaydn/fac-pos-backend/issues/98); mobile LEG-016/017 verify companion IDs. Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Verify applicant cannot approve their own review, cross-merchant category denied, no unavailable-to-empty fallback, stable paging and reasoned mapping of uncategorized products. Review replay/reads are not merchant approval. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-101"></a>

## [#101](https://github.com/kemallaydn/fac-pos-backend/issues/101) LEG-018 [CAT]: Ürün listesi yinelenen barkod ve limit davranışı

**Amaç ve iş kuralları.** Identify duplicate exact barcode aliases at catalog identity boundary only. Keep deterministic page order and distinguish list duplicate policy from legitimate same-barcode quote lines. Do not cast barcode to a number or collapse identity across merchants.

**Kod ve kaynak kanıtı.** `catalog` alanında önce `src/main/java/com/fac/pos/catalog/repository/InternalCatalogBarcodeRepository.java`, `docs/LEG_018_BOUNDED_ALIAS_PAGE_READ.md`, `docs/LEG_CAT_001_PRODUCT_LIST_BARCODE_ORDER.md` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/screens/Home/Small/index.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/screens/Home/Small/index.js); ledger sınıfı `N`, kapı `catalog-paging`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V36__internal_catalog_identity_master.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#98](https://github.com/kemallaydn/fac-pos-backend/issues/98); [#100](https://github.com/kemallaydn/fac-pos-backend/issues/100); [#159](https://github.com/kemallaydn/fac-pos-backend/issues/159). Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Multiple aliases, same description, leading-zero distinct barcodes, duplicates around page boundary, limit+1 and revoked scope. Verify stable no-repeat list and no mutation of pricing/refund lines. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.

<a id="issue-141"></a>

## [#141](https://github.com/kemallaydn/fac-pos-backend/issues/141) LEG-122 [DEVICE]: Android DBModule yerel katalog ve izin köprüsü

**Amaç ve iş kuralları.** Confirm native DBModule shape, supported Android versions and permission/device policy on mobile, then define server evidence for read-only cached identity. Stock, trusted quote and legal scale remain separate. Backend routing through local phone DB is not assumed.

**Kod ve kaynak kanıtı.** `Android device and catalog` alanında önce `docs/CATALOG_LEGACY_MAPPING.md`, `docs/POS_INTERNAL_CATALOG_DELIVERY.md`, `src/main/java/com/fac/pos/catalog/port/PmsCatalogPort.java` dosyalarını kontrol et. Donmuş LEG kanıtı: [`src/network/NetworkProxy.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/NetworkProxy.js); ledger sınıfı `B`, kapı `vendor-sdk`. Yeni sınıf/dosya adı gerekiyorsa onaylı kontrat ve mevcut paketten türet; burada olmayan adı varmış gibi kabul etme.

**Veri ve HTTP.** Mevcut ilişkili migrasyonlar: `V36__internal_catalog_identity_master.sql` (`src/main/resources/db/migration/`). Bunlar yeni şema gereksinimi/onayı değil; aynı scope ve ilişkileri gerçek kodda doğrula. Yeni endpoint/DTO/model onaylı değil; mevcut sınırı koru, eksik sağlayıcı alan ve durumlarını AÇIK olarak kaydet.

**Sıra ve yetki.** [#99](https://github.com/kemallaydn/fac-pos-backend/issues/99); [#95](https://github.com/kemallaydn/fac-pos-backend/issues/95); mobile LEG-122/scan lane verify applicable. Backend scope/kontrat ve fixture önce; gerekirse ardından mobil tüketim ve ayrı dış kabul. Merchant/store/terminal/actor veya ilgili kanıt yetkisi server’da; dar erişim ve varsayılan kapalı finansal sınırlar korunur.

**Hata, test ve kabul.** Permission denial, OS/device unavailable, incomplete copy, process restart and offline scope/revocation with no stale authority; use fixture and actual compatible device with synthetic catalog. Plan network fallback only under accepted source policy. Bu issue’ye gereken exact-head CI ve bağımsız kabul kanıtını bağla; belge veya sezgisel fixture tek başına issue kapatmaz.
