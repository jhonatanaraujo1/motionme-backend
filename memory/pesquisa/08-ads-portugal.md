# MotionMe — Como vender via ads em Portugal (Meta + TikTok)

Data da pesquisa: 2026-12-15 · Autora: Marta Figueiredo (persona, Head of Performance) · Estado: pesquisa, sem qualquer gasto, sem contas criadas.

Legenda: **[FACTO verificado]** = li a fonte primária ou uma página que cita o texto, nesta sessão · **[ESTIMATIVA]** = calculada por mim a partir de factos, com a conta à vista · **[HIPÓTESE]** = julgamento de oficio, a testar · **[NÃO VERIFICADO]** = tentei e não consegui confirmar.

Tudo o que gasta dinheiro está marcado **VALIDAÇÃO HUMANA**. Nada aqui autoriza gastar.

---

## 0. Aviso prévio (o que muda a leitura de tudo o resto)

1. **A economia unitária é apertada.** Com os teus números (≈1,4 €/vídeo para o utilizador, 0,65–1,00 € de custo), a contribuição por compra depois de IVA, Stripe e fornecedor é de ~0,2 € a 18 € conforme o pacote e o custo (secção 2). O ROAS de break-even vai de ~3x (cenário otimista) a >12x (cenário de custo 1,00 €). Antes de qualquer euro de ads, a decisão nº1 é de preço/custo por vídeo, não de criativos.
2. **Não existe benchmark público fiável de CPM/CPC/CPI em euros para Portugal em apps de entretenimento.** Procurei (secção 2). O que há são médias globais/EUA de blogs de ferramentas. Os números de Portugal são **[ESTIMATIVA]** derivada e só o teu Ads Manager os confirma.
3. **Categoria de risco de política.** Apps de "foto→vídeo com cara do utilizador" estão a ser enquadradas, em 2026, ao lado das apps de "nudify/face-swap" que a Meta e a imprensa estão a perseguir (secção 1). Risco de conta banida é real e deve ser desenhado à partida (conta separada, páginas limpas, zero ambiguidade).
4. **Não consegui aceder à Meta Ad Library (HTTP 403 ao fetch) nem ao TikTok Creative Center.** A secção 3 é, por isso, em grande parte protocolo de recolha manual, não resultados.

---

## 1. Políticas Meta e TikTok

### 1.1 TikTok Ads — conteúdo gerado por IA
- **[FACTO verificado]** Política "Misleading and false content" (TikTok Ads, página com "Last updated: November 2026"): conteúdo significativamente editado ou AIGC é permitido se cumprir os requisitos de divulgação: etiqueta AIGC do TikTok **ou** disclaimer/legenda/marca de água/sticker claro. "Significativo" inclui vídeo totalmente gerado por IA e filmagem real substancialmente alterada por IA; exemplos: mostrar uma pessoa a fazer algo que não fez. Edições menores (luz, cor, fundo, ruído) não contam. Em dúvida, etiquetar. Fonte: https://ads.tiktok.com/help/article/tiktok-ads-policy-misleading-and-false-content (lido 2026-12-15).
- **[FACTO verificado]** O que reprova: AIGC não divulgado (anúncio rejeitado ou restringido se o TikTok o identificar); uso do rosto/voz de figura pública sem permissão, sobretudo em contexto enganador, incluindo falsos endossos; uso de rosto de **pessoa privada** sem permissão é removido quando o TikTok tomar conhecimento. Mesma fonte.
- **[FACTO verificado]** Os termos "deepfake" e "face swap" não aparecem nessa página; o enquadramento é AIGC + uso indevido de identidade (mesma fonte).
- **[FACTO verificado, fonte secundária]** O TikTok pode aplicar ele próprio a etiqueta "AI-generated" (Content Credentials/metadados). Fontes: https://support.tiktok.com/en/using-tiktok/creating-videos/ai-generated-content e https://www.tiktok.com/transparency/en/supporting-responsible-transparent-ai-generated-content/ (via resumo de pesquisa).
- **[NÃO VERIFICADO]** Blogs dizem que a 21/07/2026 o TikTok tornou obrigatória a etiqueta em todos os anúncios com IA realista, e que há um toggle "This ad contains AI-generated content" no Ads Manager. Não confirmei na documentação oficial além da página acima. Tratar como: **etiquetar sempre**.

### 1.2 Meta — conteúdo gerado por IA e deepfakes
- **[FACTO verificado, via resumo da página oficial; fetch direto falhou]** A Meta aplica "AI info" a anúncios criados/editados com as suas ferramentas generativas; a etiqueta fica ao lado de "Sponsored" quando há humano fotorrealista gerado por IA, senão no menu "About this ad". Desde **1 de junho de 2026** a Meta passou a usar deteção automática de media criada/editada com ferramentas de IA de terceiros (sinais standard da indústria) e a mostrar "AI info" sem ação do anunciante. Autodeclaração obrigatória só em anúncios políticos/eleitorais/sociais. Fonte: https://about.fb.com/news/2025/02/gen-ai-transparency-metas-ads-products/ (atualizada em 2026-06-01) e https://www.meta.com/en-gb/help/artificial-intelligence/355108217670024/ (esta última devolveu só o banner de cookies; só o resumo de pesquisa suporta o conteúdo).
- **[HIPÓTESE]** Um anúncio de vídeo com pessoa fotorrealista gerada por IA receberá a etiqueta visível junto a "Sponsored" e pode baixar o CTR. Testar, não assumir.
- **[NÃO VERIFICADO]** A página oficial da Meta sobre "manipulated media" e a de "unrealistic outcomes" devolveram 404 ao fetch. Não consegui ler o texto exato da regra de media manipulada. Confirmar em https://transparency.meta.com/policies/ad-standards/ antes de submeter.

### 1.3 Contexto de enforcement que afeta a tua categoria
- **[FACTO verificado, imprensa]** Em julho de 2026 o Tech Transparency Project reportou milhares de anúncios de apps "nudify"/face-swap em Facebook/Instagram; a Meta removeu anúncios e contas mas os operadores reapareciam com páginas novas; a Apple retirou apps anunciadas na Meta (agosto 2026). A Meta processou o fabricante da CrushAI em junho de 2025 (87 000+ anúncios em 135+ páginas). Fontes: https://thenextweb.com/news/meta-ai-nudify-ads-china (2026-07-27) e https://9to5mac.com/2026/08/18/apple-pulls-ai-nudify-app-promoted-in-meta-ads/.
- **[HIPÓTESE]** Consequência: classificadores e revisores estão mais agressivos com "tua cara + IA + vídeo". Falsos positivos para uma app benigna são prováveis; um ban de conta publicitária ou do Business Manager é o risco nº1 do plano. Mitigações em 6.4.
- **[FACTO verificado, imprensa]** A Comissão Europeia notificou a Meta por falhas na avaliação de anúncios fraudulentos com IA/deepfakes de celebridades (via resumo de pesquisa; ver https://digitaltrends.com/social-media/meta-let-ai-scam-ads-rack-up-billions-of-views-the-eu-just-put-it-on-notice-and-other-countries-need-to-catch-up). Reforça o risco de revisão mais dura na UE.

### 1.4 Categorias restritas e "moedas virtuais"
- **[NÃO VERIFICADO]** Não encontrei política específica da Meta nem do TikTok para venda de créditos/moedas virtuais em apps de conteúdo. O resultado mais próximo: se moedas/prémios virtuais puderem ser comprados/vendidos entre jogadores por dinheiro, aplica-se a política de jogo a dinheiro (fonte: https://transparency.meta.com/sv-se/policies/ad-standards/restricted-goods-services/gambling-games/). O MotionMe não tem transferência entre utilizadores nem prémios, logo **não deve** cair aí. Mantém moedas intransmissíveis e sem valor de saque; não uses linguagem de "ganha", "sorteio", "jackpot".
- **[FACTO verificado]** Meta proíbe promoções com funcionalidades inexistentes e práticas enganosas (política "unacceptable business practices"/"unrealistic outcomes", via resumo; https://transparency.meta.com/policies/ad-standards/). Aplica-se: não prometer "qualquer trend em 5 s" se demora minutos; não mostrar resultado melhor do que o produto entrega.
- **[HIPÓTESE]** Não usar: "deepfake", "face swap", "troca de cara", "tira a roupa", nomes/caras de celebridades, afirmações do tipo "Tu és [atributo pessoal]" (a Meta tem política de atributos pessoais, não verifiquei o texto atual).

---

## 2. Benchmarks reais para Portugal e economia unitária

### 2.1 O que encontrei (e o que NÃO encontrei)
| Dado | Valor | Estado | Fonte/data |
|---|---|---|---|
| CPM Meta em Portugal vs EUA | "perto de um terço" do EUA; sem valor em euros no excerto | [FACTO verificado, via resumo; valor absoluto não extraído] | Marketeer/SAPO https://marketeer.sapo.pt/quanto-custa-um-clique-em-portugal-advogados-pagam-ate-35-vezes-mais-do-que-restaurantes/ (2026; o fetch deu 404, só o excerto de pesquisa) |
| CPM global Meta | mediana $8,87 (apps de subscrição, 45 países, Q3 2026) | [FACTO verificado] | Adapty https://adapty.io/meta-ads-benchmarks/ |
| CPM EUA Meta vs TikTok (2025) | Meta $14,19; TikTok $13,26 | [FACTO verificado, blog] | Influee/Triple Whale (jul 2026) https://influee.co/pt/blog/tiktok-ads-benchmarks |
| CPC global | TikTok ~$0,03; Meta ~$0,07 (629 mil campanhas, 2025 vs 2026) | [FACTO verificado, fonte comercial; metodologia discutível] | Metricool https://metricool.com/pt/relatorio-social-ads/ |
| CPI global (Singular Q1 2026) | Android $0,76; iOS $3,03 | [FACTO verificado via resumo] | https://www.singular.net/quarterly-report-2026-q2/ |
| TikTok CPA/CVR (e-commerce, global 2025) | CPA mediano $32,74; CVR 2,01%; CTR link 0,5-0,7% por vertical | [FACTO verificado] mas **não é entretenimento/apps** | Influee/Triple Whale |
| D7 ROAS de apps de subscrição, Portugal | 122-133% na 1ª semana (grupo NL/NO/PT) | [FACTO verificado] mas é subscrição, não moedas | Adapty |
| CPI/CPM/CTR de Portugal | **não encontrado** | [NÃO VERIFICADO] | Adapty tem-no no relatório completo, atrás de formulário (não preenchi) |
| CPM TikTok Portugal em euros | **não encontrado**; Influee PT diz "9,16 €" mas as versões EN dizem $9,16 (provável erro de moeda) | [NÃO VERIFICADO] | https://influee.co/pt/blog/tiktok-ads-benchmarks |

Ceticismo: a maior parte são blogs de ferramentas, com metodologias que se contradizem (CPM global TikTok entre $1,56 e $13,26 conforme a fonte). Não uso nenhum para decidir; uso-os só para dar ordem de grandeza.

### 2.2 Estimativa de funil para Portugal (a minha, para orçamentar) — [ESTIMATIVA]
Derivação: CPM EUA Meta ~$14 × ~1/3 ≈ $4-5 ≈ **3,5-5 € de CPM em Portugal na Meta**; TikTok comparável ou ligeiramente abaixo. Hipóteses de funil (a validar no teste): CTR link 0,8-1,5% → CPC ≈ 0,25-0,60 €. Clique→"1º vídeo gerado" 15-30%; →compra 5-12% dos que geram. Clique→compra ≈ 0,8-3,6%.
- CAC por compra ≈ CPC ÷ (clique→compra) ≈ **~7 € (otimista) a ~75 € (pessimista); caso central 20-35 €.** [ESTIMATIVA — larga de propósito; é exatamente isto que o teste de 30 dias serve para medir.]
- Custo por instalação/registo (CPI/CPL): 0,8-3 € [ESTIMATIVA].

### 2.3 Conta de margem por pacote (preços com IVA 23%, Stripe 1,5% + 0,25 € por transação)
- **[FACTO verificado]** Stripe PT, cartões EEA: 1,5% + 0,25 €; MB WAY: 1,5% + 0,25 € (https://stripe.com/pt/pricing, lido 2026-12-15). Multibanco: tarifa não listada nessa página → assumi o mesmo [HIPÓTESE]; confirma no dashboard. Cartões não-EEA/UK têm taxas superiores (UK 2,5%+0,25 €); ignorados.
- A taxa Stripe incide sobre o valor bruto cobrado (com IVA).
- Pressuposto de consumo: 1 vídeo = 1,4 € bruto de moedas (mid dos teus 1,3-1,5 €), sem bónus de volume, 100% das moedas consumidas (sem breakage), sem reembolsos. [HIPÓTESE; o bónus nos pacotes grandes e o breakage mudam tudo.]

| | 4,99 € | 21,99 € | 54,99 € |
|---|---|---|---|
| Receita sem IVA (÷1,23) | 4,06 € | 17,88 € | 44,71 € |
| Taxa Stripe | 0,32 € | 0,58 € | 1,07 € |
| **Receita líquida** | **3,73 €** | **17,30 €** | **43,63 €** |
| Vídeos (÷1,4) | 3,6 | 15,7 | 39,3 |
| Custo fornecedor a 0,65 €/vídeo | 2,32 € | 10,21 € | 25,53 € |
| a 0,825 € (meio) | 2,94 € | 12,96 € | 32,41 € |
| a 1,00 € | 3,56 € | 15,71 € | 39,28 € |
| **Contribuição antes de ads** (0,65 / 0,825 / 1,00) | **1,42 / 0,79 / 0,17 €** | **7,09 / 4,34 / 1,59 €** | **18,10 / 11,22 / 4,35 €** |
| **CAC máximo break-even** (=contribuição) | 1,42 / 0,79 / 0,17 € | 7,09 / 4,34 / 1,59 € | 18,10 / 11,22 / 4,35 € |
| **ROAS break-even** (bruto ÷ contribuição) | 3,5x / 6,3x / 29,7x | 3,1x / 5,1x / 13,8x | 3,0x / 4,9x / 12,6x |

Leitura (todos [ESTIMATIVA] baseada nos pressupostos acima):
- Margem de contribuição a 0,825 €/vídeo ≈ **16-20% do bruto**. O ROAS que o Ads Manager mostra (valor bruto com IVA) tem de passar de ~5x só para empatar na primeira compra.
- Nenhum pacote paga um CAC realista de 20-35 € à primeira compra (2.2). **Só com LTV (compras repetidas) ou com margem maior o negócio fecha.** Sem dados de recompra, qualquer promessa de rentabilidade é [HIPÓTESE].
- Sensibilidade: se o vídeo custar ao utilizador 2,0 € brutos em vez de 1,4 € (mesmo custo 0,825 €), o pacote 21,99 € tem contribuição ~8,2 € e ROAS break-even ≈ 2,7x. Subir preço/baixar custo vale mais do que otimizar anúncios.
- **Fora da conta:** reembolsos/disputas (a RevenueCat reporta refund mediano de 4,2% em apps de IA vs 3,5% em não-IA, https://ppc.land/ai-apps-earn-41-more-per-user-but-churn-30-faster-revenuecat-finds/), custo dos vídeos gratuitos (1 vídeo grátis = 0,65-1,00 € de custo seco por lead!), hospedagem, suporte. Se vendes dentro da app iOS/Android via loja, a comissão da loja (15-30%, conhecimento geral, **[NÃO VERIFICADO nesta sessão]**) corta a margem ainda mais: decide se a compra é web (Stripe) ou in-app.
- Multibanco confirma com atraso de dias (https://docs.stripe.com/payments/multibanco) → o evento Purchase chega tarde e a atribuição perde-se parcialmente.

---

## 3. Concorrentes que anunciam

**Estado: não consegui verificar.** A Meta Ad Library devolveu 403 ao acesso automatizado e o TikTok Creative Center exige browser/JS. O que tenho:

- **[FACTO verificado, App Store]** Categoria "AI Dance/Photo Dance" na App Store: muitas apps de template (Trendly, Photo Dance: AI Baby Dance, MyVids, iFizz…), com "templates de trends do TikTok atualizados semanalmente", partilha em 1 toque para TikTok/Instagram/Shorts, freemium com "2 vídeos grátis por dia com anúncios", subscrições semanais e packs de créditos. Fontes: https://apps.apple.com/us/app/-/id6474650062 , https://apps.apple.com/us/app/-/id6748470208 , https://apps.apple.com/us/app/-/id6483303363 (pesquisa de 2026-12-15).
- **[HIPÓTESE]** Ofertas dominantes: freemium com paywall duro após o 1º/2º vídeo, subscrição semanal, packs de créditos. Pay-per-video puro com moedas (o teu modelo) é menos comum; a vantagem é não ter subscrição "armadilha" (queixa típica), a desvantagem é não ter receita recorrente.

**Protocolo (30-45 min, humano, sem conta, sem gasto)** para o fundador preencher esta tabela:
1. Meta Ad Library (facebook.com/ads/library), país = PT, depois ES, FR, DE; pesquisar: "AI dance", "photo dance", "baila", "danse IA", "KI Tanz", "Viggle", "PixVerse", "Hailuo", "Hypic", "Remini", nomes das apps da App Store acima.
2. TikTok Creative Center → Top Ads (filtro país PT/ES/FR/DE, indústria Apps → Photo/Video).
3. Registar por anúncio: advertiser, tempo ativo (>30 dias ≈ funciona), formato, gancho (3 s), CTA, destino (loja vs web), oferta (grátis/pago), etiqueta de IA visível?
4. Regra: ad ativo >30 dias com várias variantes = sinal de rentabilidade; ad novo não diz nada.

---

## 4. Playbook de criativos

### 4.1 Estrutura do vídeo (6-15 s) — [HIPÓTESE], standard de resposta direta
0-1,5 s gancho visual (pessoa normal em contexto reconhecível) → 1,5-5 s revelação: foto → vídeo a dançar (split screen "selfie | resultado") → 5-10 s reação genuína de quem vê → 10-15 s CTA + oferta clara ("Primeiro vídeo grátis" só se for verdade e se o custo estiver orçado) + etiqueta "Feito com IA".
- Formato 9:16, texto grande nos primeiros 2 s, legendas sempre (muito consumo sem som), áudio nativo só do criador (voz).
- Obrigatório: divulgação de IA (TikTok: etiqueta AIGC ou legenda/sticker "Feito com IA", 1.1; Meta: deteção automática, mas põe tu também o texto).

### 4.2 Dez ganchos em pt-PT
1. "Pus uma foto da minha mãe a dançar o [trend] e ela não acredita." (reação)
2. "POV: a tua avó em modo festa no arraial. (foi só uma selfie)" (arraial)
3. "Isto sou eu a dançar. Não sei dançar. Não sou eu a dançar." (antes/depois)
4. "Mandei uma selfie ao grupo da família e fizeram isto comigo." (social)
5. "Tu a dançar o trend do momento sem sair do sofá, em 1 minuto." (benefício + tempo; confirma o tempo real)
6. "A minha cara numa dança de fado moderno. Não esperavas." (cultura, ver 4.3)
7. "O meu melhor amigo a festejar o golo como o Cristiano… e eu a rir." — **NÃO USAR** nomes/caras de figuras reais (1.1); usar "festejo de golo de campeão" genérico.
8. "Quanto custa fazer o teu vídeo de trend? 1,40 €. Menos que um café." (preço; só se for verdade, com IVA incluído)
9. "Fiz o meu cão a dançar… mas agora a sério, fiz-me a mim." (curiosidade; só se o produto aceitar animais)
10. "Prenda de Natal de última hora: um vídeo de dança com a cara de quem gostas." (Natal; só com consentimento da pessoa na foto)

### 4.3 Cultura portuguesa a testar — [HIPÓTESE]
Arraial/Santos Populares (junho), praia/verão, futebol (genérico, sem imagens de jogadores/clubes com direitos), Natal/Consoada (agora, 15/12, janela curta), "grupo de WhatsApp da família", fado em versão trend, Carnaval, Réveillon. Verificar a sazonalidade no teu Google Trends antes de produzir (não verificado).

### 4.4 Música e direitos
- **[FACTO verificado]** Contas business no TikTok só podem usar a Commercial Music Library (inclui anúncios em vídeo e branded content); usar a biblioteca geral com conta pessoal para promover um negócio expõe a infração de direitos. Fonte: https://ads.tiktok.com/help/article/commercial-music-library (via resumo de pesquisa). Músicas de tendência/charts normalmente não estão disponíveis para contas business (fonte secundária: Soundstripe).
- **[NÃO VERIFICADO]** Como Spark Ads tratam áudio de criador; regras de música da Meta (Sound Collection) para anúncios.
- **Regra proposta:** só música da biblioteca comercial do TikTok, da Sound Collection da Meta, ou licenciada por ti (guarda a licença). Zero "trending sound" em anúncio pago sem licença escrita. As trends de dança que o produto replica podem ter música protegida: confirma se o vídeo gerado exporta com áudio e qual.

### 4.5 Com quem testar
- **[ESTIMATIVA, fonte comercial]** TikTok em Portugal (Influee PT): nano (1-10 mil) 25-200 €; micro 200-1 500 €; macro 1 500-5 000 €; UGC desde ~66 €; 200 € pode subir para 400 € com 90 dias de direitos de uso + exclusividade 30 dias. Fonte: https://influee.co/pt/blog/tiktok-influencer-rates e https://www.influee.co/pt/blog/instagram-influencer-pricing. Moedas inconsistentes entre versões do site; pede orçamento real.
- **Plano:** 5-8 micro-criadores/UGC a 66-200 € + **direitos de uso em anúncios (Spark Ads/whitelisting) por 90 dias, por escrito**; briefing com os ganchos acima; contrato com cláusula de divulgação "Publicidade"/"#pub" (secção 7). Cada criador faz 2-3 variantes de gancho. VALIDAÇÃO HUMANA para qualquer pagamento a criadores.
- Criativo próprio (sem custo de criador): produzir com atores/amigos adultos com consentimento escrito de imagem, para minimizar risco (1.3).

---

## 5. Funil e página de destino

### 5.1 O que testar primeiro (ordem)
1. **Direto na trend específica** (anúncio de "Tu a dançar o X" → página que já mostra o template X, upload da selfie, gerar). Menos fricção, coerente com o gancho. [HIPÓTESE]
2. **Landing genérica** (benefício + prova + FAQ) como controlo.
3. **Oferta:** (A) 1 vídeo grátis com marca de água → compra para remover/mais vídeos; (B) pagar logo desde 4,99 €. Cada vídeo grátis custa 0,65-1,00 € de custo seco: com um CAC de pago real de 20-35 €, A só se justifica se free→pago ≥ ~5-8% (CAC por compra = CPL ÷ conversão: p.ex. 1,5 € de CPL + 0,825 € do vídeo ÷ 6% ≈ 39 €). A é mais fácil de vender e de dar prova social, B protege caixa mas converte menos. Testa A primeiro com **limite de gratuitos por dispositivo/cartão/telefone** (abuso e fraude de contas grátis) e fraude/lavagem de cartões. [HIPÓTESE]
4. Pagamento: MB WAY e cartão em 1 clique; Multibanco como secundário (confirmação lenta).

### 5.2 Eventos a medir
`ViewContent` (landing), `Lead/CompleteRegistration` (registo), `ImageUploaded`, `VideoGenerated`, `InitiateCheckout`, `Purchase` (valor **líquido de IVA** ou bruto — decide e mantém; este documento usa bruto = o que o Ads Manager mostra), `Repurchase`. Eventos de valor com `currency=EUR`, `event_id` único para deduplicar pixel + servidor.

### 5.3 Conformidade RGPD/ePrivacy em PT
- **[FACTO verificado, fontes secundárias]** Lei 41/2004 (ePrivacy, alterada pela Lei 46/2012; fiscalização CNPD): consentimento prévio para guardar/ler informação no equipamento, salvo estritamente necessário. Pixel de remarketing/publicidade é não essencial → **consentimento antes de disparar**. Não encontrei diretriz CNPD específica sobre pixels Meta/TikTok. [NÃO VERIFICADO se a CNPD publicou diretrizes de cookies; confirma em cnpd.pt]. Qualidade do consentimento: RGPD art. 4(11) e 7, Guidelines 05/2020 do CEPD.
- **Meta:** [FACTO verificado] a API `fbq('consent','revoke'/'grant')` permite pausar disparos do Pixel até haver consentimento; cada empresa é responsável pela sua conformidade (https://developers.facebook.com/docs/meta-pixel/implementation/gdpr). Vendors dizem que a Conversions API **não** contorna o RGPD; uma decisão de tribunal alemão em 2026 é citada por um vendor e **[NÃO VERIFICADO]**. Se há discordância sobre campo de consentimento na CAPI, confirma na referência atual da Meta.
- **TikTok:** [FACTO verificado] Pixel Consent Mode ("Hold Consent": fila de eventos que só são enviados após consentimento explícito); o anunciante é responsável (https://ads.tiktok.com/help/article/about-tiktok-pixel-consent-mode). Events API: posição sobre consentimento **[NÃO VERIFICADO]** → tratar como exigindo consentimento.
- **Implementação:** CMP certificada (opção "Recusar tudo" ao mesmo nível de "Aceitar", sem pre-ticks), bloqueio prévio de pixels, Consent Mode/`fbq consent` ligados ao CMP, política de cookies e privacidade em pt-PT. A contagem de `Purchase` com servidor só envia eventos de quem consentiu (ou usa base legal documentada por advogado; **não assumas**).
- **Fotos/selfies:** são dados pessoais (possível dado biométrico se usados para identificar: **[NÃO VERIFICADO]**, pedir parecer jurídico/DPO), mais restrições para menores (secção 7). Política de retenção curta e apagamento das selfies após geração.

### 5.4 Atribuição pós-iOS14 e domínio
- **[NÃO VERIFICADO]** Estado atual da Aggregated Event Measurement e das janelas de atribuição da Meta; verificar em Meta Business Help antes de configurar.
- **[HIPÓTESE]** Com consentimento recusado por 30-60% do tráfego PT (não medi), o Ads Manager vai sub-reportar compras. Contramedidas: eventos servidor (CAPI/Events API) para quem consentiu, `event_id`, UTM + registo da campanha na primeira sessão, pergunta "Como nos conheceste?" no registo, código promocional por criador, e comparação de vendas totais por dia vs gasto (leitura "blended"). Decisões de kill/scale em **CAC blended** e não só em ROAS da plataforma.
- **Domínio:** verificar o domínio no Meta Business Manager e no TikTok Business Center antes de anunciar; usar o mesmo domínio da landing e do checkout (subdomínio coerente); página "Sobre/Contactos/Termos/Reembolsos/Privacidade" visíveis (reduz rejeições). [Prática corrente, não verificada nesta sessão.]

---

## 6. Plano de teste de 30 dias — tudo **VALIDAÇÃO HUMANA**

**Pré-requisitos (bloqueantes, sem gastar):**
- [ ] Decidir preço/custo por vídeo (secção 2.3). Se ROAS break-even > 5x e sem LTV conhecido, **não gastar**.
- [ ] CMP + pixels com consentimento + eventos de funil funcionais (testados em staging).
- [ ] Marca d'água/metadado de IA nos vídeos exportados (secção 7, AI Act art. 50).
- [ ] Contas publicitárias separadas e verificadas; Business Manager verificado; política de reembolso publicada.
- [ ] Limites de gasto diário/total definidos no Ads Manager, com alerta (a regra "nada de automação financeira sem validação humana" aplica-se: sem regras automáticas de aumento de budget).

**Orçamento: VALIDAÇÃO HUMANA.** Proposta de teto: **15-20 €/dia × 30 = 450-600 € ads** (+ criadores 66-200 € × 5-8 = 330-1 600 € se se decidir) + custo dos vídeos grátis. Com CAC central de 20-35 € (2.2) isto compra ~13-30 compras: **amostra pequena demais para decidir ROAS**. Por isso as métricas de decisão são do topo do funil primeiro.

**Estrutura:**
- Plataforma 1 (Meta, 60-70%): 1 campanha Vendas/Conversões (otimização para o evento mais fundo com ≥50 eventos/semana possível; no início `Lead`/`VideoGenerated`), Advantage+ audiência, PT, 18-45 como sugestão (menores fora, secção 7); 3-4 ad sets = 3-4 conceitos de criativo (CBO); 2-3 variantes de gancho por conceito.
- Plataforma 2 (TikTok, 30-40%): 1 campanha, 2 ad groups, Spark Ads de criadores (com autorização do criador), mínimos do TikTok sugeridos pelo Metricool: $20/ad group, $50/campanha (https://metricool.com/tiktok-ads-cost/, não verificado em fonte oficial).
- Semana 1: validar rejeição de política e custo de clique (5-10 €/dia). Semana 2-3: ligar landing vs trend-direta e oferta A/B. Semana 4: concentrar em vencedores.

**Métricas e regras (propostas, [HIPÓTESE]):**
| Métrica | Alvo para continuar | Kill |
|---|---|---|
| CTR link | ≥ 0,8% | < 0,4% após 2 000 impressões |
| CPC | ≤ 0,60 € | > 1,00 € após 100 cliques |
| Clique→upload/registo | ≥ 15% | < 5% após 150 cliques |
| Registo→1º vídeo gerado | ≥ 60% | < 30% |
| Vídeo gerado→compra | ≥ 6% | < 2% após 100 vídeos |
| CAC por compra (blended) | ≤ contribuição da 1ª compra (≈4-11 €) = **escalar** | > 3x a contribuição após ≥ 30 compras = **parar canal** |
| Entre 1x e 3x | só continuar com evidência de recompra ≥ 25% a 30 dias | |
Regra de escala: +20% de budget a cada 3-4 dias **apenas por decisão humana**, nunca automática. Reembolsos/disputas > 5% → pausa.

**O que NÃO fazer:**
- Não anunciar com caras de celebridades/atletas/políticos; nem de terceiros sem consentimento escrito.
- Não usar "deepfake", "face swap", "nudez/despir"; não aceitar prompts/trends sexualizadas no produto.
- Não criar várias contas/BM para contornar rejeições (leva a ban permanente); não reutilizar criativo rejeitado só com pequenas mudanças.
- Não usar música de tendência sem licença; não prometer tempos/resultados que o produto não cumpre; não dizer "grátis" sem condições visíveis.
- Não começar com escala; não decidir ROAS com menos de ~30 compras; não ativar anúncios para menores.
- Não automatizar gasto (nenhuma regra automática de aumento de budget, nenhum agente a mexer em campanhas sem aprovação).

---

## 7. Riscos legais de publicidade em PT

(Aviso: [NÃO VERIFICADO nesta sessão] o texto consolidado atual; marcar para revisão por advogado.)
- **Código da Publicidade (DL 330/90, alterado):** princípios de licitude, identificabilidade e veracidade; publicidade dirigida a menores deve ter em conta a sua vulnerabilidade psicológica (art. 14.º, via trabalho académico; fonte https://bibliotecadigital.ipb.pt/bitstreams/738098e9-34cc-4cb2-9f7a-1a1d8a3bbda1/download). Entidade fiscalizadora e valores das coimas: **não confirmados** (os resultados falavam de comissão antiga do art. 39.º; ASAE/DGC não verificados).
- **Práticas comerciais desleais** (DL 57/2008): afirmações enganosas ("grátis", "em segundos", resultados), omissão de condições. [Conhecimento geral, não reverificado.]
- **Contratos à distância e conteúdo digital** (DL 24/2014): informação pré-contratual, preço com IVA, direito de livre resolução (14 dias) com regras especiais para conteúdo digital já fornecido; tens de obter consentimento expresso e aviso de perda do direito ao consumir moedas. [Conhecimento geral, não reverificado; revisão jurídica.]
- **Direito à imagem:** não usar rosto/voz de terceiros ou figuras públicas sem autorização (TikTok proíbe expressamente, 1.1; Código Civil art. 79.º, conhecimento geral). Atores/criadores: contrato de cessão de imagem e direitos de uso em anúncios com prazo e meios.
- **Influenciadores:** divulgação clara de "Publicidade" (#pub). [Prática/Código da Publicidade; não verificado o texto.]
- **Menores:** sem anúncios para <18; o produto deve bloquear uploads de fotos de menores sem consentimento parental e ter verificação de idade; consentimento digital RGPD (idade 13 em PT, conhecimento geral, **[NÃO VERIFICADO]**). Risco acrescido: gerar vídeo "a dançar" de criança sem consentimento dos pais.
- **AI Act, art. 50 (transparência) — aplicável desde 2 de agosto de 2026:** deepfakes devem ser divulgados como gerados/manipulados por IA; fornecedores de sistemas generativos têm de marcar tecnicamente os outputs; o Digital Omnibus (Reg. UE 2026/1744, em vigor 27/07/2026) só deu prazo até **2 de dezembro de 2026** à marcação técnica para sistemas já no mercado antes de 2/8/2026 — **esse prazo já passou hoje (15/12)**. Fontes (secundárias): https://www.ropesgray.com/en/insights/viewpoints/2026/08/102nfqm/you-talkin-to-me-operationalising-the-eu-ai-acts-transparency-obligations e https://marketeer.sapo.pt/as-novas-obrigacoes-de-transparencia-do-ai-act-e-o-que-as-equipas-de-marketing-precisam-de-saber/ . [FACTO com ressalva: confirmar no Jornal Oficial.] Implicação: o vídeo gerado a partir de uma selfie **é um deepfake** à luz do art. 50 → marca visível e/ou metadados (C2PA) nos vídeos e nos criativos.
- **Afirmações enganosas:** não mostrar vídeos "reais" não gerados pelo produto; mostrar ecrã real do resultado; etiquetar "simulação" quando for.

---

## 8. Resumo executivo (15 linhas) e as 5 decisões

1. Meta e TikTok aceitam anúncios de apps de IA com rostos se houver divulgação (TikTok exige etiqueta AIGC/disclaimer, política atualizada em nov/2026; Meta deteta e rotula sozinha desde 1/6/2026).
2. O risco real não é a regra, é o enforcement: a categoria "cara + IA + vídeo" está sob pressão (nudify/face-swap, jul-ago 2026) e há risco de ban de conta.
3. Não existe benchmark público fiável de CPM/CPC/CPI em euros para PT; as minhas estimativas dão CPM 3,5-5 €, CPC 0,25-0,60 €, CAC por compra 20-35 € (central), tudo [ESTIMATIVA].
4. Conta de margem a 0,825 €/vídeo e 1,4 € de preço: contribuição ≈ 16-20% do bruto; ROAS break-even ≈ 5x; CAC máx. ≈ 0,8 € (4,99 €), 4,3 € (21,99 €), 11,2 € (54,99 €).
5. Com custo 1,00 €/vídeo o negócio não suporta ads (ROAS BE 12-30x); com 0,65 € baixa para ~3-3,5x.
6. Por isso ads pagos só fazem sentido com LTV/recompra comprovado ou preço por vídeo maior (2,0 € → ROAS BE ~2,7x).
7. Concorrentes: não consegui ler a Ad Library (403) nem o Creative Center; só sei por listings que o mercado é freemium/subscrição semanal/créditos; deixo protocolo de 45 min.
8. Dez ganchos pt-PT, cultura PT (arraial, fado, futebol genérico, Natal) e criadores a 66-200 € por teste, com direitos de uso por escrito.
9. Tracking: CMP com consentimento prévio, `fbq consent`/TikTok Hold Consent, eventos servidor deduplicados, métrica blended; domínio verificado.
10. AI Act art. 50: o vídeo é deepfake; marca e metadados já obrigatórios (prazo de graça da marcação técnica terminou a 2/12/2026).
11. Plano de 30 dias: 15-20 €/dia, Meta 60-70%/TikTok 30-40%, decisões por funil (CTR, CPC, upload, vídeo, compra), kill/scale por CAC blended.
12. Tudo o que gasta: VALIDAÇÃO HUMANA, sem regras automáticas.
13. Não verifiquei: valores PT em euros, CPI PT, regras Meta de media manipulada/moedas virtuais, AEM, coimas ASAE, diretrizes CNPD, Ad Library.
14. Menores e direito à imagem exigem consentimento, verificação de idade e parecer jurídico.
15. Recomendação: **não gastar nos primeiros 7 dias**; fechar preço/custo, conformidade e marca de IA; depois testar com teto de 450-600 €.

**As 5 decisões do fundador:**
1. **Preço e custo por vídeo**: aceitar ROAS break-even ~5x ou subir preço/baixar custo (modelo/qualidade, bónus, breakage) antes de ads.
2. **Oferta de entrada**: 1 vídeo grátis com marca de água (custo 0,65-1,00 €/lead) vs pagar logo 4,99 €.
3. **Canal de compra**: web/Stripe (MB WAY, cartão) vs in-app (comissão da loja) — afeta margem e atribuição.
4. **Orçamento e teto de perda** do teste de 30 dias (proposta 450-600 € ads + criadores) e quem aprova cada euro.
5. **Risco de política/legal**: contas e BM separados, política de menores (18+), e parecer jurídico (RGPD/biometria, direito de livre resolução, AI Act) antes de anunciar.

---

## Anexo — o que não consegui verificar
Meta Ad Library e TikTok Creative Center (403/JS); páginas Meta "manipulated media" e "unrealistic outcomes" (404); valores PT em euros de CPM/CPC/CPI; Marketeer (fetch 404, só excerto); relatório Adapty completo (formulário); regras de música Meta/Spark Ads; AEM/atribuição iOS atuais; CAPI e consentimento (fontes de vendors); diretrizes CNPD; coimas/entidade do Código da Publicidade; comissão das lojas; taxa Multibanco do Stripe.
