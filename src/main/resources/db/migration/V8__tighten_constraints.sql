-- Emails are now stored trimmed and lowercased (prod had none that weren't)
UPDATE farmer   SET email = lower(trim(email)) WHERE email <> lower(trim(email));
UPDATE otp_code SET email = lower(trim(email)) WHERE email <> lower(trim(email));

-- Confirmation links are looked up by token, which must exist and be unique
ALTER TABLE verification_tokens ALTER COLUMN token SET NOT NULL;
CREATE UNIQUE INDEX uq_verification_tokens_token ON verification_tokens (token);

-- Every farm belongs to a farmer
ALTER TABLE farm ALTER COLUMN farmer_id SET NOT NULL;

-- Login codes are looked up by email on every request and verify
CREATE INDEX idx_otp_code_email ON otp_code (email);
