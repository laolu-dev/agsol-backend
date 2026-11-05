-- Login codes are stored as an HMAC of the code, not the code itself. The plaintext
-- column stays (nullable) until every instance runs the code that writes hashes; a
-- later migration drops it. Codes live 5 minutes, so no backfill is needed.
ALTER TABLE otp_code ADD COLUMN code_hash VARCHAR(64);
ALTER TABLE otp_code ALTER COLUMN otp_code DROP NOT NULL;

-- Optimistic locking: concurrent edits to one farm or farmer conflict instead of
-- silently overwriting each other. Code that doesn't know the column leaves it at 0.
ALTER TABLE farm   ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE farmer ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
