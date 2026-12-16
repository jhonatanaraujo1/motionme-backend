-- Contadores de rate limit compartilhados entre replicas (janela fixa). UNLOGGED: sem WAL, rapido; um crash zera os
-- contadores (aceitavel: so reabre a janela). A chave nunca contem e-mail em claro (hash).
CREATE UNLOGGED TABLE rate_limits (
    key          text        PRIMARY KEY,
    window_start timestamptz NOT NULL,
    hits         integer     NOT NULL
);
CREATE INDEX rate_limits_window_idx ON rate_limits (window_start);
