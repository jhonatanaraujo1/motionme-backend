-- Previa gratis: 1 por utilizador, so no modelo mais barato, com teto diario global de gasto (configuravel, desligada por defeito).
ALTER TABLE users ADD COLUMN preview_used_at timestamptz;
ALTER TABLE generation_jobs ADD COLUMN is_preview boolean NOT NULL DEFAULT false;
ALTER TABLE generation_jobs DROP CONSTRAINT IF EXISTS generation_jobs_coins_charged_check;
-- Job pago cobra sempre > 0 moedas; so a previa pode ter 0 (e nunca toca no ledger).
ALTER TABLE generation_jobs ADD CONSTRAINT generation_jobs_coins_charged_check CHECK (coins_charged > 0 OR (is_preview AND coins_charged = 0));
CREATE INDEX generation_jobs_preview_day_idx ON generation_jobs (created_at) WHERE is_preview;
