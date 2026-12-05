# POS-ARCH-003 B3.8 | Joined evidence chain over actual artifact stream
State: PAUSED_CI | Date 2026-12-05 UTC | Agent: ChatGPT GitHub connector
Backend main: bd21e7db1c61dc46ef35cd5e982ee2de2490277e
Mobile main: d39ecaa2237d8aa92550a54e3e55f35bd533886f
Branch: feat/pos-arch-003-b38-evidence-chain-20261205
Backend #178 and mobile #327 OPEN.
#233 MERGED at bd21e7db1c61dc46ef35cd5e982ee2de2490277e after exact-head #47535877477 SUCCESS. No open backend PRs at session start.

Goal: join the existing B3.6 bounded stream digest, B3.7a detached Ed25519 signature, and B3.7b immutable custody-manifest consistency on a single exact V49/V51 scoped snapshot. No optimistic status if any input is missing or mismatch. Offline library only: no Spring bean/HTTP, no real S3 adapter, no actual ERP keys/staging.
Require exact PR HEAD Java25 full PostgreSQL16 CI before merge. Local tests NOT RUN. No source policy/quote/stock/payment/PSP/fiscal activation.
END/PAUSE: PAUSED_CI. Added ExternalEvidenceChainAssessment, source-only test class, explicit security documentation and PROJECT_STATUS. Source checks compose exact V49/V51 metadata, candidate custody, actual bounded storage bytes/digest and detached Ed25519 candidate signature. NO verified issuer/custody/provider staging or financial source activation. No external credentials/storage access used. Local Java25/PostgreSQL NOT RUN; exact PR-head self-hosted CI required before merge. Next: inspect CI; fix any failures; squash merge ONLY after completed success; then address real provider/object-store integration with separately approved infrastructure.

## CHECKPOINT | 2026-12-05 UTC

- Found an actual chain gap during review: signed, hashed correct bytes with false manifest contentLength could be misreported as consistent. Added byte-count comparison and regression test; preserved old digest API and exhaustive switch mapping. Prior PR HEAD CI became stale; require fresh exact HEAD CI after this commit. No real provider/storage certification.

## 2026-12-05 CI failure and correction

- Full run #47537391887 on previous head 9718e772fff4015ccc927db4d1f36c713f9a5315 FAILED: 813 tests, 1 failure, no errors/skips. `ExternalEvidenceChainAssessmentTest.sameMetadataButDifferentBytesCannotVerify` supplied a DIFFERENT-LENGTH tampered payload and incorrectly expected `DIGEST_REJECTED`; correct fail-closed result after B3.8 byte-length check was `ARTIFACT_LENGTH_REJECTED`.
- Corrected this regression to use SAME-LENGTH changed bytes, so it specifically verifies digest mismatch, while `matchingHashButFalseStorageLengthCannotPass` separately tests length mismatch. The security denial behavior was not weakened.
- Do NOT merge until corrected exact-head Java25 and PostgreSQL16 Testcontainers CI is fully SUCCESS. Real ERP staging, immutable object storage and independently verified issuer trust remain unavailable.
