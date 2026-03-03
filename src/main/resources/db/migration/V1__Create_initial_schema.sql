-- Create extensions for spatial data and UUID generation
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
-- CREATE EXTENSION IF NOT EXISTS postgis; -- Temporarily disabled

-- Create enum types
CREATE TYPE vehicle_type AS ENUM ('CAR', 'TRUCK', 'BUS', 'MOTORCYCLE', 'TRAILER');
CREATE TYPE vehicle_status AS ENUM ('ACTIVE', 'INACTIVE', 'SUSPENDED', 'BLACKLISTED');
CREATE TYPE segment_status AS ENUM ('ACTIVE', 'COMPLETED', 'CANCELLED');
CREATE TYPE payment_status AS ENUM ('PENDING', 'COMPLETED', 'FAILED', 'REFUNDED');
CREATE TYPE pricing_type AS ENUM ('TIME_BASED', 'TRAFFIC_BASED', 'WEATHER_BASED', 'EVENT_BASED');
CREATE TYPE fraud_type AS ENUM ('SPEED_ANOMALY', 'TELEPORTATION', 'GPS_SPOOFING', 'ROUTE_MANIPULATION');

-- Vehicles table
CREATE TABLE vehicles (
    vehicle_id VARCHAR(50) PRIMARY KEY,
    registration_number VARCHAR(20) NOT NULL UNIQUE,
    vehicle_type vehicle_type NOT NULL,
    owner_id VARCHAR(50) NOT NULL,
    device_id VARCHAR(50),
    device_imei VARCHAR(20),
    status vehicle_status NOT NULL DEFAULT 'ACTIVE',
    registered_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Location data table for GPS tracking
CREATE TABLE location_data (
    location_id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    vehicle_id VARCHAR(50) NOT NULL REFERENCES vehicles(vehicle_id),
    latitude DECIMAL(10, 8) NOT NULL,
    longitude DECIMAL(11, 8) NOT NULL,
    altitude DECIMAL(8, 2),
    speed DECIMAL(6, 2),
    heading DECIMAL(6, 2),
    satellites INTEGER,
    accuracy DECIMAL(6, 2),
    timestamp TIMESTAMP WITH TIME ZONE NOT NULL,
    is_valid BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Toll zones with geofencing
CREATE TABLE toll_zones (
    zone_id VARCHAR(50) PRIMARY KEY,
    zone_name VARCHAR(100) NOT NULL,
    geofence GEOMETRY(POLYGON, 4326) NOT NULL,
    base_rate DECIMAL(10, 2) NOT NULL,
    road_type VARCHAR(50) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Route segments for tracking vehicle journeys
CREATE TABLE route_segments (
    segment_id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    vehicle_id VARCHAR(50) NOT NULL REFERENCES vehicles(vehicle_id),
    toll_zone_id VARCHAR(50) NOT NULL REFERENCES toll_zones(zone_id),
    entry_point GEOMETRY(POINT, 4326) NOT NULL,
    exit_point GEOMETRY(POINT, 4326),
    entry_time TIMESTAMP WITH TIME ZONE NOT NULL,
    exit_time TIMESTAMP WITH TIME ZONE,
    distance_km DECIMAL(8, 3),
    status segment_status NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Pricing rules for dynamic pricing
CREATE TABLE pricing_rules (
    rule_id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    toll_zone_id VARCHAR(50) NOT NULL REFERENCES toll_zones(zone_id),
    rule_name VARCHAR(100) NOT NULL,
    pricing_type pricing_type NOT NULL,
    condition_json JSONB NOT NULL,
    multiplier DECIMAL(4, 2) NOT NULL,
    start_time TIME,
    end_time TIME,
    is_active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Toll transactions
CREATE TABLE toll_transactions (
    transaction_id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    vehicle_id VARCHAR(50) NOT NULL REFERENCES vehicles(vehicle_id),
    segment_id UUID NOT NULL REFERENCES route_segments(segment_id),
    base_amount DECIMAL(10, 2) NOT NULL,
    final_amount DECIMAL(10, 2) NOT NULL,
    pricing_multiplier DECIMAL(4, 2) NOT NULL DEFAULT 1.00,
    payment_status payment_status NOT NULL DEFAULT 'PENDING',
    payment_method VARCHAR(50),
    payment_reference VARCHAR(100),
    transaction_time TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    payment_time TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Fraud detection logs
CREATE TABLE fraud_detection_logs (
    log_id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    vehicle_id VARCHAR(50) NOT NULL REFERENCES vehicles(vehicle_id),
    fraud_type fraud_type NOT NULL,
    description TEXT NOT NULL,
    location_data_id UUID REFERENCES location_data(location_id),
    severity INTEGER NOT NULL DEFAULT 1,
    is_resolved BOOLEAN NOT NULL DEFAULT false,
    detected_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    resolved_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- User accounts for mobile app
CREATE TABLE user_accounts (
    user_id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    email VARCHAR(255) NOT NULL UNIQUE,
    phone_number VARCHAR(15) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    first_name VARCHAR(100) NOT NULL,
    last_name VARCHAR(100) NOT NULL,
    account_balance DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    is_active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Link vehicles to user accounts
CREATE TABLE user_vehicles (
    user_id UUID NOT NULL REFERENCES user_accounts(user_id),
    vehicle_id VARCHAR(50) NOT NULL REFERENCES vehicles(vehicle_id),
    is_primary BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, vehicle_id)
);

-- Create indexes for performance
CREATE INDEX idx_location_data_vehicle_timestamp ON location_data(vehicle_id, timestamp DESC);
CREATE INDEX idx_location_data_timestamp ON location_data(timestamp);
CREATE INDEX idx_route_segments_vehicle_status ON route_segments(vehicle_id, status);
CREATE INDEX idx_toll_transactions_vehicle ON toll_transactions(vehicle_id);
CREATE INDEX idx_toll_transactions_status ON toll_transactions(payment_status);
CREATE INDEX idx_fraud_logs_vehicle ON fraud_detection_logs(vehicle_id);
CREATE INDEX idx_toll_zones_geofence ON toll_zones USING GIST(geofence);
CREATE INDEX idx_route_segments_entry_point ON route_segments USING GIST(entry_point);
CREATE INDEX idx_route_segments_exit_point ON route_segments USING GIST(exit_point);

-- Create updated_at trigger function
CREATE OR REPLACE FUNCTION update_updated_at_column()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$ language 'plpgsql';

-- Apply updated_at triggers to relevant tables
CREATE TRIGGER update_vehicles_updated_at BEFORE UPDATE ON vehicles FOR EACH ROW EXECUTE FUNCTION update_updated_at_column();
CREATE TRIGGER update_toll_zones_updated_at BEFORE UPDATE ON toll_zones FOR EACH ROW EXECUTE FUNCTION update_updated_at_column();
CREATE TRIGGER update_route_segments_updated_at BEFORE UPDATE ON route_segments FOR EACH ROW EXECUTE FUNCTION update_updated_at_column();
CREATE TRIGGER update_pricing_rules_updated_at BEFORE UPDATE ON pricing_rules FOR EACH ROW EXECUTE FUNCTION update_updated_at_column();
CREATE TRIGGER update_toll_transactions_updated_at BEFORE UPDATE ON toll_transactions FOR EACH ROW EXECUTE FUNCTION update_updated_at_column();
CREATE TRIGGER update_user_accounts_updated_at BEFORE UPDATE ON user_accounts FOR EACH ROW EXECUTE FUNCTION update_updated_at_column();