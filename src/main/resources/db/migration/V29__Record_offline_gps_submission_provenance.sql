-- Earlier inbox submissions cannot be proven to have used device authentication.
ALTER TABLE offline_gps_points ADD COLUMN device_authenticated BOOLEAN NOT NULL DEFAULT FALSE;
