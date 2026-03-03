-- Create enum types for toll transactions and pricing rules
CREATE TYPE payment_status AS ENUM (
    'PENDING', 'PROCESSING', 'COMPLETED', 'FAILED', 
    'CANCELLED', 'REFUNDED', 'DISPUTED', 'EXPIRED'
);

CREATE TYPE payment_method AS ENUM (
    'UPI', 'CREDIT_CARD', 'DEBIT_CARD', 'FASTAG', 
    'NET_BANKING', 'WALLET', 'CASH', 'BANK_TRANSFER'
);

CREATE TYPE pricing_type AS ENUM (
    'TIME_BASED', 'TRAFFIC_BASED', 'WEATHER_BASED', 'EVENT_BASED',
    'VEHICLE_TYPE_BASED', 'DISTANCE_BASED', 'SEASONAL', 
    'PROMOTIONAL', 'SURGE', 'BASE'
);

-- Create toll_transactions table
CREATE TABLE toll_transactions (
    transaction_id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    vehicle_id VARCHAR(50) NOT NULL,
    route_segment_id UUID NOT NULL,
    toll_zone_id UUID NOT NULL,
    base_amount DECIMAL(10, 2) NOT NULL,
    dynamic_multiplier DECIMAL(5, 3) NOT NULL DEFAULT 1.000,
    total_amount DECIMAL(10, 2) NOT NULL,
    distance_km DECIMAL(10, 3) NOT NULL,
    payment_status payment_status NOT NULL DEFAULT 'PENDING',
    payment_method payment_method,
    payment_reference VARCHAR(100),
    gateway_transaction_id VARCHAR(100),
    transaction_time TIMESTAMP NOT NULL,
    payment_processed_at TIMESTAMP,
    retry_count INTEGER NOT NULL DEFAULT 0,
    failure_reason VARCHAR(500),
    pricing_context TEXT,
    fraud_score DECIMAL(3, 2),
    is_disputed BOOLEAN NOT NULL DEFAULT FALSE,
    dispute_reason VARCHAR(500),
    notes VARCHAR(1000),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(50),
    updated_by VARCHAR(50),
    
    -- Constraints
    CONSTRAINT chk_toll_transactions_base_amount CHECK (base_amount >= 0 AND base_amount <= 10000),
    CONSTRAINT chk_toll_transactions_dynamic_multiplier CHECK (dynamic_multiplier >= 0.1 AND dynamic_multiplier <= 10.0),
    CONSTRAINT chk_toll_transactions_total_amount CHECK (total_amount >= 0 AND total_amount <= 50000),
    CONSTRAINT chk_toll_transactions_distance_km CHECK (distance_km >= 0.001 AND distance_km <= 10000),
    CONSTRAINT chk_toll_transactions_retry_count CHECK (retry_count >= 0 AND retry_count <= 10),
    CONSTRAINT chk_toll_transactions_fraud_score CHECK (fraud_score IS NULL OR (fraud_score >= 0 AND fraud_score <= 1)),
    
    -- Foreign key constraints
    CONSTRAINT fk_toll_transactions_vehicle FOREIGN KEY (vehicle_id) REFERENCES vehicles(vehicle_id),
    CONSTRAINT fk_toll_transactions_route_segment FOREIGN KEY (route_segment_id) REFERENCES route_segments(segment_id),
    CONSTRAINT fk_toll_transactions_toll_zone FOREIGN KEY (toll_zone_id) REFERENCES toll_zones(zone_id)
);

-- Create pricing_rules table
CREATE TABLE pricing_rules (
    rule_id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    rule_name VARCHAR(100) NOT NULL,
    rule_code VARCHAR(50) UNIQUE,
    description VARCHAR(500),
    toll_zone_id UUID, -- NULL means applies to all zones
    pricing_type pricing_type NOT NULL,
    multiplier DECIMAL(5, 3) NOT NULL,
    condition_expression TEXT,
    start_time TIME,
    end_time TIME,
    effective_from TIMESTAMP NOT NULL,
    effective_to TIMESTAMP,
    priority INTEGER NOT NULL DEFAULT 50,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    min_traffic_density INTEGER,
    max_traffic_density INTEGER,
    weather_conditions VARCHAR(200),
    usage_count BIGINT NOT NULL DEFAULT 0,
    total_revenue_impact DECIMAL(15, 2) DEFAULT 0,
    last_applied_at TIMESTAMP,
    notes VARCHAR(1000),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(50),
    updated_by VARCHAR(50),
    
    -- Constraints
    CONSTRAINT chk_pricing_rules_multiplier CHECK (multiplier >= 0.1 AND multiplier <= 10.0),
    CONSTRAINT chk_pricing_rules_priority CHECK (priority >= 1 AND priority <= 100),
    CONSTRAINT chk_pricing_rules_min_traffic_density CHECK (min_traffic_density IS NULL OR (min_traffic_density >= 0 AND min_traffic_density <= 100)),
    CONSTRAINT chk_pricing_rules_max_traffic_density CHECK (max_traffic_density IS NULL OR (max_traffic_density >= 0 AND max_traffic_density <= 100)),
    CONSTRAINT chk_pricing_rules_usage_count CHECK (usage_count >= 0),
    CONSTRAINT chk_pricing_rules_rule_code_format CHECK (rule_code IS NULL OR rule_code ~ '^[A-Z0-9_]+$'),
    
    -- Foreign key constraints
    CONSTRAINT fk_pricing_rules_toll_zone FOREIGN KEY (toll_zone_id) REFERENCES toll_zones(zone_id)
);

-- Create junction table for pricing rule applicable days
CREATE TABLE pricing_rule_days (
    rule_id UUID NOT NULL,
    day_of_week VARCHAR(10) NOT NULL,
    
    PRIMARY KEY (rule_id, day_of_week),
    CONSTRAINT fk_pricing_rule_days_rule FOREIGN KEY (rule_id) REFERENCES pricing_rules(rule_id) ON DELETE CASCADE,
    CONSTRAINT chk_pricing_rule_days_day_of_week CHECK (day_of_week IN ('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'))
);

-- Create junction table for pricing rule applicable vehicle types
CREATE TABLE pricing_rule_vehicle_types (
    rule_id UUID NOT NULL,
    vehicle_type vehicle_type NOT NULL,
    
    PRIMARY KEY (rule_id, vehicle_type),
    CONSTRAINT fk_pricing_rule_vehicle_types_rule FOREIGN KEY (rule_id) REFERENCES pricing_rules(rule_id) ON DELETE CASCADE
);

-- Create indexes for toll_transactions
CREATE INDEX idx_toll_transactions_vehicle_time ON toll_transactions(vehicle_id, transaction_time);
CREATE INDEX idx_toll_transactions_status ON toll_transactions(payment_status);
CREATE INDEX idx_toll_transactions_route_segment ON toll_transactions(route_segment_id);
CREATE INDEX idx_toll_transactions_payment_ref ON toll_transactions(payment_reference);
CREATE INDEX idx_toll_transactions_amount ON toll_transactions(total_amount);
CREATE INDEX idx_toll_transactions_time ON toll_transactions(transaction_time);
CREATE INDEX idx_toll_transactions_toll_zone ON toll_transactions(toll_zone_id);
CREATE INDEX idx_toll_transactions_gateway_id ON toll_transactions(gateway_transaction_id);
CREATE INDEX idx_toll_transactions_disputed ON toll_transactions(is_disputed);
CREATE INDEX idx_toll_transactions_fraud_score ON toll_transactions(fraud_score);
CREATE INDEX idx_toll_transactions_payment_method ON toll_transactions(payment_method);
CREATE INDEX idx_toll_transactions_created_at ON toll_transactions(created_at);

-- Create indexes for pricing_rules
CREATE INDEX idx_pricing_rules_toll_zone ON pricing_rules(toll_zone_id);
CREATE INDEX idx_pricing_rules_type_active ON pricing_rules(pricing_type, is_active);
CREATE INDEX idx_pricing_rules_priority ON pricing_rules(priority);
CREATE INDEX idx_pricing_rules_time_range ON pricing_rules(start_time, end_time);
CREATE INDEX idx_pricing_rules_effective_dates ON pricing_rules(effective_from, effective_to);
CREATE INDEX idx_pricing_rules_active ON pricing_rules(is_active);
CREATE INDEX idx_pricing_rules_usage_count ON pricing_rules(usage_count);
CREATE INDEX idx_pricing_rules_last_applied ON pricing_rules(last_applied_at);
CREATE INDEX idx_pricing_rules_created_by ON pricing_rules(created_by);
CREATE INDEX idx_pricing_rules_rule_name ON pricing_rules(rule_name);

-- Create triggers for updated_at columns
CREATE TRIGGER update_toll_transactions_updated_at 
    BEFORE UPDATE ON toll_transactions 
    FOR EACH ROW EXECUTE FUNCTION update_updated_at_column();

CREATE TRIGGER update_pricing_rules_updated_at 
    BEFORE UPDATE ON pricing_rules 
    FOR EACH ROW EXECUTE FUNCTION update_updated_at_column();

-- Create function to validate toll transaction amounts
CREATE OR REPLACE FUNCTION validate_toll_transaction_amounts()
RETURNS TRIGGER AS $
BEGIN
    -- Ensure total amount matches base amount * dynamic multiplier
    IF ABS(NEW.total_amount - (NEW.base_amount * NEW.dynamic_multiplier)) > 0.01 THEN
        RAISE EXCEPTION 'Total amount must equal base amount multiplied by dynamic multiplier';
    END IF;
    
    -- Ensure transaction time is not in the future
    IF NEW.transaction_time > CURRENT_TIMESTAMP THEN
        RAISE EXCEPTION 'Transaction time cannot be in the future';
    END IF;
    
    -- Ensure payment processed time is after transaction time
    IF NEW.payment_processed_at IS NOT NULL AND NEW.payment_processed_at < NEW.transaction_time THEN
        RAISE EXCEPTION 'Payment processed time cannot be before transaction time';
    END IF;
    
    RETURN NEW;
END;
$ LANGUAGE plpgsql;

-- Create trigger for toll transaction validation
CREATE TRIGGER validate_toll_transaction_amounts_trigger
    BEFORE INSERT OR UPDATE ON toll_transactions
    FOR EACH ROW EXECUTE FUNCTION validate_toll_transaction_amounts();

-- Create function to validate pricing rule dates and times
CREATE OR REPLACE FUNCTION validate_pricing_rule_dates()
RETURNS TRIGGER AS $
BEGIN
    -- Ensure effective_from is not after effective_to
    IF NEW.effective_to IS NOT NULL AND NEW.effective_from > NEW.effective_to THEN
        RAISE EXCEPTION 'Effective from date cannot be after effective to date';
    END IF;
    
    -- Ensure min_traffic_density is not greater than max_traffic_density
    IF NEW.min_traffic_density IS NOT NULL AND NEW.max_traffic_density IS NOT NULL 
       AND NEW.min_traffic_density > NEW.max_traffic_density THEN
        RAISE EXCEPTION 'Minimum traffic density cannot be greater than maximum traffic density';
    END IF;
    
    -- Ensure start_time and end_time are both provided or both null for time-based rules
    IF NEW.pricing_type = 'TIME_BASED' AND ((NEW.start_time IS NULL) != (NEW.end_time IS NULL)) THEN
        RAISE EXCEPTION 'For time-based rules, both start_time and end_time must be provided or both must be null';
    END IF;
    
    RETURN NEW;
END;
$ LANGUAGE plpgsql;

-- Create trigger for pricing rule validation
CREATE TRIGGER validate_pricing_rule_dates_trigger
    BEFORE INSERT OR UPDATE ON pricing_rules
    FOR EACH ROW EXECUTE FUNCTION validate_pricing_rule_dates();

-- Create function to automatically update pricing rule usage statistics
CREATE OR REPLACE FUNCTION update_pricing_rule_usage()
RETURNS TRIGGER AS $
BEGIN
    -- This function would be called when a pricing rule is applied
    -- For now, it's a placeholder for future implementation
    RETURN NEW;
END;
$ LANGUAGE plpgsql;

-- Create views for reporting and analytics

-- View for transaction summary by date
CREATE OR REPLACE VIEW daily_transaction_summary AS
SELECT 
    DATE(transaction_time) as transaction_date,
    COUNT(*) as total_transactions,
    COUNT(CASE WHEN payment_status = 'COMPLETED' THEN 1 END) as completed_transactions,
    COUNT(CASE WHEN payment_status = 'FAILED' THEN 1 END) as failed_transactions,
    COUNT(CASE WHEN payment_status = 'DISPUTED' THEN 1 END) as disputed_transactions,
    COALESCE(SUM(CASE WHEN payment_status = 'COMPLETED' THEN total_amount END), 0) as total_revenue,
    COALESCE(AVG(CASE WHEN payment_status = 'COMPLETED' THEN total_amount END), 0) as avg_transaction_amount,
    COALESCE(SUM(CASE WHEN payment_status = 'COMPLETED' THEN distance_km END), 0) as total_distance_km
FROM toll_transactions
GROUP BY DATE(transaction_time)
ORDER BY transaction_date DESC;

-- View for toll zone performance
CREATE OR REPLACE VIEW toll_zone_performance AS
SELECT 
    tz.zone_id,
    tz.zone_name,
    tz.zone_code,
    tz.road_type,
    tz.base_rate,
    COUNT(tt.transaction_id) as total_transactions,
    COUNT(CASE WHEN tt.payment_status = 'COMPLETED' THEN 1 END) as completed_transactions,
    COALESCE(SUM(CASE WHEN tt.payment_status = 'COMPLETED' THEN tt.total_amount END), 0) as total_revenue,
    COALESCE(AVG(CASE WHEN tt.payment_status = 'COMPLETED' THEN tt.total_amount END), 0) as avg_transaction_amount,
    COALESCE(SUM(CASE WHEN tt.payment_status = 'COMPLETED' THEN tt.distance_km END), 0) as total_distance_km,
    COALESCE(AVG(CASE WHEN tt.payment_status = 'COMPLETED' THEN tt.distance_km END), 0) as avg_distance_km
FROM toll_zones tz
LEFT JOIN toll_transactions tt ON tz.zone_id = tt.toll_zone_id
WHERE tz.is_active = true
GROUP BY tz.zone_id, tz.zone_name, tz.zone_code, tz.road_type, tz.base_rate
ORDER BY total_revenue DESC;

-- View for pricing rule effectiveness
CREATE OR REPLACE VIEW pricing_rule_effectiveness AS
SELECT 
    pr.rule_id,
    pr.rule_name,
    pr.rule_code,
    pr.pricing_type,
    pr.multiplier,
    pr.priority,
    pr.usage_count,
    pr.total_revenue_impact,
    CASE 
        WHEN pr.usage_count > 0 THEN pr.total_revenue_impact / pr.usage_count
        ELSE 0
    END as avg_revenue_impact_per_use,
    pr.last_applied_at,
    pr.is_active,
    CASE 
        WHEN pr.effective_to IS NOT NULL AND pr.effective_to < CURRENT_TIMESTAMP THEN 'EXPIRED'
        WHEN pr.effective_from > CURRENT_TIMESTAMP THEN 'SCHEDULED'
        WHEN pr.is_active THEN 'ACTIVE'
        ELSE 'INACTIVE'
    END as current_status
FROM pricing_rules pr
ORDER BY pr.usage_count DESC, pr.total_revenue_impact DESC;

-- View for vehicle transaction history
CREATE OR REPLACE VIEW vehicle_transaction_history AS
SELECT 
    v.vehicle_id,
    v.registration_number,
    v.vehicle_type,
    v.owner_id,
    COUNT(tt.transaction_id) as total_transactions,
    COUNT(CASE WHEN tt.payment_status = 'COMPLETED' THEN 1 END) as completed_transactions,
    COUNT(CASE WHEN tt.payment_status = 'FAILED' THEN 1 END) as failed_transactions,
    COUNT(CASE WHEN tt.is_disputed = true THEN 1 END) as disputed_transactions,
    COALESCE(SUM(CASE WHEN tt.payment_status = 'COMPLETED' THEN tt.total_amount END), 0) as total_amount_paid,
    COALESCE(SUM(CASE WHEN tt.payment_status = 'COMPLETED' THEN tt.distance_km END), 0) as total_distance_traveled,
    COALESCE(AVG(CASE WHEN tt.payment_status = 'COMPLETED' THEN tt.total_amount END), 0) as avg_transaction_amount,
    MAX(tt.transaction_time) as last_transaction_time,
    COALESCE(AVG(CASE WHEN tt.fraud_score IS NOT NULL THEN tt.fraud_score END), 0) as avg_fraud_score
FROM vehicles v
LEFT JOIN toll_transactions tt ON v.vehicle_id = tt.vehicle_id
GROUP BY v.vehicle_id, v.registration_number, v.vehicle_type, v.owner_id
ORDER BY total_amount_paid DESC;

-- View for payment method analysis
CREATE OR REPLACE VIEW payment_method_analysis AS
SELECT 
    payment_method,
    COUNT(*) as total_transactions,
    COUNT(CASE WHEN payment_status = 'COMPLETED' THEN 1 END) as successful_transactions,
    COUNT(CASE WHEN payment_status = 'FAILED' THEN 1 END) as failed_transactions,
    ROUND(
        COUNT(CASE WHEN payment_status = 'COMPLETED' THEN 1 END) * 100.0 / COUNT(*), 2
    ) as success_rate_percent,
    COALESCE(SUM(CASE WHEN payment_status = 'COMPLETED' THEN total_amount END), 0) as total_revenue,
    COALESCE(AVG(CASE WHEN payment_status = 'COMPLETED' THEN total_amount END), 0) as avg_transaction_amount,
    COALESCE(AVG(retry_count), 0) as avg_retry_count
FROM toll_transactions
WHERE payment_method IS NOT NULL
GROUP BY payment_method
ORDER BY total_revenue DESC;

-- Create function to get active pricing rules for a specific context
CREATE OR REPLACE FUNCTION get_applicable_pricing_rules(
    p_toll_zone_id UUID,
    p_vehicle_type vehicle_type,
    p_current_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    p_traffic_density INTEGER DEFAULT NULL
)
RETURNS TABLE (
    rule_id UUID,
    rule_name VARCHAR(100),
    pricing_type pricing_type,
    multiplier DECIMAL(5, 3),
    priority INTEGER
) AS $
BEGIN
    RETURN QUERY
    SELECT 
        pr.rule_id,
        pr.rule_name,
        pr.pricing_type,
        pr.multiplier,
        pr.priority
    FROM pricing_rules pr
    WHERE pr.is_active = true
      AND (pr.toll_zone_id = p_toll_zone_id OR pr.toll_zone_id IS NULL)
      AND pr.effective_from <= p_current_time
      AND (pr.effective_to IS NULL OR pr.effective_to >= p_current_time)
      AND (pr.min_traffic_density IS NULL OR pr.min_traffic_density <= COALESCE(p_traffic_density, 50))
      AND (pr.max_traffic_density IS NULL OR pr.max_traffic_density >= COALESCE(p_traffic_density, 50))
      AND (
          NOT EXISTS (SELECT 1 FROM pricing_rule_vehicle_types prvt WHERE prvt.rule_id = pr.rule_id)
          OR EXISTS (SELECT 1 FROM pricing_rule_vehicle_types prvt WHERE prvt.rule_id = pr.rule_id AND prvt.vehicle_type = p_vehicle_type)
      )
    ORDER BY pr.priority DESC, pr.created_at ASC;
END;
$ LANGUAGE plpgsql;

-- Add comments for documentation
COMMENT ON TABLE toll_transactions IS 'Toll payment transactions with status tracking and audit trail';
COMMENT ON COLUMN toll_transactions.base_amount IS 'Base toll amount before dynamic pricing adjustments';
COMMENT ON COLUMN toll_transactions.dynamic_multiplier IS 'Multiplier applied for dynamic pricing (1.0 = no change)';
COMMENT ON COLUMN toll_transactions.total_amount IS 'Final amount charged after applying dynamic pricing';
COMMENT ON COLUMN toll_transactions.fraud_score IS 'Fraud risk score (0.0 to 1.0, higher = more suspicious)';
COMMENT ON COLUMN toll_transactions.pricing_context IS 'JSON string containing details of pricing rules applied';

COMMENT ON TABLE pricing_rules IS 'Dynamic pricing rules for toll calculation';
COMMENT ON COLUMN pricing_rules.multiplier IS 'Pricing multiplier (1.0 = no change, >1.0 = increase, <1.0 = decrease)';
COMMENT ON COLUMN pricing_rules.condition_expression IS 'JSON or expression string for complex pricing conditions';
COMMENT ON COLUMN pricing_rules.priority IS 'Rule priority (1-100, higher = more priority when rules conflict)';
COMMENT ON COLUMN pricing_rules.usage_count IS 'Number of times this rule has been applied';
COMMENT ON COLUMN pricing_rules.total_revenue_impact IS 'Total revenue impact (positive or negative) from this rule';

-- Insert some sample pricing rules for testing
INSERT INTO pricing_rules (rule_name, rule_code, description, pricing_type, multiplier, effective_from, priority, created_by) VALUES
('Peak Hour Surge', 'PEAK_SURGE', 'Increase rates during peak hours (7-9 AM, 6-8 PM)', 'TIME_BASED', 1.5, CURRENT_TIMESTAMP, 80, 'system'),
('Off-Peak Discount', 'OFF_PEAK_DISCOUNT', 'Reduce rates during off-peak hours (10 PM - 6 AM)', 'TIME_BASED', 0.8, CURRENT_TIMESTAMP, 70, 'system'),
('High Traffic Surge', 'TRAFFIC_SURGE', 'Increase rates when traffic density exceeds 80%', 'TRAFFIC_BASED', 1.3, CURRENT_TIMESTAMP, 85, 'system'),
('Weather Discount', 'WEATHER_DISCOUNT', 'Reduce rates during adverse weather conditions', 'WEATHER_BASED', 0.9, CURRENT_TIMESTAMP, 60, 'system'),
('Weekend Premium', 'WEEKEND_PREMIUM', 'Slight increase for weekend travel', 'TIME_BASED', 1.1, CURRENT_TIMESTAMP, 50, 'system');

-- Insert applicable days for time-based rules
INSERT INTO pricing_rule_days (rule_id, day_of_week) 
SELECT rule_id, 'MONDAY' FROM pricing_rules WHERE rule_code = 'PEAK_SURGE'
UNION ALL
SELECT rule_id, 'TUESDAY' FROM pricing_rules WHERE rule_code = 'PEAK_SURGE'
UNION ALL
SELECT rule_id, 'WEDNESDAY' FROM pricing_rules WHERE rule_code = 'PEAK_SURGE'
UNION ALL
SELECT rule_id, 'THURSDAY' FROM pricing_rules WHERE rule_code = 'PEAK_SURGE'
UNION ALL
SELECT rule_id, 'FRIDAY' FROM pricing_rules WHERE rule_code = 'PEAK_SURGE'
UNION ALL
SELECT rule_id, 'SATURDAY' FROM pricing_rules WHERE rule_code = 'WEEKEND_PREMIUM'
UNION ALL
SELECT rule_id, 'SUNDAY' FROM pricing_rules WHERE rule_code = 'WEEKEND_PREMIUM';

-- Update pricing rules with time ranges
UPDATE pricing_rules SET start_time = '07:00:00', end_time = '09:00:00' WHERE rule_code = 'PEAK_SURGE';
UPDATE pricing_rules SET start_time = '22:00:00', end_time = '06:00:00' WHERE rule_code = 'OFF_PEAK_DISCOUNT';
UPDATE pricing_rules SET min_traffic_density = 80 WHERE rule_code = 'TRAFFIC_SURGE';
UPDATE pricing_rules SET weather_conditions = 'rain,storm,fog,snow' WHERE rule_code = 'WEATHER_DISCOUNT';

-- Grant necessary permissions (adjust as needed for your security model)
-- GRANT SELECT, INSERT, UPDATE ON toll_transactions TO toll_system_app_role;
-- GRANT SELECT, INSERT, UPDATE ON pricing_rules TO toll_system_app_role;
-- GRANT SELECT ON daily_transaction_summary TO toll_system_read_role;
-- GRANT SELECT ON toll_zone_performance TO toll_system_read_role;
-- GRANT SELECT ON pricing_rule_effectiveness TO toll_system_read_role;
-- GRANT SELECT ON vehicle_transaction_history TO toll_system_read_role;
-- GRANT SELECT ON payment_method_analysis TO toll_system_read_role;