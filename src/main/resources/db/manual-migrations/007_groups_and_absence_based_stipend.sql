-- Groups/tracks, enrolment window, one attendance rule set and absence-based stipends.
--
-- Run once against an existing database BEFORE deploying the version that needs it:
--   psql "$DATABASE_URL" -v ON_ERROR_STOP=1 -f 007_groups_and_absence_based_stipend.sql
-- Safe to re-run. Then call the attendance service's
--   POST /api/v1/admin/stipend-sync/students
-- so every student arrives with their group, track and enrolment dates (earlier
-- registrations were rejected because their events lacked names and dates).
BEGIN;

-- 1. Attendance statuses are now the attendance service's own names.
--    EXCUSED and APPROVED_HALF_DAY no longer exist; stop if any are stored, so they can
--    be resolved by hand instead of being silently re-valued.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM stipend_attendance WHERE status IN ('EXCUSED', 'APPROVED_HALF_DAY')) THEN
        RAISE EXCEPTION 'stipend_attendance has EXCUSED or APPROVED_HALF_DAY rows; decide what they become '
            '(PRESENT, ABSENT or ABSENT_COMMUNICATED) and update them before running this migration';
    END IF;
END
$$;

ALTER TABLE stipend_attendance DROP CONSTRAINT IF EXISTS stipend_attendance_status_check;
ALTER TABLE stipend_attendance ALTER COLUMN status TYPE VARCHAR(32);
UPDATE stipend_attendance SET status = 'LATE_PRESENT' WHERE status = 'LATE';

-- 2. Group, track and trainer of each attendance record.
ALTER TABLE stipend_attendance
    ADD COLUMN IF NOT EXISTS group_id             UUID,
    ADD COLUMN IF NOT EXISTS track_id             UUID,
    ADD COLUMN IF NOT EXISTS session_trainer_name VARCHAR(255);
CREATE INDEX IF NOT EXISTS idx_stipend_attendance_group_date ON stipend_attendance (group_id, date);

-- 3. Students: group, track and enrolment window. Names may be empty until the student
--    completes their profile in the attendance app.
ALTER TABLE stipend_students
    ADD COLUMN IF NOT EXISTS group_id    UUID,
    ADD COLUMN IF NOT EXISTS group_name  VARCHAR(255),
    ADD COLUMN IF NOT EXISTS track_id    UUID,
    ADD COLUMN IF NOT EXISTS track_name  VARCHAR(255),
    ADD COLUMN IF NOT EXISTS enrolled_on DATE,
    ADD COLUMN IF NOT EXISTS left_on     DATE;
ALTER TABLE stipend_students ALTER COLUMN first_name DROP NOT NULL;
ALTER TABLE stipend_students ALTER COLUMN last_name DROP NOT NULL;

-- 4. Absence-based stipend fields.
ALTER TABLE monthly_stipends
    ADD COLUMN IF NOT EXISTS daily_value   NUMERIC(19, 4),
    ADD COLUMN IF NOT EXISTS late_days     INTEGER,
    ADD COLUMN IF NOT EXISTS unmarked_days INTEGER,
    ADD COLUMN IF NOT EXISTS group_id      UUID;

-- 5. Run report: unmarked days, skipped cohorts and students of the latest calculation.
CREATE TABLE IF NOT EXISTS monthly_stipend_run_issues (
    id           UUID PRIMARY KEY,
    period_year  INTEGER     NOT NULL,
    period_month INTEGER     NOT NULL,
    run_id       UUID,
    issue_type   VARCHAR(32) NOT NULL,
    cohort_id    UUID,
    student_id   UUID,
    student_name VARCHAR(255),
    group_id     UUID,
    group_name   VARCHAR(255),
    track_id     UUID,
    track_name   VARCHAR(255),
    issue_date   DATE,
    trainer_name VARCHAR(255),
    reason       VARCHAR(1000),
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_run_issue_period ON monthly_stipend_run_issues (period_year, period_month);

-- Tiers (stipend_tiers) are kept untouched as history; they no longer affect pay.
-- APPROVED, PAID and CANCELLED stipends are not modified.

COMMIT;
