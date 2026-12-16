-- SOMENTE DESENVOLVIMENTO. Roda como a role DONA (nao a da app):
--   docker compose exec -T db psql -U $DB_USER -d $DB_NAME < scripts/seed-dev-templates.sql
-- Os videos nao existem de verdade: o provedor simulado nao os baixa. Em producao, templates entram com video de
-- producao propria ou licenciado, e rights_basis deve dizer qual.
INSERT INTO templates (slug, title, category, badge, preview_url, reference_storage_key, duration_seconds, rights_basis, sort_order) VALUES
 ('danca-viral',   'Dança viral',      'danca',   'EM_ALTA', 'https://example.invalid/preview/danca-viral.mp4',   'templates/dev/danca-viral.mp4',   8, 'SEED DE DESENVOLVIMENTO - sem video real', 1),
 ('lobby-hotel',   'Lobby do hotel',   'trend',   'TOP',     'https://example.invalid/preview/lobby-hotel.mp4',   'templates/dev/lobby-hotel.mp4',   8, 'SEED DE DESENVOLVIMENTO - sem video real', 2),
 ('noite-de-gala', 'Noite de gala',    'cinema',  'NOVO',    'https://example.invalid/preview/noite-de-gala.mp4', 'templates/dev/noite-de-gala.mp4', 10, 'SEED DE DESENVOLVIMENTO - sem video real', 3)
ON CONFLICT (slug) DO NOTHING;
