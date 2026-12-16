# MotionMe — Auditoria 01: design e conversão (2026-12-15)

Auditora: Dara Okafor (Conversion Design Director). Alvo: `prototype/index.html` (662 linhas) contra tráfego frio de Meta/TikTok, mobile, impulso, Portugal.
Legenda: [MEDIDO] = medi no protótipo aberto em 375x812 e 1280x800. [VISTO] = li na página do concorrente. [CALC] = conta feita aqui com os números do briefing. [HIPÓTESE]/[ESTIMATIVA] = sem dado; não é benchmark.

## Resumo executivo (1 minuto)

| Auditoria | Nota | Veredicto numa linha |
|---|---|---|
| A. Concorrentes e padrões | **6/10** | O nicho converge em "template primeiro, ferramenta na 1.ª dobra", mas é opaco no preço e fecha atrás de login. A lacuna é transparência + pagar à portuguesa, não "mais bonito". Nota limitada: 10 sites lidos, só 2 vistos em ecrã, nenhum fluxo autenticado. |
| B. Design do protótipo | **5,5/10** | Honesto, legalmente cuidado e com todos os estados. Mas hoje não converte tráfego frio: não mostra resultado, a foto fica escondida no ecrã Gerar, e o utilizador novo passa por 4 folhas antes de ver um vídeo. |
| C. Plano de experiências | **7/10** | Plano executável e ordenado. Penalizado porque o volume de tráfego previsto não chega a significância estatística na maioria dos testes; por isso cada teste traz a versão "qualitativa" e a versão "estatística". |

**O "peso" que o fundador sente** tem 6 causas medidas (secção B.4): 8 botões âmbar iguais, cartões com 5 sobreposições e brilho permanente, título 800 de 3 linhas, caixas com borda dentro de caixas, 3 barras fixas a comer 40% do ecrã, e zero "ar". Dá para tirar peso sem tirar confiança: a confiança está em texto (IVA, MB WAY, "se falhar não paga", "Recusar"), não em bordas.

**Decisão estratégica (secção C.0):** NÃO oferecer 1 vídeo completo grátis. Com custo de 0,65 a 1,00 € e margem bruta de 0,03 a 0,57 € por vídeo vendido [CALC], só compensa se 38% a 75% dos que recebem o grátis comprarem logo. Fazer: (1) exemplos reais, (2) pré-visualização barata sem conta (alvo ≤ 0,10 € de custo, a confirmar com fornecedor), (3) conta só ao desbloquear, sem palavra-passe, (4) em paralelo testar pagar-por-vídeo sem moedas.

---

# A. CONCORRENTES E PADRÕES QUE CONVERTEM

## A.1 Método e limites (ler primeiro)
- Abri páginas com WebFetch (devolve texto, não layout) e vi em ecrã a 375 px só **Viggle** e **Magic Hour**. "Primeira dobra" dos outros = ordem do texto da página, não captura.
- Não criei contas, não paguei, não preenchi nada. Tudo o que está depois do login é **NÃO VISTO**.
- Números de utilizadores/avaliações são autodeclarados pelos próprios sites.
- Data da leitura: 2026-12-15. Preços mudam; confirmar antes de decidir.

## A.2 Tabela comparativa

| # | Produto (URL lido) | 1.ª dobra (mobile) | Prova social | Resultado antes de login/pagamento | Preço / paywall | Atrito até ao 1.º vídeo |
|---|---|---|---|---|---|---|
| 1 | **Viggle** viggle.ai + /pricing [VISTO em ecrã 375 px] | Fundo de vídeo real. H1 de 2 linhas "Star in iconic moments. Get attention.", 2 linhas de subtítulo, pílula verde "Trending · 10,000+ iconic moments · Browse", painel com 3 pósteres de pessoas reais ("Star in this") e 2 CTAs: "Upload your video" e "Start free" (branco, sólido). Tudo cabe em 812 px. | Faixa de 7 logos (Google AI, Unity, NetEase Games, ByteDance, Salesforce, Coke Studio, Modelo). "50M+" mais abaixo. | Pósteres dos templates. Nenhum vídeo gerado a partir de uma foto na dobra. Se pede login antes de gerar: a página não diz. | Só subscrição: Free $0 (créditos diários, vídeos Mix com marca de água), Pro $7,99, Pro Plus $15,99, Max $63,99 (anual -20%). Créditos comprados só valem com plano ativo. Sem preço na dobra. | NÃO VISTO (exigiria conta). |
| 2 | **Magic Hour** magichour.ai + /pricing [VISTO em ecrã 375 px] | Fundo roxo claro (não preto). Pílula com avatares "Trusted by 5.7M+ creators" ACIMA do H1. H1 de 3 linhas, subtítulo de 3 linhas, 1 CTA "Start Creating Free", micro-linha "Free to try · No card required", 4 atalhos ("Create a video", "Swap faces"...). | 5,7M+ criadores, 2K+ equipas, Product Hunt #1 do dia, Trustpilot 4,3/5 (124 avaliações). | Nenhum exemplo na dobra (os atalhos são ícones). | Moeda em € no widget: Creator 17 €/mês (10,75 € anual), pacotes avulsos sem subscrição desde 9,31 € (4 000 créditos), créditos não expiram. Grátis: 300 créditos ao registar + 100/dia (máx. 7), vídeo grátis com marca de água. | A página afirma que dá para a 1.ª geração SEM registo nas ferramentas grátis. É o único dos 10 que afirma isto. |
| 3 | **Dreamina (CapCut)** dreamina.capcut.com | Texto: "AI-Native Creative Platform", CTAs "Start creating with AI" / "Create now", templates, banner de modelo novo. | Sem avaliações nem contagens no topo. | Cartões de template/efeitos; CTAs apontam para URLs com `need_login=true`. | "Displayed pricing is for reference only... sign in to see final pricing". Créditos diários grátis (FAQ). | Login antes de qualquer coisa. |
| 4 | **CapCut Templates (web)** capcut.com/templates | Grelha de 8 categorias + "Trending Templates", CTA "Try online for free". | Contagem por template (ex.: "1.5M", "670K"), sem legenda do que medem. | Cartões levam a páginas de template; "Try online" vai para login. | Sem preços na página. | Login para o editor. |
| 5 | **DreamFace** dreamfaceapp.com (só 100 mil caracteres lidos) | "Fast AI Generator at Your Fingertips", "Try on Web" / "Start Now", botões App Store/Google Play/APK. | "Loved by Millions Users", "20,000,000+", 4,9 nas lojas, críticas de utilizadores. | Secções por ferramenta; galeria não aparece no texto. | Sem preço visível; link "Pricing". | A página não diz. |
| 6 | **Remini (web)** app.remini.ai (remini.ai redireciona) | Praticamente só um botão "Upload" (foto e vídeo). Sem título. | Nenhuma. | O produto é o upload. | Nenhum preço/paywall visto (NÃO abri o fluxo). | A página não menciona registo; botão de upload direto. |
| 7 | **Picsart** picsart.com/pricing (só modelo de preço) | n/a (página de preços) | Só "Terms apply"; nenhum selo de garantia. | n/a | Pro 9,16 €/mês (anual) riscado de 15 €; Ultra 26,25 € riscado de 64 € "Intro price 50% off"; toggle "SAVE UP TO 60%"; slider de créditos. Sem teste grátis. Moeda mistura € e $ na mesma página. IVA não mencionado. | n/a |
| 8 | **Photoroom** photoroom.com/pricing (só modelo de preço) | n/a | Logos (Mercari, Decathlon, Netflix), SOC 2 só em Enterprise. | n/a | **IVA incluído** dito no FAQ; toggle mensal/anual "up to 88%"; trial em Pro/Max; reembolso até 1 semana; desktop só cartão, mobile via App Store/Google Play. | n/a |
| 9 | **Higgsfield** higgsfield.ai | Faixa "Up to 70% OFF plans", "Try Kling 4.5 for FREE", **contagem decrescente** "Sale ends in --h--m--s", Arena de modelos. | Ranking Arena; "40M+ users" só nos metadados. | Cartões de modelos. | Só "% OFF", sem preços. | A página não diz. |
| 10 | **DeepSwap** deepswap.ai (baixa confiança) | O texto devolvido foi "All-in-One AI Video Generator... Generate Now"; não nomeou DeepSwap. Pode ser redirecionamento ou outro conteúdo. | Estatísticas de capacidade (33 modelos), sem utilizadores. | Exemplos por ferramenta. | Link "View pricing". | A página não diz. |
| ref | **sacou.ai** (BR) — da pesquisa interna 02 [não reaberto] | Hero = caixa de prompt; custo em créditos no botão; fluxo "Trocar rosto · R$ 24,90" com preço no botão. | n/d | Pop-up de 20% OFF ao rolar. | Avulso fechado antes de plano. | Bloqueia no 1.º clique de template. |

**NÃO CONSEGUI ABRIR / FORA DO ÂMBITO:**
- **Pollo AI**: HTTP 403 (bloqueia automatizados).
- **Hypic**: `hypic.com` não resolve (DNS). Não testei domínio alternativo.
- **Wonder**: `wonder.app` é uma fintech de pagamentos (Pay and get paid). Não é o produto de IA que o briefing quer dizer; descartado.
- **Apps (Photo Dance, MagicMe, Hula, Mimic, Dance com Brainrot, YouCam)**: só vi resultados de pesquisa, não as fichas. Pelos resultados: preços em reais (Hula premium semanal R$ 39,90, Mimic PRO semanal R$ 24,90) e listagens em pt-BR. NÃO confirmado por mim abrir a ficha.
- **Apps PT/ES**: a pesquisa não encontrou nenhuma dirigida a Portugal nem que mencione MB WAY. Isto bate com a pesquisa interna 05. Não é prova de inexistência.
- **Remini paywall, Picsart/Remini app em telemóvel, Magic Hour/Viggle depois do clique**: não explorados (exigem conta).

## A.3 Padrões repetidos que SÃO melhor prática do nicho (só o que vi, 2 ou mais sítios)
1. **Template/ferramenta na 1.ª dobra, zero "saiba mais"** (Viggle, Magic Hour, CapCut, Remini). O MotionMe já faz isto.
2. **Os pósteres são pessoas reais, não gradientes** (Viggle: pessoas reais em cada poster, fundo em vídeo). O MotionMe mostra gradientes; é a maior diferença visual.
3. **Um único CTA sólido de alto contraste** (Viggle: pílula branca; Magic Hour: pílula índigo). Não repetem o CTA em 8 cartões.
4. **Prova social em números + logos + avaliações, sempre acima da dobra ou na 1.ª rolagem** (Viggle logos; Magic Hour 5,7M + Trustpilot ACIMA do título; DreamFace 20M + 4,9; CapCut contagem por template). Todos autodeclarados.
5. **Grátis para provar, preso por marca de água** (Viggle, Magic Hour) e créditos diários (Viggle, Dreamina, Magic Hour).
6. **Micro-linha de redução de risco junto ao CTA** ("Free to try · No card required", Magic Hour).
7. **Pacote avulso que não expira existe em 1 de 10** (Magic Hour); Viggle prende créditos comprados à subscrição. Para quem tem medo de subscrever, o MotionMe já está à frente.

**Anti-padrões (não copiar):** contagem decrescente de promoção (Higgsfield), preço "só para referência"/só após login (Dreamina), riscado falso e preço em duas moedas (Picsart), 5 ofertas ao mesmo tempo.

**Lacunas livres (nenhum dos 10 faz):** IVA incluído na dobra (só Photoroom no FAQ), MB WAY/Multibanco, "se falhar não paga" em português, preço por vídeo em euros visível antes do login.

## A.4 Nota A: 6/10
Justificação: +2 por haver 10 sites com dados concretos de preço e login; +2 por ter visto 2 em ecrã móvel; +2 por padrões recorrentes bem suportados. -2 por nenhum fluxo pós-login visto (atrito real até ao 1.º vídeo desconhecido para 8 de 10), -1 por WebFetch resumir (pode omitir elementos), -1 por falta de concorrente PT/ES verificado.

---

# B. AUDITORIA DO NOSSO DESIGN (protótipo)

## B.1 O que está certo (manter, não mexer)
- Preço em € com "IVA incluído", MB WAY primeiro, "Se falhar, não paga" junto ao CTA, sem urgência falsa, cookies com "Recusar" ao mesmo peso. É confiança que os 10 concorrentes quase não têm.
- Matriz de estados completa (a gerar, pronto, a expirar, expirado, falhou com estorno). Alvos de toque ≥ 44 px, `prefers-reduced-motion`, folhas com foco preso e Esc.
- Contraste do texto: secundário 8,24:1, terciário 5,69:1 (sobre #0C0B10), CTA âmbar com texto escuro 10,16:1 [CALC]. Tudo AA.
- Selo "Gerado por IA" visível; `lang="pt-PT"`.

## B.2 Medições no protótipo [MEDIDO]
| Medida | 375x812 | 1280x800 |
|---|---|---|
| Altura do cromo antes do conteúdo (faixa demo 50 + cabeçalho 61) | 111 px (a faixa demo desaparece no real: 61 px) | — |
| Hero (eyebrow 2 linhas + H1 3 linhas a 36 px + subtítulo 2 linhas) | 303 px (y 111 a 414) | H1 a 64 px, 206 px de altura |
| Chips | y 430 a 506 | y 444 a 520 |
| 1.º cartão | y 506 a 864 (358 px); o botão "Usar esta trend" fica em y 807 a 851, ATRÁS da barra de tabs (começa em y 747) | y 520 a 1049; botão em y 992, abaixo da dobra (800) |
| Zona de cartões visível sem rolar | ~241 px = 30% do ecrã | ~280 px |
| Banner de cookies na 1.ª visita | 130 px de altura (y 606 a 736), tapa metade da 1.ª linha de cartões | — |
| Ecrã Gerar: pré-visualização | 343x292 (NÃO é 9:16: largura 100% + max-height 36vh → fica quase quadrado; um vídeo 9:16 real será cortado ou terá barras) | — |
| Ecrã Gerar: caixa da foto | y 646 a 922; barra CTA fixa y 620 a 748 → **a caixa da foto fica tapada pela barra no 1.º ecrã** | — |
| Barras fixas no Gerar | barra CTA 128 + tabs 65 = 193 px (24% do ecrã); com cookies 323 px (40%) | — |
| Folha de compra | 747 px de altura (92% do ecrã), conteúdo 796 px > 746 (rola); botão "Pagar" em y 729 a 777 de 812. No Safari iOS (barra de URL) fica abaixo da dobra. | — |
| Overflow horizontal | nenhum (scrollWidth 375) | — |
Nota: o briefing (§14) diz que a foto ficou "visível sem scroll". A 375x812 medida, não está: fica atrás da barra. Com a faixa demo removida (-50 px) ainda só sobram ~24 px acima da barra.

Contagem de passos para um utilizador NOVO, sem moedas, do cartão ao vídeo a gerar [MEDIDO no código]: tocar trend (1) → carregar foto (2) → "Gerar" (3) → **folha 1 conta**: email, palavra-passe ≥ 12 caracteres, botão (4 a 6) → **folha 2 consentimento**: caixa + botão (7, 8) → **folha 3 compra**: escolher pacote (9, pré-selecionado Pro 21,99 €), método (MB WAY por defeito), telemóvel (10), caixa dos 14 dias (11), "Pagar" (12) → aprovar na app MB WAY (fora) → "Continuar" (13) → **tocar "Gerar" outra vez** (14) → só aí começa. **≈ 14 interações, 3 folhas, 4 "sins" obrigatórios** e o primeiro resultado visto é minutos depois. O briefing prometia "3 toques"; isso só vale para quem já tem conta e saldo.

## B.3 Lista priorizada

### CRÍTICO

**B-C1. Nenhuma prova do resultado nem prova social.** [MEDIDO] Cartões = gradientes com brilho; "Como funciona" = texto. O visitante frio nunca vê "foto → vídeo". Viggle mostra pessoas reais; Magic Hour põe a prova antes do título [VISTO].
- Alteração: (a) substituir gradientes por vídeos reais em loop 3–4 s, mudos, com `poster` WebP; (b) no 1.º e 2.º cartão, par "foto → vídeo" (miniatura redonda 40 px da foto de origem, canto inferior esquerdo, borda 2 px #F4F3F8); (c) faixa de 3 exemplos reais logo abaixo da grelha: "Foto → Vídeo" 3 pares. As caras só de modelos com consentimento escrito; nunca stock a fingir cliente.
- Prova social: só números REAIS. Até ter 100+ vídeos gerados, não mostrar contagem. Alternativas verdadeiras hoje: "Pagamento por MB WAY", "Se falhar, não paga", "IVA incluído". Quando houver dados, mostrar "N vídeos feitos esta semana" (≥ 3 dígitos) acima do H1, ao estilo Magic Hour.
- Impacto [ESTIMATIVA, direção certa, magnitude desconhecida]: é a maior alavanca do topo do funil (visitante→clica trend). Métrica: % de visitantes que tocam numa trend.

**B-C2. Ecrã Gerar: a ação principal (foto) está escondida.** [MEDIDO] Caixa da foto atrás da barra CTA; pré-visualização deformada (343x292).
- Alteração (≤ 859 px): `.gen{gap:16px;padding:12px 0}`; pôr pré-visualização e título lado a lado: `.gen > div:first-child{display:none}` e dentro de `.steps` um cabeçalho `display:grid;grid-template-columns:90px 1fr;gap:16px;align-items:center` com a miniatura `width:90px;height:160px;aspect-ratio:9/16;border-radius:12px` e à direita o H1 a 24 px + "8 segundos · só precisa de uma foto". A caixa da foto passa a começar em ~y 244 (sem faixa demo). Esconder a barra de tabs neste ecrã. Barra CTA só aparece depois de haver foto. Ver itens 1 a 3 da lista final.
- Impacto: [HIPÓTESE] sobe a % de quem carrega foto depois de abrir a trend; é o passo de ativação do briefing.

**B-C3. Fricção: conta antes de ver qualquer resultado, 3 folhas seguidas, palavra-passe de 12 caracteres.** [MEDIDO] ≈ 14 interações (B.2). O pico de atrito (palavra-passe em teclado de telemóvel) cai no pico de impulso. Estratégia na secção C.0 e experiência T1/T2.
- Alteração já no front (sem backend): mostrar/esconder palavra-passe, validação ao escrever (item 14 da lista). Alteração estrutural (precisa de backend): login por email + código/link, sem palavra-passe; fundir conta+consentimento numa folha (revisão jurídica).
- Impacto: [HIPÓTESE] maior fuga do funil depois do upload da foto.

**B-C4. Etiqueta "MAIS ESCOLHIDO" sem dados.** [MEDIDO no código] O produto ainda não tem compras; a etiqueta é prova social inventada. Quebra o próprio princípio do briefing ("nunca inventada") e é risco de prática comercial enganosa.
- Alteração: "MELHOR VALOR" (é verdade: 1,32 €/vídeo vs 1,50 €). Zero custo.

### ALTO

**B-A1. Primeira dobra mobile gasta 303 px em título e deixa 0 CTAs.** [MEDIDO] Eyebrow de 2 linhas redundante + H1 de 3 linhas (a 3.ª linha repete a grelha) + subtítulo de 2 linhas. O 1.º botão está atrás da barra. Cookies tapam o resto.
- Alteração: eyebrow fora. H1 2 linhas: "Envie uma foto." + `<em>Já está a dançar.</em>`; `font-size:clamp(30px,8.5vw,56px);font-weight:700;line-height:1.08;letter-spacing:-.025em`. Subtítulo 1 linha, 14 px, `--tx2`: "≈ 1,50 € por vídeo · MB WAY · Se falhar, não paga". `.hero{padding:16px 0 0}`. Chips `padding:12px 0`. Resultado esperado: cartões começam em y ≈ 244 e a 1.ª linha (304 px) cabe inteira antes da barra (y 747) [CALC, a confirmar no browser].
- Cookies: `.cookie{padding:10px 12px;font-size:13px}` + texto "Cookies essenciais. Medição só com a sua escolha." em 1 linha; botões lado a lado 44 px; altura alvo ≤ 76 px.

**B-A2. Preço em "moedas" para quem nunca viu uma moeda.** [MEDIDO] CTA "Gerar vídeo · 30 moedas"; cabeçalho anónimo mostra "Moedas" com ponto âmbar (sem sentido para quem não tem conta); folha "Faltam 20 moedas".
- Alteração: sem conta ou sem saldo, o CTA mostra euros: "Gerar vídeo · ≈ 1,50 €" (fórmula: `eur(round(PACKS[0].cents/(PACKS[0].coins/cost)))` → 1,50 € para 30 moedas). Com saldo suficiente: "Gerar vídeo · 30 moedas". Cabeçalho anónimo: botão "Entrar" em vez do pill "Moedas". Folha de compra: título "Falta saldo para este vídeo" em vez de "Faltam 20 moedas"; pacotes escritos em vídeos ("3 vídeos", "16 vídeos", "43 vídeos") com moedas em letra pequena.
- Impacto: [HIPÓTESE] menos hesitação no CTA; testar em T4.

**B-A3. 8 botões âmbar iguais.** [MEDIDO] A grelha tem 8 "Usar esta trend" a #FFB020 com sombra. O briefing diz "âmbar só para a ação principal". Dilui a hierarquia e é a maior fonte de "peso" visual.
- Alteração: cartão inteiro é a ligação (`<a>`), sem botão; título sobre scrim. Ver B.4 e item 5.

**B-A4. CTA "Adicione a sua foto" desativado e inerte.** [MEDIDO] Texto #8B87A3 sobre #2A2838 = 4,18:1 [CALC]; tocar não faz nada. É a instrução mais importante da página no estilo mais apagado.
- Alteração: dentro da caixa da foto, botão âmbar "Escolher foto" que abre o seletor; a barra CTA fixa só existe depois de haver foto. Item 3.

**B-A5. Sem "Entrar" no mobile.** [MEDIDO no código] `#login-btn` tem `hide-m` (≤ 720 px). Quem já tem conta só chega ao login ao tentar gerar, e a folha diz "Criar conta". Prejudica recompra D7.
- Alteração: "Entrar" visível no cabeçalho móvel quando anónimo (`min-height:44px`); folha com 2 separadores "Criar conta | Entrar".

**B-A6. Contas do pacote inconsistentes e saldo morto.** [CALC] 100 moedas = 3 vídeos + 10 de resto. O cartão diz "≈ 3 vídeos · 1,50 € por vídeo" (3 × 1,50 = 4,50 ≠ 4,99). Depois de 3 vídeos, o utilizador tem 10 moedas e "Faltam 20 moedas · comprar": obriga a comprar outro pacote de 4,99 € por 20 moedas. Pro: 16 vídeos + 20 de resto; Max: 43 + 10.
- Alteração já: escrever "3 vídeos" (exato, `floor`) e "100 moedas · ≈ 1,50 € por vídeo". Estrutural (decisão do fundador): pacotes em múltiplos de 30 (90/510/1290) ou preço por "vídeos". Teste T4.

**B-A7. Estado perdido depois do MB WAY ou do Stripe.** [HIPÓTESE com base no código] A foto está só em memória (`S.photo`). O briefing promete "volta à mesma tela com foto e trend intactas". Ao sair para a app MB WAY, ou ao redirecionar para o Stripe, os navegadores internos do Instagram/TikTok podem recarregar a página e perder tudo: o utilizador paga e volta a um ecrã vazio.
- Alteração: guardar rascunho (trend na URL, foto reduzida em `sessionStorage`, opções) antes de abrir login/compra; restaurar ao carregar. Reduzir a foto no cliente (lado longo ≤ 1600 px, JPEG 0,85 ≈ centenas de KB) também acelera o envio em 4G e remove o EXIF (a localização) antes de enviar. Item 13.

**B-A8. Wallets em falta.** O briefing só tem MB WAY, cartão (redireciona ao Stripe), Multibanco. Apple Pay / Google Pay (1 toque, sem teclado) não aparecem. [HIPÓTESE] Em iOS e Android são o caminho com menos digitação; nota: alguns navegadores internos não suportam Apple Pay; testar nos browsers do Instagram e do TikTok antes de prometer. Teste T6.

**B-A9. Privacidade da foto dita tarde.** [MEDIDO] Junto à caixa da foto só há "Removemos a localização da foto" (13 px, terciário). A informação de que a foto vai para um fornecedor de IA possivelmente fora do EEE só aparece na folha de consentimento, depois do clique em Gerar. É a frase que mais pesa em confiança num produto de caras e aparece tarde.
- Alteração: sob a caixa, 14 px `--tx2`, com ícone de cadeado 16 px: "A foto só serve para este vídeo. É enviada a um fornecedor de IA e pode pedir o apagamento quando quiser." Só prometer o que o backend faz (apagar a foto original: confirmar prazo antes de escrever números). Revisão jurídica do texto.

**B-A10. Depois de gerar, vai para uma grelha; sem "momento uau", sem partilha, sem 2.º vídeo.** [MEDIDO] `startJob` faz `go('/videos')`; "Partilhar" é um toast "disponível na versão real". Para o ciclo viral e para o D7 é o ecrã mais importante.
- Alteração (próxima iteração): ecrã de espera dedicado com a trend a tocar, etapas, "Avisamos por email para {email}" e carrossel "Enquanto espera: próxima trend" (sem custo ainda, leva ao 2.º vídeo). Quando pronto: o vídeo em grande, 2 botões: "Partilhar" (Web Share API com ficheiro) e "Descarregar", depois "Fazer outro com a mesma foto". Teste T8.

**B-A11. Google Fonts por CDN.** [MEDIDO no código] 2 famílias, 5 pesos, bloqueia o render e faz o telemóvel falar com os servidores da Google antes de qualquer consentimento (risco RGPD: um tribunal alemão em 2022 condenou um site por isto; confirmar com o jurídico). O briefing diz "cookies essenciais".
- Alteração: self-host, subset latin, WOFF2, `font-display:swap`, 1 ficheiro variável de Plus Jakarta Sans (400–800) + `<link rel="preload" as="font" crossorigin>`. A serifa itálica só serve para 2 palavras: substituir por Plus Jakarta 700 itálico ou self-host. Item 15.

### MÉDIO

**B-M1. Peso visual** (secção B.4).

**B-M2. "Como funciona" ocupa 3 caixas de ~160 px.** Em mobile são ~500 px de rolagem para dizer o que o título e a grelha já dizem. Alteração: 1 linha com 3 itens `display:grid;grid-template-columns:repeat(3,1fr)`: ícone 24 px + "Escolha", "Envie a foto", "Receba o vídeo", sem caixa, sem número em círculo; 64 px de altura.

**B-M3. Folha de compra longa.** [MEDIDO] Pagar em y 729 a 777, rola. Alteração: depois de escolhida, mostrar só o pacote selecionado + "Alterar" (os outros ficam num `<details>`); métodos em separadores de 44 px (já); `.sheet{padding:20px 16px}`; botão "Pagar" em barra fixa dentro da folha (`position:sticky;bottom:0`).

**B-M4. Contraste e bordas.** [CALC] `.tag.top` texto branco 11 px sobre #7C5CFF = 4,35:1 (falha AA para texto pequeno) → #6642F0 = 5,83:1. Bordas de campos e da caixa da foto `#4A4760` sobre `#0C0B10` = 2,20:1 (WCAG 1.4.11 pede 3:1 para identificar controlos) → `#6E6A87` = 3,80:1. Texto de apoio "Se falhar, não paga" a 13 px terciário (5,69:1, passa mas é a frase de confiança mais importante) → 14 px `--tx2` (8,24:1).

**B-M5. Microcopy pt-PT com brasileirismos** (lista na secção B.5).

**B-M6. Cookies na 1.ª visita ocupam 130 px.** Ver B-A1.

**B-M7. Espera sem tempo.** Etapas honestas (bom), mas nenhuma frase de duração. [HIPÓTESE] A espera sem expectativa é o maior motivo de abandono em apps de geração; quando houver tempo medido do fornecedor, "Costuma demorar ~N min" (só com N medido). Até lá: "Pode demorar alguns minutos. Pode sair, avisamos por email."

### BAIXO
- **B-B1. Registo de voz.** "O seu/a sua" (formal) vs "tu". [HIPÓTESE] O público TikTok/Instagram (maioria jovem) pode achar "o seu" distante; sem dados. Testar em usabilidade (T2 inclui 2 pessoas por variante). Não mudar sem teste.
- **B-B2. "Trends" vs "Tendências".** Manter "trends" (é a palavra do TikTok); verificar em teste com 45+.
- **B-B3. Shimmer permanente nos cartões** (`.thumb::before` com animação infinita em 8 cartões) parece "a carregar" e gasta bateria; com vídeo real desaparece. `backdrop-filter` em 8 botões play e nos chips `.ai`/`.dur`: usar `rgba(0,0,0,.55)` sólido.
- **B-B4. Rodapé:** "Preços" leva a `#/`, Termos/Privacidade também (só protótipo). No real, o Livro de Reclamações Eletrónico tem de ter ligação real.
- **B-B5. Demo:** botão "Modo demo" sobrepõe o cabeçalho e as etiquetas dos cartões a 375 px; apenas protótipo, não levar para `web\`.
- **B-B6. Duplicação no Gerar:** o título aparece na pré-visualização e no H1.

## B.4 O que "pesa" e como tirar peso sem tirar confiança
O fundador disse "tirar um pouco de... não sei". É isto, por ordem de peso:

| # | Causa [MEDIDO] | Alteração exata | Mantém a confiança porque... |
|---|---|---|---|
| 1 | 8 botões âmbar com sombra `0 8px 24px rgba(255,176,32,.25)` | Remover o botão dos cartões; cartão = ligação. Sombra do CTA único: `0 4px 12px rgba(255,176,32,.18)` | O âmbar passa a significar só "pagar/gerar" (princípio do briefing) |
| 2 | Cada cartão com 5 sobreposições (etiqueta, "IA", play, título 22 px/800, duração) e brilho permanente | Ficar com 3: "IA" (14 px, `rgba(0,0,0,.55)`), etiqueta (só TOP/NOVO), título 16 px/700. Remover play central e duração; `.thumb::before{display:none}` fora do skeleton; scrim `linear-gradient(to top,rgba(12,11,16,.78),transparent 55%)` | O selo "IA" legal fica |
| 3 | Título 800, 64 px, 3 linhas (desktop 206 px de altura) | 700, `clamp(30px,8.5vw,56px)`, 2 linhas | Sem perda |
| 4 | Caixas dentro de caixas: `.box` com borda + círculo numerado + caixa da foto tracejada dentro; `.step`, `.pack`, `details` todos com borda 1–2 px e raio 16 | `.box,.step{border:0;background:var(--n900);padding:16px}`; remover `h3 b` (círculos 28 px) e deixar rótulos de 14 px/600 `--tx2` ("1 A sua foto" → "A sua foto"); manter só a caixa tracejada da foto | A estrutura continua; a confiança está no texto |
| 5 | 3 barras fixas: tabs 65 + CTA 128 + cookies 130 = 323 px (40% do ecrã) | Esconder tabs no Gerar; barra CTA só com foto e com ≤ 96 px (`padding:8px 0`, linha de saldo e confiança numa só); cookies ≤ 76 px | A frase "Se falhar, não paga" continua na barra |
| 6 | Zero ar: secções `padding-top:56px`, rodapé 72 px, tudo em #0C0B10/#15141C | Não mudar o tema (todos os concorrentes lidos são escuros, exceto Magic Hour que é roxo claro). Dar energia com CONTEÚDO em movimento (vídeos reais), não com cromo. Ritmo: `section.blk{padding-top:40px}`, `footer{margin-top:48px}` | — |

Energia sem peso: vídeos reais com loop a tocar na grelha (só os visíveis; 1 a 2 em simultâneo no telemóvel, como diz o briefing), chips violeta (`#6642F0`) a 150 ms, e o âmbar guardado para um único gesto por ecrã. [HIPÓTESE] Testar também um fundo ligeiramente mais claro (`#15141C`) com cartões `#1D1B27` sem borda (T2, variante 3).

## B.5 Microcopy pt-PT (a corrigir)
| Hoje | Problema | Proposta |
|---|---|---|
| "Mande uma foto" | brasileirismo; o resto do ecrã usa "Envie" | "Envie uma foto" |
| "Baixar" (botões, "Expira em N dias · baixar agora") | brasileirismo | "Descarregar" ("Expira em 5 dias · descarregar agora") |
| "Meus vídeos" | em pt-PT o possessivo leva artigo | "Os meus vídeos" (tabs: "Vídeos") |
| "Não deu certo." | idiomatismo do Brasil | "Não correu bem. Devolvemos 30 moedas." |
| "Aprove em até 4 minutos" | "em até" é do Brasil | "Tem 4 minutos para aprovar." |
| "pedir-lhe-emos que aceite" (FAQ) | mesóclise pesada, contradiz o tom leve | "vamos pedir-lhe que aceite" |
| "Toque ou arraste" | arrastar não existe no telemóvel | "Toque para escolher uma foto" (arrastar só em desktop) |
| "Fica em 'Meus vídeos'" | idem | "Fica em 'Os meus vídeos'" |
| "Faltam 20 moedas · comprar" | unidade abstrata | "Falta saldo · ver pacotes" (com euros no CTA do ecrã Gerar) |
Já está bem: "Já está a dançar", "Passadeira vermelha", "Telemóvel", "Palavra-passe", "Partilhar", "livre resolução".

## B.6 Nota B: 5,5/10
Justificação por dimensão (0 a 10): confiança/legal/preço honesto **8**; estados e acessibilidade **8**; hierarquia visual **5** (8 CTAs iguais); primeira dobra **4**; prova (resultado e social) **2**; fricção do fluxo **4** (14 interações, conta antes do resultado); microcopy **6**; peso/energia **5**. Média simples ≈ 5,5. Acima de 7 quando B-C1 a B-C4 e B-A1/B-A4 estiverem resolvidos.

---

# C. PLANO DE EXPERIÊNCIAS

## C.0 A decisão estratégica: 1 grátis vs conta antes vs pagar por vídeo

**As contas** [CALC; pressupostos: IVA 23% (continente), custo por vídeo 0,65 a 1,00 € do briefing, taxas de pagamento ainda por confirmar e NÃO incluídas, "breakage" de moedas não usadas NÃO incluído]:

| Pacote | Preço c/ IVA | Por vídeo (30 moedas) c/ IVA | Por vídeo s/ IVA | Margem bruta por vídeo (custo 1,00 → 0,65) |
|---|---|---|---|---|
| Starter 100 moedas | 4,99 € | 1,50 € | 1,22 € | 0,22 a 0,57 € |
| Pro 500 | 21,99 € | 1,32 € | 1,07 € | 0,07 a 0,42 € |
| Max 1300 | 54,99 € | 1,27 € | 1,03 € | 0,03 a 0,38 € |

- Conclusão que o fundador tem de ver: a margem por vídeo é fina e pode ser ~0 no pacote maior. Isto antecede qualquer decisão de oferecer grátis. [Preço e custo estão fora do design, mas decidem a estratégia.]
- **1 vídeo completo grátis custa 0,65 a 1,00 €.** Ponto de equilíbrio: o contributo do 1.º pacote Starter (3 vídeos realizados: 4,06 € sem IVA menos 3 × custo) é de 1,06 a 2,11 €. Para pagar um grátis de 0,80 €, 38% a 75% dos que o recebem teriam de comprar logo [CALC]. Sem dados, assumir que é implausível.
- Abuso: contas descartáveis, vários dispositivos, scripts. Cada grátis é dinheiro real.

| Opção | Prós | Contras | Veredicto |
|---|---|---|---|
| **A. 1 vídeo completo grátis** | Máxima prova; melhor para viralizar | 0,65–1,00 € cada; abuso; ponto de equilíbrio 38–75% | **Não.** Só como lote pequeno de teste com teto (ver abaixo) |
| **B. Conta antes de gerar (hoje)** | Zero custo de aquisição de utilizador; recolhe email | Fricção máxima no pico de intenção; password 12 | **Manter só como fallback;** reduzir a fricção (email+código, sem password) |
| **C. Pagar por vídeo, sem moedas** (ex.: 1 vídeo por MB WAY, preço único) | Sem abstração "moeda"; compra de impulso; sem pacote de 21,99 € | Menos LTV por cliente; preço único tem de cobrir custo (1,99 € → 1,62 € s/IVA, margem 0,62–0,97 € antes de taxas) | **Testar contra B** (T1, braço C); manter moedas como pacote para quem volta |
| **D. Pré-visualização barata sem conta** (recomendada) | Mostra o resultado antes de pedir conta ou dinheiro; custo controlável; abuso limitado | Depende do fornecedor conseguir prévia barata; prévia ≠ vídeo final (expectativa) | **Recomendada** como braço B de T1 |

**Desenho recomendado (a validar):**
1. Trend → foto (sem conta, sem moedas).
2. "Ver prévia grátis": imagem animada de 2–3 s em baixa resolução, com marca de água MotionMe e rótulo "Prévia · o vídeo completo tem mais qualidade". Custo-alvo **≤ 0,10 €** [HIPÓTESE; confirmar com fornecedor, o briefing não tem esse custo]. Se o fornecedor não conseguir, cair em C (pagar por vídeo sem conta, só email).
3. Sobre a prévia: "Obter o vídeo completo · ≈ 1,50 €". Só aqui abre conta (email + código) e pagamento, na mesma folha.
4. Controlo de abuso: 1 prévia por dispositivo/IP/24 h, limite global diário com **corte automático**, Cloudflare Turnstile no pedido, aviso de que a prévia é rejeitada se a foto não tiver rosto.
5. Lote de teste do grátis completo (braço opcional): teto de 100 € (≈ 100 a 150 vídeos); **ação VALIDAÇÃO HUMANA**: gasto de fundador, não automático.

## C.1 Os 8 testes, ordenados por impacto

Amostras: para detetar uma subida de ~50% relativa com 80% de poder e α=0,05 (duas caudas, proporções) [CALC]: base 3% → 4,5%: **~2 500 por braço**; base 10% → 15%: **~690 por braço**; base 30% → 40%: **~360 por braço**; base 50% → 65%: **~170 por braço**. As bases abaixo são [HIPÓTESE], não dados.
Realismo: com tráfego pago pequeno (a empresa reinveste em pequenos orçamentos), só os testes 2, 3 e 4 chegam a significância; os restantes correm primeiro como **usabilidade qualitativa (5 a 8 pessoas em Portugal, telemóvel, "faça um vídeo seu a dançar")** e viram teste A/B quando houver volume. Qualquer gasto em anúncios é **VALIDAÇÃO HUMANA**.

| # | Teste | Hipótese | Variantes | Métrica primária (secundárias) | Amostra mínima |
|---|---|---|---|---|---|
| **T1** | Estratégia do 1.º vídeo (C.0) | Mostrar um resultado barato antes de pedir conta/dinheiro (ou pagar sem conta) aumenta compra por quem carregou foto, sem custo por compra superior ao atual | A = hoje (conta+consent+compra). B = prévia barata sem conta, conta+pagamento só para o completo. C = pagar por vídeo (preço único, só email, sem moedas) | Compras por utilizador que carregou foto (custo variável por comprador = custo das prévias ÷ compradores; taxa de abuso; % que pede 2.º vídeo) | Estatística: ~2 500 uploaders por braço (base 3%→4,5%) = ~7 500 no total, fora de alcance agora. **Agora:** 8 sessões de usabilidade por braço (24) + lote com teto de custo para medir a taxa de compra da prévia. Pré-requisito: cotação do fornecedor para prévia. |
| **T2** | Conta sem palavra-passe | Email + código (ou link) em vez de palavra-passe ≥ 12 reduz abandono na folha de conta | A = email+password 12 (hoje). B = email+código de 6 dígitos. C = B + consentimento fundido na mesma folha (jurídico OK) | % que conclui a folha, de quem a abre (tempo até ao fim, % email válido) | ~170 aberturas da folha por braço (base 50%→65%). Chega-se rápido se T1 braço A tiver tráfego. Precisa de backend. |
| **T3** | Preço em euros e em vídeos | Mostrar "≈ 1,50 €" no CTA e pacotes em "vídeos" reduz a hesitação face a "30 moedas" | A = "Gerar vídeo · 30 moedas". B = "Gerar vídeo · ≈ 1,50 €". C = B + pacotes "3 / 16 / 43 vídeos" | % que toca "Gerar" depois de carregar a foto; % que abre a folha e paga | ~690 por braço (base 10%→15%). Qualitativo antes: perguntar "quanto acha que custa?" (teste de 5 segundos). |
| **T4** | 1.ª dobra e leveza | Hero de 2 linhas + cartões sem botão + sem brilho levam mais gente a tocar numa trend e a rolar menos para decidir | A = hoje. B = hero compacto, cartão = ligação, scrim, sem brilho. C = B + fundo `#15141C` e cartões sem borda | % de visitantes que tocam numa trend (profundidade de scroll, tempo até ao 1.º toque, teste de 5 segundos "o que isto faz? leve ou pesado?") | ~360 visitantes por braço (base 30%→40%) = ~1 100 sessões. Viável com tráfego pago pequeno. Mais 20 pessoas num teste de preferência de 5 segundos. |
| **T5** | Prova real | Vídeos reais e pares foto→vídeo na grelha e uma faixa "Antes → Depois" aumentam o toque na trend; "N vídeos esta semana" só quando real | A = gradientes (hoje). B = vídeos reais. C = B + faixa "Antes/Depois" + selo "Pagamento MB WAY / Se falhar não paga" | % que toca numa trend; % que carrega foto | ~360 por braço. Pré-requisito: conteúdo real com consentimento. Pode correr junto com T4 (fatorial 2x2 só com mais volume). |
| **T6** | Pagamento | Wallets (Apple Pay/Google Pay) como 1.º método em iOS/Android e estado guardado no regresso do MB WAY aumentam a conclusão do pagamento | A = MB WAY, Cartão, Multibanco (hoje). B = wallet primeiro quando disponível, depois MB WAY. C = A com rascunho persistido (item 13) | % que inicia pagamento e conclui (diagnóstico: % que volta do MB WAY com estado intacto; % que aprova em 4 min) | ~690 inícios de pagamento por braço é muito; começar por **diagnóstico** (instrumentar eventos nos primeiros 100 pagamentos) e testes manuais em iOS Safari e nos browsers do Instagram e TikTok. |
| **T7** | Folha de pacotes | Pré-selecionar Starter (cobre a falta) e "Melhor valor" em vez de Pro pré-selecionado muda a conversão e o ticket médio | A = Pro pré-selecionado "mais escolhido" (hoje, a rever B-C4). B = Starter pré-selecionado, "Melhor valor" no Pro. C = só mostrar o pacote que cobre a falta + "Ver outros pacotes" | Conversão da folha e **receita por visitante** (ticket médio, % que escolhe outro pacote) | Para receita por comprador, ≥ 300 compras por braço: adiar. Agora: usabilidade (5 pessoas) e instrumentar. |
| **T8** | Espera → partilha → 2.º vídeo | Um ecrã de espera dedicado com próxima trend e um "momento uau" com Partilhar+Descarregar aumentam o 2.º vídeo em 7 dias | A = lista "Meus vídeos" (hoje). B = ecrã de espera + resultado em ecrã inteiro + "Fazer outro com a mesma foto" | % que gera 2.º vídeo em 7 dias (D7), % que partilha, % que descarrega | Requer ≥ ~350 primeiros vídeos por braço: só depois do lançamento. Antes: 5 entrevistas após o 1.º vídeo. |

Ordem de execução sugerida: T4+T5 (visual, mais barato), T3 (copy), T1/T2 (exigem fornecedor e backend), T6, T7, T8.

## C.2 Nota C: 7/10
Justificação: +3 por ordenar por impacto e ligar cada teste a uma métrica de funil do briefing; +2 por trazer a decisão estratégica com contas e um teto de custo; +2 por indicar amostras honestas. -3 porque, com o tráfego provável, T1, T6, T7 e T8 não atingem significância tão cedo; dependem de backend (T2), fornecedor (T1) e conteúdo real (T5).

---

# MUDANÇAS PARA APLICAR JÁ NO FRONT

Cada item é implementável em menos de 1 hora a partir do protótipo (`web\` não foi tocado). Valores exatos; verificar a 375x812 e 1280x800.

1. **Ecrã Gerar, mobile: foto visível sem rolar.** `@media(max-width:859px){.gen{gap:16px;padding:12px 0}.stage{width:90px;height:160px;max-height:none;aspect-ratio:9/16;margin:0;border-radius:12px}.stage .big{display:none}}` e pôr `.stage` ao lado do título num grid `grid-template-columns:90px 1fr;gap:16px;align-items:center`; H1 a 24 px. Aceitação: caixa da foto com topo ≤ y 260 sem a faixa demo, a 375x812.
2. **Esconder a barra de tabs nos ecrãs de tarefa.** Em `updateChrome`: `document.body.classList.toggle('flow',r.startsWith('/t/'))`; CSS `body.flow .tabbar{display:none}` e `body.flow .cta-bar{bottom:env(safe-area-inset-bottom,0)}` (no mobile hoje `bottom:calc(64px + env(safe-area-inset-bottom))`). Liberta 65 px.
3. **Botão de foto em vez de CTA desativado.** Sem foto: dentro de `.drop` um `<span class="btn cta">Escolher foto</span>` e `genButton` devolve `''` (sem barra). Com foto: barra com "Gerar vídeo · …". `.cta-bar{padding:8px 0 calc(8px + env(safe-area-inset-bottom))}.cta-bar .row{margin-bottom:6px}.trust{margin-top:6px;font-size:14px;color:var(--tx2)}` → barra ≤ 96 px.
4. **Hero compacto.** Remover o `<p class="eyebrow">`. H1: `Envie uma foto.<br><em>Já está a dançar.</em>`; `.display{font-size:clamp(30px,8.5vw,56px);font-weight:700;line-height:1.08;letter-spacing:-.025em}`. Subtítulo 1 linha, `font-size:14px;color:var(--tx2)`: "≈ 1,50 € por vídeo · MB WAY · Se falhar, não paga" (se partir a 375 px, cortar "MB WAY ·"). `.hero{padding:16px 0 0}`, `.chips{padding:12px 0}`. Aceitação: topo do 1.º cartão ≤ y 250 (sem faixa demo).
5. **Cartão = ligação, sem botão âmbar.** `<a class="card" href="#/t/${t.id}" aria-label="Usar a trend ${title}">`; remover `.meta`/botão; remover `.play` e `.dur`; `.thumb::before{display:none}` (brilho só em `.skel`); `.thumb::after{content:"";position:absolute;inset:auto 0 0 0;height:55%;background:linear-gradient(to top,rgba(12,11,16,.78),transparent)}`; `.thumb .big{font-size:16px;font-weight:700;left:10px;right:10px;bottom:10px;z-index:1}`; `.ai,.dur{backdrop-filter:none;background:rgba(0,0,0,.6)}`. Cartão passa de 358 a ~304 px de altura a 375 px.
6. **Cabeçalho móvel.** Anónimo: esconder `#balance`, mostrar "Entrar" (remover `hide-m` de `#login-btn`, `min-height:44px`). Com conta: pill do saldo como hoje. Login com 2 separadores "Criar conta | Entrar" na mesma folha.
7. **"MAIS ESCOLHIDO" → "MELHOR VALOR"** em `packCard`. (Compliance; sem dados de compra não pode haver "mais escolhido".)
8. **Pacotes em vídeos, sem contas incoerentes.** Linha 1: `${Math.floor(coins/COST_BASE)} vídeos` (3 / 16 / 43) a 18 px/700 em `--tx`; linha 2 (14 px, `--tx2`): `${coins} moedas · ≈ ${per} por vídeo`. Título da folha quando falta saldo: "Falta saldo para este vídeo".
9. **CTA com euros quando não há saldo.** Em `genButton`: sem conta ou `S.balance<cost` → `Gerar vídeo · ≈ ${eur(Math.round(PACKS[0].cents/(PACKS[0].coins/cost)))}` (30 moedas → "≈ 1,50 €"); com saldo → "Gerar vídeo · N moedas". Linha da barra: "O seu saldo: N moedas" só com conta.
10. **Continuar a gerar depois de pagar.** `buySheet(cost-S.balance, attemptGenerate)` e botão final "Gerar o meu vídeo · 30 moedas" (em vez de "Continuar" + toast "Toque em gerar"). Poupa 1 toque e evita o estado perdido.
11. **Contraste e bordas** [CALC]: `.tag.top{background:var(--v600)}` (5,83:1 em vez de 4,35:1); `.field{border:1px solid var(--n500)}`; `.drop{border:2px dashed var(--n500)}` (3,80:1 em vez de 2,20:1).
12. **Copy pt-PT** (tabela B.5): "Envie", "Descarregar" (todos os `data-dl`, `badge.warn`), "Os meus vídeos" (H1) / "Vídeos" (tabs), "Não correu bem.", "Tem 4 minutos para aprovar.", "vamos pedir-lhe que aceite", "Toque para escolher uma foto".
13. **Rascunho persistido + foto reduzida.** Em `takeFile`: desenhar a imagem num `<canvas>` com lado longo ≤ 1600 px, `toDataURL('image/jpeg',0.85)` (remove EXIF/localização); guardar `{tplId,photo,opts}` em `sessionStorage` dentro de `try/catch` (quota); restaurar em `render()` se a chave existir. Antes de abrir login/compra, gravar.
14. **Folha de conta mais leve.** Botão "Mostrar" na palavra-passe (`min-height:44px`, alterna `type`), validação ao escrever (contador "9/12"), `autocapitalize="none" autocorrect="off" enterkeyhint="next"` no email, `enterkeyhint="done"` na palavra-passe. Linha de ajuda: "12 ou mais caracteres. Dica: 3 palavras juntas."
15. **Fontes self-host + cookies compactos.** Remover os `<link>` do Google Fonts; `@font-face` WOFF2 latin de Plus Jakarta Sans (variável 400–800), `font-display:swap`, `<link rel="preload" as="font" type="font/woff2" crossorigin>`; serifa só se self-host. `.cookie{padding:10px 12px;font-size:13px}` com texto "Cookies essenciais. Medição só com a sua escolha." (≤ 76 px de altura, botões 44 px lado a lado, "Recusar" e "Aceitar" com o mesmo estilo).

**Fora desta lista (exigem decisão ou backend):** pré-visualização barata sem conta (C.0), login por email+código, consentimento fundido na conta (jurídico), pacotes em múltiplos de 30 ou preço por vídeo (fundador), Apple Pay/Google Pay (Stripe), ecrã de espera e partilha (próxima iteração), vídeos reais e prova social (conteúdo).

## Pendências para o fundador [VALIDAÇÃO HUMANA onde há dinheiro]
- Aprovar teto do lote de teste do grátis completo (proposta: 100 €) e qualquer gasto de anúncios para T3 a T5.
- Confirmar taxas de pagamento (MB WAY, cartão, Multibanco) e IVA aplicável: a margem calculada acima é bruta e sem taxas.
- Confirmar custo de uma prévia barata com o fornecedor.
- Rever com o jurídico: consentimento fundido, frase de privacidade junto à foto, marca de água de prévia.
