-- V26 — Catalogo inicial: os 6 templates do piloto (Higgsfield 2026-12-17), ATIVOS e com o som do template ligado.
-- Decisao do fundador a 18/12/2026, depois de ouvir os 6 ficheiros ("ja ouvi, insere tudo"). Ver ADR-041 e ADR-042.
-- PRE-REQUISITO: os 6 videos de referencia ja estao no bucket privado em template/<slug>/reference.mp4 (verificado antes do deploy)
-- e os 6 previews servidos em https://motionme-ai.vercel.app/previews/<slug>.mp4.
-- Idempotente (ON CONFLICT DO NOTHING). Retirar um do ar: UPDATE templates SET active = false WHERE slug = '...';
-- Desligar o som de um: UPDATE templates SET keeps_original_sound = false WHERE slug = '...';
INSERT INTO templates (slug, title, category, badge, preview_url, reference_storage_key, duration_seconds, rights_basis, supports_swap, active, keeps_original_sound, sort_order) VALUES
 ('danca-da-consoada', 'Dança da Consoada', 'danca', 'NOVO', 'https://motionme-ai.vercel.app/previews/danca-da-consoada.mp4', 'template/danca-da-consoada/reference.mp4', 6, 'Geracao propria Higgsfield 2026-12-17 (Kling 3.0), pessoa ficticia, job 86e1eb3e-c4d1-45c3-baad-6d4379dabd07', false, true, true, 1),
 ('onda-de-ombros', 'Onda de ombros', 'danca', 'NOVO', 'https://motionme-ai.vercel.app/previews/onda-de-ombros.mp4', 'template/onda-de-ombros/reference.mp4', 8, 'Geracao propria Higgsfield 2026-12-17 (Kling 3.0), pessoa ficticia, job edec6eaa-52d6-4f40-b6d1-f0723d7a9d02', false, true, true, 2),
 ('vira-e-olha', 'Vira e olha', 'trend', 'NOVO', 'https://motionme-ai.vercel.app/previews/vira-e-olha.mp4', 'template/vira-e-olha/reference.mp4', 8, 'Geracao propria Higgsfield 2026-12-17 (Kling 3.0), pessoa ficticia, job 38913b7b-4426-4df7-a782-c40b4ec32304', true, true, true, 3),
 ('neon-sem-cortes', 'Néon sem cortes', 'cinema', 'NOVO', 'https://motionme-ai.vercel.app/previews/neon-sem-cortes.mp4', 'template/neon-sem-cortes/reference.mp4', 8, 'Geracao propria Higgsfield 2026-12-17 (Kling 3.0), pessoa ficticia, job 2f81077c-26a2-481a-87fc-30a78a179906', true, true, true, 4),
 ('reencontro', 'Reencontro', 'cenas', 'NOVO', 'https://motionme-ai.vercel.app/previews/reencontro.mp4', 'template/reencontro/reference.mp4', 8, 'Geracao propria Higgsfield 2026-12-17 (Kling 3.0), pessoa ficticia, job 16493fcc-2fba-4905-a94e-2903a62a5920', true, true, true, 5),
 ('postal-da-falesia', 'Postal da Falésia', 'cenas', 'NOVO', 'https://motionme-ai.vercel.app/previews/postal-da-falesia.mp4', 'template/postal-da-falesia/reference.mp4', 8, 'Geracao propria Higgsfield 2026-12-17 (Kling 3.0), pessoa ficticia, job dd3db7e3-1271-466a-8d04-472ccf5cd4fd', true, true, true, 6)
ON CONFLICT (slug) DO NOTHING;
