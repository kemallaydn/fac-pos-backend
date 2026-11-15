# POS business rules — evidence-driven

Legend: OBSERVED = code reads/writes or checks this; DESIGN = rule for new system not shown in legacy; OPEN = requires tests or domain owner approval.

| ID | State | Rule / evidence |
|---|---|---|
| BR-001 | OBSERVED | Login uses requestHeader with storeNo, posNo, channelType=MOBILE, code and password; it checks responseHeader.status.successful (src/network/Login.js). |
| BR-002 | OBSERVED | Product scan calls getItem; legacy supports a native DB lookup path and configurable service/library mode (src/network/NetworkProxy.js). |
| BR-003 | OBSERVED | Campaign and payment-offer calls may adjust totals; response examples expose updatedTransactionInfo, rowInfo, totalCampaigns (src/network/OffersApi.js; FakeResponses.js). |
| BR-004 | OBSERVED | End-of-payment code compares paid amount and payable amount, handles change, may request e-archive data, then calls sendTransactionLog (src/screens/Payment/utils.js). |
| BR-005 | OBSERVED | TMS success checks responseHeader.status.code = TMS_0000; payment status checks processStatus=SUCCESSFUL or FAILED (src/network/Logging.js; PosPayApi.js). |
| BR-006 | DESIGN | Distinguish paid by provider from sale recorded by backend, receipt printed and synced; do not silently convert uncertain outcomes to failure. |
| BR-007 | DESIGN | Each attempted sale has globally unique transactionId and idempotencyKey; multiple POSTs must not generate duplicate sale charges. |
| BR-008 | DESIGN | Offline outbox records are persisted before transmission, retried with bounded backoff and reconciled after ambiguous results. |
| BR-009 | DESIGN | Cross-merchant/store access is forbidden. Every mutation gets actor, terminal and audit context. |
| BR-010 | DESIGN | Monetary values use exact decimal/lowest currency unit with explicit contract; never binary floating point for server accounting. |
| BR-011 | OPEN | Campaign selection priority, stacking and voucher limits; screenshots or mock responses are insufficient evidence. |
| BR-012 | OPEN | Refunding partially paid, split tender, offline payment, failed/ambiguous provider statuses. |
| BR-013 | OPEN | Fiscal/e-archive sequencing and legally valid device/receipt requirements. |

Required test matrix: completed card/cash/split sale, denied payment, timeout after authorization, duplicate sync, crash before TMS response, refund, cancellation, restart with pending outbox, same request across tenants.
