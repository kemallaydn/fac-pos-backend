# POS-ARCH-003 #178 | Exact unverified stock observation evidence

## STARTED | 2026-12-13 UTC

Connected GitHub editor; no local checkout. Backend main `88ee02285a3d19affb71c2045825133d0b0afadb` Verify 977/977 SUCCESS. Mobile #433 exact head a7d95367 JS 2069/2069 and Source Contracts SUCCESS, merged `35b6eb2de14d49f335acb33ef51a7f03875e773f`; main CI separate. Both PR queues cleared at baseline. InternalStockCountProposalService receipt mapping currently checks merchant/store/status only; single-row lookups can accept a wrong same-scope ID and create audits before validating saved receipt. Add exact identity/read and saved evidence checks before audit; enforce bounded persisted quantity and required dimensions on all receipt paths. Preserve comparison orientation, legitimate repeated observations, permissions, default-OFF flags, existing API and schema. This is unverified historical evidence, not live stock. Test synthetic inconsistent repository responses and no audit on mismatch. Full local Java/PG, device and staging NOT RUN; exact-head full Verify required.

## PAUSED_CI

Service `8ea5843b` and five JUnit regressions `22e7068f` committed. Exact IDs and bounded required evidence validated in create/read/list/compare; mismatched save result rejected before audit within the existing transaction. This verifies the returned repository entity, not an independent database reload. Source reviewed via GitHub, full local Java/PG/device/staging NOT RUN. Next: require exact-head full Verify SUCCESS; recheck main and mergeability before squash; verify main CI. Existing default-OFF flags and external stock/measurement/financial/provider/production gates unchanged.
