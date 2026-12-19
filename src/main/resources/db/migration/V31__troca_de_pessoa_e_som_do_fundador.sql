-- V31 — Troca de pessoa no "cantor-e-o-rato" e som ligado nos 5 videos do fundador que estao no ar.
-- Teste real no fal (19/12/2026, teto aprovado 3 EUR, 2 pedidos, foto FICTICIA, referencia de producao):
--   A) PixVerse Swap, original_sound_switch=true -> a pessoa da foto entra no estudio vermelho original (microfone, cenario e
--      coreografia mantidos), 9,9 s, 720p, COM faixa de audio AAC (envelope igual ao do original: correlacao 0,97, sem desvio).
--   B) Kling 2.6 Standard motion control, keep_original_sound=true -> pessoa no cenario da foto, 9,9 s, COM audio (correlacao 0,99).
-- Antes disto o fundador gerou este trend e recebeu so o modo "na minha foto", MUDO (V27 deixou os 7 mudos "ate serem ouvidos").
-- Decisao: (1) supports_swap so no cantor-e-o-rato (uma so pessoa; os outros tem 2 a 6 pessoas e continuam sem troca);
--          (2) keeps_original_sound nos 5 do fundador ativos (o fundador ouviu as referencias e pediu som, 2 vezes).
-- Sem direitos de musica confirmados: o som e IA gerada pelo fundador (termos comerciais do Higgsfield por confirmar).
-- Reverter o som de um:    UPDATE templates SET keeps_original_sound = false WHERE slug = '...';
-- Reverter a troca de pessoa: UPDATE templates SET supports_swap = false WHERE slug = 'cantor-e-o-rato';
UPDATE templates SET supports_swap = true WHERE slug = 'cantor-e-o-rato';
UPDATE templates SET keeps_original_sound = true
 WHERE slug IN ('dupla-no-teclado', 'cantor-e-o-rato', 'pontape-de-bicicleta', 'detido-com-estilo', 'chegada-ao-evento');
