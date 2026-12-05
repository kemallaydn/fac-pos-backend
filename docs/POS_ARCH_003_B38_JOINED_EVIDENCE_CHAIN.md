# POS-ARCH-003 B3.8 | Same-artifact evidence chain, source-only

2026-12-05 | Backend epic #178, mobile epic #327

B3.6 SHA-256, B3.7a Ed25519 candidate signature and B3.7b immutable custody metadata previously existed as disconnected offline checks. `ExternalEvidenceChainAssessment` now joins them using one exact V49/V51 metadata snapshot, derives an exact `ExternalEvidenceArtifactPort.ArtifactKey`, denies before bytes are opened when the custody candidate fails, validates the backend artifact origin, streams at most 1 MiB of actual bytes, then verifies a detached signature against that SAME scoped V51/V49 snapshot. Missing or unreadable object, incorrect digest, different provider/store/version, malformed signature or revoked/wrong candidate key all return closed outcomes. The stream is closed by the digest verifier; mismatched origin closes without reading.

**Outcome `CONSISTENT_BUT_PROVIDER_UNVERIFIED` is not trusted proof or source authorization.** The manifest remains a caller-provided candidate and the signed public key remains a local candidate; independent real provider/issuer identity and storage custody are NOT established. Every outcome has the same `NOT_APPROVED_NOT_ACTIVATABLE` verdict and all source switch, quote, stock and payment permissions false.

No Spring bean, HTTP endpoint, database migration, real artifact storage, KMS, key trust anchor, staging secrets or network call is added; nothing changes production or mobile. No automatic price/stock fallback or payment retry.

## Remaining release gates

1. Approved immutable object store with independently verified lock/version/retention, least-privilege server retrieval and access audit, malware/file checks, durable blob identity and bounded ingestion.
2. Independently verified ERP issuer key owner and revocation authority; keys installed outside untrusted client/provider artifact submissions.
3. Real authenticated ERP staging fixtures and provider-contract admission, including FOUND/NOT_FOUND/UNKNOWN, TLS/auth failures, exact currency/unit/tax, stock commit/idempotency and security sign-off.
4. Dedicated audited application orchestration with real storage and trust adapters, same snapshot and transaction discipline, no caller-controlled digest/manifest or authentication bypass, reviewed source policy activation and operator release.
5. Full Java25/PostgreSQL16 CI for this PR and later genuine provider/device/fiscal acceptance.

Tests: `ExternalEvidenceChainAssessmentTest` covers successful consistency-but-unverified chain, wrong custody scope without storage read, correct metadata with changed bytes, foreign artifact origin without read, missing/unreadable/oversized streams and bad signatures/key candidates. Local Java/Maven/Docker tests NOT RUN through GitHub connector.

## B3.8 exact-length hardening

The joined assessor now hashes the actual stream **and** compares its measured length with the candidate custody manifest's declared content length. A valid SHA-256 signature chain with a forged length is rejected as `ARTIFACT_LENGTH_REJECTED`, not classified as consistent. The preexisting digest comparison API is retained for compatibility; the joined flow uses `compareExactLength`. The original B3.6 service maps unexpected length mismatch to a conservative digest denial.
