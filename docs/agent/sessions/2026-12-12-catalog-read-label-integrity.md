# LEG-018 #101 | Stored catalog label integrity

## STARTED | 2026-12-12 UTC

Connected GitHub editor; no local checkout. Backend main `31e9c9630be92bb05bdbc30cab788398077216e6` (#294 merged, main Verify 48989567965 in progress); mobile main `8d5dd715b80961436bc105335b11e04f821f1109`, #418 head `12874141cd0006525df5c329de9187faca8e2abd`, source contract 48989609047 SUCCESS, JS 48989609075 queued. Backend has no other open PRs at start.

Pinned legacy Home/Small/index.js lines 145–173 reads product list and deduplicates exact barcode; no authority inferred from it. Modern V36 database constraint checks btrim/nonempty and varchar length, not Java label admission (e.g. embedded control or Unicode whitespace). #294 hardens writes but existing rows may predate that rule. Narrow scope: reject malformed persisted descriptions on internal identity list/search and exact barcode lookup rather than publish an invalid label; keep privileged detail/version read available for explicit repair. Test service read boundaries and real PG persisted control text. No schema/API shape/provider/price/stock/payment/flag changes. Full Java/PG suite requires CI; physical device/staging not run.
