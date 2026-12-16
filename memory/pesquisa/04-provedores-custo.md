# 04 - Provedores de motion transfer: custo e viabilidade (MotionMe)

Data da pesquisa: 2026-12-14. Sem conta criada, sem geração, sem chaves, sem pagamento. Só páginas públicas.
Legenda: VERIFICADO = lido na página oficial do provedor nesta data. NÃO VERIFICADO = fonte terceira, ausente na página ou inferência.
Regra: preço não encontrado = "preço não publicado".

## 1. Câmbio e receita-base

- Cotação USD/BRL: **5,7655** (Frankfurter API, https://api.frankfurter.dev/v1/latest?base=USD&symbols=BRL, data 2026-12-14). É cotação de referência, sem spread de cartão/IOF (+~4-6% na prática, NÃO VERIFICADO).
- 1 moeda = R$ 0,299 (pacote 100 moedas = R$ 29,90).
- 30 moedas = **R$ 8,97**. 50 moedas = **R$ 14,95**.
- Margem abaixo = margem bruta só do custo de geração. NÃO inclui: gateway de pagamento, impostos (Simples/ISS/PIS/COFINS), IOF, reembolsos por falha, LLM do roteiro/TTS dos vídeos de 50 moedas, armazenamento, egress.

## 2. Endpoints de motion transfer (foto + vídeo de referência)

| Provedor / endpoint | Duração máx. | Resolução | Áudio | Rosto frontal | Status |
|---|---|---|---|---|---|
| fal.ai `fal-ai/kling-video/v2.6/standard/motion-control` | não consta na página fal (ver Kling v3 abaixo) | não consta | não consta | não consta | VERIFICADO (preço/inputs) |
| fal.ai `fal-ai/kling-video/v3/pro/motion-control` | referência 10 s se `character_orientation=image`; 30 s se `video` | não consta | `keep_original_sound` (padrão true) | imagem: personagem com proporções claras, sem oclusão, >5% da área; `elements` p/ consistência facial (1 só, só orientação video) | VERIFICADO (https://fal.ai/models/fal-ai/kling-video/v3/pro/motion-control/llms.txt) |
| fal.ai `fal-ai/wan/v2.2-14b/animate/replace` (Wan Animate) | não consta | 480p/580p/720p | não consta | não consta | VERIFICADO. **Modelo será removido em 04/01/2027** |
| Alibaba Model Studio `wan2.2-animate-move` / `wan2.2-animate-mix` (Singapura) | não consta no trecho lido | std / pro | não consta | não consta | preço VERIFICADO (alibabacloud.com/help/en/model-studio/model-pricing) |
| Runway API Act-Two (`character_performance`) | NÃO VERIFICADO (docs não carregaram a seção) | NÃO VERIFICADO | NÃO VERIFICADO | NÃO VERIFICADO (é transferência de performance facial/corporal; esperar rosto visível) | preço VERIFICADO, specs NÃO VERIFICADO |
| Viggle API (Mix / Remake) | Remake 5-16 s (Planner), 5-60 s (Agent); Mix: não consta | Remake 768p | não consta | não consta | VERIFICADO (https://viggle.ai/developers) |
| PiAPI Kling Motion Control | não consta | não consta | não consta | não consta | VERIFICADO (preço) |
| WaveSpeed `kwaivgi/kling-v2.6-std/motion-control` | vídeo de referência 3-30 s | não consta | não consta | imagem nítida, corpo inteiro/torso | VERIFICADO |
| Segmind Kling 2.6 Std/Pro motion control | não consta | não consta | não consta | não consta | VERIFICADO (preço) |
| Replicate `kwaivgi/kling-v2.6-motion-control` | referência 3-30 s (movimentos complexos) | não consta | não consta | não consta | **preço não publicado** na página |
| Higgsfield API | n/d | n/d | n/d | n/d | endpoint de motion control e **preço não publicado** nas fontes achadas (modelo: recarga + preço por segundo, NÃO VERIFICADO) |
| Together | não pesquisado a fundo; sem endpoint de motion transfer encontrado | - | - | - | NÃO VERIFICADO |

Observação de faturamento (importante): na fal, Kling cobra por **segundo de saída**, e a saída acompanha a duração do vídeo de referência. Para entregar 15 s é obrigatório `character_orientation=video` (limite 10 s no modo `image`). No Wan da fal, a cobrança é por quadros a 16 fps: o exemplo da página (5 s a 60 fps = 18,75 s cobrados, US$ 1,50) mostra que **vídeo de referência com fps alto infla o custo**; normalizar o fps antes de enviar.

## 3. Preço por geração (US$ e R$ a 5,7655)

Fonte e data de todas as linhas: página citada, lida em 2026-12-14. Fórmula: preço/s x duração. Marcado VERIFICADO salvo indicação.

| Provedor / modelo | US$/s | 5 s US$ (R$) | 10 s US$ (R$) | 15 s US$ (R$) | URL |
|---|---|---|---|---|---|
| fal Kling 2.6 Std | 0,07 | 0,35 (2,02) | 0,70 (4,04) | 1,05 (6,05) | fal.ai/models/fal-ai/kling-video/v2.6/standard/motion-control |
| fal Kling 3.0 Pro | 0,168 | 0,84 (4,84) | 1,68 (9,69) | 2,52 (14,53) | fal.ai/models/fal-ai/kling-video/v3/pro/motion-control |
| fal Wan 2.2 Animate 720p | 0,08 (por seg. a 16 fps) | 0,40 (2,31) | 0,80 (4,61) | 1,20 (6,92) | fal.ai/models/fal-ai/wan/v2.2-14b/animate/replace |
| Alibaba wan2.2-animate-move std | 0,12 | 0,60 (3,46) | 1,20 (6,92) | 1,80 (10,38) | alibabacloud.com/help/en/model-studio/model-pricing |
| Alibaba wan2.2-animate-mix std | 0,18 | 0,90 (5,19) | 1,80 (10,38) | 2,70 (15,57) | idem |
| Alibaba animate-move/mix pro | 0,18 / 0,26 | 0,90 / 1,30 | 1,80 / 2,60 | 2,70 / 3,90 | idem |
| Runway Act-Two (5 créditos/s, US$0,01/crédito) | 0,05 | 0,25 (1,44) | 0,50 (2,88) | 0,75 (4,32) | docs.dev.runwayml.com/guides/pricing/ (preço VERIFICADO; specs NÃO) |
| Viggle API Mix | 0,01 por personagem/s de saída | 0,05 (0,29) | 0,10 (0,58) | 0,15 (0,86) | viggle.ai/developers (preço VERIFICADO; qualidade NÃO VERIFICADA) |
| PiAPI Kling 2.6 Std | 0,065 | 0,325 (1,87) | 0,65 (3,75) | 0,975 (5,62) | piapi.ai/docs/kling-api/kling-motion-control-api |
| PiAPI Kling 2.6 Pro | 0,104 | 0,52 (3,00) | 1,04 (6,00) | 1,56 (8,99) | idem |
| PiAPI Kling 3.0 Std / Pro | 0,195 / 0,26 | 0,98 / 1,30 | 1,95 / 2,60 | 2,93 / 3,90 | idem |
| WaveSpeed Kling 2.6 Std (blocos de 3 s da referência) | 0,07 | 0,42 (2,42) | 0,84 (4,84) | 1,05 (6,05) | wavespeed.ai/models/kwaivgi/kling-v2.6-std/motion-control |
| Segmind Kling 2.6 Std | 0,0875 | 0,44 (2,52) | 0,88 (5,04) | 1,31 (7,57) | segmind.com/models/kling-2.6-standard-motion-control/pricing |
| Replicate Kling 2.6 motion control | preço não publicado | - | - | - | replicate.com/kwaivgi/kling-v2.6-motion-control |
| Higgsfield API | preço não publicado | - | - | - | higgsfield.ai/blog/higgsfield-api |
| Kling oficial (kling.ai) 3.0 | 0,126 (720p) / 0,168 (1080p) | - | - | - | NÃO VERIFICADO (artigo dev.to de terceiro) |

## 4. Margem bruta (só custo de geração, sem impostos/taxas)

Margem = (receita - custo em R$) / receita. Receita 30 moedas = R$ 8,97; 50 moedas = R$ 14,95.

| Modelo | 5 s | 10 s | 15 s |
|---|---|---|---|
| fal Kling 2.6 Std, 30 moedas | 77% | 55% | 33% |
| fal Kling 3.0 Pro, 30 moedas | 46% | **-8%** | **-62%** |
| fal Kling 3.0 Pro, 50 moedas | 68% | 35% | 3% |
| fal Kling 2.6 Std, 50 moedas | 86% | 73% | 60% |
| fal Wan 720p, 30 moedas | 74% | 49% | 23% |
| Runway Act-Two, 30 moedas | 84% | 68% | 52% |
| Viggle Mix, 30 moedas | 97% | 94% | 90% |
| PiAPI Kling 2.6 Std, 30 moedas | 79% | 58% | 37% |

Leitura de negócio:
- 30 moedas só sustenta 15 s com modelos de até ~US$0,07/s; com Kling 3.0 Pro dá prejuízo em 10 s e 15 s. Precificar por duração (ex.: 15 s custa mais moedas) ou travar 3.0 Pro no pacote de 50+ moedas.
- Cada falha/regeneração paga é custo direto; reservar buffer de 10-15% (premissa, NÃO VERIFICADA) e só cobrar moeda após saída válida. Viggle declara não cobrar job falho; Alibaba cobra só segundos gerados com sucesso (VERIFICADO).
- Vídeo de 50 moedas "com roteiro": o custo de LLM e voz não foi pesquisado aqui; subtrair do saldo da tabela.
- Qualquer chamada que gaste dinheiro deve ter validação humana/limite de saldo por usuário no backend (regra da casa).

## 5. Limites, termos, URLs e retenção

| Item | fal.ai | Replicate | Runway | Viggle API | Alibaba Model Studio |
|---|---|---|---|---|---|
| Concorrência | VERIFICADO: conta nova 2 simultâneas, sobe com créditos até 40, excesso entra na fila; acima disso falar com vendas | NÃO VERIFICADO (página de rate limit não lida) | NÃO VERIFICADO (tiers não carregaram) | não consta | não consta |
| Tempo médio de geração | preço/tempo não publicado nas páginas lidas | idem | idem | idem | idem |
| URL de entrada | aceita URL; URLs de saída da fal são públicas por padrão (ACL opcional); assinatura de URL de entrada: não mencionado | WaveSpeed exige URL publicamente acessível | HTTPS URL, URI Runway ou data URI (VERIFICADO) | não consta | não consta |
| Retenção do resultado | VERIFICADO: no CDN por no mínimo 7 dias, configurável por request via header `X-Fal-Object-Lifecycle-Preference`; retenção de entradas não consta | VERIFICADO: entradas, saídas e logs de predições via API removidos após **1 hora** | VERIFICADO: links de saída expiram em 24-48 h | VERIFICADO: vídeo/imagem apagados 24 h após o job; URL assinada de saída vale 1 h | NÃO VERIFICADO |
| Uso comercial | Termos: uso "pessoal ou interno do negócio"; permite expor a usuários finais via seu produto (4b); não atribui propriedade clara do output e diz que pode não ser original/não infringente (VERIFICADO, https://fal.ai/terms) | NÃO VERIFICADO | NÃO VERIFICADO | VERIFICADO: você mantém direitos e pode usar comercialmente, desde que tenha direitos sobre o material enviado | NÃO VERIFICADO |
| Rosto de terceiros | Termos não tratam especificamente; você deve ter consentimentos e licenças das entradas (6d) e indeniza a fal por violação de privacidade/imagem (cl. 15); política de uso aceitável não lida | NÃO VERIFICADO | NÃO VERIFICADO | exige direitos sobre o material enviado | NÃO VERIFICADO |
| Treino com seus dados | fal pode usar dados de uso anonimizados/agregados para desenvolver modelos (6c, VERIFICADO) | NÃO VERIFICADO | NÃO VERIFICADO | VERIFICADO: entradas e saídas confidenciais, não usadas para treinar | NÃO VERIFICADO |
| Local dos dados | não consta nos Termos; DPA e Política de Privacidade não lidos | NÃO VERIFICADO | NÃO VERIFICADO | NÃO VERIFICADO | Singapura (região de preço "International"; local de processamento NÃO VERIFICADO) |
| Safety checker | `enable_safety_checker` padrão true; desligar exige autorização (VERIFICADO) | - | moderação por modelo | não consta | não consta |

Pontos de atenção gerais: todos os provedores acima ficam fora do Brasil (EUA/China/Singapura). Foto + vídeo de uma pessoa é dado pessoal (possivelmente biométrico = dado sensível na LGPD, art. 11). Há transferência internacional (LGPD art. 33) e é preciso base legal/consentimento específico e destacado, DPA com o provedor e política de retenção própria (apagar do seu storage após X dias). Parecer jurídico não foi feito; isto é alerta, não aconselhamento.

## 6. Recomendação

**Principal: fal.ai, Kling 2.6 Standard Motion Control (`fal-ai/kling-video/v2.6/standard/motion-control`), US$ 0,07/s.**
Por quê: preço oficial publicado por segundo, endpoint estável de API com fila, concorrência previsível (2 a 40), saída por 7+ dias com controle de ciclo de vida, margem 33% a 77% em 30 moedas, e o 3.0 Pro (US$0,168/s) fica como upgrade premium no mesmo provedor (só 15 s via orientação video). Evitar o Wan da fal: será removido em 04/01/2027.

**Reserva: Alibaba Model Studio `wan2.2-animate-mix` (std, US$0,18/s; `move` US$0,12/s).**
Por quê: fornecedor e família de modelo diferentes do Kling, então uma queda do Kling/fal não derruba os dois; cobra só segundos gerados com sucesso. Custo maior (15 s = R$ 15,57 no mix std, acima da receita de 30 moedas), então só entra como contingência com preço de moedas ajustado ou limitando a 5-10 s. Alternativa de custo menor e mesmo Kling (mas mesmo risco de upstream): PiAPI/WaveSpeed. Candidatos a piloto de qualidade: Viggle API (mais barato, mas qualidade e consistência NÃO VERIFICADAS) e Runway Act-Two (barato, mas specs e termos NÃO VERIFICADOS).

Riscos:
- Qualidade: nenhuma geração foi feita; qualidade de rosto/troca não foi medida. Fazer teste cego com 20 pares foto/vídeo reais antes de lançar.
- Custo: preços de revendedores mudam sem aviso (a própria página do WaveSpeed avisa que o preço do botão prevalece); fixar o preço em config e alertar se variar.
- Termos: fal dá uso "interno ou via seu produto", sem garantia de originalidade do output e com indenização a cargo do cliente por direitos de imagem. Você assume a responsabilidade por rosto de terceiros: exigir no app declaração/consentimento de que o rosto é do usuário ou autorizado e bloquear figuras públicas.
- Dados/LGPD: foto e vídeo vão para fora do Brasil; fal pode usar dados de uso anonimizados para treino; URLs de saída da fal são públicas por padrão (usar ACL e apagar). Mandar o mínimo (sem metadados), apagar no provedor e no seu storage em prazo definido.
- Dependência: Kling é do mesmo upstream no fal, PiAPI, WaveSpeed e Segmind; o reserva Alibaba isola disso.
- Entregar o vídeo ao usuário: baixar e hospedar no seu storage (Replicate apaga em 1 h, Viggle em 24 h, Runway em 24-48 h, fal em 7 dias mínimo).

## 7. As 3 perguntas ao provedor antes de contratar

1. **Dados e treino:** "Fotos e vídeos de rosto que enviamos pela API, e os vídeos gerados: onde são processados e armazenados (país/região), por quanto tempo, são usados para treinar ou melhorar modelos (inclusive dados anonimizados), e vocês assinam DPA com cláusulas para transferência internacional de dados do Brasil (LGPD)? Dá para ter retenção zero ou configurável e apagar sob demanda?"
2. **Uso comercial e responsabilidade:** "Podemos revender as saídas a consumidores finais no Brasil dentro de um app pago, com rosto enviado pelo usuário? Quem responde por direito de imagem/deepfake, qual é a política de conteúdo (rosto de terceiros, figuras públicas, menores) e o que acontece quando o filtro bloqueia uma geração: cobra ou reembolsa?"
3. **Capacidade e SLA:** "Qual a concorrência e fila garantidas no nosso volume (ex.: 40+ simultâneas), tempo médio de geração para 5/10/15 s, SLA de disponibilidade, política de crédito para falhas, aviso prévio de descontinuação de modelo (como a remoção do Wan 2.2 em 04/01/2027) e congelamento de preço por contrato?"

## 8. Lacunas a fechar antes de decidir

- Specs de Act-Two (duração, resolução, rosto) e limites de concorrência da Runway: documentação não carregou por inteiro.
- Preço do Kling motion control na Replicate e na Higgsfield: não publicado nas páginas lidas.
- Termos de Alibaba Model Studio, Replicate, Runway (uso comercial, rosto de terceiros): não lidos.
- Política de Uso Aceitável e DPA da fal: não lidos.
- Together: não pesquisado a fundo.
- Tempo médio de geração: nenhum provedor publicou nas páginas lidas; medir em teste.
