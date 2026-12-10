-- =====================================================================================
-- ESCALE - V4 : déclarations douanières, connaissements (BL), conteneurs, affectations
-- =====================================================================================

-- ---------------------------------------------------------------- déclarations douanières
CREATE TABLE customs_declaration (
    id                 UUID         PRIMARY KEY,
    dossier_id         UUID         NOT NULL,
    declaration_number VARCHAR(50)  NOT NULL,
    declaration_date   DATE,
    customs_office     VARCHAR(100) NOT NULL,
    customs_regime     VARCHAR(50),
    customs_status     VARCHAR(20)  NOT NULL DEFAULT 'DRAFT',
    customs_reference  VARCHAR(100),
    notes              VARCHAR(2000),
    created_at         TIMESTAMPTZ  NOT NULL,
    updated_at         TIMESTAMPTZ  NOT NULL,
    created_by         UUID,
    updated_by         UUID,
    version            BIGINT       NOT NULL DEFAULT 0,
    -- Hypothèse : un numéro de déclaration est unique au sein d'un bureau de douane.
    CONSTRAINT uk_customs_declaration_office_number UNIQUE (customs_office, declaration_number),
    CONSTRAINT ck_customs_declaration_status CHECK (customs_status IN
        ('DRAFT', 'LODGED', 'UNDER_INSPECTION', 'RELEASED', 'REJECTED', 'CANCELLED')),
    CONSTRAINT ck_customs_declaration_number_format CHECK (declaration_number ~ '^[A-Z0-9][A-Z0-9/-]*$'),
    CONSTRAINT fk_customs_declaration_dossier FOREIGN KEY (dossier_id) REFERENCES transit_dossier (id),
    CONSTRAINT fk_customs_declaration_created_by FOREIGN KEY (created_by) REFERENCES app_user (id),
    CONSTRAINT fk_customs_declaration_updated_by FOREIGN KEY (updated_by) REFERENCES app_user (id)
);
CREATE INDEX ix_customs_declaration_dossier ON customs_declaration (dossier_id);
CREATE INDEX ix_customs_declaration_number_trgm ON customs_declaration USING gin (declaration_number gin_trgm_ops);

-- ---------------------------------------------------------------- connaissements
CREATE TABLE bill_of_lading (
    id                UUID         PRIMARY KEY,
    dossier_id        UUID         NOT NULL,
    bl_number         VARCHAR(50)  NOT NULL,
    bl_type           VARCHAR(10)  NOT NULL,
    shipping_company  VARCHAR(100),
    vessel_name       VARCHAR(100),
    port_of_loading   VARCHAR(100),
    port_of_discharge VARCHAR(100),
    shipment_date     DATE,
    arrival_date      DATE,
    created_at        TIMESTAMPTZ  NOT NULL,
    updated_at        TIMESTAMPTZ  NOT NULL,
    created_by        UUID,
    updated_by        UUID,
    version           BIGINT       NOT NULL DEFAULT 0,
    -- Un même BL (ex. master de groupage) peut concerner plusieurs dossiers, mais une seule fois chacun.
    CONSTRAINT uk_bill_of_lading_dossier_number UNIQUE (dossier_id, bl_number),
    CONSTRAINT ck_bill_of_lading_type CHECK (bl_type IN ('MASTER', 'HOUSE', 'OTHER')),
    CONSTRAINT ck_bill_of_lading_number_format CHECK (bl_number ~ '^[A-Z0-9][A-Z0-9/-]*$'),
    CONSTRAINT ck_bill_of_lading_dates CHECK (shipment_date IS NULL OR arrival_date IS NULL OR shipment_date <= arrival_date),
    CONSTRAINT fk_bill_of_lading_dossier FOREIGN KEY (dossier_id) REFERENCES transit_dossier (id),
    CONSTRAINT fk_bill_of_lading_created_by FOREIGN KEY (created_by) REFERENCES app_user (id),
    CONSTRAINT fk_bill_of_lading_updated_by FOREIGN KEY (updated_by) REFERENCES app_user (id)
);
CREATE INDEX ix_bill_of_lading_dossier ON bill_of_lading (dossier_id);
CREATE INDEX ix_bill_of_lading_number_trgm ON bill_of_lading USING gin (bl_number gin_trgm_ops);

-- ---------------------------------------------------------------- conteneurs
-- Référentiel : un conteneur physique (numéro ISO 6346) est enregistré une seule fois.
CREATE TABLE container (
    id               UUID          PRIMARY KEY,
    container_number VARCHAR(11)   NOT NULL,
    container_type   VARCHAR(20)   NOT NULL,
    size_feet        SMALLINT      NOT NULL,
    tare_weight_kg   NUMERIC(10,2),
    max_weight_kg    NUMERIC(10,2),
    created_at       TIMESTAMPTZ   NOT NULL,
    updated_at       TIMESTAMPTZ   NOT NULL,
    created_by       UUID,
    updated_by       UUID,
    version          BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT uk_container_number UNIQUE (container_number),
    CONSTRAINT ck_container_number_format CHECK (container_number ~ '^[A-Z]{3}[UJZ][0-9]{7}$'),
    CONSTRAINT ck_container_type CHECK (container_type IN ('DRY', 'REEFER', 'OPEN_TOP', 'FLAT_RACK', 'TANK', 'HIGH_CUBE', 'OTHER')),
    CONSTRAINT ck_container_size CHECK (size_feet IN (10, 20, 40, 45)),
    CONSTRAINT ck_container_weights CHECK (
        (tare_weight_kg IS NULL OR tare_weight_kg > 0)
        AND (max_weight_kg IS NULL OR max_weight_kg > 0)
        AND (tare_weight_kg IS NULL OR max_weight_kg IS NULL OR tare_weight_kg < max_weight_kg)),
    CONSTRAINT fk_container_created_by FOREIGN KEY (created_by) REFERENCES app_user (id),
    CONSTRAINT fk_container_updated_by FOREIGN KEY (updated_by) REFERENCES app_user (id)
);
CREATE INDEX ix_container_number_trgm ON container USING gin (container_number gin_trgm_ops);

-- Rattachement d'un conteneur à un dossier (une opération). Un conteneur accumule ses rattachements.
CREATE TABLE dossier_container (
    id                UUID          PRIMARY KEY,
    dossier_id        UUID          NOT NULL,
    container_id      UUID          NOT NULL,
    seal_number       VARCHAR(50),
    goods_description VARCHAR(1000),
    gross_weight_kg   NUMERIC(12,2),
    package_count     INTEGER,
    created_at        TIMESTAMPTZ   NOT NULL,
    updated_at        TIMESTAMPTZ   NOT NULL,
    created_by        UUID,
    updated_by        UUID,
    version           BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT uk_dossier_container UNIQUE (dossier_id, container_id),
    CONSTRAINT ck_dossier_container_weight CHECK (gross_weight_kg IS NULL OR gross_weight_kg > 0),
    CONSTRAINT ck_dossier_container_packages CHECK (package_count IS NULL OR package_count > 0),
    CONSTRAINT fk_dossier_container_dossier FOREIGN KEY (dossier_id) REFERENCES transit_dossier (id),
    CONSTRAINT fk_dossier_container_container FOREIGN KEY (container_id) REFERENCES container (id),
    CONSTRAINT fk_dossier_container_created_by FOREIGN KEY (created_by) REFERENCES app_user (id),
    CONSTRAINT fk_dossier_container_updated_by FOREIGN KEY (updated_by) REFERENCES app_user (id)
);
CREATE INDEX ix_dossier_container_container ON dossier_container (container_id, created_at DESC);

-- ---------------------------------------------------------------- affectations
-- Une affectation retirée est clôturée (unassigned_at), jamais supprimée : historique complet.
CREATE TABLE dossier_assignment (
    id              UUID         PRIMARY KEY,
    dossier_id      UUID         NOT NULL,
    user_id         UUID         NOT NULL,
    role_in_dossier VARCHAR(20)  NOT NULL,
    assigned_by     UUID,
    assigned_at     TIMESTAMPTZ  NOT NULL,
    unassigned_by   UUID,
    unassigned_at   TIMESTAMPTZ,
    CONSTRAINT ck_dossier_assignment_role CHECK (role_in_dossier IN ('LEAD', 'SUPPORT')),
    CONSTRAINT ck_dossier_assignment_period CHECK (unassigned_at IS NULL OR unassigned_at >= assigned_at),
    CONSTRAINT fk_dossier_assignment_dossier FOREIGN KEY (dossier_id) REFERENCES transit_dossier (id),
    CONSTRAINT fk_dossier_assignment_user FOREIGN KEY (user_id) REFERENCES app_user (id),
    CONSTRAINT fk_dossier_assignment_assigned_by FOREIGN KEY (assigned_by) REFERENCES app_user (id),
    CONSTRAINT fk_dossier_assignment_unassigned_by FOREIGN KEY (unassigned_by) REFERENCES app_user (id)
);
-- Au plus une affectation active par agent et par dossier, et un seul responsable principal actif.
CREATE UNIQUE INDEX uq_dossier_assignment_active_user ON dossier_assignment (dossier_id, user_id) WHERE unassigned_at IS NULL;
CREATE UNIQUE INDEX uq_dossier_assignment_active_lead ON dossier_assignment (dossier_id) WHERE unassigned_at IS NULL AND role_in_dossier = 'LEAD';
CREATE INDEX ix_dossier_assignment_user_active ON dossier_assignment (user_id) WHERE unassigned_at IS NULL;

-- Reprise de l'existant : l'agent principal saisi au LOT 4 devient une affectation LEAD.
INSERT INTO dossier_assignment (id, dossier_id, user_id, role_in_dossier, assigned_by, assigned_at)
SELECT gen_random_uuid(), d.id, d.assigned_user_id, 'LEAD', d.created_by, d.created_at
FROM transit_dossier d WHERE d.assigned_user_id IS NOT NULL;

-- ---------------------------------------------------------------- permissions
INSERT INTO permission (id, code, module, description) VALUES
    (gen_random_uuid(), 'TRANSIT_DOSSIER_ASSIGN', 'TRANSIT', 'Affecter ou retirer des agents sur les dossiers');

INSERT INTO role_permission (role_id, permission_id, granted_at)
SELECT r.id, p.id, now() FROM role r JOIN permission p ON p.code = 'TRANSIT_DOSSIER_ASSIGN'
WHERE r.code IN ('ADMIN', 'TRANSIT_MANAGER');
