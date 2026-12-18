-- V29 — Pre-visualizacao deitada: o site desenha o cartao em 16:9 (em vez de um cartao vertical com barras pretas).
-- Decisao do fundador, 18/12/2026: "dupla no teclado" e "dueto no microfone" sao videos horizontais e tem de ter cartao lateral.
-- Os previews desses dois passam a estar no formato original (960x540 e 960x500, sem barras), ver preparar_media_fundador.py.
-- So muda a APRESENTACAO: o video de referencia, o custo e o resultado (sempre vertical 9:16) nao mudam.
-- Por defeito false (todos os outros sao verticais). Ativar/desativar: UPDATE templates SET landscape_preview = ... WHERE slug = '...';
ALTER TABLE templates ADD COLUMN landscape_preview boolean NOT NULL DEFAULT false;
UPDATE templates SET landscape_preview = true WHERE slug IN ('dupla-no-teclado', 'dueto-no-microfone');
