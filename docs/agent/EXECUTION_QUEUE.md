# Current execution queue and issue implementation standard

Snapshot 2026-12-17; live issues and code supersede this list. Partner: https://github.com/kemallaydn/fac-pos-mobile/blob/main/docs/agent/EXECUTION_QUEUE.md.

## Priority and boundaries
1. P0 internal catalog, unit identity, authorized pricing and stock evidence. Backend #178 is closed; read its landed implementation, not its old open status. Keep backend #207 and any outstanding mobile #327 acceptance scoped to the actual evidence; internal identity and candidates are not certified live inventory or sale authority.
2. P0 safe basket and draft lifecycle, scope and restart recovery; server owns price/tax/stock and transaction decisions. No client guesses or automatic payment retry.
3. P1 sale/payment/refund/fiscal and device acceptance only after explicit applicable authority, verified contracts and hardware. Keep default-off gates closed; external ERP/PMS/HYBRID sourcing withdrawn 2026-12-05.
4. P1 responsive cashier UX, accessibility and physical device/staging evidence; P2 measured performance and release readiness. Priorities are planning guidance, not approval to activate financial features.

## Technical briefs and dependencies

Open the [62 issue briefs](issues/README.md), [cross-repo dependency map](CROSS_REPO_DEPENDENCIES.md) and [approved vs historical decisions](DECISION_INDEX.md). The source baseline and current issue lists outrank a dated brief. Design proposals and fixture results are not release authority.

## Mandatory per-issue implementation brief (before coding)
Record in issue or linked session: exact issue ID and objective; current source paths and merged PR evidence; observed legacy behavior (pinned source), approved vs proposed rules; actors, merchant/store/terminal scope; inputs, outputs, state transitions, errors and invariants; backend/mobile ownership and dependency order; API request/response/status compatibility; schema/index/transaction/idempotency impact or explicit none; UI loading/empty/denied/error/unknown/restart states; unit, integration, race, authorization and rollback tests; device/provider/staging gates; explicit non-goals and acceptance checklist. Never invent unconfirmed business rules. If blocked, record missing evidence and move to an independent issue. Partial PR uses Refs, not Closes. Close only after all issue-specific acceptance is proven.

## Navigation
Read root AGENTS.md, AI_HANDOFF.md, SESSION_STATE.md, ARCHITECTURE.md, BUSINESS_RULES.md, API_CONTRACTS.md, IMPLEMENTATION_PLAN.md and docs/legacy-parity/FEATURE_MATRIX.md. Use main links for current docs, pinned commits only for historical evidence. PROJECT_STATUS.md is historical; newest entries first. For large histories use feature ID search, then inspect source and CI. Update root snapshot at stable milestones, not every parallel branch. Documentation-only direct main exception on 2026-12-17 was explicitly authorized; normal code changes still require exact-head CI.

## Open issue inventory (62 returned)
- [CI OPS: POS self-hosted macOS runners stuck at Set up job (backend + mobile)](https://github.com/kemallaydn/fac-pos-backend/issues/259)
- [POS-ARCH-003: resmî imzacı anahtar sahipliği ve yasal fiyat politikası onayı dış bağımlılığı](https://github.com/kemallaydn/fac-pos-backend/issues/207)
- [POS-CAT-006: Eski POS birim çarpanı/böleni ve tartılı ürün semantiği](https://github.com/kemallaydn/fac-pos-backend/issues/161)
- [POS-PRICE-005: Legacy stockPriceNo ve HOPI fiyat 7 önceliği doğrulama sözleşmesi](https://github.com/kemallaydn/fac-pos-backend/issues/160)
- [POS-PRICE-004: Tekil barkod taslağından çoklu fiyatlı satış satırına güvenli eşleme](https://github.com/kemallaydn/fac-pos-backend/issues/159)
- [LEG-EPIC: legacy kaynak kapsamını tüketen ayrıntılı audit ve sağlayıcı sözleşmeleri](https://github.com/kemallaydn/fac-pos-backend/issues/148)
- [LEG-145 [OPER]: Legacy ödeme türü ve tutar edge-case golden fixture seti](https://github.com/kemallaydn/fac-pos-backend/issues/147)
- [LEG-143 [OPER]: Ödeme/fiş/TMS izleme correlation-id modeli](https://github.com/kemallaydn/fac-pos-backend/issues/146)
- [LEG-141 [OPER]: İşlem başlatma tekillik ve aynı UUID koruması](https://github.com/kemallaydn/fac-pos-backend/issues/145)
- [LEG-140 [OPER]: Kaynak bazlı rate limit timeout ve iptal politikası](https://github.com/kemallaydn/fac-pos-backend/issues/144)
- [LEG-138 [OPER]: Kişisel/finansal veri maskeleme ve denetim log sözleşmesi](https://github.com/kemallaydn/fac-pos-backend/issues/143)
- [LEG-128 [DEVICE]: Native slip printer ve kesinti sonrası sonucu sorgulama](https://github.com/kemallaydn/fac-pos-backend/issues/142)
- [LEG-122 [DEVICE]: Android DBModule yerel katalog ve izin köprüsü](https://github.com/kemallaydn/fac-pos-backend/issues/141)
- [LEG-119 [ADVANCE]: Avans/çekme muhasebe kayıt sözleşmesi](https://github.com/kemallaydn/fac-pos-backend/issues/140)
- [LEG-115 [COLLECT]: Tahsilat commit veya release tutarlılığı](https://github.com/kemallaydn/fac-pos-backend/issues/139)
- [LEG-114 [COLLECT]: Tahsilat getTransaction durum ve kapanış](https://github.com/kemallaydn/fac-pos-backend/issues/138)
- [LEG-110 [FISCAL]: Mali fiş idempotency ve imza-seri bütünlüğü](https://github.com/kemallaydn/fac-pos-backend/issues/137)
- [LEG-107 [FISCAL]: E-arşiv müşteri sorgu yöntemi ve e-fatura ayrımı](https://github.com/kemallaydn/fac-pos-backend/issues/136)
- [LEG-106 [FISCAL]: E-arşiv belge numarası ayırma ve iptal](https://github.com/kemallaydn/fac-pos-backend/issues/135)
- [LEG-105 [FISCAL]: Alıcı VKN ve TCKN kimlik doğrulama](https://github.com/kemallaydn/fac-pos-backend/issues/134)
- [LEG-102 [REPORT]: Rapor verisi ile satış-iade-iskonto mutabakatı](https://github.com/kemallaydn/fac-pos-backend/issues/133)
- [LEG-097 [REPORT]: TMS getDailyClosureReport X-Z sözleşmesi](https://github.com/kemallaydn/fac-pos-backend/issues/132)
- [LEG-094 [REFUND]: Üçüncü taraf ödemelerde iade ve provizyon release](https://github.com/kemallaydn/fac-pos-backend/issues/131)
- [LEG-091 [REFUND]: Kısmi/tam iade ve item eşleme politikası](https://github.com/kemallaydn/fac-pos-backend/issues/130)
- [LEG-090 [REFUND]: Orijinal ödeme yöntemine göre iade tutar kapasitesi](https://github.com/kemallaydn/fac-pos-backend/issues/129)
- [LEG-088 [REFUND]: Manuel iade uygunluk servis zarfı](https://github.com/kemallaydn/fac-pos-backend/issues/128)
- [LEG-081 [CUSTOMER]: Müşteri ekleme yetkili servis adaptörü](https://github.com/kemallaydn/fac-pos-backend/issues/127)
- [LEG-080 [CUSTOMER]: KVKK açık rıza server OTP ve audit](https://github.com/kemallaydn/fac-pos-backend/issues/126)
- [LEG-071 [LOYALTY]: TomPay/EasyBO işlem açma kilitleme ve tamamlama](https://github.com/kemallaydn/fac-pos-backend/issues/125)
- [LEG-070 [LOYALTY]: FastPay başlatma durum ve iptal akışı](https://github.com/kemallaydn/fac-pos-backend/issues/124)
- [LEG-069 [LOYALTY]: Promni puan provizyonu ve harcama](https://github.com/kemallaydn/fac-pos-backend/issues/123)
- [LEG-068 [LOYALTY]: HopiPay başlatma durum iptal ve bitirme](https://github.com/kemallaydn/fac-pos-backend/issues/122)
- [LEG-067 [LOYALTY]: Hopi puan provizyonu ve harcama](https://github.com/kemallaydn/fac-pos-backend/issues/121)
- [LEG-066 [LOYALTY]: Puan harcama ve tekil provizyon kayıtları](https://github.com/kemallaydn/fac-pos-backend/issues/120)
- [LEG-065 [LOYALTY]: Hediye çeki provizyon alma ve serbest bırakma](https://github.com/kemallaydn/fac-pos-backend/issues/119)
- [LEG-059 [PAY]: Satış ödeme fiş mutabakatı ve yanlış tekrar önleme](https://github.com/kemallaydn/fac-pos-backend/issues/118)
- [LEG-058 [PAY]: TMS beginTransaction kayıt ve yanıt durumu](https://github.com/kemallaydn/fac-pos-backend/issues/117)
- [LEG-056 [PAY]: Ödeme oturumunu sonlandırma](https://github.com/kemallaydn/fac-pos-backend/issues/116)
- [LEG-055 [PAY]: Ödeme iptali ve VOID-REFUND ayrımı](https://github.com/kemallaydn/fac-pos-backend/issues/115)
- [LEG-054 [PAY]: Ödeme durum sorgusu ve belirsiz sonuç HOLD](https://github.com/kemallaydn/fac-pos-backend/issues/114)
- [LEG-053 [PAY]: Ödeme başlatma isteği ve response decode](https://github.com/kemallaydn/fac-pos-backend/issues/113)
- [LEG-052 [PAY]: Ödeme türü konfigürasyon kodu ve mapping](https://github.com/kemallaydn/fac-pos-backend/issues/112)
- [LEG-051 [PAY]: Ürüne göre yasak ödeme yöntemi kuralı](https://github.com/kemallaydn/fac-pos-backend/issues/111)
- [LEG-042 [PRICE]: Puan ve kupon kampanya ön koşulu ve geçersizleme](https://github.com/kemallaydn/fac-pos-backend/issues/110)
- [LEG-039 [PRICE]: Ödeme yöntemi temelli kampanya hesaplama](https://github.com/kemallaydn/fac-pos-backend/issues/109)
- [LEG-038 [PRICE]: Sepet geneli kampanya indirimi hesaplama](https://github.com/kemallaydn/fac-pos-backend/issues/108)
- [LEG-037 [PRICE]: Satır bazında kampanya indirimi hesaplama](https://github.com/kemallaydn/fac-pos-backend/issues/107)
- [LEG-036 [PRICE]: Sunucu imzalı kanonik satış teklifi](https://github.com/kemallaydn/fac-pos-backend/issues/106)
- [LEG-035 [PRICE]: Brüt/net/vergi ve yuvarlama paritesi](https://github.com/kemallaydn/fac-pos-backend/issues/105)
- [LEG-033 [PRICE]: Doğrulanmış mağaza-bağımlı fiyat okuma](https://github.com/kemallaydn/fac-pos-backend/issues/103)
- [LEG-031 [BASKET]: Satış satırlarını TMS kaydına dönüştürme kontratı](https://github.com/kemallaydn/fac-pos-backend/issues/102)
- [LEG-018 [CAT]: Ürün listesi yinelenen barkod ve limit davranışı](https://github.com/kemallaydn/fac-pos-backend/issues/101)
- [LEG-016 [CAT]: Ürün kategori listesini sunucu üzerinden alma](https://github.com/kemallaydn/fac-pos-backend/issues/100)
- [LEG-015 [CAT]: Native DB çevrimdışı stok/ürün okuma adaptörü](https://github.com/kemallaydn/fac-pos-backend/issues/99)
- [LEG-012 [CAT]: Ürün açıklaması ile arama ve sayfalama](https://github.com/kemallaydn/fac-pos-backend/issues/98)
- [LEG-011 [CAT]: PMS getItem kaynak ve hata zarfı sözleşmesi](https://github.com/kemallaydn/fac-pos-backend/issues/97)
- [LEG-008 [AUTH]: Yetkili mağaza listesi ve yapılandırma eşleme sözleşmesi](https://github.com/kemallaydn/fac-pos-backend/issues/96)
- [LEG-005 [AUTH]: Cihaz lisans doğrulaması ve güvenli attestation](https://github.com/kemallaydn/fac-pos-backend/issues/95)
- [LEG-003 [AUTH]: Yönetici yetki yükseltme ve ayrı onay sınırı](https://github.com/kemallaydn/fac-pos-backend/issues/94)
- [LEG-002 [AUTH]: Legacy kullanıcı giriş yanıtı karakterizasyonu](https://github.com/kemallaydn/fac-pos-backend/issues/93)
- [POS-REVIEW: post-merge security, CI and production release gates](https://github.com/kemallaydn/fac-pos-backend/issues/32)
- [POS-INT-001: Legacy API sözleşmeleri ve güvenli örnek cevaplar](https://github.com/kemallaydn/fac-pos-backend/issues/2)
