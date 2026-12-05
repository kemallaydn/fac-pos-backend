# POS-ARCH-003 B3.7b | Immutable external artifact custody candidate checks

Date: 2026-12-05 UTC | State: PAUSED_CI | Agent: ChatGPT GitHub connector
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
- Implemented and committed pure ExternalEvidenceCustodyAssessment and regression tests with scope/digest/object immutability/ingester independence/retention checks. Added docs/POS_ARCH_003_B37B_IMMUTABLE_ARTIFACT_CUSTODY.md and PROJECT_STATUS.md. No real storage, trusted issuer or staging validation.
- Backend PR #230 already MERGED, backend main post-merge #47532400695 was in progress at this session start. B3.7b local tests NOT RUN; exact-head PR CI must finish successfully before merge.
- END/PAUSE: PAUSED_CI. Next 1) Open PR and check current exact-head verification. 2) Repair compile/tests if failed; merge only success. 3) Build real managed immutable storage and validated ERP staging separately with independent credentials and security approval.
