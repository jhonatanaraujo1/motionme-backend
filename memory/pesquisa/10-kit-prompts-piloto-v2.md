# 10 — Kit de prompts do piloto (v2): máxima mitigação de erros grotescos

Complementa o `09-trends-roteiros-higgsfield.md`. **Nada aqui foi gerado.** Só se executa com OK explícito e teto de créditos.

## 1. Factos verificados que desenham o método

- `kling3_0` (Higgsfield): parâmetros `duration` 3-15 s, `mode` std/pro/4k, `sound` on/off, imagens `start_image` e `end_image`. **Não existe `negative_prompt` nem `seed`** — todas as proibições têm de ir escritas no próprio prompt, e não há como repetir uma geração "igual".
- `seedance_2_5`: 480p gera sempre um **rascunho** barato (~18-24 créditos) que se pode finalizar depois (`draft_job_id`, 1080p) só se o rascunho estiver bom. Aceita `image_references` (identidade) e `start_image`/`end_image`.
- Cotação real hoje: Kling 3.0, 8 s, 9:16 = 14 créditos (som ligado); com `sound: off` desce. Saldo 885,5.

## 2. Método (image-first: congelar a identidade antes de animar)

Os erros grotescos (mãos com dedos a mais, rosto que muda a meio, membros duplicados, fato que "derrete") nascem sobretudo quando o modelo inventa a pessoa e o movimento ao mesmo tempo. Por isso:

1. **Still primeiro (1 crédito):** gerar com o modelo de imagem 3-4 stills da pessoa já no enquadramento, roupa e cenário finais. Escolher 1 manualmente (checklist A).
2. **Animar a partir do still** (`start_image` = still; para loops `end_image` = o mesmo still), com o prompt de movimento. Assim rosto, roupa e cenário ficam fixos e o modelo só tem de mover.
3. **Primeira passagem em `std`, `sound: off`, 2 takes por trend.** Só o melhor take de cada trend sobe a `pro`.
4. **Seedance (só se Kling falhar):** rascunho 480p primeiro; só finaliza se passar a checklist.
5. **Uma alteração por repetição:** se um take falha, mudar UMA coisa (movimento mais simples, plano mais aberto, câmara mais parada). Não reescrever tudo.
6. **Áudio (decisão do fundador, 17 dez: "vídeo mudo não, precisa de áudio, música"):** `sound: on` e a direção de áudio escrita no próprio prompt: música instrumental original por trend, sem voz, sem letra, sem fala e "must not resemble any existing song". O áudio gerado é do Higgsfield (termos de uso comercial por confirmar); nunca pedir música de uma canção, artista ou trend concretos.
7. **Metadados/rotulagem:** guardar o prompt, o modelo, o modo e a data de cada clip aprovado (prova de produção própria para `rights_basis` e para o rótulo de IA).

## 3. Blocos de prompt reutilizáveis (copiar para dentro de cada prompt)

**BLOCO IDENTIDADE (still e vídeo):** `One single fictional adult person, [idade/género/cabelo/roupa exatos]. The face is symmetrical, natural and fully visible, eyes open and looking at the camera, no sunglasses, no hat, no mask, no hair covering the face. Exactly one person in frame, no other people, no reflections of people.`

**BLOCO ANATOMIA:** `Anatomically correct body: two arms, two legs, five fingers on each hand, natural proportions, arms hanging naturally at the sides with fingers loosely relaxed (never "hands open": the still model then splays the palms forward), both feet in full view and in contact with the ground, natural walking weight shift, no extra limbs, no merged fingers, no twisted joints, no rubbery or stretching limbs.`

**BLOCO CÂMARA:** `Single continuous take, no cuts, no zoom jumps, no whip pans, stable framing, subject centered with generous headroom, head and hands fully inside the central safe area of the frame, vertical 9:16.`

**BLOCO CENÁRIO LIMPO:** `Clean realistic environment with simple geometry. No text, no letters, no numbers, no logos, no brand names, no signs, no posters, no screens, no flags, no watermarks, no subtitles.`

**BLOCO CONSISTÊNCIA:** `Same face, same hairstyle, same clothes and same colours from the first frame to the last. Clothing keeps its shape and does not morph, melt or change pattern. Natural motion blur only, no flicker, no warping, no ghosting, no double exposure.`

**BLOCO ÁUDIO (com `sound: on`):** `Audio: an original [instrumental genre, BPM, instruments]; no vocals, no lyrics, no speech; it must not resemble any existing song.` Géneros do piloto: funk-pop 108 BPM (ombros), eletrónica minimal 122 BPM (passerela), synthwave com chuva (néon), piano e cordas (reencontro), guitarra acústica solar (Algarve), festivo com guizos e glockenspiel (Natal, "must NOT resemble any known carol").

## 4. Checklists de controlo de qualidade

**A. Still (rejeitar se qualquer ponto falhar)**
- Rosto simétrico, olhos iguais, dentes normais, sem "cara de cera".
- 2 mãos com 5 dedos cada, sem dedos fundidos ou a mais; mãos abaixo do queixo.
- Corpo inteiro (ou enquadramento pedido) com pés visíveis e a tocar o chão.
- Roupa simples, sem logótipos, sem texto, sem padrões complexos que possam "nadar".
- Nenhuma segunda pessoa, reflexo, sombra de pessoa ou objeto a atravessar o corpo.
- Não se parece com pessoa real conhecida (fazer pesquisa de imagem inversa ao escolher).

**B. Vídeo (ver parado em 0 %, 25 %, 50 %, 75 % e 100 % e também a andar)**
- Rosto igual ao still nos 5 instantes (sem deriva de idade, género, cor de pele ou formato).
- Contagem de dedos e mãos nos 5 instantes; sem mão a "derreter" durante o movimento rápido.
- Membros: sempre 2 braços e 2 pernas; sem pernas a trocar de lado; pés sem deslizar.
- Roupa e cabelo: mesma forma e cor do princípio ao fim; sem aparecer texto/logótipo.
- Fundo estável: sem objetos que aparecem/desaparecem, sem pessoas novas, sem deformação de linhas retas.
- Primeiro e último fotograma com rosto visível e pose neutra (servem de referência de movimento).
- Duração dentro do pedido (5-10 s); em trends de loop, pose inicial ≈ pose final.
- Áudio presente (a faixa existe e não é silêncio) **e ouvido por uma pessoa**: só música instrumental, sem voz, sem letra, sem fala, sem melodia reconhecível. A medição automática só prova que há som, não que é seguro.
- **Qualquer falha grotesca (face a deformar, membro a mais, mão irreconhecível) = rejeitar o take; nunca "corrigir na edição".**

**C. Antes de entrar no catálogo**
- 9:16, 5-10 s (validar com ffprobe ou equivalente), uma só pessoa, sem marcas/personagens/celebridades/menores, `rights_basis` preenchido, rótulo de IA previsto, e **teste real de swap/motion control com 1 foto de teste** (custa dinheiro no fal, precisa de OK à parte).

## 5. Os 6 trends do piloto

Em cada trend: **STILL** (modelo de imagem, 1 crédito por tentativa) e **MOVIMENTO** (vídeo, usando o still como `start_image`; no loop, também como `end_image`). Colar sempre os blocos da secção 3 no fim de cada prompt de movimento.

### P1 — Onda de Ombros (dança) · modo: motion transfer · Kling 3.0 · 8 s · sound on

**STILL:**
`Photorealistic full-body photograph, vertical 9:16, of one fictional adult woman in her late 20s with shoulder-length dark hair tied back in a low ponytail, wearing a plain fitted black t-shirt, plain grey joggers and plain white sneakers with no logos. She stands relaxed in a bright empty living room with a plain light wall and light wooden floor, soft diffused window daylight, looking at the camera with a gentle half-smile. Locked-off camera at chest height, full body from head to feet visible with space around her, both arms relaxed along the body, hands open and natural. [BLOCO IDENTIDADE] [BLOCO ANATOMIA] [BLOCO CENÁRIO LIMPO] 35mm lens, shallow depth of field, realistic skin texture.`

**MOVIMENTO:**
`Animate this exact person and room. She dances a simple, smooth routine at a moderate steady tempo, in this exact order: (0-2 s) loose alternating shoulder shimmy while smiling at the camera, feet planted; (2-4 s) she raises her right arm in a smooth diagonal over her head while her torso leans with it, then the left arm; (4-6 s) two small relaxed side steps with a gentle hip sway and one small low forward kick; (6-8 s) loose forearm waves at chest height, finishing in the same relaxed standing pose she started in. Arms never cross in front of the face. No jumps, no spins, no fast movements. [BLOCO CÂMARA] [BLOCO ANATOMIA] [BLOCO CONSISTÊNCIA] [BLOCO ÁUDIO]`

**Falha típica a vigiar:** mãos a "derreter" nas ondas de antebraço → se acontecer, trocar por "hands held open and still at hip height" (menos movimento).

### P2 — Vira e Olha (passerela) · motion transfer (também swap) · Kling 3.0 · 8 s

**STILL:**
`Photorealistic full-body fashion photograph, vertical 9:16, of one fictional adult model, androgynous-neutral styling, short dark hair, wearing a plain cream tailored suit with no logos, standing at the start of a minimalist white-walled hall with a glossy light-grey floor, soft diffused top light, faint haze, backlit glow. Neutral calm expression looking into the lens. Low-angle front camera, full body from head to feet. [BLOCO IDENTIDADE] [BLOCO ANATOMIA] [BLOCO CENÁRIO LIMPO] 50mm lens, editorial fashion film grade, realistic skin and fabric texture.`

**MOVIMENTO:**
`Animate this exact model and hall. The model walks straight toward the camera with a steady, firm runway stride (left foot, right foot, clearly alternating), the camera dollying backwards at exactly the same speed so the model stays full-body then medium shot. At 5 seconds the model stops, places one hand on the hip, makes a sharp half-turn over the shoulder, then looks into the lens with a calm confident expression. Natural fabric movement, jacket stays closed and keeps its shape. No spins, no jumping, no hand gestures near the face. [BLOCO CÂMARA] [BLOCO ANATOMIA] [BLOCO CONSISTÊNCIA] [BLOCO ÁUDIO]`

**Falha típica:** pernas a trocar/cruzar de forma estranha ao caminhar → reduzir a velocidade ("slow, deliberate stride") e manter plano inteiro.

### P3 — Néon sem cortes (cinema) · modo: swap · Kling 3.0 (alternativa Seedance 2.5 rascunho 480p) · 8 s

**STILL:**
`Photorealistic cinematic photograph, vertical 9:16, of one fictional adult woman in her late twenties with shoulder-length dark hair, wearing a long charcoal trench coat over a black sweater, standing in a narrow rain-slicked alley at night, about 6 metres from the camera, facing it. Magenta and cyan light from abstract neon tubes (no text, no logos, no readable signs) rims her hair and reflects on the wet asphalt; a soft key light on her face so both eyes are clearly visible. Chest-height camera. [BLOCO IDENTIDADE] [BLOCO ANATOMIA] [BLOCO CENÁRIO LIMPO] 35mm anamorphic look, shallow depth of field, subtle film grain, teal and magenta grade.`

**MOVIMENTO:**
`Animate this exact woman and alley as one continuous steadicam take. She walks straight toward the camera at a natural pace while the camera moves backwards at walking speed, keeping her face and upper body centered. At 3 seconds she slows and glances briefly to her left (face stays in three-quarter view, eyes visible), then looks back into the lens with a calm, determined expression while the camera glides in to a medium close-up. Steam rises from a street vent behind her, the coat sways in a light wind. Rain is light and never covers her face; no rain streaks across her eyes. [BLOCO CÂMARA] [BLOCO ANATOMIA] [BLOCO CONSISTÊNCIA] [BLOCO ÁUDIO]`

**Falha típica:** neon a formar letras → repetir com "light tubes are plain horizontal lines only". Pouca luz prejudica o swap: manter a luz de rosto.

### P4 — Reencontro (POV) · motion transfer (ou swap) · Kling 3.0 · 8 s

**STILL:**
`Photorealistic handheld point-of-view photograph, vertical 9:16, inside a bright airport arrivals hall with soft daylight from tall windows, other travellers only as soft out-of-focus silhouettes far behind, no readable signs, no airline logos. One fictional adult woman in her late twenties with wavy brown hair, beige cardigan and jeans, holding a plain travel bag, looking straight into the camera with a warm expression. Waist-up to full body, 28mm lens, shallow depth of field, warm natural grade. [BLOCO IDENTIDADE] [BLOCO ANATOMIA] [BLOCO CENÁRIO LIMPO]`

**MOVIMENTO:**
`Animate this exact woman. She scans the crowd, locks eyes with the camera, her expression shifts from searching to pure joy; she drops the bag, covers her mouth with one hand for a split second, then breaks into a controlled run straight toward the lens with arms opening wide. The unseen camera operator steps backward with a slight natural handheld shake, keeping her face centered and fully visible with extra headroom. In the last second her arms reach the lens and the frame softly fills with warm blur. No second person and no hands of another person are ever visible. Run is a natural jog, arms swing naturally, feet alternate clearly. [BLOCO CÂMARA] [BLOCO ANATOMIA] [BLOCO CONSISTÊNCIA] [BLOCO ÁUDIO]`

**Falha típica:** correr é o movimento mais difícil → se as pernas falharem, trocar "run" por "fast walk with open arms" (mantém a emoção, menos risco). Evitar menores, militares e caixões (só adultos).

### P5 — Postal da Falésia (cenário costeiro; NÃO chamar Algarve, ver secção 8) · modo: swap · Kling 3.0 · 8 s

**STILL:**
`Photorealistic photograph, vertical 9:16, low angle, of one fictional adult woman in her early 30s with long wavy brown hair, white linen shirt and high-waisted beige trousers, standing at the edge of a golden limestone cliff above a turquoise Atlantic cove, sea stacks and a small hidden beach far below, wild coastal scrub, late-afternoon golden light. She faces the camera with a relaxed smile, no sunglasses, no hat. Medium-full shot, 35mm lens, warm sun flare. [BLOCO IDENTIDADE] [BLOCO ANATOMIA] [BLOCO CENÁRIO LIMPO] No boats, no buildings, no people on the beach.`

**MOVIMENTO:**
`Animate this exact woman and cliff. She starts with her back to the camera, hair moving in a gentle breeze, turns slowly over her shoulder, smiles, then walks four slow relaxed steps toward the camera and stops, tucking hair behind her ear, finishing with a small wave. Natural slow-motion feel, steady footing on solid ground, cliff edge stays far behind her (she is never near the drop). Hair and fabric move naturally in the wind. [BLOCO CÂMARA] [BLOCO ANATOMIA] [BLOCO CONSISTÊNCIA] [BLOCO ÁUDIO]`

**Notas:** não nomear praias reais nem afirmar que o local existe. Nunca mostrar a pessoa junto do precipício.

### P6 — Dança da Consoada (Natal) · motion transfer · Kling 3.0 · 6 s · urgente

**STILL:**
`Photorealistic full-body photograph, vertical 9:16, of one fictional adult woman in her early 30s with her hair down, wearing a chunky red-and-cream knitted Christmas sweater with a simple reindeer pattern and a plain red Santa hat, standing in a cosy Portuguese living room: a decorated pine tree with warm string lights, a nativity scene with moss on a wooden sideboard, a ring-shaped candied-fruit cake on a table. Warm indoor light, soft bokeh from the tree lights, locked-off camera at chest height, 35mm lens. Both arms relaxed, hands open. [BLOCO IDENTIDADE] [BLOCO ANATOMIA] [BLOCO CENÁRIO LIMPO] No Santa Claus character, no brand-name decorations.`

**MOVIMENTO:**
`Animate this exact woman and room. She sways side to side smiling at the camera, claps twice above her head, does one small slow spin in place, then opens her arms wide. Moderate tempo, feet planted on the floor, no jumping. The tree lights glow steadily without flicker. [BLOCO CÂMARA] [BLOCO ANATOMIA] [BLOCO CONSISTÊNCIA] [BLOCO ÁUDIO]`

**Notas:** não usar "Deck the Halls" nem celebridades; chapéu e camisola sem personagens. Se o chapéu tapar o rosto/cabelo de forma estranha, remover o chapéu.

## 6. Orçamento do piloto (teto proposto: 300 créditos)

| Item | Conta | Créditos |
|---|---|---|
| Stills (imagem) | 6 trends x 4 tentativas | ~24 |
| Vídeo 1.ª passagem (Kling std, sound off, 8 s) | 6 trends x 2 takes x ~12 | ~144 |
| Subir a pro o melhor take de cada trend | 6 x ~16 | ~96 |
| Reserva para 1-2 repetições | | ~36 |
| **Total** | | **~300** |

Seedance 2.5 só como plano B: rascunho 480p (~18-24) + finalizar o bom (~56 a 720p). Se mais de 2 trends precisarem de plano B, parar e rever o método antes de gastar mais. **Não publicar, não enviar fotos de utilizadores reais ao Higgsfield, não carregar nada em produção.**

## 8. Resultado do piloto (17 dez 2026) — 6 takes aprovados, nenhum no catálogo ainda

**Gasto real:** 268,2 créditos de 300 (885,5 → 617,3). Kling 3.0 pro com som: 16 créditos por take de 8 s, 12 por take de 6 s. Stills: soul_2 ~0,12; nano_banana ~2. Foram necessárias 16 takes e ~22 stills para 6 trends (P2 e P4 tiveram de ser refeitos).

**Escolhas finais** (ficheiros em `arsenal/piloto-higgsfield-2026-12/` com `manifest.json`: job, dimensões, música pedida, nota de QA):

| Trend | Take | Dimensões | Duração | Ressalvas |
|---|---|---|---|---|
| P1 Onda de Ombros | P1_b | 1080x1920 | 8,04 s | desfocagem nos braços rápidos; palmas abertas no 1.º fotograma |
| P2 Vira e Olha | P2c_b | 1076x1928 | 8,04 s | nenhuma grave: corpo inteiro, sala vazia, top por baixo do blazer |
| P3 Néon sem cortes | P3_b | 1076x1928 | 8,04 s | cabelo ligeiramente mais curto que no still |
| P4 Reencontro | P4c_a | 1076x1928 | 8,04 s | desfoque forte no último segundo (intencional) |
| P5 Postal da Falésia | P5_b | 1080x1920 | 8,04 s | cenário = falésias brancas tipo Normandia, não Algarve; camisa aberta até ao esterno |
| P6 Dança da Consoada | P6_a | 1080x1920 | 6,04 s | braços cortados pelo topo em alguns fotogramas; desfocagem na camisola |

Os takes 1076x1928 têm proporção 0,558 (9:16 exato é 0,5625). Para o validador "9:16" do arsenal, recortar/reescalar para 1080x1920 na exportação mestre.

**Lições dos stills (aplicar a todos os próximos):**
1. Descrever a roupa completa, incluindo calçado/meias/calças; o modelo inventa pernas nuas e decotes.
2. Nunca "hands open": gera palma estendida com dedos abertos. Usar "arms hanging naturally, fingers loosely relaxed".
3. Enquadramento largo, corpo inteiro, chão visível; dizer "empty location, no other people, no signs, no screens".
4. Letreiros geram pseudo-texto (ex.: "icasas" no aeroporto). Proibir sinalética no still, não só no movimento.
5. nano_banana segue melhor cenários com geometria limpa (passerela, viela); soul_2 serve para pessoas em interior.
6. Blazer/casaco abertos: pedir sempre um top por baixo.
7. Mudar uma só coisa por repetição; rever cada take em 8 fotogramas + fotogramas grandes das mãos.

**Áudio (ponto em aberto, não resolvido):**
- Todos os takes têm faixa de áudio (RMS −21 a −25 dB, 2–16 % de silêncio), mas **ninguém a ouviu ainda**. A análise automática (banda de fala, modulação silábica) é inconclusiva: música melódica e fala partilham a banda 300–3400 Hz. O fundador tem de ouvir os 6 antes de qualquer publicação (sem voz, sem letra, sem melodia reconhecível).
- Termos comerciais da música gerada no Higgsfield: não verificados.
- **Produto:** `FalVideoProvider.kt` envia `keep_original_sound=false` (motion transfer) e `original_sound_switch=false` (swap); `GenerationService.kt:107` passa o `script` mas o provider não o envia ao fal. Resultado: vídeo mudo para o cliente e "roteiro" a cobrar 80 moedas sem fala. **Implementado em 18 dez (ADR-040, V24):** coluna `templates.keeps_original_sound`, desligada por defeito, ativada por SQL só depois de ouvir o template; referências de utilizadores nunca mantêm o som. Testado sem tocar no fal. **Verificado no fal real (18 dez, 1,21 € gastos): a faixa do template chega ao resultado nos dois modos e o som não altera o preço** (detalhe na ADR-040). A decisão sobre o preço do "roteiro" (sem fala) fica para o fundador.

**Para entrar no catálogo falta:** ouvir o áudio; teste real de swap/motion transfer com 1 foto de teste (custa dinheiro, precisa de OK); `rights_basis` "geração própria Higgsfield 2026-12-17" com prompt e job; URL https público para `preview_url` e chave privada para `reference_storage_key` (upload só com aprovação); rótulo de IA; aviso legal do art. 50 do AI Act validado por advogado.

## 7. Validação dos 7 vídeos do fundador (17 dez 2026) — nenhum entrou no catálogo

Critério escrito do projeto (`arsenal/README.md`): 9:16, ≥512 px nos dois lados, ≤10 s, **uma pessoa**; excluir menores, personagens/marcas, animais/desenhos. Medido com PyAV (formato, duração, áudio) e fotogramas vistos a 6 instantes por vídeo. Todos têm faixa de áudio (não ouvida: música possivelmente protegida; a pré-visualização do catálogo teria de sair sem som).

| # | Ficheiro | Formato | Duração | Pessoas | Falhas | Veredicto |
|---|---|---|---|---|---|---|
| 1 | preview.mp4 | 1280x720 (16:9) | 15,0 s | 2 adultos | horizontal; >10 s; 2 pessoas; um parece uma personagem conhecida de videojogo | NÃO |
| 2 | preview (1).mp4 | 720x1280 | 15,0 s | 1 adulto + 1 rato ao ombro | >10 s; animal em cena | CONDICIONAL: cortar a ≤10 s, tirar o rato ou aceitar o risco, testar com foto real |
| 3 | preview (2).mp4 | 720x1280 | 10,0 s | 2+ (guarda-redes) + público | personagem de marca no fato (Hello Kitty); publicidade em painéis; pontapé de bicicleta (acrobacia rápida) | NÃO |
| 4 | preview-v1.mp4 | 720x1280 | 15,0 s | 3 (1 detido + 2 polícias) | >10 s; 3 pessoas; detenção com uniforme e distintivo: risco de difamação se o utilizador usar a foto de terceiros | NÃO |
| 5 | preview-v1 (1).mp4 | 720x1280 | 15,0 s | 0 (dois cachorros) | sem pessoa: o motion transfer humano não aplica a animais; >10 s | NÃO no catálogo (serve como conteúdo de redes) |
| 6 | preview-v2.mp4 | 720x1280 | 15,0 s | 6+ (multidão) | muitas pessoas; marcas visíveis (câmaras, roupa); se for gravação real de terceiros, sem direitos | NÃO |
| 7 | preview-v4.mp4 | 1280x668 | 7,0 s | 2 | horizontal; camisolas de Portugal n.º 7 e Argentina n.º 10 com braçadeira, logótipo Adidas e emblemas: aparenta dois jogadores reais (direito de imagem) + marcas | NÃO |

Resultado: 0/7 passam, 1 condicional. Inserir sem corrigir faria o cliente pagar 65-80 moedas por uma geração que falha (referência com 2+ pessoas) e criaria exposição legal (imagem e marcas) num catálogo pago na UE. Caminho: gerar originais de 1 pessoa com os prompts das secções 3-5.
