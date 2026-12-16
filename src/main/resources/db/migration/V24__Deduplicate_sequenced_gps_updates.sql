ALTER TABLE location_data
    ADD COLUMN replay_device_id VARCHAR(50),
    ADD COLUMN sequence_epoch UUID,
    ADD COLUMN sequence_number BIGINT,
    ADD COLUMN replay_fingerprint VARCHAR(64),
    ADD COLUMN replay_toll_zone VARCHAR(255),
    ADD CONSTRAINT ck_location_replay_identity CHECK (
        (replay_device_id IS NULL AND sequence_epoch IS NULL AND sequence_number IS NULL AND replay_fingerprint IS NULL)
        OR (replay_device_id IS NOT NULL AND sequence_epoch IS NOT NULL AND sequence_number IS NOT NULL
            AND sequence_number >= 0 AND replay_fingerprint IS NOT NULL)
    ),
    ADD CONSTRAINT uk_location_replay_identity UNIQUE (vehicle_id, replay_device_id, sequence_epoch, sequence_number);
