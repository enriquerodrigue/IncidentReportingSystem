-- Starter admin account so you can log in and create other users.
--   username: admin
--   password: ChangeMe!2026   (development only — change it or remove this account before deploying)
-- The value below is the BCrypt hash of that password; the plain password is never stored.

INSERT INTO users (username, email, password_hash, full_name, role, active)
VALUES ('admin', 'admin@incidents.local',
        '$2a$10$brIrrM.bNbMrtstzxJqHAOlWPTd4.hFPV/Y0gZ0KnT9ydmTaXqvjG',
        'System Administrator', 'ADMIN', TRUE);
