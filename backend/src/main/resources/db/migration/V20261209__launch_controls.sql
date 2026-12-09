CREATE TABLE runtime_mutexes (id VARCHAR(255) PRIMARY KEY);
INSERT INTO runtime_mutexes(id) VALUES ('admission');
CREATE TABLE ai_usage (
 id VARCHAR(255) PRIMARY KEY, user_id VARCHAR(255) NOT NULL, kind VARCHAR(255) NOT NULL,
 project_id VARCHAR(255), request_key VARCHAR(255) UNIQUE, status VARCHAR(255) NOT NULL,
 result_id VARCHAR(255), input_tokens BIGINT NOT NULL, output_tokens BIGINT NOT NULL,
 duration_ms BIGINT NOT NULL, cost_micros BIGINT NOT NULL, reserved_micros BIGINT NOT NULL,
 created_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_ai_usage_user_month ON ai_usage(user_id, created_at);
CREATE TABLE service_events (
 id VARCHAR(255) PRIMARY KEY, user_id VARCHAR(255), category VARCHAR(255) NOT NULL,
 message VARCHAR(2000) NOT NULL, read_by_user BOOLEAN NOT NULL, attempts INTEGER NOT NULL,
 delivered_at TIMESTAMP, next_attempt_at TIMESTAMP, created_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_events_user ON service_events(user_id, created_at);
CREATE TABLE support_tickets (
 id VARCHAR(255) PRIMARY KEY, user_id VARCHAR(255) NOT NULL, category VARCHAR(255) NOT NULL,
 subject VARCHAR(2000) NOT NULL, message VARCHAR(10000) NOT NULL, reply VARCHAR(10000),
 status VARCHAR(255) NOT NULL, assigned_to VARCHAR(255), updated_at TIMESTAMP, created_at TIMESTAMP NOT NULL
);
CREATE TABLE storage_reservations (
 id VARCHAR(255) PRIMARY KEY, user_id VARCHAR(255) NOT NULL, path VARCHAR(255), bytes BIGINT NOT NULL, created_at TIMESTAMP NOT NULL
);
CREATE TABLE refund_records (
 id VARCHAR(255) PRIMARY KEY, payment_id VARCHAR(255) NOT NULL UNIQUE, user_id VARCHAR(255) NOT NULL,
 actor VARCHAR(255) NOT NULL, status VARCHAR(255) NOT NULL, reason VARCHAR(500) NOT NULL,
 amount BIGINT NOT NULL, completed_at TIMESTAMP, created_at TIMESTAMP NOT NULL
);
CREATE TABLE rate_windows (id VARCHAR(255) PRIMARY KEY, window_start BIGINT NOT NULL, hits INTEGER NOT NULL);
INSERT INTO storage_reservations(id,user_id,path,bytes,created_at)
SELECT 'legacy-' || id, created_by, storage_path, COALESCE(file_size,0), created_at FROM transcriptions WHERE created_by IS NOT NULL AND storage_path IS NOT NULL;
-- Preserve historical transcription usage independently of source deletion.
INSERT INTO ai_usage(id,user_id,kind,project_id,status,input_tokens,output_tokens,duration_ms,cost_micros,reserved_micros,created_at)
SELECT 'legacy-' || id, created_by, 'STT', project_id, 'LEGACY', 0, 0, COALESCE(duration_ms,0), 0, 0, created_at
FROM transcriptions WHERE created_by IS NOT NULL;
