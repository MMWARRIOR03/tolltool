-- Experimental recovery step for the exact V1/V2 schema after recovery V3.
-- This is not part of the default Flyway chain or a complete upgrade path.
-- Fail instead of inventing a distance or associating a charge to another vehicle.
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM toll_transactions t
        LEFT JOIN route_segments s ON s.segment_id = t.segment_id
        WHERE s.segment_id IS NULL OR s.vehicle_id <> t.vehicle_id
           OR s.toll_zone_id IS NULL OR s.distance_km IS NULL OR s.distance_km <= 0
    ) THEN
        RAISE EXCEPTION 'Legacy toll transactions require matching vehicle, zone and positive route distance; reconcile before conversion';
    END IF;
    IF EXISTS (SELECT 1 FROM toll_zones WHERE road_type NOT IN
        ('HIGHWAY', 'EXPRESSWAY', 'NATIONAL_HIGHWAY', 'STATE_HIGHWAY', 'ARTERIAL_ROAD',
         'COLLECTOR_ROAD', 'BRIDGE', 'TUNNEL', 'URBAN_TOLL_ROAD', 'BYPASS')) THEN
        RAISE EXCEPTION 'Legacy toll zone has an unsupported road type; reconcile before conversion';
    END IF;
END $$;

-- Do not replace historical updated_at values with the migration time.
ALTER TABLE toll_transactions DISABLE TRIGGER update_toll_transactions_updated_at;
ALTER TABLE pricing_rules DISABLE TRIGGER update_pricing_rules_updated_at;

-- The V3 recovery step preserves UUID references; add the current model fields.
ALTER TABLE toll_zones
    ADD COLUMN zone_code VARCHAR(20) UNIQUE,
    ADD COLUMN description VARCHAR(500),
    ADD COLUMN max_speed_limit INTEGER,
    ADD COLUMN priority INTEGER NOT NULL DEFAULT 5,
    ADD COLUMN created_by VARCHAR(50),
    ADD COLUMN updated_by VARCHAR(50);

ALTER TABLE route_segments
    ADD COLUMN route_path GEOMETRY(LINESTRING, 4326),
    ADD COLUMN average_speed NUMERIC(6, 2),
    ADD COLUMN max_speed NUMERIC(6, 2),
    ADD COLUMN min_speed NUMERIC(6, 2),
    ADD COLUMN gps_points_count INTEGER,
    ADD COLUMN data_quality_score NUMERIC(3, 2),
    ADD COLUMN fraud_flags VARCHAR(255),
    ADD COLUMN notes VARCHAR(500);
ALTER TABLE route_segments ALTER COLUMN distance_km TYPE NUMERIC(10, 3);
ALTER TABLE route_segments ALTER COLUMN status DROP DEFAULT;
ALTER TABLE route_segments ALTER COLUMN status TYPE VARCHAR(255) USING status::text;
ALTER TABLE route_segments ALTER COLUMN status SET DEFAULT 'ACTIVE';

-- Keep the original UUIDs and monetary values; derive only existing references.
ALTER TABLE toll_transactions RENAME COLUMN segment_id TO route_segment_id;
ALTER TABLE toll_transactions RENAME COLUMN final_amount TO total_amount;
ALTER TABLE toll_transactions RENAME COLUMN pricing_multiplier TO dynamic_multiplier;
ALTER TABLE toll_transactions RENAME COLUMN payment_time TO payment_processed_at;
ALTER TABLE toll_transactions ALTER COLUMN dynamic_multiplier TYPE NUMERIC(5, 3);
ALTER TABLE toll_transactions ALTER COLUMN payment_status DROP DEFAULT;
ALTER TABLE toll_transactions ALTER COLUMN payment_status TYPE VARCHAR(255) USING payment_status::text;
ALTER TABLE toll_transactions ALTER COLUMN payment_status SET DEFAULT 'PENDING';
ALTER TABLE toll_transactions
    ADD COLUMN toll_zone_id UUID,
    ADD COLUMN distance_km NUMERIC(10, 3),
    ADD COLUMN gateway_transaction_id VARCHAR(100),
    ADD COLUMN retry_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN failure_reason VARCHAR(500),
    ADD COLUMN pricing_context TEXT,
    ADD COLUMN fraud_score NUMERIC(3, 2),
    ADD COLUMN is_disputed BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN dispute_reason VARCHAR(500),
    ADD COLUMN notes VARCHAR(1000),
    ADD COLUMN created_by VARCHAR(50),
    ADD COLUMN updated_by VARCHAR(50);
UPDATE toll_transactions t SET toll_zone_id = s.toll_zone_id, distance_km = s.distance_km
FROM route_segments s WHERE s.segment_id = t.route_segment_id;
ALTER TABLE toll_transactions ALTER COLUMN toll_zone_id SET NOT NULL;
ALTER TABLE toll_transactions ALTER COLUMN distance_km SET NOT NULL;
ALTER TABLE toll_transactions ADD CONSTRAINT fk_toll_transactions_zone_recovery
    FOREIGN KEY (toll_zone_id) REFERENCES toll_zones(zone_id);

-- Retain both the source JSON and original active state. Current rule semantics
-- differ from legacy JSON, so no migrated rule is activated without review.
ALTER TABLE pricing_rules ALTER COLUMN pricing_type TYPE VARCHAR(255) USING pricing_type::text;
ALTER TABLE pricing_rules ALTER COLUMN multiplier TYPE NUMERIC(5, 3);
ALTER TABLE pricing_rules ALTER COLUMN toll_zone_id DROP NOT NULL;
ALTER TABLE pricing_rules
    ADD COLUMN rule_code VARCHAR(50) UNIQUE,
    ADD COLUMN description VARCHAR(500),
    ADD COLUMN condition_expression TEXT,
    ADD COLUMN effective_from TIMESTAMP,
    ADD COLUMN effective_to TIMESTAMP,
    ADD COLUMN priority INTEGER NOT NULL DEFAULT 50,
    ADD COLUMN min_traffic_density INTEGER,
    ADD COLUMN max_traffic_density INTEGER,
    ADD COLUMN weather_conditions VARCHAR(200),
    ADD COLUMN usage_count BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN total_revenue_impact NUMERIC(15, 2) DEFAULT 0,
    ADD COLUMN last_applied_at TIMESTAMP,
    ADD COLUMN notes VARCHAR(1000),
    ADD COLUMN created_by VARCHAR(50),
    ADD COLUMN updated_by VARCHAR(50),
    ADD COLUMN legacy_is_active BOOLEAN;
UPDATE pricing_rules SET condition_expression = condition_json::text,
    effective_from = created_at AT TIME ZONE 'UTC', legacy_is_active = is_active, is_active = FALSE;
ALTER TABLE pricing_rules ALTER COLUMN effective_from SET NOT NULL;

CREATE TABLE pricing_rule_days (
    rule_id UUID NOT NULL REFERENCES pricing_rules(rule_id) ON DELETE CASCADE,
    day_of_week VARCHAR(10) NOT NULL CHECK (day_of_week IN
      ('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY')),
    PRIMARY KEY (rule_id, day_of_week)
);
INSERT INTO pricing_rule_days (rule_id, day_of_week)
SELECT p.rule_id, day.value
FROM pricing_rules p
CROSS JOIN LATERAL jsonb_array_elements_text(p.condition_json -> 'daysOfWeek') AS day(value)
WHERE jsonb_typeof(p.condition_json -> 'daysOfWeek') = 'array';

CREATE TABLE pricing_rule_vehicle_types (
    rule_id UUID NOT NULL REFERENCES pricing_rules(rule_id) ON DELETE CASCADE,
    vehicle_type VARCHAR(255) NOT NULL,
    PRIMARY KEY (rule_id, vehicle_type)
);

CREATE INDEX idx_toll_transactions_route_segment ON toll_transactions(route_segment_id);
CREATE INDEX idx_pricing_rules_toll_zone ON pricing_rules(toll_zone_id);

ALTER TABLE toll_transactions ENABLE TRIGGER update_toll_transactions_updated_at;
ALTER TABLE pricing_rules ENABLE TRIGGER update_pricing_rules_updated_at;
