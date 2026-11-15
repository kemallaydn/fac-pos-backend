-- Official identity-login v1.0.0 released schema snapshot.
-- Source: identity-login-jpa/src/main/resources/schema/identity-login-schema.sql
-- Git blob: 649e4bfc8db822037e830db3262dd4c1bce8a364
-- Only stored in FAC POS Flyway migration; original shared library is unmodified.
create table identity_login_identities (
    id varchar(64) primary key,
    status varchar(32) not null,
    created_at timestamp not null,
    activated_at timestamp null,
    blocked_at timestamp null,
    metadata_json text null,
    updated_at timestamp not null
);

create table identity_login_local_methods (
    id varchar(64) primary key,
    identity_id varchar(64) not null,
    method_type varchar(16) not null,
    normalized_value varchar(255) not null,
    display_value varchar(255) not null,
    is_verified boolean not null,
    password_hash text null,
    created_at timestamp not null,
    verified_at timestamp null,
    last_login_at timestamp null,
    failed_password_attempts integer not null,
    locked_until timestamp null,
    updated_at timestamp not null
);
create unique index idx_identity_login_local_method_unique on identity_login_local_methods(method_type, normalized_value);
create index idx_identity_login_local_method_identity on identity_login_local_methods(identity_id);

create table identity_login_provider_accounts (
    id varchar(64) primary key,
    identity_id varchar(64) not null,
    provider_type varchar(16) not null,
    provider_user_id varchar(255) not null,
    email varchar(255) null,
    email_verified boolean not null,
    display_name varchar(255) null,
    picture_url text null,
    linked_at timestamp not null,
    metadata_json text null,
    updated_at timestamp not null
);
create unique index idx_identity_login_provider_unique on identity_login_provider_accounts(provider_type, provider_user_id);
create index idx_identity_login_provider_identity on identity_login_provider_accounts(identity_id);

create table identity_login_sessions (
    id varchar(64) primary key,
    identity_id varchar(64) not null,
    subject varchar(255) not null,
    auth_method varchar(64) not null,
    linked_methods_json text null,
    platform varchar(64) null,
    user_agent text null,
    ip_address varchar(128) null,
    status varchar(32) not null,
    created_at timestamp not null,
    last_used_at timestamp null,
    expires_at timestamp null,
    revoked_at timestamp null,
    metadata_json text null,
    updated_at timestamp not null
);
create index idx_identity_login_session_identity on identity_login_sessions(identity_id, status);
create index idx_identity_login_session_status on identity_login_sessions(status);

create table identity_login_refresh_tokens (
    id varchar(64) primary key,
    session_id varchar(64) not null,
    family_id varchar(64) not null,
    token_hash varchar(255) not null,
    created_at timestamp not null,
    expires_at timestamp not null,
    rotated_at timestamp null,
    revoked_at timestamp null,
    replaced_by_id varchar(64) null,
    updated_at timestamp not null
);
create unique index idx_identity_login_refresh_token_hash on identity_login_refresh_tokens(token_hash);
create index idx_identity_login_refresh_family on identity_login_refresh_tokens(family_id);
create index idx_identity_login_refresh_session on identity_login_refresh_tokens(session_id);

create table identity_login_otp_challenges (
    id varchar(64) primary key,
    identity_id varchar(64) null,
    local_method_id varchar(64) null,
    target_type varchar(16) not null,
    normalized_target varchar(255) not null,
    masked_target varchar(255) not null,
    channel varchar(16) not null,
    purpose varchar(32) not null,
    code_hash text not null,
    sent_at timestamp not null,
    cooldown_until timestamp null,
    expires_at timestamp not null,
    verified_at timestamp null,
    revoked_at timestamp null,
    attempt_count integer not null,
    provider_message_id varchar(255) null,
    updated_at timestamp not null
);
create index idx_identity_login_otp_lookup on identity_login_otp_challenges(target_type, normalized_target, purpose);
create index idx_identity_login_otp_identity on identity_login_otp_challenges(identity_id);
