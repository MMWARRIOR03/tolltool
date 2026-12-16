CREATE TABLE top_up_records (
    id UUID PRIMARY KEY,
    user_id VARCHAR(50) NOT NULL REFERENCES users(user_id),
    idempotency_key VARCHAR(128) NOT NULL,
    transaction_id VARCHAR(42) NOT NULL UNIQUE,
    amount NUMERIC(10, 2) NOT NULL,
    payment_method VARCHAR(32) NOT NULL,
    successful BOOLEAN NOT NULL,
    previous_balance NUMERIC(10, 2),
    new_balance NUMERIC(10, 2),
    payment_reference VARCHAR(255),
    gateway_transaction_id VARCHAR(255),
    failure_reason VARCHAR(500),
    can_retry BOOLEAN NOT NULL,
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    CONSTRAINT uk_top_up_user_key UNIQUE (user_id, idempotency_key)
);
