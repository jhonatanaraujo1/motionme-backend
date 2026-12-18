-- V28 — Retira do ar "cachorros-no-teclado": o fornecedor recusa SEMPRE este video de referencia.
-- Teste real no fal (18/12/2026, Kling 2.6 Pro motion control, teto aprovado 4 EUR): HTTP 422 "No complete upper body detected in the
-- video; ensure the upper body is clearly visible." (units faturadas = 0). O motion control precisa de um corpo humano na referencia
-- e este clip so tem dois cachorros. Quem pagasse esperava ~6 min e recebia estorno: experiencia que nao se vende. Ver ADR-043.
-- Nao apaga a linha nem o ficheiro do bucket. Voltar a publicar (so com outro clip na mesma chave):
--   UPDATE templates SET active = true WHERE slug = 'cachorros-no-teclado';
UPDATE templates SET active = false WHERE slug = 'cachorros-no-teclado';
