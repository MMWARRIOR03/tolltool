-- Initialize GPS-Based Toll System Database
-- This script sets up the initial database configuration

-- Enable PostGIS extension for spatial data
CREATE EXTENSION IF NOT EXISTS postgis;
CREATE EXTENSION IF NOT EXISTS postgis_topology;

-- Create additional schemas if needed
CREATE SCHEMA IF NOT EXISTS toll_system;
CREATE SCHEMA IF NOT EXISTS audit;
CREATE SCHEMA IF NOT EXISTS reporting;

-- Set default schema
SET search_path TO toll_system, public;

-- Create custom data types
DO $$
BEGIN
    -- Vehicle Type Enum
    IF NOT EXISTS (SELECT 1 FROM pg_type WHERE typname = 'vehicle_type_enum') THEN
        CREATE TYPE vehicle_type_enum AS ENUM ('CAR', 'TRUCK', 'MOTORCYCLE', 'BUS', 'TRAILER');
    END IF;
    
    -- Vehicle Status Enum
    IF NOT EXISTS (SELECT 1 FROM pg_type WHERE typname = 'vehicle_status_enum') THEN
        CREATE TYPE vehicle_status_enum AS ENUM ('ACTIVE', 'SUSPENDED', 'BLACKLISTED', 'INACTIVE');
    END IF;
    
    -- Payment Status Enum
    IF NOT EXISTS (SELECT 1 FROM pg_type WHERE typname = 'payment_status_enum') THEN
        CREATE TYPE payment_status_enum AS ENUM ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED', 'REFUNDED');
    END IF;
    
    -- Fraud Type Enum
    IF NOT EXISTS (SELECT 1 FROM pg_type WHERE typname = 'fraud_type_enum') THEN
        CREATE TYPE fraud_type_enum AS ENUM ('GPS_SPOOFING', 'SPEED_ANOMALY', 'TELEPORTATION', 'COORDINATE_MANIPULATION', 'DEVICE_TAMPERING');
    END IF;
    
    -- Road Type Enum
    IF NOT EXISTS (SELECT 1 FROM pg_type WHERE typname = 'road_type_enum') THEN
        CREATE TYPE road_type_enum AS ENUM ('HIGHWAY', 'EXPRESSWAY', 'ARTERIAL', 'COLLECTOR', 'LOCAL');
    END IF;
END$$;

-- Create indexes for better performance
CREATE INDEX IF NOT EXISTS idx_location_data_vehicle_timestamp ON location_data(vehicle_id, timestamp DESC);
CREATE INDEX IF NOT EXISTS idx_location_data_spatial ON location_data USING GIST(ST_Point(longitude, latitude));
CREATE INDEX IF NOT EXISTS idx_toll_transactions_vehicle_timestamp ON toll_transactions(vehicle_id, transaction_time DESC);
CREATE INDEX IF NOT EXISTS idx_toll_transactions_status ON toll_transactions(payment_status);
CREATE INDEX IF NOT EXISTS idx_route_segments_vehicle_entry_time ON route_segments(vehicle_id, entry_time DESC);
CREATE INDEX IF NOT EXISTS idx_fraud_alerts_vehicle_detected ON fraud_alerts(vehicle_id, detected_at DESC);
CREATE INDEX IF NOT EXISTS idx_vehicles_registration_number ON vehicles(registration_number);
CREATE INDEX IF NOT EXISTS idx_vehicles_owner_id ON vehicles(owner_id);

-- Create spatial indexes for toll zones
CREATE INDEX IF NOT EXISTS idx_toll_zones_geofence ON toll_zones USING GIST(geofence);

-- Create function for updating timestamps
CREATE OR REPLACE FUNCTION update_updated_at_column()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$ language 'plpgsql';

-- Create triggers for automatic timestamp updates
DO $$
DECLARE
    table_name TEXT;
    tables_with_updated_at TEXT[] := ARRAY['vehicles', 'toll_transactions', 'pricing_rules', 'fraud_alerts'];
BEGIN
    FOREACH table_name IN ARRAY tables_with_updated_at
    LOOP
        -- Check if table exists and has updated_at column
        IF EXISTS (
            SELECT 1 FROM information_schema.columns 
            WHERE table_name = table_name AND column_name = 'updated_at'
        ) THEN
            -- Drop trigger if exists
            EXECUTE format('DROP TRIGGER IF EXISTS trigger_update_%s_updated_at ON %s', table_name, table_name);
            
            -- Create trigger
            EXECUTE format('
                CREATE TRIGGER trigger_update_%s_updated_at
                BEFORE UPDATE ON %s
                FOR EACH ROW
                EXECUTE FUNCTION update_updated_at_column()
            ', table_name, table_name);
        END IF;
    END LOOP;
END$$;

-- Create function for calculating distance between two points
CREATE OR REPLACE FUNCTION calculate_distance_km(
    lat1 DOUBLE PRECISION,
    lon1 DOUBLE PRECISION,
    lat2 DOUBLE PRECISION,
    lon2 DOUBLE PRECISION
) RETURNS DOUBLE PRECISION AS $$
BEGIN
    -- Use PostGIS ST_Distance_Sphere for accurate distance calculation
    RETURN ST_Distance_Sphere(
        ST_Point(lon1, lat1),
        ST_Point(lon2, lat2)
    ) / 1000.0; -- Convert meters to kilometers
END;
$$ LANGUAGE plpgsql IMMUTABLE;

-- Create function for checking if point is within toll zone
CREATE OR REPLACE FUNCTION is_point_in_toll_zone(
    latitude DOUBLE PRECISION,
    longitude DOUBLE PRECISION,
    zone_id VARCHAR(50)
) RETURNS BOOLEAN AS $$
DECLARE
    zone_geofence GEOMETRY;
    point_geom GEOMETRY;
BEGIN
    -- Get the toll zone geofence
    SELECT geofence INTO zone_geofence
    FROM toll_zones
    WHERE toll_zones.zone_id = is_point_in_toll_zone.zone_id
    AND is_active = true;
    
    IF zone_geofence IS NULL THEN
        RETURN FALSE;
    END IF;
    
    -- Create point geometry
    point_geom := ST_Point(longitude, latitude);
    
    -- Check if point is within the geofence
    RETURN ST_Within(point_geom, zone_geofence);
END;
$$ LANGUAGE plpgsql;

-- Create function for fraud detection based on speed
CREATE OR REPLACE FUNCTION detect_speed_anomaly(
    vehicle_id_param VARCHAR(50),
    current_lat DOUBLE PRECISION,
    current_lon DOUBLE PRECISION,
    current_timestamp TIMESTAMP,
    speed_threshold_kmh DOUBLE PRECISION DEFAULT 200.0
) RETURNS BOOLEAN AS $$
DECLARE
    prev_location RECORD;
    distance_km DOUBLE PRECISION;
    time_diff_hours DOUBLE PRECISION;
    calculated_speed_kmh DOUBLE PRECISION;
BEGIN
    -- Get the most recent location for this vehicle
    SELECT latitude, longitude, timestamp
    INTO prev_location
    FROM location_data
    WHERE vehicle_id = vehicle_id_param
    AND timestamp < current_timestamp
    ORDER BY timestamp DESC
    LIMIT 1;
    
    -- If no previous location, cannot detect anomaly
    IF prev_location IS NULL THEN
        RETURN FALSE;
    END IF;
    
    -- Calculate distance and time difference
    distance_km := calculate_distance_km(
        prev_location.latitude, prev_location.longitude,
        current_lat, current_lon
    );
    
    time_diff_hours := EXTRACT(EPOCH FROM (current_timestamp - prev_location.timestamp)) / 3600.0;
    
    -- Avoid division by zero
    IF time_diff_hours <= 0 THEN
        RETURN FALSE;
    END IF;
    
    -- Calculate speed
    calculated_speed_kmh := distance_km / time_diff_hours;
    
    -- Return true if speed exceeds threshold
    RETURN calculated_speed_kmh > speed_threshold_kmh;
END;
$$ LANGUAGE plpgsql;

-- Create materialized view for toll zone statistics
CREATE MATERIALIZED VIEW IF NOT EXISTS toll_zone_statistics AS
SELECT 
    tz.zone_id,
    tz.zone_name,
    tz.road_type,
    COUNT(DISTINCT tt.vehicle_id) as unique_vehicles,
    COUNT(tt.transaction_id) as total_transactions,
    SUM(tt.total_amount) as total_revenue,
    AVG(tt.total_amount) as average_toll,
    MIN(tt.transaction_time) as first_transaction,
    MAX(tt.transaction_time) as last_transaction
FROM toll_zones tz
LEFT JOIN route_segments rs ON tz.zone_id = rs.toll_zone_id
LEFT JOIN toll_transactions tt ON rs.segment_id = tt.route_segment_id
WHERE tz.is_active = true
GROUP BY tz.zone_id, tz.zone_name, tz.road_type;

-- Create index on materialized view
CREATE UNIQUE INDEX IF NOT EXISTS idx_toll_zone_statistics_zone_id 
ON toll_zone_statistics(zone_id);

-- Create function to refresh statistics
CREATE OR REPLACE FUNCTION refresh_toll_zone_statistics()
RETURNS VOID AS $$
BEGIN
    REFRESH MATERIALIZED VIEW CONCURRENTLY toll_zone_statistics;
END;
$$ LANGUAGE plpgsql;

-- Grant permissions
GRANT USAGE ON SCHEMA toll_system TO toll_user;
GRANT USAGE ON SCHEMA audit TO toll_user;
GRANT USAGE ON SCHEMA reporting TO toll_user;

-- Grant permissions on all tables
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA toll_system TO toll_user;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA audit TO toll_user;
GRANT SELECT ON ALL TABLES IN SCHEMA reporting TO toll_user;

-- Grant permissions on sequences
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA toll_system TO toll_user;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA audit TO toll_user;

-- Grant execute permissions on functions
GRANT EXECUTE ON ALL FUNCTIONS IN SCHEMA toll_system TO toll_user;

-- Set default privileges for future objects
ALTER DEFAULT PRIVILEGES IN SCHEMA toll_system GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO toll_user;
ALTER DEFAULT PRIVILEGES IN SCHEMA audit GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO toll_user;
ALTER DEFAULT PRIVILEGES IN SCHEMA reporting GRANT SELECT ON TABLES TO toll_user;
ALTER DEFAULT PRIVILEGES IN SCHEMA toll_system GRANT USAGE, SELECT ON SEQUENCES TO toll_user;
ALTER DEFAULT PRIVILEGES IN SCHEMA audit GRANT USAGE, SELECT ON SEQUENCES TO toll_user;

-- Create database maintenance procedures
CREATE OR REPLACE FUNCTION cleanup_old_location_data(retention_days INTEGER DEFAULT 90)
RETURNS INTEGER AS $$
DECLARE
    deleted_count INTEGER;
BEGIN
    DELETE FROM location_data 
    WHERE timestamp < CURRENT_TIMESTAMP - INTERVAL '1 day' * retention_days;
    
    GET DIAGNOSTICS deleted_count = ROW_COUNT;
    
    -- Log the cleanup operation
    INSERT INTO system_event_logs (event_type, component, severity, message, details, timestamp)
    VALUES (
        'INFO',
        'DATABASE_MAINTENANCE',
        'LOW',
        'Location data cleanup completed',
        format('Deleted %s old location records older than %s days', deleted_count, retention_days),
        CURRENT_TIMESTAMP
    );
    
    RETURN deleted_count;
END;
$$ LANGUAGE plpgsql;

-- Create database health check function
CREATE OR REPLACE FUNCTION database_health_check()
RETURNS TABLE(
    check_name TEXT,
    status TEXT,
    details TEXT
) AS $$
BEGIN
    -- Check database connections
    RETURN QUERY
    SELECT 
        'Database Connections'::TEXT,
        CASE 
            WHEN (SELECT count(*) FROM pg_stat_activity WHERE state = 'active') < 50 
            THEN 'HEALTHY'::TEXT
            ELSE 'WARNING'::TEXT
        END,
        format('Active connections: %s', (SELECT count(*) FROM pg_stat_activity WHERE state = 'active'))::TEXT;
    
    -- Check table sizes
    RETURN QUERY
    SELECT 
        'Location Data Size'::TEXT,
        CASE 
            WHEN (SELECT count(*) FROM location_data) < 10000000 
            THEN 'HEALTHY'::TEXT
            ELSE 'WARNING'::TEXT
        END,
        format('Location records: %s', (SELECT count(*) FROM location_data))::TEXT;
    
    -- Check recent activity
    RETURN QUERY
    SELECT 
        'Recent Activity'::TEXT,
        CASE 
            WHEN (SELECT count(*) FROM location_data WHERE timestamp > CURRENT_TIMESTAMP - INTERVAL '1 hour') > 0 
            THEN 'HEALTHY'::TEXT
            ELSE 'WARNING'::TEXT
        END,
        format('Recent location updates: %s', (SELECT count(*) FROM location_data WHERE timestamp > CURRENT_TIMESTAMP - INTERVAL '1 hour'))::TEXT;
END;
$$ LANGUAGE plpgsql;

-- Log initialization completion
INSERT INTO system_event_logs (event_type, component, severity, message, details, timestamp)
VALUES (
    'INFO',
    'DATABASE_INIT',
    'LOW',
    'Database initialization completed',
    'All custom functions, indexes, and triggers have been created successfully',
    CURRENT_TIMESTAMP
);

COMMIT;