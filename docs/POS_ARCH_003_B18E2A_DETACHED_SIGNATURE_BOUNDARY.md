# POS-ARCH-003 B1.8e.2a | Cryptographically signed claim envelope, NOT official issuer trust

Partial [#203](https://github.com/kemallaydn/fac-pos-backend/issues/203), under backend epic #178/mobile #327. No production implementation or trust anchor exists, and encrypted V41 intake remains a separate PR #202. This phase has **no HTTP API, Spring bean, database migration, mobile interface or price/stock writes**.

## Canonical signed message
`SignedEvidenceEnvelope` contains exact merchant UUID, store UUID, V39 claim UUID, immutable draft row version, evidence policy category (CURRENCY, UNIT, TAX, ROUNDING, VALIDITY), 64-character lowercase SHA-256 fingerprint, issuer key ID, signature issuedAt and expiresAt. Domain `fac-pos-issuer-evidence-attestation-v1` and deterministic field order, UTC epoch second+nano, length-prefixed UTF-8 prevent ambiguous concatenation and serialization/replay across domains. The contract does not accept caller-supplied alternative algorithms, mutable policy tax values or authority flags.

## Offline Ed25519 checking
`DetachedEvidenceSignatureVerifier` verifies a 64-byte detached Ed25519 signature over the **exact canonical envelope** with a pre-provisioned `EdECPublicKey` named by keyId and externally supplied trusted clock. Unavailable/wrong key, unknown algorithm, signature mismatch, changed merchant/store/claim/version/category/fingerprint/time, not-yet-valid and expired claims fail closed. Outcomes are strictly `SIGNATURE_VALID_POLICY_UNVERIFIED`, INVALID_SIGNATURE, KEY_UNAVAILABLE, KEY_ID_MISMATCH, NOT_YET_VALID or EXPIRED. This mathematical check does not fetch keys from network, trust a document-provided issuer or mark pricing ready.

## Explicit external gates
The `PreProvisionedKey` is only an internal type accepted by the primitive. **It is NOT a vetted official issuer key registry.** Until independent key provenance, issuer certification and regulatory permission, key rotation/revocation/expiry policy, signed document intake, source byte integrity and external legal/merchant tax/unit/currency approvals exist, NO caller may interpret `SIGNATURE_VALID_POLICY_UNVERIFIED` as authenticated issuer or price authority. Even a forged key loaded by an operator could produce a matching signature. Secure key vetting and official meaning are left to B1.8e.2b+ within #203.

V37/V38/V39/V40 remain DRAFT/PROPOSED/SUBMITTED_UNVERIFIED/INTEGRITY_ONLY. Existing B1.8b readiness remains `BLOCKED`, and encrypted B1.8e.1 V41 source and all Kasa/quote/stock/PSP/TMS/fiscal behavior remain untouched. Full Java25 unit and existing PostgreSQL16 CI required before SHA-locked merge.
