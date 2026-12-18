-- PASSO 2 de 3 — SOM do template no video final. Opcional, por template, DESLIGADO por defeito (ADR-040).
-- So depois de OUVIR o ficheiro de referencia inteiro: sem voz, sem letra, sem melodia reconhecivel, e termos comerciais
-- da musica gerada no Higgsfield confirmados. A trend continua a funcionar sem som (o video sai mudo).
-- Corre como a role DONA. Apaga as linhas dos templates que NAO aprovou antes de correr.
UPDATE templates SET keeps_original_sound = true WHERE slug = 'danca-da-consoada';
UPDATE templates SET keeps_original_sound = true WHERE slug = 'onda-de-ombros';
UPDATE templates SET keeps_original_sound = true WHERE slug = 'vira-e-olha';
UPDATE templates SET keeps_original_sound = true WHERE slug = 'neon-sem-cortes';
UPDATE templates SET keeps_original_sound = true WHERE slug = 'reencontro';
UPDATE templates SET keeps_original_sound = true WHERE slug = 'postal-da-falesia';
-- Desfazer um: UPDATE templates SET keeps_original_sound = false WHERE slug = '...';
