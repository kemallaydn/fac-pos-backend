# POS-CAT-007 | Proposed exact rational quantity (partial POS-CAT-006 #161)

The frozen legacy `mobile-sales-new@6e58d67e/src/network/Utils.js:778-806` was observed to use assignment (`=`) in expressions for `stockCard.unitMultiplier` and `unitDivisor`. Its effective semantics are NOT approved; copying them may mutate source and yield zero factors.

`catalog/domain/ProposedUnitRatio.multiplyExact` is **only a pure arithmetic boundary** for explicitly supplied positive mathematical ratios. It accepts count, numeratorFactor and denominatorFactor, returns a reduced exact `BigInteger` fraction, and rejects zero/negative/unbounded factors. It does not automatically map those parameters to the legacy fields, infer sale units, round, handle kilograms or decode weighted barcodes. The 100,000-count and 1,000,000,000-factor caps are proposed code bounds, not vendor/fiscal policy.

JUnit covers 1/1000 quantities, exact reduction, large values, zero and negative legacy regression risks, invalid factors and noncanonical rational objects.

#161 remains OPEN for vetted provider fixtures, AD versus weighed product semantics, price-embedded barcodes, scan precision, partial refund and stock reservation, scale/hardware, signed provider evidence and fiscal rounding. No endpoints, provider integration, price, payments, inventory changes, SDK or production/release activation. Never treat this arithmetic proof as a real-device or tax acceptance.
