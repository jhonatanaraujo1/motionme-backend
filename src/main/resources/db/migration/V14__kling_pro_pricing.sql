-- Qualidade: Kling 2.6 PRO motion control (1072x1920, ~1080p) em vez de Std (720p).
-- Custo fal: US$0,112/s -> 10 s = US$1,12 ~ 107 centimos de EUR. Teste real: ver ADR-030.
-- 65 moedas x 3,30c (valor liquido pior caso) = 214c = 2,0x o custo. PricingGuard exige >= 1,5x.
-- Ainda nao ha vendas: mudar precos agora nao desvaloriza saldos ja comprados.
UPDATE job_prices SET coins = 65, est_provider_cost_cents = 107 WHERE job_type = 'MOTION_TRANSFER';
UPDATE job_prices SET coins = 80, est_provider_cost_cents = 107 WHERE job_type = 'MOTION_TRANSFER_SCRIPT';
