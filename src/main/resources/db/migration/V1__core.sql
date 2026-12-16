-- Usuarios e carteira -------------------------------------------------------
CREATE TABLE users (
    id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    email         varchar(254) NOT NULL,
    password_hash varchar(100) NOT NULL,
    created_at    timestamptz  NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX users_email_lower_uq ON users (lower(email));

CREATE TABLE wallets (
    user_id    uuid PRIMARY KEY REFERENCES users (id),
    balance    bigint      NOT NULL DEFAULT 0 CHECK (balance >= 0),
    updated_at timestamptz NOT NULL DEFAULT now()
);

-- Ledger imutavel (append-only). amount e assinado: credito > 0, debito < 0.
CREATE TABLE ledger_entries (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         uuid         NOT NULL REFERENCES users (id),
    kind            varchar(16)  NOT NULL CHECK (kind IN ('PURCHASE', 'DEBIT', 'REFUND', 'ADJUSTMENT')),
    amount          bigint       NOT NULL CHECK (amount <> 0),
    balance_after   bigint       NOT NULL CHECK (balance_after >= 0),
    idempotency_key varchar(120) NOT NULL,
    ref_type        varchar(32),
    ref_id          varchar(120),
    created_at      timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT ledger_idempotency_uq UNIQUE (idempotency_key),
    CONSTRAINT ledger_sign_ck CHECK (
        (kind IN ('PURCHASE', 'REFUND') AND amount > 0)
        OR (kind = 'DEBIT' AND amount < 0)
        OR kind = 'ADJUSTMENT'
    )
);
CREATE INDEX ledger_user_created_idx ON ledger_entries (user_id, created_at DESC);

CREATE FUNCTION ledger_reject_mutation() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'ledger_entries is append-only (% blocked)', TG_OP;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER ledger_no_update_delete
    BEFORE UPDATE OR DELETE ON ledger_entries
    FOR EACH ROW EXECUTE FUNCTION ledger_reject_mutation();
CREATE TRIGGER ledger_no_truncate
    BEFORE TRUNCATE ON ledger_entries
    FOR EACH STATEMENT EXECUTE FUNCTION ledger_reject_mutation();

-- Pacotes de moedas e pagamentos -------------------------------------------
CREATE TABLE coin_packages (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    code        varchar(32) NOT NULL UNIQUE,
    name        varchar(80) NOT NULL,
    coins       int         NOT NULL CHECK (coins > 0),
    price_cents int         NOT NULL CHECK (price_cents > 0),
    currency    char(3)     NOT NULL DEFAULT 'brl',
    active      boolean     NOT NULL DEFAULT true
);

-- coins/amount sao CONGELADOS aqui na criacao do checkout. O webhook nunca confia em
-- valores vindos do payload para decidir quantas moedas creditar.
CREATE TABLE payments (
    id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id           uuid        NOT NULL REFERENCES users (id),
    package_id        uuid        NOT NULL REFERENCES coin_packages (id),
    coins             int         NOT NULL CHECK (coins > 0),
    amount_cents      int         NOT NULL CHECK (amount_cents > 0),
    currency          char(3)     NOT NULL,
    status            varchar(16) NOT NULL DEFAULT 'CREATED'
                      CHECK (status IN ('CREATED', 'PAID', 'FAILED', 'MISMATCH')),
    stripe_session_id varchar(255) UNIQUE,
    created_at        timestamptz NOT NULL DEFAULT now(),
    paid_at           timestamptz
);
CREATE INDEX payments_user_idx ON payments (user_id, created_at DESC);

-- Consentimento de uso de imagem/likeness -----------------------------------
CREATE TABLE consents (
    user_id     uuid        NOT NULL REFERENCES users (id),
    version     varchar(20) NOT NULL,
    accepted_at timestamptz NOT NULL DEFAULT now(),
    ip_hash     char(64)    NOT NULL,
    PRIMARY KEY (user_id, version)
);

-- Arquivos enviados ---------------------------------------------------------
CREATE TABLE assets (
    id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id      uuid         NOT NULL REFERENCES users (id),
    kind         varchar(20)  NOT NULL CHECK (kind IN ('PHOTO', 'REFERENCE_VIDEO')),
    storage_key  varchar(300) NOT NULL UNIQUE,
    content_type varchar(60)  NOT NULL,
    size_bytes   bigint       NOT NULL CHECK (size_bytes > 0),
    sha256       char(64)     NOT NULL,
    created_at   timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX assets_user_idx ON assets (user_id, created_at DESC);

-- Precos e jobs -------------------------------------------------------------
CREATE TABLE job_prices (
    job_type                varchar(32) PRIMARY KEY
                            CHECK (job_type IN ('MOTION_TRANSFER', 'MOTION_TRANSFER_SCRIPT', 'SCENERY_ADDON')),
    coins                   int     NOT NULL CHECK (coins > 0),
    est_provider_cost_cents int     NOT NULL CHECK (est_provider_cost_cents >= 0),
    active                  boolean NOT NULL DEFAULT true
);

CREATE TABLE generation_jobs (
    id                       uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id                  uuid         NOT NULL REFERENCES users (id),
    job_type                 varchar(32)  NOT NULL CHECK (job_type IN ('MOTION_TRANSFER', 'MOTION_TRANSFER_SCRIPT')),
    status                   varchar(16)  NOT NULL DEFAULT 'PENDING'
                             CHECK (status IN ('PENDING', 'PROCESSING', 'SUCCEEDED', 'FAILED')),
    photo_asset_id           uuid         NOT NULL REFERENCES assets (id),
    reference_video_asset_id uuid         NOT NULL REFERENCES assets (id),
    scenery_prompt           varchar(500),
    script                   varchar(2000),
    coins_charged            int          NOT NULL CHECK (coins_charged > 0),
    provider                 varchar(32),
    provider_job_id          varchar(120),
    result_url               varchar(1000),
    failure_reason           varchar(300),
    created_at               timestamptz  NOT NULL DEFAULT now(),
    updated_at               timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX generation_jobs_status_idx ON generation_jobs (status, updated_at);
CREATE INDEX generation_jobs_user_idx ON generation_jobs (user_id, created_at DESC);
