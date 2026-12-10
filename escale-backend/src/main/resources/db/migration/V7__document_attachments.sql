-- =====================================================================================
-- ESCALE - V7 : pièces jointes (PDF, PNG, JPEG) des déclarations, BL et frais
-- =====================================================================================

-- Métadonnées : chaque pièce appartient à exactement un élément et disparaît avec lui.
CREATE TABLE document_attachment (
    id                UUID         PRIMARY KEY,
    declaration_id    UUID,
    bill_of_lading_id UUID,
    fee_id            UUID,
    file_name         VARCHAR(255) NOT NULL,
    content_type      VARCHAR(50)  NOT NULL,
    size_bytes        BIGINT       NOT NULL,
    sha256            VARCHAR(64)  NOT NULL,
    created_at        TIMESTAMPTZ  NOT NULL,
    updated_at        TIMESTAMPTZ  NOT NULL,
    created_by        UUID,
    updated_by        UUID,
    version           BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT ck_document_attachment_single_owner CHECK (num_nonnulls(declaration_id, bill_of_lading_id, fee_id) = 1),
    CONSTRAINT ck_document_attachment_content_type CHECK (content_type IN ('application/pdf', 'image/png', 'image/jpeg')),
    CONSTRAINT ck_document_attachment_size CHECK (size_bytes > 0 AND size_bytes <= 10485760),
    CONSTRAINT ck_document_attachment_file_name CHECK (btrim(file_name) <> ''),
    CONSTRAINT fk_document_attachment_declaration FOREIGN KEY (declaration_id)
        REFERENCES customs_declaration (id) ON DELETE CASCADE,
    CONSTRAINT fk_document_attachment_bill_of_lading FOREIGN KEY (bill_of_lading_id)
        REFERENCES bill_of_lading (id) ON DELETE CASCADE,
    CONSTRAINT fk_document_attachment_fee FOREIGN KEY (fee_id) REFERENCES dossier_fee (id) ON DELETE CASCADE,
    CONSTRAINT fk_document_attachment_created_by FOREIGN KEY (created_by) REFERENCES app_user (id),
    CONSTRAINT fk_document_attachment_updated_by FOREIGN KEY (updated_by) REFERENCES app_user (id)
);
CREATE INDEX ix_document_attachment_declaration ON document_attachment (declaration_id) WHERE declaration_id IS NOT NULL;
CREATE INDEX ix_document_attachment_bill_of_lading ON document_attachment (bill_of_lading_id) WHERE bill_of_lading_id IS NOT NULL;
CREATE INDEX ix_document_attachment_fee ON document_attachment (fee_id) WHERE fee_id IS NOT NULL;

-- Contenu séparé : les listes ne chargent jamais les fichiers.
CREATE TABLE document_attachment_content (
    attachment_id UUID  PRIMARY KEY,
    content       BYTEA NOT NULL,
    CONSTRAINT fk_document_attachment_content FOREIGN KEY (attachment_id)
        REFERENCES document_attachment (id) ON DELETE CASCADE
);
