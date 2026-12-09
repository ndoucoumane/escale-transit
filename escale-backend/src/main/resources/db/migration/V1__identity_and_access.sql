-- =====================================================================================
-- ESCALE - V1 : identité et contrôle d'accès
-- Utilisateurs, rôles, permissions, sessions d'authentification et jetons de rafraîchissement.
-- Les permissions sont définies par le code (com.escale.permission.Permissions) : toute
-- nouvelle permission est ajoutée par migration, jamais par l'API.
-- =====================================================================================

-- ---------------------------------------------------------------- permissions
CREATE TABLE permission (
    id          UUID         PRIMARY KEY,
    code        VARCHAR(100) NOT NULL,
    module      VARCHAR(50)  NOT NULL,
    description VARCHAR(255) NOT NULL,
    CONSTRAINT uk_permission_code UNIQUE (code),
    CONSTRAINT ck_permission_code_format CHECK (code ~ '^[A-Z][A-Z0-9_]*$')
);

-- ---------------------------------------------------------------- rôles
CREATE TABLE role (
    id          UUID         PRIMARY KEY,
    code        VARCHAR(50)  NOT NULL,
    name        VARCHAR(100) NOT NULL,
    description VARCHAR(255),
    system_role BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ  NOT NULL,
    updated_at  TIMESTAMPTZ  NOT NULL,
    created_by  UUID,
    updated_by  UUID,
    version     BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT uk_role_code UNIQUE (code),
    CONSTRAINT ck_role_code_format CHECK (code ~ '^[A-Z][A-Z0-9_]*$')
);

CREATE TABLE role_permission (
    role_id       UUID        NOT NULL,
    permission_id UUID        NOT NULL,
    granted_at    TIMESTAMPTZ NOT NULL,
    granted_by    UUID,
    CONSTRAINT pk_role_permission PRIMARY KEY (role_id, permission_id),
    CONSTRAINT fk_role_permission_role FOREIGN KEY (role_id) REFERENCES role (id) ON DELETE CASCADE,
    CONSTRAINT fk_role_permission_permission FOREIGN KEY (permission_id) REFERENCES permission (id)
);
CREATE INDEX ix_role_permission_permission ON role_permission (permission_id);

-- ---------------------------------------------------------------- utilisateurs
CREATE TABLE app_user (
    id                    UUID         PRIMARY KEY,
    email                 VARCHAR(254) NOT NULL,
    first_name            VARCHAR(100) NOT NULL,
    last_name             VARCHAR(100) NOT NULL,
    phone                 VARCHAR(30),
    password_hash         VARCHAR(255) NOT NULL,
    enabled               BOOLEAN      NOT NULL DEFAULT TRUE,
    failed_login_attempts INTEGER      NOT NULL DEFAULT 0,
    locked_until          TIMESTAMPTZ,
    last_login_at         TIMESTAMPTZ,
    password_changed_at   TIMESTAMPTZ  NOT NULL,
    created_at            TIMESTAMPTZ  NOT NULL,
    updated_at            TIMESTAMPTZ  NOT NULL,
    created_by            UUID,
    updated_by            UUID,
    version               BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT uk_app_user_email UNIQUE (email),
    -- L'email est normalisé en minuscules par l'application ; la base le garantit.
    CONSTRAINT ck_app_user_email_lowercase CHECK (email = lower(email)),
    CONSTRAINT ck_app_user_failed_attempts CHECK (failed_login_attempts >= 0),
    CONSTRAINT fk_app_user_created_by FOREIGN KEY (created_by) REFERENCES app_user (id),
    CONSTRAINT fk_app_user_updated_by FOREIGN KEY (updated_by) REFERENCES app_user (id)
);
CREATE INDEX ix_app_user_last_name ON app_user (lower(last_name));

CREATE TABLE user_role (
    user_id     UUID        NOT NULL,
    role_id     UUID        NOT NULL,
    assigned_at TIMESTAMPTZ NOT NULL,
    assigned_by UUID,
    CONSTRAINT pk_user_role PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_user_role_user FOREIGN KEY (user_id) REFERENCES app_user (id),
    CONSTRAINT fk_user_role_role FOREIGN KEY (role_id) REFERENCES role (id),
    CONSTRAINT fk_user_role_assigned_by FOREIGN KEY (assigned_by) REFERENCES app_user (id)
);
CREATE INDEX ix_user_role_role ON user_role (role_id);

ALTER TABLE role ADD CONSTRAINT fk_role_created_by FOREIGN KEY (created_by) REFERENCES app_user (id);
ALTER TABLE role ADD CONSTRAINT fk_role_updated_by FOREIGN KEY (updated_by) REFERENCES app_user (id);
ALTER TABLE role_permission ADD CONSTRAINT fk_role_permission_granted_by FOREIGN KEY (granted_by) REFERENCES app_user (id);

-- ---------------------------------------------------------------- sessions et jetons
-- Une session correspond à une connexion (un navigateur). Sa révocation invalide immédiatement
-- les jetons d'accès qui la référencent (claim « sid »).
CREATE TABLE auth_session (
    id             UUID         PRIMARY KEY,
    user_id        UUID         NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL,
    last_used_at   TIMESTAMPTZ  NOT NULL,
    expires_at     TIMESTAMPTZ  NOT NULL,
    revoked_at     TIMESTAMPTZ,
    revoked_reason VARCHAR(30),
    ip_address     VARCHAR(45),
    user_agent     VARCHAR(255),
    CONSTRAINT fk_auth_session_user FOREIGN KEY (user_id) REFERENCES app_user (id),
    CONSTRAINT ck_auth_session_revocation CHECK ((revoked_at IS NULL) = (revoked_reason IS NULL)),
    CONSTRAINT ck_auth_session_revoked_reason CHECK (revoked_reason IN
        ('LOGOUT', 'REFRESH_TOKEN_REUSE', 'USER_DISABLED', 'PASSWORD_CHANGED', 'PASSWORD_RESET'))
);
CREATE INDEX ix_auth_session_user_active ON auth_session (user_id) WHERE revoked_at IS NULL;

-- Jeton de rafraîchissement opaque : seule son empreinte SHA-256 (hex) est stockée.
-- Un jeton est à usage unique (rotation) ; consumed_at non nul = déjà utilisé.
CREATE TABLE refresh_token (
    id          UUID        PRIMARY KEY,
    session_id  UUID        NOT NULL,
    token_hash  VARCHAR(64) NOT NULL,
    issued_at   TIMESTAMPTZ NOT NULL,
    expires_at  TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ,
    CONSTRAINT uk_refresh_token_hash UNIQUE (token_hash),
    CONSTRAINT fk_refresh_token_session FOREIGN KEY (session_id) REFERENCES auth_session (id) ON DELETE CASCADE,
    CONSTRAINT ck_refresh_token_hash_format CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_refresh_token_expiry CHECK (expires_at > issued_at)
);
CREATE INDEX ix_refresh_token_session ON refresh_token (session_id);
CREATE INDEX ix_refresh_token_expires_at ON refresh_token (expires_at);

-- ---------------------------------------------------------------- données de référence
INSERT INTO permission (id, code, module, description) VALUES
    (gen_random_uuid(), 'USER_READ',           'IDENTITY', 'Consulter les utilisateurs'),
    (gen_random_uuid(), 'USER_CREATE',         'IDENTITY', 'Créer des utilisateurs'),
    (gen_random_uuid(), 'USER_UPDATE',         'IDENTITY', 'Modifier les informations des utilisateurs'),
    (gen_random_uuid(), 'USER_ACTIVATION',     'IDENTITY', 'Activer ou désactiver des utilisateurs'),
    (gen_random_uuid(), 'USER_RESET_PASSWORD', 'IDENTITY', 'Réinitialiser le mot de passe d''un utilisateur'),
    (gen_random_uuid(), 'USER_ASSIGN_ROLES',   'IDENTITY', 'Attribuer des rôles aux utilisateurs'),
    (gen_random_uuid(), 'ROLE_READ',           'IDENTITY', 'Consulter les rôles et permissions'),
    (gen_random_uuid(), 'ROLE_MANAGE',         'IDENTITY', 'Créer et modifier les rôles et leurs permissions');

-- Rôles métier initiaux (hypothèse à valider). Les permissions des modules métier
-- leur seront attribuées par les migrations des lots correspondants.
INSERT INTO role (id, code, name, description, system_role, created_at, updated_at) VALUES
    (gen_random_uuid(), 'ADMIN',            'Administrateur',      'Administration complète de la plateforme', TRUE, now(), now()),
    (gen_random_uuid(), 'TRANSIT_MANAGER',  'Responsable transit', 'Supervise les dossiers et affecte les agents', TRUE, now(), now()),
    (gen_random_uuid(), 'TRANSIT_AGENT',    'Agent de transit',    'Traite les dossiers qui lui sont affectés', TRUE, now(), now()),
    (gen_random_uuid(), 'WAREHOUSE_KEEPER', 'Magasinier',          'Gère les stocks et les mouvements', TRUE, now(), now()),
    (gen_random_uuid(), 'ACCOUNTANT',       'Comptable',           'Suit les frais et dépenses', TRUE, now(), now());

-- ADMIN détient toujours toutes les permissions (verrouillé par l'application).
INSERT INTO role_permission (role_id, permission_id, granted_at)
SELECT r.id, p.id, now() FROM role r CROSS JOIN permission p WHERE r.code = 'ADMIN';

INSERT INTO role_permission (role_id, permission_id, granted_at)
SELECT r.id, p.id, now() FROM role r JOIN permission p ON p.code IN ('USER_READ', 'ROLE_READ')
WHERE r.code = 'TRANSIT_MANAGER';
