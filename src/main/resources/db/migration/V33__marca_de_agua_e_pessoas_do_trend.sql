-- V33 — Marca de agua nos videos e "quem substituir": o cliente escolhe QUAL pessoa do video do trend passa a ser ele.
--
-- 1) MARCA DE AGUA (pedido do fundador, 20/12/2026, a ver o resultado da Magic Hour):
--    `watermark` = este resultado TEM de sair com a marca MotionMe (decidido na criacao do job, pela politica app.watermark.mode).
--    `clean_key` = copia SEM marca, privada: nunca e assinada para o utilizador. Serve para, mais tarde, vender "sem marca"
--    ou resolver um pedido de suporte sem pagar o provedor outra vez. E apagada junto com o video (retencao e RGPD).
--    Enquanto a copia com marca nao estiver pronta o ecra mostra "a finalizar": o link limpo do provedor NUNCA e entregue.
ALTER TABLE generation_jobs
    ADD COLUMN watermark boolean NOT NULL DEFAULT false,
    ADD COLUMN clean_key varchar(300);

-- 2) PESSOAS DO TREND: as pessoas que aparecem no video, com a cara (miniatura) e UM ponto do video onde ela esta
--    (pixeis do video original + segundo), que e o que o fornecedor usa para saber quem substituir. Curado a mao,
--    por migracao (o runtime so le). Sem linhas aqui = a escolha de pessoa nao existe nesse trend.
CREATE TABLE template_people (
    id             uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    template_id    uuid         NOT NULL REFERENCES templates (id) ON DELETE CASCADE,
    position       smallint     NOT NULL CHECK (position BETWEEN 1 AND 12),
    label          varchar(60)  NOT NULL CHECK (length(trim(label)) >= 1),
    -- Caminho no site (Vercel `public/pessoas`), nao um dominio: sobrevive a uma mudanca de nome/dominio.
    thumb_path     varchar(120) NOT NULL CHECK (thumb_path ~ '^/pessoas/[a-z0-9-]+\.jpg$'),
    point_x        int          NOT NULL CHECK (point_x >= 0),
    point_y        int          NOT NULL CHECK (point_y >= 0),
    point_seconds  numeric(6,2) NOT NULL CHECK (point_seconds >= 0),
    UNIQUE (template_id, position)
);

ALTER TABLE generation_jobs ADD COLUMN target_person_id uuid REFERENCES template_people (id);

-- 3) NOVO TIPO DE JOB: CHARACTER_REPLACE = trocar a pessoa ESCOLHIDA do video do trend (Magic Hour "Whole character").
--    O PERSON_SWAP (PixVerse) troca "uma pessoa" sem escolha e continua igual.
ALTER TABLE job_prices DROP CONSTRAINT IF EXISTS job_prices_job_type_check;
ALTER TABLE job_prices ADD CONSTRAINT job_prices_job_type_check
    CHECK (job_type IN ('MOTION_TRANSFER', 'MOTION_TRANSFER_SCRIPT', 'SCENERY_ADDON', 'PERSON_SWAP', 'MOTION_TRANSFER_STD', 'CHARACTER_REPLACE'));
ALTER TABLE generation_jobs DROP CONSTRAINT IF EXISTS generation_jobs_job_type_check;
ALTER TABLE generation_jobs ADD CONSTRAINT generation_jobs_job_type_check
    CHECK (job_type IN ('MOTION_TRANSFER', 'MOTION_TRANSFER_SCRIPT', 'PERSON_SWAP', 'MOTION_TRANSFER_STD', 'CHARACTER_REPLACE'));
-- So o CHARACTER_REPLACE tem pessoa-alvo, e ele nunca existe sem ela.
ALTER TABLE generation_jobs ADD CONSTRAINT generation_jobs_target_person_check
    CHECK ((job_type = 'CHARACTER_REPLACE') = (target_person_id IS NOT NULL));

-- PRECO INATIVO DE PROPOSITO (VALIDACAO HUMANA: dinheiro). Enquanto `active = false` o ecra nao oferece a escolha de pessoa
-- e o backend recusa o pedido. Ativar so depois de (a) existir a chave da Magic Hour, (b) medir o custo REAL de um video
-- (campo `credits_charged` no log `event=magichour_submit`) e (c) o fundador decidir o preco:
--   UPDATE job_prices SET coins = <moedas>, est_provider_cost_cents = <custo real em centimos de EUR>, active = true
--    WHERE job_type = 'CHARACTER_REPLACE';
-- Os numeros abaixo sao SO um espaço reservado: 65 moedas (o minimo viavel apontado a 20/12) e 60c de custo SEM MEDIR
-- (teste web: 180 creditos por 5 s no minimax-h3 a 480p; 1 credito ~ 0,001 US$ NAO confirmado). O PricingGuard recusa o
-- arranque se, ao ativar, o preco nao cobrir 1,5x o custo.
INSERT INTO job_prices (job_type, coins, est_provider_cost_cents, active) VALUES ('CHARACTER_REPLACE', 65, 60, false);
