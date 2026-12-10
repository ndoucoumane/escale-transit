-- Précision du type de connaissement lorsque bl_type = 'OTHER' (libellé libre, ex. « Sea Waybill »).
-- La précision n'est autorisée que pour OTHER. Son caractère obligatoire pour OTHER est appliqué par le
-- service à chaque création ou modification : les BL OTHER existants, sans précision, restent valides.
ALTER TABLE bill_of_lading ADD COLUMN bl_type_other VARCHAR(100);

ALTER TABLE bill_of_lading ADD CONSTRAINT ck_bill_of_lading_type_other
    CHECK (bl_type_other IS NULL OR (bl_type = 'OTHER' AND btrim(bl_type_other) <> ''));
