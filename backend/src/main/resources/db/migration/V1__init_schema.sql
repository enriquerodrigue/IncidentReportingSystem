-- Initial normalized schema for the Incident Reporting System

CREATE TABLE users (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    username      VARCHAR(50)  NOT NULL,
    email         VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    full_name     VARCHAR(100) NOT NULL,
    role          VARCHAR(20)  NOT NULL,              -- OFFICER | SUPERVISOR | ADMIN
    active        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_users_username UNIQUE (username),
    CONSTRAINT uk_users_email UNIQUE (email)
);

CREATE TABLE locations (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    name        VARCHAR(100) NOT NULL,
    building    VARCHAR(100),
    floor       VARCHAR(20),
    PRIMARY KEY (id),
    CONSTRAINT uk_locations_name UNIQUE (name)
);

CREATE TABLE incident_types (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    name        VARCHAR(100) NOT NULL,
    description VARCHAR(255),
    PRIMARY KEY (id),
    CONSTRAINT uk_incident_types_name UNIQUE (name)
);

CREATE TABLE incidents (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    title         VARCHAR(200) NOT NULL,
    description   TEXT         NOT NULL,
    severity      VARCHAR(20)  NOT NULL,              -- LOW | MEDIUM | HIGH | CRITICAL
    status        VARCHAR(20)  NOT NULL,              -- OPEN | IN_PROGRESS | RESOLVED | CLOSED
    occurred_at   TIMESTAMP    NOT NULL,
    reported_at   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    resolved_at   TIMESTAMP    NULL,
    location_id   BIGINT       NOT NULL,
    type_id       BIGINT       NOT NULL,
    reported_by   BIGINT       NOT NULL,
    assigned_to   BIGINT       NULL,
    resolution    TEXT         NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_incidents_location FOREIGN KEY (location_id) REFERENCES locations (id),
    CONSTRAINT fk_incidents_type     FOREIGN KEY (type_id)     REFERENCES incident_types (id),
    CONSTRAINT fk_incidents_reporter FOREIGN KEY (reported_by) REFERENCES users (id),
    CONSTRAINT fk_incidents_assignee FOREIGN KEY (assigned_to) REFERENCES users (id)
);

-- Indexes for dashboard filters and trend queries (location / type / time of day)
CREATE INDEX idx_incidents_status_occurred   ON incidents (status, occurred_at);
CREATE INDEX idx_incidents_location_occurred ON incidents (location_id, occurred_at);
CREATE INDEX idx_incidents_type_occurred     ON incidents (type_id, occurred_at);
CREATE INDEX idx_incidents_assigned_status   ON incidents (assigned_to, status);

CREATE TABLE incident_comments (
    id          BIGINT    NOT NULL AUTO_INCREMENT,
    incident_id BIGINT    NOT NULL,
    author_id   BIGINT    NOT NULL,
    body        TEXT      NOT NULL,
    created_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_comments_incident FOREIGN KEY (incident_id) REFERENCES incidents (id) ON DELETE CASCADE,
    CONSTRAINT fk_comments_author   FOREIGN KEY (author_id)   REFERENCES users (id)
);

CREATE INDEX idx_comments_incident ON incident_comments (incident_id, created_at);
