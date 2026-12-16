-- =====================================================================================
-- ESCALE - V14 : lettre de transport aérien (LTA / Air Waybill)
-- =====================================================================================

-- Équivalent aérien du connaissement : MAWB émise par la compagnie aérienne, HAWB par le groupeur.
CREATE TABLE air_waybill (
    id                     UUID          PRIMARY KEY,
    dossier_id             UUID          NOT NULL,
    awb_number             VARCHAR(50)   NOT NULL,
    awb_type               VARCHAR(10)   NOT NULL,
    airline                VARCHAR(100),
    flight_number          VARCHAR(20),
    airport_of_departure   VARCHAR(100),
    airport_of_destination VARCHAR(100),
    flight_date            DATE,
    arrival_date           DATE,
    package_count          INTEGER,
    gross_weight_kg        NUMERIC(12,2),
    chargeable_weight_kg   NUMERIC(12,2),
    created_at             TIMESTAMPTZ   NOT NULL,
    updated_at             TIMESTAMPTZ   NOT NULL,
    created_by             UUID,
    updated_by             UUID,
    version                BIGINT        NOT NULL DEFAULT 0,
    -- Une même MAWB (groupage) peut concerner plusieurs dossiers, mais une seule fois chacun.
    CONSTRAINT uk_air_waybill_dossier_number UNIQUE (dossier_id, awb_number),
    CONSTRAINT ck_air_waybill_type CHECK (awb_type IN ('MASTER', 'HOUSE')),
    CONSTRAINT ck_air_waybill_number_format CHECK (awb_number ~ '^[A-Z0-9][A-Z0-9/-]*$'),
    CONSTRAINT ck_air_waybill_flight_number_format CHECK (flight_number IS NULL OR flight_number ~ '^[A-Z0-9]+$'),
    CONSTRAINT ck_air_waybill_dates CHECK (flight_date IS NULL OR arrival_date IS NULL OR flight_date <= arrival_date),
    CONSTRAINT ck_air_waybill_packages CHECK (package_count IS NULL OR package_count > 0),
    CONSTRAINT ck_air_waybill_gross_weight CHECK (gross_weight_kg IS NULL OR gross_weight_kg > 0),
    -- Poids taxable = max(poids brut, poids volumétrique) : jamais inférieur au poids brut.
    CONSTRAINT ck_air_waybill_chargeable_weight CHECK (chargeable_weight_kg IS NULL OR (chargeable_weight_kg > 0
        AND (gross_weight_kg IS NULL OR chargeable_weight_kg >= gross_weight_kg))),
    CONSTRAINT fk_air_waybill_dossier FOREIGN KEY (dossier_id) REFERENCES transit_dossier (id),
    CONSTRAINT fk_air_waybill_created_by FOREIGN KEY (created_by) REFERENCES app_user (id),
    CONSTRAINT fk_air_waybill_updated_by FOREIGN KEY (updated_by) REFERENCES app_user (id)
);
CREATE INDEX ix_air_waybill_dossier ON air_waybill (dossier_id);
CREATE INDEX ix_air_waybill_number_trgm ON air_waybill USING gin (awb_number gin_trgm_ops);

-- Pièces jointes : la LTA devient un propriétaire possible, toujours unique.
ALTER TABLE document_attachment ADD COLUMN air_waybill_id UUID;
ALTER TABLE document_attachment ADD CONSTRAINT fk_document_attachment_air_waybill FOREIGN KEY (air_waybill_id)
    REFERENCES air_waybill (id) ON DELETE CASCADE;
ALTER TABLE document_attachment DROP CONSTRAINT ck_document_attachment_single_owner;
ALTER TABLE document_attachment ADD CONSTRAINT ck_document_attachment_single_owner
    CHECK (num_nonnulls(declaration_id, bill_of_lading_id, air_waybill_id, fee_id) = 1);
CREATE INDEX ix_document_attachment_air_waybill ON document_attachment (air_waybill_id) WHERE air_waybill_id IS NOT NULL;

-- Frais : émission de la LTA facturée par la compagnie aérienne ou l'agent de fret.
ALTER TABLE dossier_fee DROP CONSTRAINT ck_dossier_fee_type;
ALTER TABLE dossier_fee ADD CONSTRAINT ck_dossier_fee_type CHECK (fee_type IN
    ('BAD_INVOICE', 'AIR_WAYBILL', 'PORT_TAX', 'HANDLING', 'BSC', 'ESCORT', 'BRIGADE', 'DEMURRAGE', 'DETENTION',
     'STORAGE', 'OTHER'));
