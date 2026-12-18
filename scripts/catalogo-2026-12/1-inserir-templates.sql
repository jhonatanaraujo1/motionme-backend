-- PASSO 1 de 3 — inserir os 6 templates do piloto, INATIVOS (active = false): ninguem os ve nem os pode usar.
-- Corre como a role DONA do schema (a da app so le), nunca como a da app. E idempotente: ON CONFLICT (slug) DO NOTHING.
-- Antes: (a) os 6 ficheiros de referencia estao no storage privado com EXATAMENTE as chaves abaixo;
--        (b) os 6 previews estao no URL https abaixo (web/public/previews/ na Vercel) e abrem no browser.
-- Se mudar o dominio do site, mude o preview_url (UPDATE templates SET preview_url = replace(preview_url, 'motionme-ai.vercel.app', 'novo.dominio')).
-- 'NOVO' e o unico selo verdadeiro: ainda nao ha dados de que alguma trend esteja 'EM_ALTA' ou 'TOP'.
INSERT INTO templates (slug, title, category, badge, preview_url, reference_storage_key, duration_seconds, rights_basis, supports_swap, active, sort_order) VALUES
 ('danca-da-consoada', 'Dança da Consoada', 'danca', 'NOVO', 'https://motionme-ai.vercel.app/previews/danca-da-consoada.mp4', 'templates/danca-da-consoada/reference.mp4', 6, 'Geracao propria Higgsfield 2026-12-17 (Kling 3.0), pessoa ficticia, job 86e1eb3e-c4d1-45c3-baad-6d4379dabd07', false, false, 1),
 ('onda-de-ombros', 'Onda de ombros', 'danca', 'NOVO', 'https://motionme-ai.vercel.app/previews/onda-de-ombros.mp4', 'templates/onda-de-ombros/reference.mp4', 8, 'Geracao propria Higgsfield 2026-12-17 (Kling 3.0), pessoa ficticia, job edec6eaa-52d6-4f40-b6d1-f0723d7a9d02', false, false, 2),
 ('vira-e-olha', 'Vira e olha', 'trend', 'NOVO', 'https://motionme-ai.vercel.app/previews/vira-e-olha.mp4', 'templates/vira-e-olha/reference.mp4', 8, 'Geracao propria Higgsfield 2026-12-17 (Kling 3.0), pessoa ficticia, job 38913b7b-4426-4df7-a782-c40b4ec32304', true, false, 3),
 ('neon-sem-cortes', 'Néon sem cortes', 'cinema', 'NOVO', 'https://motionme-ai.vercel.app/previews/neon-sem-cortes.mp4', 'templates/neon-sem-cortes/reference.mp4', 8, 'Geracao propria Higgsfield 2026-12-17 (Kling 3.0), pessoa ficticia, job 2f81077c-26a2-481a-87fc-30a78a179906', true, false, 4),
 ('reencontro', 'Reencontro', 'cenas', 'NOVO', 'https://motionme-ai.vercel.app/previews/reencontro.mp4', 'templates/reencontro/reference.mp4', 8, 'Geracao propria Higgsfield 2026-12-17 (Kling 3.0), pessoa ficticia, job 16493fcc-2fba-4905-a94e-2903a62a5920', true, false, 5),
 ('postal-da-falesia', 'Postal da Falésia', 'cenas', 'NOVO', 'https://motionme-ai.vercel.app/previews/postal-da-falesia.mp4', 'templates/postal-da-falesia/reference.mp4', 8, 'Geracao propria Higgsfield 2026-12-17 (Kling 3.0), pessoa ficticia, job dd3db7e3-1271-466a-8d04-472ccf5cd4fd', true, false, 6)
ON CONFLICT (slug) DO NOTHING;
