-- FAC POS own schema. Does not modify the shared identity-login library tables.
-- Identity IDs are external varchar(64), as declared by identity-login.
CREATE TABLE pos_merchants (
    id uuid PRIMARY KEY,
    code varchar(40) NOT NULL,
    name varchar(200) NOT NULL,
    status varchar(20) NOT NULL CHECK (status IN ('ACTIVE', 'SUSPENDED')),
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT uk_pos_merchants_code UNIQUE (code),
    CONSTRAINT ck_pos_merchants_code_nonempty CHECK (length(btrim(code)) > 0)
);

CREATE TABLE pos_stores (
    id uuid PRIMARY KEY,
    merchant_id uuid NOT NULL REFERENCES pos_merchants (id),
    code varchar(40) NOT NULL,
    name varchar(200) NOT NULL,
    status varchar(20) NOT NULL CHECK (status IN ('ACTIVE', 'SUSPENDED')),
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT uk_pos_stores_merchant_code UNIQUE (merchant_id, code),
    CONSTRAINT uk_pos_stores_merchant_id UNIQUE (merchant_id, id),
    CONSTRAINT ck_pos_stores_code_nonempty CHECK (length(btrim(code)) > 0)
);
CREATE INDEX idx_pos_stores_merchant ON pos_stores (merchant_id);

CREATE TABLE pos_terminals (
    id uuid PRIMARY KEY,
    merchant_id uuid NOT NULL,
    store_id uuid NOT NULL,
    code varchar(40) NOT NULL,
    status varchar(20) NOT NULL CHECK (status IN ('PENDING', 'ACTIVE', 'SUSPENDED', 'REVOKED')),
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT fk_pos_terminal_store_tenant FOREIGN KEY (merchant_id, store_id)
        REFERENCES pos_stores (merchant_id, id),
    CONSTRAINT uk_pos_terminals_store_code UNIQUE (merchant_id, store_id, code),
    CONSTRAINT ck_pos_terminals_code_nonempty CHECK (length(btrim(code)) > 0)
);
CREATE INDEX idx_pos_terminals_store ON pos_terminals (merchant_id, store_id);

CREATE TABLE pos_users (
    id uuid PRIMARY KEY,
    identity_id varchar(64) NOT NULL,
    display_name varchar(160) NOT NULL,
    active boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT uk_pos_users_identity UNIQUE (identity_id),
    CONSTRAINT ck_pos_users_identity_nonempty CHECK (length(btrim(identity_id)) > 0)
);

CREATE TABLE pos_merchant_memberships (
    id uuid PRIMARY KEY,
    merchant_id uuid NOT NULL REFERENCES pos_merchants (id),
    user_id uuid NOT NULL REFERENCES pos_users (id),
    role varchar(20) NOT NULL CHECK (role IN ('OWNER', 'MANAGER', 'CASHIER', 'AUDITOR')),
    active boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT uk_pos_memberships_merchant_user UNIQUE (merchant_id, user_id)
);
CREATE INDEX idx_pos_memberships_user ON pos_merchant_memberships (user_id, active);

CREATE TABLE pos_store_assignments (
    id uuid PRIMARY KEY,
    merchant_id uuid NOT NULL,
    store_id uuid NOT NULL,
    user_id uuid NOT NULL,
    active boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT fk_pos_assignment_store_tenant FOREIGN KEY (merchant_id, store_id)
        REFERENCES pos_stores (merchant_id, id),
    CONSTRAINT fk_pos_assignment_member_tenant FOREIGN KEY (merchant_id, user_id)
        REFERENCES pos_merchant_memberships (merchant_id, user_id),
    CONSTRAINT uk_pos_store_assignments UNIQUE (merchant_id, store_id, user_id)
);
CREATE INDEX idx_pos_assignments_user ON pos_store_assignments (user_id, active);
