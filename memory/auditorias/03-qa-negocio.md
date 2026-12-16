# MotionMe — Auditoria 03: QA e lógica de negócio (2026-12-15)

Auditora: Inês Carvalhais (Head of QA). Âmbito: contrato front/back, regras de negócio, estados do front, qualidade, promessas da UI vs backend. Só leitura + execução dos testes existentes. Não repete o pentest (auditoria de segurança corre em paralelo).
Legenda: [LI] li no código (ficheiro:linha ou símbolo). [CORRI] executei e vi o resultado. [INFERIDO] dedução do código, não reproduzida em ambiente real. VALIDAÇÃO HUMANA = dinheiro, jurídico ou fiscal: decide o fundador/jurista/contabilista, não o código.

---

## 1. Resumo executivo e veredicto

**VEREDICTO: BLOQUEADO PARA LANÇAMENTO. O código está PRONTO PARA REVISÃO DO FUNDADOR (limpo e bem testado no núcleo financeiro), mas há 3 bloqueadores de lançamento e 6 falhas ALTAS de lógica/contrato.**

O núcleo financeiro (ledger imutável, débito atómico, estorno idempotente, webhook idempotente, isolamento por utilizador, PricingGuard) é sólido e tem testes a sério. As falhas estão nas bordas: (a) o que a UI promete e o backend não cumpre, (b) o front repete pedidos 401 e duplica contagem de falhas, (c) o clique duplo em "Gerar" pode cobrar duas vezes, (d) RGPD/retenção de fotos e resultados, (e) placeholders legais visíveis ao utilizador.

Qualidade [CORRI]: backend 104 testes, 0 falhas, 7 ignorados; front typecheck, lint, 36 testes e build todos OK. Verde não significa pronto: os 7 testes ignorados são exatamente os de vídeo (corte a 10 s, metadados), e o front não tem nenhum teste do cliente HTTP, do BFF nem dos ecrãs.

### CRÍTICOS e ALTOS (resumo)
| ID | Sev. | Resumo |
|---|---|---|
| QA-01 | CRÍTICO | Não existe adapter real de vídeo: sem `VideoProvider` real o produto não gera nada em produção (só `simulated`, que o runbook proíbe). Conhecido (ADR-005); é bloqueador. |
| QA-02 | CRÍTICO | Texto "[RASCUNHO - rever com assessoria jurídica...]" é mostrado ao utilizador no ecrã de consentimento; páginas legais e rodapé mostram `[a preencher]` se as envs `NEXT_PUBLIC_LEGAL_*` faltarem (sem guarda de build). VALIDAÇÃO HUMANA. |
| QA-03 | CRÍTICO | A UI promete "Disponível até {data}" (90 dias), "avisamos por email quando estiver pronto" e "avisamos quando estiver perto de expirar". O backend não envia nenhum desses emails e o resultado é o link do fornecedor (retenção do fornecedor 1 h a 7 dias). O ADR-017 proíbe prometer 90 dias antes de copiar para o nosso storage. |
| QA-04 | ALTO | Clique duplo em "Gerar vídeo" cria 2 jobs e 2 débitos (sem trava síncrona no front, sem chave de idempotência na API). |
| QA-05 | ALTO | Palavra-passe errada em "alterar palavra-passe" e "apagar conta": o cliente faz refresh+retry em qualquer 401, por isso cada tentativa errada conta 2 falhas. A conta bloqueia (15 min, inclui login) à 3.ª tentativa em vez da 5.ª. |
| QA-06 | ALTO | `/api/auth/refresh` e `/api/auth/logout` do BFF não reencaminham o IP; o limite de 10/min por IP em `/auth/*` fica partilhado por todos os utilizadores do site (a confirmar em staging). |
| QA-07 | ALTO | Apagar conta com job em curso: o `markSucceeded` volta a gravar `result_url` num job já anonimizado e o `purgeExpiredResults` nunca o apaga (`purged_at` já preenchido). Vídeo com a cara do utilizador fica na BD e no fornecedor. Access token do utilizador apagado continua válido até 15 min (gera vídeos com saldo restante). |
| QA-08 | ALTO | Fotos (dado potencialmente biométrico) ficam no storage para sempre; só `AccountService.delete` chama `storage.delete`. Contradiz "A sua foto só serve para gerar este vídeo" e a minimização RGPD. VALIDAÇÃO HUMANA. |
| QA-09 | ALTO | Marca de IA só existe como etiqueta na UI. O ficheiro descarregado não leva marca visível nem metadados/C2PA, mas o consentimento v2 e os Termos prometem que "será identificado como tal" (AI Act art. 50). VALIDAÇÃO HUMANA. |

---

## 2. Contrato front/back

Método: li todos os `api(...)` de `web/src/lib/api/endpoints.ts`, as rotas BFF (`web/src/app/api/**`), o allowlist do proxy, `Dtos.kt`, controllers e `GlobalExceptionHandler`. Jackson tem `fail-on-unknown-properties: true`.

### 2.1 Tabela chamada a chamada (resultado)
| Front | Método e caminho | Corpo enviado | Backend | Resultado |
|---|---|---|---|---|
| `getTemplates` | GET /templates?limit=100 | n/a | `TemplateController` (público, limit 1..100) | OK. Campos `id,slug,title,category,badge,previewUrl,durationSeconds` batem com `TemplateView`. |
| `getCoinPackages` | GET /coin-packages | n/a | `PaymentController.packages` (público) | OK (`code,name,coins,priceCents,currency`). |
| `getPricing` | GET /pricing | n/a | `PriceResponse(jobType,coins)` público | OK. |
| `register` | POST /auth/register (via proxy) | email,password,fullName,phone,nif,acceptTerms,adultDeclared,marketingOptIn | `RegisterRequest` | OK. Nenhum campo extra (fail-on-unknown não dispara). 202 `{message}`. |
| `resendVerification`, `verifyEmail`, `forgotPassword`, `resetPassword` | POST /auth/... | `{email}`, `{token}`, `{email}`, `{email,code,newPassword}` | DTOs correspondentes | OK. `code` regex `^[0-9]{6}$` coincide com o front. |
| login (BFF) | POST /api/auth/login → /auth/login | `{email,password}` | `LoginRequest` | OK. BFF troca `token` por `accessToken` e põe `refreshToken` em cookie httpOnly. |
| refresh/logout (BFF) | POST /auth/refresh, /auth/logout | `{refreshToken}` | `RefreshRequest` | OK no formato. Ver QA-06 (IP). |
| `getConsent` / `acceptConsent` | GET/POST /consent | `{version}` | `ConsentStatus(version,text,accepted)`, `ConsentRequest` | OK. |
| `getWallet`, `getLedger` | GET /wallet, /wallet/ledger?limit | n/a | `WalletResponse(balance)`, `LedgerEntry` | OK, mas `LedgerEntry` serializa campos internos (ver QA-17). |
| `getPayments` | GET /payments?limit | n/a | `PaymentView` | Campos OK; **enum de estado errado** (QA-10). |
| `checkout` | POST /payments/checkout | `{packageCode,withdrawalWaiver:true}` | `CheckoutRequest` | OK. Resposta `{url}` OK. |
| `getProfile`, `updateProfile` | GET/PUT /me | `{fullName,phone,nif,marketingOptIn}` | `UpdateProfileRequest`, `ProfileResponse` | OK. |
| `changePassword`, `exportData`, `deleteAccount` | POST /me/password, GET /me/export, DELETE /me | `{currentPassword,newPassword}`, n/a, `{password}` | DTOs | Formato OK; **comportamento 401 errado** (QA-05). |
| `uploadPhoto` | POST /assets | multipart `kind=PHOTO`, `file` | `AssetController` | OK. `AssetView(id,kind,contentType,sizeBytes)` OK. |
| `createGeneration` | POST /generations | `{type,photoAssetId,templateId,sceneryPrompt?,script?}` | `CreateGenerationRequest` | OK. `undefined` é omitido pelo JSON.stringify. Resposta `JobView` OK (todos os campos presentes nos tipos). |
| `listGenerations` | GET /generations?limit | n/a | `list` (limit 1..100) | OK. |

Proxy BFF: o allowlist cobre todas as rotas usadas e nenhuma sobra perigosa. `GET /generations/{id}` está no allowlist mas o front nunca o usa (faz polling da lista). Sem endpoint inexistente chamado. Sem enum de pedido diferente (JobType, AssetKind coincidem).

### 2.2 Discrepâncias e defeitos de contrato
| ID | Sev. | Onde | Evidência | Correção sugerida (exata) |
|---|---|---|---|---|
| QA-05 | ALTO | `web/src/lib/api/client.ts` `api()` linhas "if (res.status === 401 && auth) { if (await refreshSession()) res = await attempt(); ..." | [LI] Para `/me/password` e `DELETE /me`, palavra-passe errada devolve `UnauthorizedException` (401 com corpo `code:UNAUTHORIZED`). O cliente trata como token expirado, faz `POST /api/auth/refresh` (rodando o refresh token) e repete o pedido, que falha de novo. `AccountService.changePassword/delete` fazem `limiter.recordFailure(email)` em cada tentativa: 2 falhas por tentativa. Bloqueio por conta (5 falhas/15 min) atinge-se à 3.ª tentativa e também bloqueia o login. [INFERIDO] não reproduzido ao vivo. | Só fazer refresh+retry quando o 401 vem do filtro de segurança (corpo vazio, sem `code`). Em `parseOrThrow`/`api()`: `const body = await res.clone().json().catch(() => null); if (res.status === 401 && auth && !body?.code) { ...refresh+retry... }`. Teste novo: wrong password não chama `/api/auth/refresh`. |
| QA-06 | ALTO (a confirmar) | `web/src/app/api/auth/refresh/route.ts`, `logout/route.ts` | [LI] `login/route.ts` e o proxy reencaminham `X-Forwarded-For`; `refresh` e `logout` não. `RateLimitFilter` usa `request.remoteAddr` e conta 10/min por IP em TODO `/api/v1/auth/`. Todo visitante com cookie faz refresh ao abrir o site. Sem IP real, ~10 refreshes/min no site inteiro. Ao 11.º: 429 do backend, o BFF devolve 502 (`!upstream.ok → unavailable()`), o cliente devolve 401 NO_SESSION "A sua sessão terminou" sem apagar o cookie. | Copiar `forwardedFor(req)` de `login/route.ts` para `refresh` e `logout`. No BFF, mapear 429 do backend para 429 (não 502). Confirmar em staging se o `remoteAddr` é o IP real do cliente. Subir o limite de `/auth/refresh` ou tirá-lo do limite por IP (já tem rotação+reuso a proteger). |
| QA-10 | MÉDIO | `web/src/app/conta/page.tsx` `PAYMENT_STATUS` | [LI] O front conhece `PAID, PENDING, FAILED, MISMATCH, EXPIRED`. O backend produz `CREATED, PAID, FAILED, MISMATCH, REFUNDED, DISPUTED` (V1 e V10). `PENDING` e `EXPIRED` nunca existem; `CREATED`, `REFUNDED`, `DISPUTED` aparecem em inglês cru ("CREATED"). Um Multibanco por pagar mostra "CREATED", não "A aguardar pagamento". Também aparecem cliques abandonados em "Pagar" como linhas "CREATED". | `{ CREATED: "A aguardar pagamento", PAID: "Pago", FAILED: "Falhou", MISMATCH: "Em revisão", REFUNDED: "Reembolsado", DISPUTED: "Em disputa" }` (e ocultar `CREATED` com mais de 24 h ou `FAILED` sem pagamento). Tipar `PaymentView.status` como união. |
| QA-11 | MÉDIO | `web/src/lib/errors.ts` `fieldMessages`/`messageFor` vs `PtValidators`, `AuthService` | [LI] O backend envia códigos estáveis (`INVALID_PHONE`, `INVALID_NIF`, `INVALID_NAME`, `INVALID_TOKEN`, `INVALID_RESET_CODE`, `WITHDRAWAL_WAIVER_REQUIRED`, `PASSWORD_TOO_LONG`, `PASSWORD_EQUALS_EMAIL`, `UNSUPPORTED_FILE_TYPE`, `INVALID_IMAGE`) e o `Exceptions.kt` diz "o front mapeia por código, nunca pelo texto". O front mapeia pelo texto inglês do `detail`, e `fieldMessages` só reage a `code === "BAD_REQUEST"`, por isso os erros de telemóvel/NIF/nome nunca marcam o campo (só aparece a mensagem geral). Os testes `errors.test.ts` usam `BAD_REQUEST` falso, o que esconde o problema. | Mapear por `code` (tabela `CODE_MESSAGES`) e usar `err.code in {INVALID_PHONE:"phone",INVALID_NIF:"nif",INVALID_NAME:"fullName"}` em `fieldMessages`. Atualizar os testes para os códigos reais. |
| QA-12 | MÉDIO | `web/src/app/t/[slug]/page.tsx` `generate()` após `createGeneration` | [LI] `GenerationService.create` pode devolver 202 com `status: FAILED` (submit ao fornecedor falhou e já estornou). O front ignora o corpo: mostra toast "Vídeo na fila. Avisamos por email..." e vai para `/videos`, onde aparece "Falhou". | Ler `job.status`; se `FAILED`, mostrar erro "Não conseguimos gerar. Devolvemos X moedas." e ficar no ecrã. |
| QA-13 | MÉDIO | `web/src/components/CheckoutReturn.tsx` | [LI] Deteta pagamento por `balance > baseline` (sessionStorage). Um estorno de job falhado durante a espera faz "Pagamento confirmado" sem pagamento; gasto noutro separador atrasa a deteção. `GET /payments` já existe e devolve o estado real. | Fazer polling de `GET /payments?limit=5` e confirmar quando o pagamento mais recente passar a `PAID`. |
| QA-14 | MÉDIO | `web/src/lib/image.ts` `validatePhotoFile` | [LI] Rejeita > 10 MB ANTES de reduzir. Fotos de telemóvel recentes (HEIC/JPEG 48-200 MP) passam facilmente 10 MB e seriam aceites depois de reduzidas a 1600 px. Chrome não descodifica HEIC (`createImageBitmap` falha) e `file.type` de HEIC pode vir vazio: "Formato não suportado". | Aceitar até ~40 MB no cliente (o limite de 10 MB aplica-se ao ficheiro final) e tratar `type === ""` pela extensão. Teste unitário de `preparePhoto` com mock de `createImageBitmap`. |
| QA-15 | MÉDIO | `EmailService.sendAlreadyRegistered` | [LI] Link `${publicUrl}/login`; o front não tem rota `/login` (404). | Trocar por `${publicUrl}/` (o login é modal) ou criar `/login` que abra o modal. |
| QA-16 | BAIXO | `web/src/app/api/v1/[...path]/route.ts` | Cabeçalhos `Retry-After` do backend (429/503) não são reencaminhados; 429/503 do backend não têm corpo JSON. O cliente cai em `HTTP_429`/`HTTP_503` e ainda funciona (status). | Copiar `Retry-After` e, no BFF, gerar corpo `{code:"TOO_MANY_REQUESTS"}` quando vazio. |
| QA-17 | BAIXO | `domain/Domain.kt` `LedgerEntry` serializado direto em `/wallet/ledger` | Expõe `userId`, `idempotencyKey`, `refType`, `refId` ao cliente (o front só usa 5 campos). Não é falha de segurança grave (é do próprio utilizador) mas acopla o contrato ao modelo interno. | DTO `LedgerEntryView(id,kind,amount,balanceAfter,createdAt)`. |
| QA-18 | BAIXO | `web/src/lib/api/types.ts` | `PaymentView.status: string`, `PriceLine.jobType: string`, `TemplateView.category: string` frouxos. | Uniões TS para `status` e `jobType`. |

### 2.3 Falhas de lógica de negócio e de promessa (mesma numeração QA)
| ID | Sev. | Onde | Evidência | Correção sugerida (exata) |
|---|---|---|---|---|
| QA-01 | CRÍTICO | `provider/` só tem `SimulatedVideoProvider` (`@ConditionalOnProperty video-provider=simulated`, devolve `https://example.invalid/...`) | [LI] Em produção `VIDEO_PROVIDER` "por decidir" (runbook); sem adapter o app não sobe ou gera vídeos falsos. Custos de `job_prices` são estimativa. | Implementar adapter (fal/Kling) atrás de `VideoProvider`, cotação real, reajustar V-nova de `job_prices`, correr `PricingGuard`. VALIDAÇÃO HUMANA (custo). |
| QA-02 | CRÍTICO | `src/main/resources/consent/v2.pt-PT.txt` última linha; `web/src/lib/site.ts`; `ConsentSheet` | [LI] `ConsentSheet` renderiza todas as linhas de `consent.text`, incluindo "[RASCUNHO - rever com assessoria jurídica...]". `site.ts` usa `[a preencher]`. [CORRI] O build passa com isso. | Depois do parecer, remover a linha RASCUNHO do ficheiro (nova versão `v3` se o texto mudar, para forçar novo aceite). Em `next.config.ts` ou `site.ts`: `if (process.env.NODE_ENV==="production" && !process.env.NEXT_PUBLIC_LEGAL_NIF) throw new Error(...)`. |
| QA-03 | CRÍTICO | `VideoCard.tsx` ("avisamos por email", "Disponível até"), `t/[slug]/page.tsx` toast, `page.tsx` FAQ e "Como funciona" | [LI] Sem `sendVideoReady`/aviso de expiração em `EmailService`. `GenerationService.markSucceeded` guarda o link do fornecedor. ADR-017: "Nunca prometer 90 dias até copiar" (SEC-L2-06). | Opção A (recomendada): implementar cópia para o nosso storage + email "vídeo pronto" + job de aviso a 7 dias. Opção B: retirar as 3 frases e mostrar "Descarregue assim que estiver pronto" até A existir. |
| QA-04 | ALTO | `web/src/app/t/[slug]/page.tsx` `generate()` (guarda `busy` só depois de `await savePhoto/requireAuth/getPricing/getConsent`); `GenerationController.create` sem idempotência | [LI] `phase` só passa a `uploading` depois de várias esperas de rede; dois toques geram dois `POST /generations`, dois débitos (`job:{id}:debit` com ids diferentes), dois pedidos ao fornecedor. [INFERIDO] não reproduzido ao vivo. | Front: `const lock = useRef(false); if (lock.current) return; lock.current = true; try {...} finally {lock.current=false}` no início de `generate()` e desativar o botão já. Backend: header `Idempotency-Key` (UUID por tentativa) + coluna `generation_jobs.idempotency_key` com UNIQUE (user_id, key); repetição devolve o job original sem debitar. |
| QA-07 | ALTO | `AccountService.delete/anonymize`, `GenerationService.markSucceeded`, `JobWorker.purgeExpiredResults`, `JwtAuthFilter` | [LI] `anonymize` põe `purged_at` mas deixa jobs PROCESSING; `markSucceeded` volta a gravar `result_url`; o purge filtra `purged_at IS NULL`, por isso nunca limpa. `JwtAuthFilter` não consulta `deleted_at`: o JWT (≤15 min) ainda faz `POST /generations`. `failAndRefund` credita moedas a uma carteira anonimizada. | Em `anonymize`: `UPDATE generation_jobs SET status='FAILED', failure_reason='account_deleted' WHERE user_id=:u AND status IN ('PENDING','PROCESSING')` com estorno ignorado; em `markSucceeded` acrescentar `AND purged_at IS NULL`. No `JwtAuthFilter`/`create`: recusar se `users.deleted_at IS NOT NULL` (cache 30 s). |
| QA-08 | ALTO | `AssetService.store`, ausência de purga de `assets` | [LI] Fotos em `users/{id}/{asset}.jpg` nunca são apagadas fora do apagamento de conta; "Refazer" reutiliza `photoAssetId`. Contradiz o texto da UI e a minimização RGPD. | Definir política (ex.: apagar foto 24 h após o job terminar, ou X dias) e job `purgeStaleAssets`; mudar "Refazer" para pedir foto nova ou guardar com consentimento explícito. VALIDAÇÃO HUMANA (jurídico). |
| QA-09 | ALTO | Pipeline de resultado (inexistente); Termos §2; consentimento item 5 | [LI] Nenhum código aplica marca visível/C2PA ao ficheiro. Só `<span class="ai">` na UI. | Decidir com o jurista (AI Act art. 50, marca visível + metadados). Implementar no passo "copiar para o nosso storage" (QA-03) com ffmpeg `-metadata` + overlay. VALIDAÇÃO HUMANA. |
| QA-19 | MÉDIO | `StripeWebhookController.reverse` / `PaymentService.reverse` | [LI] `charge.refunded`/`dispute` antes de o crédito registar `stripe_payment_intent_id` → `row == null` → log e 200; o Stripe não reenvia. `async_payment_failed` não é tratado, o pagamento fica `CREATED`. | Gravar reversões órfãs numa tabela `payment_events_pending` (ou devolver 500 para o Stripe reenviar) e tratar `checkout.session.async_payment_failed` com `status='FAILED'`. |
| QA-20 | BAIXO | `web/src/app/conta/page.tsx`, `EmailService.sendAlreadyRegistered` | "Estorno", "roteiro", "Se foi você": pt-BR/ambíguo. | "Reembolso", "guião", "Se foi o próprio". |

Observação positiva: `register` não tem campos extra, o corpo de erro `ProblemDetail` (`code`, `detail`, `fields`) é lido corretamente, 204 é tratado, FormData é reutilizável no retry, e o Web Locks single-flight no refresh entre separadores está correto.

---

## 3. Matriz de regras de negócio

Legenda de teste: SIM = há teste que prova; PARCIAL = prova só uma parte; NÃO.

| # | Regra | Onde é aplicada [LI] | Teste | Casos-limite SEM teste |
|---|---|---|---|---|
| R1 | Cada utilizador só vê o que é seu | Todos os SELECT com `user_id = :u` (`GenerationService.get/list`, `PaymentService.history`, `LedgerService.history`, `assetKey`); `@AuthenticationPrincipal` | PARCIAL: `UserIsolationTest` (1 teste: pagamentos, carteira, vídeos) e `GenerationFlowTest.cannot use another user's asset` | `GET /generations/{id}` de outro (devia 404), `POST /consent` e `/me` cruzados, `DELETE /me` de outro, polling com token trocado. |
| R2 | Moedas só após webhook Stripe confirmar | `PaymentService.fulfill` (valor/moeda/sessão da NOSSA linha, nunca do payload; `paymentStatus=="paid"`); nenhum endpoint credita | SIM: `StripeWebhookTest` (assinatura inválida, duplicado, unpaid, mismatch, payload inflado, sessão diferente) | Webhook fora de ordem (`charge.refunded` antes do `completed`: o `reverse` não encontra o `payment_intent` e perde o evento, devolve 200, só log); `async_payment_failed` não tratado (MB WAY/Multibanco falhado fica `CREATED` para sempre); evento sem `client_reference_id` (200 silencioso). |
| R3 | Ledger imutável e idempotente | Trigger append-only (V1) + role runtime só INSERT/SELECT + `idempotency_key` única + `FOR UPDATE` | SIM: `LedgerServiceTest`, `DbPrivilegesTest` | `clawback` concorrente com `debit` do mesmo utilizador; chave idempotente com `ADJUSTMENT`. |
| R4 | Débito atómico antes da geração, estorno em falha | `GenerationService.create` (débito + insert na mesma tx), `failAndRefund` (lock da linha + chave `job:{id}:refund`), `JobWorker` (PENDING >5 min) | SIM: `GenerationFlowTest` (falha no submit, falha em processamento 2x worker, URL inválida, órfão) | 2 gerações simultâneas com saldo para 1 ao nível HTTP (só há teste de ledger); clique duplo (QA-04); crash entre débito e submit com o utilizador a repetir (cobra de novo, estorno chega ≤5 min). |
| R5 | Zero ação financeira automática sem validação humana | Reembolso/disputa: `reverse` só retira moedas não gastas; o que já foi gasto vai para `shortfall_coins` + log "REVISAO HUMANA"; app nunca move dinheiro | SIM: `PaymentReversalTest` | Reembolso parcial: só log (sem fila persistida além de logs); disputa ganha: moedas não são repostas (decisão humana, sem ferramenta). |
| R6 | Renúncia aos 14 dias registada | `createCheckout` exige `withdrawalWaiver` (400 `WITHDRAWAL_WAIVER_REQUIRED`); `payments.withdrawal_waiver_at`; email de confirmação em suporte duradouro (ADR-019) | SIM: `PortugalMarketTest` (recusa sem renúncia; email enviado uma vez) | Checkbox forçado por API sem ter visto o texto (a prova é só um timestamp, sem versão do texto da renúncia). VALIDAÇÃO HUMANA: o jurista confirma se a frase da checkbox cumpre o art. 17.º DL 24/2014. |
| R7 | Consentimento v2 antes da 1.ª geração | `ConsentService.requireAccepted` em `create` (403 `CONSENT_REQUIRED`); v1 já aceite não conta | SIM: `GenerationFlowTest.no consent blocks`, `PortugalMarketTest` (v2 em pt-PT) | v1→v2 (utilizador antigo); `POST /consent` com versão errada (400 `consent version`); texto com "[RASCUNHO...]" mostrado ao utilizador (QA-02). |
| R8 | Vídeos 90 dias | `markSucceeded` carimba `expires_at`; `get/list` escondem expirados; `purgeExpiredResults` | SIM: `LibraryRetentionTest` | O resultado é link do fornecedor (QA-03); job concluído depois de conta apagada (QA-07); fuso/relógio. |
| R9 | Vídeos ≤ 10 s | CHECK `template_max_duration` (V8); `VideoSanitizer -t 10` (`-c copy`) | SIM só para templates (`PortugalMarketTest`). Vídeo próprio: **IGNORADO** no Windows | 10,01 s: com `-c copy` o corte cai no pacote, a saída pode ficar ligeiramente acima de 10 s (a validar com ffmpeg real); vídeo sem faixa de vídeo; o front nunca envia vídeo próprio (caminho secundário morto). |
| R10 | PricingGuard (margem ≥ 1,5x sobre receita líquida) | `PricingGuard` no boot (preço sem IVA 23%, menos 2,9% + 25c) | SIM: `PortugalMarketTest.catalog is in euro and guard-approved` + arranque de todos os testes | Custos são ESTIMATIVA (65/100/15 c). MB WAY e Multibanco têm taxas diferentes de cartão; o guard usa só 2,9%+25c. VALIDAÇÃO HUMANA com cotação real. Etiqueta "≈ 1,50 € por vídeo" é fracionária: 100 moedas dão 3 vídeos (10 moedas sobram), preço efetivo 1,66 €. |
| R11 | Preço IVA incluído em EUR | V8 + `formatEur` + textos "IVA incluído" em precos, landing, PurchaseSheet, rodapé | SIM no backend; front: `format.test.ts` | Faturação certificada (ATCUD): não existe. VALIDAÇÃO HUMANA com contabilista. |

### 3.1 Fluxos ponta a ponta
| Fluxo | Passos verificados | Falhas / buracos |
|---|---|---|
| Registo → verificação | `register` 202 uniforme, token 24 h só hash, cooldown 60 s; `/verify-email` limpa o token do URL | Email "já registado" aponta para `/login` inexistente (QA-15). Página `/verify-email` estática: 2.º clique no link → "inválido ou expirado" (correto). |
| Login | 401 uniforme, 403 `EMAIL_NOT_VERIFIED` só com senha certa, lockout 5/15 min | QA-05 (contagem a dobrar). Mensagem 429 do login diz "aguarde 15 minutos" também para o 429 de IP (60 s). |
| Consentimento | `ensureConsent` antes do upload | Texto com RASCUNHO (QA-02). Item 4 do texto fala de "vídeo de referência que enviar" que o fluxo de templates não tem. |
| Compra | `checkout` cria linha + sessão Stripe; front só segue URL `*.stripe.com` | Duplo clique em "Pagar": `busy` evita no mesmo render, mas cada clique legítimo cria linha `CREATED` (QA-10). `.env.example` tem `STRIPE_SUCCESS_URL=.../dashboard?checkout=success`; o `next.config.ts` redireciona `/dashboard` para `/videos`, funciona, mas o runbook não diz o URL certo (usar `/videos?checkout=success`). |
| Webhook → saldo | Crédito idempotente, email pós-commit | Sem `async_payment_failed`; `checkout.session.expired` só fecha `CREATED`. |
| Geração | débito → submit → PROCESSING; polling 5 s | QA-04, QA-12. Sem `Idempotency-Key`. |
| Sucesso/falha/estorno | `failAndRefund` idempotente; UI "Devolvemos X moedas" | `failureReason` em inglês nunca é mostrado (ok). |
| Biblioteca → expiração | Cartão mostra "Disponível até", banda ≤7 dias, "Refazer" reutiliza a foto | QA-03 (promessas). "Descarregar" é `<a download target=_blank>` para URL de outro domínio: o atributo `download` é ignorado em cross-origin, abre noutra aba (BAIXO). |
| Apagar conta | Pede palavra-passe, apaga ficheiros, anonimiza, revoga sessões, aviso de moedas perdidas | QA-07, QA-08. Moedas por usar perdem-se: VALIDAÇÃO HUMANA (direito do consumidor a reembolso do saldo não gasto). |

### 3.2 Casos-limite pedidos: estado
| Caso | Estado |
|---|---|
| Duplo clique em pagar | Front: protegido no mesmo render; cria linhas `CREATED` extra. Backend: rate limit 5/min. Sem teste. |
| Duplo clique em gerar | **FALHA** (QA-04). |
| Webhook duplicado | Coberto (`StripeWebhookTest`). |
| Webhook fora de ordem | Reembolso antes do crédito: perdido (só log). Sem teste. |
| 2 gerações simultâneas, saldo para 1 | Garantido pelo `FOR UPDATE` e testado no ledger; sem teste HTTP/serviço de ponta a ponta. A 2.ª recebe 402; o front trata (abre compra). |
| Reembolso depois de gastar | Coberto (`shortfall`), sem ecrã/fila humana, só log. |
| MB WAY/Multibanco assíncrono | Crédito por `async_payment_succeeded` coberto; falha assíncrona não tratada; UI espera 3 min e depois alerta (some se o utilizador navegar); header não faz polling. |
| Checkout expirado | `expire` coberto; o utilizador não vê nada. |
| Saldo exatamente igual ao custo | Lógica `balance < cost` correta no front e `newBalance < 0` no backend; sem teste de fronteira. |
| 10,01 s | Não testado (ffmpeg ausente). |
| HEIC/WebP | Backend rejeita WebP (coberto); front converte WebP/HEIC quando o browser descodifica (sem teste); QA-14. |
| Sem verificação de email | 403 coberto; o front mostra "Reenviar". |
| Token expirado a meio | Refresh+retry correto para pedidos normais; incorreto para credenciais (QA-05). Upload com FormData reenvia bem. |
| Apagar conta com job em curso | **FALHA** (QA-07). |
| Sessão revogada | Refresh devolve 401, BFF apaga cookie, UI passa a anónimo; access token vale até 15 min (aceite no ADR-014), incluindo utilizador apagado. |

---

## 4. Estados do front

| Ecrã | Loading | Vazio | Erro | Sucesso | Notas |
|---|---|---|---|---|---|
| Landing `/` | `GridSkeleton` | "Estamos a preparar novas trends" | Card com "Tentar de novo" | Grelha | Preços/pacotes falham em silêncio (sem erro; secção some). |
| Trend `/t/[slug]` | Skeleton | "Esta trend já não está disponível" | Alert + mensagens por código; 402 abre compra; 403 CONSENT abre consentimento | Toast + `/videos` | QA-04, QA-12. Erro de pricing/pacotes não impede mostrar CTA com texto "Gerar vídeo" genérico. |
| Vídeos | Skeleton | "Ainda não tem vídeos" | Card + retry | Cartões com progresso | Polling falha em silêncio (mantém lista) bem; anónimo → prompt de login. Falha persistente de polling não avisa o utilizador. |
| Conta | Skeleton | "Ainda não há movimentos / compras" | Alert por secção | Mensagens "Dados guardados." | QA-10 (estados de pagamento). Ledger/pagamentos não recarregam depois de compra. |
| Registar / esqueci / verify | Botão "A…" | n/a | Alert + campo | CheckInbox / done | Cooldown de reenvio 30 s no front (backend 60 s: o reenvio aos 31-59 s é silenciosamente ignorado e a UI diz "Enviámos um novo email"). |
| Checkout return | Alert info "A confirmar..." | n/a | n/a | Toast "Pagamento confirmado" | 3 min de polling, depois alerta amarelo só na página atual. |

Respostas da API por código:
| Código | O utilizador vê | Avaliação |
|---|---|---|
| 401 (token) | refresh silencioso; se falhar: "A sua sessão terminou. Entre de novo." | OK, exceto QA-05/QA-06. |
| 403 `CONSENT_REQUIRED` | abre ConsentSheet | OK. |
| 403 `EMAIL_NOT_VERIFIED` | mensagem + "Reenviar" | OK. |
| 402 | "Não tem moedas suficientes" + abre compra | OK. |
| 409 `CONFLICT/IDEMPOTENCY_CONFLICT` | "Esta operação já foi registada" | Adequado; o backend quase não emite 409. |
| 429 | "Demasiados pedidos" / login "15 minutos" | Texto de login impreciso para 429 de IP. |
| 502/503 | "Serviço temporariamente indisponível" / checkout "Não foi cobrado nada" | OK. Mas `EXTERNAL_SERVICE_ERROR` após criar linha `payments`: marca `FAILED` ok. |
| 413 | "Use uma foto até 10 MB" | OK. |

Saldo: só é lido no arranque, no login, após gerar e no fim do polling de vídeos. **Não há polling do saldo**; durante o regresso do Stripe há 3 min de polling. Se o webhook demora (Multibanco horas/dias): 3 min de "A confirmar...", depois alerta "Ainda a aguardar... também recebe um email", e o header mostra "a aguardar pagamento" só enquanto `pendingPayment` (limpa ao recarregar). Depois disso o utilizador só vê as moedas ao recarregar ou gerar. Recomendação: `refreshBalance` ao voltar ao separador (`visibilitychange`) e no ecrã de vídeos.

---

## 5. Qualidade: resultados reais dos comandos

| Comando | Resultado |
|---|---|
| `.\gradlew.bat test` (1.ª execução devolveu UP-TO-DATE; repeti com `cleanTest test`) | BUILD SUCCESSFUL em 44 s, exit 0. 18 classes, **104 testes, 0 falhas, 0 erros, 7 ignorados** (`VideoSanitizerTest` 5/5 ignorados e `PhotoUploadTest` 2/5 ignorados: ffmpeg não instalado no Windows). |
| `npm run typecheck` (web) | `tsc --noEmit`, exit 0, sem erros. |
| `npm run lint` | `eslint .`, exit 0, sem avisos. |
| `npm test` | Vitest 5.1.2: 4 ficheiros, **36 testes, todos passam** (227 ms). Aviso do Vite sobre `vitest.config.ts` em ESM carregado como CommonJS (inofensivo; renomear para `.mts`). |
| `npm run build` | Next 16.5.1 Turbopack, compila, 12 páginas, exit 0. Rotas: `/`, `/conta`, `/cookies`, `/esqueci-palavra-passe`, `/precos`, `/privacidade`, `/registar`, `/t/[slug]` (dinâmica), `/termos`, `/verify-email`, `/videos`, `/api/auth/{login,logout,refresh}`, `/api/v1/[...path]`. |

### Testes fracos, mocks que escondem e código morto
- `errors.test.ts` usa `code: "BAD_REQUEST"` para erros que o backend envia com códigos próprios (`INVALID_PHONE`, `INVALID_TOKEN`...): o teste passa e o comportamento real (QA-11) falha. É o exemplo de mock que esconde o problema.
- Front: 36 testes só cobrem funções puras (`errors`, `format`, `pricing/image`, `validation`). **Zero testes** de `client.ts` (refresh, retry, single-flight), das rotas BFF (cookie, CSRF, allowlist, mapeamento de erros), de `CheckoutReturn`, do fluxo gerar. Os bugs QA-04/05/06/12/13 vivem exatamente nesses ficheiros.
- `UserIsolationTest` é 1 único teste para a regra mais importante do fundador.
- `PhotoUploadTest`/`VideoSanitizerTest` ignorados sem ffmpeg: o CI instala ffmpeg, mas aqui a regra "≤ 10 s" e "sem metadados de vídeo" não foi provada.
- Sem TODO/FIXME no código (procurei em `web/src` e `src/main`). `placeholder` aparece só como atributo HTML e em comentários SQL ("custos PLACEHOLDER").
- Código morto/quase morto: o ramo de vídeo próprio do backend (`referenceVideoAssetId`, `REFERENCE_VIDEO`) não tem UI; `GET /generations/{id}` não é usado pelo front; chaves `PENDING` e `EXPIRED` em `PAYMENT_STATUS`; `redirects()` `/dashboard`.
- `prototype/index.html` ainda presente (fora do build).

### Português e links
- Brasileirismos/anglicismos visíveis: "Estorno" (conta, ledger) → "Reembolso"/"Devolução"; "Adicionar roteiro" → "Adicionar guião"; email `sendAlreadyRegistered` "Se foi você" → "Se foi o próprio"; "trend" (anglicismo aceitável, mas mistura "trends" e "tendências"). "Ajuste" ok. O resto está em pt-PT (telemóvel, palavra-passe, descarregar, ecrã).
- Links: `/login` no email (QA-15, 404). Todos os links do rodapé e dos Termos existem (`/termos`, `/privacidade`, `/cookies`, `/precos`, Livro de Reclamações `https://www.livroreclamacoes.pt/`). `/dashboard` redireciona para `/videos`.
- Páginas legais: `legalName/NIF/morada/email` vêm de `NEXT_PUBLIC_*` e, se vazios, mostram literalmente `[a preencher]` nos Termos, Privacidade e rodapé. O build **passa** assim (é o que corri). Falta uma guarda que falhe o build de produção. `Privacidade` diz "O fornecedor concreto e as garantias serão identificados na versão final" (placeholder jurídico) e não indica prazo de conservação de dados de conta nem de fotografias.

---

## 6. Dados e legal na UI: promessa vs backend

| Promessa na UI | Onde | Backend | Veredicto |
|---|---|---|---|
| Vídeo "Disponível até {data}" (90 dias) | VideoCard, consentimento item 6, email de compra, Termos §7 | `expires_at = now + 90 d`, mas o `resultUrl` é o link do fornecedor (fal ≥ 7 dias, Replicate 1 h) e o ADR-017 diz não prometer | **FALHA** (QA-03). |
| "Avisamos por email quando estiver pronto" | Toast em `/t/[slug]`, VideoCard, landing "Como funciona" | `EmailService` só tem 5 emails (verificação, já registado, código, palavra-passe alterada, compra). Não há email de vídeo pronto | **FALSO** (QA-03). |
| "Avisamos quando estiver perto de expirar" | Landing FAQ | ADR-017: "aviso antes de expirar ainda não existe" | **FALSO** (QA-03). |
| "Se falhar, não paga / devolvemos as moedas" | Várias | `failAndRefund` idempotente, testado | OK. |
| Preço IVA incluído, em euros | Landing, preços, PurchaseSheet, rodapé, email | Preços V8 com IVA 23% | OK (arredondamento fracionário "≈ por vídeo" BAIXO). Fatura certificada em falta. VALIDAÇÃO HUMANA. |
| Renúncia aos 14 dias | Checkbox no PurchaseSheet, Termos §5, preços, FAQ | `withdrawal_waiver_at` + email duradouro | OK. VALIDAÇÃO HUMANA do texto. |
| "Todos os vídeos são identificados como Gerado por IA" | Termos §2, consentimento item 5, etiqueta nos cartões e no stage | Só etiqueta CSS; o ficheiro não leva marca visível nem metadados | **INSUFICIENTE** (QA-09). VALIDAÇÃO HUMANA (AI Act art. 50). |
| 18+ | Checkbox no registo, consentimento item 2, Termos §3 | `adult_declared_at` e `@AssertTrue`; ADR-020 aceita só declaração | OK conforme decisão do fundador. Sem verificação, risco de menores/terceiros: moderação não existe (SEC-L2-04). |
| Consentimento antes da 1.ª geração | ConsentSheet | `requireAccepted` | OK, mas mostra o texto "[RASCUNHO...]" (QA-02). |
| "Removemos a localização da foto" | `/t/[slug]` | `ImageSanitizer` + redução no cliente | OK. |
| "A sua foto só serve para gerar este vídeo" | `/t/[slug]`, Privacidade | Foto fica no storage indefinidamente e é reutilizada em "Refazer" | **INCONSISTENTE** (QA-08). |
| Livro de Reclamações | Rodapé, Termos §9, email de compra | Link para livroreclamacoes.pt | OK. VALIDAÇÃO HUMANA: confirmar se a empresa tem de registar-se na plataforma e aderir a uma entidade RAL concreta. |
| Cookies | Banner + `/cookies` | Só cookie essencial `mm_rt`; sem medição | OK. |
| "Moedas não expiram" | Email de compra | Sem expiração no backend | OK, mas não consta dos Termos. |
| Apagar conta | Aviso de moedas perdidas, registos fiscais mantidos | Anonimiza; ledger/payments mantidos | OK, com QA-07/QA-08. VALIDAÇÃO HUMANA sobre perda de saldo. |

### Em falta para lançar (VALIDAÇÃO HUMANA assinalada)
1. Adapter real de vídeo + cotação real e reajuste de `job_prices` (V8 é estimativa). **VALIDAÇÃO HUMANA (dinheiro).**
2. Copiar o resultado para o nosso storage (SEC-L2-06) antes de manter qualquer promessa de 90 dias; só então apagar o objeto em `purgeExpiredResults`.
3. Email "vídeo pronto" e aviso de expiração (ou retirar as frases da UI).
4. Parecer jurídico: consentimento v2, Termos, Privacidade (responsável, DPO, fornecedor de IA, DPA, cláusulas-tipo, prazos de conservação), perda de saldo na apagação, texto da renúncia. **VALIDAÇÃO HUMANA (jurídico).**
5. Preencher `NEXT_PUBLIC_LEGAL_*` e remover a linha "[RASCUNHO...]" do ficheiro de consentimento só depois do parecer; fazer o build de produção falhar se `[a preencher]` aparecer.
6. Marca de IA nos ficheiros (marca visível e/ou C2PA/metadados). **VALIDAÇÃO HUMANA (jurídico).**
7. Direitos de imagem/música/coreografia dos templates (ADR-016). **VALIDAÇÃO HUMANA (jurídico).**
8. Stripe: confirmação escrita do suporte sobre "moedas/créditos" (bloqueia), ativar MB WAY/Multibanco, webhook com `checkout.session.async_payment_failed` além dos 5 eventos do runbook, URLs de sucesso/cancelamento `/videos?checkout=...`. **VALIDAÇÃO HUMANA (dinheiro).**
9. Faturação certificada (ATCUD/AT) com contabilista. **VALIDAÇÃO HUMANA (fiscal).**
10. Fila humana para reembolsos parciais, `shortfall_coins > 0`, MISMATCH e disputas (hoje só log). **VALIDAÇÃO HUMANA (dinheiro).**
11. Política de retenção de fotos (apagar após X dias ou após job concluído) e moderação (SEC-L2-04).

---

## 7. Testes em falta (priorizados)

**P0 (antes de qualquer tráfego)**
1. Front: `client.ts` com `fetch` mockado: 401 de credenciais não chama refresh (QA-05); 401 de token chama refresh uma vez e repete; refresh em paralelo é single-flight; 429 no refresh não limpa sessão.
2. Front/BFF: `refresh` e `logout` reencaminham `X-Forwarded-For`; 429 do backend passa como 429; cookie só é apagado em 401/400.
3. Front: duplo clique em "Gerar vídeo" produz 1 só `POST /generations` (QA-04). Backend: `Idempotency-Key` repetido devolve o mesmo job e debita 1 vez; 2 `POST /generations` concorrentes com saldo para 1 → 1 sucesso e 1 `402`, saldo final ≥ 0.
4. Backend: conta apagada com job PROCESSING → depois do `markSucceeded`, `result_url` fica NULL (QA-07); access token de utilizador apagado devolve 401.
5. Backend: reembolso total depois de gastar (`shortfall`) e reembolso parcial deixam registo persistente para revisão humana.
6. Contrato: teste que serializa `JobView`, `PaymentView`, `CoinPackage`, `TemplateView`, `ProfileResponse`, `ConsentStatus`, `ProblemDetail` e compara com os tipos TS (snapshot partilhado) para apanhar mudanças de campo/enum.

**P1**
7. Webhook fora de ordem (`charge.refunded` antes do crédito) e `async_payment_failed`; `payment_status=unpaid` seguido de `async_payment_succeeded` com saldo (parte existe) e depois email.
8. Saldo exatamente igual ao custo (30 moedas → 0) e custo +1; `scenery` e `script` a somar.
9. `UserIsolationTest` ampliado: `GET /generations/{id}`, `POST /generations` com `photoAssetId` de outro, `/me/export`, `/consent`, upload cruzado.
10. Vídeo: instalar ffmpeg no CI do Windows ou usar container para correr os 7 ignorados; teste de 10,01 s e de vídeo longo (saída ≤ 10 s + tolerância).
11. `CheckoutReturn`: confirmar por `GET /payments`, não por saldo; estorno concorrente não gera falso "confirmado".
12. `preparePhoto`: HEIC sem `type`, WebP, PNG com transparência, ficheiro > 10 MB que fica < 3,5 MB reduzido.

**P2**
13. Estados de ecrã (Testing Library): erro/vazio/loading de landing, vídeos, conta.
14. Consentimento: v1→v2; texto não contém `[RASCUNHO`/`[a preencher]` em build de produção.
15. Rate limit: 11.ª chamada `/auth/refresh` de IPs diferentes vs mesmo IP.
16. E2E (Playwright) com Stripe CLI em modo teste: compra por cartão, Multibanco pendente, MB WAY falhado.

---

## 8. O que NÃO consegui verificar
- Comportamento real em ambiente (Vercel + Railway): se `remoteAddr` é o IP do cliente, limite de corpo de 4,5 MB na Vercel com ficheiros reais, cookies cross-site. QA-06 é inferência do código.
- Stripe real: eventos de MB WAY/Multibanco (tempos, `async_payment_failed`), URL de sucesso para Multibanco, taxas reais por método.
- ffmpeg: corte a 10 s, 10,01 s, remuxe de MOV/HEIC de vídeo (7 testes ignorados neste Windows).
- Qualquer fornecedor de vídeo (não existe adapter); retenção e custo reais.
- Layout/estados visuais num browser (não subi serviços nem abri o front; li o código dos componentes). Acessibilidade, responsividade e i18n de `Sheet`, `Fields`, `PreviewVideo` não foram auditados.
- Conteúdo jurídico (suficiência dos Termos, Privacidade, consentimento, renúncia, AI Act): fora do meu âmbito, marcado VALIDAÇÃO HUMANA.
- Segurança (CSRF, SSRF, SSTI, JWT, rate-limit bypass por XFF forjado no proxy): outra auditoria; só referi o ponto XFF porque afeta o contrato do BFF.
- Cérebro (MCP `cerebro`): não consultei estado/decisões/lições por ser sub-agente com as tools diferidas; usei `memory/decisions.md` (ADR-001..020) como fonte de decisões. Não li `fundador/` nem `cofre`.
- Não criei contas, não paguei, não fiz downloads, não executei docker compose, não editei código.
