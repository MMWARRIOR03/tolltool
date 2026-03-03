-- Add toll zones for E2E testing that match test GPS coordinates
-- Test coordinates: Entry (19.0760, 72.8777), Exit (19.1760, 72.9777)

-- Mumbai Test Zone - covers the entry point but not the exit point
-- This ensures the vehicle enters and exits the zone during the E2E test
INSERT INTO toll_zones (zone_id, zone_name, geofence, base_rate, road_type, is_active, priority, created_at, updated_at) 
VALUES (
  '550e8400-e29b-41d4-a716-446655440001', 
  'Mumbai Test Zone', 
  ST_GeomFromText('POLYGON((72.87 19.07, 72.88 19.07, 72.88 19.08, 72.87 19.08, 72.87 19.07))', 4326),
  5.00, 
  'HIGHWAY', 
  true, 
  5, 
  CURRENT_TIMESTAMP, 
  CURRENT_TIMESTAMP
);

-- Add pricing rules for the test zone
INSERT INTO pricing_rules (rule_id, toll_zone_id, rule_name, pricing_type, multiplier, priority, start_time, end_time, is_active, effective_from, created_at, updated_at, usage_count) 
VALUES (
  gen_random_uuid(), 
  '550e8400-e29b-41d4-a716-446655440001', 
  'Standard Rate', 
  'TIME_BASED', 
  1.0, 
  5, 
  '00:00:00', 
  '23:59:59', 
  true, 
  CURRENT_TIMESTAMP, 
  CURRENT_TIMESTAMP, 
  CURRENT_TIMESTAMP, 
  0
);
