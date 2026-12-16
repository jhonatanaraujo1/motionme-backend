-- SEC-07: conta bloqueada (chargeback/disputa com moedas ja gastas): nao compra nem gera ate revisao humana.
ALTER TABLE users ADD COLUMN blocked_at timestamptz;
-- SEC-02: retencao das fotos/videos enviados (RGPD, minimizacao): o objeto e apagado do storage e a linha marcada.
ALTER TABLE assets ADD COLUMN purged_at timestamptz;
CREATE INDEX assets_purge_idx ON assets (created_at) WHERE purged_at IS NULL;
-- SEC-10 (pre-hijacking): a senha escolhida no registo viaja com o token; quem prova o email define a senha.
ALTER TABLE email_verification_tokens ADD COLUMN pending_password_hash varchar(100);
