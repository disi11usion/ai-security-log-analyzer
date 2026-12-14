ALTER TABLE detection_task ADD COLUMN shutdown_refunded boolean NOT NULL DEFAULT false,
    ADD COLUMN contention_refunded boolean NOT NULL DEFAULT false;
ALTER TABLE alert_analysis ADD COLUMN attempt_deadline timestamptz;
UPDATE alert_analysis SET attempt_deadline=lease_until WHERE status='RUNNING';
