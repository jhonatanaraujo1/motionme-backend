# 09 — Trends originais e roteiros para gerar no Higgsfield (17 dez 2026)

Origem: 6 frentes de pesquisa em paralelo (dança, moda, cinema/romance/surreal, Portugal/sazonal, humor/roteiro, crescimento nas redes), cruzadas e filtradas. **Nada foi gerado e nada foi gasto.** Os prompts estão em inglês porque são para colar no Higgsfield; o resto está em pt-PT.

## 0. Leitura honesta (ler primeiro)

1. **Prova de viralidade: fraca em tudo.** As fontes são blogs de fornecedores (Opus, Kapwing, MakeViral, Picsart, Media.io...) sem visualizações verificáveis, mais alguns dados independentes de formatos reais (não de versões IA). Nenhuma ideia tem prova independente de desempenho em Portugal. Os GO assentam em encaixe técnico, baixo custo de teste e risco legal baixo — não em dados de audiência. O teste real é publicar e medir.
2. **O campo "roteiro" do MotionMe cobra mas não produz fala** (verificado no código): `GenerationService.kt:107` passa o `script` ao `ProviderRequest`, mas `FalVideoProvider.kt` só envia o `sceneryPrompt`, e ambos os modos descartam o áudio. Quem escolhe roteiro paga 80 moedas em vez de 65 e recebe vídeo mudo. Decisão do fundador antes de vender roteiro (ver secção 1).
3. **Swap e Motion Control: comportamento por testar.** Não se sabe se o PixVerse Swap (modo "No vídeo do trend") mantém a roupa do vídeo-modelo ou passa a da foto, nem como se portam câmara em movimento, pouca luz ou chuva. Um par vídeo-modelo + foto de teste resolve. Até lá, os trends de **movimento puro** (1 take, câmara estável, sem troca de roupa) são os seguros.
4. **O cenário só sobrevive no swap.** Em "Na minha foto" o utilizador fica no cenário da sua própria foto; só o movimento passa. Cada ideia indica o modo certo. (O Kling Motion Control do Higgsfield tem um parâmetro `background_source` que sugere manter o cenário do vídeo — por confirmar no Kling que o MotionMe usa.)
5. **Concorrente direto:** o Higgsfield tem um modelo "Isekai/cameo" que troca pessoas em vídeos por fotos (134 templates). O nosso diferencial é Portugal (cenário, calendário, pt-PT, MB WAY, IVA incluído), não a tecnologia.
6. **Rotulagem de IA é obrigatória, não opcional.** Instagram desde 2 dez 2026 (sem rótulo: perde recomendação; reincidentes perdem a conta toda), TikTok (rótulo para IA realista), YouTube Shorts (declarar sintético), UE AI Act art. 50 desde 2 ago 2026 (coimas até 15 M€ ou 3 %). O output do MotionMe mostra uma pessoa real (o utilizador) e pode cair na definição de deepfake e na marcação legível por máquina do art. 50(2) — **validar com advogado** e prever C2PA/metadados + botão de rótulo na partilha.
7. **O ciclo de vida dos trends com música é de 2-4 semanas.** O catálogo deve assentar em mecânicas de movimento duráveis (passerela, revelação, orbit, dança genérica). Micro-trends com som próprio servem só como conteúdo social.

## 1. Decisões pendentes (do fundador)

| # | Decisão | Recomendação |
|---|---|---|
| A | Gastar créditos Higgsfield num piloto de 6 clips x 3 takes | ~270 créditos (~13 US$). Saldo atual 885,5 (plano Plus). **Verificar se o saldo é partilhado com outro trabalho** (o Cérebro nota que o Plus foi comprado a 9 dez para vídeos de exercício). Os créditos não transitam de mês. |
| B | Roteiro: (i) mudo + legendas + som escolhido na app; (ii) `keep_original_sound=true` em A/B; (iii) fala própria pt-PT (guião + TTS + lip-sync) | Começar por (i) no lançamento e deixar de vender roteiro como "fala"; testar (ii) em A/B. (iii) só depois de medir custo. |
| C | Testes reais no fal (par vídeo-modelo + foto, swap e motion control) | Custam dinheiro real (swap ~0,40 US$ por clip de 10 s). Só com OK explícito e teto. |
| D | Natal 2026: só vale se o catálogo estiver no ar até ~21-22 dez | Fazer só a "Dança da Consoada" se aprovares hoje; senão fica para Natal 2027. |

## 2. Custos verificados (cotação, sem gastar)

- Kling 3.0 (`kling3_0`) 9:16, 8 s: **14 créditos** (std) / ~16 (pro) / 10 s pro ~20 / 6 s pro ~9. 1 crédito ~ 0,049 US$ no Plus.
- Seedance 2.5 720p: 6 s = 42; 8 s = 56; 10 s = 70. Rascunho 480p 6 s = 18-24. 1080p 10 s = 160.
- Kling 4.0 10 s 1080p = 37,5. Seedance 2.0 10 s 720p = 45. Veo 3.1 8 s = 32.
- Preço do Intone (lip-sync), do Genjutsu e do Kling Motion Control com ficheiros reais: **não verificado**.
- Ordem de grandeza do primeiro mês (catálogo + redes, com fator 2 para repetições): ~950 créditos (~46 US$). Cabe no Plus (1.200 créditos/mês).
- Regra de produção: gerar 3 takes por ideia, escolher o melhor, rejeitar semelhanças com pessoas reais (pesquisa de imagem inversa), rotular, **desligar o áudio nativo** e juntar áudio livre de direitos na publicação.

## 3. Catálogo do app — vídeos-modelo (1 pessoa adulta, 9:16, 5-10 s)

Requisitos: rosto visível desde o 1.º fotograma, câmara fixa ou movimento simples, mãos abaixo do queixo e nunca a tapar a cara, sem cortes, sem texto, sem logos, sem música, uma só pessoa. Gerar versão masculina e feminina trocando woman/man.

Pontuação = encaixe / viral / facilidade (1-5).

### Piloto (6) — testar primeiro

**P1. Onda de Ombros** (dança, modo: transfer, 8 s, GO, 5/4/4)
- Roteiro: 0-2 s shimmy de ombros olhando a câmara; 2-4 s braço em diagonal acima da cabeça, depois o outro; 4-6 s dois passos laterais + pontapé baixo; 6-8 s ondas soltas dos antebraços, termina na pose inicial (loop).
- Prompt: `A fictional adult woman in her late 20s with shoulder-length dark hair tied back, wearing a plain fitted black t-shirt, grey joggers and white sneakers with no logos, dancing in a bright empty living room with a plain light wall. She starts mid-groove: loose alternating shoulder shimmy to a steady beat while smiling at the camera, then sweeps her right arm up in a diagonal over her head with her torso leaning into it, then the left arm, then two relaxed side steps with hip sway and a small forward kick, then loose forearm waves at chest height, ending in the same relaxed standing pose she started in. Moderate tempo, smooth natural movement, hands kept below chin level. Locked-off static camera at chest height, full body visible head to toe with space around her, soft diffused window daylight, 35mm lens, realistic smartphone-UGC look, one continuous take, no cuts. Vertical 9:16, no text, no captions, no logos, no watermark, no other people, no music.`
- Modelo: `kling3_0`, sound off.

**P2. Vira e Olha** (passerela, modo: transfer, 8 s, GO, 5/3/4)
- Roteiro: 0-2 s corpo inteiro a caminhar; 2-5 s plano médio, câmara a recuar à mesma velocidade; 5-6,5 s pára, mão na anca, meia-volta sobre o ombro; 6,5-8 s olha a lente.
- Prompt: `Vertical 9:16 fashion runway shot. A single adult model in a minimalist white-walled hall with a glossy light-grey floor, soft diffused top light, faint haze and backlit glow. Low-angle front camera dollying backwards at the model's stride speed, full body to medium shot. The model wears a plain cream tailored suit with no logos, walks straight toward the camera, at the 5th second stops, places one hand on the hip, makes a sharp half-turn over the shoulder, then looks into the lens with a calm confident expression. Natural fabric movement, realistic skin and hair, crisp focus on the face, 50mm lens look, high-end editorial fashion film grade, no audience, no text, no logos, no brand names, no music.`
- Modelo: `kling3_0` pro.

**P3. Néon sem cortes** (cinema, modo: swap, 8 s, GO, 5/3/4)
- Roteiro: 0-2 s caminha para a câmara num beco molhado com néon; 2-4 s abranda, olha à esquerda (rosto em três quartos); 4-6 s olha a lente, a câmara avança; 6-8 s pausa, casaco ao vento.
- Prompt: `Photorealistic cinematic single continuous take, vertical 9:16. A woman in her late twenties with shoulder-length dark hair, wearing a long charcoal trench coat over a black sweater, walks straight toward the camera down a narrow rain-slicked alley at night, starting about 6 meters away, steam rising from a street vent behind her. Steadicam at chest height moving backward at walking pace, keeping her face and upper body centered with generous headroom, head and hands fully inside the central frame. Magenta and cyan neon light from abstract light tubes (no text, no logos, no readable signs) rims her hair and reflects on the wet asphalt; soft key light on her face so her eyes are clearly visible. At 3 seconds she slows and glances briefly to her left (face stays in three-quarter view), then looks back into the lens with a calm, determined expression while the camera glides in to a medium close-up. Coat sways in a light wind. 35mm anamorphic look, shallow depth of field, subtle film grain, teal and magenta grade. Only one person, no other people, no text, no watermark, no music.`
- Modelo: `seedance_2_5` 720p (56 créditos) para teste; `kling3_0` como alternativa.

**P4. Reencontro (POV)** (romance, modo: transfer ou swap, 8 s, GO, 5/4/3)
- Roteiro: 0-2 s sala de chegadas, olha à volta, vê a câmara e o rosto ilumina-se; 2-4 s larga a mala, mão na boca; 4-7 s corre para a lente de braços abertos; 7-8 s braços chegam à lente, desfoque quente. Nunca aparece uma 2.ª pessoa.
- Prompt: `Photorealistic handheld point-of-view shot, vertical 9:16, inside a bright airport arrivals hall, soft daylight from tall windows, other travelers only as soft out-of-focus silhouettes, no readable signs, no airline logos. A woman in her late twenties with wavy brown hair, wearing a beige cardigan and jeans, holding a travel bag, scans the crowd, then locks eyes with the camera; her expression shifts from searching to pure joy; she drops the bag, covers her mouth with one hand for a split second, then breaks into a run straight toward the lens with arms opening wide, hair bouncing. The unseen camera operator steps backward with slight natural handheld shake, keeping her face centered and fully visible with extra headroom. In the last second her arms reach the lens and the frame softly fills with warm blur; no second person and no hands of another person are ever visible. 28mm lens, shallow depth of field, warm natural color grade. One visible person only, no text, no watermark, no music, ambient airport murmur only.`
- Modelo: `seedance_2_5` (testar `kling3_0` — correr é difícil). Variante sazonal: "Regresso a casa pelo Natal" (emigração). Evitar menores, militares, caixões.

**P5. Postal do Algarve** (cenário PT, modo: swap, 8 s, GO, 5/3/5)
- Roteiro: 0-2 s de costas numa arriba dourada sobre enseada turquesa; 2-4 s vira-se por cima do ombro e sorri; 4-7 s quatro passos lentos para a câmara; 7-8 s para e acena. Mesmo movimento com 4 cenários (Algarve, Lisboa, Porto, Açores) = 4 itens de catálogo.
- Prompt: `Vertical 9:16 video, 8 seconds, locked-off camera, medium-full shot, low angle. A woman in her early 30s with long wavy brown hair, white linen shirt and high-waisted beige trousers, stands at the edge of a golden limestone cliff above a turquoise Atlantic cove in the Algarve, sea stacks and a small hidden beach below, wild coastal scrub, late-afternoon golden light. She starts with her back to the camera, hair moving in a gentle breeze, turns slowly over her shoulder, smiles, then walks four slow relaxed steps toward the camera and stops, tucking hair behind her ear, finishing with a small wave. No sunglasses, no hat, face fully visible. Natural slow-motion feel, 35mm lens, warm sun flare, realistic skin, hair and fabric movement, stable proportions. No other people, no boats, no text, no logos, no subtitles, no music.`
- Modelo: `kling3_0` pro. Não nomear praias reais nem afirmar que o local existe.

**P6. Dança da Consoada** (Natal, modo: transfer, 6 s, GO, 5/4/5) — **urgente**
- Roteiro: 0-2 s balanço lateral com sorriso, sala portuguesa (presépio com musgo, bolo-rei); 2-4 s duas palmas acima da cabeça; 4-5,5 s pequena rotação; 5,5-6 s abre os braços.
- Prompt: `Vertical 9:16 video, 6 seconds, locked-off camera, medium-full shot at chest height, like a casual phone recording. A woman in her early 30s with her hair down, wearing a chunky red-and-cream knitted Christmas sweater with a simple reindeer pattern and a plain red Santa hat, stands in a cosy Portuguese living room: a decorated pine tree with warm string lights, a nativity scene with moss on a wooden sideboard, a ring-shaped candied-fruit cake on a table. She sways side to side smiling at the camera, claps twice above her head, does one small spin, then opens her arms. Warm indoor light, soft bokeh from the tree lights, 35mm lens, realistic skin and hands, stable proportions, face clearly visible. No other people, no text, no logos, no subtitles, no music.`
- Modelo: `kling3_0` pro 6 s (~9 créditos). Pai Natal genérico sem vermelho-branco de marca. Não usar "Deck the Halls" (áudio protegido nem celebridades).
- Janela: Consoada 24 dez; fora disso, Natal 2027 (catálogo pronto a 1 nov, publicar 8-15 nov).

### Segunda vaga (GO ou GO condicional)

| Trend | Modo | Nota |
|---|---|---|
| Entrada de Herói (rotina de quarto: cabeceio, agachamento, soco, passo com palma "stop", pose aberta) | swap/transfer | 4/4/3. Sem salto. Mãos lentas. |
| Dos Sapatos à Cara (revelação de look: tilt-up de sapatilhas à cara, 1 take) | transfer/swap | 5/3/5. Sem troca de roupa. |
| Fit Check 360 (orbit lento num terraço, aceno, cordão do hoodie) | transfer | 5/3/4. |
| Sim! (resposta a um pedido, só quem recebe; mão com aliança simples) | swap | 4/4/3. Sem 2.ª pessoa. Silencioso + legenda até haver fala. |
| Carta à janela (lê uma carta, chuva no vidro, encosta ao peito) | swap | 4/3/5. A mais fácil; o texto da carta ilegível. |
| Arraial na Rua (Santos Populares: arcos de papel, manjericos, dança de arraial) | swap + transfer | 5/3/4. Publicar 10-17 mai. Sem artistas, cerveja ou logos da EMEL. |
| Beijo do Miradouro (coração com as mãos, beijo soprado, miradouro de Lisboa) | transfer | 4/3/5. Namorados 14 fev 2027. Uma só pessoa. |
| Mãe, Dança! (mulher ~50 anos dança na cozinha com azulejos, sopra um beijo) | transfer | 5/4/4. Dia da Mãe 2 mai 2027; **precisa de fluxo de consentimento** (foto de terceiros). Nada de marketing memorial. |
| Salto da Cadeira (Passagem de Ano: contagem, salto com pé direito, fogo de artifício) | swap | 4/3/3. **Só até 28 dez**, senão 2027. Cadeira baixa. |
| Porta Invisível (dança deadpan: saltos a um pé, toc toc numa porta invisível) | swap | 5/3/3. Corredor é o gancho. Não usar a palavra "Toc Toc" nem a música; trend em saturação. |
| Postal de Lisboa / Porto / Açores | swap | variantes de P5. |

TALVEZ (só depois de piloto): Chuva de Confetis (Carnaval 9 fev; depende de o swap manter o guarda-roupa), Onda Gigante (Nazaré, inverno), Voo sobre a Cidade, Passagem (portal), Tempo parou, Noir 1950 (só redes), Dança Parva do Frango, Dueto a Solo, Valsa no Corredor, Câmara Lenta Sincera, Mobilidade em 8 s, Passerelle Lenta, Look a Carregar (só até ~28 dez ou Carnaval), 4 Looks com ventoinha, Básico vs Produzido (a morrer), Escadaria de Gala, Hoje Sou... (uniformes), Mesma Rua Três Décadas, Despedida na plataforma.

## 4. Conteúdo para as redes do MotionMe (TikTok / Reels / Shorts)

Convenção: [REAL] gravação com consentimento escrito; [ECRÃ] gravação da app; [APP] output real da app (nunca Higgsfield apresentado como "feito com o MotionMe"); [IA-HF] gerado no Higgsfield.

| # | Ideia | Gancho (2 s) | Veredicto |
|---|---|---|---|
| S1 | A foto que nunca dançou (selfie parada → catálogo → resultado, ecrã dividido) | "Esta foto nunca dançou. Até hoje." | GO |
| S2 | Uma foto, dois resultados (modo A "Na minha foto" vs B "No vídeo do trend", pergunta A ou B) | "A mesma foto. Dois resultados completamente diferentes." | GO |
| S3 | O teu cartão de Boas Festas a dançar (P6) | "O teu cartão de Natal este ano… és tu a dançar." | GO (janela curta) |
| S4 | Eu não sei dançar (real a tropeçar vs app) | "Eu não sei dançar. A IA sabe por mim." | GO (precisa de adulto da equipa) |
| S7 | 3 fotos que estragam o teu vídeo IA (cara tapada, várias pessoas, sem corpo; **só as falhas medidas pelo QA**) | "3 fotos que estragam o teu vídeo IA." | GO |
| S8 | Vota no próximo trend (3 trends, comentários A/B/C; só prometer se cumprirem) | "Qual destes 3 trends queres na app?" | GO |
| S5 | A reação (utilizadores reais veem-se pela 1.ª vez) | — | TALVEZ (5 pessoas com autorização escrita) |
| S6 | Como nasce um trend (bastidores, tentativas falhadas) | — | TALVEZ |
| S9 | 1 foto, 7 trends em 25 s | — | TALVEZ (só com 7 trends no catálogo) |
| S10 | Escrevi uma frase, o vídeo disse-a | — | NÃO (a fala não existe no produto) |

Skits com fala **gerados no Higgsfield com áudio nativo** servem como conteúdo das nossas redes (não do catálogo, porque o produto não entrega fala): "Temos de Falar" (POV dramático, GO), "Já Estou a Chegar" (GO), "Estás Mudo!" (GO), "Sondagem de Rua" (GO, tema banal, rótulo permanente, microfone sem marca), "Coach da Disciplina" (GO, personagem fictícia), "Storytime na Fila" (TALVEZ). Fala em pt-PT **não verificada** em nenhum modelo: pôr "European Portuguese, Portugal accent, not Brazilian" no prompt e testar com rascunho de 24 créditos; plano B = vídeo mudo + TTS pt-PT (ElevenLabs está ligado) + sincronização (Intone ou Sync Lipsync 3). A "Previsão do Tempo Honesta" fica em TALVEZ pelo risco de parecer notícia real.

Cadência sugerida (4 semanas, 17 vídeos): sem 1 (18-24 dez): S3, S1, S7, S2, S4; sem 2: S8, S6, S3 versão Passagem de Ano, S1 com trend novo; sem 3: S5 (se houver autorizações), S9 (se houver 7 trends), S7 v2, repetir o melhor; sem 4: resultado da votação, S5 caso 2, melhor vídeo com novo gancho, S2 variante. Cada vídeo com link UTM (`utm_content=sXX`) e pergunta "Como soubeste de nós?" no onboarding. Medir cliques, instalações e prévias concluídas — não visualizações (caso Cluely: 49 M de visualizações, <100 downloads). Parar o que não trouxer cliques ao fim de 4 publicações. **Cada publicação e qualquer impulsionamento = VALIDAÇÃO HUMANA** (sem postagem automática).

## 5. Rejeitados (e porquê)

- Cenas de filmes, celebridades, "selfie com celebridade", figuras históricas ou religiosas, coaches reais: pessoas reais/direitos.
- Pixar/Ghibli e estilos de estúdio; fatos de personagens (Henshin, Spider-Man, Shrek); franquias; super-heróis com capa.
- Bebés (AI Baby Dance), crianças, famílias com miúdos, praxe/Queima das Fitas: menores.
- Duas pessoas (beijo/abraço de casal, dueto real, multidão, podcast a dois, bestie outfit check) e espelhos (2.º rosto).
- Trends dependentes de música protegida (Hero Funk, JD Habibi, Hideaway, Toc Toc, Girl and a Zombie, Michael Jackson, Storm Dance).
- Troca de roupa dentro do vídeo-modelo como produto em "Na minha foto" (a roupa vem da foto) — só serve como conteúdo de promoção.
- Elétrico 28 com livrée, pastel de nata/sardinha a comer (mão-boca + marca), bolo-rei com fava, 12 passas, Caretos/matrafonas, procissões/Fátima, festival de verão: artefactos, marcas, estereótipo ou sensibilidade.
- "Fui testar a MotionMe e adorei" com ator IA (testemunho falso); influencer IA da marca; postagem automática em volume.
- Japanese walking (em queda), 12-3-30, Rocinha em Portugal (fonte implausível).

## 6. Calendário Portugal (hipóteses — sem dados de procura por data)

| Data | Trend | Catálogo pronto | Publicar nas redes | Pico |
|---|---|---|---|---|
| Natal 2026 (Consoada 24 dez) | Dança da Consoada | até 21 dez | 21-22 dez | 23-25 dez |
| Passagem de Ano (31 dez) | Salto da Cadeira | 26-27 dez | 26-28 dez | 30-31 dez |
| Inverno | Onda Gigante | já | já | jan-fev |
| Carnaval (9 fev 2027) | Confetis | 5 jan | 18-25 jan | 5-9 fev |
| Namorados (14 fev) | Beijo do Miradouro | 18 jan | 25 jan-1 fev | 10-14 fev |
| Dia do Pai (19 mar) | variante Mãe, Dança! | 22 fev | 1 mar | 15-19 mar |
| Dia da Mãe (2 mai) | Mãe, Dança! | 5 abr | 12-19 abr | 26 abr-2 mai |
| Santos Populares (12-29 jun) | Arraial na Rua | 24 abr | 10-17 mai | 28 mai-29 jun |
| Verão | Postal do Algarve | 15 abr | 1 jun | jul-ago |
| Black Friday (26 nov 2027) | Passerelle das Compras (variante) | 8 out | 22 out-1 nov | 22-29 nov |
| Natal 2027 | Dança da Consoada | 1 nov | 8-15 nov | 1-24 dez |

Datas verificadas: Carnaval 9 fev 2027, Páscoa 28 mar 2027, Dia da Mãe 2 mai 2027. As restantes foram calculadas. Os prazos de antecedência são hipóteses: **ver trends.google.com (Portugal, 5 anos)** para Natal, Passagem de Ano, Carnaval, Dia dos Namorados, Dia da Mãe, Santos Populares, Black Friday e "férias Algarve" (5 min, não foi possível consultar).

## 7. Regras legais transversais

- **Rótulo de IA** em todas as plataformas + texto "Feito com IA" no 1.º plano. YouTube Studio: marcar "conteúdo alterado ou sintético". Nome exato do botão em pt-PT: não verificado.
- **Música:** só a Commercial Music Library do TikTok ou música licenciada; nenhuma música de trend.
- **Imagem e RGPD (PT):** art. 79.º do Código Civil; autorização escrita e revogável de cada adulto que apareça; nunca menores. Se houver prémios ou moedas a quem faz UGC: #pub no início (guia #Pub de 2019, a confirmar).
- **Instagram:** desde 30 abr 2026 contas que publicam sobretudo conteúdo não original deixam de ser recomendadas — só conteúdo próprio.
- **Higgsfield:** os termos permitem uso comercial dos outputs, mas exigem consentimento de quem aparece em media carregada; **não enviar fotos de utilizadores reais ao Higgsfield** (só pessoas fictícias geradas por texto). A amplitude da licença que o Higgsfield recebe é contestada (StartupFortune, jul 2026): confirmar antes de publicar no catálogo.
- **Promessas:** nunca mostrar como "feito com o MotionMe" um clip do Higgsfield; não prometer "viral", "indistinguível do real" nem tempos sem medir.
- **Direitos de autor em vídeo IA:** proteção fraca; confirmar os termos do provedor antes de tratar o catálogo como ativo exclusivo. `rights_basis` = "produção própria, gerado por IA (Higgsfield, termos de uso comercial confirmados em <data>)".

## 8. O que ficou por validar

Todos os números de visualizações são autodeclarados por fornecedores; a eficácia de cada formato em Portugal não foi medida; a fala em pt-PT, o lip-sync, o comportamento da roupa no swap, a consistência do rosto entre looks, o preço do Intone/Genjutsu e do Motion Control com ficheiros reais, a página oficial de ajuda do TikTok (não abriu), o texto final do art. 50 do AI Act e quem é "deployer" no nosso fluxo.
