-- Copia do video final para o nosso storage (promessa de 90 dias; o CDN do provedor guarda so ~7 dias).
-- result_key preenchido = o utilizador recebe um link assinado do NOSSO bucket; result_url fica so como origem da copia.
ALTER TABLE generation_jobs
    ADD COLUMN result_key varchar(300),
    ADD COLUMN archive_attempts integer NOT NULL DEFAULT 0;

CREATE INDEX generation_jobs_archive_idx ON generation_jobs (updated_at)
    WHERE status = 'SUCCEEDED' AND result_key IS NULL AND result_url IS NOT NULL;
