# POS-ARCH-003 B1.8e.2a | Detached Ed25519 source-only math proof, not issuer trust

## STARTED 2026-12-02 | Rebased separate work after verified V41
- Current backend main `907831a2bb02e9330b35c6a0c5ee7af1d3c047ae`, B1.8e.1 [PR #202](https://github.com/kemallaydn/fac-pos-backend/pull/202) merged with 650/650 PostgreSQL16 test PASS, scoped issue #201 closed. Mobile main `2db95f60b0c16c23dc8d93ef01e3fc0e9e5d7cf6`. Open PRs in both repos 0 at baseline.
- Fresh branch `feat/pos-arch-003-b18e2a-signed-envelope-after-v41`; supersedes an unpublished old-main scratch branch `feat/pos-arch-003-b18e2a-signature-envelope` that had implementation but was based on stale main. No PR or CI from scratch branch is acceptance evidence.
- Partial [issuer issue #203](https://github.com/kemallaydn/fac-pos-backend/issues/203), backend parent #178 and mobile parent #327 all OPEN. Read AGENTS.md, AI_HANDOFF.md, stale SESSION_STATE, session protocol, signed-issuer issue, V39/V40 and V41 sealed vault contract.
- Scope source-only canonical Ed25519 detached signed-message primitive: bind issuerKeyId, merchant/store/claim/version/category/digest/time; only pre-provisioned (not request-supplied) public key may be checked. Success can mean only SIGNATURE_VALID_POLICY_UNVERIFIED; never authorized issuer, official document or sale price.
- No HTTP/controller, registry, Spring bean, DB migration, mobile, production activation, tax/stock/checkout/payment or change to V41 custody, V40 finding or B1.8b BLOCKED. Genuine independently verified issuer trust anchors, revocation and official policy signoff remain #203 OPEN.
- Local Maven NOT RUN in connected GitHub editor. Exact-head Java25/PostgreSQL16 CI and SHA-locked squash required.
## CHECKPOINT
START commit before copying isolated signature source onto fresh main.
### SOURCE CHECKPOINT (CI NOT RUN)
- Baseline main `907831a2bb02e9330b35c6a0c5ee7af1d3c047ae` already includes B1.8e.1 V41 ciphertext and 650/650 passing CI, no production activation.
- Source commit `58bcf9a52202dbe81c9d81357c3d81f7bf8f9c73`: pure `SignedEvidenceEnvelope`, `DetachedEvidenceSignatureVerifier`, unit tests and detached-signature boundary contract imported from an unpublished scratch branch, without changing V41. All API, issuer trust, official approvals and B1.8b readiness unchanged.
- Added plan/status & current checkpoint. No local Maven. Next exact PR-head Java25/PostgreSQL CI; scoped issue #203 remains OPEN even if this first cryptographic helper merges.

## END / PAUSE
PENDING CI and merge.
