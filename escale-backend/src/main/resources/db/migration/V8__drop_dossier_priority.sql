-- =====================================================================================
-- ESCALE - V8 : suppression de la priorité des dossiers (tous les dossiers se valent)
-- =====================================================================================

DROP INDEX IF EXISTS ix_transit_dossier_status_priority;

-- La colonne calculée dépend de « priority » : elle doit disparaître en premier.
ALTER TABLE transit_dossier DROP COLUMN priority_rank;
ALTER TABLE transit_dossier DROP CONSTRAINT ck_transit_dossier_priority;
ALTER TABLE transit_dossier DROP COLUMN priority;

CREATE INDEX ix_transit_dossier_status ON transit_dossier (status) WHERE archived_at IS NULL;
