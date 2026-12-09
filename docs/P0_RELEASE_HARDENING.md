# P0 release hardening status (2026-12-09)

## Implemented in code

- Withdrawal now anonymizes AI usage linkage while keeping aggregate cost/token rows, anonymizes support records, and removes storage-reservation user linkage. File jobs carry the withdrawal account through deduplicated enqueue so Auth deletion waits for queued media deletion.
- Privacy redaction ignores client identity claims. The requester must own a privacy ticket, complete recent signed Supabase password/OTP verification, and be a member of the target project. Operator action is audited.
- File deletion paths are unique in the database; enqueue is idempotent, retry state is retained, and successful deletion clears matching storage reservations.
- Stale pending payments are visible to operators and can be reconciled by querying Toss. Unknown remote outcomes remain pending; no new charge is submitted by reconciliation.
- Webhook receipts are persisted without raw payload/PII. Event IDs are deduplicated; unknown orders are retained and alerted; local transitions use the canonical Toss lookup.
- AI idempotency keys are distinct from input fingerprints, are scoped to user/project, and different input on a reused key returns 409. Usage rows expire only when a configured retention value is supplied.
- API limits include the resolved client IP and authenticated user. Forwarding headers are not trusted by application code; per-identity DB locks avoid a single rate-limit mutex.
- Support retention is configurable and applies only to resolved/rejected tickets. Operator audit actor/target IDs are hashed; reasons are bounded and common email/phone formats are redacted.
- Playwright smoke coverage and encrypted PostgreSQL/media backup and isolated restore helper scripts are included.

## Still incomplete or policy/configuration dependent

- AI generation counts and provider-call/cost usage remain represented by a shared ledger row. Cached reuse does not add a row, but a separate user-generation counter and provider-call ledger are still needed for clean reporting. Global AI budget reservation remains serialized to protect the global cap; stale RUNNING/SUBMITTED reconciliation and overage settlement need a provider-specific recovery design.
- Refund processing is idempotently queried before retry and records PENDING/DONE state, but broader provider-error recovery and crash-window integration tests are still required.
- Converted temporary-file deletion failures under the media root now enter the same retry queue; failures outside that root raise an operator event and still require manual cleanup.
- Playwright currently covers password-recovery UI only. Signup, authenticated project/AI, billing, and withdrawal E2E need isolated Supabase/Toss test credentials and deterministic test fixtures.
- `scripts/verify-restore.sh` checks a media archive and restores PostgreSQL to an explicitly marked isolated database; it does not validate application-level media references. Schedule/retention/alerting for backup artifacts still needs an operations owner.
- The 90-day trash cleanup currently shares the privacy lifecycle scheduler and requires `PRIVACY_DELETION_ENABLED=true`; validate scheduling and retention policy before enabling it.

## Settings requiring an internal decision

- `app.ai.free-monthly-count`, `app.ai.premium-monthly-count`, premium STT minutes, AI rates/budget, and `app.ai.usage-retention-days` (unset AI limits now fail closed).
- `app.media.user-quota-bytes` and `app.media.total-quota-bytes` (unset upload limits now fail closed).
- `app.support.retention-days` and retention for privacy request records, admin audits, security logs, and backups.
- `PRIVACY_DELETION_ENABLED`, `PROJECT_RESULT_RETENTION_DAYS`, production `JPA_DDL_AUTO=validate`, backup destination/retention, and operational alert webhook.
- Toss webhook secret, verified production webhook delivery, refund contract behavior, and Supabase password-reset redirect/SMTP settings.

## Safe verification

Run backend tests against disposable H2 and frontend `npm run lint`, `npm run build`, and `npm run test:e2e`. The Flyway migration is not applied to any operating database by this change. Before production migration, take a verified backup and review duplicate `privacy_file_jobs.path` merge behavior against the target database.

Backup scripts require `DATABASE_URL`, `MEDIA_ROOT`, and an age recipient; restore requires an age identity plus a disposable restore URL and `RESTORE_TARGET_ISOLATED=true`. Do not use a production destination for restore verification.
