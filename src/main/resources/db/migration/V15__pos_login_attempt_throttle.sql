-- POS-BE-013: atomic cross-instance password-login attempt throttles.
-- Database stores ONLY HMAC-SHA256 pseudonyms, not raw IPs, emails, or passwords.
-- No customer, merchant, sale, payment, or terminal tables are modified.
CREATE TABLE pos_auth_login_attempt_windows (
    scope varchar(12) NOT NULL,
    subject_hmac varchar(64) NOT NULL,
    window_started_at timestamptz NOT NULL,
    attempts integer NOT NULL CHECK (attempts BETWEEN 1 AND 1000000),
    updated_at timestamptz NOT NULL,
    PRIMARY KEY (scope, subject_hmac),
    CONSTRAINT ck_pos_auth_throttle_scope CHECK (scope IN ('EMAIL', 'SOURCE')),
    CONSTRAINT ck_pos_auth_throttle_hmac CHECK (subject_hmac ~ '^[0-9a-f]{64}$')
);
CREATE INDEX idx_pos_auth_login_attempt_cleanup
    ON pos_auth_login_attempt_windows (updated_at);
