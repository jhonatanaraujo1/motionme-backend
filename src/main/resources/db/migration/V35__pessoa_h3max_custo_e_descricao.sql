-- ADR-050 (20/12/2026): a "escolha da pessoa" passa a usar o H3 Max Recast da fal (teste real aprovado pelo fundador).
--
-- (1) Descricao da pessoa em ingles para o H3 Max (que escolhe por ordem esquerda->direita ou por TEXTO, nao por ponto).
--     So onde ha mais de uma pessoa (a dupla): com uma so, o modelo troca a pessoa principal (verificado no teste real).
--     NULL = sem texto. Mal descrita pioraria o resultado, por isso so se preenche o que se sabe pelo video.
ALTER TABLE template_people ADD COLUMN prompt_en varchar(160) CHECK (prompt_en IS NULL OR length(prompt_en) BETWEEN 5 AND 160);

UPDATE template_people p SET prompt_en = 'the man in the dark suit standing on the left'
  FROM templates t WHERE t.id = p.template_id AND t.slug = 'dupla-no-teclado' AND p.position = 1;
UPDATE template_people p SET prompt_en = 'the man in the t-shirt standing on the right'
  FROM templates t WHERE t.id = p.template_id AND t.slug = 'dupla-no-teclado' AND p.position = 2;

-- (2) Custo MEDIDO do H3 Max a 768P: 21,56 unidades x 0,05 US$ = ~1,08 US$ por 5 s (~0,216 US$/s). Pior caso = trend de 10 s
--     (limite do catalogo) = 2,16 US$ ~ 2,06 EUR (cambio ~0,955 como nos outros precos) + ~4% de folga = 215 centimos.
--     A margem minima 1,5x (PricingGuard, receita liquida do pior pacote = ~3,30 c/moeda) pede >= 98 moedas: marcador = 100.
--     A linha CONTINUA INATIVA: o preco final e decisao do fundador (VALIDACAO HUMANA). Marcador seguro: ativar assim nao
--     derruba o arranque pelo PricingGuard.
UPDATE job_prices SET coins = 100, est_provider_cost_cents = 215 WHERE job_type = 'CHARACTER_REPLACE';
