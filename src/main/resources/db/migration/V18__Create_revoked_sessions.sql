CREATE TABLE revoked_sessions (
    session_id UUID PRIMARY KEY,
    revoked_at TIMESTAMP NOT NULL
);
