-- Catalogo de templates (trends): o usuario escolhe a trend e envia so a foto. O video de referencia fica no NOSSO storage.
-- Gestao por migracao/SQL do dono do schema (nao ha painel admin; o runtime so le). rights_basis e obrigatorio: so entra
-- video de producao propria ou licenciado (direitos de imagem/musica/coreografia). Nao e exposto na API.
CREATE TABLE templates (
    id                    uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    slug                  varchar(60)  NOT NULL UNIQUE CHECK (slug ~ '^[a-z0-9-]+$'),
    title                 varchar(80)  NOT NULL,
    category              varchar(32)  NOT NULL CHECK (category ~ '^[a-z0-9-]+$'),
    badge                 varchar(16)  CHECK (badge IN ('NOVO', 'TOP', 'EM_ALTA')),
    preview_url           varchar(500) NOT NULL CHECK (preview_url LIKE 'https://%'),
    reference_storage_key varchar(300) NOT NULL,
    duration_seconds      int          NOT NULL CHECK (duration_seconds BETWEEN 1 AND 60),
    rights_basis          varchar(200) NOT NULL CHECK (length(trim(rights_basis)) >= 10),
    active                boolean      NOT NULL DEFAULT true,
    sort_order            int          NOT NULL DEFAULT 0,
    created_at            timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX templates_list_idx ON templates (active, category, sort_order);

ALTER TABLE generation_jobs
    ALTER COLUMN reference_video_asset_id DROP NOT NULL,
    ADD COLUMN template_id uuid REFERENCES templates (id),
    ADD CONSTRAINT job_reference_xor CHECK ((reference_video_asset_id IS NULL) <> (template_id IS NULL));
