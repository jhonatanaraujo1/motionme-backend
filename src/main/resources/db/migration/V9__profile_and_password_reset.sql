-- Cadastro completo (minimo necessario, RGPD art. 5(1)(c)): nome para a conta/fatura, telemovel e NIF opcionais.
ALTER TABLE users
    ADD COLUMN full_name           varchar(120),
    ADD COLUMN phone               varchar(16),
    ADD COLUMN nif                 char(9),
    ADD COLUMN terms_version       varchar(20),
    ADD COLUMN terms_accepted_at   timestamptz,
    ADD COLUMN adult_declared_at   timestamptz,
    ADD COLUMN marketing_opt_in_at timestamptz,   -- opt-in SEPARADO e desmarcado por defeito; NULL = nao aceitou
    ADD COLUMN deleted_at          timestamptz;

ALTER TABLE users
    ADD CONSTRAINT users_phone_format CHECK (phone IS NULL OR phone ~ '^\+3519[1236][0-9]{7}$'),
    ADD CONSTRAINT users_nif_format   CHECK (nif IS NULL OR nif ~ '^[0-9]{9}$');

-- Recuperacao de senha por codigo de 6 digitos enviado por e-mail. So o hash vai ao banco; 5 tentativas por codigo.
CREATE TABLE password_reset_codes (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    uuid        NOT NULL REFERENCES users (id),
    code_hash  char(64)    NOT NULL,
    attempts   smallint    NOT NULL DEFAULT 0,
    expires_at timestamptz NOT NULL,
    used_at    timestamptz,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX password_reset_user_idx ON password_reset_codes (user_id, created_at DESC);
