-- Ficheiros de publicacao gerados a partir do video final (master 1080x1920, feed 4:5, capas candidatas).
-- Chaves deterministicas: results/{user}/{job}/master.mp4, feed_4x5.mp4, cover_{1..cover_count}.jpg
ALTER TABLE generation_jobs
    ADD COLUMN export_ready_at timestamptz,
    ADD COLUMN export_attempts integer NOT NULL DEFAULT 0,
    ADD COLUMN cover_count smallint NOT NULL DEFAULT 0;

CREATE INDEX generation_jobs_export_idx ON generation_jobs (updated_at)
    WHERE status = 'SUCCEEDED' AND result_key IS NOT NULL AND export_ready_at IS NULL AND purged_at IS NULL;
