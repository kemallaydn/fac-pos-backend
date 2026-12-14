# LEG-018 #101 | Internal catalog read identity integrity

## STARTED | 2026-12-14 UTC

GitHub connected editor, no local checkout. Backend main a10609502065076086a275a6142ed499cc2ae2cd Verify 49294558127 SUCCESS (prior #305 993 tests); no backend PR. Mobile #439 exact-head JS 2112/2112 and Source Contracts SUCCESS merged c8bc74e41b79f8100c1467c2a4b2c2bf16cac7cc, post-merge CI separate. Existing catalog read queries are merchant-scoped but returned product scope/activity/identity and exact alias lookup are not independently checked. Harden only read paths: scoped active product, exact alias identity, bounded page and unique product/SKU/barcodes, fail closed before publishing inconsistent evidence. Keep valid empty/missing lookup, leading zeros/case and original response shape; no schema, mutation, provider, price, stock or financial authority. Synthetic repository regression tests; local Java/PG/device/staging NOT RUN. Require exact-head full Verify before merge.
