-- Create enum types for geofence security
CREATE TYPE geofence_violation_type AS ENUM (
    'RESTRICTED_AREA_ENTRY',
    'OFF_ROAD_COORDINATES', 
    'INVALID_COORDINATES',
    'SUSPICIOUS_PRECISION',
    'TELEPORTATION_DETECTED',
    'COORDINATE_DUPLICATION',
    'UNAUTHORIZED_ZONE_ACCESS',
    'GPS_MANIPULATION'
);

CREATE TYPE violation_status AS ENUM (
    'PENDING',
    'PENALTY_APPLIED',
    'RESOLVED',
    'DISMISSED',
    'UNDER_INVESTIGATION'
);

CREATE TYPE blacklist_reason AS ENUM (
    'FRAUD_DETECTED',
    'REPEATED_VIOLATIONS',
    'DEVICE_TAMPERING',
    'UNPAID_PENALTIES',
    'SECURITY_THREAT',
    'REGISTRATION_ISSUES',
    'LEGAL_ORDER',
    'ADMINISTRATIVE',
    'SYSTEM_ABUSE'
);

-- Create geofence violations table
CREATE TABLE geofence_violations (
    violation_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    vehicle_id VARCHAR(50) NOT NULL,
    violation_type geofence_violation_type NOT NULL,
    latitude DECIMAL(10, 8),
    longitude DECIMAL(11, 8),
    restricted_area_name VARCHAR(100),
    description VARCHAR(1000),
    penalty_amount DECIMAL(10, 2),
    status violation_status NOT NULL DEFAULT 'PENDING',
    detected_at TIMESTAMP WITH TIME ZONE NOT NULL,
    resolved_at TIMESTAMP WITH TIME ZONE,
    resolved_by VARCHAR(50),
    resolution_notes VARCHAR(1000),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    
    -- Foreign key constraint
    CONSTRAINT fk_geofence_violations_vehicle_id 
        FOREIGN KEY (vehicle_id) REFERENCES vehicles(vehicle_id) ON DELETE CASCADE
);

-- Create vehicle blacklist table
CREATE TABLE vehicle_blacklist (
    blacklist_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    vehicle_id VARCHAR(50) NOT NULL,
    blacklist_reason blacklist_reason NOT NULL,
    description VARCHAR(1000),
    blacklisted_by VARCHAR(50) NOT NULL,
    blacklisted_at TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE,
    is_permanent BOOLEAN NOT NULL DEFAULT FALSE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    removed_at TIMESTAMP WITH TIME ZONE,
    removed_by VARCHAR(50),
    removal_reason VARCHAR(1000),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    
    -- Foreign key constraint
    CONSTRAINT fk_vehicle_blacklist_vehicle_id 
        FOREIGN KEY (vehicle_id) REFERENCES vehicles(vehicle_id) ON DELETE CASCADE
);

-- Create indexes for better query performance
CREATE INDEX idx_geofence_violations_vehicle_id ON geofence_violations(vehicle_id);
CREATE INDEX idx_geofence_violations_violation_type ON geofence_violations(violation_type);
CREATE INDEX idx_geofence_violations_status ON geofence_violations(status);
CREATE INDEX idx_geofence_violations_detected_at ON geofence_violations(detected_at);
CREATE INDEX idx_geofence_violations_vehicle_detected ON geofence_violations(vehicle_id, detected_at DESC);

-- Partial index for unresolved violations
CREATE INDEX idx_geofence_violations_unresolved ON geofence_violations(detected_at DESC) 
WHERE status IN ('PENDING', 'UNDER_INVESTIGATION');

-- Partial index for violations with penalties
CREATE INDEX idx_geofence_violations_with_penalties ON geofence_violations(detected_at DESC) 
WHERE penalty_amount IS NOT NULL AND penalty_amount > 0;

-- Indexes for vehicle blacklist
CREATE INDEX idx_vehicle_blacklist_vehicle_id ON vehicle_blacklist(vehicle_id);
CREATE INDEX idx_vehicle_blacklist_reason ON vehicle_blacklist(blacklist_reason);
CREATE INDEX idx_vehicle_blacklist_active ON vehicle_blacklist(is_active);
CREATE INDEX idx_vehicle_blacklist_blacklisted_at ON vehicle_blacklist(blacklisted_at);

-- Partial index for active blacklists
CREATE INDEX idx_vehicle_blacklist_active_entries ON vehicle_blacklist(blacklisted_at DESC) 
WHERE is_active = TRUE;

-- Partial index for expired blacklists
CREATE INDEX idx_vehicle_blacklist_expired ON vehicle_blacklist(expires_at) 
WHERE is_active = TRUE AND is_permanent = FALSE AND expires_at IS NOT NULL;

-- Composite index for active blacklist lookup
CREATE INDEX idx_vehicle_blacklist_active_lookup ON vehicle_blacklist(vehicle_id, is_active, expires_at) 
WHERE is_active = TRUE;

-- Apply updated_at triggers to new tables
CREATE TRIGGER update_geofence_violations_updated_at 
    BEFORE UPDATE ON geofence_violations 
    FOR EACH ROW EXECUTE FUNCTION update_updated_at_column();

CREATE TRIGGER update_vehicle_blacklist_updated_at 
    BEFORE UPDATE ON vehicle_blacklist 
    FOR EACH ROW EXECUTE FUNCTION update_updated_at_column();

-- Add comments for documentation
COMMENT ON TABLE geofence_violations IS 'Stores geofence violations detected by the security system';
COMMENT ON TABLE vehicle_blacklist IS 'Stores blacklisted vehicles and their blacklist status';

COMMENT ON COLUMN geofence_violations.violation_id IS 'Unique identifier for the geofence violation';
COMMENT ON COLUMN geofence_violations.vehicle_id IS 'ID of the vehicle that committed the violation';
COMMENT ON COLUMN geofence_violations.violation_type IS 'Type of geofence violation detected';
COMMENT ON COLUMN geofence_violations.penalty_amount IS 'Penalty amount applied for the violation';
COMMENT ON COLUMN geofence_violations.status IS 'Current status of the violation';

COMMENT ON COLUMN vehicle_blacklist.blacklist_id IS 'Unique identifier for the blacklist entry';
COMMENT ON COLUMN vehicle_blacklist.vehicle_id IS 'ID of the blacklisted vehicle';
COMMENT ON COLUMN vehicle_blacklist.blacklist_reason IS 'Reason for blacklisting the vehicle';
COMMENT ON COLUMN vehicle_blacklist.is_permanent IS 'Whether the blacklist is permanent or temporary';
COMMENT ON COLUMN vehicle_blacklist.expires_at IS 'When the blacklist expires (null for permanent)';