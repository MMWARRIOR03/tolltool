-- Create fraud_alerts table for storing fraud detection results
CREATE TABLE fraud_alerts (
    alert_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    vehicle_id VARCHAR(50) NOT NULL,
    fraud_type VARCHAR(50) NOT NULL,
    severity INTEGER NOT NULL CHECK (severity >= 1 AND severity <= 10),
    description VARCHAR(1000),
    evidence TEXT,
    latitude DECIMAL(10, 8),
    longitude DECIMAL(11, 8),
    detected_at TIMESTAMP NOT NULL,
    resolved BOOLEAN NOT NULL DEFAULT FALSE,
    resolved_at TIMESTAMP,
    resolved_by VARCHAR(50),
    resolution_notes VARCHAR(1000),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    
    -- Foreign key constraint
    CONSTRAINT fk_fraud_alerts_vehicle_id 
        FOREIGN KEY (vehicle_id) REFERENCES vehicles(vehicle_id) ON DELETE CASCADE
);

-- Create indexes for better query performance
CREATE INDEX idx_fraud_alerts_vehicle_timestamp ON fraud_alerts(vehicle_id, detected_at);
CREATE INDEX idx_fraud_alerts_fraud_type ON fraud_alerts(fraud_type);
CREATE INDEX idx_fraud_alerts_severity ON fraud_alerts(severity);
CREATE INDEX idx_fraud_alerts_resolved ON fraud_alerts(resolved);
CREATE INDEX idx_fraud_alerts_detected_at ON fraud_alerts(detected_at);

-- Create partial index for unresolved alerts
CREATE INDEX idx_fraud_alerts_unresolved ON fraud_alerts(detected_at DESC) WHERE resolved = FALSE;

-- Create composite index for high severity unresolved alerts
CREATE INDEX idx_fraud_alerts_high_severity_unresolved ON fraud_alerts(severity DESC, detected_at DESC) 
WHERE resolved = FALSE AND severity >= 8;

-- Add comments for documentation
COMMENT ON TABLE fraud_alerts IS 'Stores fraud detection alerts and their resolution status';
COMMENT ON COLUMN fraud_alerts.alert_id IS 'Unique identifier for the fraud alert';
COMMENT ON COLUMN fraud_alerts.vehicle_id IS 'ID of the vehicle associated with the fraud alert';
COMMENT ON COLUMN fraud_alerts.fraud_type IS 'Type of fraud detected (SPEED_ANOMALY, TELEPORTATION, etc.)';
COMMENT ON COLUMN fraud_alerts.severity IS 'Severity level from 1 (low) to 10 (critical)';
COMMENT ON COLUMN fraud_alerts.description IS 'Human-readable description of the fraud detected';
COMMENT ON COLUMN fraud_alerts.evidence IS 'Detailed evidence supporting the fraud detection';
COMMENT ON COLUMN fraud_alerts.latitude IS 'Latitude where fraud was detected';
COMMENT ON COLUMN fraud_alerts.longitude IS 'Longitude where fraud was detected';
COMMENT ON COLUMN fraud_alerts.detected_at IS 'Timestamp when fraud was detected';
COMMENT ON COLUMN fraud_alerts.resolved IS 'Whether the fraud alert has been resolved';
COMMENT ON COLUMN fraud_alerts.resolved_at IS 'Timestamp when fraud alert was resolved';
COMMENT ON COLUMN fraud_alerts.resolved_by IS 'User who resolved the fraud alert';
COMMENT ON COLUMN fraud_alerts.resolution_notes IS 'Notes about how the fraud alert was resolved';