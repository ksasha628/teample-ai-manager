ALTER TABLE privacy_file_jobs ADD COLUMN attempts INTEGER NOT NULL DEFAULT 0;
ALTER TABLE privacy_file_jobs ADD COLUMN next_attempt_at TIMESTAMP;
ALTER TABLE privacy_file_jobs ADD COLUMN last_attempt_at TIMESTAMP;
ALTER TABLE privacy_file_jobs ADD COLUMN last_error VARCHAR(255);
CREATE INDEX idx_privacy_jobs_retry ON privacy_file_jobs(next_attempt_at, created_at);
ALTER TABLE service_accounts ADD COLUMN deletion_attempts INTEGER NOT NULL DEFAULT 0;
ALTER TABLE service_accounts ADD COLUMN deletion_last_attempt_at TIMESTAMP;
ALTER TABLE service_accounts ADD COLUMN deletion_last_error VARCHAR(255);
CREATE TABLE admin_audits (
    id VARCHAR(255) PRIMARY KEY, actor VARCHAR(255) NOT NULL,
    action VARCHAR(255) NOT NULL, target VARCHAR(255) NOT NULL,
    result VARCHAR(255) NOT NULL, performed_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_admin_audits_time ON admin_audits(performed_at);
