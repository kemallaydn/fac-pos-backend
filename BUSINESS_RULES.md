# POS business rules — evidence-driven

Legend: OBSERVED = legacy app source evidence, DESIGN = POS proposal, OPEN = unapproved.

| ID | State | Rule / evidence |
|---|---|---|
| BR-001 | OBSERVED | Login sends storeNo/posNo, code and password; checks responseHeader.status.successful (mobile-sales-new/src/network/Login.js). |
| BR-002 | OBSERVED | Product scan calls getItem and may use native DB lookup (NetworkProxy.js). |
| BR-003 | OBSERVED | Campaigns can alter basket totals; fixture shape updatedTransactionInfo/rowInfo (OffersApi.js). |
| BR-004 | OBSERVED | Payment completion compares paid/due, computes change and may issue e-archive and transaction log (Payment/utils.js). |
| BR-005 | OBSERVED | TMS reports success via status.code=TMS_0000; payment status may be SUCCESSFUL/FAILED (Logging.js, PosPayApi.js). |
| BR-006 | DESIGN | Provider-approved payment != sale recorded != receipt printed != synced. Ambiguous result requires reconciliation. |
| BR-007 | DESIGN | Stable idempotency key per sale; safe retries may never duplicate a charge. |
| BR-008 | DESIGN | Offline journal/outbox persisted, retryable, audited and reconciled. |
| BR-009 | DESIGN | POS merchant is tenant root; store and terminal must belong to same merchant. |
| BR-010 | DESIGN | Active POS user and active membership are required for store access. Store-scoped cashier/auditor additionally need active store assignment. |
| BR-011 | DESIGN, OPEN | OWNER/MANAGER have all preliminary POS permissions; CASHIER catalog+sell; AUDITOR catalog+reports. Final RBAC requires approval. |
| BR-012 | DESIGN | POS access must derive identity from server-side verified identity-login token/session; never trust an `identityId` from request body/header. |
| BR-013 | DESIGN | Store membership+terminal status required for sale. Terminal enrollment must be reviewed separately; new terminal defaults to PENDING. |
| BR-016 | DESIGN, STAGED | Operator onboarding is OWNER-only after server-verified identity and existing verified EMAIL/password method, only CASHIER/AUDITOR, active same-tenant store assignments in one audited transaction; no self-provisioning or public endpoint. |
| BR-014 | OPEN | Campaign prioritization, stacking, quantity and voucher caps. |
| BR-015 | OPEN | Refund/split tender, taxes, e-archive, reconciliation and fiscal device regulations. |

Required tests: cashier access denied to unassigned store; tenant cross-store FK; terminal ACTIVE only; user/membership deactivation; duplicate sync; provider uncertain result; unauthorized refund; audit and owner lifecycle.
