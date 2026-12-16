-- ADR-017: a biblioteca guarda os videos por 90 dias (decisao do fundador).
-- expires_at e carimbado quando o job vira SUCCEEDED; purged_at quando o resultado e apagado.
ALTER TABLE generation_jobs
    ADD COLUMN expires_at timestamptz,
    ADD COLUMN purged_at  timestamptz,
    ADD CONSTRAINT job_purge_requires_expiry CHECK (purged_at IS NULL OR expires_at IS NOT NULL);

CREATE INDEX generation_jobs_expiry_idx ON generation_jobs (expires_at)
    WHERE purged_at IS NULL AND expires_at IS NOT NULL;
