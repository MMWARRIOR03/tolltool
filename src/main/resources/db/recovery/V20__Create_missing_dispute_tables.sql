-- Experimental continuation of the recovery path. Historical V1–V19 never
-- created these tables even though they are mapped by the application.
CREATE TABLE disputes (
    dispute_id VARCHAR(255) PRIMARY KEY,
    user_id VARCHAR(255) NOT NULL,
    transaction_id VARCHAR(255) NOT NULL,
    dispute_type VARCHAR(255) NOT NULL,
    description VARCHAR(1000) NOT NULL,
    disputed_amount NUMERIC(10, 2),
    status VARCHAR(255) NOT NULL,
    submitted_at TIMESTAMP NOT NULL,
    resolved_at TIMESTAMP,
    resolution_notes VARCHAR(2000),
    assigned_to VARCHAR(255),
    priority INTEGER
);
CREATE TABLE dispute_comments (
    comment_id VARCHAR(255) PRIMARY KEY,
    dispute_id VARCHAR(255) NOT NULL REFERENCES disputes(dispute_id),
    comment_text VARCHAR(2000) NOT NULL,
    author_id VARCHAR(255) NOT NULL,
    author_type VARCHAR(255) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    is_internal BOOLEAN
);
CREATE TABLE dispute_evidence (
    evidence_id VARCHAR(255) PRIMARY KEY,
    dispute_id VARCHAR(255) NOT NULL REFERENCES disputes(dispute_id),
    evidence_type VARCHAR(255) NOT NULL,
    file_path VARCHAR(255),
    file_name VARCHAR(255),
    file_size BIGINT,
    mime_type VARCHAR(255),
    description VARCHAR(500),
    gps_data TEXT,
    uploaded_at TIMESTAMP NOT NULL,
    uploaded_by VARCHAR(255)
);
