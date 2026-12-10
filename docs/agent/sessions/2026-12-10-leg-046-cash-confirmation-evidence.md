# LEG-046 | durable cash confirmation detail (related mobile #101/#100)

STARTED 2026-12-10 UTC. Agent: ChatGPT connected GitHub editor, no local checkout. Backend main 43bc3812dcafbd66883e06125f29cbe39dc3596a, main CI #48550935573 SUCCESS. Mobile #372 merged a36da50e19efaedbacf4b676f2bb96c99de3dec1 after both exact-head checks SUCCESS; main checks #48552143051 and #48552142827 pending. No other open PRs at baseline.

Frozen Payment/utils.js:444–472, 1184–1204 observes cumulative payment and separate change record. Implement additive V61 immutable received/applied/change detail for a CASH confirmation in existing dormant SplitTenderJournal. Same reservation lock and transaction; exact replay only; no change above remaining debt, no rewrite of historical generic tender rows. Not cash authority, runtime endpoint or provider activation. Local tests NOT RUN; full CI required.
