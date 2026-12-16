-- =====================================================================================
-- ESCALE - V15 : types de BL utilisés par Escale, facture BAD / BSC des dossiers d'import
-- =====================================================================================

-- ---------------------------------------------------------------- types de BL
-- Escale distingue le BL original, le Sea Waybill et la copie de BL ; master / house / autre disparaissent.
ALTER TABLE bill_of_lading DROP CONSTRAINT ck_bill_of_lading_type;
ALTER TABLE bill_of_lading DROP CONSTRAINT ck_bill_of_lading_type_other;
ALTER TABLE bill_of_lading ALTER COLUMN bl_type TYPE VARCHAR(20);
-- Un « autre » précisé comme Sea Waybill le devient ; tout le reste était un BL émis, donc original.
UPDATE bill_of_lading
SET bl_type = CASE
    WHEN bl_type = 'OTHER' AND regexp_replace(lower(bl_type_other), '[^a-z]', '', 'g') LIKE '%seaway%'
        THEN 'SEAWAY_BILL'
    ELSE 'ORIGINAL'
END;
ALTER TABLE bill_of_lading DROP COLUMN bl_type_other;
ALTER TABLE bill_of_lading ADD CONSTRAINT ck_bill_of_lading_type
    CHECK (bl_type IN ('ORIGINAL', 'SEAWAY_BILL', 'COPY'));

-- ---------------------------------------------------------------- facture BAD / BSC
-- Import : la facture BAD porte aussi le BSC (BESC), chacun avec son montant ; le total reste dans amount.
ALTER TABLE dossier_fee ADD COLUMN bad_amount NUMERIC(15,2);
ALTER TABLE dossier_fee ADD COLUMN bsc_amount NUMERIC(15,2);
-- Traitement du BESC par la douane ou le COSEC : en cours, puis validé.
ALTER TABLE dossier_fee ADD COLUMN besc_status VARCHAR(15);

ALTER TABLE dossier_fee ADD CONSTRAINT ck_dossier_fee_bad_bsc CHECK (
    (bad_amount IS NULL AND bsc_amount IS NULL AND besc_status IS NULL)
    OR (fee_type = 'BAD_INVOICE' AND bad_amount > 0 AND (bsc_amount IS NULL OR bsc_amount > 0)
        AND besc_status IN ('IN_PROGRESS', 'VALIDATED')
        AND amount = bad_amount + COALESCE(bsc_amount, 0)));
