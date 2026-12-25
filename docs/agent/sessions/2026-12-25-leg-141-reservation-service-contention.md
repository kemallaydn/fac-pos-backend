# 2026-12-25 | LEG-141 #145 | Internal reservation service contention

- Existing V8 transaction key reservation only; default OFF, no financial operation or provider/HTTP. Verify authorization returned exact merchant/store/SELL actor and actual immutable newly inserted ID before returning receipt.
- Existing unit and PostgreSQL raw schema/native query evidence does not exercise concurrent real transactional service + authorizer entrypoint. Add disposable PostgreSQL fixture with synthetic active terminal evidence, assigned CASHIER and second actor. Run concurrent same UUID from same actor: one initial and one identical replay, no second row; different actor/digest generic conflict, denied scope before persistence. No real terminal authority/attestation or payment.
- Existing role/UUID/digest/tenant/idempotency rules unchanged; no wire, schema, retention, lifecycle, new public route or provider decisions. Full unit + real PG sweep, independent release remains open.
