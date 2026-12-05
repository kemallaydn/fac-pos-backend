# POS-ARCH-003 B3.8 | Joined evidence chain over actual artifact stream
State: STARTED | Date 2026-12-05 UTC | Agent: ChatGPT GitHub connector
Backend main: bd21e7db1c61dc46ef35cd5e982ee2de2490277e
Mobile main: d39ecaa2237d8aa92550a54e3e55f35bd533886f
Branch: feat/pos-arch-003-b38-evidence-chain-20261205
Backend #178 and mobile #327 OPEN.
#233 MERGED at bd21e7db1c61dc46ef35cd5e982ee2de2490277e after exact-head #47535877477 SUCCESS. No open backend PRs at session start.

Goal: join the existing B3.6 bounded stream digest, B3.7a detached Ed25519 signature, and B3.7b immutable custody-manifest consistency on a single exact V49/V51 scoped snapshot. No optimistic status if any input is missing or mismatch. Offline library only: no Spring bean/HTTP, no real S3 adapter, no actual ERP keys/staging.
Require exact PR HEAD Java25 full PostgreSQL16 CI before merge. Local tests NOT RUN. No source policy/quote/stock/payment/PSP/fiscal activation.
START next: implement stream-reading proof coordinator with test-only in-memory ports and closed return states.
