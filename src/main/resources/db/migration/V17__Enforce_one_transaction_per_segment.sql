-- Intentionally fail if duplicate segments already exist. Financial records
-- require operator reconciliation; this migration must not delete or merge them.
ALTER TABLE toll_transactions
    ADD CONSTRAINT uk_toll_transactions_route_segment UNIQUE (route_segment_id);
