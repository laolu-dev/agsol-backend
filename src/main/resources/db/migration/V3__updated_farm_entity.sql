ALTER TABLE farm
    ADD created_at TIMESTAMP WITHOUT TIME ZONE;

ALTER TABLE farm
    ADD updated_at TIMESTAMP WITHOUT TIME ZONE;

ALTER TABLE farm
    ALTER COLUMN created_at SET NOT NULL;

ALTER TABLE farm_boundary_file
    DROP COLUMN created_at;

ALTER TABLE farm_boundary_file
    ALTER COLUMN file_path TYPE VARCHAR(500) USING (file_path::VARCHAR(500));