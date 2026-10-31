-- Foreign key columns used for lookups (farms by farmer, files by farm, tokens by farmer)
-- and for the foreign key checks when a parent row is deleted.
-- The tables are small, so a plain CREATE INDEX only blocks writes briefly.
CREATE INDEX idx_farm_farmer_id                ON public.farm (farmer_id);
CREATE INDEX idx_farm_boundary_file_farm_id    ON public.farm_boundary_file (farm_id);
CREATE INDEX idx_verification_tokens_farmer_id ON public.verification_tokens (farmer_id);
