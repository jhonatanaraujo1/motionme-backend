-- PASSO 3 de 3 — PUBLICAR: os templates passam a aparecer na landing e a poder ser comprados. VALIDACAO HUMANA.
-- So depois de: ouvir os 6 audios; confirmar termos comerciais da musica; rever o rotulo de IA e o art. 50 do AI Act com
-- o jurista; fazer UMA compra real de valor minimo e uma geracao ate ao fim com a conta de teste.
-- Corre como a role DONA. Apague da lista os que NAO aprovou.
UPDATE templates SET active = true WHERE slug IN ('danca-da-consoada', 'onda-de-ombros', 'vira-e-olha', 'neon-sem-cortes', 'reencontro', 'postal-da-falesia');
-- Retirar do ar (reversivel, nao apaga nada): UPDATE templates SET active = false WHERE slug = '...';
