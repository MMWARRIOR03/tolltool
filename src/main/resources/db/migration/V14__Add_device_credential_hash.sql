-- Existing devices must be provisioned with a new secret before authentication.
ALTER TABLE vehicles ADD COLUMN IF NOT EXISTS device_secret_hash VARCHAR(100);
ALTER TABLE vehicles ADD COLUMN IF NOT EXISTS device_credential_version VARCHAR(36);
