-- Each officer can be assigned to one supervisor (set by admins on Manage users).
ALTER TABLE users ADD COLUMN supervisor_id BIGINT NULL;
ALTER TABLE users ADD CONSTRAINT fk_users_supervisor FOREIGN KEY (supervisor_id) REFERENCES users (id);
CREATE INDEX idx_users_supervisor ON users (supervisor_id);

-- Two-step review: the officer's supervisor reviews first, then an admin.
--   requires_supervisor_review: TRUE when an officer wrote the report (fixed at submission time).
--                               Reports by supervisors and admins go straight to the admin step.
--   supervisor_reviewed_*:      the supervisor step. The existing reviewed_* columns are the admin step.
ALTER TABLE incidents ADD COLUMN requires_supervisor_review BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE incidents ADD COLUMN supervisor_reviewed_at TIMESTAMP NULL;
ALTER TABLE incidents ADD COLUMN supervisor_reviewed_by BIGINT NULL;
ALTER TABLE incidents ADD CONSTRAINT fk_incidents_supervisor_reviewer FOREIGN KEY (supervisor_reviewed_by) REFERENCES users (id);
CREATE INDEX idx_incidents_review_stage ON incidents (reviewed_at, requires_supervisor_review, supervisor_reviewed_at);

-- Existing reports written by officers now need the supervisor step too
-- (ones an admin already reviewed stay reviewed).
UPDATE incidents
SET requires_supervisor_review = TRUE
WHERE reported_by IN (SELECT id FROM users WHERE role = 'OFFICER');
