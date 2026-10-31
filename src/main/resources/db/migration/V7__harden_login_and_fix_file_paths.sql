-- Login codes: room for 6 digits, and a counter for wrong guesses
ALTER TABLE otp_code
    ALTER COLUMN otp_code TYPE VARCHAR(6);

ALTER TABLE otp_code
    ADD COLUMN attempts INTEGER NOT NULL DEFAULT 0;

-- Logout: tokens issued before this moment are rejected
ALTER TABLE farmer
    ADD COLUMN tokens_valid_after TIMESTAMP WITHOUT TIME ZONE;

-- Uploads stored the file's public URL instead of its storage key, which broke
-- download and delete. Keep only the key (the part after /object/public/<bucket>/).
-- Some URLs have a doubled slash before "storage", hence /+.
UPDATE farm_boundary_file
SET file_path = regexp_replace(file_path, '^https?://[^/]+/+storage/v1/object/public/[^/]+/', '')
WHERE file_path ~ '^https?://';
