-- Som do video final (decisao do fundador, 18 dez 2026: "video mudo nao").
-- O fal so mantem o som do video de REFERENCIA (keep_original_sound / original_sound_switch). Por isso o som do resultado
-- e o do proprio template, e so e seguro quando o template e producao propria com musica original.
-- DESLIGADO por defeito: um template so passa a manter o som depois de uma pessoa o ouvir (sem voz, sem letra, sem
-- melodia reconhecivel) e de os termos comerciais da musica estarem confirmados. Ativar e decisao humana, por SQL do dono:
--   UPDATE templates SET keeps_original_sound = true WHERE slug = '...';
-- Videos de referencia enviados por utilizadores NUNCA mantem o som (musica de terceiros com direitos de autor).
ALTER TABLE templates ADD COLUMN keeps_original_sound boolean NOT NULL DEFAULT false;
