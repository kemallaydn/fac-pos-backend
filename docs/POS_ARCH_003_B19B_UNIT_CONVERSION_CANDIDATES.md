# POS-ARCH-003 B1.9b | Unverified rational unit conversion candidates

Issue #214. Follows V44 source-only unit identity proposal #213. V45 stores explicit operator-entered positive, reduced integer ratios for two exact same-merchant, same *proposed* dimension unit identities. Canonical UUID ordering stores inverse with inverted ratio and rejects duplicate reverse rows. The composite FK fences tenant/unit identity at SQL level. All rows have permanent PROPOSED_UNVERIFIED status.

No HTTP or approved conversion exists. Production/default feature flag OFF. No implicit KG/G, L/mL, stock, price, weighed barcode, product-unit or checkout access.

IMPORTANT: multi-edge graph cycles/conflicting paths are NOT validated or approved by this slice. No price/quantity consumer may use this ledger. Such graph-policy admission requires separately reviewed exact arithmetic and lock/transaction policy before activation. Only same-pair inverse ambiguity is currently rejected by canonical ordering.

Source tests cover exact/overflow-safe rational operations, inverse and non-integral failure. Integration/authorization and schema gates require exact-head CI before merge. Independent official/legal policy issue #207 and backend epic #178 remain OPEN.
