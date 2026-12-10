-- =====================================================================================
-- ESCALE - V3 : dossiers de transit, historique des statuts, numérotation annuelle
-- =====================================================================================

-- Compteur de numérotation par année (ESC-2026-00001). L'incrément se fait par
-- INSERT ... ON CONFLICT DO UPDATE ... RETURNING dans la transaction de création :
-- atomique, sans doublon sous concurrence, et sans trou (annulé avec la transaction).
CREATE TABLE dossier_number_counter (
    year       INTEGER PRIMARY KEY,
    last_value INTEGER NOT NULL,
    CONSTRAINT ck_dossier_number_counter_year CHECK (year BETWEEN 2000 AND 9999),
    CONSTRAINT ck_dossier_number_counter_value CHECK (last_value > 0)
);

CREATE TABLE transit_dossier (
    id                      UUID          PRIMARY KEY,
    dossier_number          VARCHAR(20)   NOT NULL,
    client_id               UUID          NOT NULL,
    dossier_type            VARCHAR(20)   NOT NULL,
    transport_mode          VARCHAR(20)   NOT NULL,
    operation_type          VARCHAR(100),
    subject                 VARCHAR(200)  NOT NULL,
    goods_description       VARCHAR(2000),
    origin_country          VARCHAR(2),
    destination_country     VARCHAR(2),
    port_of_loading         VARCHAR(100),
    port_of_discharge       VARCHAR(100),
    vessel_name             VARCHAR(100),
    departure_date          DATE,
    arrival_date            DATE,
    estimated_delivery_date DATE,
    actual_delivery_date    DATE,
    status                  VARCHAR(20)   NOT NULL,
    priority                VARCHAR(10)   NOT NULL DEFAULT 'NORMAL',
    -- Rang numérique de la priorité, pour un tri métier (le tri alphabétique serait trompeur).
    priority_rank           SMALLINT      GENERATED ALWAYS AS (
                                CASE priority WHEN 'LOW' THEN 1 WHEN 'NORMAL' THEN 2
                                              WHEN 'HIGH' THEN 3 WHEN 'URGENT' THEN 4 END) STORED,
    assigned_user_id        UUID,
    closed_at               TIMESTAMPTZ,
    archived_at             TIMESTAMPTZ,
    notes                   VARCHAR(4000),
    created_at              TIMESTAMPTZ   NOT NULL,
    updated_at              TIMESTAMPTZ   NOT NULL,
    created_by              UUID,
    updated_by              UUID,
    version                 BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT uk_transit_dossier_number UNIQUE (dossier_number),
    CONSTRAINT ck_transit_dossier_number_format CHECK (dossier_number ~ '^ESC-[0-9]{4}-[0-9]{5,}$'),
    CONSTRAINT ck_transit_dossier_type CHECK (dossier_type IN ('IMPORT', 'EXPORT', 'TRANSIT', 'OTHER')),
    CONSTRAINT ck_transit_dossier_transport_mode CHECK (transport_mode IN
        ('MARITIME', 'AERIEN', 'ROUTIER', 'FERROVIAIRE', 'MULTIMODAL', 'OTHER')),
    CONSTRAINT ck_transit_dossier_status CHECK (status IN
        ('DRAFT', 'OPEN', 'IN_PROGRESS', 'BLOCKED', 'COMPLETED', 'CLOSED', 'CANCELLED')),
    CONSTRAINT ck_transit_dossier_priority CHECK (priority IN ('LOW', 'NORMAL', 'HIGH', 'URGENT')),
    CONSTRAINT ck_transit_dossier_countries CHECK (
        (origin_country IS NULL OR origin_country ~ '^[A-Z]{2}$')
        AND (destination_country IS NULL OR destination_country ~ '^[A-Z]{2}$')),
    CONSTRAINT ck_transit_dossier_subject_not_blank CHECK (btrim(subject) <> ''),
    CONSTRAINT ck_transit_dossier_departure_before_arrival CHECK (
        departure_date IS NULL OR arrival_date IS NULL OR departure_date <= arrival_date),
    -- Date de clôture renseignée si et seulement si le dossier est clôturé.
    CONSTRAINT ck_transit_dossier_closed_at CHECK ((status = 'CLOSED') = (closed_at IS NOT NULL)),
    -- Seul un dossier terminé (clôturé ou annulé) peut être archivé.
    CONSTRAINT ck_transit_dossier_archive CHECK (archived_at IS NULL OR status IN ('CLOSED', 'CANCELLED')),
    CONSTRAINT fk_transit_dossier_client FOREIGN KEY (client_id) REFERENCES client (id),
    CONSTRAINT fk_transit_dossier_assigned_user FOREIGN KEY (assigned_user_id) REFERENCES app_user (id),
    CONSTRAINT fk_transit_dossier_created_by FOREIGN KEY (created_by) REFERENCES app_user (id),
    CONSTRAINT fk_transit_dossier_updated_by FOREIGN KEY (updated_by) REFERENCES app_user (id)
);

CREATE INDEX ix_transit_dossier_number_trgm ON transit_dossier USING gin (dossier_number gin_trgm_ops);
CREATE INDEX ix_transit_dossier_client ON transit_dossier (client_id, created_at DESC);
CREATE INDEX ix_transit_dossier_status_priority ON transit_dossier (status, priority_rank DESC) WHERE archived_at IS NULL;
CREATE INDEX ix_transit_dossier_assigned_user ON transit_dossier (assigned_user_id) WHERE assigned_user_id IS NOT NULL;
CREATE INDEX ix_transit_dossier_created_at ON transit_dossier (created_at DESC);
CREATE INDEX ix_transit_dossier_arrival_date ON transit_dossier (arrival_date);
CREATE INDEX ix_transit_dossier_delivery_date ON transit_dossier (COALESCE(actual_delivery_date, estimated_delivery_date));

-- Historique des statuts : append-only, jamais modifié ni supprimé par l'application.
CREATE TABLE dossier_status_history (
    id          UUID         PRIMARY KEY,
    -- Ordre d'écriture strictement croissant : départage deux changements au même instant.
    entry_order BIGINT       GENERATED ALWAYS AS IDENTITY,
    dossier_id  UUID         NOT NULL,
    old_status VARCHAR(20),
    new_status VARCHAR(20)  NOT NULL,
    reason     VARCHAR(500),
    changed_by UUID,
    changed_at TIMESTAMPTZ  NOT NULL,
    CONSTRAINT ck_dossier_status_history_statuses CHECK (
        (old_status IS NULL OR old_status IN ('DRAFT', 'OPEN', 'IN_PROGRESS', 'BLOCKED', 'COMPLETED', 'CLOSED', 'CANCELLED'))
        AND new_status IN ('DRAFT', 'OPEN', 'IN_PROGRESS', 'BLOCKED', 'COMPLETED', 'CLOSED', 'CANCELLED')
        AND old_status IS DISTINCT FROM new_status),
    CONSTRAINT fk_dossier_status_history_dossier FOREIGN KEY (dossier_id) REFERENCES transit_dossier (id),
    CONSTRAINT fk_dossier_status_history_changed_by FOREIGN KEY (changed_by) REFERENCES app_user (id)
);
CREATE INDEX ix_dossier_status_history_dossier ON dossier_status_history (dossier_id, entry_order);

-- ---------------------------------------------------------------- permissions
INSERT INTO permission (id, code, module, description) VALUES
    (gen_random_uuid(), 'TRANSIT_DOSSIER_READ',    'TRANSIT', 'Consulter les dossiers de transit et leur historique'),
    (gen_random_uuid(), 'TRANSIT_DOSSIER_CREATE',  'TRANSIT', 'Créer des dossiers de transit'),
    (gen_random_uuid(), 'TRANSIT_DOSSIER_UPDATE',  'TRANSIT', 'Modifier les dossiers et faire avancer leur statut'),
    (gen_random_uuid(), 'TRANSIT_DOSSIER_CLOSE',   'TRANSIT', 'Clôturer, annuler ou rouvrir des dossiers'),
    (gen_random_uuid(), 'TRANSIT_DOSSIER_ARCHIVE', 'TRANSIT', 'Archiver des dossiers terminés');

INSERT INTO role_permission (role_id, permission_id, granted_at)
SELECT r.id, p.id, now() FROM role r JOIN permission p ON p.module = 'TRANSIT'
WHERE r.code IN ('ADMIN', 'TRANSIT_MANAGER');

-- Répartition initiale (hypothèse à valider).
INSERT INTO role_permission (role_id, permission_id, granted_at)
SELECT r.id, p.id, now() FROM role r
JOIN permission p ON p.code IN ('TRANSIT_DOSSIER_READ', 'TRANSIT_DOSSIER_CREATE', 'TRANSIT_DOSSIER_UPDATE')
WHERE r.code = 'TRANSIT_AGENT';

INSERT INTO role_permission (role_id, permission_id, granted_at)
SELECT r.id, p.id, now() FROM role r JOIN permission p ON p.code = 'TRANSIT_DOSSIER_READ'
WHERE r.code IN ('ACCOUNTANT', 'WAREHOUSE_KEEPER');
