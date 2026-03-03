-- Create users table for user account management
CREATE TABLE users (
    user_id VARCHAR(50) PRIMARY KEY,
    email VARCHAR(100) NOT NULL UNIQUE,
    phone_number VARCHAR(15) NOT NULL UNIQUE,
    first_name VARCHAR(50) NOT NULL,
    last_name VARCHAR(50) NOT NULL,
    account_balance DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    low_balance_threshold DECIMAL(10,2) NOT NULL DEFAULT 100.00,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    phone_verified BOOLEAN NOT NULL DEFAULT FALSE,
    notification_preferences TEXT,
    last_login_at TIMESTAMP,
    password_hash VARCHAR(255),
    profile_image_url VARCHAR(500),
    address VARCHAR(500),
    city VARCHAR(50),
    state VARCHAR(50),
    pincode VARCHAR(10),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    
    CONSTRAINT chk_users_balance CHECK (account_balance >= 0),
    CONSTRAINT chk_users_threshold CHECK (low_balance_threshold >= 0),
    CONSTRAINT chk_users_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'SUSPENDED', 'BLOCKED')),
    CONSTRAINT chk_users_email CHECK (email REGEXP '^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$'),
    CONSTRAINT chk_users_phone CHECK (phone_number REGEXP '^\\+91[6-9][0-9]{9}$'),
    CONSTRAINT chk_users_pincode CHECK (pincode IS NULL OR pincode REGEXP '^[1-9][0-9]{5}$')
);

-- Create indexes for users table
CREATE INDEX idx_users_email ON users(email);
CREATE INDEX idx_users_phone ON users(phone_number);
CREATE INDEX idx_users_status ON users(status);
CREATE INDEX idx_users_created_at ON users(created_at);
CREATE INDEX idx_users_last_login ON users(last_login_at);
CREATE INDEX idx_users_balance ON users(account_balance);
CREATE INDEX idx_users_low_balance ON users(low_balance_threshold);
CREATE INDEX idx_users_city_state ON users(city, state);

-- Update vehicles table to reference users table
ALTER TABLE vehicles 
ADD CONSTRAINT fk_vehicles_owner 
FOREIGN KEY (owner_id) REFERENCES users(user_id) 
ON DELETE RESTRICT ON UPDATE CASCADE;

-- Create account balance history table for audit trail
CREATE TABLE account_balance_history (
    history_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id VARCHAR(50) NOT NULL,
    transaction_type VARCHAR(20) NOT NULL,
    amount DECIMAL(10,2) NOT NULL,
    previous_balance DECIMAL(10,2) NOT NULL,
    new_balance DECIMAL(10,2) NOT NULL,
    transaction_reference VARCHAR(100),
    payment_method VARCHAR(20),
    notes TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(50),
    
    CONSTRAINT fk_balance_history_user FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE,
    CONSTRAINT chk_balance_history_type CHECK (transaction_type IN ('TOP_UP', 'DEDUCTION', 'REFUND', 'ADJUSTMENT')),
    CONSTRAINT chk_balance_history_amount CHECK (amount != 0),
    CONSTRAINT chk_balance_history_balances CHECK (previous_balance >= 0 AND new_balance >= 0)
);

-- Create indexes for account balance history
CREATE INDEX idx_balance_history_user ON account_balance_history(user_id);
CREATE INDEX idx_balance_history_type ON account_balance_history(transaction_type);
CREATE INDEX idx_balance_history_created_at ON account_balance_history(created_at);
CREATE INDEX idx_balance_history_reference ON account_balance_history(transaction_reference);

-- Create user sessions table for login tracking
CREATE TABLE user_sessions (
    session_id VARCHAR(100) PRIMARY KEY,
    user_id VARCHAR(50) NOT NULL,
    device_info VARCHAR(500),
    ip_address VARCHAR(45),
    user_agent TEXT,
    login_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_activity TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    logout_time TIMESTAMP NULL,
    session_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    
    CONSTRAINT fk_sessions_user FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE,
    CONSTRAINT chk_sessions_status CHECK (session_status IN ('ACTIVE', 'EXPIRED', 'LOGGED_OUT'))
);

-- Create indexes for user sessions
CREATE INDEX idx_sessions_user ON user_sessions(user_id);
CREATE INDEX idx_sessions_status ON user_sessions(session_status);
CREATE INDEX idx_sessions_login_time ON user_sessions(login_time);
CREATE INDEX idx_sessions_last_activity ON user_sessions(last_activity);

-- Create user notifications table
CREATE TABLE user_notifications (
    notification_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id VARCHAR(50) NOT NULL,
    notification_type VARCHAR(50) NOT NULL,
    title VARCHAR(200) NOT NULL,
    message TEXT NOT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    priority VARCHAR(20) NOT NULL DEFAULT 'NORMAL',
    category VARCHAR(50),
    related_entity_type VARCHAR(50),
    related_entity_id VARCHAR(100),
    scheduled_at TIMESTAMP,
    sent_at TIMESTAMP,
    read_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    
    CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE,
    CONSTRAINT chk_notifications_priority CHECK (priority IN ('LOW', 'NORMAL', 'HIGH', 'CRITICAL'))
);

-- Create indexes for user notifications
CREATE INDEX idx_notifications_user ON user_notifications(user_id);
CREATE INDEX idx_notifications_type ON user_notifications(notification_type);
CREATE INDEX idx_notifications_read ON user_notifications(is_read);
CREATE INDEX idx_notifications_priority ON user_notifications(priority);
CREATE INDEX idx_notifications_created_at ON user_notifications(created_at);
CREATE INDEX idx_notifications_category ON user_notifications(category);

-- Insert sample users for testing
INSERT INTO users (
    user_id, email, phone_number, first_name, last_name, 
    account_balance, low_balance_threshold, status, 
    email_verified, phone_verified, city, state, pincode
) VALUES 
(
    'USER_SAMPLE001', 'john.doe@example.com', '+919876543210', 
    'John', 'Doe', 1000.00, 100.00, 'ACTIVE', 
    TRUE, TRUE, 'Mumbai', 'Maharashtra', '400001'
),
(
    'USER_SAMPLE002', 'jane.smith@example.com', '+919876543211', 
    'Jane', 'Smith', 500.00, 150.00, 'ACTIVE', 
    TRUE, FALSE, 'Delhi', 'Delhi', '110001'
),
(
    'USER_SAMPLE003', 'bob.wilson@example.com', '+919876543212', 
    'Bob', 'Wilson', 50.00, 100.00, 'ACTIVE', 
    FALSE, TRUE, 'Bangalore', 'Karnataka', '560001'
);

-- Update existing vehicles to reference sample users
UPDATE vehicles SET owner_id = 'USER_SAMPLE001' WHERE vehicle_id = 'MH01AB1234';
UPDATE vehicles SET owner_id = 'USER_SAMPLE002' WHERE vehicle_id = 'DL02CD5678';
UPDATE vehicles SET owner_id = 'USER_SAMPLE003' WHERE vehicle_id = 'KA03EF9012';

-- Insert sample balance history
INSERT INTO account_balance_history (
    user_id, transaction_type, amount, previous_balance, new_balance, 
    transaction_reference, payment_method, notes, created_by
) VALUES 
(
    'USER_SAMPLE001', 'TOP_UP', 1000.00, 0.00, 1000.00, 
    'TOPUP_INITIAL001', 'UPI', 'Initial account setup', 'SYSTEM'
),
(
    'USER_SAMPLE002', 'TOP_UP', 500.00, 0.00, 500.00, 
    'TOPUP_INITIAL002', 'CREDIT_CARD', 'Initial account setup', 'SYSTEM'
),
(
    'USER_SAMPLE003', 'TOP_UP', 50.00, 0.00, 50.00, 
    'TOPUP_INITIAL003', 'NET_BANKING', 'Initial account setup', 'SYSTEM'
);

-- Insert sample notifications
INSERT INTO user_notifications (
    user_id, notification_type, title, message, priority, category
) VALUES 
(
    'USER_SAMPLE001', 'WELCOME', 'Welcome to GPS Toll System', 
    'Your account has been successfully created. Start by registering your vehicles.', 
    'NORMAL', 'ACCOUNT'
),
(
    'USER_SAMPLE002', 'WELCOME', 'Welcome to GPS Toll System', 
    'Your account has been successfully created. Start by registering your vehicles.', 
    'NORMAL', 'ACCOUNT'
),
(
    'USER_SAMPLE003', 'LOW_BALANCE', 'Low Account Balance Alert', 
    'Your account balance is ₹50.00. Please top up to continue using toll services.', 
    'HIGH', 'PAYMENT'
);