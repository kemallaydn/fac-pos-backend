# POS-ARCH-003 B3.7b | Immutable external artifact custody candidate checks

Date: 2026-12-05 UTC | State: STARTED | Agent: ChatGPT GitHub connector
Backend main: ed6c80672804100c5a4e4fc1bf6c2054e25742c0
Mobile main: d39ecaa2237d8aa92550a54e3e55f35bd533886f
Branch: feat/pos-arch-003-b37b-artifact-custody-20261205
Issues: backend #178 and mobile #327 OPEN

## START
- PR #230 merged on backend at ed6c80672804100c5a4e4fc1bf6c2054e25742c0, exact PR head 63d79a17baaa092484fec5b440787e56a303e80e CI #47530804475 SUCCESS. Backend post-merge main run #47532400695 IN_PROGRESS at branch start. Both repos had no other active PRs at previous checkpoint.
- B3.6 ExternalEvidenceArtifactPort exists without trusted implementation. B3.7a Ed25519 verification is source-only and proves no issuer authority. No real provider files/keys/staging proof.
- Goal: add an isolated pure custody-snapshot validator that binds a persisted V51 submission and V49 candidate, strict immutable backend object ID/version, content digest/length, retention, independent ingest actor and explicit unknown/nonadmissible results.
- No actual S3/provider storage, signed origin, approved KMS/roles/retention, API, migration, financial activation or mobile edits. Runtime remains OFF.
- Tests: local Maven/PostgreSQL NOT RUN; new exact-head CI required.
- Next: implement model, safety tests and docs, then open PR.

## CHECKPOINT
- STARTED only; implementation NOT COMMITTED, CI NOT RUN.
