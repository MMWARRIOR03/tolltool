CREATE TABLE route_reviews (
    segment_id UUID PRIMARY KEY REFERENCES route_segments(segment_id),
    reviewer_id VARCHAR(50) NOT NULL,
    decision VARCHAR(20) NOT NULL CHECK (decision IN ('APPROVED', 'CANCELLED')),
    reason VARCHAR(1000) NOT NULL CHECK (length(trim(reason)) > 0),
    fraud_flags VARCHAR(255),
    distance_km NUMERIC(10, 3),
    reviewed_at TIMESTAMP WITHOUT TIME ZONE NOT NULL
);
