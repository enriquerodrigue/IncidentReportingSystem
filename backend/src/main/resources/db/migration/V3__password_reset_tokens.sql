-- One row per "forgot password" request.
-- Only a SHA-256 hash of the token is stored, so a leaked database can't be used to reset passwords.

CREATE TABLE password_reset_tokens (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    user_id     BIGINT      NOT NULL,
    token_hash  VARCHAR(64) NOT NULL,   -- hex SHA-256 of the token in the emailed link
    expires_at  TIMESTAMP   NOT NULL,
    used_at     TIMESTAMP   NULL,       -- set once the token has been used (single use)
    created_at  TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_password_reset_token_hash UNIQUE (token_hash),
    CONSTRAINT fk_password_reset_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX idx_password_reset_user ON password_reset_tokens (user_id, used_at);
