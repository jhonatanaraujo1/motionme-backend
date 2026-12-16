-- Verificacao de e-mail: conta so autentica depois de confirmar o endereco.
ALTER TABLE users ADD COLUMN email_verified_at timestamptz;
-- Contas criadas antes desta migration ficam como verificadas (nao trancar quem ja existia).
UPDATE users SET email_verified_at = created_at;

-- Token em claro NUNCA e gravado: so o SHA-256. Uso unico e expiracao.
CREATE TABLE email_verification_tokens (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    uuid        NOT NULL REFERENCES users (id),
    token_hash char(64)    NOT NULL UNIQUE,
    expires_at timestamptz NOT NULL,
    used_at    timestamptz,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX email_verification_user_idx ON email_verification_tokens (user_id, created_at DESC);
