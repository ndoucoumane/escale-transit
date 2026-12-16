-- =====================================================================================
-- ESCALE - V11 : suppression du statut « Brouillon » (DRAFT) des dossiers
-- =====================================================================================

-- Un dossier est désormais ouvert dès sa création : les brouillons existants passent à OPEN.
UPDATE transit_dossier SET status = 'OPEN' WHERE status = 'DRAFT';

-- Historique : l'ouverture d'un brouillon devient sans objet, la création démarre en OPEN.
DELETE FROM dossier_status_history WHERE old_status = 'DRAFT' AND new_status = 'OPEN';
UPDATE dossier_status_history SET new_status = 'OPEN' WHERE new_status = 'DRAFT';
UPDATE dossier_status_history SET old_status = 'OPEN' WHERE old_status = 'DRAFT';

ALTER TABLE transit_dossier DROP CONSTRAINT ck_transit_dossier_status;
ALTER TABLE transit_dossier ADD CONSTRAINT ck_transit_dossier_status CHECK (status IN
    ('OPEN', 'IN_PROGRESS', 'BLOCKED', 'COMPLETED', 'CLOSED', 'CANCELLED'));

ALTER TABLE dossier_status_history DROP CONSTRAINT ck_dossier_status_history_statuses;
ALTER TABLE dossier_status_history ADD CONSTRAINT ck_dossier_status_history_statuses CHECK (
    (old_status IS NULL OR old_status IN ('OPEN', 'IN_PROGRESS', 'BLOCKED', 'COMPLETED', 'CLOSED', 'CANCELLED'))
    AND new_status IN ('OPEN', 'IN_PROGRESS', 'BLOCKED', 'COMPLETED', 'CLOSED', 'CANCELLED')
    AND old_status IS DISTINCT FROM new_status);
