-- V30 — Retira do ar "dueto-no-microfone": o fornecedor recusa SEMPRE este video de referencia.
-- Teste real no fal (18/12/2026, Kling 2.6 Pro motion control, teto aprovado 5 EUR): HTTP 422 "No complete upper body detected in the
-- video; ensure the upper body is clearly visible." (units faturadas = 0). Os dois jogadores aparecem pequenos num plano largo e o
-- modelo nao encontra um tronco completo. Quem pagasse esperava ~5 min e recebia estorno: experiencia que nao se vende. Ver ADR-043.
-- Nao apaga a linha nem o ficheiro do bucket. Voltar a publicar (so com outro clip na mesma chave):
--   UPDATE templates SET active = true WHERE slug = 'dueto-no-microfone';
UPDATE templates SET active = false WHERE slug = 'dueto-no-microfone';
