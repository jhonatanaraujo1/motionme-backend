-- ADR-018: mercado Portugal, moeda EUR. Precos ao consumidor INCLUEM IVA (23%).
-- Pagamentos historicos (brl) ficam intactos; so o catalogo muda.
ALTER TABLE coin_packages ALTER COLUMN currency SET DEFAULT 'eur';

UPDATE coin_packages SET currency = 'eur', price_cents = 499  WHERE code = 'STARTER';
UPDATE coin_packages SET currency = 'eur', price_cents = 2199 WHERE code = 'PRO';
UPDATE coin_packages SET currency = 'eur', price_cents = 5499, coins = 1300 WHERE code = 'MAX';

-- ATENCAO: custos em CENTIMOS DE EUR, ESTIMATIVA (fal Kling 2.6 Std ~US$0.07/s, 10 s, cambio nao verificado).
-- Atualizar com cotacao real e teste de qualidade antes do lancamento. O PricingGuard derruba o boot se
-- a receita LIQUIDA (sem IVA e sem taxa do gateway) por moeda nao cobrir custo * margem minima.
UPDATE job_prices SET est_provider_cost_cents = 65  WHERE job_type = 'MOTION_TRANSFER';
UPDATE job_prices SET est_provider_cost_cents = 100 WHERE job_type = 'MOTION_TRANSFER_SCRIPT';
UPDATE job_prices SET est_provider_cost_cents = 15  WHERE job_type = 'SCENERY_ADDON';

-- Direito de livre resolucao (14 dias, DL 24/2014): o utilizador renuncia expressamente a ele quando o
-- fornecimento de conteudo digital comeca de imediato. Prova guardada por pagamento.
ALTER TABLE payments ADD COLUMN withdrawal_waiver_at timestamptz;

-- Custo de IA e proporcional a duracao: templates limitados a 10 s (igual a app.pricing.max-video-seconds,
-- que tambem corta uploads de video no ffmpeg). Mudar o teto exige nova migration + revisao do PricingGuard.
ALTER TABLE templates ADD CONSTRAINT template_max_duration CHECK (duration_seconds <= 10);
