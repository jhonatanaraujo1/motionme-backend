-- DECISAO DO FUNDADOR (25/12/2026, VALIDACAO HUMANA): "na minha foto deixar 3 euros, no video do trend deixar 4,99,
-- deixar os combos mas poder comprar unitario". ADR-057.
-- Quem so quer 1 video compra so 1 video. Os combos (500 e 1300 moedas) e os precos em moedas nao mudam.
--
--   65 moedas  = 1 video "Na minha foto" (MOTION_TRANSFER)                       3,00 EUR
--   100 moedas = 1 video "No video do trend" ate 8 s (CHARACTER_REPLACE)         4,99 EUR  (ja existia: STARTER)
--   130 moedas = 1 video "No video do trend" acima de 8 s (CHARACTER_REPLACE_LONG) 5,99 EUR
--
-- Margem (PricingGuard, IVA 23% e taxa 2,9% + 0,25): o pacote de 3,00 EUR passa a ser o pior valor por moeda, 3,234 c.
-- Ainda cobre 1,5x: 100 x 3,234 = 323,4 c >= 215 x 1,5 = 322,5 c; 130 x 3,234 = 420,4 c >= 280 x 1,5 = 420 c. A folga e MINIMA:
-- a 2,99 EUR a app ja nao arranca. Os trends de 10 s nao cabem em 4,99 EUR (366 c liquidos < 420 c), por isso 5,99 EUR.
INSERT INTO coin_packages (code, name, coins, price_cents, currency) VALUES
    ('FOTO_1', '1 vídeo na sua foto', 65, 300, 'eur'),
    ('TREND_LONGO_1', '1 vídeo num trend longo', 130, 599, 'eur');
