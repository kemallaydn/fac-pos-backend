# FAC POS Backend session | B1.19 UNVERIFIED unit proposal POST

- UTC date: 2026-12-06; Status: STARTED; agent: ChatGPT connected GitHub, no local checkout.
- Branch feat/pos-arch-003-unit-proposal-submit-20261206 from exact backend main 9ac01d0986bd984a2f7403bee08f1793d31d4760, backend epic #178 and mobile #327.
- Prerequisite #243 unit read endpoint merged (backend main 9ac01d0986bd984a2f7403bee08f1793d31d4760), default-OFF `fac.pos.catalog.internal-unit-proposal-enabled`.
- Existing audited `InternalUnitDefinitionProposalService.propose` requires verified actor, MANAGE_CATALOG merchant/store authorization, strict uppercase code, COUNT/MASS/VOLUME and 0..6 precision. No approval or conversion.
- Parallel open backend #242 stock observation POST has a reconciled new HEAD `cca4e64a3a4fc73445b71bbf62640e698e9d052d` pending exact-head CI, and mobile #351 read-only unit preview CI running. They share Security/OpenAPI files, recheck after merges.
- Goal: one authenticated default-OFF `POST /api/v1/internal-unit-proposals` strictly accepts merchantId, storeId, unitCode, dimension, proposedFractionalDigits; 201 no-store and PROPOSED_UNVERIFIED receipt, validation/authorization/unique conflict handling. Add OpenAPI and negative tests.
- Excludes approved unit, scale calibration, unit conversion, effective stock balance, price, sale/payment, fiscal/ERP/provider. Production flags unchanged.
- Local Java/Maven/PostgreSQL and real hardware NOT RUN; exact PR HEAD Java25 + PostgreSQL16 full suite required before squash.
- Next: code, docs, contract tests, PR, CI and reconcile new main.
