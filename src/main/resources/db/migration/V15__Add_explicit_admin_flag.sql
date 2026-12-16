-- Existing accounts are not automatically promoted; administrators must be provisioned explicitly.
ALTER TABLE users ADD COLUMN IF NOT EXISTS is_admin BOOLEAN NOT NULL DEFAULT FALSE;
