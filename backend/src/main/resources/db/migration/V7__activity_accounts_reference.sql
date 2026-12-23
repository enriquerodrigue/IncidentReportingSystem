-- 1) Activity timeline: one row per thing that happened to a report (comments live in incident_comments).
CREATE TABLE incident_events (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    incident_id BIGINT       NOT NULL,
    actor_id    BIGINT       NOT NULL,
    type        VARCHAR(40)  NOT NULL,   -- SUBMITTED, SUPERVISOR_REVIEWED, ADMIN_REVIEWED, ASSIGNED, STATUS_CHANGED, ...
    detail      VARCHAR(255) NULL,       -- e.g. the new status, or who it was assigned to
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_events_incident FOREIGN KEY (incident_id) REFERENCES incidents (id) ON DELETE CASCADE,
    CONSTRAINT fk_events_actor    FOREIGN KEY (actor_id)    REFERENCES users (id)
);
CREATE INDEX idx_events_incident ON incident_events (incident_id, created_at);

-- Rebuild the history we can already see for existing reports
INSERT INTO incident_events (incident_id, actor_id, type, created_at)
SELECT id, reported_by, 'SUBMITTED', reported_at FROM incidents;

INSERT INTO incident_events (incident_id, actor_id, type, created_at)
SELECT id, supervisor_reviewed_by, 'SUPERVISOR_REVIEWED', supervisor_reviewed_at
FROM incidents WHERE supervisor_reviewed_at IS NOT NULL AND supervisor_reviewed_by IS NOT NULL;

INSERT INTO incident_events (incident_id, actor_id, type, created_at)
SELECT id, reviewed_by, 'ADMIN_REVIEWED', reviewed_at
FROM incidents WHERE reviewed_at IS NOT NULL AND reviewed_by IS NOT NULL;

-- Searching/filtering the reports list
CREATE INDEX idx_incidents_severity_occurred ON incidents (severity, occurred_at);
CREATE INDEX idx_incidents_assigned ON incidents (assigned_to, reported_at);

-- 2) Accounts created by an admin must replace their temporary password at first login.
--    Existing accounts are left alone.
ALTER TABLE users ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT FALSE;

-- 3) Locations and incident types are retired instead of deleted, so old reports keep their values.
ALTER TABLE locations ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE incident_types ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE;
