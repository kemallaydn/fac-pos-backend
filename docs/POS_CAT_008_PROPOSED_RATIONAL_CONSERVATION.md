# POS-CAT-008 | Pure rational quantity conservation

Partial research implementation related to [POS-CAT-006 #161](https://github.com/kemallaydn/fac-pos-backend/issues/161) and [POS-PRICE-004 #159](https://github.com/kemallaydn/fac-pos-backend/issues/159).

A source quantity expressed as a reduced positive rational number may be allocated to multiple positive rational parts. `ProposedRationalQuantityConservation.requireConserved` checks that the parts sum to the exact source without floating-point conversion, truncation or rounding. It never merges or reorders underlying sale/quote line instances, and enforces a proposed 500-part defensive limit.

Examples: 1/3 + 1/6 = 1/2 and 1/2000 + 1/2000 = 1/1000. Underallocation and overallocation are both rejected. A null/empty/oversized allocation is rejected. These are mathematical assertions only.

**Not authorized:** no actual PMS unit mappings, weighed-barcode decoding, scale calibration, stock reservations, fiscal rounding, split-price policy, VAT, discount, real quote issuance or payment. The legacy source has an assignment-expression bug in multiplier/divisor paths; vendor-approved fixtures and semantics remain necessary. No Spring service, endpoint, SDK or release flag changes. #161 and #159 stay OPEN.
