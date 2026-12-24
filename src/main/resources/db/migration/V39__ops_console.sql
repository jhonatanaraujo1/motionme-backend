-- Dados do Ops (painel interno do fundador). Nenhuma destas tabelas e lida pelo produto: se uma falhar, os clientes nao dao por isso.

-- Saldo do fornecedor de video ao longo do tempo (grafico + previsao). Uma linha por mudanca, ou de hora a hora.
CREATE TABLE provider_balances (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    provider    varchar(20)    NOT NULL,
    balance     numeric(12, 4) NOT NULL,
    currency    char(3)        NOT NULL,
    checked_at  timestamptz    NOT NULL DEFAULT now()
);
CREATE INDEX provider_balances_recent_idx ON provider_balances (provider, checked_at DESC);

-- Custo REAL cobrado pelo fornecedor, por pedido. Liga-se ao video por generation_jobs.provider_job_id (sem o prefixo do adapter).
CREATE TABLE provider_costs (
    request_id   varchar(120)   NOT NULL,
    endpoint_id  varchar(160)   NOT NULL,
    provider     varchar(20)    NOT NULL,
    occurred_at  timestamptz    NOT NULL,
    quantity     numeric(14, 6) NOT NULL,
    unit         varchar(40)    NOT NULL,
    cost         numeric(12, 6) NOT NULL,
    currency     char(3)        NOT NULL,
    PRIMARY KEY (request_id, endpoint_id)
);
CREATE INDEX provider_costs_time_idx ON provider_costs (occurred_at);

-- Trafego: uma linha por pedido HTTP. Rota-modelo (nunca o URL literal), sem IP, sem utilizador e sem corpo.
CREATE TABLE request_log (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    method       varchar(10)  NOT NULL,
    route        varchar(200) NOT NULL,
    status       smallint     NOT NULL,
    duration_ms  integer      NOT NULL,
    created_at   timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX request_log_time_idx ON request_log (created_at);

-- Erros agrupados: o mesmo erro repetido 1000 vezes e UMA linha com hits = 1000.
CREATE TABLE app_errors (
    fingerprint  char(64)     PRIMARY KEY,
    source       varchar(160) NOT NULL,
    exception    varchar(160),
    message      varchar(500) NOT NULL,
    location     varchar(200),
    route        varchar(220),
    hits         bigint       NOT NULL DEFAULT 1,
    first_seen   timestamptz  NOT NULL DEFAULT now(),
    last_seen    timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX app_errors_last_seen_idx ON app_errors (last_seen DESC);

-- Quantas vezes por dia: e o que permite dizer "hoje houve N erros".
CREATE TABLE app_error_days (
    fingerprint  char(64) NOT NULL REFERENCES app_errors (fingerprint) ON DELETE CASCADE,
    day          date     NOT NULL,
    hits         bigint   NOT NULL DEFAULT 0,
    PRIMARY KEY (fingerprint, day)
);
CREATE INDEX app_error_days_day_idx ON app_error_days (day);

-- Um registo por email tentado. O destinatario fica mascarado (a***@dominio) e o corpo NUNCA e guardado (leva tokens e codigos).
CREATE TABLE email_log (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    kind        varchar(40)  NOT NULL,
    recipient   varchar(120) NOT NULL,
    status      varchar(10)  NOT NULL CHECK (status IN ('SENT', 'FAILED')),
    error       varchar(300),
    created_at  timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX email_log_time_idx ON email_log (created_at DESC);

-- Historico dos alertas (ops_alerts guarda so o ultimo envio de cada chave, para o cooldown).
CREATE TABLE ops_alert_events (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    alert_key   varchar(80)  NOT NULL,
    subject     varchar(200) NOT NULL,
    body        varchar(1000) NOT NULL,
    created_at  timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX ops_alert_events_time_idx ON ops_alert_events (created_at DESC);

-- Copias de seguranca da base de dados. O ficheiro vive no storage privado; aqui fica so o registo.
CREATE TABLE backup_dumps (
    id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    file_name     varchar(120) NOT NULL,
    storage_key   varchar(200) NOT NULL,
    status        varchar(10)  NOT NULL CHECK (status IN ('RUNNING', 'SUCCESS', 'FAILED')),
    trigger_type  varchar(10)  NOT NULL CHECK (trigger_type IN ('MANUAL', 'SCHEDULED')),
    triggered_by  varchar(160),
    size_bytes    bigint       NOT NULL DEFAULT 0,
    table_count   integer      NOT NULL DEFAULT 0,
    row_count     bigint       NOT NULL DEFAULT 0,
    sha256        char(64),
    error         varchar(500),
    started_at    timestamptz  NOT NULL DEFAULT now(),
    finished_at   timestamptz,
    deleted_at    timestamptz
);
CREATE INDEX backup_dumps_time_idx ON backup_dumps (started_at DESC);
-- So uma copia de cada vez, mesmo com varias replicas.
CREATE UNIQUE INDEX backup_dumps_one_running ON backup_dumps ((true)) WHERE status = 'RUNNING';
