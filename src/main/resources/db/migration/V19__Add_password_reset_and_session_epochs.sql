CREATE TABLE user_session_epochs (
    user_id VARCHAR(50) PRIMARY KEY REFERENCES users(user_id),
    epoch UUID NOT NULL
);
CREATE TABLE password_reset_tokens (
    token_hash VARCHAR(64) PRIMARY KEY,
    user_id VARCHAR(50) NOT NULL REFERENCES users(user_id),
    expires_at TIMESTAMP NOT NULL,
    used_at TIMESTAMP
);
CREATE INDEX idx_password_reset_tokens_user ON password_reset_tokens(user_id);
