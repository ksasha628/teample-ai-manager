-- REVIEW ONLY until deployment approval. This file has NOT been applied by the agent.
-- Additive schema; no existing user is assumed to have consented.
create table service_accounts (
    user_id varchar(255) primary key,
    revision bigint,
    status varchar(255) not null,
    terms_version varchar(255), privacy_version varchar(255),
    accepted_at timestamp, age_confirmed boolean not null, marketing boolean not null,
    deletion_requested_at timestamp, deleted_at timestamp
);
create index idx_service_accounts_status on service_accounts(status);
create table consent_events (
    id varchar(255) primary key, user_id varchar(255) not null,
    item varchar(255) not null, document_version varchar(255) not null,
    agreed boolean not null, recorded_at timestamp not null
);
create index idx_consent_events_user_time on consent_events(user_id, recorded_at);
create table privacy_file_jobs (
    id varchar(255) primary key, path varchar(1000) not null,
    account_id varchar(255), created_at timestamp not null
);
create table legal_retention_records (
    id varchar(255) primary key, encrypted_payload text not null,
    basis varchar(255) not null, expires_at timestamp not null
);
create index idx_legal_retention_expiry on legal_retention_records(expires_at);
alter table projects add column sources_deleted_at timestamp;
