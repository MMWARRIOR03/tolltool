-- Isolated recovery experiment for the exact V1/V2 schema, not the default
-- Flyway history. Preserve the legacy identifiers for audit and reconciliation.
-- Temporarily disable V1's timestamp triggers so technical updates do not
-- rewrite historical audit timestamps. PostgreSQL rolls this back on failure.
ALTER TABLE toll_zones DISABLE TRIGGER update_toll_zones_updated_at;
ALTER TABLE route_segments DISABLE TRIGGER update_route_segments_updated_at;
ALTER TABLE pricing_rules DISABLE TRIGGER update_pricing_rules_updated_at;

CREATE TABLE legacy_toll_zone_id_map (
    legacy_zone_id VARCHAR(50) PRIMARY KEY,
    zone_id UUID NOT NULL UNIQUE
);

INSERT INTO legacy_toll_zone_id_map (legacy_zone_id, zone_id)
SELECT zone_id, uuid_generate_v5(uuid_ns_url(), 'tolltool:zone:' || zone_id)
FROM toll_zones;

ALTER TABLE toll_zones ADD COLUMN migration_zone_id UUID;
UPDATE toll_zones z SET migration_zone_id = m.zone_id
FROM legacy_toll_zone_id_map m WHERE z.zone_id = m.legacy_zone_id;

ALTER TABLE route_segments ADD COLUMN migration_zone_id UUID;
UPDATE route_segments r SET migration_zone_id = m.zone_id
FROM legacy_toll_zone_id_map m WHERE r.toll_zone_id = m.legacy_zone_id;

ALTER TABLE pricing_rules ADD COLUMN migration_zone_id UUID;
UPDATE pricing_rules p SET migration_zone_id = m.zone_id
FROM legacy_toll_zone_id_map m WHERE p.toll_zone_id = m.legacy_zone_id;

-- Refuse to continue if a reference could not be mapped.
ALTER TABLE toll_zones ALTER COLUMN migration_zone_id SET NOT NULL;
ALTER TABLE route_segments ALTER COLUMN migration_zone_id SET NOT NULL;
ALTER TABLE pricing_rules ALTER COLUMN migration_zone_id SET NOT NULL;

ALTER TABLE route_segments DROP CONSTRAINT route_segments_toll_zone_id_fkey;
ALTER TABLE pricing_rules DROP CONSTRAINT pricing_rules_toll_zone_id_fkey;
ALTER TABLE toll_zones DROP CONSTRAINT toll_zones_pkey;

ALTER TABLE toll_zones DROP COLUMN zone_id;
ALTER TABLE toll_zones RENAME COLUMN migration_zone_id TO zone_id;
ALTER TABLE toll_zones ADD CONSTRAINT toll_zones_pkey PRIMARY KEY (zone_id);

ALTER TABLE route_segments DROP COLUMN toll_zone_id;
ALTER TABLE route_segments RENAME COLUMN migration_zone_id TO toll_zone_id;
ALTER TABLE route_segments ADD CONSTRAINT route_segments_toll_zone_id_fkey
    FOREIGN KEY (toll_zone_id) REFERENCES toll_zones(zone_id);

ALTER TABLE pricing_rules DROP COLUMN toll_zone_id;
ALTER TABLE pricing_rules RENAME COLUMN migration_zone_id TO toll_zone_id;
ALTER TABLE pricing_rules ADD CONSTRAINT pricing_rules_toll_zone_id_fkey
    FOREIGN KEY (toll_zone_id) REFERENCES toll_zones(zone_id);

ALTER TABLE toll_zones ENABLE TRIGGER update_toll_zones_updated_at;
ALTER TABLE route_segments ENABLE TRIGGER update_route_segments_updated_at;
ALTER TABLE pricing_rules ENABLE TRIGGER update_pricing_rules_updated_at;
