-- Current pricing entities use condition_expression, while recovered legacy
-- tables retain condition_json for audit. New rules need a harmless default.
ALTER TABLE pricing_rules ALTER COLUMN condition_json SET DEFAULT '{}'::jsonb;
