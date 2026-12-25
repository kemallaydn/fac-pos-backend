# 2026-12-25 | LEG-002 #93 | Current user DTO integrity

- Existing GET /api/v1/auth/me and password-login share the current POS user response. Backend DB permits whitespace-only historical display names although admitted mobile decoder requires nonblank <=160. Validate exact active user before DTO serialization, share same display-name contract with login adapter (no trim/mutation of valid names).
- Fail closed on malformed historical names incl Unicode spaces, preserve valid raw Turkish/Unicode names. No user edit, new endpoint, account authority, session schema, production setting.
- Synthetic source regressions plus actual JWT HTTP /me with blank historical name denied, valid Unicode preserved. External login approval and release evidence remain open.
