# POS-ARCH-003 B3.7b: Immutable external artifact custody candidates (source-only)

Backend #178 | Mobile #327 | 2026-12-05

## Narrow implementation

Pure Java `ExternalEvidenceCustodyAssessment` compares an independently fetched V51 historical declaration and V49 EXTERNAL source proposal against a backend-only `ExternalEvidenceArtifactPort.ArtifactKey` and a separately obtained candidate immutable storage manifest.

Explicit scope: merchant/store, capability, V49 proposal ID/version, V51 submission ID, provider identifier, declared SHA-256 digest. Storage candidate requires a backend-generated object UUID, opaque immutable object version identifier (not a URL or path), an asserted immutable lock, content digest and bounded positive length <= B3.6 1 MiB, separate ingester actor, storage time, and retention through declared evidence expiry.

Each mismatch yields a typed denial. Even a matching candidate returns only `CUSTODY_METADATA_MATCHED_UNATTESTED`. **Caller-supplied manifest metadata, mutable storage, a copied digest or fake object version are not proof of actual object custody.** This primitive intentionally has no authorization service, object storage implementation, public API, Spring bean, DB migration, approval flag or runtime change. No files, credentials or keys have been uploaded.

## Mandatory independent integration gates

1. Approved versioned immutable object store (e.g. deployment-controlled managed storage) with no untrusted URL/path inputs, dedicated server-side ingest, write-once retention enforcement, deny-by-default access, dedicated KMS, key rotation, audited access, malware/content scanning and bounded stream reads.
2. A trustworthy storage adapter verifies the exact object ID and immutable generation/version from storage control plane, not merely a caller-declared boolean. Object-retention policy and legal hold must be enforced externally. DB provenance and custody audit must survive failures.
3. Bind B3.6 stream SHA-256, exact V49/V51 snapshot and B3.7a Ed25519 signature verification in a separately audited service. Independently validate issuer identity/key ownership/revocation, vendor contract and official staging fixtures. A signer-controlled public key enclosed with a file is not an authority.
4. Actual ERP staging approval for verified TLS/auth, NOT_FOUND vs UNKNOWN, money/units/taxes, stock holds and reversals, reconciliation, error paths and business/operator sign-off.

No active source policy, external price, inventory balance, payment, fiscal/device authorization, provider fallback or production release exists.

## Tests

`ExternalEvidenceCustodyAssessmentTest` covers foreign store, provider/version/submission mismatch, mutable or malformed version refs, wrong digest/length, non-independent ingester, future storage timestamp, insufficient retention and expiration. These tests are pure source logic, not a live object-store test. Exact PR-head Java25 plus PostgreSQL16 CI required; no local Docker/Maven/provider staging available in GitHub-only workflow.
