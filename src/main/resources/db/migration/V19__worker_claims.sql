-- Capacidade: o worker precisa de (1) consultar o provedor de forma justa quando ha muitos jobs em curso
-- e (2) reservar o trabalho pesado (archive/export) para que duas replicas nao facam o mesmo job.
-- Colunas operacionais apenas: nao tocam em moedas, estados nem nos guards do ledger (V18).
ALTER TABLE generation_jobs ADD COLUMN last_polled_at timestamptz;
ALTER TABLE generation_jobs ADD COLUMN claimed_at timestamptz;
CREATE INDEX generation_jobs_poll_idx ON generation_jobs (last_polled_at NULLS FIRST) WHERE status = 'PROCESSING';
