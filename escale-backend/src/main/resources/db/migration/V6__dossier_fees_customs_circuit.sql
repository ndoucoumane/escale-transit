-- =====================================================================================
-- ESCALE - V6 : circuit de dédouanement des déclarations, frais des dossiers
-- =====================================================================================

-- ---------------------------------------------------------------- circuit douane
-- Circuit attribué par la douane une fois la déclaration déposée : jamais sur un brouillon.
ALTER TABLE customs_declaration ADD COLUMN customs_circuit VARCHAR(10);

ALTER TABLE customs_declaration ADD CONSTRAINT ck_customs_declaration_circuit
    CHECK (customs_circuit IS NULL OR (customs_circuit IN ('GREEN', 'YELLOW', 'RED') AND customs_status <> 'DRAFT'));

-- ---------------------------------------------------------------- frais
CREATE TABLE dossier_fee (
    id             UUID          PRIMARY KEY,
    dossier_id     UUID          NOT NULL,
    fee_type       VARCHAR(20)   NOT NULL,
    fee_type_other VARCHAR(100),
    amount         NUMERIC(15,2) NOT NULL,
    currency       VARCHAR(3)    NOT NULL DEFAULT 'XOF',
    reference      VARCHAR(100),
    payee          VARCHAR(150),
    fee_date       DATE,
    payment_status VARCHAR(10)   NOT NULL DEFAULT 'TO_PAY',
    paid_date      DATE,
    notes          VARCHAR(2000),
    created_at     TIMESTAMPTZ   NOT NULL,
    updated_at     TIMESTAMPTZ   NOT NULL,
    created_by     UUID,
    updated_by     UUID,
    version        BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_dossier_fee_type CHECK (fee_type IN
        ('BAD_INVOICE', 'PORT_TAX', 'HANDLING', 'BSC', 'ESCORT', 'BRIGADE', 'OTHER')),
    CONSTRAINT ck_dossier_fee_type_other CHECK (
        (fee_type = 'OTHER' AND fee_type_other IS NOT NULL AND btrim(fee_type_other) <> '')
        OR (fee_type <> 'OTHER' AND fee_type_other IS NULL)),
    CONSTRAINT ck_dossier_fee_amount CHECK (amount > 0),
    CONSTRAINT ck_dossier_fee_currency CHECK (currency ~ '^[A-Z]{3}$'),
    -- Un frais réglé porte sa date de paiement ; un frais à payer n'en a pas.
    CONSTRAINT ck_dossier_fee_payment CHECK (
        (payment_status = 'PAID' AND paid_date IS NOT NULL) OR (payment_status = 'TO_PAY' AND paid_date IS NULL)),
    CONSTRAINT ck_dossier_fee_dates CHECK (fee_date IS NULL OR paid_date IS NULL OR fee_date <= paid_date),
    CONSTRAINT fk_dossier_fee_dossier FOREIGN KEY (dossier_id) REFERENCES transit_dossier (id),
    CONSTRAINT fk_dossier_fee_created_by FOREIGN KEY (created_by) REFERENCES app_user (id),
    CONSTRAINT fk_dossier_fee_updated_by FOREIGN KEY (updated_by) REFERENCES app_user (id)
);
CREATE INDEX ix_dossier_fee_dossier ON dossier_fee (dossier_id);

-- ---------------------------------------------------------------- permissions
-- La consultation des frais relève de TRANSIT_DOSSIER_READ ; leur saisie et leur règlement de TRANSIT_FEE_MANAGE.
INSERT INTO permission (id, code, module, description) VALUES
    (gen_random_uuid(), 'TRANSIT_FEE_MANAGE', 'TRANSIT', 'Saisir, modifier et régler les frais des dossiers');

-- Répartition initiale (hypothèse à valider) : l'agent règle les frais sur le terrain, le comptable les suit.
INSERT INTO role_permission (role_id, permission_id, granted_at)
SELECT r.id, p.id, now() FROM role r JOIN permission p ON p.code = 'TRANSIT_FEE_MANAGE'
WHERE r.code IN ('ADMIN', 'TRANSIT_MANAGER', 'TRANSIT_AGENT', 'ACCOUNTANT');
