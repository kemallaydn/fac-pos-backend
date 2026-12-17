# FAC POS çapraz depo iş sırası

**Doğrulama:** 17 Aralık 2026, backend `36bb14a517f2e0b0d4bd6d380457cc8593a789ba`, mobil `52609c49d04dc7db2df63558d191f4d0437a121e`. İki yürütme kuyruğundaki 158 ID, canlı açık issue envanteriyle aynıydı (62 backend, 96 mobil; 144 LEG + 14 diğer). GitHub durumunu güncellemeden varsayma.

B = backend, M = mobil. **A → B**: A, B'nin sözleşme/kanıtına **belirtilen kapsam için** ihtiyaç duyar. «Öneri» güncel kod ve kontrat üzerinden doğrulanmadan GitHub blocker, iş kuralı veya bitiş onayı değildir. Bir bölümde kenar olmaması otomatik «unblocked» demek değildir.

| Tür | Tüketen | Gerekli kaynak/kanıt | Kapsam |
|---|---|---|---|
| Doğrulanan sıra | [M327](https://github.com/kemallaydn/fac-pos-mobile/issues/327) | [B207](https://github.com/kemallaydn/fac-pos-backend/issues/207) | live pricing/stock/financial release evidence only |
| Doğrulanan sıra | [M327](https://github.com/kemallaydn/fac-pos-mobile/issues/327) | [M177](https://github.com/kemallaydn/fac-pos-mobile/issues/177) | terminal scope |
| Doğrulanan sıra | [M327](https://github.com/kemallaydn/fac-pos-mobile/issues/327) | [M191](https://github.com/kemallaydn/fac-pos-mobile/issues/191) | responsive cashier |
| Doğrulanan kapsam ilişkisi | [M174](https://github.com/kemallaydn/fac-pos-mobile/issues/174) | [B160](https://github.com/kemallaydn/fac-pos-backend/issues/160) | legacy provider price only; identity-only excluded |
| Doğrulanan kapsam ilişkisi | [M174](https://github.com/kemallaydn/fac-pos-mobile/issues/174) | [M78](https://github.com/kemallaydn/fac-pos-mobile/issues/78) | physical scanner proof, not manual UX |
| Öneri; sözleşme doğrulanınca | [M73](https://github.com/kemallaydn/fac-pos-mobile/issues/73) | [B93](https://github.com/kemallaydn/fac-pos-backend/issues/93) | legacy sign-in parity |
| Öneri; sözleşme doğrulanınca | [M74](https://github.com/kemallaydn/fac-pos-mobile/issues/74) | [B95](https://github.com/kemallaydn/fac-pos-backend/issues/95) | terminal attestation |
| Öneri; sözleşme doğrulanınca | [M75](https://github.com/kemallaydn/fac-pos-mobile/issues/75) | [B96](https://github.com/kemallaydn/fac-pos-backend/issues/96) | backend store scope |
| Öneri; sözleşme doğrulanınca | [M87](https://github.com/kemallaydn/fac-pos-mobile/issues/87) | [B94](https://github.com/kemallaydn/fac-pos-backend/issues/94) | independent server RBAC |
| Öneri; sözleşme doğrulanınca | [M79](https://github.com/kemallaydn/fac-pos-mobile/issues/79) | [B98](https://github.com/kemallaydn/fac-pos-backend/issues/98) | legacy price lookup text search |
| Öneri; sözleşme doğrulanınca | [M80](https://github.com/kemallaydn/fac-pos-mobile/issues/80) | [B98](https://github.com/kemallaydn/fac-pos-backend/issues/98) | legacy sale text search |
| Öneri; sözleşme doğrulanınca | [M81](https://github.com/kemallaydn/fac-pos-mobile/issues/81) | [B100](https://github.com/kemallaydn/fac-pos-backend/issues/100) | published cashier categories only |
| Öneri; sözleşme doğrulanınca | [M84](https://github.com/kemallaydn/fac-pos-mobile/issues/84) | [B161](https://github.com/kemallaydn/fac-pos-backend/issues/161) | weighted-unit semantics |
| Öneri; sözleşme doğrulanınca | [M89](https://github.com/kemallaydn/fac-pos-mobile/issues/89) | [B106](https://github.com/kemallaydn/fac-pos-backend/issues/106) | authoritative total |
| Öneri; sözleşme doğrulanınca | [B106](https://github.com/kemallaydn/fac-pos-backend/issues/106) | [B207](https://github.com/kemallaydn/fac-pos-backend/issues/207) | official issuer |
| Öneri; sözleşme doğrulanınca | [B106](https://github.com/kemallaydn/fac-pos-backend/issues/106) | [B105](https://github.com/kemallaydn/fac-pos-backend/issues/105) | approved tax policy |
| Öneri; sözleşme doğrulanınca | [B106](https://github.com/kemallaydn/fac-pos-backend/issues/106) | [B159](https://github.com/kemallaydn/fac-pos-backend/issues/159) | multi-price split only |
| Öneri; sözleşme doğrulanınca | [B159](https://github.com/kemallaydn/fac-pos-backend/issues/159) | [B161](https://github.com/kemallaydn/fac-pos-backend/issues/161) | weighted scope |
| Öneri; sözleşme doğrulanınca | [M96](https://github.com/kemallaydn/fac-pos-mobile/issues/96) | [B107](https://github.com/kemallaydn/fac-pos-backend/issues/107) | line campaign |
| Öneri; sözleşme doğrulanınca | [M96](https://github.com/kemallaydn/fac-pos-mobile/issues/96) | [B108](https://github.com/kemallaydn/fac-pos-backend/issues/108) | basket campaign |
| Öneri; sözleşme doğrulanınca | [M97](https://github.com/kemallaydn/fac-pos-mobile/issues/97) | [B109](https://github.com/kemallaydn/fac-pos-backend/issues/109) | method campaign |
| Öneri; sözleşme doğrulanınca | [M102](https://github.com/kemallaydn/fac-pos-mobile/issues/102) | [B113](https://github.com/kemallaydn/fac-pos-backend/issues/113) | payment start |
| Öneri; sözleşme doğrulanınca | [M158](https://github.com/kemallaydn/fac-pos-mobile/issues/158) | [B114](https://github.com/kemallaydn/fac-pos-backend/issues/114) | authorized unknown-state recovery |
| Öneri; sözleşme doğrulanınca | [M106](https://github.com/kemallaydn/fac-pos-mobile/issues/106) | [B115](https://github.com/kemallaydn/fac-pos-backend/issues/115) | cancellation route |
| Öneri; sözleşme doğrulanınca | [M108](https://github.com/kemallaydn/fac-pos-mobile/issues/108) | [B118](https://github.com/kemallaydn/fac-pos-backend/issues/118) | payment/receipt final reconciliation |
| Öneri; sözleşme doğrulanınca | [M110](https://github.com/kemallaydn/fac-pos-mobile/issues/110) | [B119](https://github.com/kemallaydn/fac-pos-backend/issues/119) | voucher |
| Öneri; sözleşme doğrulanınca | [M114](https://github.com/kemallaydn/fac-pos-mobile/issues/114) | [B122](https://github.com/kemallaydn/fac-pos-backend/issues/122) | HopiPay |
| Öneri; sözleşme doğrulanınca | [M118](https://github.com/kemallaydn/fac-pos-mobile/issues/118) | [B127](https://github.com/kemallaydn/fac-pos-backend/issues/127) | add customer |
| Öneri; sözleşme doğrulanınca | [M122](https://github.com/kemallaydn/fac-pos-mobile/issues/122) | [B126](https://github.com/kemallaydn/fac-pos-backend/issues/126) | consent when needed |
| Öneri; sözleşme doğrulanınca | [M125](https://github.com/kemallaydn/fac-pos-mobile/issues/125) | [B128](https://github.com/kemallaydn/fac-pos-backend/issues/128) | return eligibility |
| Öneri; sözleşme doğrulanınca | [M128](https://github.com/kemallaydn/fac-pos-mobile/issues/128) | [B129](https://github.com/kemallaydn/fac-pos-backend/issues/129) | original tender cap |
| Öneri; sözleşme doğrulanınca | [M128](https://github.com/kemallaydn/fac-pos-mobile/issues/128) | [B130](https://github.com/kemallaydn/fac-pos-backend/issues/130) | original item lineage |
| Öneri; sözleşme doğrulanınca | [M129](https://github.com/kemallaydn/fac-pos-mobile/issues/129) | [B132](https://github.com/kemallaydn/fac-pos-backend/issues/132) | X report scope |
| Öneri; sözleşme doğrulanınca | [M130](https://github.com/kemallaydn/fac-pos-mobile/issues/130) | [B132](https://github.com/kemallaydn/fac-pos-backend/issues/132) | Z close gate |
| Öneri; sözleşme doğrulanınca | [M134](https://github.com/kemallaydn/fac-pos-mobile/issues/134) | [B133](https://github.com/kemallaydn/fac-pos-backend/issues/133) | day report reconciliation |
| Öneri; sözleşme doğrulanınca | [M135](https://github.com/kemallaydn/fac-pos-mobile/issues/135) | [B134](https://github.com/kemallaydn/fac-pos-backend/issues/134) | recipient identity |
| Öneri; sözleşme doğrulanınca | [M136](https://github.com/kemallaydn/fac-pos-mobile/issues/136) | [B135](https://github.com/kemallaydn/fac-pos-backend/issues/135) | issuance numbering |
| Öneri; sözleşme doğrulanınca | [M136](https://github.com/kemallaydn/fac-pos-mobile/issues/136) | [B136](https://github.com/kemallaydn/fac-pos-backend/issues/136) | recipient routing |
| Öneri; sözleşme doğrulanınca | [M138](https://github.com/kemallaydn/fac-pos-mobile/issues/138) | [B137](https://github.com/kemallaydn/fac-pos-backend/issues/137) | fiscal receipt identity |
| Öneri; sözleşme doğrulanınca | [M141](https://github.com/kemallaydn/fac-pos-mobile/issues/141) | [B138](https://github.com/kemallaydn/fac-pos-backend/issues/138) | collection inquiry |
| Öneri; sözleşme doğrulanınca | [M141](https://github.com/kemallaydn/fac-pos-mobile/issues/141) | [B139](https://github.com/kemallaydn/fac-pos-backend/issues/139) | mutually exclusive commit/release |
| Öneri; sözleşme doğrulanınca | [M144](https://github.com/kemallaydn/fac-pos-mobile/issues/144) | [B140](https://github.com/kemallaydn/fac-pos-backend/issues/140) | till advance/withdrawal |
| Öneri; sözleşme doğrulanınca | [M150](https://github.com/kemallaydn/fac-pos-mobile/issues/150) | [B142](https://github.com/kemallaydn/fac-pos-backend/issues/142) | slip printer |
| Öneri; sözleşme doğrulanınca | [M151](https://github.com/kemallaydn/fac-pos-mobile/issues/151) | [M3](https://github.com/kemallaydn/fac-pos-mobile/issues/3) | real-device acceptance |
| Öneri; sözleşme doğrulanınca | [M162](https://github.com/kemallaydn/fac-pos-mobile/issues/162) | [M151](https://github.com/kemallaydn/fac-pos-mobile/issues/151) | device gate |
| Öneri; sözleşme doğrulanınca | [M157](https://github.com/kemallaydn/fac-pos-mobile/issues/157) | [M78](https://github.com/kemallaydn/fac-pos-mobile/issues/78) | scanner proof |
| Öneri; sözleşme doğrulanınca | [M163](https://github.com/kemallaydn/fac-pos-mobile/issues/163) | [B143](https://github.com/kemallaydn/fac-pos-backend/issues/143) | audit redaction |
| Öneri; sözleşme doğrulanınca | [M161](https://github.com/kemallaydn/fac-pos-mobile/issues/161) | [B144](https://github.com/kemallaydn/fac-pos-backend/issues/144) | outbound timeout/rate |

## Tarihsel veya bağlam ilişkileri (blokaj grafiği değil)

- [B178](https://github.com/kemallaydn/fac-pos-backend/issues/178) GitHub’da kapalı; [M327](https://github.com/kemallaydn/fac-pos-mobile/issues/327) bunu tarihsel backend iş akışı olarak anıyor. Kapalı olması fiyat, stok veya mali onay değildir. [B207](https://github.com/kemallaydn/fac-pos-backend/issues/207) bağımsız issuer/merchant/legally competent approval kapısı açık.
- [B160](https://github.com/kemallaydn/fac-pos-backend/issues/160) ve [B103](https://github.com/kemallaydn/fac-pos-backend/issues/103) parent/detail bağıdır, karşılıklı blocker değildir. [B161](https://github.com/kemallaydn/fac-pos-backend/issues/161) ve [B160](https://github.com/kemallaydn/fac-pos-backend/issues/160) → [B159](https://github.com/kemallaydn/fac-pos-backend/issues/159) bağlamı; [B159](https://github.com/kemallaydn/fac-pos-backend/issues/159) → [B153](https://github.com/kemallaydn/fac-pos-backend/issues/153)/[B162](https://github.com/kemallaydn/fac-pos-backend/issues/162) ve [B106](https://github.com/kemallaydn/fac-pos-backend/issues/106) → [B153](https://github.com/kemallaydn/fac-pos-backend/issues/153) tamamlanmış teklif/quantities altyapısına referans. [B203](https://github.com/kemallaydn/fac-pos-backend/issues/203) kriptografi kaydı kapalı, yasal issuer onayı değil. [B104](https://github.com/kemallaydn/fac-pos-backend/issues/104) (LEG-034) kapalı, canlı stok kabulü değil.
- [M191](https://github.com/kemallaydn/fac-pos-mobile/issues/191) → [M164](https://github.com/kemallaydn/fac-pos-mobile/issues/164), [M177](https://github.com/kemallaydn/fac-pos-mobile/issues/177) → [M180](https://github.com/kemallaydn/fac-pos-mobile/issues/180), [M78](https://github.com/kemallaydn/fac-pos-mobile/issues/78) → [M172](https://github.com/kemallaydn/fac-pos-mobile/issues/172): kapanmış ilişkili işler, fiziksel test yerine geçmez. M177 mevcut ortak terminal kapsamı/kimlik okumasını baştan yazma isteği değildir.
- 16 açık issue URL ilişkisinin 3'ü çapraz depo. Sıralama tablosu 5 doğrulanmış/sınırlandırılmış ve 43 öneri kenarını içerir. Tabloda tekrar, cycle veya çözülmeyen ID olmadığını doğrula; ilgili feature ve staging evidence yeniden kontrol edilmelidir.

## En çok karışan sözleşmeler

1. Aktif terminal kapsamlı identity-only arama, onaylanmamış management kategori önerileri ve **yayınlanmış kasiyer kategorisi** ayrı katmanlardır. Legacy arama, mevcut internal search'ün otomatik blokajı değildir.
2. Mobil `catalogDraftModel` aynı exact barkodı tek identity-only satırda toplar (80 barkod, barkod başına 999); backend `SaleQuoteArchive` mevcut sıkı pozisyonel eşlemesini korur. Bir quote içindeki aynı barkodun farklı fiyat/tax ordinal'lerine ayrılması henüz üretim sözleşmesi değildir.
3. INTERNAL POS kapsamı sürer; EXTERNAL ERP/PMS ve HYBRID kaynak yolu çekilmiştir. Ayrı gerçek cihaz, staging, bank/fiscal ve resmi onay koşulları synthetic CI ile kapatılamaz.
