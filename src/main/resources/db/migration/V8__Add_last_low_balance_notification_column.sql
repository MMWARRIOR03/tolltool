-- Add last_low_balance_notification column to users table
-- This column tracks when the last low balance notification was sent to prevent spam

ALTER TABLE users 
ADD COLUMN last_low_balance_notification TIMESTAMP NULL;

-- Add index for efficient querying during balance monitoring
CREATE INDEX idx_users_last_low_balance_notification 
ON users(last_low_balance_notification);

-- Add comment to document the column purpose
COMMENT ON COLUMN users.last_low_balance_notification IS 'Timestamp of the last low balance notification sent to prevent spam notifications';