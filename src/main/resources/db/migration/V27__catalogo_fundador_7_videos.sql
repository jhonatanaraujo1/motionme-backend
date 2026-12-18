-- V27 — Catalogo: os 7 videos do fundador (reproducoes por IA de videos virais), ATIVOS, SEM som e SEM "No video do trend".
-- Decisao do fundador a 18/12/2026 ("Todos os 7"), depois de lhe ser dito por escrito que 6 dos 7 nao cumprem as regras do projeto
-- (uma so pessoa, sem marcas nem pessoas reais) e o que isso implica. Ver ADR-043.
-- PRE-REQUISITO (nao aplicar sem isto): os 7 videos de referencia ja estao no bucket privado em template/<slug>/reference.mp4
-- (sha256 verificado contra arsenal/pacote-catalogo-fundador-2026-12/manifesto.json) e os 7 previews em
-- https://motionme-ai.vercel.app/previews/<slug>.mp4. Sem a referencia no bucket, quem pagar ficaria com a geracao a falhar.
-- Cortados a menos de 10 s (template_max_duration, V8): duration_seconds = 10 para os de 9,92 s e 9,93 s, 7 para o do dueto.
-- supports_swap = false: a troca de pessoa dentro do video nunca foi testada com estes clips (2 a 6 pessoas, ou nenhuma).
-- keeps_original_sound = false: o som nao foi ouvido e a origem da musica e desconhecida; sai mudo (ligar so depois de ouvir).
-- rights_basis e interno (a API publica nunca o expoe). Idempotente (ON CONFLICT DO NOTHING).
-- Retirar um do ar: UPDATE templates SET active = false WHERE slug = '...';
INSERT INTO templates (slug, title, category, badge, preview_url, reference_storage_key, duration_seconds, rights_basis, supports_swap, active, keeps_original_sound, sort_order) VALUES
 ('dupla-no-teclado', 'Dupla no teclado', 'trend', 'NOVO', 'https://motionme-ai.vercel.app/previews/dupla-no-teclado.mp4', 'template/dupla-no-teclado/reference.mp4', 10, 'Reproducao por IA (fundador, 2026-12-18) de video viral de terceiros. Direitos NAO verificados, risco aceito. 2 pessoas, uma parece personagem de videojogo.', false, true, false, 7),
 ('cantor-e-o-rato', 'O cantor e o rato', 'cenas', 'NOVO', 'https://motionme-ai.vercel.app/previews/cantor-e-o-rato.mp4', 'template/cantor-e-o-rato/reference.mp4', 10, 'Reproducao por IA (fundador, 2026-12-18) de video viral de terceiros. Direitos NAO verificados, risco aceito. 1 pessoa com um rato ao ombro.', false, true, false, 8),
 ('pontape-de-bicicleta', 'Pontapé de bicicleta', 'trend', 'NOVO', 'https://motionme-ai.vercel.app/previews/pontape-de-bicicleta.mp4', 'template/pontape-de-bicicleta/reference.mp4', 10, 'Reproducao por IA (fundador, 2026-12-18) de video viral de terceiros. Direitos NAO verificados, risco aceito. Marca Hello Kitty e publicidade nos paineis.', false, true, false, 9),
 ('detido-com-estilo', 'Detido com estilo', 'trend', 'NOVO', 'https://motionme-ai.vercel.app/previews/detido-com-estilo.mp4', 'template/detido-com-estilo/reference.mp4', 10, 'Reproducao por IA (fundador, 2026-12-18) de video viral de terceiros. Direitos NAO verificados, risco aceito. 3 pessoas, policia e detencao: risco de difamacao.', false, true, false, 10),
 ('cachorros-no-teclado', 'Cachorros no teclado', 'trend', 'NOVO', 'https://motionme-ai.vercel.app/previews/cachorros-no-teclado.mp4', 'template/cachorros-no-teclado/reference.mp4', 10, 'Reproducao por IA (fundador, 2026-12-18) de video viral de terceiros. Direitos NAO verificados, risco aceito. Sem pessoa: dois cachorros.', false, true, false, 11),
 ('chegada-ao-evento', 'Chegada ao evento', 'cenas', 'NOVO', 'https://motionme-ai.vercel.app/previews/chegada-ao-evento.mp4', 'template/chegada-ao-evento/reference.mp4', 10, 'Reproducao por IA (fundador, 2026-12-18) de video viral de terceiros. Direitos NAO verificados, risco aceito. Multidao e marcas visiveis, pode ser filmagem real.', false, true, false, 12),
 ('dueto-no-microfone', 'Dueto no microfone', 'trend', 'NOVO', 'https://motionme-ai.vercel.app/previews/dueto-no-microfone.mp4', 'template/dueto-no-microfone/reference.mp4', 7, 'Reproducao por IA (fundador, 2026-12-18) de video viral de terceiros. Direitos NAO verificados, risco aceito. 2 jogadores que parecem reais, marcas e marca de agua.', false, true, false, 13)
ON CONFLICT (slug) DO NOTHING;
