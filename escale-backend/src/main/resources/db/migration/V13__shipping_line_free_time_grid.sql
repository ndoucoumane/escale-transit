-- =====================================================================================
-- ESCALE - V13 : grille de franchise par compagnie maritime
-- =====================================================================================

-- Conditions habituelles de chaque armateur : elles préremplissent la franchise d'un conteneur,
-- qui reste modifiable conteneur par conteneur (contrat particulier, dérogation).
CREATE TABLE shipping_line_free_time (
    id                   UUID          PRIMARY KEY,
    shipping_line        VARCHAR(100)  NOT NULL,
    demurrage_free_days  INTEGER       NOT NULL,
    demurrage_daily_rate NUMERIC(15,2),
    detention_free_days  INTEGER       NOT NULL,
    detention_daily_rate NUMERIC(15,2),
    notes                VARCHAR(500),
    created_at           TIMESTAMPTZ   NOT NULL,
    updated_at           TIMESTAMPTZ   NOT NULL,
    created_by           UUID,
    updated_by           UUID,
    version              BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_shipping_line_free_time_name CHECK (btrim(shipping_line) <> ''),
    CONSTRAINT ck_shipping_line_free_time_demurrage_days CHECK (demurrage_free_days BETWEEN 0 AND 365),
    CONSTRAINT ck_shipping_line_free_time_detention_days CHECK (detention_free_days BETWEEN 0 AND 365),
    CONSTRAINT ck_shipping_line_free_time_demurrage_rate CHECK (demurrage_daily_rate >= 0),
    CONSTRAINT ck_shipping_line_free_time_detention_rate CHECK (detention_daily_rate >= 0),
    CONSTRAINT fk_shipping_line_free_time_created_by FOREIGN KEY (created_by) REFERENCES app_user (id),
    CONSTRAINT fk_shipping_line_free_time_updated_by FOREIGN KEY (updated_by) REFERENCES app_user (id)
);
-- Une seule ligne par armateur, casse ignorée (« MSC » et « msc » désignent la même compagnie).
CREATE UNIQUE INDEX uk_shipping_line_free_time_name ON shipping_line_free_time (lower(shipping_line));

INSERT INTO permission (id, code, module, description) VALUES
    (gen_random_uuid(), 'TRANSIT_FREE_TIME_MANAGE', 'TRANSIT', 'Gérer la grille de franchise des compagnies maritimes');

INSERT INTO role_permission (role_id, permission_id, granted_at)
SELECT r.id, p.id, now() FROM role r JOIN permission p ON p.code = 'TRANSIT_FREE_TIME_MANAGE'
WHERE r.code IN ('ADMIN', 'TRANSIT_MANAGER');
