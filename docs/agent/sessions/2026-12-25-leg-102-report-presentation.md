# LEG-102 (#133): Report presentation and evidence labels — documentation candidate

## Session / scope

- Baseline: `26bec888163cdedc608522b1bea126a111bfdf8b` (verified main).
- Candidate branch: `docs/leg-102-report-presentation-20261225`.
- Issue: [#133](https://github.com/kemallaydn/fac-pos-backend/issues/133).
- Narrow goal: distinguish recorded cohort information from verified provider/fiscal reporting in the eventual presentation.
- State: documentation only; full LEG-102 acceptance remains OPEN. No Java/API/schema/flag/security or reconciliation changes, no provider contact, no device/staging proof.

## Evidence

Existing [day sales API](../../DAY_SALES_REPORT_API_V1.md), [refund-aware report API](../../DAY_SALES_REFUND_REPORT_API_V1.md), [day snapshot](../../DAY_SALES_SNAPSHOT_V1.md), [sales summary](../../DAY_SALES_SUMMARY_V1.md) and [refund summary](../../DAY_REFUND_SUMMARY_V1.md) describe a proposed, disabled reservation-created-day report. Existing [legacy catalog](../../legacy-parity/BEHAVIOR_AND_CONTRACTS.md) identifies the reporting call as observed source only; it does not establish provider close-out or settlement.

## Presentation terminology (PROPOSED)

| Internal meaning | Turkish display label | English display label |
| --- | --- | --- |
| Reservation-day cohort | Rezervasyon gününe göre kayıtlar | Records by reservation day |
| Snapshot time | Kayıt görünümü tarihi | Snapshot time |
| Bound recorded sales | Kayıtlı satışlar | Recorded sales |
| Unbound reservations, excluded from monetary totals | Tutar kapsamı dışında kalan kayıtlar | Records outside amount coverage |
| Recorded confirmed refunds | Kayıtlı onaylı iadeler | Recorded confirmed refunds |
| Unresolved requested refund | Sonucu belirsiz iade talepleri | Refund requests with unresolved outcome |
| Excluded refund information | Toplama dahil edilmeyen iade bilgileri | Excluded refund information |
| Provider/fiscal verification not established | Sağlayıcı / mali doğrulama yok | Provider / fiscal verification not established |

Always accompany the cohort with the snapshot date and a visible boundary statement: “Bu görünüm mevcut iç kayıtları gösterir; mali kapanış, banka mutabakatı veya kasa mevcudu değildir.” “Confirmed” describes the internal modeled record, not an independent provider guarantee. The terms “Z raporu”, “Mali kapanış”, “Banka mutabakatı” and “Kasa bakiyesi” must not label this report.

## Synthetic presentation examples (MOCK, not wire fixtures)

- A successful response with an empty cohort: “Bu rezervasyon gününde kapsama giren kayıt yok.” Do not show “gerçek tahsilat yok” or assert a zero bank balance.
- An excluded/unbound count exists: show the count separately with “tutar kapsamı dışında”. Do not present the absence of an amount as a verified zero.
- A refund result is unresolved: show “Sonucu belirsiz”; do not present it as an executed refund or silently hide it.
- A missing/failed/unavailable projection: show “Rapor henüz görüntülenemiyor”; do not reuse an old snapshot as current or substitute zeros.
- Multiple currencies: keep individually labeled currency/scale rows; no combined currency total or conversion.

These examples contain no amounts, real identities or provider data. They clarify language only; no change to reporting calculation, request/response shape, reconciliation, payment/stock/fiscal or authorization behavior.

## Validation and handoff

This documentation was cross-checked against the five referenced report documents at the pinned baseline. The labels preserve their explicit recorded-cohort, unknown and excluded semantics. Tests/CI NOT RUN for this documentation-only candidate; no product/runtime execution claim. Do not close #133: verified provider contract, device/fiscal/staging/business acceptance, actual client presentation and exact applicable verification remain separate. The next safe action is a client-side copy-only review using existing synthetic report fixtures; do not add financial logic, privileges or live requests.
