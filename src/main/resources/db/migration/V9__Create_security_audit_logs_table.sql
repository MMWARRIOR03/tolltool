-- Create security audit logs table for tracking security events
CREATE TABLE security_audit_logs (
    id BIGSERIAL PRIMARY KEY,
    event_type VARCHAR(50) NOT NULL,
    source_ip VARCHAR(45) NOT NULL,
    resource VARCHAR(255),
    description TEXT,
    user_agent VARCHAR(500),
    timestamp TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    user_id VARCHAR(100),
    session_id VARCHAR(100),
    severity VARCHAR(50) DEFAULT 'LOW',
    additional_data TEXT
);

-- Create indexes for efficient querying
CREATE INDEX idx_audit_timestamp ON security_audit_logs(timestamp);
CREATE INDEX idx_audit_event_type ON security_audit_logs(event_type);
CREATE INDEX idx_audit_source_ip ON security_audit_logs(source_ip);
CREATE INDEX idx_audit_resource ON security_audit_logs(resource);
CREATE INDEX idx_audit_severity ON security_audit_logs(severity);
CREATE INDEX idx_audit_user_id ON security_audit_logs(user_id);

-- Create composite indexes for common queries
CREATE INDEX idx_audit_type_timestamp ON security_audit_logs(event_type, timestamp);
CREATE INDEX idx_audit_ip_timestamp ON security_audit_logs(source_ip, timestamp);
CREATE INDEX idx_audit_severity_timestamp ON security_audit_logs(severity, timestamp);

-- Add comments for documentation
COMMENT ON TABLE security_audit_logs IS 'Stores security audit events and suspicious activities';
COMMENT ON COLUMN security_audit_logs.event_type IS 'Type of security event (AUTH_FAILURE, RATE_LIMIT_EXCEEDED, etc.)';
COMMENT ON COLUMN security_audit_logs.source_ip IS 'IP address of the request source';
COMMENT ON COLUMN security_audit_logs.resource IS 'Resource or endpoint being accessed';
COMMENT ON COLUMN security_audit_logs.description IS 'Detailed description of the security event';
COMMENT ON COLUMN security_audit_logs.severity IS 'Severity level: LOW, MEDIUM, HIGH, CRITICAL';
COMMENT ON COLUMN security_audit_logs.additional_data IS 'JSON string containing additional event data';