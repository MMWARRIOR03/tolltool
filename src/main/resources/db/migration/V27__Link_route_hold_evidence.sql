-- Historical holds have no reliable point association and remain NULL.
ALTER TABLE route_segments ADD COLUMN hold_location_id UUID REFERENCES location_data(location_id);
