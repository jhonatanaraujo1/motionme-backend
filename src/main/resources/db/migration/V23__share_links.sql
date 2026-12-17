-- Link de partilha privado: so o hash SHA-256 do token fica na base (uma fuga da BD nao revela links). Revogavel; um novo link roda o anterior.
ALTER TABLE generation_jobs ADD COLUMN share_hash char(64);
ALTER TABLE generation_jobs ADD COLUMN shared_at timestamptz;
CREATE UNIQUE INDEX generation_jobs_share_hash_uq ON generation_jobs (share_hash) WHERE share_hash IS NOT NULL;
