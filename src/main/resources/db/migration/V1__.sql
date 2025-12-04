-- Drop the existing primary key constraint
ALTER TABLE otp_code DROP CONSTRAINT otp_code_pkey;

-- Add primary key on id column
ALTER TABLE otp_code ADD PRIMARY KEY (id);