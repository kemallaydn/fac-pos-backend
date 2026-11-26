# POS-BE-059 | Exclusive HOLD review decision (PROPOSED)

V35 records exactly one immutable APPROVE_HOLD or REJECT per V34 request. The original requester and a distinct OWNER reviewer must be independently authenticated; both retain REFUND and VIEW_REPORTS in the exact store. Recheck both after sale and request lock, and bind the original request, evidence, OPEN case and RESERVED sale. A decision must be within the request window. Approval additionally requires an observation no more than five minutes old; rejection may reject stale evidence before expiry. Same reviewer and identical decision replays the original time even after expiry while both actors remain authorized; conflicting action or actor fails. A primary key and exact request/time FK enforce exclusive, bounded decisions. Audit and decision append atomically. No deletion or replacement.

APPROVE_HOLD acknowledges continued hold, not authorization to settle, retry, refund, unblock or close a case. REJECT also leaves HOLD and OPEN intact. No provider I/O, HTTP mutation, runtime grants, actual signed provider adapter, session reauthentication adapter or financial resolution policy exists. PostgreSQL and migration tests staged, not verified yet. A future externally accessible workflow must establish independent session proofs and an approved policy before enabling writes.

## POS-BE-062 follow-up

Internal read-only active-session verifier now uses published identity-login v1.0.0 IdentityStore and LoginSessionStore contracts, inspected at the release tag. Requires exact active identity, no blockedAt, matching session identity/id, finite unexpired lifetime, no revocation and no future creation. Shared repository remains read-only. The adapter does not validate access-token lifetime by itself and is not registered; independent fresh-token verification and atomic decision integration remain open. Four additional unit tests staged, CI not run.

The dormant token verifier uses the published TokenService to revalidate an access token, checks claim times and exact session binding, and constructs a credential-free principal. This does not prove recent password reauthentication or provide a decision endpoint. Four token-verifier unit cases staged; CI pending.

## POS-BE-063 follow-up

The internal [verified-token coordinator](RECONCILIATION_REVIEW_ORCHESTRATION_V1.md)
now connects independent proof verification to the decision transaction, including
rechecks after locks and after both appends. The raw-identity decision entry point
is removed. A stale final proof rolls back decision and audit together. All runtime
and public admission gates remain closed; exact-head CI is pending at authoring.

