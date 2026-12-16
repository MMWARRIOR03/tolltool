-- Preserve exact source decimals while making nonfinancial metric columns match
-- the application's Double mappings. Technical updates must not rewrite audit
-- timestamps. The legacy copies are retained for reconciliation.
ALTER TABLE system_event_logs DISABLE TRIGGER update_system_event_updated_at;
ALTER TABLE system_event_logs ADD COLUMN legacy_cpu_usage_percent NUMERIC(5, 2);
UPDATE system_event_logs SET legacy_cpu_usage_percent = cpu_usage_percent;
ALTER TABLE system_event_logs ALTER COLUMN cpu_usage_percent TYPE DOUBLE PRECISION USING cpu_usage_percent::double precision;
ALTER TABLE system_event_logs ENABLE TRIGGER update_system_event_updated_at;

ALTER TABLE toll_transaction_audit_logs DISABLE TRIGGER update_toll_audit_updated_at;
ALTER TABLE toll_transaction_audit_logs
    ADD COLUMN legacy_distance_km NUMERIC(8, 3),
    ADD COLUMN legacy_entry_latitude NUMERIC(8, 6),
    ADD COLUMN legacy_entry_longitude NUMERIC(9, 6),
    ADD COLUMN legacy_exit_latitude NUMERIC(8, 6),
    ADD COLUMN legacy_exit_longitude NUMERIC(9, 6);
UPDATE toll_transaction_audit_logs SET
    legacy_distance_km = distance_km, legacy_entry_latitude = entry_latitude,
    legacy_entry_longitude = entry_longitude, legacy_exit_latitude = exit_latitude,
    legacy_exit_longitude = exit_longitude;
ALTER TABLE toll_transaction_audit_logs ALTER COLUMN distance_km TYPE DOUBLE PRECISION USING distance_km::double precision;
ALTER TABLE toll_transaction_audit_logs ALTER COLUMN entry_latitude TYPE DOUBLE PRECISION USING entry_latitude::double precision;
ALTER TABLE toll_transaction_audit_logs ALTER COLUMN entry_longitude TYPE DOUBLE PRECISION USING entry_longitude::double precision;
ALTER TABLE toll_transaction_audit_logs ALTER COLUMN exit_latitude TYPE DOUBLE PRECISION USING exit_latitude::double precision;
ALTER TABLE toll_transaction_audit_logs ALTER COLUMN exit_longitude TYPE DOUBLE PRECISION USING exit_longitude::double precision;
ALTER TABLE toll_transaction_audit_logs ENABLE TRIGGER update_toll_audit_updated_at;
