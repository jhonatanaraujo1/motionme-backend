-- V32 — Troca de pessoa ligada so no "pontape-de-bicicleta".
-- Teste real no fal (19/12/2026, teto 3 EUR aprovado pelo fundador, 4 pedidos PixVerse Swap, foto FICTICIA, referencias de producao):
--   pontape-de-bicicleta : OK. A pessoa de fato cor-de-rosa e trocada por inteiro, no estadio original, mesmo movimento, COM audio (corr. 0,93).
--   detido-com-estilo    : FALHOU. Trocou um dos policias e deixou o detido (o protagonista) com a cara original. NAO ligar.
--   dupla-no-teclado     : PARCIAL. Trocou so o homem de fato; o outro ficou igual. O modelo troca UMA pessoa e nao deixa escolher qual. NAO ligar.
--   chegada-ao-evento    : AMBIGUO. Trocou a pessoa em primeiro plano (de costas); falta o fundador confirmar que e a protagonista. NAO ligar ate la.
-- Reverter: UPDATE templates SET supports_swap = false WHERE slug = 'pontape-de-bicicleta';
UPDATE templates SET supports_swap = true WHERE slug = 'pontape-de-bicicleta';
