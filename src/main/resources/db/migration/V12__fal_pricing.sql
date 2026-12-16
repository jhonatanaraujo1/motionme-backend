-- Precos recalculados com o custo real publicado do fal.ai (Kling 2.6 Std Motion Control, US$0,07/s, EUR/USD 0,93 em 2026-12-14).
-- Custo de um video de 10 s: 0,70 US$ = ~0,65 EUR (65 cêntimos). Valor liquido da moeda no pior pacote (MAX): 3,30c
-- (sem IVA 23% nem taxa do gateway). Alvo: >= 2,0x o custo no pior caso (margem liquida ~50%), nao so o minimo 1,5x do guard.
-- 40 moedas x 3,30c = 132c liquidos vs 65c de custo = 2,03x. Sem utilizadores reais ainda: ajustar agora nao desvaloriza saldos.
UPDATE job_prices SET coins = 40, est_provider_cost_cents = 65 WHERE job_type = 'MOTION_TRANSFER';
