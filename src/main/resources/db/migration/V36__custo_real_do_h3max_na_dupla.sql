-- ADR-050 (addendum, 20/12/2026): 2.o teste real do H3 Max Recast (dupla, 5 s, 768P) custou MAIS do que o 1.o.
--   1.o teste (chegada-ao-evento, vertical): 21,56 unidades = ~1,08 US$ / 5 s  (~0,22 US$/s)
--   2.o teste (dupla-no-teclado, horizontal): 27,99 unidades = ~1,40 US$ / 5 s (~0,28 US$/s), nas 2 geracoes (iguais)
-- O custo depende do video e nao so da duracao. Pior caso medido = 0,28 US$/s x 10 s = 2,80 US$ ~ 2,67 EUR (cambio ~0,955)
-- + ~5% de folga = 280 centimos. A margem minima 1,5x (PricingGuard, receita liquida do pior pacote ~3,30 c/moeda) pede
-- >= 128 moedas: marcador = 130 (margem ~1,53x no pior caso). O V35 (215c / 100 moedas) ficava em ~1,2x na dupla.
--
-- A linha CONTINUA INATIVA: o preco final e decisao do fundador (VALIDACAO HUMANA). So corrige o marcador para que
-- ativar nunca venda abaixo da margem minima.
UPDATE job_prices SET coins = 130, est_provider_cost_cents = 280 WHERE job_type = 'CHARACTER_REPLACE' AND NOT active;
