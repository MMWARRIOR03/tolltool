-- V11 and V12 installed these accounts with a publicly documented password.
-- Only block active accounts whose password hash is still the original value;
-- accounts already changed by an operator or already disabled are untouched.
UPDATE users
SET status = 'BLOCKED'
WHERE user_id IN ('ADMIN_001', 'ADMIN_002')
  AND status = 'ACTIVE'
  AND password_hash = '$2b$12$QQhTv88o/YE8TX0JztVU0ucOpKZTDq/Zb/zVgeS6x.cf.SDAXRP2G';
