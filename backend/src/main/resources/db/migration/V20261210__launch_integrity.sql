-- Merge duplicate queued paths before enforcing idempotent file deletion jobs.
UPDATE privacy_file_jobs a SET
 attempts=(SELECT max(b.attempts) FROM privacy_file_jobs b WHERE b.path=a.path),
 next_attempt_at=CASE WHEN EXISTS (SELECT 1 FROM privacy_file_jobs b WHERE b.path=a.path AND b.next_attempt_at IS NULL)
                      THEN NULL ELSE (SELECT min(b.next_attempt_at) FROM privacy_file_jobs b WHERE b.path=a.path) END,
 last_attempt_at=(SELECT max(b.last_attempt_at) FROM privacy_file_jobs b WHERE b.path=a.path),
 account_id=coalesce(a.account_id,(SELECT max(b.account_id) FROM privacy_file_jobs b WHERE b.path=a.path))
WHERE EXISTS (SELECT 1 FROM privacy_file_jobs b WHERE b.path=a.path AND b.id<>a.id);
DELETE FROM privacy_file_jobs a WHERE EXISTS
 (SELECT 1 FROM privacy_file_jobs b WHERE b.path=a.path AND (b.created_at<a.created_at OR (b.created_at=a.created_at AND b.id<a.id)));
CREATE UNIQUE INDEX uq_privacy_file_jobs_path ON privacy_file_jobs(path);

ALTER TABLE ai_usage ALTER COLUMN user_id DROP NOT NULL;
ALTER TABLE ai_usage ADD COLUMN input_fingerprint VARCHAR(255);
ALTER TABLE support_tickets ADD COLUMN identity_verified_at TIMESTAMP;
ALTER TABLE admin_audits ADD COLUMN reason VARCHAR(500);

CREATE TABLE payment_webhook_events (
  id VARCHAR(255) PRIMARY KEY, event_key VARCHAR(255) NOT NULL UNIQUE,
  event_type VARCHAR(100) NOT NULL, order_fingerprint VARCHAR(64), outcome VARCHAR(40) NOT NULL,
  received_at TIMESTAMP NOT NULL, processed_at TIMESTAMP, detail VARCHAR(255)
);
CREATE INDEX idx_webhook_events_time ON payment_webhook_events(received_at);
