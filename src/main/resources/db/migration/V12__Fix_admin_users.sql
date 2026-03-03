-- Fix admin users - ensure they exist with correct password hash
-- This migration ensures admin users are created even if V11 failed

-- Insert admin users with correct password hash for 'TestPass123!'
INSERT INTO users (
    user_id, email, phone_number, first_name, last_name, 
    account_balance, low_balance_threshold, status, 
    email_verified, phone_verified, password_hash,
    city, state, pincode, created_at, updated_at
) VALUES 
(
    'ADMIN_001', 'admin@tollsystem.com', '+919999999999', 
    'System', 'Administrator', 10000.00, 1000.00, 'ACTIVE', 
    TRUE, TRUE, '$2b$12$QQhTv88o/YE8TX0JztVU0ucOpKZTDq/Zb/zVgeS6x.cf.SDAXRP2G',
    'Mumbai', 'Maharashtra', '400001', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
),
(
    'ADMIN_002', 'superadmin@tollsystem.com', '+919999999998', 
    'Super', 'Admin', 10000.00, 1000.00, 'ACTIVE', 
    TRUE, TRUE, '$2b$12$QQhTv88o/YE8TX0JztVU0ucOpKZTDq/Zb/zVgeS6x.cf.SDAXRP2G',
    'Delhi', 'Delhi', '110001', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
)
ON CONFLICT (user_id) DO UPDATE SET
    password_hash = EXCLUDED.password_hash,
    updated_at = CURRENT_TIMESTAMP;

-- Ensure admin roles exist
INSERT INTO user_roles (user_id, role_name, granted_by) VALUES 
('ADMIN_001', 'ROLE_ADMIN', 'SYSTEM'),
('ADMIN_001', 'ROLE_USER', 'SYSTEM'),
('ADMIN_002', 'ROLE_ADMIN', 'SYSTEM'),
('ADMIN_002', 'ROLE_USER', 'SYSTEM')
ON CONFLICT (user_id, role_name) DO NOTHING;