-- DECISAO DO FUNDADOR (25/12/2026, VALIDACAO HUMANA): "Sim, a 1,99 EUR" (video Normal, 720p, na propria foto). ADR-057.
-- 40 moedas = 1 video "Na minha foto", qualidade Normal (MOTION_TRANSFER_STD). Os outros pacotes e os precos em moedas nao mudam.
-- Margem (PricingGuard, IVA 23% e taxa 2,9% + 0,25): 131 c liquidos / 40 = 3,275 c por moeda, acima do pior pacote (3,234 c).
INSERT INTO coin_packages (code, name, coins, price_cents, currency) VALUES
    ('NORMAL_1', '1 vídeo na sua foto (Normal)', 40, 199, 'eur');
