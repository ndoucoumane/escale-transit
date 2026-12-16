-- =====================================================================================
-- ESCALE - V16 : renvois de la facture BAD / BSC (dossier incomplet à compléter)
-- =====================================================================================

-- Le traitement passe « Renvoyé » tant qu'un renvoi attend d'être complété et resoumis.
ALTER TABLE dossier_fee DROP CONSTRAINT ck_dossier_fee_bad_bsc;
ALTER TABLE dossier_fee ADD CONSTRAINT ck_dossier_fee_bad_bsc CHECK (
    (bad_amount IS NULL AND bsc_amount IS NULL AND besc_status IS NULL)
    OR (fee_type = 'BAD_INVOICE' AND bad_amount > 0 AND (bsc_amount IS NULL OR bsc_amount > 0)
        AND besc_status IN ('IN_PROGRESS', 'RETURNED', 'VALIDATED')
        AND amount = bad_amount + COALESCE(bsc_amount, 0)));

-- Historique : chaque renvoi garde son émetteur, son motif et sa date de resoumission.
CREATE TABLE bad_return (
    id              UUID          PRIMARY KEY,
    fee_id          UUID          NOT NULL,
    returned_on     DATE          NOT NULL,
    returned_by     VARCHAR(20)   NOT NULL,
    reason          VARCHAR(1000) NOT NULL,
    resubmitted_on  DATE,
    created_at      TIMESTAMPTZ   NOT NULL,
    updated_at      TIMESTAMPTZ   NOT NULL,
    created_by      UUID,
    updated_by      UUID,
    version         BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_bad_return_returned_by CHECK (returned_by IN ('CUSTOMS', 'COSEC', 'SHIPPING_LINE')),
    CONSTRAINT ck_bad_return_reason CHECK (btrim(reason) <> ''),
    CONSTRAINT ck_bad_return_dates CHECK (resubmitted_on IS NULL OR resubmitted_on >= returned_on),
    CONSTRAINT fk_bad_return_fee FOREIGN KEY (fee_id) REFERENCES dossier_fee (id) ON DELETE CASCADE,
    CONSTRAINT fk_bad_return_created_by FOREIGN KEY (created_by) REFERENCES app_user (id),
    CONSTRAINT fk_bad_return_updated_by FOREIGN KEY (updated_by) REFERENCES app_user (id)
);
CREATE INDEX ix_bad_return_fee ON bad_return (fee_id);
-- Un seul renvoi en attente par facture.
CREATE UNIQUE INDEX uk_bad_return_open ON bad_return (fee_id) WHERE resubmitted_on IS NULL;
