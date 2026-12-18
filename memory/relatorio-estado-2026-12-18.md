# MotionMe — relatório de estado (18/12/2026)

Âmbito: o que está no ar hoje, com que qualidade, e se já vende. Evidência marcada: [VI] vi em produção ou localmente, [CORRI] executei, [LI] li no código ou nos docs, [CALC] conta feita com números nossos, [HIPÓTESE] sem dados, [NÃO VERIFIQUEI].

## Veredicto

**Tecnicamente pronto; comercialmente ainda não vende.** Quem abrir o site hoje vê uma montra vazia ("Estamos a preparar novas trends") e não tem nada para comprar nem para ver [VI]. Não é para anunciar nem para pedir dinheiro a ninguém até fechar os 3 bloqueadores abaixo.

| Dimensão | Nota (minha) | Porquê |
|---|---|---|
| Visual | 8/10 no ecrã, 4/10 como página de venda | Escuro, tipografia editorial, mobile limpo; mas sem um único vídeo de exemplo nem prova social [VI] |
| Funcionalidade | 9/10 backend, 7/10 front [CORRI][LI] | Núcleo financeiro e fluxo de geração sólidos e testados; falta prova de ponta a ponta em produção |
| Pronto para vender | 3/10 | Catálogo vazio, Stripe por confirmar, texto legal com placeholders |

## O que está bom (verificado)

- **Backend:** 199 testes, 0 falhas, 12 saltados (precisam de ffmpeg); 25 migrações; deploy `e74e3ab` em SUCCESS e `/actuator/health` UP [CORRI].
- **Dinheiro:** ledger imutável e idempotente, débito atómico, estorno em falha, webhook idempotente, invariantes impostas pelo banco, PricingGuard no arranque [LI: ADR-038, auditoria L2 de 16/12].
- **Geração real testada hoje no fal [CORRI]:** Kling motion control (identidade e cenário da foto, coreografia do template) e PixVerse swap, ambos com o som do template a chegar intacto. Custo medido: 0,896 US$ (8 s Kling) e 0,40 US$ (8 s swap); o som não altera o preço.
- **Produto à volta:** cópia do vídeo para o nosso storage, export multi-rede, partilha por link, prévia grátis com teto diário (desligada por defeito), alertas de custo [LI: ADR-033/034/039].
- **Visual no ar [VI]:** a 375 px não há scroll horizontal, nenhum alvo de toque abaixo de 44 px, `lang=pt-PT`, título, descrição e imagem OG presentes, barra de tabs em baixo, banner de cookies com "Recusar" ao mesmo nível de "Aceitar". Preços sempre com IVA incluído e em euros.
- **Ecrã de gerar [VI, local com dados de exemplo]:** escolha clara entre "Na minha foto" e "No vídeo do trend", com custo em euros e moedas antes de gerar.

## O que impede de vender hoje

1. **Catálogo vazio em produção.** `GET /api/v1/templates` devolve `[]` [CORRI]. Os 6 clips do piloto estão aprovados mas só existem em disco. Falta: carregar para o storage (público para a prévia, privado para a referência), inserir os templates com `rights_basis`, ouvir os áudios e ligar `keeps_original_sound` por template. É VALIDAÇÃO HUMANA.
2. **Stripe por confirmar.** No Railway existem `STRIPE_SECRET_KEY`, `STRIPE_WEBHOOK_SECRET`, `RESEND_API_KEY`, `FAL_KEY` e `VIDEO_PROVIDER` [VI: só nomes]. Não consigo ver se as chaves são live ou test, se MB WAY e Multibanco estão ativos, se o webhook está registado, nem a confirmação escrita do Stripe sobre vender "moedas". A landing já anuncia "Paga com MB WAY" [VI]. Nunca foi feita uma compra real em produção.
3. **Texto legal com placeholders.** `/termos` publica o NIF `300000000` e o contacto `araujo.networking@gmail.com` [VI]; o ficheiro do consentimento v2 ainda tem a linha "[RASCUNHO - rever com assessoria jurídica...]" [LI, não vi no ecrã]. Sem parecer jurídico (RGPD, AI Act art. 50, renúncia aos 14 dias) e sem faturação certificada (ATCUD).

## Vende?

- **Procura: não provada.** Ninguém pagou ainda. A pesquisa não encontrou tendência viral verificável de foto→vídeo em PT; os templates de família/humor são hipótese [LI: pesquisa/00].
- **Diferenciação real:** MB WAY/Multibanco, pt-PT, IVA incluído, preço visível antes de gerar e "se falhar, não paga". Nenhum concorrente direto em pt-PT foi encontrado, mas os preços por vídeo dos concorrentes em euros são NÃO VERIFICADOS, por isso não posso dizer que somos mais baratos.
- **Margem unitária [CALC]:** vídeo "Na minha foto" = 65 moedas (≈ 2,75 a 3,24 € ao cliente). Receita líquida no pior pacote ≈ 2,14 €; custo do fornecedor 0,83 € (8 s) a 1,04 € (10 s); margem bruta ≈ 1,10 a 1,31 € (51 a 61%). Troca de pessoa = 30 moedas, receita ≈ 0,99 €, custo 0,37 a 0,47 €, margem ≈ 0,52 a 0,62 €.
- **Tráfego pago [HIPÓTESE, VALIDAÇÃO HUMANA]:** numa 1.ª compra Starter (4,99 €, 1 vídeo), a margem de caixa ronda 2,6 €. Se o custo de aquisição de um comprador em anúncio frio passar disso, a 1.ª compra dá prejuízo. Sem dados de conversão não dá para saber; daí o plano de 14 dias sem anúncios, partilha por link e permutas com criadores.

## Riscos de produto a dizer ao cliente

- No swap a roupa só sai aproximada (sapatos, botões e bainhas mudam) e a saída é 720p a 24 fps, mais macia que o Kling. Avisar na escolha do modo.
- O "roteiro" de 80 moedas não gera fala: o texto não chega ao fornecedor. Preço ou promessa por decidir.
- Música dos templates gerada no Higgsfield: confirmar termos comerciais antes de ligar o som.

## Próximos passos por ordem

1. Ouvir os 6 áudios do piloto (voz, letra, melodia reconhecível) e aprovar o lote.
2. Subir clips e inserir os templates (pacote preparado, execução só com OK explícito).
3. Fazer UMA compra real em produção com o valor mínimo e confirmar crédito, geração e fatura.
4. Substituir o NIF/placeholder, tirar a linha RASCUNHO e pedir o parecer jurídico.
5. Só depois: tráfego, e começar por orgânico/partilha. Natal: o catálogo tem de estar no ar até ~21 a 22 de dezembro.

## O que NÃO verifiquei

Compra real, login, geração em produção, chaves Stripe live vs test, MB WAY ativo, domínio de email verificado no Resend, e o texto do consentimento no ecrã. A página de trend foi vista só localmente, com vídeos de exemplo inexistentes (os cartões da grelha aparecem a negro por isso).
