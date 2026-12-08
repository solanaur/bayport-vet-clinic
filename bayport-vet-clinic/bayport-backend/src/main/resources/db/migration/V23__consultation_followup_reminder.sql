-- Consultation follow-up scheduling + link reminders back to the visit.
ALTER TABLE consultations ADD COLUMN IF NOT EXISTS follow_up_date DATE;
ALTER TABLE consultations ADD COLUMN IF NOT EXISTS follow_up_advance_days INT;

ALTER TABLE reminder ADD COLUMN IF NOT EXISTS consultation_id BIGINT;

CREATE INDEX IF NOT EXISTS idx_reminder_consultation_id ON reminder (consultation_id);
