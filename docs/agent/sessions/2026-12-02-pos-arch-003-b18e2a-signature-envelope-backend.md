# POS-ARCH-003 B1.8e.2a | Detached Ed25519 cryptographic envelope foundation

## STARTED 2026-12-02 | GitHub connector
- Repo `kemallaydn/fac-pos-backend`, branch `feat/pos-arch-003-b18e2a-signature-envelope` from live verified main `73945e66ebf8da3fb10c9f3a7cdd3b7eb6015e31`. Mobile main `2db95f60b0c16c23dc8d93ef01e3fc0e9e5d7cf6`. Parent backend epic #178/mobile #327 OPEN. Partial scoped [issue #203](https://github.com/kemallaydn/fac-pos-backend/issues/203).
- Concurrent open backend PR #202 / issue #201 on `feat/pos-arch-003-b18e1-encrypted-evidence-vault`, exact HEAD `2bef27c6d1729983e67f127d53f67052d528f5d1`, workflow #46899001551 in PostgreSQL test phase at start. **Do not merge or modify #202 through this branch.** This source-only B1.8e.2a has no V41 dependency.
- Read live AGENTS/AI_HANDOFF/SESSION_PROTOCOL and latest V40/V41 contract and signed-issuer issue. Java25, Spring Boot4.1.2, unit tests. No real regulator/issuer keys provided and no external trust registry exists.
- Objective: strict canonical detached Ed25519 signature envelope for merchant/store/claim/version/category/digest/time/keyId, verification via explicitly **pre-provisioned trusted key parameter only**, not request-supplied key. Result can mean ONLY `SIGNATURE_VALID_POLICY_UNVERIFIED`; no legal source identity authority or publish.
- Keep source-only pure model + tests, no Spring bean, no endpoint, no database migration, no admission into B1.8b readiness, no tax/price/quote/stock/payment. No official key acceptance or production activation.
- This is only a **partial** #203. Full issuer trust registry, revocation, key distribution, attestation intake, digest binding with sealed V41 and legal source approvals remain OPEN. Exact PR HEAD Java25/PostgreSQL CI required before any merge.
## CHECKPOINT
START committed before source changes.
### SOURCE CHECKPOINT — 2026-12-02 (local Maven NOT RUN)
- Added `SignedEvidenceEnvelope` / `DetachedEvidenceSignatureVerifier` and pure Java tests on this independent main-based branch, source commit `877809b51b0ba61e5a3c7792b3c0796664e3bc73`. No V41 reference, Flyway change, HTTP, mobile, trusted public-key deployment or issuer acceptance.
- A mathematically correct Ed25519 detached signature is **only signature validity under caller-provisioned pre-vetted key**. Real trust anchors and official policy validation are not present; no possible price readiness advancement. Partial issue #203 stays OPEN.
- Next: PR, full exact-head CI, merge gate if SUCCESS. #202 and #201 are independent and must not be altered.

## END / PAUSE
PENDING CI and merge outcome.
