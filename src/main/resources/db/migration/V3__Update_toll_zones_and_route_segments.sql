-- Update enum types to include new values
ALTER TYPE segment_status ADD VALUE IF NOT EXISTS 'PENDING_VALIDATION';
ALTER TYPE segment_status ADD VALUE IF NOT EXISTS 'FRAUD_SUSPECTED';
ALTER TYPE segment_status ADD VALUE IF NOT EXISTS 'VALIDATED';
ALTER TYPE segment_status ADD VALUE IF NOT EXISTS 'DISPUTED';
ALTER TYPE segment_status ADD VALUE IF NOT EXISTS 'ERROR';

-- Create new enum types
CREATE TYPE road_type AS ENUM (
    'HIGHWAY', 'EXPRESSWAY', 'NATIONAL_HIGHWAY', 'STATE_HIGHWAY', 
    'ARTERIAL_ROAD', 'COLLECTOR_ROAD', 'BRIDGE', 'TUNNEL', 
    'URBAN_TOLL_ROAD', 'BYPASS'
);

-- Update toll_zones table structure
ALTER TABLE toll_zones 
    ALTER COLUMN zone_id TYPE UUID USING uuid_generate_v4(),
    ADD COLUMN IF NOT EXISTS zone_code VARCHAR(20) UNIQUE,
    ADD COLUMN IF NOT EXISTS description VARCHAR(500),
    ADD COLUMN IF NOT EXISTS max_speed_limit INTEGER,
    ADD COLUMN IF NOT EXISTS priority INTEGER NOT NULL DEFAULT 5,
    ADD COLUMN IF NOT EXISTS created_by VARCHAR(50),
    ADD COLUMN IF NOT EXISTS updated_by VARCHAR(50);

-- Update road_type column to use the new enum
ALTER TABLE toll_zones 
    ALTER COLUMN road_type TYPE road_type USING road_type::road_type;

-- Add constraints to toll_zones
ALTER TABLE toll_zones 
    ADD CONSTRAINT chk_toll_zones_base_rate CHECK (base_rate >= 0 AND base_rate <= 1000),
    ADD CONSTRAINT chk_toll_zones_max_speed_limit CHECK (max_speed_limit IS NULL OR (max_speed_limit >= 20 AND max_speed_limit <= 200)),
    ADD CONSTRAINT chk_toll_zones_priority CHECK (priority >= 1 AND priority <= 10);

-- Update route_segments table structure
ALTER TABLE route_segments 
    ALTER COLUMN toll_zone_id TYPE UUID USING toll_zone_id::UUID,
    ADD COLUMN IF NOT EXISTS route_path GEOMETRY(LINESTRING, 4326),
    ADD COLUMN IF NOT EXISTS average_speed DECIMAL(6, 2),
    ADD COLUMN IF NOT EXISTS max_speed DECIMAL(6, 2),
    ADD COLUMN IF NOT EXISTS min_speed DECIMAL(6, 2),
    ADD COLUMN IF NOT EXISTS gps_points_count INTEGER,
    ADD COLUMN IF NOT EXISTS data_quality_score DECIMAL(3, 2),
    ADD COLUMN IF NOT EXISTS fraud_flags TEXT,
    ADD COLUMN IF NOT EXISTS notes VARCHAR(500);

-- Add constraints to route_segments
ALTER TABLE route_segments 
    ADD CONSTRAINT chk_route_segments_distance_km CHECK (distance_km IS NULL OR (distance_km >= 0 AND distance_km <= 10000)),
    ADD CONSTRAINT chk_route_segments_average_speed CHECK (average_speed IS NULL OR (average_speed >= 0 AND average_speed <= 300)),
    ADD CONSTRAINT chk_route_segments_max_speed CHECK (max_speed IS NULL OR (max_speed >= 0 AND max_speed <= 300)),
    ADD CONSTRAINT chk_route_segments_min_speed CHECK (min_speed IS NULL OR (min_speed >= 0 AND min_speed <= 300)),
    ADD CONSTRAINT chk_route_segments_gps_points_count CHECK (gps_points_count IS NULL OR gps_points_count >= 0),
    ADD CONSTRAINT chk_route_segments_data_quality_score CHECK (data_quality_score IS NULL OR (data_quality_score >= 0 AND data_quality_score <= 1));

-- Create additional indexes for the new columns
CREATE INDEX IF NOT EXISTS idx_toll_zones_active ON toll_zones(is_active);
CREATE INDEX IF NOT EXISTS idx_toll_zones_road_type ON toll_zones(road_type);
CREATE INDEX IF NOT EXISTS idx_toll_zones_zone_name ON toll_zones(zone_name);
CREATE INDEX IF NOT EXISTS idx_toll_zones_zone_code ON toll_zones(zone_code);
CREATE INDEX IF NOT EXISTS idx_toll_zones_priority ON toll_zones(priority);

CREATE INDEX IF NOT EXISTS idx_route_segments_vehicle_time ON route_segments(vehicle_id, entry_time);
CREATE INDEX IF NOT EXISTS idx_route_segments_toll_zone ON route_segments(toll_zone_id);
CREATE INDEX IF NOT EXISTS idx_route_segments_status ON route_segments(status);
CREATE INDEX IF NOT EXISTS idx_route_segments_entry_time ON route_segments(entry_time);
CREATE INDEX IF NOT EXISTS idx_route_segments_exit_time ON route_segments(exit_time);
CREATE INDEX IF NOT EXISTS idx_route_segments_route_path ON route_segments USING GIST(route_path);

-- Update foreign key constraint for route_segments to reference the updated toll_zones
ALTER TABLE route_segments 
    DROP CONSTRAINT IF EXISTS route_segments_toll_zone_id_fkey,
    ADD CONSTRAINT route_segments_toll_zone_id_fkey 
        FOREIGN KEY (toll_zone_id) REFERENCES toll_zones(zone_id);

-- Update other tables that reference toll_zones
ALTER TABLE pricing_rules 
    ALTER COLUMN toll_zone_id TYPE UUID USING toll_zone_id::UUID,
    DROP CONSTRAINT IF EXISTS pricing_rules_toll_zone_id_fkey,
    ADD CONSTRAINT pricing_rules_toll_zone_id_fkey 
        FOREIGN KEY (toll_zone_id) REFERENCES toll_zones(zone_id);

-- Add trigger for updated_at on toll_zones (if not already exists)
DROP TRIGGER IF EXISTS update_toll_zones_updated_at ON toll_zones;
CREATE TRIGGER update_toll_zones_updated_at 
    BEFORE UPDATE ON toll_zones 
    FOR EACH ROW EXECUTE FUNCTION update_updated_at_column();

-- Add trigger for updated_at on route_segments (if not already exists)
DROP TRIGGER IF EXISTS update_route_segments_updated_at ON route_segments;
CREATE TRIGGER update_route_segments_updated_at 
    BEFORE UPDATE ON route_segments 
    FOR EACH ROW EXECUTE FUNCTION update_updated_at_column();

-- Create function to validate geofence polygons
CREATE OR REPLACE FUNCTION validate_toll_zone_geofence()
RETURNS TRIGGER AS $$
BEGIN
    -- Check if geofence is valid
    IF NOT ST_IsValid(NEW.geofence) THEN
        RAISE EXCEPTION 'Invalid geofence polygon geometry';
    END IF;
    
    -- Check if geofence is not empty
    IF ST_IsEmpty(NEW.geofence) THEN
        RAISE EXCEPTION 'Geofence polygon cannot be empty';
    END IF;
    
    -- Check if geofence is within reasonable bounds (India's approximate bounds)
    IF NOT ST_Contains(
        ST_MakeEnvelope(68.0, 6.0, 97.25, 37.6, 4326),
        NEW.geofence
    ) THEN
        RAISE EXCEPTION 'Geofence must be within India''s geographical bounds';
    END IF;
    
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- Create trigger for geofence validation
CREATE TRIGGER validate_toll_zone_geofence_trigger
    BEFORE INSERT OR UPDATE ON toll_zones
    FOR EACH ROW EXECUTE FUNCTION validate_toll_zone_geofence();

-- Create function to validate route segment points
CREATE OR REPLACE FUNCTION validate_route_segment_points()
RETURNS TRIGGER AS $$
BEGIN
    -- Check if entry point is valid
    IF NOT ST_IsValid(NEW.entry_point) THEN
        RAISE EXCEPTION 'Invalid entry point geometry';
    END IF;
    
    -- Check if entry point is within reasonable bounds (India's approximate bounds)
    IF NOT ST_Contains(
        ST_MakeEnvelope(68.0, 6.0, 97.25, 37.6, 4326),
        NEW.entry_point
    ) THEN
        RAISE EXCEPTION 'Entry point must be within India''s geographical bounds';
    END IF;
    
    -- Check exit point if it exists
    IF NEW.exit_point IS NOT NULL THEN
        IF NOT ST_IsValid(NEW.exit_point) THEN
            RAISE EXCEPTION 'Invalid exit point geometry';
        END IF;
        
        IF NOT ST_Contains(
            ST_MakeEnvelope(68.0, 6.0, 97.25, 37.6, 4326),
            NEW.exit_point
        ) THEN
            RAISE EXCEPTION 'Exit point must be within India''s geographical bounds';
        END IF;
    END IF;
    
    -- Check route path if it exists
    IF NEW.route_path IS NOT NULL THEN
        IF NOT ST_IsValid(NEW.route_path) THEN
            RAISE EXCEPTION 'Invalid route path geometry';
        END IF;
    END IF;
    
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- Create trigger for route segment point validation
CREATE TRIGGER validate_route_segment_points_trigger
    BEFORE INSERT OR UPDATE ON route_segments
    FOR EACH ROW EXECUTE FUNCTION validate_route_segment_points();

-- Create function to automatically calculate route segment statistics
CREATE OR REPLACE FUNCTION calculate_route_segment_stats()
RETURNS TRIGGER AS $$
BEGIN
    -- Calculate distance if both entry and exit points exist
    IF NEW.entry_point IS NOT NULL AND NEW.exit_point IS NOT NULL AND NEW.distance_km IS NULL THEN
        NEW.distance_km = ST_Distance(
            ST_Transform(NEW.entry_point, 3857),
            ST_Transform(NEW.exit_point, 3857)
        ) / 1000.0; -- Convert from meters to kilometers
    END IF;
    
    -- Calculate average speed if distance and time are available
    IF NEW.distance_km IS NOT NULL AND NEW.entry_time IS NOT NULL AND NEW.exit_time IS NOT NULL AND NEW.average_speed IS NULL THEN
        DECLARE
            duration_hours NUMERIC;
        BEGIN
            duration_hours = EXTRACT(EPOCH FROM (NEW.exit_time - NEW.entry_time)) / 3600.0;
            IF duration_hours > 0 THEN
                NEW.average_speed = NEW.distance_km / duration_hours;
            END IF;
        END;
    END IF;
    
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- Create trigger for automatic route segment statistics calculation
CREATE TRIGGER calculate_route_segment_stats_trigger
    BEFORE INSERT OR UPDATE ON route_segments
    FOR EACH ROW EXECUTE FUNCTION calculate_route_segment_stats();

-- Create view for active toll zones with additional information
CREATE OR REPLACE VIEW active_toll_zones AS
SELECT 
    tz.*,
    ST_Area(ST_Transform(tz.geofence, 3857)) / 1000000.0 as area_sq_km,
    ST_Perimeter(ST_Transform(tz.geofence, 3857)) / 1000.0 as perimeter_km,
    ST_X(ST_Centroid(tz.geofence)) as centroid_longitude,
    ST_Y(ST_Centroid(tz.geofence)) as centroid_latitude
FROM toll_zones tz
WHERE tz.is_active = true;

-- Create view for completed route segments with journey statistics
CREATE OR REPLACE VIEW completed_route_segments AS
SELECT 
    rs.*,
    EXTRACT(EPOCH FROM (rs.exit_time - rs.entry_time)) / 3600.0 as journey_duration_hours,
    EXTRACT(EPOCH FROM (rs.exit_time - rs.entry_time)) / 60.0 as journey_duration_minutes,
    ST_Distance(ST_Transform(rs.entry_point, 3857), ST_Transform(rs.exit_point, 3857)) / 1000.0 as straight_line_distance_km,
    CASE 
        WHEN rs.route_path IS NOT NULL THEN ST_Length(ST_Transform(rs.route_path, 3857)) / 1000.0
        ELSE ST_Distance(ST_Transform(rs.entry_point, 3857), ST_Transform(rs.exit_point, 3857)) / 1000.0
    END as actual_route_distance_km
FROM route_segments rs
WHERE rs.status = 'COMPLETED' AND rs.exit_time IS NOT NULL;

-- Grant necessary permissions (adjust as needed for your security model)
-- GRANT SELECT ON active_toll_zones TO toll_system_read_role;
-- GRANT SELECT ON completed_route_segments TO toll_system_read_role;

-- Add comments for documentation
COMMENT ON TABLE toll_zones IS 'Toll zones with geofencing polygons for automatic toll collection';
COMMENT ON COLUMN toll_zones.geofence IS 'Polygon geometry defining the toll zone boundaries in WGS84 (SRID 4326)';
COMMENT ON COLUMN toll_zones.base_rate IS 'Base toll rate per kilometer in local currency';
COMMENT ON COLUMN toll_zones.priority IS 'Zone priority for overlapping zones (1-10, higher = more priority)';

COMMENT ON TABLE route_segments IS 'Vehicle journey segments through toll zones';
COMMENT ON COLUMN route_segments.entry_point IS 'GPS point where vehicle entered the toll zone';
COMMENT ON COLUMN route_segments.exit_point IS 'GPS point where vehicle exited the toll zone';
COMMENT ON COLUMN route_segments.route_path IS 'LineString geometry representing the actual route taken';
COMMENT ON COLUMN route_segments.data_quality_score IS 'Quality score of GPS data (0.0 to 1.0, higher = better quality)';