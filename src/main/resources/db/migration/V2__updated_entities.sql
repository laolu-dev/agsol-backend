/* =========================
   FARMER TABLE
   ========================= */

/* Rename surname → last_name */
ALTER TABLE farmer
    RENAME COLUMN surname TO last_name;

/* Add new columns */
ALTER TABLE farmer
    ADD COLUMN role VARCHAR(255) NOT NULL DEFAULT 'FARMER',
    ADD COLUMN status VARCHAR(255) NOT NULL DEFAULT 'PENDING_VERIFICATION',
    ADD COLUMN image_url VARCHAR(255),
    ADD COLUMN deleted BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN deleted_at TIMESTAMP WITHOUT TIME ZONE,
    ADD COLUMN deleted_by UUID;


/* =========================
   FARM TABLE
   ========================= */

/* Rename columns */
ALTER TABLE farm
    RENAME COLUMN name TO farm_name;

ALTER TABLE farm
    RENAME COLUMN location TO farm_location;

ALTER TABLE farm
    RENAME COLUMN user_id TO farmer_id;

/* Add status column */
ALTER TABLE farm
    ADD COLUMN status VARCHAR(255) NOT NULL DEFAULT 'ACTIVE';

/* Fix FK name (optional but recommended) */
ALTER TABLE farm
    DROP CONSTRAINT IF EXISTS fk_farm_on_user;

ALTER TABLE farm
    ADD CONSTRAINT fk_farm_on_farmer
        FOREIGN KEY (farmer_id) REFERENCES farmer (id);


/* =========================
   GEO_FILES → FARM_BOUNDARY_FILE
   ========================= */

/* Rename table */
ALTER TABLE geo_files
    RENAME TO farm_boundary_file;

/* Rename columns */
ALTER TABLE farm_boundary_file
    RENAME COLUMN name TO file_name;

ALTER TABLE farm_boundary_file
    RENAME COLUMN storage_path TO file_path;

/* Add new columns */
ALTER TABLE farm_boundary_file
    ADD COLUMN file_size BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN content_type VARCHAR(255),
    ADD COLUMN uploaded_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT now();


/* =========================
   VERIFICATION TOKENS
   ========================= */

/* Rename columns */
ALTER TABLE verification_tokens
    RENAME COLUMN expiry_date TO expired_at;

ALTER TABLE verification_tokens
    RENAME COLUMN confirmed_at TO used_at;
