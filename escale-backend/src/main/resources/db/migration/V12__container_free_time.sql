-- =====================================================================================
-- ESCALE - V12 : franchise des conteneurs (surestaries, détention) et frais associés
-- =====================================================================================

-- Saisie manuelle par conteneur : jours de franchise et tarif journalier (FCFA) accordés par la compagnie
-- maritime. Le jour de débarquement (ou de sortie du port) compte comme premier jour de franchise.
ALTER TABLE dossier_container
    ADD COLUMN discharge_date          DATE,
    ADD COLUMN demurrage_free_days     INTEGER,
    ADD COLUMN demurrage_daily_rate    NUMERIC(15,2),
    ADD COLUMN port_exit_date          DATE,
    ADD COLUMN detention_free_days     INTEGER,
    ADD COLUMN detention_daily_rate    NUMERIC(15,2),
    ADD COLUMN empty_return_date       DATE,
    ADD CONSTRAINT ck_dossier_container_demurrage_free_days CHECK (demurrage_free_days BETWEEN 0 AND 365),
    ADD CONSTRAINT ck_dossier_container_detention_free_days CHECK (detention_free_days BETWEEN 0 AND 365),
    ADD CONSTRAINT ck_dossier_container_demurrage_rate CHECK (demurrage_daily_rate >= 0),
    ADD CONSTRAINT ck_dossier_container_detention_rate CHECK (detention_daily_rate >= 0),
    -- Débarquement → sortie du port → retour à vide : chaque étape suppose la précédente.
    ADD CONSTRAINT ck_dossier_container_exit_after_discharge CHECK (
        port_exit_date IS NULL OR (discharge_date IS NOT NULL AND port_exit_date >= discharge_date)),
    ADD CONSTRAINT ck_dossier_container_return_after_exit CHECK (
        empty_return_date IS NULL OR (port_exit_date IS NOT NULL AND empty_return_date >= port_exit_date));

-- Franchise en cours : seuls ces conteneurs peuvent déclencher une alerte.
CREATE INDEX ix_dossier_container_free_time_running ON dossier_container (dossier_id)
    WHERE (discharge_date IS NOT NULL AND port_exit_date IS NULL)
       OR (port_exit_date IS NOT NULL AND empty_return_date IS NULL);

ALTER TABLE dossier_fee DROP CONSTRAINT ck_dossier_fee_type;
ALTER TABLE dossier_fee ADD CONSTRAINT ck_dossier_fee_type CHECK (fee_type IN
    ('BAD_INVOICE', 'PORT_TAX', 'HANDLING', 'BSC', 'ESCORT', 'BRIGADE', 'DEMURRAGE', 'DETENTION', 'STORAGE', 'OTHER'));
