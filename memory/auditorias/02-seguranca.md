/hm-security AUDIT REPORT
Nivel: L2 (dinheiro + dados pessoais + fotos de rosto + upload + multi-utilizador, UE)
Projeto: MotionMe (backend Kotlin/Spring Boot 4.1 + BFF Next.js 16.5 em `web/`)
Data: 2026-12-15
Auditor: Tomas Braganca (leitura de codigo + PoCs locais; nenhum servico novo exposto, nada editado)

## RESUMO EXECUTIVO

Findings: 0 CRITICO, 3 ALTO, 12 MEDIO, 7 BAIXO (22 no total)
Dominios auditados: 1 Container/Infra, 2 OWASP Top 10, 3 API Top 10, 4 Auth/Sessao, 5 Protecao de dados/RGPD, 6 Dependencias, 7 Secrets, 8 Logging, 9 Business logic, 10 Cripto, 11 Upload, 13 Isolamento multi-utilizador. Dominio 12 (LLM) nao se aplica: nao ha LLM proprio (so provedor de video por tras de `VideoProvider`).
**Veredicto: BLOQUEADO** para trafego real. Motivos: SEC-01 (account takeover viavel por brute-force do codigo de reposicao), SEC-02 (fotos de rosto retidas sem prazo e apagamento incompleto, RGPD) e SEC-03 (face-swap sem moderacao, ja conhecido como SEC-L2-04 e ainda aberto). Nenhum e uma falha "de dinheiro": o nucleo financeiro (ledger, webhook, debito antes da geracao) esta solido.

O que esta realmente bem (verificado, nao assumido):
- BOLA/IDOR: todas as queries de dados do utilizador filtram por `user_id` do JWT (`GenerationService.get/list/assetKey`, `LedgerService`, `PaymentService.history`, `AccountService`). Nao ha endpoint que leia assets por id. Nenhum endpoint recebe `userId` do cliente.
- Ledger: wallet com `FOR UPDATE` + `CHECK balance >= 0` + chave idempotente unica + triggers append-only + role de runtime sem UPDATE/DELETE no ledger. Debito e job na mesma transacao, estorno idempotente.
- Webhook Stripe: assinatura HMAC sobre corpo cru com limite de 256 KB, moedas/valor/moeda vem da NOSSA linha `payments`, MISMATCH nao credita, replay nao credita duas vezes (chave `purchase:{id}` no ledger).
- Sessao: refresh opaco 256 bits, so SHA-256 no banco, rotacao atomica, reuso revoga a familia, reset/troca de senha revoga todas as familias. BFF: cookie httpOnly, Path=/api/auth, SameSite=Lax, CSRF por Origin, allowlist de rotas, `API_BASE_URL` server-only e https obrigatorio.
- Supply chain/segredos: `npm audit` = 0 vulnerabilidades; varredura de padroes de segredo no repo = 0 achados; imagem Docker sem `.env`/chaves, usuario `app` (uid 101), rootfs read-only, `cap_drop ALL`, `no-new-privileges`, mem/pids limitados.

## POR DOMINIO

[DOMINIO 1]: Container & Infraestrutura
- .dockerignore: PASS (exclui .env*, .git, build; `web/` nao e containerizado, vai para Vercel)
- Multi-stage / non-root / sem dev server: PASS (verificado com `docker run`: uid=101(app); `HEALTHCHECK` real com DB+S3)
- Build secrets: PASS (`docker history` sem ARG/ENV de segredo)
- Base image: FAIL (BAIXO) tags flutuantes `eclipse-temurin:21-jdk-alpine`, `postgres:16-alpine`; `apk upgrade` torna o build nao reprodutivel -> SEC-17
- Runtime compose: PASS para `app`; `db`/`storage` sem read_only/cap_drop (so dev, portas em 127.0.0.1) -> SEC-17
- Credenciais do dono do schema no ambiente da app: FAIL (MEDIO) -> SEC-13
- Guards de producao dependem de `SPRING_PROFILES_ACTIVE=prod`: FAIL (MEDIO) -> SEC-08
- DB SSL: PASS condicional (so se o profile for prod)

[DOMINIO 2]: OWASP Top 10
- A01 Access control: PASS (deny-by-default, so /auth/**, /webhooks/stripe, /actuator/health, GETs de catalogo sao publicos)
- A02 Cripto: PASS (bcrypt 12, HS256/512 com segredo >= 32 bytes, `MessageDigest.isEqual` no codigo de reset). Menor: SEC-20
- A03 Injection: PASS (JdbcClient parametrizado em todo o codigo; `RuntimeRoleProvisioner` usa `format(%I,%L)` no servidor; ffmpeg sem shell, argumentos em lista, ambiente limpo)
- A04 Insecure design: FAIL -> SEC-01, SEC-05, SEC-09, SEC-11
- A05 Misconfiguration: PASS com ressalvas (CSP do BFF com `unsafe-inline`: SEC-12; health sem cache: SEC-15)
- A06 Componentes: PASS (npm audit 0; OSV de 133 artefatos Gradle ja reportado a 0 na auditoria anterior; nao reexecutado)
- A07 Auth: FAIL -> SEC-01, SEC-04, SEC-05, SEC-10, SEC-14
- A08 Integridade: PASS (Jackson `fail-on-unknown-properties`, migracoes versionadas)
- A09 Logging: FAIL (BAIXO) -> SEC-16
- A10 SSRF: PASS (sem fetch de URL do utilizador; ffmpeg com `-protocol_whitelist file`; `API_BASE_URL` fixo; result_url so https e nunca e buscada pelo servidor)

[DOMINIO 3]: API Top 10
- API1 BOLA: PASS (ver acima; matriz completa abaixo)
- API2 Broken auth: FAIL -> SEC-01
- API3 Propriedades: PASS (`failOnUnknown`; `GET /wallet/ledger` devolve `userId`/`idempotencyKey` do proprio utilizador: BAIXO, SEC-20)
- API4 Consumo de recursos: FAIL -> SEC-09, SEC-15, SEC-04
- API5 Funcao: PASS (nao ha admin; `templates` so por migracao)
- API6 Fluxos sensiveis: FAIL -> SEC-01, SEC-07, SEC-11
- API7 SSRF: PASS
- API8/9: PASS (versionado /api/v1, TRACE/actuator/swagger fechados na auditoria L2 anterior; `ls` de rotas do BFF = allowlist)
- API10 Consumo inseguro: PASS (result_url validada, ver SEC-21 para o residual)

[DOMINIO 4]: Auth & Sessao
- Armazenamento de senha, politica 12..72 bytes, lockout por conta 5/15min: PASS
- Refresh com rotacao + reuso: PASS (concorrencia testada pelo projeto; single-flight no cliente)
- Reposicao por codigo: FAIL (ALTO) -> SEC-01
- Enumeracao: FAIL (MEDIO, timing) -> SEC-05; pre-hijacking -> SEC-10
- Revogacao: PASS (refresh imediato; access ate 15 min, aceito em ADR-014)
- MFA: FAIL (MEDIO, carry) -> SEC-14

[DOMINIO 5]: Dados pessoais / RGPD
- Consentimento versionado, IP so como HMAC: PASS (texto e RASCUNHO, pendente juridico)
- Retencao de fotos/videos de referencia: FAIL (ALTO) -> SEC-02
- Apagamento de conta: FAIL parcial (ALTO) -> SEC-02
- Exportacao: FAIL parcial (BAIXO) -> SEC-19
- TLS/HSTS: PASS (HSTS no BFF 2 anos e no backend 1 ano)

[DOMINIO 6]: Dependencias
- `npm audit` em `web/`: PASS (0 vulnerabilidades, next 16.5.1; lockfile presente)
- Gradle: sem lockfile nem verificacao de dependencias -> SEC-17
- CI sem SCA e sem o `web/`: FAIL (BAIXO) -> SEC-17

[DOMINIO 7]: Secrets
- Repo (src, web/src, scripts, compose, .env.example): PASS (0 padroes sk_live/AKIA/ghp_/whsec_/BEGIN KEY; 0 password= literal fora de testes)
- `.env` local: so chaves de teste (sk_test_, whsec placeholder), ignorado pelo .gitignore e pelo .dockerignore
- Git history: NAO VERIFICAVEL: o diretorio NAO e um repositorio git (sem `.git`) -> SEC-17
- Placeholders `change-me-*` aceites em producao: BAIXO -> SEC-20

[DOMINIO 8]: Logging
- Sem PII/segredo nos logs: PASS (hash curto do e-mail, UUIDs)
- Eventos de seguranca: FAIL (BAIXO) -> SEC-16

[DOMINIO 9]: Business logic
- Debito antes da geracao, estorno, race de dois debitos, saldo negativo: PASS
- PricingGuard: PASS com ressalva (custos sao PLACEHOLDER; margem folga de 1,4 centimos) -> SEC-22
- Webhook estados / chargeback: FAIL -> SEC-06, SEC-07
- Geracao sem consentimento: PASS (`consent.requireAccepted` antes do debito, versao exata)

[DOMINIO 10]: Criptografia
- bcrypt 12, SHA-256 para tokens de alta entropia, HMAC-SHA256 com subchave derivada, SecureRandom: PASS
- Codigo de 6 digitos (20 bits) como unico fator de reposicao: FAIL -> SEC-01
- Entropia do JWT_SECRET nao validada: BAIXO -> SEC-20

[DOMINIO 11]: Upload
- Magic bytes, re-codificacao (EXIF/GPS/polyglot eliminados), 16 MP, 2 em paralelo, chave gerada no servidor, ffmpeg com `-c copy`, whitelist de protocolo, formato forcado, timeout, dir 0700: PASS
- Quota/exaustao de recursos: FAIL (MEDIO) -> SEC-09

[DOMINIO 13]: Isolamento multi-utilizador (sem tenants)
- Matriz BOLA: PASS em todos (ver "Matriz de autorizacao")

## MATRIZ DE AUTORIZACAO (revisao de codigo, todos os endpoints)

| Endpoint | Escopo por | Resultado |
|---|---|---|
| GET /me, PUT /me, POST /me/password, GET /me/export, DELETE /me | principal do JWT, `deleted_at IS NULL` | PASS |
| GET /wallet, /wallet/ledger | `WHERE user_id = :u` | PASS |
| GET /payments, POST /payments/checkout | `WHERE p.user_id`; checkout cria linha do proprio user | PASS |
| GET /generations, /generations/{id} | `id AND user_id`; 404 uniforme | PASS |
| POST /generations | foto/video exigem `user_id` + `kind`; template ativo; consentimento | PASS |
| POST /assets | grava sempre com o user do JWT; sem GET de asset | PASS |
| GET/POST /consent | principal | PASS |
| GET /templates, /coin-packages, /pricing | publico, sem dados de utilizador, sem custo do provedor | PASS |
| POST /webhooks/stripe | assinatura | PASS |

## FINDINGS DETALHADOS

### SEC-01
  ID: SEC-01
  Severidade: ALTO
  Dominio: 4 Auth/Sessao + 10 Cripto + 9 Business logic
  Onde: `service/AuthService.kt:109-125` (forgotPassword: codigo `random.nextInt(1_000_000)`, cooldown 60 s), `:133-160` (resetPassword: contador de tentativas), `security/RateLimitFilter.kt:31` (chave `ip:auth:${remoteAddr}`)
  Vulnerabilidade: a reposicao de senha e protegida so por um codigo de 20 bits. O limite "5 tentativas por codigo" nao e atomico: o `UPDATE ... SET attempts = attempts + 1 WHERE id = (SELECT ... AND attempts < 5 ...)` avalia a subconsulta uma vez; pedidos concorrentes que arrancam antes do primeiro commit passam todos. Alem disso, um atacante pede um codigo novo a cada 60 s (cada pedido zera o orcamento, `AuthService.kt:121` invalida o anterior e cria linha nova com attempts=0), e o unico freio entre contas e o limitador por IP, que chaveia no endereco completo (um /64 IPv6 da 2^64 "IPs") e nao tem orcamento por conta para o endpoint de reset.
  Impacto: account takeover (wallet com moedas pagas, biblioteca de videos com rosto do titular, dados pessoais incl. NIF). Sem alerta ao titular ate o sucesso (o e-mail "senha alterada" so chega depois).
  PoC (executada): em Postgres 16 descartavel (container sem portas), 60 clientes `pgbench` com o UPDATE exato do codigo contra uma linha com attempts=0: resultado `attempts = 60` nas 3 rodadas (60 palpites validos contra UM codigo; o teste do projeto, `five wrong codes lock the code`, so cobre o caso sequencial). Aritmetica: com N palpites paralelos por codigo e um codigo novo por minuto, P(sucesso/min) = N/1.000.000; N=1000 (um unico pedido com 1000 conexoes concorrentes, ou 100 IPs x 10) -> 0,1 %/min, ~76 % em 24 h por conta-alvo. Nao executado ponta-a-ponta contra o servico: o container local em `127.0.0.1:8080` e uma build antiga (schema V5, sem /forgot-password) e eu nao subo servicos novos.
  Fix:
  1) Teto atomico (testado no mesmo Postgres: 60 paralelos -> `attempts = 5` nas 3 rodadas). Repetir a condicao no WHERE externo para ser reavaliada apos o lock:
  ```kotlin
  """UPDATE password_reset_codes SET attempts = attempts + 1
     WHERE attempts < 5 AND used_at IS NULL AND expires_at > now()
       AND id = (SELECT id FROM password_reset_codes
                 WHERE user_id = :u AND used_at IS NULL AND expires_at > now()
                 ORDER BY created_at DESC LIMIT 1)
     RETURNING id, code_hash"""
  ```
  2) Orcamento por CONTA independente de codigos novos (reutiliza `RateLimitStore`, fail-closed):
  ```kotlin
  // em forgotPassword (antes de gerar) e em resetPassword (antes do UPDATE)
  if (store.hit("reset:${user.id}", 3600) > 10) throw TooManyRequestsException()
  ```
  e, ao falhar o codigo, `store.hit("reset-fail:${user.id}", 86400)`; acima de 15 falhas/24 h bloquear reposicao por codigo por 24 h e exigir link de e-mail.
  3) Subir a entropia: codigo de 8 caracteres base32 (40 bits) ou, melhor, trocar por link com token de 256 bits (mesmo mecanismo ja existente em `email_verification_tokens`).
  4) Limitador por IP agregado: `ipKey = if (addr is IPv6) first 64 bits else addr`.
  5) Notificar o titular quando houver >= 3 codigos pedidos/hora ("alguem esta a tentar repor a sua senha").
  Referencia: OWASP ASVS 2.5.x/2.8.x, API2:2023, CWE-307, CWE-362

### SEC-02
  ID: SEC-02
  Severidade: ALTO
  Dominio: 5 Protecao de dados / RGPD (art. 5(1)(e), 9, 17)
  Onde: `service/JobWorker.kt:60-67` (`purgeExpiredResults` so apaga o link do VIDEO), `service/AccountService.kt:100-125` (`delete`/`anonymize`), `service/AssetService.kt:87-97` (sem expiracao), `service/GenerationService.kt:130-143` (`markSucceeded`)
  Vulnerabilidade:
  a) Fotos de rosto (potencialmente dado biometrico, art. 9) e videos de referencia ficam em `users/{id}/*` PARA SEMPRE: nao ha `expires_at` em `assets` nem job de purga; o consentimento v2 diz "apenas para gerar o video que pedi". A retencao de 90 dias so cobre o link do resultado.
  b) Apagamento incompleto: se `storage.delete` falha, so se loga a chave (`:108`) e a conta e anonimizada; como `credentials()` exige `deleted_at IS NULL`, nao ha segundo passo: a foto fica orfa sem retry. Permanecem em BD: linhas `assets` (storage_key, sha256 da foto, tamanho), `generation_jobs.scenery_prompt` e `script` (texto livre, pode ter PII), `consents.ip_hash`.
  c) Corrida: um job PROCESSING na hora do apagamento e concluido depois por `JobWorker.pollProcessing` -> `markSucceeded` regrava `result_url` e `expires_at` mesmo com `purged_at` ja preenchido; como `purgeExpiredResults` filtra `purged_at IS NULL`, o link do video de uma pessoa apagada nunca mais e limpo.
  d) Os 3 pontos acima ignoram o provedor de IA: foto e video recebem URL pre-assinado de 1 h (`GenerationService.kt:94`) e nao ha clausula/DPA nem pedido de apagamento ao provedor.
  Impacto: violacao de limitacao de conservacao e do direito ao apagamento para o dado mais sensivel do produto; exposicao em caso de breach do bucket de fotos que ja deviam ter sido apagadas; sancao ate 4 % do volume de negocios (art. 83(5)).
  PoC: (a) `grep -rn "DELETE FROM assets\|storage.delete" src/main` -> unica chamada de apagamento e `AccountService.delete`; nenhum agendador toca `assets`. (c) sequencia: criar job PROCESSING -> `DELETE /me` -> provedor devolve Succeeded -> `markSucceeded` atualiza (a clausula `status IN ('PENDING','PROCESSING')` nao olha `purged_at`) -> `result_url` volta a ser nao nulo com `purged_at` setado. Nao reproduzido ao vivo (stack local desatualizada).
  Fix:
  - Migracao V11: `ALTER TABLE assets ADD COLUMN purge_after timestamptz, ADD COLUMN purged_at timestamptz;` (+ GRANT UPDATE em `assets` no `RuntimeRoleProvisioner.GRANTS`). Foto: `purge_after = now() + interval '7 days'` apos o ultimo job que a usa (ou apagar logo apos SUCCEEDED/FAILED, refazer pede nova foto); video de referencia do utilizador: igual.
  - Worker de purga com retry (mesmo padrao de `purgeExpiredResults`): seleciona `purge_after <= now() AND purged_at IS NULL FOR UPDATE SKIP LOCKED`, `storage.delete(key)` e so entao marca `purged_at`; falha => tenta de novo no tick seguinte e alerta.
  - `AccountService.delete`: em vez de logar e seguir, marcar todos os `assets` do utilizador com `purge_after = now()` na MESMA transacao do `anonymize` (o worker garante a remocao), e `UPDATE generation_jobs SET scenery_prompt = NULL, script = NULL, status = CASE WHEN status IN ('PENDING','PROCESSING') THEN 'FAILED' ELSE status END`.
  - `markSucceeded`: acrescentar `AND purged_at IS NULL` e `AND user_id IN (SELECT id FROM users WHERE deleted_at IS NULL)`.
  - Reduzir TTL do URL pre-assinado para 15 min e registar DPA/clausulas-tipo com o provedor antes do go-live (acao humana).
  Referencia: GDPR art. 5(1)(e), 9, 17; ASVS V8

### SEC-03
  ID: SEC-03
  Severidade: ALTO (carry-over de SEC-L2-04; nao ha codigo novo que o mitigue)
  Dominio: 9 Business logic / abuso
  Onde: `service/GenerationService.kt:51-85` (sceneryPrompt/script vao direto ao provedor), `consent/v2.pt-PT.txt` (checkbox unico), ADR-020
  Vulnerabilidade: nenhuma moderacao de entrada (foto/prompt) nem de saida; a unica barreira e uma declaracao de que a foto e propria ou autorizada e que a pessoa tem 18+. O texto livre `sceneryPrompt` (500 chars) e `script` (2000) e enviado tal qual ao modelo generativo. Sem verificacao de que a foto e do proprio (liveness/match), sem canal de denuncia/remocao, sem rate limit de abuso por conta alem de 10 geracoes/min.
  Impacto: deepfake nao consensual (incl. sexual/menores), difamacao e burla com o rosto de terceiros; responsabilidade do operador (AI Act art. 50, DSA, Codigo Penal art. 192/193-A) e risco de perda do processador de pagamentos (Stripe lista de negocios restritos, ja assinalado no runbook).
  PoC: `grep -rniE "moderat|nsfw|safety|report|denunc" src/main` -> sem resultados. Qualquer conta verificada envia a foto de um terceiro e gera.
  Fix: antes do go-live, (1) moderacao do provedor ativada e tratada como falha com estorno (ja previsto em ADR-020: ligar quando o adapter existir); (2) filtro de entrada nos prompts (lista bloqueante + classificador) com 400 antes do debito; (3) endpoint `POST /api/v1/reports` + e-mail do responsavel; (4) marca de IA visivel/C2PA na saida; (5) limite diario por conta (`user:gen:day`, ex.: 30) e flag `users.blocked_at` consultada em `GenerationService.create`. Decisao juridica/produto: marcar como acao "VALIDACAO HUMANA".
  Referencia: OWASP LLM/abuse, AI Act art. 50, GDPR art. 6/9

### SEC-04
  ID: SEC-04
  Severidade: MEDIO (NAO CONFIRMADO em producao; sobe para ALTO se confirmado)
  Dominio: 3 API4 Consumo de recursos / 4 Auth
  Onde: `security/RateLimitFilter.kt:31`, `controller/ConsentController.kt:30` (ambos `request.remoteAddr`), `application.yml:18` (`forward-headers-strategy: native`), `web/src/app/api/v1/[...path]/route.ts:62-63`, `web/src/app/api/auth/login/route.ts:36-39`
  Vulnerabilidade: o backend nunca ve o IP do browser. O BFF (Vercel) reenvia o primeiro valor de `X-Forwarded-For`, mas o backend so honra `X-Forwarded-For` de proxies internos (Tomcat `RemoteIpValve`, `internal-proxies` por defeito = redes privadas). O hop Vercel -> Railway edge -> app entrega como `remoteAddr` o IP de saida da Vercel (compartilhado por todos os utilizadores) ou o do edge. Consequencias: (a) o limite de 10 pedidos/min em `/auth/**` passa a ser GLOBAL por IP de saida da Vercel: 10 pedidos/min do atacante deixam todos os utilizadores sem login/registo (DoS de autenticacao); (b) o `ip_hash` da prova de consentimento e sempre o mesmo, sem valor probatorio; (c) se o segundo cenario ocorrer (Railway preserva `X-Forwarded-For` do cliente e o BFF e contornavel chamando o backend direto), o IP e forjavel e o limitador por IP perde efeito.
  Impacto: negacao de servico de login em massa com custo trivial; prova de consentimento inutil.
  PoC: nao reproduzivel localmente (sem Vercel/Railway). Teste deterministico para staging: de 2 redes diferentes, 11 `POST /api/auth/login` com e-mails distintos; se a 2a rede recebe 429 sem ter excedido o limite, a hipotese (a) esta confirmada.
  Fix: autenticar o BFF perante o backend e so entao confiar no IP que ele reporta.
  ```ts
  // BFF (route.ts e login/route.ts): assinar o IP
  const ts = Math.floor(Date.now()/1000).toString();
  const sig = crypto.createHmac("sha256", process.env.BFF_SHARED_SECRET!).update(`${ts}.${ip}`).digest("hex");
  headers["X-Client-IP"] = ip; headers["X-Client-IP-Ts"] = ts; headers["X-Client-IP-Sig"] = sig;
  ```
  ```kotlin
  // backend: filtro que, se a assinatura (HMAC, janela de 60 s, comparacao constant-time) for valida, substitui remoteAddr
  // por X-Client-IP via HttpServletRequestWrapper; caso contrario usa o remoteAddr real. Agregar IPv6 em /64.
  ```
  Alternativa: IPs estaticos da Vercel + `server.tomcat.remoteip.internal-proxies=<regex dos IPs>`. Verificar em staging o que o edge da Railway faz com `X-Forwarded-For` (anexa ou preserva) antes de escolher.
  Referencia: API4:2023, ASVS 2.2.1, CWE-348

### SEC-05
  ID: SEC-05
  Severidade: MEDIO
  Dominio: 4 Auth (enumeracao de utilizadores)
  Onde: `service/AuthService.kt:111-114` (forgot), `:136-139` (reset)
  Vulnerabilidade: o "iguala o tempo de resposta" esta invertido. Para e-mail INEXISTENTE o codigo faz um `bcrypt` (~180 ms), para e-mail EXISTENTE nao faz nenhum (so SELECT/INSERT, ~5 ms; o e-mail e enviado em thread). Em `reset-password` o utilizador existente com codigo errado tambem responde em ms. A diferenca e de uma ordem de grandeza.
  Impacto: qualquer pessoa descobre que e-mails tem conta (alvo para SEC-01, phishing, credential stuffing). O 202 uniforme e o login 401 uniforme ficam sem efeito.
  PoC: medido contra a build local: login com e-mail inexistente (percorre bcrypt) = 0,18-0,35 s; resposta sem bcrypt = 5 ms. Em `forgotPassword`, existente = caminho sem bcrypt (~5 ms) vs inexistente = bcrypt (~180 ms): `for e in alvo1@x alvo2@x; do curl -w '%{time_total}\n' -o /dev/null -X POST .../auth/forgot-password -d '{"email":"'$e'"}' ...; done` e comparar. (Nao corri contra o codigo atual, a build local nao tem o endpoint; o calculo vem do codigo.)
  Fix: custo constante e independente da existencia, sem bcrypt falso: tornar o trabalho de ambos os ramos igual com um piso de latencia e fazer tudo assincrono.
  ```kotlin
  fun forgotPassword(email: String) {
      val t0 = System.nanoTime()
      try { /* logica atual, SEM o encoder.matches falso */ } finally {
          val remaining = TARGET_NANOS - (System.nanoTime() - t0)   // ex.: 250 ms
          if (remaining > 0) Thread.sleep(remaining / 1_000_000)
      }
  }
  ```
  (mesmo padrao em `resetPassword`; em `resendVerification`). Preferivel: so enfileirar a tarefa e responder logo, com resposta e latencia independentes do ramo.
  Referencia: ASVS 2.5.x / 2.2.x, CWE-208, CWE-204

### SEC-06
  ID: SEC-06
  Severidade: MEDIO
  Dominio: 9 Business logic (webhook)
  Onde: `service/PaymentService.kt:143-160` (`fulfill`), `:172-181` (`reverse`), `controller/StripeWebhookController.kt:75-90`
  Vulnerabilidade:
  a) `fulfill` so sai cedo se `status == "PAID"`. Um `checkout.session.completed`/`async_payment_succeeded` reenviado depois de `REFUNDED`/`DISPUTED` reexecuta o UPDATE e volta o pagamento a `PAID` (moedas NAO sao recreditadas porque a chave `purchase:{id}` do ledger e idempotente: o dinheiro esta protegido, o estado nao). `reversed_at`/`clawback_coins` ficam incoerentes e o e-mail de confirmacao de compra e reenviado.
  b) Ordem de eventos: `charge.refunded`/`charge.dispute.created` que chegam antes de `checkout.session.completed` (Stripe nao garante ordem) encontram `stripe_payment_intent_id` ainda nulo (`reverse` devolve false e o controller responde 200: Stripe nao reenvia); o `completed` seguinte credita moedas de um pagamento ja reembolsado/contestado.
  c) Nao tratados: `checkout.session.async_payment_failed`, `charge.dispute.closed` (ganha/perdida), reembolso parcial so em log.
  Impacto: moedas gratis num caso raro de ordem invertida (reembolso/disputa de MB WAY/Multibanco ou cartao em segundos); contabilidade incoerente.
  PoC: unitario: criar pagamento, `fulfill` -> `reverse(REFUNDED)` -> `fulfill` de novo: `status` volta a `PAID` e `clawback_coins` mantem-se (chave do ledger evita novo credito). Para (b): `reverse(pi)` antes de `fulfill` -> `false` e depois `fulfill` credita.
  Fix:
  ```kotlin
  // fulfill: so credita a partir de estados nao terminais
  if (status != "CREATED" && status != "FAILED") return FulfillResult.ALREADY_PAID   // PAID/REFUNDED/DISPUTED/MISMATCH
  // reverse: se nao achar pelo PI, procurar pela sessao/charge e, se ainda assim nao existe, devolver 5xx para o Stripe reenviar
  if (row == null) throw IllegalStateException("reversal before fulfilment")   // controller -> 500 -> retry do Stripe
  ```
  e gravar `stripe_payment_intent_id` ja no `checkout.session.created` (ou buscar o PI via `Session.retrieve` ao reverter). Tratar `charge.dispute.closed` (won -> reativar para revisao humana) e `async_payment_failed` (-> FAILED). Teste novo para ambas as ordens.
  Referencia: ASVS 1.11 (business logic), CWE-841

### SEC-07
  ID: SEC-07
  Severidade: MEDIO
  Dominio: 9 Business logic (fraude)
  Onde: `service/PaymentService.kt:172-190`
  Vulnerabilidade: chargeback/reembolso apos gastar as moedas gera `shortfall_coins` e uma linha de log "REVISAO HUMANA", mas nao ha nenhuma consequencia automatica nem alerta: a conta continua a poder comprar e gerar. O ciclo "comprar -> gerar todos os videos -> contestar" e repetivel. Nao ha fila nem notificacao para o fundador.
  Impacto: perda direta = custo do provedor + taxa de disputa do Stripe (~EUR 15 por disputa), repetivel por conta.
  PoC: `PaymentReversalTest` cobre o clawback; nao ha teste nem codigo que bloqueie apos `shortfall_coins > 0` (`grep -rn "blocked" src/main` -> vazio).
  Fix: V11 `ALTER TABLE users ADD COLUMN blocked_at timestamptz`; em `reverse`, se `taken < coins`, `UPDATE users SET blocked_at = now()`; `createCheckout` e `GenerationService.create` devem lancar 403 `ACCOUNT_BLOCKED` se `blocked_at IS NOT NULL`; enviar e-mail/alerta ao fundador (acao "VALIDACAO HUMANA", nunca reembolso automatico) com paymentId, shortfall e conta.
  Referencia: OWASP business logic abuse, CWE-840

### SEC-08
  ID: SEC-08
  Severidade: MEDIO
  Dominio: 1 Container/Infra + 2 A05
  Onde: `db/DbSslGuard.kt:11`, `email/EmailService.kt:90` (`acceptsProfiles("prod")`), `Dockerfile:14-19` (sem profile por defeito), `logback-spring.xml`, `docs ADR-005`
  Vulnerabilidade: todas as travas de seguranca (SSL do banco, e-mail real obrigatorio, logs JSON) so existem com `SPRING_PROFILES_ACTIVE=prod`, que o Dockerfile e o `railway.json` nao fixam; o runbook deixa-o a cargo do operador. Se faltar, o app sobe sem SSL no DB e com `EMAIL_PROVIDER=log`: `LogEmailSender` imprime nos logs os tokens de verificacao e os CODIGOS DE REPOSICAO DE SENHA (quem le logs toma contas, cf. SEC-01). Alem disso o ADR-005 afirma que "em prod sem adapter real o app NAO sobe"; no codigo nao existe esse guard: `VIDEO_PROVIDER=simulated` arranca em qualquer profile e entregaria URLs `https://example.invalid/...` a clientes pagantes.
  Impacto: configuracao esquecida = vazamento de credenciais de reposicao nos logs, trafego de BD sem TLS, clientes cobrados por videos falsos.
  PoC: `SPRING_PROFILES_ACTIVE` ausente + `EMAIL_PROVIDER=log` -> o app inicia (nenhum `check` dispara). `grep -rn "simulated" src/main` mostra apenas o proprio provider.
  Fix: inverter a logica (seguro por defeito):
  ```kotlin
  val relaxed = env.acceptsProfiles(Profiles.of("local","test","dev"))
  if (!relaxed) { check(sslmode...) ; check(props.email.provider == "resend"); check(props.videoProvider != "simulated") }
  ```
  e `ENV SPRING_PROFILES_ACTIVE=prod` no Dockerfile (o compose sobrepoe com `local`). Fazer o `LogEmailSender` redigir o corpo (so destinatario e assunto) e nunca imprimir codigos.
  Referencia: CIS Docker 4.x, ASVS 14.1, CWE-1188

### SEC-09
  ID: SEC-09
  Severidade: MEDIO
  Dominio: 11 Upload + 3 API4
  Onde: `service/AssetService.kt:46-97`, `security/UserRateLimitFilter.kt:23-27`, `docker-compose.yml` (`tmpfs /tmp:400m`, `mem_limit 1g`)
  Vulnerabilidade: nao ha quota por utilizador (numero ou bytes) nem por dia: cada conta verificada pode enviar 10 uploads/min de ate 10 MB (foto) ou 50 MB (video) para sempre; criar contas e gratis e sem anti-automacao (SEC-11). Alem disso o video e escrito 3 vezes em /tmp (spool + `in` + `out`) e as esperas pelo semaforo (ate 10 s) mantem o spool no disco; tmpfs conta para a memoria do container, de modo que poucos uploads paralelos esgotam os 400 MB do tmpfs/1 GB e causam 500/OOM-kill, derrubando tambem login e webhook.
  Impacto: negacao de carteira (custo de storage e egress ilimitado) e de servico (esgotar tmpfs/RAM) a partir de contas gratuitas.
  PoC (por calculo, nao executada para nao saturar o ambiente): 8 conexoes paralelas com video de 50 MB = 8x(50 spool) + 2x(50 in + 50 out) = 600 MB > 400 MB de tmpfs.
  Fix: V11 `assets.size_bytes` ja existe: antes de aceitar, `SELECT coalesce(sum(size_bytes),0), count(*) FROM assets WHERE user_id=:u AND purged_at IS NULL` e recusar acima de ex. 200 MB / 40 ficheiros (413/429); semaforo com `tryAcquire` ANTES de `file.transferTo`; `server.tomcat.max-swallow-size`/`spring.servlet.multipart.max-file-size` coerentes (50 MB e 55 MB hoje); considerar upload direto para o storage com URL pre-assinada + validacao assincrona.
  Referencia: API4:2023, CWE-770

### SEC-10
  ID: SEC-10
  Severidade: MEDIO
  Dominio: 4 Auth (pre-hijacking de conta)
  Onde: `service/AuthService.kt:42-64` (`register`), `:54` (`ON CONFLICT (lower(email)) DO NOTHING`)
  Vulnerabilidade: um atacante regista o e-mail da vitima com uma senha sua (a conta fica nao verificada). Quando a vitima se regista mais tarde, o `ON CONFLICT DO NOTHING` descarta a senha e o perfil que a vitima escolheu e reenvia o link de verificacao para a conta do atacante. A vitima verifica, a conta fica ativa com a senha do atacante, que entra de imediato (login com a senha que escolheu) e obtem uma sessao de ate 30 dias antes de a vitima perceber e usar "esqueci a palavra-passe" (que revoga tudo).
  Impacto: sessao do atacante na conta da vitima durante a janela; perfil (nome/NIF/telemovel) controlado pelo atacante; a vitima fica confusa. Nao compromete dinheiro por si.
  PoC: A: `POST /auth/register` {email=v@x, senha=S1}. V: `POST /auth/register` {email=v@x, senha=S2}; V abre o link; A: `POST /auth/login` {v@x, S1} -> 200 com tokens; V: login com S2 -> 401.
  Fix: no ramo `existing && !verified`, substituir `password_hash` e o perfil pelos novos e revogar tokens/sessoes antigos, e apagar contas nao verificadas ha mais de 24 h:
  ```kotlin
  jdbc.sql("UPDATE users SET password_hash=:p, full_name=:n, phone=:ph, nif=:nif WHERE id=:id AND email_verified_at IS NULL")...
  sessions.revokeAllForUser(existing.id)
  ```
  mais um job de purga `DELETE FROM users WHERE email_verified_at IS NULL AND created_at < now() - interval '24 hours'` (com a tabela wallets/tokens em cascata ou explicita; adicionar DELETE no GRANTS).
  Referencia: ASVS 2.1.x, "Pre-hijacking Attacks on Web User Accounts" (Sudhodanan/Paverd 2022), CWE-287

### SEC-11
  ID: SEC-11
  Severidade: MEDIO
  Dominio: 4 / 3 API6 Fluxos sensiveis
  Onde: `AuthController.kt:34-49` (register, forgot, resend)
  Vulnerabilidade: nao ha CAPTCHA/prova de trabalho/Turnstile em registo, `forgot-password` e `resend-verification`. Cada pedido gera um e-mail para um terceiro (1/min por conta-alvo no forgot, 1 por endereco novo no register) e `forgot-password` invalida o codigo ja enviado ao titular.
  Impacto: e-mail bombing e danificacao da reputacao do dominio de envio (Resend), contas falsas em massa (alimenta SEC-09), e griefing: um atacante pode invalidar o codigo legitimo de um utilizador a cada 60 s.
  PoC: laco com 10 req/min por IP x N IPs; ou IPv6 /64 (SEC-01/04).
  Fix: Cloudflare Turnstile (ou hCaptcha) verificado no BFF/backend nas 3 rotas; orcamento global de e-mails/hora por dominio de destino; nao invalidar o codigo anterior se ainda e valido (reenviar o mesmo codigo dentro da janela).
  Referencia: API6:2023

### SEC-12
  ID: SEC-12
  Severidade: MEDIO
  Dominio: 2 A05 / A03 (XSS defense in depth)
  Onde: `web/next.config.ts:14-15` (`script-src 'self' 'unsafe-inline'`, `style-src 'unsafe-inline'`), `web/src/lib/api/client.ts` (access JWT em memoria)
  Vulnerabilidade: sem nonce, qualquer XSS (hoje nao encontrei vetor: sem `dangerouslySetInnerHTML`, `innerHTML`, `eval`; URLs do provedor validadas com `isHttpsUrl`) executa e le o access token em memoria e chama a API em nome do utilizador (inclui `DELETE /me` se a senha for conhecida pelo atacante, `POST /payments/checkout`, `GET /me/export`). `img-src https:` e `media-src https:` permitem exfiltracao por pedido de imagem.
  Impacto: baixo hoje, alto no dia em que entrar um vetor de XSS ou um script de terceiros (analytics). O README documenta como trade-off aceite.
  PoC: nenhum vetor de injecao encontrado (revisao de `href=`/`src=`/`innerHTML`); finding de defesa em profundidade.
  Fix: CSP com nonce via `middleware.ts` + `strict-dynamic` (paginas dinamicas) ou hashes de SRI para os poucos scripts inline do Next; `img-src 'self' data: blob: https://<cdn-do-provedor>` e `media-src` restrito aos dominios reais do provedor/templates; `Cross-Origin-Resource-Policy: same-site`.
  Referencia: ASVS 14.4.x, CSP Level 3

### SEC-13
  ID: SEC-13
  Severidade: MEDIO
  Dominio: 1.4 Database / 2 A05 (carry-over SEC-C residual)
  Onde: `application.yml:13-17` (`spring.flyway.user/password` no mesmo processo), `docker inspect motionme-app-1` (DB_USER/DB_PASSWORD no ambiente da app)
  Vulnerabilidade: o Flyway roda no mesmo processo, logo a credencial da role DONA do schema (que pode `ALTER`/`DROP`/desligar o trigger append-only do ledger) esta no ambiente do servico exposto. Uma RCE ou leitura de `/proc/self/environ` entrega isso. Confirmado no container em execucao.
  Impacto: um comprometimento da app reescreve o ledger e apaga evidencias; a separacao de roles do ADR-011 so protege contra SQL injection/bug.
  PoC: `docker inspect motionme-app-1 --format '{{range .Config.Env}}{{println .}}{{end}}' | grep -c '^DB_PASSWORD='` -> 1.
  Fix: migracao como job de pre-deploy da Railway (servico separado com `DB_USER`) e remover `DB_USER/DB_PASSWORD` do servico da app (`spring.flyway.enabled=false` no runtime); ja previsto no ADR-011.
  Referencia: ASVS 14.1, CIS PostgreSQL

### SEC-14
  ID: SEC-14
  Severidade: MEDIO (carry-over SEC-L2-05)
  Dominio: 4 Auth
  Onde: ausencia (sem MFA); `LedgerKind.ADJUSTMENT` so por codigo (`LedgerService.credit/clawback`), sem endpoint admin
  Vulnerabilidade: conta com moedas pagas e fotos de rosto protegida so por senha; sem MFA nem alerta de login em dispositivo novo. Nao ha fluxo humano de ajuste de saldo (dupla aprovacao).
  Impacto: ATO por credential stuffing (lockout por conta mitiga, nao elimina) tem acesso a dados e moedas.
  Fix: TOTP/WebAuthn opcional (obrigatorio para qualquer futuro painel admin), e-mail "novo login" com IP/UA, e fluxo de ajuste com 2 aprovadores quando existir.
  Referencia: ASVS 2.8

### SEC-15
  ID: SEC-15
  Severidade: MEDIO
  Dominio: 3 API4
  Onde: `config/SecurityConfig.kt:46` (health publico), `storage/StorageHealthIndicator.kt`, `application.yml:36-41`
  Vulnerabilidade: `GET /actuator/health` e publico, sem rate limit e sem cache; cada pedido executa a verificacao de BD (usa uma conexao do pool de 10) e um `HeadBucket` no S3 (custo e latencia).
  Impacto: amplificacao: um flood anonimo esgota o pool Hikari e atrasa login/webhook, ou gera faturacao de requests no bucket. O healthcheck do Railway (15 s) tambem martela o bucket.
  PoC: `ab -n 5000 -c 100 http://host/actuator/health` e observar `hikaricp_connections_pending`/p99 do login (nao executado).
  Fix: `management.endpoint.health.cache.time-to-live: 10s`; separar liveness (sem dependencias) para o Railway e manter a prova profunda so interna/autenticada; incluir `/actuator/health` na regra por IP.
  Referencia: API4:2023

### SEC-16
  ID: SEC-16
  Severidade: BAIXO
  Dominio: 8 Logging
  Onde: `security/LoginAttemptLimiter.kt`, `AuthService.kt:87-101`, `AccountService.kt`, ausencia de `AuditLog`
  Vulnerabilidade: so ha log de falha de login, bloqueio, reuso de refresh e apagamento. Faltam: login com sucesso, pedido/uso do codigo de reposicao, troca de senha, novo checkout, MISMATCH/reversao (esta em ERROR, bem) e IP/UA em qualquer evento (decisao de "sem PII" que impede forense).
  Impacto: impossivel reconstruir um incidente de ATO ou provar a origem de um abuso.
  Fix: `security.audit` logger com `event=login_ok|reset_requested|reset_ok|password_changed user=<uuid> ip_hmac=<hmac(ip)> ua_hash=<h>`; reter 90+ dias; alerta em `refresh_token_reuse`, >=3 `reset_requested`/h por conta e qualquer `MISMATCH`.
  Referencia: ASVS 7.x

### SEC-17
  ID: SEC-17
  Severidade: BAIXO
  Dominio: 6 Supply chain / 1 Container / 7 Secrets
  Onde: raiz do projeto (sem `.git`), `Dockerfile:1,11`, `docker-compose.yml:36`, `.github/workflows/ci.yml`, `gradle/wrapper/gradle-wrapper.properties`
  Vulnerabilidade: (1) o diretorio NAO e um repositorio git: nao ha historico, nem trilha de auditoria, nem como varrer o git history; o `.github/` nao tem efeito. (2) Imagens por tag flutuante (`eclipse-temurin:21-*-alpine`, `postgres:16-alpine`) e `apk upgrade` sem versao. (3) Sem `gradle.lockfile` nem `gradle/verification-metadata.xml`; wrapper sem `distributionSha256Sum`. (4) CI roda so `./gradlew build`: sem OSV/`npm audit`/gitleaks, sem job do `web/` (lint, typecheck, vitest, audit); `actions/*@v4` por tag, nao por SHA; sem dependabot. (5) `db`/`storage` do compose sem `read_only`/`cap_drop` (dev local, bound 127.0.0.1).
  Impacto: build nao reprodutivel, dependencia comprometida entra sem alerta, e nenhum segredo commitado seria detectado.
  Fix: `git init` + 1o commit antes de qualquer push (confirmar que `.env` esta ignorado); pinar imagens por digest; `./gradlew dependencies --write-locks` e `--write-verification-metadata sha256`; `distributionSha256Sum` no wrapper; CI com `gitleaks`, `osv-scanner`, `npm ci && npm audit --omit=dev && npm run lint && npm run typecheck && npm test`; actions por SHA; Dependabot semanal.
  Referencia: SLSA L1-2, CIS Docker 4.x

### SEC-18
  ID: SEC-18
  Severidade: BAIXO
  Dominio: 2 A05 / 3 API4 (BFF)
  Onde: `web/src/app/api/v1/[...path]/route.ts:66-71,76`, `web/src/app/api/auth/logout/route.ts:13-19`, `login/route.ts:36-39`, `lib/server/session.ts:30-33`
  Vulnerabilidade: (a) o limite de 12 MB so confere `Content-Length`; um pedido chunked sem esse cabecalho e lido todo por `req.arrayBuffer()` antes do teste do tamanho (limite real e o da Vercel); (b) GETs de catalogo repassam a query string inteira e sao cacheaveis no CDN: `?x=<aleatorio>` fura o cache e martela a origem sem autenticacao; (c) `decodeURIComponent(token)` no logout pode lancar 500 com cookie malformado; (d) `X-Forwarded-For` do cliente e usado tal qual (primeiro valor): na Vercel e reescrito pela plataforma, fora dela e forjavel; (e) o cookie nao usa prefixo `__Secure-`.
  Impacto: pequeno; (b) e DoS barato contra o backend.
  Fix: ler o corpo com limite em stream (`req.body.getReader()` com contador); para GETs de catalogo reconstruir a query so com chaves permitidas (`category`, `limit`); `try/catch` no logout; `__Secure-mm_rt`.
  Referencia: API4:2023

### SEC-19
  ID: SEC-19
  Severidade: BAIXO
  Dominio: 5 RGPD
  Onde: `service/AccountService.kt:79-95` (export), `consent/v2.pt-PT.txt` item 7
  Vulnerabilidade: a exportacao (art. 15/20) omite pagamentos, lista de ficheiros enviados (assets), `scenery_prompt`/`script`, e o consentimento nao tem endpoint de retirada (so o apagamento total).
  Fix: acrescentar `payments`, `assets` (sem chave de storage), prompts/scripts e `users.*` ao export; `DELETE /consent` que bloqueia novas geracoes e agenda a purga das fotos.
  Referencia: GDPR art. 7(3), 15, 20

### SEC-20
  ID: SEC-20
  Severidade: BAIXO
  Dominio: 2 A02 / 4
  Onde: `security/JwtService.kt:17-20`, `security/JwtAuthFilter.kt`, `dto` / `domain.LedgerEntry`, `.env.example`
  Vulnerabilidade: `JWT_SECRET` so valida `>= 32 bytes` (nao entropia nem placeholders; `change-me-db-app-password` passa o minimo de 16 do DB); o filtro JWT nao consulta `deleted_at`, logo uma conta apagada continua a poder chamar `POST /payments/checkout` e `POST /generations` ate 15 min; `GET /wallet/ledger` devolve `userId`/`idempotencyKey` internos; JWT sem `jti`.
  Fix: recusar em prod valores contendo `change-me`/`changeme` e segredos com poucos caracteres distintos; verificar `deleted_at` no `JwtAuthFilter` com cache de 30 s; DTO proprio para o extrato (`kind, amount, balanceAfter, createdAt`).
  Referencia: ASVS 6.4, API3:2023

### SEC-21
  ID: SEC-21
  Severidade: BAIXO (carry-over SEC-L2-06)
  Dominio: 2 A08/API10
  Onde: `GenerationService.kt:130-143`, `S3ObjectStorage.presignGet`
  Vulnerabilidade: o resultado e um link do provedor (retencao 1 h a 7 dias): a promessa de 90 dias nao e cumprivel e o prazo de apagamento fica fora do nosso controlo. URLs pre-assinados de 1 h com a foto/video em claro vao para o provedor.
  Fix: copiar o resultado para o nosso bucket ao concluir (URL assinado curto no GET), apagar na purga; TTL do presign = 15 min.
  Referencia: GDPR art. 28, ASVS 12.x

### SEC-22
  ID: SEC-22
  Severidade: BAIXO (negocio)
  Dominio: 9 Business logic
  Onde: `db/migration/V8__eur_portugal.sql`, `service/PricingService.kt:50-72`
  Vulnerabilidade: `PricingGuard` valida margem 1,5x sobre custos que sao PLACEHOLDER e com a taxa do cartao (2,9 % + 25 c). Conta no pior pacote: MAX = 3,297 c/moeda liquida; MOTION_TRANSFER (30 moedas) = 98,9 c contra 65 c x 1,5 = 97,5 c: folga de 1,4 centimos. Qualquer subida de custo ou taxa Multibanco/MB WAY diferente e margem negativa sem que o app caia depois do boot; estornos por falha e disputas nao entram.
  Fix: so subir o trafego depois de atualizar os custos com cotacao real e simular margem com taxa de falha/estorno/chargeback; validar o guard num job diario (alerta se a margem < 1,3x).
  Referencia: metrica de negocio (ROAS/margem)

## O QUE NAO CONSEGUI VERIFICAR

- Nao testei o servico atual ao vivo: o container em `127.0.0.1:8080` e uma build de 14/12 18:16 (schema V5; sem /forgot-password, /reset-password, /me, templates) e eu nao subo servicos novos nem recrio a stack. Os achados de SEC-01 a SEC-07, 09 e 10 vem de leitura do codigo atual; so a corrida do contador (SEC-01) foi reproduzida (Postgres 16 descartavel, sem portas) e o fix verificado nele.
- Timing real de enumeracao (SEC-05): medi o custo do bcrypt (0,18-0,35 s) e do caminho sem bcrypt (5 ms) na build local, mas nao os endpoints novos.
- Comportamento do edge Railway/Vercel com `X-Forwarded-For` e se o IP do cliente chega ao app (SEC-04); IPv6 no edge; bucket privado em producao (so o SeaweedFS local foi testado antes: 403 sem credencial).
- Fluxo Stripe com chaves de teste reais, eventos fora de ordem, Multibanco/MB WAY (SEC-06 por analise).
- `gradlew test` nao executado (nao era necessario para os achados; a suite cobre o caso sequencial do reset e do webhook).
- Git history/segredos historicos: nao ha `.git`. Varredura apenas da arvore atual.
- Trivy/OSV: nao reexecutados (permissao unica consumida); confio no resultado anterior (alpine 3.24.4 e app.jar com 0 vulnerabilidades corrigiveis, OSV 0 advisories).
- Dominios fora do alcance: parecer juridico (RGPD/AI Act/IVA), faturacao certificada, provedor de video real, DPA, WAF/DDoS da Vercel/Railway, backups/PITR do Postgres, rotacao de segredos.
- Cerebro (MCP) nao consultado nesta execucao: a tarefa pediu so a auditoria e o relatorio.

## RECOMENDACOES

1. Prioridade 1: resolver antes de qualquer deploy com utilizadores reais (ALTO em fluxo critico)
   - SEC-01: teto atomico de tentativas (SQL verificado), orcamento por conta, codigo maior ou link com token, IPv6 /64. ~1 dia.
   - SEC-02: purga de fotos/videos com retry + apagamento transacional + corrida do `markSucceeded` + DPA. ~2 dias (parte juridica e acao humana).
   - SEC-03: moderacao de entrada/saida, canal de denuncia, marca de IA, bloqueio de conta (`users.blocked_at`). Depende do provedor e do juridico (acao "VALIDACAO HUMANA").
2. Prioridade 2: ate 48 h depois do 1o deploy de staging
   - SEC-04: validar em staging o IP que o backend ve; implementar IP assinado pelo BFF.
   - SEC-08: seguro por defeito (profile prod no Dockerfile, guard de `simulated`, LogEmailSender sem codigos). SEC-05 (latencia constante). SEC-06 e SEC-07 (estados do webhook e bloqueio apos chargeback).
3. Prioridade 3: proximo sprint
   - SEC-09 (quotas), SEC-10 (pre-hijacking + purga de nao verificados), SEC-11 (Turnstile), SEC-12 (CSP com nonce), SEC-13 (migracao fora do runtime), SEC-14 (MFA), SEC-15 (health com cache), e os BAIXO 16-22. Antes de qualquer push: `git init`, lockfiles Gradle, SCA no CI incluindo `web/`.
4. Reexecutar esta auditoria (com stack nova e testes ao vivo de SEC-01/04/05/06) depois de fechar 1 e 2.

Auditoria incompleta ate os pontos "nao verificado" serem fechados em staging. Veredicto atual: BLOQUEADO.
