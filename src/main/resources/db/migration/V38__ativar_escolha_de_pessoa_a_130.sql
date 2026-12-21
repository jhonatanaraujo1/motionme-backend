-- DECISAO DO FUNDADOR (21/12/2026, VALIDACAO HUMANA): "Ativar a 130". Liga a escolha de pessoa (CHARACTER_REPLACE).
--
-- Base da decisao (ADR-050/051): H3 Max Recast da fal; custo medido 27,99 unidades = 1,40 US$ por 5 s (igual com 1 ou 2 fotos),
-- pior caso do catalogo (10 s) = 2,80 US$ ~ 2,67 EUR = 280c; 130 moedas = margem ~1,53x no pior pacote (minimo 1,5x, PricingGuard).
-- Teste real com 2 caras diferentes confirmou que cada foto vai para a pessoa certa.
--
-- So liga se a linha ainda tem EXATAMENTE o preco aprovado (130 moedas, 280c): se alguem a mudou entretanto, nao ativa
-- em silencio um preco que o fundador nao viu (e o arranque nunca falha por causa desta migracao).
-- Para desligar: UPDATE job_prices SET active = false WHERE job_type = 'CHARACTER_REPLACE'; (o ecra volta ao de sempre).
UPDATE job_prices SET active = true
WHERE job_type = 'CHARACTER_REPLACE' AND coins = 130 AND est_provider_cost_cents = 280 AND NOT active;
