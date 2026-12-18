-- Custo real do PixVerse Swap (person, 720p), medido no fal em 18/12/2026 com um clip de 8 s:
-- faturados 0,40 US$ = 8 unidades x 0,05 US$, ou seja 0,05 US$ por segundo de saida, LINEAR.
-- A V13 assumia 0,20 US$ ate 5 s e o dobro acima (10 s = 0,40 US$ = 40c). Real: 10 s = 0,50 US$ = 46,5c (EUR/USD 0,93) -> 47c.
-- Um template de 8 s custa 37c, o maximo do produto (10 s, `app.pricing.max-video-seconds`) custa 47c: a estimativa cobre o pior caso.
-- Margem: 30 moedas x 3,30c liquidos (pior pacote) = 99c contra 47c = 2,1x (o PricingGuard exige >= 1,5x e recusa o arranque abaixo disso).
-- A previa gratis (teto diario global em `app.preview.daily-cap-cents`) passa a contar 47c por previa em vez de 40c.
UPDATE job_prices SET est_provider_cost_cents = 47 WHERE job_type = 'PERSON_SWAP';
