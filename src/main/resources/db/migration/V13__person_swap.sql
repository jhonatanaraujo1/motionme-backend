-- Dois modos de geracao (decisao do fundador):
--  MOTION_TRANSFER = "Na minha foto": a danca do trend passa para a pessoa da foto do utilizador, que fica com o cenario da PROPRIA foto.
--  PERSON_SWAP     = "No video do trend": a pessoa do video do trend e trocada pelo utilizador (rosto e corpo da foto),
--                    mantendo o cenario e a coreografia do VIDEO original.
ALTER TABLE job_prices DROP CONSTRAINT IF EXISTS job_prices_job_type_check;
ALTER TABLE job_prices ADD CONSTRAINT job_prices_job_type_check
    CHECK (job_type IN ('MOTION_TRANSFER', 'MOTION_TRANSFER_SCRIPT', 'SCENERY_ADDON', 'PERSON_SWAP'));
ALTER TABLE generation_jobs DROP CONSTRAINT IF EXISTS generation_jobs_job_type_check;
ALTER TABLE generation_jobs ADD CONSTRAINT generation_jobs_job_type_check
    CHECK (job_type IN ('MOTION_TRANSFER', 'MOTION_TRANSFER_SCRIPT', 'PERSON_SWAP'));

-- ESTIMATIVA (nao testado): fal PixVerse Swap person, 720p: US$0,20 ate 5 s, o dobro acima (10 s = US$0,40 = ~37c).
-- 30 moedas x 3,30c = 99c liquidos => 2,5x. Rever apos teste de qualidade.
INSERT INTO job_prices (job_type, coins, est_provider_cost_cents) VALUES ('PERSON_SWAP', 30, 40);

-- So templates curados (uma pessoa visivel, rosto claro, e com direitos de imagem do/a bailarino/a) oferecem a troca de pessoa.
ALTER TABLE templates ADD COLUMN supports_swap boolean NOT NULL DEFAULT false;
