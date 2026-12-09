-- =====================================================================================
-- ESCALE - V2 : référentiel clients et contacts
-- =====================================================================================

-- Recherche par fragment (raison sociale, code...) indexée. pg_trgm est une extension
-- « trusted » depuis PostgreSQL 13 : le propriétaire de la base peut la créer.
CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- Numérotation des codes clients (CLI-00001). Une séquence garantit l'unicité sous concurrence
-- sans verrou ; les trous éventuels (transaction annulée) sont sans conséquence métier.
CREATE SEQUENCE client_code_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE client (
    id           UUID         PRIMARY KEY,
    code         VARCHAR(20)  NOT NULL,
    company_name VARCHAR(200) NOT NULL,
    client_type  VARCHAR(30)  NOT NULL,
    ninea        VARCHAR(20),
    nif          VARCHAR(20),
    email        VARCHAR(254),
    phone        VARCHAR(30),
    address      VARCHAR(255),
    city         VARCHAR(100),
    country_code VARCHAR(2)   NOT NULL,
    status       VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    notes        VARCHAR(2000),
    created_at   TIMESTAMPTZ  NOT NULL,
    updated_at   TIMESTAMPTZ  NOT NULL,
    created_by   UUID,
    updated_by   UUID,
    version      BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT uk_client_code UNIQUE (code),
    CONSTRAINT ck_client_code_format CHECK (code ~ '^CLI-[0-9]{5,}$'),
    CONSTRAINT ck_client_type CHECK (client_type IN ('COMPANY', 'INDIVIDUAL', 'PUBLIC_INSTITUTION', 'NGO', 'OTHER')),
    CONSTRAINT ck_client_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT ck_client_country_code CHECK (country_code ~ '^[A-Z]{2}$'),
    -- Identifiants fiscaux normalisés par l'application (majuscules, sans espace).
    CONSTRAINT ck_client_ninea_format CHECK (ninea ~ '^[A-Z0-9]{5,20}$'),
    CONSTRAINT ck_client_nif_format CHECK (nif ~ '^[A-Z0-9]{5,20}$'),
    CONSTRAINT ck_client_email_lowercase CHECK (email = lower(email)),
    CONSTRAINT ck_client_company_name_not_blank CHECK (btrim(company_name) <> ''),
    CONSTRAINT fk_client_created_by FOREIGN KEY (created_by) REFERENCES app_user (id),
    CONSTRAINT fk_client_updated_by FOREIGN KEY (updated_by) REFERENCES app_user (id)
);

-- Unicité des identifiants fiscaux lorsqu'ils sont renseignés.
CREATE UNIQUE INDEX uq_client_ninea ON client (ninea) WHERE ninea IS NOT NULL;
CREATE UNIQUE INDEX uq_client_nif ON client (nif) WHERE nif IS NOT NULL;

CREATE INDEX ix_client_company_name_trgm ON client USING gin (lower(company_name) gin_trgm_ops);
CREATE INDEX ix_client_status_type ON client (status, client_type);
CREATE INDEX ix_client_country_city ON client (country_code, lower(city));

CREATE TABLE client_contact (
    id         UUID         PRIMARY KEY,
    client_id  UUID         NOT NULL,
    first_name VARCHAR(100) NOT NULL,
    last_name  VARCHAR(100) NOT NULL,
    job_title  VARCHAR(100),
    email      VARCHAR(254),
    phone      VARCHAR(30),
    is_primary BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ  NOT NULL,
    updated_at TIMESTAMPTZ  NOT NULL,
    created_by UUID,
    updated_by UUID,
    version    BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT fk_client_contact_client FOREIGN KEY (client_id) REFERENCES client (id),
    CONSTRAINT ck_client_contact_email_lowercase CHECK (email = lower(email)),
    CONSTRAINT ck_client_contact_reachable CHECK (email IS NOT NULL OR phone IS NOT NULL),
    CONSTRAINT fk_client_contact_created_by FOREIGN KEY (created_by) REFERENCES app_user (id),
    CONSTRAINT fk_client_contact_updated_by FOREIGN KEY (updated_by) REFERENCES app_user (id)
);
CREATE INDEX ix_client_contact_client ON client_contact (client_id);
-- Au plus un contact principal par client.
CREATE UNIQUE INDEX uq_client_contact_primary ON client_contact (client_id) WHERE is_primary;

-- ---------------------------------------------------------------- permissions
INSERT INTO permission (id, code, module, description) VALUES
    (gen_random_uuid(), 'CLIENT_READ',       'CLIENT', 'Consulter les clients et leurs contacts'),
    (gen_random_uuid(), 'CLIENT_CREATE',     'CLIENT', 'Créer des clients'),
    (gen_random_uuid(), 'CLIENT_UPDATE',     'CLIENT', 'Modifier les clients et gérer leurs contacts'),
    (gen_random_uuid(), 'CLIENT_ACTIVATION', 'CLIENT', 'Activer ou désactiver des clients');

-- ADMIN détient toujours toutes les permissions.
INSERT INTO role_permission (role_id, permission_id, granted_at)
SELECT r.id, p.id, now() FROM role r JOIN permission p ON p.module = 'CLIENT' WHERE r.code = 'ADMIN';

-- Répartition initiale (hypothèse à valider).
INSERT INTO role_permission (role_id, permission_id, granted_at)
SELECT r.id, p.id, now() FROM role r JOIN permission p ON p.module = 'CLIENT' WHERE r.code = 'TRANSIT_MANAGER';

INSERT INTO role_permission (role_id, permission_id, granted_at)
SELECT r.id, p.id, now() FROM role r JOIN permission p ON p.code IN ('CLIENT_READ', 'CLIENT_CREATE', 'CLIENT_UPDATE')
WHERE r.code = 'TRANSIT_AGENT';

INSERT INTO role_permission (role_id, permission_id, granted_at)
SELECT r.id, p.id, now() FROM role r JOIN permission p ON p.code = 'CLIENT_READ'
WHERE r.code IN ('ACCOUNTANT', 'WAREHOUSE_KEEPER');
