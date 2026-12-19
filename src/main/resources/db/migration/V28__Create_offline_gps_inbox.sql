CREATE TABLE offline_gps_points (
    id UUID PRIMARY KEY,
    vehicle_id VARCHAR(50) NOT NULL REFERENCES vehicles(vehicle_id),
    device_id VARCHAR(50) NOT NULL,
    credential_version VARCHAR(36) NOT NULL,
    sequence_epoch UUID NOT NULL,
    sequence_number BIGINT NOT NULL CHECK (sequence_number >= 0),
    fingerprint VARCHAR(64) NOT NULL,
    payload TEXT NOT NULL,
    state VARCHAR(20) NOT NULL CHECK (state IN ('BUFFERED', 'PROCESSED', 'REVIEW_REQUIRED')),
    location_id UUID REFERENCES location_data(location_id),
    reason VARCHAR(500),
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    CONSTRAINT uk_offline_gps_identity UNIQUE (vehicle_id, device_id, sequence_epoch, sequence_number)
);
CREATE INDEX idx_offline_gps_drain ON offline_gps_points (vehicle_id, device_id, sequence_epoch, state, sequence_number);
