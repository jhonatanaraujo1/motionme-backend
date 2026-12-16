-- Pacotes de moedas (BRL). Valor por moeda cai com o volume.
INSERT INTO coin_packages (code, name, coins, price_cents, currency) VALUES
    ('STARTER', 'Starter', 100, 2990, 'brl'),
    ('PRO', 'Pro', 500, 12900, 'brl'),
    ('MAX', 'Max', 1200, 26900, 'brl');

-- ATENCAO: est_provider_cost_cents sao ESTIMATIVAS PLACEHOLDER, nao cotacao real.
-- Atualizar via nova migration quando o provedor de video for contratado.
-- O PricingGuard derruba o boot se coins * menor_valor_da_moeda < custo * margem_minima.
INSERT INTO job_prices (job_type, coins, est_provider_cost_cents) VALUES
    ('MOTION_TRANSFER', 30, 250),
    ('MOTION_TRANSFER_SCRIPT', 50, 400),
    ('SCENERY_ADDON', 10, 80);
