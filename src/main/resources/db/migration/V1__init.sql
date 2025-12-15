CREATE TABLE farm
(
    id       UUID         NOT NULL,
    name     VARCHAR(100) NOT NULL,
    location VARCHAR(100) NOT NULL,
    user_id  UUID,
    CONSTRAINT pk_farm PRIMARY KEY (id)
);

CREATE TABLE farmer
(
    id                UUID                        NOT NULL,
    first_name        VARCHAR(100)                NOT NULL,
    surname           VARCHAR(100)                NOT NULL,
    email             VARCHAR(255)                NOT NULL,
    email_verified    BOOLEAN                     NOT NULL,
    account_enabled   BOOLEAN                     NOT NULL,
    created_at        TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    last_login_at     TIMESTAMP WITHOUT TIME ZONE,
    email_verified_at TIMESTAMP WITHOUT TIME ZONE,
    CONSTRAINT pk_farmer PRIMARY KEY (id)
);

CREATE TABLE geo_files
(
    id                 UUID                        NOT NULL,
    name               VARCHAR(255)                NOT NULL,
    file_type          VARCHAR(255)                NOT NULL,
    storage_path       VARCHAR(255)                NOT NULL,
    original_file_name VARCHAR(255),
    created_at         TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    farm_id            UUID                        NOT NULL,
    CONSTRAINT pk_geo_files PRIMARY KEY (id)
);

CREATE TABLE otp_code
(
    id          UUID                        NOT NULL,
    email       VARCHAR(255)                NOT NULL,
    otp_code    VARCHAR(4)                  NOT NULL,
    created_at  TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    expires_at  TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    verified    BOOLEAN                     NOT NULL,
    verified_at TIMESTAMP WITHOUT TIME ZONE,
    CONSTRAINT pk_otp_code PRIMARY KEY (id)
);

CREATE TABLE verification_tokens
(
    id           UUID                        NOT NULL,
    token        VARCHAR(36),
    farmer_id    UUID                        NOT NULL,
    expiry_date  TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    created_at   TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    confirmed_at TIMESTAMP WITHOUT TIME ZONE,
    used         BOOLEAN                     NOT NULL,
    CONSTRAINT pk_verification_tokens PRIMARY KEY (id)
);

ALTER TABLE farmer
    ADD CONSTRAINT uc_farmer_email UNIQUE (email);

ALTER TABLE farm
    ADD CONSTRAINT FK_FARM_ON_USER FOREIGN KEY (user_id) REFERENCES farmer (id);

ALTER TABLE geo_files
    ADD CONSTRAINT FK_GEO_FILES_ON_FARM FOREIGN KEY (farm_id) REFERENCES farm (id);

ALTER TABLE verification_tokens
    ADD CONSTRAINT FK_VERIFICATION_TOKENS_ON_FARMER FOREIGN KEY (farmer_id) REFERENCES farmer (id);