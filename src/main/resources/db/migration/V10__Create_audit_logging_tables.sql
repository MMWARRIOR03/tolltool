-- Migration script for creating comprehensive audit logging tables
-- Version: V10
-- Description: Create audit logging tables for toll transactions, admin actions, and system events

-- Create toll transaction audit logs table
CREATE TABLE toll_transaction_audit_logs (
    id BIGSERIAL PRIMARY KEY,
    transaction_id VARCHAR(100) NOT NULL,
    vehicle_id VARCHAR(50) NOT NULL,
    user_id VARCHAR(100),
    event_type VARCHAR(50) NOT NULL,
    transaction_status VARCHAR(50) NOT NULL,
    amount DECIMAL(10,2),
    original_amount DECIMAL(10,2),
    payment_method VARCHAR(50),
    payment_gateway_transaction_id VARCHAR(100),
    toll_zone_id VARCHAR(100),
    route_segment_id VARCHAR(100),
    distance_km DECIMAL(8,3),
    entry_latitude DECIMAL(8,6),
    entry_longitude DECIMAL(9,6),
    exit_latitude DECIMAL(8,6),
    exit_longitude DECIMAL(9,6),
    entry_time TIMESTAMP,
    exit_time TIMESTAMP,
    timestamp TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    source_ip VARCHAR(45),
    user_agent VARCHAR(500),
    pricing_details TEXT,
    fraud_analysis_result TEXT,
    error_details TEXT,
    additional_metadata TEXT,
    severity VARCHAR(50) DEFAULT 'LOW',
    correlation_id VARCHAR(100),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Create indexes for toll transaction audit logs
CREATE INDEX idx_toll_audit_timestamp ON toll_transaction_audit_logs(timestamp);
CREATE INDEX idx_toll_audit_vehicle_id ON toll_transaction_audit_logs(vehicle_id);
CREATE INDEX idx_toll_audit_transaction_id ON toll_transaction_audit_logs(transaction_id);
CREATE INDEX idx_toll_audit_event_type ON toll_transaction_audit_logs(event_type);
CREATE INDEX idx_toll_audit_status ON toll_transaction_audit_logs(transaction_status);
CREATE INDEX idx_toll_audit_correlation_id ON toll_transaction_audit_logs(correlation_id);
CREATE INDEX idx_toll_audit_user_id ON toll_transaction_audit_logs(user_id);
CREATE INDEX idx_toll_audit_severity ON toll_transaction_audit_logs(severity);

-- Create admin action audit logs table
CREATE TABLE admin_action_audit_logs (
    id BIGSERIAL PRIMARY KEY,
    admin_user_id VARCHAR(100) NOT NULL,
    admin_user_name VARCHAR(100),
    admin_role VARCHAR(100),
    action_type VARCHAR(50) NOT NULL,
    resource_type VARCHAR(50) NOT NULL,
    resource_id VARCHAR(100),
    resource_description TEXT,
    action_description TEXT,
    previous_values TEXT,
    new_values TEXT,
    timestamp TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    source_ip VARCHAR(45),
    user_agent VARCHAR(500),
    session_id VARCHAR(100),
    severity VARCHAR(50) DEFAULT 'LOW',
    justification TEXT,
    approved_by VARCHAR(100),
    approved_at TIMESTAMP,
    additional_context TEXT,
    correlation_id VARCHAR(100),
    is_successful BOOLEAN DEFAULT TRUE,
    error_message TEXT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Create indexes for admin action audit logs
CREATE INDEX idx_admin_audit_timestamp ON admin_action_audit_logs(timestamp);
CREATE INDEX idx_admin_audit_admin_id ON admin_action_audit_logs(admin_user_id);
CREATE INDEX idx_admin_audit_action_type ON admin_action_audit_logs(action_type);
CREATE INDEX idx_admin_audit_resource_type ON admin_action_audit_logs(resource_type);
CREATE INDEX idx_admin_audit_severity ON admin_action_audit_logs(severity);
CREATE INDEX idx_admin_audit_correlation_id ON admin_action_audit_logs(correlation_id);
CREATE INDEX idx_admin_audit_resource_id ON admin_action_audit_logs(resource_id);
CREATE INDEX idx_admin_audit_successful ON admin_action_audit_logs(is_successful);

-- Create system event logs table
CREATE TABLE system_event_logs (
    id BIGSERIAL PRIMARY KEY,
    event_type VARCHAR(50) NOT NULL,
    component VARCHAR(50) NOT NULL,
    severity VARCHAR(50) NOT NULL,
    message TEXT,
    details TEXT,
    timestamp TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    correlation_id VARCHAR(100),
    trace_id VARCHAR(100),
    span_id VARCHAR(100),
    metadata TEXT,
    hostname VARCHAR(100),
    environment VARCHAR(50) DEFAULT 'PRODUCTION',
    version VARCHAR(100),
    processing_time_ms BIGINT,
    memory_usage_mb BIGINT,
    cpu_usage_percent DECIMAL(5,2),
    thread_count INTEGER,
    is_resolved BOOLEAN DEFAULT FALSE,
    resolved_at TIMESTAMP,
    resolved_by VARCHAR(100),
    resolution_notes TEXT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Create indexes for system event logs
CREATE INDEX idx_system_event_timestamp ON system_event_logs(timestamp);
CREATE INDEX idx_system_event_type ON system_event_logs(event_type);
CREATE INDEX idx_system_event_severity ON system_event_logs(severity);
CREATE INDEX idx_system_event_component ON system_event_logs(component);
CREATE INDEX idx_system_event_correlation ON system_event_logs(correlation_id);
CREATE INDEX idx_system_event_trace_id ON system_event_logs(trace_id);
CREATE INDEX idx_system_event_resolved ON system_event_logs(is_resolved);
CREATE INDEX idx_system_event_hostname ON system_event_logs(hostname);
CREATE INDEX idx_system_event_environment ON system_event_logs(environment);

-- Add comments to tables
COMMENT ON TABLE toll_transaction_audit_logs IS 'Comprehensive audit trail for all toll transaction events';
COMMENT ON TABLE admin_action_audit_logs IS 'Audit trail for all administrative actions performed in the system';
COMMENT ON TABLE system_event_logs IS 'System-level event logging for monitoring and troubleshooting';

-- Add comments to key columns
COMMENT ON COLUMN toll_transaction_audit_logs.event_type IS 'Type of transaction event: TOLL_CALCULATED, PAYMENT_INITIATED, PAYMENT_COMPLETED, PAYMENT_FAILED, REFUND_PROCESSED';
COMMENT ON COLUMN toll_transaction_audit_logs.transaction_status IS 'Current status: PENDING, COMPLETED, FAILED, REFUNDED, DISPUTED';
COMMENT ON COLUMN toll_transaction_audit_logs.correlation_id IS 'Unique identifier for tracking related events across the transaction lifecycle';

COMMENT ON COLUMN admin_action_audit_logs.action_type IS 'Type of admin action: CREATE, UPDATE, DELETE, VIEW, EXPORT, APPROVE, REJECT, SUSPEND, ACTIVATE';
COMMENT ON COLUMN admin_action_audit_logs.resource_type IS 'Type of resource: VEHICLE, USER, TOLL_ZONE, PRICING_RULE, DISPUTE, FRAUD_ALERT, SYSTEM_CONFIG';
COMMENT ON COLUMN admin_action_audit_logs.severity IS 'Action severity: LOW (view), MEDIUM (create/approve), HIGH (update critical), CRITICAL (delete/suspend)';

COMMENT ON COLUMN system_event_logs.event_type IS 'Type of system event: SYSTEM_START, SYSTEM_STOP, ERROR, WARNING, INFO, PERFORMANCE_ALERT, HEALTH_CHECK';
COMMENT ON COLUMN system_event_logs.component IS 'System component: GPS_SERVICE, TOLL_SERVICE, PAYMENT_SERVICE, FRAUD_SERVICE, DATABASE, RABBITMQ, REDIS';
COMMENT ON COLUMN system_event_logs.severity IS 'Event severity: LOW (info), MEDIUM (warning), HIGH (error), CRITICAL (system failure)';

-- Create trigger functions for updating timestamps
CREATE OR REPLACE FUNCTION update_updated_at_column()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$ language 'plpgsql';

-- Create triggers for automatic timestamp updates
CREATE TRIGGER update_toll_audit_updated_at 
    BEFORE UPDATE ON toll_transaction_audit_logs 
    FOR EACH ROW EXECUTE FUNCTION update_updated_at_column();

CREATE TRIGGER update_admin_audit_updated_at 
    BEFORE UPDATE ON admin_action_audit_logs 
    FOR EACH ROW EXECUTE FUNCTION update_updated_at_column();

CREATE TRIGGER update_system_event_updated_at 
    BEFORE UPDATE ON system_event_logs 
    FOR EACH ROW EXECUTE FUNCTION update_updated_at_column();

-- Create partitioning for large tables (optional, for high-volume environments)
-- This can be enabled later if needed for performance optimization

-- Insert initial system event for migration completion
INSERT INTO system_event_logs (
    event_type, 
    component, 
    severity, 
    message, 
    details, 
    hostname, 
    environment
) VALUES (
    'INFO',
    'DATABASE',
    'LOW',
    'Audit logging tables created successfully',
    'Migration V10 completed: Created toll_transaction_audit_logs, admin_action_audit_logs, and system_event_logs tables with appropriate indexes and triggers',
    'migration-server',
    'PRODUCTION'
);