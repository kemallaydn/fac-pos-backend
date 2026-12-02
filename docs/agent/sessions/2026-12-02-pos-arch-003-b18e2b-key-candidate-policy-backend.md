# POS-ARCH-003 B1.8e.2b | Offline signer candidate grants, not verified issuer

## START 2026-12-02
- Backend `kemallaydn/fac-pos-backend`, new branch `feat/pos-arch-003-b18e2b-issuer-key-candidate-guard` from live main `071956d155725f2ac0dfc5bab480fc10ef5e6f9c`, after B1.8e.2a PR #204 merged Java25 unit 112 PASS and full PostgreSQL16 suite 655 PASS.
- Scoped [#205](https://github.com/kemallaydn/fac-pos-backend/issues/205), partial signed-source issue #203 and backend epic #178/mobile epic #327, latter three stay OPEN.
- Existing cryptographic primitive `SignedEvidenceEnvelope`, `DetachedEvidenceSignatureVerifier` and V39/V41 claim contract reviewed. Separate V41 encrypted vault remains default/production disabled.
- Deliver pure Java immutable, deny-by-default candidate key policy with merchant/category/time/revocation and trusted stored-claim snapshot binding. NO official issuer certificate or trust registry; no external keys provided.
- No service bean, public route, Flyway, mobile, Kasa/price/quote/tax changes, effective authority or feature toggle. The only success remains `SIGNATURE_VALID_POLICY_UNVERIFIED`; B1.8b always BLOCKED.
- Local JVM tests NOT RUN; exact PR HEAD Java25/PostgreSQL CI SUCCESS required before SHA-locked squash. Scope #205 may close after passing, but parent #203/#178/#327 stay OPEN.

## CHECKPOINT
START source session before coding.

## END / PAUSE
PENDING CI and outcome.
