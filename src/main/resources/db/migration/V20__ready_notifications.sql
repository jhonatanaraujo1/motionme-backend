-- Email "o seu video esta pronto": mensagem de servico (nao e marketing), idempotente por job e desativavel.
ALTER TABLE users ADD COLUMN notify_ready boolean NOT NULL DEFAULT true;
ALTER TABLE generation_jobs ADD COLUMN ready_notified_at timestamptz;
-- Jobs ja concluidos antes desta versao nao geram email retroativo.
UPDATE generation_jobs SET ready_notified_at = now() WHERE status = 'SUCCEEDED';
CREATE INDEX generation_jobs_notify_idx ON generation_jobs (updated_at) WHERE status = 'SUCCEEDED' AND ready_notified_at IS NULL;
