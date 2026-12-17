# FAC POS backend: yürürlükteki kararlar ve tarihsel kayıtlar

17 Aralık 2026 doğrulaması. Bu dizin yeni iş kuralı/onay değildir; çelişkide [AGENTS.md](../../AGENTS.md), yetkili karar ve güncel kaynak esas. Auth/provider/hardware kanıtları bağımsızdır.

| Durum | Karar veya sınır | Nereden doğrulanır? |
|---|---|---|
| Yürürlükte | Java 25, Spring Boot 4.1.2, Maven group ve package `com.fac.pos`, feature-first modular monolith. PostgreSQL 16, Flyway ve `ddl-auto=validate`. | [AGENTS](../../AGENTS.md), [mimari](../../ARCHITECTURE.md), `pom.xml` |
| Yürürlükte | POS, released identity-login starter tüketir; ortak repo değişmez. Verified identity, POS store/terminal yetkisi değildir. POS yetkileri servis ve veri sınırında. | [Kimlik entegrasyonu](../IDENTITY_LOGIN_INTEGRATION.md), [issue brief’leri](issues/identity-catalog.md) |
| Yürürlükte | INTERNAL ürün kimliği, fiyat taslakları ve stok adayları; doğrulanmamış kanıt satış/quote/stock/production yetkisi değildir. | [Dahili teslimat](../POS_INTERNAL_CATALOG_DELIVERY.md), [cross-repo](CROSS_REPO_DEPENDENCIES.md) |
| Geri çekildi | EXTERNAL ERP/PMS veya HYBRID kaynak değiştirme 5 Aralık 2026’da geri çekildi. Eski B3 planı ve Flyway geçmişi çalıştırılacak yol değildir. Salt-okunur legacy PMS kontrat incelemesi bu yolun geri açılması değil. | [Mimari karar](../../ARCHITECTURE.md), [uygulama planı dizini](../../IMPLEMENTATION_PLAN.md) |
| Aday, onaysız | Saf exact-unit/quote conservation, imza adayı, digest, internal fiyat önerisi veya stock hold hâlâ satışa hazır fiyat/kesin stok/verified issuer değildir. | [V43 exact evidence version](../POS_ARCH_003_B18E2D_V43_PROPOSAL_EVIDENCE_VERSION.md), [fiyat ve unit brief’leri](issues/pricing-offers.md) |
| Dış kanıt bekliyor | Yetkin işletme ve mali politika, bağımsız issuer/key provenance, sağlayıcı sözleşmesi, PSP/TMS/fiscal ve gerçek cihaz ile staging. Bunlar CI ile kendiliğinden açılmaz. | [Issuer #207](https://github.com/kemallaydn/fac-pos-backend/issues/207), [release #32](https://github.com/kemallaydn/fac-pos-backend/issues/32) |
| Tarihsel | `ARCHITECTURE.md` içindeki “no public endpoints yet” ve ilk rol/identity entegrasyon taslakları; `PROJECT_STATUS.md` eski test sayısı; kod, etkin flag, OpenAPI ve exact CI ile doğrula. | [API sözleşmeleri](../../API_CONTRACTS.md), [OpenAPI](../OPENAPI_V1_CONTRACT.md), [tarihsel durum](../../PROJECT_STATUS.md) |

## Yeni karar için

1. OBSERVED / PROPOSED / OPEN / APPROVED ayrımını yaz; kaynağı, sahibi, tarih ve kapsamı ekle.
2. Eski kararın neden değiştiğini, yürürlüğe giren karara bağlantıyı ve korunacak tarihsel kanıtı göster. Eski migration/checkpoint'i sessizce rewrite etme.
3. Başka AI başlamadan önce "ne geliştirilecek, hangi izinlerle, hangi testlerle, ne zaman kapanır" sorularını [issue brief’inde](issues/README.md) cevapla.
