-- =====================================================================================
-- ESCALE - V10 : conditions de fret du connaissement
-- =====================================================================================

-- Facultatives : les BL existants restent sans conditions de fret.
ALTER TABLE bill_of_lading ADD COLUMN freight_terms VARCHAR(20);
-- Lieu de paiement du fret, autorisé uniquement pour PAYABLE_ELSEWHERE. Son caractère obligatoire dans ce cas
-- est appliqué par le service.
ALTER TABLE bill_of_lading ADD COLUMN freight_payable_at VARCHAR(100);

ALTER TABLE bill_of_lading ADD CONSTRAINT ck_bill_of_lading_freight_terms
    CHECK (freight_terms IN ('PREPAID', 'COLLECT', 'PAYABLE_ELSEWHERE'));
ALTER TABLE bill_of_lading ADD CONSTRAINT ck_bill_of_lading_freight_payable_at
    CHECK (freight_payable_at IS NULL OR (freight_terms = 'PAYABLE_ELSEWHERE' AND btrim(freight_payable_at) <> ''));
