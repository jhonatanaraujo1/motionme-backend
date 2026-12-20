-- Pessoas de cada trend, para o cliente escolher QUEM e substituido (ecra "Face images" estilo Magic Hour).
--
-- Os pontos (x, y em pixeis do video de referencia, segundo) foram lidos A MAO em frames com grelha de coordenadas
-- (20/12/2026): apontam para a cara da pessoa no segundo indicado. NAO TESTADOS contra a Magic Hour (sem chave ate aqui):
-- o teste de fumo com teto decide, trend a trend, se o ponto escolhe mesmo aquela pessoa.
-- Inofensivo enquanto a escolha de pessoa estiver desligada (precisa de MAGICHOUR_API_KEY + preco CHARACTER_REPLACE ativo).
-- Se um slug nao existir nesta base, o INSERT ... SELECT nao insere nada (sem erro).
--
-- As miniaturas vivem no front: web/public/pessoas/<slug>-<posicao>.jpg (a base so guarda o caminho, validado em V33).

INSERT INTO template_people (template_id, position, label, thumb_path, point_x, point_y, point_seconds)
SELECT t.id, p.position, p.label, p.thumb_path, p.point_x, p.point_y, p.point_seconds
FROM (VALUES
    ('chegada-ao-evento',    1, 'O homem de óculos',           '/pessoas/chegada-ao-evento-1.jpg',    340, 300, 0.50),
    ('dupla-no-teclado',     1, 'O homem de fato',             '/pessoas/dupla-no-teclado-1.jpg',     395, 185, 0.50),
    ('dupla-no-teclado',     2, 'O homem de t-shirt',          '/pessoas/dupla-no-teclado-2.jpg',     655, 223, 0.50),
    ('detido-com-estilo',    1, 'O detido',                    '/pessoas/detido-com-estilo-1.jpg',    350, 470, 0.50),
    ('cantor-e-o-rato',      1, 'O cantor',                    '/pessoas/cantor-e-o-rato-1.jpg',      400, 290, 0.50),
    ('pontape-de-bicicleta', 1, 'O jogador de fato rosa',      '/pessoas/pontape-de-bicicleta-1.jpg', 150, 480, 0.50),
    ('vira-e-olha',          1, 'A mulher de fato claro',      '/pessoas/vira-e-olha-1.jpg',          535, 500, 0.50),
    ('neon-sem-cortes',      1, 'A mulher de casaco verde',    '/pessoas/neon-sem-cortes-1.jpg',      520, 560, 0.50),
    ('reencontro',           1, 'A mulher do aeroporto',       '/pessoas/reencontro-1.jpg',           520, 520, 0.50),
    ('postal-da-falesia',    1, 'A mulher na falésia',         '/pessoas/postal-da-falesia-1.jpg',    520, 340, 0.50),
    ('danca-da-consoada',    1, 'A pessoa do gorro de Natal',  '/pessoas/danca-da-consoada-1.jpg',    530, 290, 0.50),
    ('onda-de-ombros',       1, 'A pessoa de t-shirt preta',   '/pessoas/onda-de-ombros-1.jpg',       500, 195, 0.50)
) AS p(slug, position, label, thumb_path, point_x, point_y, point_seconds)
JOIN templates t ON t.slug = p.slug
ON CONFLICT (template_id, position) DO NOTHING;
