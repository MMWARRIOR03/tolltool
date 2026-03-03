-- Add admin users for system administration
-- Password hash for 'TestPass123!' using BCrypt

-- Insert admin users (skip if they already exist)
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

-- Create user roles table to assign admin privileges (if it doesn't exist)
CREATE TABLE IF NOT EXISTS user_roles (
    id BIGSERIAL PRIMARY KEY,
    user_id VARCHAR(50) NOT NULL,
    role_name VARCHAR(50) NOT NULL,
    granted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    granted_by VARCHAR(50),
    
    CONSTRAINT fk_user_roles_user FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE,
    CONSTRAINT uk_user_roles UNIQUE (user_id, role_name),
    CONSTRAINT chk_user_roles_name CHECK (role_name IN ('ROLE_USER', 'ROLE_ADMIN', 'ROLE_DEVICE'))
);

-- Create indexes for user roles (if they don't exist)
CREATE INDEX IF NOT EXISTS idx_user_roles_user ON user_roles(user_id);
CREATE INDEX IF NOT EXISTS idx_user_roles_role ON user_roles(role_name);

-- Assign admin roles (skip if they already exist)
INSERT INTO user_roles (user_id, role_name, granted_by) VALUES 
('ADMIN_001', 'ROLE_ADMIN', 'SYSTEM'),
('ADMIN_001', 'ROLE_USER', 'SYSTEM'),
('ADMIN_002', 'ROLE_ADMIN', 'SYSTEM'),
('ADMIN_002', 'ROLE_USER', 'SYSTEM')
ON CONFLICT (user_id, role_name) DO NOTHING;

-- Assign user roles to existing users (skip if they already exist)
INSERT INTO user_roles (user_id, role_name, granted_by) VALUES 
('USER_SAMPLE001', 'ROLE_USER', 'SYSTEM'),
('USER_SAMPLE002', 'ROLE_USER', 'SYSTEM'),
('USER_SAMPLE003', 'ROLE_USER', 'SYSTEM')
ON CONFLICT (user_id, role_name) DO NOTHING;