# POS-ARCH-003 B3.7d | Invalid staging claims cannot satisfy scenario coverage

State: STARTED | Date: 2026-12-05 UTC | ChatGPT GitHub connector
Backend main: 5582922c6dc42c504d777f2dbd125c5aa20e3498 | Mobile main: d39ecaa2237d8aa92550a54e3e55f35bd533886f
PRs #231 and #232 MERGED; exact PR-head verify SUCCESS #47532508815 and #47532644532. Backend post-merge main #47535789284 pending at start. Other open backend PRs: none.
Branch: fix/pos-arch-003-b37c-staging-scope-coverage-20261205 | Backend epic #178/mobile #327 OPEN.

## Risk / scope
B3.7c checklist currently adds scenario names to seen BEFORE validating claim scope, contract, window and result. An unrelated/failed claim could wrongly remove a scenario from missingScenarios, although the always-deny verdict prevents financial activation. Harden completeness so ONLY correctly scoped, fresh, unverified submitted claims count toward provisional checklist coverage. Invalid rows still produce explicit findings, and duplicates never hide missing valid evidence.
- No new ERP staging connector, real fixtures, trusted file storage, issuer registration, production activation, payment, stock, quote, HTTP endpoint or mobile code.
- Local Maven/Docker NOT RUN; exact-head GitHub Actions Java25/PostgreSQL16 SUCCESS required for merge.

## CHECKPOINT
STARTED; no implementation yet.
