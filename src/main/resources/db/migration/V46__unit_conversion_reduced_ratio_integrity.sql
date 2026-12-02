-- POS-ARCH-003 B1.9c (#218).
-- V45's constraint name overstated its protection: it checked positivity only.
-- PostgreSQL 16 bigint gcd requires every stored candidate ratio be reduced.
-- ADD CONSTRAINT immediately validates existing rows, failing migration on bad
-- historical data. Do not rewrite/normalize operator proposals silently.
-- No unit candidate becomes authoritative, approved, priced, or sellable.
ALTER TABLE pos_internal_unit_conversion_candidates
  DROP CONSTRAINT ck_unit_conversion_reduced;

ALTER TABLE pos_internal_unit_conversion_candidates
  ADD CONSTRAINT ck_unit_conversion_reduced
  CHECK (gcd(numerator, denominator) = 1);
