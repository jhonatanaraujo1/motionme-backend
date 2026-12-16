-- Qualidade escolhida pelo cliente: "Normal" (Kling Std 720p) vs "Maxima qualidade" (Kling Pro 1080p, MOTION_TRANSFER).
-- Normal: 10 s x US$0,07 ~ 65c; 40 moedas x 3,30c = 132c => 2,0x (PricingGuard exige >= 1,5x).
ALTER TABLE job_prices DROP CONSTRAINT IF EXISTS job_prices_job_type_check;
ALTER TABLE job_prices ADD CONSTRAINT job_prices_job_type_check
    CHECK (job_type IN ('MOTION_TRANSFER', 'MOTION_TRANSFER_SCRIPT', 'SCENERY_ADDON', 'PERSON_SWAP', 'MOTION_TRANSFER_STD'));
ALTER TABLE generation_jobs DROP CONSTRAINT IF EXISTS generation_jobs_job_type_check;
ALTER TABLE generation_jobs ADD CONSTRAINT generation_jobs_job_type_check
    CHECK (job_type IN ('MOTION_TRANSFER', 'MOTION_TRANSFER_SCRIPT', 'PERSON_SWAP', 'MOTION_TRANSFER_STD'));
INSERT INTO job_prices (job_type, coins, est_provider_cost_cents) VALUES ('MOTION_TRANSFER_STD', 40, 65);
