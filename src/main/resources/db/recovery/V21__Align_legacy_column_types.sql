-- Experimental continuation after V6 and V20. Preserve UUID text exactly and
-- reject legacy enum values that the current application cannot deserialize.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM vehicle_blacklist WHERE blacklist_reason::text NOT IN
        ('FRAUD_DETECTED', 'REPEATED_VIOLATIONS', 'DEVICE_TAMPERING', 'ADMINISTRATIVE', 'SYSTEM_ABUSE')) THEN
        RAISE EXCEPTION 'Legacy blacklist reasons require explicit reconciliation';
    END IF;
    IF EXISTS (SELECT 1 FROM toll_transactions WHERE payment_method IS NOT NULL AND payment_method NOT IN
        ('CREDIT_CARD', 'DEBIT_CARD', 'DIGITAL_WALLET', 'WALLET', 'BANK_TRANSFER', 'NET_BANKING',
         'PREPAID_ACCOUNT', 'MOBILE_PAYMENT', 'UPI', 'FASTAG', 'CASH')) THEN
        RAISE EXCEPTION 'Legacy payment methods require explicit reconciliation';
    END IF;
END $$;

ALTER TABLE geofence_violations ALTER COLUMN violation_id DROP DEFAULT;
ALTER TABLE geofence_violations ALTER COLUMN violation_id TYPE VARCHAR(255) USING violation_id::text;
ALTER TABLE vehicle_blacklist ALTER COLUMN blacklist_id DROP DEFAULT;
ALTER TABLE vehicle_blacklist ALTER COLUMN blacklist_id TYPE VARCHAR(255) USING blacklist_id::text;

DROP INDEX idx_geofence_violations_unresolved;
ALTER TABLE geofence_violations ALTER COLUMN status DROP DEFAULT;
ALTER TABLE geofence_violations ALTER COLUMN status TYPE VARCHAR(255) USING status::text;
ALTER TABLE geofence_violations ALTER COLUMN status SET DEFAULT 'PENDING';
ALTER TABLE geofence_violations ALTER COLUMN violation_type TYPE VARCHAR(255) USING violation_type::text;
CREATE INDEX idx_geofence_violations_unresolved ON geofence_violations(detected_at DESC)
    WHERE status IN ('PENDING', 'UNDER_INVESTIGATION');
ALTER TABLE vehicle_blacklist ALTER COLUMN blacklist_reason TYPE VARCHAR(255) USING blacklist_reason::text;

ALTER TABLE vehicles ALTER COLUMN status DROP DEFAULT;
ALTER TABLE vehicles ALTER COLUMN status TYPE VARCHAR(255) USING status::text;
ALTER TABLE vehicles ALTER COLUMN status SET DEFAULT 'ACTIVE';
ALTER TABLE vehicles ALTER COLUMN vehicle_type TYPE VARCHAR(255) USING vehicle_type::text;

-- LocalDateTime in the current model has no offset. Convert stored instants to
-- UTC wall time explicitly; deployments must confirm this convention first.
DO $$
DECLARE col RECORD;
BEGIN
    FOR col IN SELECT table_name, column_name FROM information_schema.columns
        WHERE table_schema = current_schema() AND data_type = 'timestamp with time zone'
          AND table_name IN ('vehicles', 'location_data', 'toll_zones', 'route_segments',
                             'toll_transactions', 'pricing_rules', 'geofence_violations', 'vehicle_blacklist')
    LOOP
        EXECUTE format('ALTER TABLE %I ALTER COLUMN %I TYPE timestamp without time zone USING %I AT TIME ZONE %L',
                       col.table_name, col.column_name, col.column_name, 'UTC');
    END LOOP;
END $$;
