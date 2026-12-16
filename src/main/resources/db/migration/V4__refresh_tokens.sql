-- Refresh tokens com rotacao. Cada login cria uma "familia"; cada refresh consome o token e emite outro da mesma familia.
-- Reapresentar um token ja consumido (roubo/replay) revoga a familia inteira. So o SHA-256 do token e armazenado.
CREATE TABLE refresh_tokens (
    id                 uuid PRIMARY KEY,
    user_id            uuid        NOT NULL REFERENCES users (id),
    family_id          uuid        NOT NULL,
    token_hash         char(64)    NOT NULL UNIQUE,
    expires_at         timestamptz NOT NULL,          -- janela por token (inatividade)
    family_expires_at  timestamptz NOT NULL,          -- teto absoluto da sessao
    used_at            timestamptz,
    revoked_at         timestamptz,
    created_at         timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX refresh_tokens_family_idx ON refresh_tokens (family_id);
CREATE INDEX refresh_tokens_user_idx ON refresh_tokens (user_id);
