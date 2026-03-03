-- Insert sample toll zones for testing
-- Mumbai-Pune Expressway toll zones
INSERT INTO toll_zones (zone_id, zone_name, geofence, base_rate, road_type, is_active) VALUES
('ZONE_001', 'Mumbai-Pune Expressway Entry', 
 ST_GeomFromText('POLYGON((73.0 19.0, 73.1 19.0, 73.1 19.1, 73.0 19.1, 73.0 19.0))', 4326),
 50.00, 'EXPRESSWAY', true),

('ZONE_002', 'Mumbai-Pune Expressway Mid', 
 ST_GeomFromText('POLYGON((73.5 18.8, 73.6 18.8, 73.6 18.9, 73.5 18.9, 73.5 18.8))', 4326),
 75.00, 'EXPRESSWAY', true),

('ZONE_003', 'Mumbai-Pune Expressway Exit', 
 ST_GeomFromText('POLYGON((73.8 18.5, 73.9 18.5, 73.9 18.6, 73.8 18.6, 73.8 18.5))', 4326),
 60.00, 'EXPRESSWAY', true);

-- Delhi-Gurgaon Expressway toll zones
INSERT INTO toll_zones (zone_id, zone_name, geofence, base_rate, road_type, is_active) VALUES
('ZONE_004', 'Delhi-Gurgaon Expressway Entry', 
 ST_GeomFromText('POLYGON((77.0 28.4, 77.1 28.4, 77.1 28.5, 77.0 28.5, 77.0 28.4))', 4326),
 40.00, 'EXPRESSWAY', true),

('ZONE_005', 'Delhi-Gurgaon Expressway Exit', 
 ST_GeomFromText('POLYGON((77.2 28.3, 77.3 28.3, 77.3 28.4, 77.2 28.4, 77.2 28.3))', 4326),
 45.00, 'EXPRESSWAY', true);

-- Insert sample pricing rules
INSERT INTO pricing_rules (toll_zone_id, rule_name, pricing_type, condition_json, multiplier, start_time, end_time, is_active) VALUES
-- Peak hour pricing
('ZONE_001', 'Morning Peak Hours', 'TIME_BASED', 
 '{"timeRange": {"start": "07:00", "end": "09:00"}, "daysOfWeek": ["MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY"]}',
 1.5, '07:00:00', '09:00:00', true),

('ZONE_001', 'Evening Peak Hours', 'TIME_BASED',
 '{"timeRange": {"start": "18:00", "end": "20:00"}, "daysOfWeek": ["MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY"]}',
 1.5, '18:00:00', '20:00:00', true),

-- Traffic-based pricing
('ZONE_002', 'High Traffic Multiplier', 'TRAFFIC_BASED',
 '{"trafficDensity": {"threshold": 80, "operator": "GREATER_THAN"}}',
 1.3, null, null, true),

('ZONE_003', 'Low Traffic Discount', 'TRAFFIC_BASED',
 '{"trafficDensity": {"threshold": 30, "operator": "LESS_THAN"}}',
 0.8, null, null, true),

-- Weather-based pricing
('ZONE_004', 'Adverse Weather Discount', 'WEATHER_BASED',
 '{"weatherConditions": ["RAIN", "FOG", "STORM"]}',
 0.8, null, null, true);

-- Insert sample test vehicle
INSERT INTO vehicles (vehicle_id, registration_number, vehicle_type, owner_id, device_id, device_imei, status) VALUES
('VEH_001', 'MH12AB1234', 'CAR', 'USER_001', 'ESP32_001', '123456789012345', 'ACTIVE'),
('VEH_002', 'DL01CD5678', 'TRUCK', 'USER_002', 'ESP32_002', '123456789012346', 'ACTIVE'),
('VEH_003', 'KA03EF9012', 'BUS', 'USER_003', 'ESP32_003', '123456789012347', 'ACTIVE');

-- Insert sample user accounts
INSERT INTO user_accounts (user_id, email, phone_number, password_hash, first_name, last_name, account_balance) VALUES
('550e8400-e29b-41d4-a716-446655440001', 'user1@example.com', '+919876543210', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iYqiSfFe5ldxjdl.4bJbzNpjNLDa', 'John', 'Doe', 1000.00),
('550e8400-e29b-41d4-a716-446655440002', 'user2@example.com', '+919876543211', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iYqiSfFe5ldxjdl.4bJbzNpjNLDa', 'Jane', 'Smith', 1500.00),
('550e8400-e29b-41d4-a716-446655440003', 'user3@example.com', '+919876543212', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iYqiSfFe5ldxjdl.4bJbzNpjNLDa', 'Bob', 'Johnson', 800.00);

-- Link vehicles to users
INSERT INTO user_vehicles (user_id, vehicle_id, is_primary) VALUES
('550e8400-e29b-41d4-a716-446655440001', 'VEH_001', true),
('550e8400-e29b-41d4-a716-446655440002', 'VEH_002', true),
('550e8400-e29b-41d4-a716-446655440003', 'VEH_003', true);