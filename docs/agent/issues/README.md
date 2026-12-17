# FAC POS backend: 62 teknik issue brief’i

> Backend main `36bb14a517f2e0b0d4bd6d380457cc8593a789ba`, 17 Aralık 2026 açık issue ve kaynak denetimi. Brief tamamlanmış iş, canlı sözleşme veya üretim izni değildir.

Başlangıç: [AGENTS.md](../../../AGENTS.md) → [Execution queue](../EXECUTION_QUEUE.md) → bu sayfadan issue numarası. [Mobil yürütme kuyruğu](https://github.com/kemallaydn/fac-pos-mobile/blob/main/docs/agent/EXECUTION_QUEUE.md) · [Canlı backend issue listesi](https://github.com/kemallaydn/fac-pos-backend/issues?q=is%3Aissue+is%3Aopen) · [Çapraz depo sırası](../CROSS_REPO_DEPENDENCIES.md).

| Kapsam | Issue | Doğrudan brief |
|---|---:|---|
| [Kimlik, terminal ve katalog](identity-catalog.md) | 10 | [#93](identity-catalog.md#issue-93), [#94](identity-catalog.md#issue-94), [#95](identity-catalog.md#issue-95), [#96](identity-catalog.md#issue-96), [#97](identity-catalog.md#issue-97), [#98](identity-catalog.md#issue-98), [#99](identity-catalog.md#issue-99), [#100](identity-catalog.md#issue-100), [#101](identity-catalog.md#issue-101), [#141](identity-catalog.md#issue-141) |
| [Fiyat, ölçü, teklif ve kampanyalar](pricing-offers.md) | 11 | [#103](pricing-offers.md#issue-103), [#105](pricing-offers.md#issue-105), [#106](pricing-offers.md#issue-106), [#107](pricing-offers.md#issue-107), [#108](pricing-offers.md#issue-108), [#109](pricing-offers.md#issue-109), [#110](pricing-offers.md#issue-110), [#159](pricing-offers.md#issue-159), [#160](pricing-offers.md#issue-160), [#161](pricing-offers.md#issue-161), [#207](pricing-offers.md#issue-207) |
| [Ödeme, satış ve TMS](payment-sale.md) | 11 | [#102](payment-sale.md#issue-102), [#111](payment-sale.md#issue-111), [#112](payment-sale.md#issue-112), [#113](payment-sale.md#issue-113), [#114](payment-sale.md#issue-114), [#115](payment-sale.md#issue-115), [#116](payment-sale.md#issue-116), [#117](payment-sale.md#issue-117), [#118](payment-sale.md#issue-118), [#145](payment-sale.md#issue-145), [#147](payment-sale.md#issue-147) |
| [Sadakat, kupon ve tahsilat](loyalty-collections.md) | 10 | [#119](loyalty-collections.md#issue-119), [#120](loyalty-collections.md#issue-120), [#121](loyalty-collections.md#issue-121), [#122](loyalty-collections.md#issue-122), [#123](loyalty-collections.md#issue-123), [#124](loyalty-collections.md#issue-124), [#125](loyalty-collections.md#issue-125), [#138](loyalty-collections.md#issue-138), [#139](loyalty-collections.md#issue-139), [#140](loyalty-collections.md#issue-140) |
| [Müşteri, onay ve iade](customer-refund.md) | 6 | [#126](customer-refund.md#issue-126), [#127](customer-refund.md#issue-127), [#128](customer-refund.md#issue-128), [#129](customer-refund.md#issue-129), [#130](customer-refund.md#issue-130), [#131](customer-refund.md#issue-131) |
| [Mali belge, rapor ve yazıcı](fiscal-reporting.md) | 7 | [#132](fiscal-reporting.md#issue-132), [#133](fiscal-reporting.md#issue-133), [#134](fiscal-reporting.md#issue-134), [#135](fiscal-reporting.md#issue-135), [#136](fiscal-reporting.md#issue-136), [#137](fiscal-reporting.md#issue-137), [#142](fiscal-reporting.md#issue-142) |
| [CI, denetim ve sözleşme incelemesi](operations-audit.md) | 7 | [#2](operations-audit.md#issue-2), [#32](operations-audit.md#issue-32), [#143](operations-audit.md#issue-143), [#144](operations-audit.md#issue-144), [#146](operations-audit.md#issue-146), [#148](operations-audit.md#issue-148), [#259](operations-audit.md#issue-259) |

## Uygulama / kapanış

1. Issue durumunu ve sınırını canlı doğrula. 62 yalnız tarihli envanter; #178 kapalı, #207 ve dış kabul kapıları açık. Brief doldurmak geliştirme tamamlamak değildir.
2. Backend model/DTO/tablo/API veya onaylı kurallar bilinmiyorsa **AÇIK**. Pinned legacy kaynağı gözlem, yetkili sağlayıcı kanıtı değil. Bağlantılar bazen araştırma/alt iş ilişkisidir, kapatma blokajı değil.
3. Mobil için yükleniyor/boş/reddedildi/UNKNOWN/yeniden başlatma durumlarından ilgili olanları yaz; negatif durumda sahte fiyat/stok/başarı gösterme. Gerçek hardware, staging, provider/fiscal ve finansal izinler bağımsız kabul kapıları.
4. Unit test + ilgili yetki, concurrent/replay ve rollback senaryosu; PG16 Testcontainers ve tam exact-head CI. Kısmi PR `Refs #N`; gerçek kabul yoksa issue açık kalır.

[Mimari karar ayrımı](../DECISION_INDEX.md)
