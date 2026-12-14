-- =====================================================================================
-- ESCALE - V9 : compagnie maritime (armateur) du dossier
-- =====================================================================================

-- Texte libre : l'interface propose les principaux armateurs mais accepte toute autre compagnie.
ALTER TABLE transit_dossier ADD COLUMN shipping_line VARCHAR(100);
