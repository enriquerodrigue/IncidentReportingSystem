-- Admins can mark a report as reviewed. NULL = not reviewed yet.
ALTER TABLE incidents ADD COLUMN reviewed_at TIMESTAMP NULL;
ALTER TABLE incidents ADD COLUMN reviewed_by BIGINT NULL;
ALTER TABLE incidents ADD CONSTRAINT fk_incidents_reviewer FOREIGN KEY (reviewed_by) REFERENCES users (id);

-- "Needs review" filter, and each officer's own reports newest first
CREATE INDEX idx_incidents_reviewed_reported ON incidents (reviewed_at, reported_at);
CREATE INDEX idx_incidents_reporter_reported ON incidents (reported_by, reported_at);
