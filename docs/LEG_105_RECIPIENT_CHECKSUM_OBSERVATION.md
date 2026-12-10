# LEG-105 | Recipient checksum observation (source-only)

Refs #134. This is arithmetic characterization, not a legal validation, customer lookup or fiscal release.

## Observed frozen source

- [EArchiveInvoice/index.js](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/screens/EArchiveInvoice/index.js): submit trims name/tax and dispatches 10-digit tax input to VKN and 11-digit input to TCKN checks; the amount threshold determines whether missing fields can proceed. The low-amount default substitutions are commented out in the observed submit branch. Customer-query entry separately rejects empty/legacy placeholder input. The UI's 11-character bound does not prove any issuer or identity.
- [utils/index.js](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/utils/index.js): VKN adds decreasing positional offsets 9..1, uses powers of two 512..2 modulo 9, substitutes residue 9 only for nonzero adjusted digit with zero residue, and compares the decimal complement. TCKN rejects first digit zero and odd last digit; compares signed JavaScript remainder of seven times odd-position sum minus even-position sum against the tenth digit, and sum of first ten digits modulo ten against the last digit. A legacy all-ones placeholder bypasses that arithmetic.

## Proposed narrow foundation

`fiscal.model.RecipientChecksumObservation.observe(String)` returns only an enum. Null/empty -> MISSING. Raw input must have exactly 10 or 11 ASCII digits; no padding, trimming, coercion, defaulting, or raw-value exception. A TCKN leading zero is INVALID_FORMAT; preserve leading zeros in VKN. Legacy placeholder -> LEGACY_PLACEHOLDER_UNVERIFIED, never a match. Negative signed remainder is not silently normalized to positive modulo. A checksum match is VKN_CHECKSUM_MATCH_UNVERIFIED or TCKN_CHECKSUM_MATCH_UNVERIFIED; mismatch remains CHECKSUM_MISMATCH. No raw number in return value, logs or storage.

Six synthetic JUnit cases cover absence, malformed/non-ASCII/oversize/leading-zero shapes, special placeholder, independently computed VKN zero/nonzero adjusted residues and check digits, TCKN both check digits, and signed-remainder edge. No real taxpayer/person data. Local tests NOT RUN; full exact-head Java25/PG16 CI required.

## Still blocked

Authoritative fiscal policy for identifier normalization/eligibility, official recipient verification and customer lookup, current mandatory information/thresholds, privacy/retention controls, certified provider/fiscal staging and device acceptance. Do not copy old configured thresholds, placeholder acceptance or payment/issuance side effects. No Spring bean, endpoint, schema, UI, external request, invoice issue, approved identity or production flag. LEG-105 remains OPEN (partial source model only after CI merge).
