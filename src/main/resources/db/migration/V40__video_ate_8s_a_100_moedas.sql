-- DECISAO DO FUNDADOR (25/12/2026, VALIDACAO HUMANA): "vai ser isso mesmo, 4,99". ADR-054.
-- "No video do trend" (CHARACTER_REPLACE) passa a 100 moedas = o pacote de 4,99 EUR paga 1 video, nos trends ATE 8 s.
--
-- Custo: o ritmo MAIS CARO ja medido no H3 Max a 768P (0,28 US$/s, a dupla) x 8,04 s = 2,25 US$ = 2,11 EUR (BCE 23/12/2026:
-- 1 EUR = 1,0678 US$) + ~2% de folga = 215 centimos. 100 moedas x 3,30 c = 3,30 EUR liquidos no pior pacote = 1,53x (minimo 1,5x,
-- PricingGuard). O trend vertical medido custou menos (0,22 US$/s). Nenhum dos 6 trends de 6-8 s foi ainda medido um a um.
--
-- Os trends com mais de 8 s custam ate 2,80 US$: a 100 moedas ficavam abaixo da margem. Ganham linha propria
-- (CHARACTER_REPLACE_LONG) e ficam EXATAMENTE como estavam: 130 moedas / 280c. A linha so existe em job_prices; o tipo de job
-- continua a ser CHARACTER_REPLACE. Desligar so os longos: UPDATE job_prices SET active = false WHERE job_type = 'CHARACTER_REPLACE_LONG';
--
-- So muda se a linha ainda tem o preco que o fundador conhecia (130 / 280): outro valor nao e trocado em silencio.
ALTER TABLE job_prices DROP CONSTRAINT IF EXISTS job_prices_job_type_check;
ALTER TABLE job_prices ADD CONSTRAINT job_prices_job_type_check
    CHECK (job_type IN ('MOTION_TRANSFER', 'MOTION_TRANSFER_SCRIPT', 'SCENERY_ADDON', 'PERSON_SWAP', 'MOTION_TRANSFER_STD',
                        'CHARACTER_REPLACE', 'CHARACTER_REPLACE_LONG'));

INSERT INTO job_prices (job_type, coins, est_provider_cost_cents, active)
SELECT 'CHARACTER_REPLACE_LONG', coins, est_provider_cost_cents, active FROM job_prices WHERE job_type = 'CHARACTER_REPLACE';

UPDATE job_prices SET coins = 100, est_provider_cost_cents = 215
WHERE job_type = 'CHARACTER_REPLACE' AND coins = 130 AND est_provider_cost_cents = 280;
