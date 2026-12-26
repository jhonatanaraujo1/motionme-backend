# Decisoes (ADRs)

## ADR-001 Backend Kotlin + Spring Boot + JDBC (sem JPA)
Padrao da casa (fittrainly). O nucleo e financeiro: precisa de SQL explicito (SELECT ... FOR UPDATE, CHECK, triggers).
JPA esconderia exatamente o que precisa ser auditavel. JdbcClient (Spring 6.1) mantem o codigo curto.

## ADR-002 Ledger append-only + wallet com lock de linha
`ledger_entries` imutavel (trigger bloqueia UPDATE/DELETE/TRUNCATE), `idempotency_key` UNICA, `wallets.balance` com CHECK >= 0.
Todo movimento trava a wallet (FOR UPDATE), checa a chave, grava entrada e atualiza saldo na mesma tx.
Alternativa descartada: saldo derivado de SUM(ledger) a cada leitura (lento e sem ponto de lock natural).
Chaves: `purchase:{paymentId}`, `job:{jobId}:debit`, `job:{jobId}:refund`.

## ADR-003 Pagamento: Stripe Checkout hospedado + webhook assinado
Sem tocar dados de cartao (escopo PCI minimo). Metodos dinamicos do Stripe permitem Pix/cartao (assume conta Stripe BR e BRL).
Moedas vem da linha `payments` congelada no checkout, nunca do payload. Valor/moeda divergentes => MISMATCH, nada creditado.
Reembolso/chargeback: NAO automatico (regra de casa). Fluxo manual: humano decide no Stripe; ajuste de saldo futuro via ADJUSTMENT com aprovacao humana.

## ADR-004 Debito antes, estorno em falha, worker de reconciliacao
Cobrar antes protege contra custo de provedor sem receita. Falha => estorno idempotente. Crash entre debito e submit => JobWorker estorna PENDING > 5 min.
Risco residual aceito: provedor aceitou o job mas o app caiu antes de gravar o provider_job_id (custo perdido, usuario reembolsado).

## ADR-005 Provedor de video atras de interface (VideoProvider)
Mercado de motion transfer muda rapido e preco varia. Adapter por vendor, escolhido por VIDEO_PROVIDER. Em prod sem adapter real o app NAO sobe
(`simulated` so em dev/teste). Primeira feature a construir: escolher vendor com cotacao real e atualizar `job_prices.est_provider_cost_cents`.

## ADR-006 Uploads: validacao por conteudo + consentimento versionado
Magic bytes (jpeg/png/webp, mp4/mov), limites 10MB foto / 50MB video, nome original descartado, chave de storage gerada no servidor.
Geracao exige aceite da versao vigente do termo de uso de imagem (HMAC do IP, nao IP em claro). Texto atual e RASCUNHO: revisar com juridico.
Risco de produto (deepfake/likeness): moderacao automatica e verificacao de que a foto e do proprio usuario NAO existem ainda.

## ADR-007 Seguranca baseline (atualizado apos /hm-security L1, 2026-12-14)
JWT HS512 (TTL 60 min, sem refresh/revogacao ainda), BCrypt custo 12, senha 12-72 bytes, CORS por env sem '*',
headers (CSP none, HSTS, frame DENY, nosniff), erros sem stack/mensagem interna (4xx do MVC mantem status), secrets so por env.
Rate limits: auth por IP (10/min) + lockout por CONTA (5 falhas/15 min, independe de IP/XFF) + por USUARIO em checkout (5/min), upload (10/min), geracao (10/min).
Webhook Stripe: corpo <= 256 KB lido antes da assinatura; sessao Stripe deve bater com a registrada. Eventos de seguranca logados sem PII (hash do e-mail).
Container: non-root, read_only, cap_drop ALL, no-new-privileges, mem 768m.

## ADR-009 Plataforma: Spring Boot 4.1 + Kotlin 2.3 (decidido na auditoria)
Boot 3.3.6 estava fora de suporte OSS e arrastava dezenas de advisories (Tomcat 10.1.33, Spring Security, Jackson, Netty, Logback).
Migrado para Boot 4.1.3 (Tomcat 11, Spring 7, Jackson 3, Testcontainers 2). OSV: 0 advisories em 133 artefatos. Reexecutar OSV a cada release.
JWT usa jjwt-gson (evita Jackson 2 legado).

## ADR-008 Custo como restricao de design
PricingGuard no boot (margem minima 2x no pior caso de desconto). Custos de provedor atuais sao PLACEHOLDER ate cotacao real.
Providers retornam URL temporaria do resultado; copiar para nosso storage e a proxima tarefa (URLs expiram).

## Pendencias de seguranca (aceitas, rastreadas)
- SEC-A: RESOLVIDO (ADR-010).
- SEC-B: EXIF/GPS das fotos nao e removido antes de armazenar/enviar ao provedor (LGPD). Re-encodar JPEG/PNG; WebP exige lib.
- SEC-C: RESOLVIDO (ADR-011). Residual: credencial dona ainda presente no ambiente da app (migracao in-process).
- SEC-F: RESOLVIDO (ADR-013).
- SEC-D: RESOLVIDO (ADR-014 sessao + ADR-015 limitadores). Original: sem refresh token/revogacao; limitadores em memoria (1 replica) -> Redis ao escalar.
- SEC-E: sem MFA; ajuste manual de saldo ainda inexistente (quando existir: dupla aprovacao humana).

## ADR-010 Verificacao de e-mail e cadastro anti-enumeracao (fecha SEC-A)
- `POST /auth/register` responde 202 com corpo UNICO exista o e-mail ou nao; nao devolve JWT. O bcrypt e sempre calculado e o e-mail e
  enviado em thread virtual (latencia nao revela existencia). E-mail ja verificado recebe aviso (sem link); nao verificado recebe novo link.
- Token: 32 bytes aleatorios (base64url), so o SHA-256 vai ao banco, uso unico, 24h, cooldown de 60s por usuario.
- Login: senha errada ou e-mail inexistente = 401 identico; so quem acerta a senha ve 403 EMAIL_NOT_VERIFIED.
- Link do e-mail usa APP_PUBLIC_URL (config), nunca o Host da requisicao (anti host-header poisoning).
- Envio: Resend em prod (EMAIL_PROVIDER=resend; o app NAO sobe em prod com `log`); `log` imprime o e-mail no log so em dev.
- Contas pre-existentes na migration V3 ficam verificadas. Reset de senha ainda nao existe (reutilizar este mecanismo de token).

## ADR-011 Separacao de roles no banco (fecha SEC-C)
- DB_USER = role DONA (so Flyway/DDL). DB_APP_USER = role de RUNTIME (pool da app): NOSUPERUSER/NOCREATEDB/NOCREATEROLE/NOBYPASSRLS,
  sem CREATE no schema, DML minimo por tabela (matriz `RuntimeRoleProvisioner.GRANTS`), `ledger_entries` so SELECT/INSERT, sem acesso a `flyway_schema_history`,
  `statement_timeout=30s` e `idle_in_transaction_session_timeout=60s`.
- Provisionada por callback Flyway `afterMigrate` (roda a cada deploy, mesmo sem migracao pendente): cria/atualiza a role e re-aplica os grants.
  Rotacao = trocar DB_APP_PASSWORD e subir (verificado: senha antiga rejeitada). Senha minima de 16 caracteres.
- Negado por padrao: tabela nova sem entrada em GRANTS fica inacessivel; `DbPrivilegesTest` quebra o CI se esquecerem.
- `DbPrivilegeGuard` derruba o boot se a app estiver conectada como superuser/dona/com CREATE ou UPDATE no ledger; o provisionador recusa DB_APP_USER == DB_USER.
- Defesa em camadas: runtime nao tem UPDATE/DELETE no ledger E o trigger append-only bloqueia ate a role dona.
- Protege contra SQL injection e bug da app. NAO protege contra RCE: a credencial dona continua no env porque a migracao roda no mesmo processo.
  Proximo passo (deploy): rodar migracao em job de pre-deploy e remover DB_USER/DB_PASSWORD do servico da app.
- Ao criar tabela nova: adicionar em `GRANTS` com o menor privilegio possivel.

## ADR-012 Remocao de EXIF/GPS das fotos (fecha SEC-B)
- Foto e RE-CODIFICADA no upload (`media/ImageSanitizer`): decodifica pixels e grava imagem nova; whitelist por construcao, entao EXIF/GPS, XMP, IPTC,
  comentarios, chunks tEXt, miniatura e lixo anexado apos o fim do arquivo (polyglot) nao sobrevivem. So a imagem limpa chega ao storage e ao provedor de IA;
  o original nunca e persistido. `sha256`/`size_bytes` do registro descrevem o arquivo LIMPO.
- Orientacao EXIF (1..8) e aplicada aos pixels antes de descartar a tag (foto de celular nao fica deitada). Perfis de cor viram sRGB; PNG mantem transparencia.
- Defesas: limite de 16 MP lido do cabecalho antes de decodificar (decompression bomb), no maximo 2 decodificacoes em paralelo (429 se ocupado),
  arquivo que nao decodifica = 400. Sem Graphics2D (JRE Alpine sem fontes) e `-Djava.awt.headless=true` no entrypoint.
- Custo aceito: JPEG e recomprimido (qualidade 0.92), leve perda de qualidade.
- WebP de foto agora e REJEITADO (400): ImageIO nao decodifica e nao deixamos passar arquivo sem sanitizar. Front deve aceitar so JPEG/PNG (HEIC do iPhone precisa converter no cliente).
- Metadados de video: ver ADR-013.
- Verificado: testes (unit + upload ponta a ponta) e smoke no container: arquivo com GPS/Make entra, objeto salvo no storage sai com 0 tags EXIF.

## ADR-013 Remocao de metadados do video (fecha SEC-F)
- `media/VideoSanitizer` REMUXA com ffmpeg (`-c copy`, sem recodificar: barato e sem perda): mantem so 1a faixa de video + 1a de audio, zera metadados globais/por faixa,
  capitulos e capa. Faixas descartadas (GPS embutido tipo GoPro, timecode) saem junto com seus dados do mdat; apagar so atomos nao bastaria. Rotacao do celular e preservada.
- ffmpeg parseia entrada nao confiavel, entao: so demuxer+muxer (sem decoders), `-protocol_whitelist file`, formato forcado por magic bytes, ambiente limpo, sem stdin,
  timeout 60s com kill, dir temporario 0700 apagado sempre, limite de tamanho da saida, max 2 em paralelo, container non-root/read-only/cap_drop. `FfmpegGuard` derruba o boot sem ffmpeg.
- Custo: imagem Docker maior (apk ffmpeg); tmpfs /tmp=400m e mem_limit 1g (era 768m), heap 50% da RAM. Upload e processado de forma sincrona (ate 50 MB); se virar gargalo, mover para fila.
- Testes: `VideoSanitizerTest` pula sem ffmpeg local; foram rodados em container Alpine (5/5) e o CI instala ffmpeg. Smoke no compose: titulo/GPS/handler ausentes no objeto salvo, video fake = 400, sem sobras em /tmp.
- Brands do container (isom/mp41) permanecem: nao identificam pessoa.

## ADR-014 Sessao: access curto + refresh token com rotacao (fecha a parte de sessao de SEC-D)
- Access JWT agora dura 15 min (era 60). Refresh token opaco (32 bytes, base64url, 43 chars), so o SHA-256 no banco (`refresh_tokens`, V4).
- Rotacao: `POST /auth/refresh` consome o token com UPDATE atomico (`used_at IS NULL`) e emite outro da mesma familia; 8 refreshes simultaneos com o mesmo token => exatamente 1 vence.
- Reuso de token ja consumido (replay/roubo) revoga a FAMILIA inteira e loga `event=refresh_token_reuse` (sem PII). Janela por token 7 dias (inatividade) + teto absoluto da sessao 30 dias.
- `POST /auth/logout` revoga a familia (idempotente, sem oraculo). Cada login e uma familia independente (varios dispositivos).
- Entrega no corpo JSON (front na Vercel e API no Railway sao cross-site). Front guarda em memoria/armazenamento seguro e DEVE serializar refresh (single-flight): duas abas refrescando com o mesmo token disparam o reuso e derrubam a sessao. Se front e API ficarem no mesmo site (ex.: app.x.com/api.x.com), migrar para cookie HttpOnly+Secure+SameSite=Strict.
- Limite aceito: access token ja emitido vale ate expirar (ate 15 min) mesmo apos logout; revogacao imediata so do refresh. Reset/troca de senha ainda nao existe: quando existir, revogar todas as familias do usuario.
- Purga horaria de familias expiradas ha mais de 1 dia (runtime tem DELETE so em refresh_tokens).
- AINDA ABERTO em SEC-D: limitadores (IP, lockout, por usuario) sao em memoria => rodar 1 replica; para escalar, mover para Postgres/Redis.

## ADR-015 Rate limit e lockout no Postgres (fecha SEC-D)
- Os 3 limitadores (IP em /auth/*, bloqueio de conta 5 falhas/15 min, por usuario em checkout/assets/generations) usam `rate_limits` (V5, UNLOGGED) via `RateLimitStore`:
  janela fixa com UM UPSERT atomico (40 acertos concorrentes => contagens exatamente 1..40) e janela alinhada ao relogio do banco (sem skew entre replicas). bucket4j removido.
- Agora valem para N replicas e sobrevivem a restart. Verificado com 2 replicas: 5 falhas alternando replicas => senha correta em qualquer uma = 429; continua 429 apos restart.
- Falha FECHADA: se o banco nao contar, o filtro responde 503 (nunca libera a rota sem limite). Bloqueio de conta usa hash SHA-256 completo na chave (sem e-mail em claro).
- `AuthService.login` nao e mais @Transactional: a falha precisa ser gravada em autocommit (rollback do 401 apagaria a contagem).
- Limites aceitos: janela fixa permite ate 2x o limite na virada; o IP vem de remoteAddr (forward-headers native, so proxies confiaveis); cada request em /auth/* custa 1 UPSERT.
- Runtime tem DELETE em `rate_limits` (purga a cada 10 min). Escalar horizontalmente agora e permitido pelo lado dos limitadores.

## Auditoria L2
Relatorio em `memory/security-audit-L2.md`. Abertos: SEC-L2-03 (LGPD: exclusao/retencao), SEC-L2-04 (moderacao), SEC-E/L2-05 (MFA), SEC-L2-06 (copiar resultado).

## Pendencias conhecidas
- Front/dashboard; adapter real de video; copiar resultado para storage proprio; moderacao de conteudo;
  refresh token/revogacao; limite de uploads por usuario; reembolso/chargeback com aprovacao humana; railway.toml/deploy.

## ADR-016 — Template-first (2026-12-14)
**Decisao (fundador):** o fluxo principal e escolher uma trend (template) e enviar so a foto. Upload de video proprio continua, como caminho secundario.
**Backend:** tabela `templates` (V6) com `rights_basis` obrigatorio (so video de producao propria/licenciado), `preview_url` https, video de referencia no NOSSO storage (a chave nunca sai pela API). `GET /api/v1/templates` e PUBLICO (landing = ferramenta), so leitura, max 100, categoria validada. `POST /generations` exige EXATAMENTE um entre `templateId` e `referenceVideoAssetId` (CHECK no banco + validacao). Template inativo/inexistente = 404 sem cobranca. Role da app so tem SELECT em `templates`; cadastro por migracao/SQL do dono (sem painel admin ainda). `JobView` agora traz `photoAssetId` e `templateId` (biblioteca: "refazer com outra trend" reusa a foto).
**Risco aberto:** nenhum video real de template existe (seed so de dev em `scripts/seed-dev-templates.sql`). Direitos de imagem/musica/coreografia dos templates exigem parecer juridico antes do lancamento.
**Pesquisa:** `memory/pesquisa-mercado-layout.md` e `memory/pesquisa/*`.

## ADR-017 — Biblioteca guarda videos por 90 dias (2026-12-14)
**Decisao (fundador):** video pronto fica 90 dias na biblioteca; depois sai. Configuravel em `app.library.retention-days` (1..365, default 90).
**Backend:** V7 adiciona `expires_at` (carimbado ao virar SUCCEEDED) e `purged_at`. `JobWorker.purgeExpiredResults()` apaga o link em lotes de 200, idempotente (`FOR UPDATE SKIP LOCKED`). `get`/`list` ja escondem o link e a entrada expirada mesmo antes do worker rodar. O ledger nunca e tocado.
**Por que 90:** acima do sacou.ai (60 dias) e do Viggle gratis (7 dias); abaixo de "para sempre", que cria custo de storage e base legal LGPD sem fim para video com rosto.
**Pendente:** hoje o resultado e o link do provedor (retencao do provedor: fal >= 7 dias, Replicate 1 h). Sem copiar para o nosso storage (SEC-L2-06) o prazo de 90 dias NAO e garantido. Ao copiar, apagar o objeto dentro de `purgeExpiredResults`. Aviso ao usuario antes de expirar (email/notificacao) ainda nao existe. Base legal e prazo de retencao de rosto: confirmar com juridico (SEC-L2-03).

## ADR-018 — Mercado Portugal, moeda EUR (2026-12-15)
**Decisao (fundador):** vende-se em Portugal, em euros. Stripe sem Pix (irrelevante em PT). Metodos: cartao, MB WAY, Multibanco (ativar no Dashboard do Stripe; Multibanco e assincrono e ja e tratado por `async_payment_succeeded`).
**Precos (V8, IVA 23% incluido):** STARTER 100 moedas EUR 4,99; PRO 500 EUR 21,99; MAX 1300 EUR 54,99 (~EUR 1,50 / 1,32 / 1,27 por video de 30 moedas). A primeira proposta (PRO 19,99, MAX 1200/49,99) foi barrada pelo proprio PricingGuard: nao cobria o custo com margem 1,5x.
**Margem:** `PricingGuard` mede receita LIQUIDA (sem IVA 23% e sem taxa do gateway 2,9% + 25c, valores placeholder) vs custo do provedor, minimo 1,5x (era 2,0x sobre bruto). Custos em V8 sao ESTIMATIVA (fal Kling 2.6 Std ~US$0.07/s, 10 s, cambio nao verificado): refazer com cotacao real e teste de qualidade.
**Duracao:** custo e proporcional a duracao: templates <= 10 s (CHECK no banco) e uploads de video cortados a 10 s no ffmpeg (`-t`, so verificavel com ffmpeg; os testes de video sao pulados no Windows).
**Desistencia (DL 24/2014):** checkout exige `withdrawalWaiver=true` (renuncia expressa aos 14 dias porque as moedas sao entregues de imediato); `payments.withdrawal_waiver_at` guarda a prova. Sem isso, 400.
**RGPD:** consentimento v2 em pt-PT (foto pode ser dado biometrico, transferencia fora do EEE, 90 dias, retirada). E RASCUNHO: falta responsavel pelo tratamento, DPA e clausulas-tipo com o fornecedor de IA, e revisao juridica.
**Pendente:** faturacao certificada (AT/Stripe Tax) com o contabilista; rotulagem de IA no video (AI Act art. 50) ainda nao implementada; refazer pesquisa de concorrentes para PT/UE; SEC-L2-03/04/06 continuam abertos.

## ADR-019 — Confirmacao da compra por email (2026-12-15)
Apos o commit do credito (`afterCommit`), `PaymentService` envia email pt-PT com pedido, moedas, preco com IVA, e o reconhecimento da perda do direito de livre resolucao (suporte duradouro, DL 24/2014), mais link do Livro de Reclamacoes. Idempotente: so no 1o `CREDITED`. Falha de envio e logada, nunca afeta o credito. Texto e RASCUNHO para revisao juridica. Pendente: marca de IA nos videos (depende do provedor), gate 18+, moderacao.

## ADR-020 — Sem gate de idade separado (2026-12-15)
**Decisao (fundador):** nao ha barreira/verificacao de idade que afaste clientes. Fica so a declaracao "a pessoa retratada tem 18+" dentro do consentimento v2 (checkbox unico). Idade digital em PT e 13 anos; recomendacao 18+ do relatorio 06 nao e obrigacao legal verificada.
**Risco real:** fotos de criancas/terceiros ("bebe a dancar"). Mitigacao: moderacao silenciosa pelo filtro do fornecedor (recusa + estorno automatico) e regra de remocao do consentimento. A ligar quando o fornecedor for escolhido (SEC-L2-04).
**Reavaliar se:** parecer juridico exigir verificacao de idade.

## ADR-021 — Sessão via BFF (2026-12-15)
O front Next.js (Vercel) é um BFF: o refresh token vive só em cookie httpOnly (`mm_rt`, Secure, SameSite=Lax, Path=/api/auth); o access JWT (15 min) só em memória; proxy `/api/v1/[...path]` com allowlist de rotas e verificação de Origin. Porquê: XSS não consegue roubar a sessão longa. Custo: o upload passa pelo limite de ~4,5 MB das funções Vercel (o cliente recodifica a foto para ≤1600 px).

## ADR-022 — Conta, perfil e direitos RGPD (2026-12-15)
Cadastro: nome completo, email, senha ≥12; telemóvel PT e NIF (validado mod-11) opcionais; Termos+Privacidade e "18+" obrigatórios (declaração, ADR-020); marketing opt-in separado e desmarcado. Reposição de senha por código de 6 dígitos (15 min, uso único, 5 tentativas, revoga todas as sessões). Apagamento = anonimização + remoção dos ficheiros; ledger e pagamentos ficam (obrigação fiscal). Exportação de dados em JSON. Códigos de erro estáveis (INVALID_NIF, INVALID_RESET_CODE, WITHDRAWAL_WAIVER_REQUIRED...).

## ADR-023 — Reembolsos e disputas (2026-12-15)
Webhook trata charge.refunded (total), charge.dispute.created e checkout.session.expired. Reembolso/disputa retiram as moedas AINDA NÃO GASTAS (ADJUSTMENT negativo, idempotente); as já gastas ficam em `shortfall_coins` + log "REVISAO HUMANA". O app nunca devolve nem cobra dinheiro: reembolsos são decididos por humano no Stripe. Reembolso parcial = só log para revisão humana.

## ADR-024 — Catálogo público (2026-12-15)
GET /templates, /coin-packages e /pricing são públicos (o custo tem de ser visível antes da conta; auditoria de design).

## ADR-025 — Endurecimento pós-auditoria (2026-12-15)
Auditorias: `memory/auditorias/01-design-conversao.md`, `02-seguranca.md`, `03-qa-negocio.md`. Corrigido em código:
- SEC-01 reset de senha: teto de 5 tentativas atómico (WHERE externo) + orçamento por conta (10/h, `RateLimitStore`) + IPv6 agregado em /64.
- SEC-02 RGPD: fotos/vídeos de referência apagados do storage após `UPLOAD_RETENTION_DAYS` (30 por omissão; `assets.purged_at`); apagamento de conta falha jobs em curso e limpa prompts/roteiro; storage que falhou é repetido pelo worker.
- SEC-04: o BFF assina o IP (HMAC, `BFF_SHARED_SECRET` igual nos dois lados); o backend só confia no IP assinado.
- SEC-05: custo de 1 bcrypt igual com conta existente ou não (forgot/reset).
- SEC-06: evento reenviado nunca reabre pagamento REFUNDED/DISPUTED.
- SEC-07: moedas já gastas num pagamento revertido bloqueiam a conta (`users.blocked_at`); desbloqueio é decisão humana.
- SEC-08: `Dockerfile` fixa `SPRING_PROFILES_ACTIVE=prod` (compose local sobrepõe com `local`). Em prod é obrigatório email real e SSL no DB.
- SEC-10 pre-hijacking: a senha do registo viaja com o token enviado ao dono do email; o último registo não verificado prevalece e quem prova o email define a senha.
Front: duplo clique não gera 2 jobs; 401 com `code` não repete (não conta 2 falhas); erros por `code`; estados de pagamento alinhados; removidas promessas de email que o backend não envia.

## ADR-026: Fecho dos pontos medios das auditorias (2026-12-15)
- **Webhook:** `async_payment_failed` fecha o pagamento CREATED (nunca mexe em saldo). Reembolso/disputa que chega antes do credito (pi ainda desconhecido) devolve 503 para o Stripe reenviar (ate ~3 dias); se persistir, REVISAO HUMANA.
- **Quota de upload (SEC-09):** `UPLOAD_MAX_PER_DAY` 30 e `maxStored` 200 por utilizador, 429 acima. Defaults em `AppProperties.Upload`.
- **Health (SEC-15):** resultado do storage em cache 10 s, porque `/actuator/health` e publico.
- **Export RGPD:** passou a incluir pagamentos e uploads (metadados, sem ficheiros).
- **Front:** retorno do checkout decide pelo estado do pagamento (PAID/FAILED), nao so pelo saldo; fotos ate 30 MB de entrada, sempre reduzidas no cliente para <= 3,5 MB.
- **Continua em aberto:** CAPTCHA, MFA, CSP sem unsafe-inline, credencial de dono da BD fora da app, fila humana de reembolsos parciais, moderacao/marca de IA.

## ADR-027: Fornecedor de video = fal.ai (Kling 2.6 Std Motion Control) (2026-12-15)
- Adapter `FalVideoProvider` (`VIDEO_PROVIDER=fal`, `FAL_KEY`). Queue API, resultado so aceite se HTTPS no CDN do fal. Teto duro `FAL_MAX_SUBMITS_PER_HOUR` (default 10): cada geracao gasta dinheiro real.
- **Nao verificado contra a API real** (sem chave ate agora): primeiro teste de fumo com saldo pequeno e validacao humana do gasto.
- Reserva: Alibaba Wan Animate. Higgsfield (Genjutsu/Kling) fica como alternativa se os termos de revenda forem favoraveis.
- Em aberto: o resultado vive no CDN do fal (7+ dias): promessa dos 90 dias exige copiar o video para o nosso storage.

### Teste de fumo fal.ai (2026-12-15) - resultados
- A API aceita a chave e a fila funciona: submit 200, status por `queue.fal.run/fal-ai/kling-video/requests/{id}/status` (confirma o formato usado no adapter), resultado devolve 422 em caso de entrada invalida (o adapter trata como falha permanente => estorno).
- **Video de referencia tem de ter largura E altura entre 512 px e 2160 px** (erro `input_value_error`). `video_url` nao aceita data URI: precisa de URL HTTPS (o nosso storage presigned serve). Um clip TikTok de 144x256 foi recusado.
- Acao: validar a resolucao minima (512 px) na criacao de templates e em uploads de referencia (precisa de ffprobe/ffmpeg; hoje o VideoSanitizer nao le dimensoes).
- Nenhuma geracao completou ainda: custo real e qualidade por medir.

### Teste real fal.ai - geracao completa (2026-12-15)
- Foto (selfie 1152x2048) + danca 720x1280 de 15,1 s -> video 720x1280, 14,5 s, 39,9 MB. Identidade e fundo (interior do carro) preservados; movimento do braco transferido.
- **Tempo: ~5 min e 17 s** para 15 s de saida (fila + geracao). Custo estimado 14,5 s x US$0,07 = ~US$1,02 (confirmar no painel do fal).
- **Ficheiro de ~40 MB** por video: egress/armazenamento relevantes; copiar para o nosso storage (promessa dos 90 dias) tem custo.
- Lacuna fechada: jobs PROCESSING sem resposta do provedor estornam ao fim de `processing-timeout-seconds` (1800).
- Referencia: ate 10 s para os templates (custo ~US$0,70, ~2 min).

## ADR-028: Dois modos de video (2026-12-15)
- **"Na minha foto"** (`MOTION_TRANSFER`, Kling Motion Control): a danca passa para a pessoa da foto, no cenario da FOTO. Melhor com foto de corpo inteiro/meio corpo. 40 moedas (10 s).
- **"No video do trend"** (`PERSON_SWAP`, fal PixVerse Swap modo `person`): o utilizador entra no video original, mantendo cenario e coreografia do VIDEO; aceita selfie de rosto. 30 moedas (estimativa; custo ~US$0,20 ate 5 s, o dobro acima). **Qualidade NAO testada**: correr teste antes de vender.
- So templates com `supports_swap = true` (curados: uma pessoa visivel, rosto claro, direitos de imagem do/da bailarino/a) mostram a escolha; nos outros nao aparece seletor. Swap nao admite cenario nem roteiro (400).
- O modo escolhido persiste em sessionStorage por trend (sobrevive ao login e ao Stripe).
- **VALIDACAO HUMANA:** o modo "No video do trend" poe o rosto do utilizador numa pessoa real do video do template: exige autorizacao/contrato de imagem de quem aparece no template.
- Formato: tudo 9:16 (Reels/TikTok/Facebook Reels), ver memory/spec-formato-video.md.

## ADR-029: Exportacao multi-rede (2026-12-15)
Um master 1080x1920 serve as 4 redes; zona segura e guia de UI; feed 4:5 por blur-fill (corte central corta conteudo); capa escolhida pelo cliente entre 6 candidatos (nitidez sozinha falha). Limite de qualidade = fonte 720p do Kling Std; 1080p real exige teste pago (VALIDACAO HUMANA: teto). Detalhe em memory/spec-formato-video.md.

## ADR-030: Kling 2.6 Pro como modelo por defeito (2026-12-15)
Teste real (aprovado teto US$0,60): referencia 4,8 s + foto -> Pro: 1072x1920, 4,2 s, 21 MB, ~6 min (373 s). Custo ~US$0,47-0,54 (US$0,112/s). Comparado com Std ampliado: muito mais detalhe (dentes, pele, cabelo). Decisao: Pro por defeito (qualidade = retencao).
Precos (V14): MOTION_TRANSFER 65 moedas (custo ~107c, margem 2,0x), SCRIPT 80. Sem vendas ainda, entao sem desvalorizar saldos. PERSON_SWAP continua 30 (PixVerse, nao testado, 720p).
Gasto acumulado fal neste projeto: ~US$1,02 (Std) + ~US$0,5 (Pro) -> confirmar no dashboard. Pendente: duracao maxima 10 s para limitar custo; tempo de espera real ~6 min (mensagem honesta na app).

## ADR-031: Qualidade escolhida pelo cliente (2026-12-15)
MOTION_TRANSFER_STD ("Normal", Kling Std 720p, 40 moedas, custo ~65c, margem 2,0x) vs MOTION_TRANSFER ("Maxima qualidade", Pro 1080p, 65). Roteiro so em Maxima. Inspirado em concorrente (niveis de qualidade + preco antes de gerar); NAO copiamos o "colar link de video de terceiros". Arsenal: videos descarregados pelo fundador ficam em arsenal/ (manifest.json, direitos nao-licenciado = so teste privado).

## ADR-032: Upload de foto, defesa em profundidade (2026-12-15)
Cliente: input `accept` so com tipos de imagem (sem `capture`, abre a galeria); antes de descodificar: extensao permitida (sem dupla extensao), magic bytes (JPEG/PNG/WebP/HEIC; SVG, PDF, ZIP, EXE recusados mesmo com nome .jpg), tecto de 120 MP lido do cabecalho (anti bomba de descompressao), 30 MB de entrada; a foto e re-desenhada em canvas (JPEG <= 3,5 MB, sem EXIF/GPS). Servidor (ja existia): magic bytes, re-codificacao ImageIO (descarta polyglots/metadados), 16 MP, 2 decodificacoes em paralelo, quota 30/dia e 200 guardadas, nome original descartado.
Limite honesto: o HTML nao consegue esconder a opcao "Ficheiros" no iOS; por isso a validacao por conteudo e que protege, nao o seletor.

## ADR-033 — Cópia do vídeo final para o nosso storage (V16)
- Problema: o CDN da fal guarda o resultado ~7 dias; prometemos 90 (ADR-017).
- Decisão: `ResultArchiver` (worker) copia o MP4 para `results/{user}/{job}.mp4` e o utilizador recebe link assinado (2 h) do NOSSO bucket. `markSucceeded` continua rápido e guarda o link original; a cópia é assíncrona, com até 8 tentativas (`archive_attempts`).
- Segurança (URL vem de terceiros): só https, allowlist de hosts (`fal.media`, `fal.run` + subdomínios), sem redirects, máx. 150 MB, content-type e assinatura `ftyp` validados; objeto apagado na retenção e no apagamento de conta.
- Ainda NÃO decodifica o vídeo (sem ffmpeg): master 1080p, 4:5 blur-fill e capas continuam por fazer.
- Risco aberto: se a cópia falhar 8 vezes, o vídeo só existe no CDN da fal (~7 dias). Monitorizar `event=result_archive_failed`.

## ADR-034 — Export multi-rede (V17): master 1080x1920, feed 4:5 e 6 capas
- Worker `ExportService` (depois do arquivo, ADR-033) lê o vídeo do NOSSO bucket e o `VideoExporter` gera: `master.mp4` (1080x1920, H.264 High CRF 17, lanczos+cas, bt709, faststart), `feed_4x5.mp4` (1080x1350, vídeo inteiro sobre fundo desfocado, nunca corte ao centro) e 6 `cover_N.jpg` (o quadro mais nítido por sexto do vídeo, variância do laplaciano). Entrada ~9:16 (±2%, ex.: Kling Pro 1072x1920) é ampliada e aparada sem barras; outra proporção entra em blur-fill.
- API: `GET /generations/{id}/export` (dono apenas; links assinados 2 h com Content-Disposition attachment). Web: `/videos/[id]` "Pronto para publicar" com guia de zona segura (x 6–94 %, y 14–76 %, só guia no ecrã), escolha de capa com moldura 3:4 da grelha do Instagram, aviso para marcar conteúdo IA.
- Segurança: agora há DECODERS sobre ficheiro de terceiros. Mitigações: só ficheiro local (`-protocol_whitelist file`), ambiente limpo, sem stdin, timeout 300 s, 1 export de cada vez, ffprobe valida dimensões (256–4096) e duração (0,5–60 s) antes de codificar, dir 0700, container non-root/read-only. Purga e apagamento de conta removem também estes objetos.
- Verificado: 5 testes do exportador no ffmpeg alpine; E2E no contentor real com o vídeo Kling Pro (6 capas, master 1080x1920, feed 1080x1350, purga a 404 no S3). NÃO verificado: ecrã no browser autenticado, Safari/iOS (download com Content-Disposition), CPU/tempo no Railway.
- Risco: com `preset slow` em vCPU partilhada o export pode demorar >1 min e bloqueia o tick do worker (poll dos outros jobs atrasa). Medir no Railway; se preciso, `medium` ou worker próprio.
- Zona segura e dimensões: fontes divergem (blogs, não docs oficiais): rever com publicação real em cada rede.
- ADR-034 (nota, verificado no browser): o BFF da Vercel (`web/src/app/api/v1/[...path]/route.ts`) só deixa passar caminhos de uma allowlist. Todo o endpoint novo do backend tem de ser acrescentado lá, senão devolve 404 em produção (aconteceu com `/generations/{id}/export`, corrigido). O ecrã /videos/[id] foi visto em telemóvel (estado "a preparar" real via BFF+backend; estado pronto com ficheiros locais, porque o storage local do Docker não é acessível do browser).

## ADR-035 — Registo sem email em dev (AUTH_AUTO_VERIFY_EMAIL)
- Sem envio de email, o registo local ficava preso em "confirme o email". `DevAuthPolicy` + flag `AUTH_AUTO_VERIFY_EMAIL` (só no `docker-compose.yml` local): a conta nasce verificada e a API devolve `autoVerified:true` (o ecrã mostra "Conta criada" + Entrar). Quem já tentou registar e ficou por verificar repete o registo com o mesmo email e a senha nova passa a valer.
- Segurança: com a flag ligada em produção qualquer pessoa registaria o email de outra. O arranque RECUSA a flag fora dos perfis `local`/`test` (falha o boot, não ignora). `prod` é o perfil por defeito da imagem. NUNCA pôr esta variável no Railway.
- Quando houver envio de email (Resend): remover a flag do compose e testar o fluxo normal (EmailVerificationTest já cobre).

## ADR-036 — Textos legais v2 (16/12/2026)
Termos e Privacidade reescritos só com o que o produto faz (fal.ai fora do EEE, Stripe, Resend, Railway/Vercel, fotos 30 d, vídeos 90 d, renúncia 14 d, estorno em falha). Continuam "versão de trabalho": faltam NEXT_PUBLIC_LEGAL_* (nome, NIF, morada, email) e revisão de advogado. Decisões de negócio a confirmar: política de devolução quando o vídeo sai mau (Termos 4), moedas sem prazo de validade, e se o fal.ai não treina com os dados (DPA/ZDR).

## ADR-037 — Auditoria local completa (16/12/2026): guard do segredo do BFF e teto de emails por destinatario
- Contexto: auditoria L2 antes do lancamento. 2 achados corrigidos em codigo (SEC-11 e SEC-12), restantes sao configuracao a cargo do fundador.
- SEC-11 (MEDIO): registo repetido do mesmo email (conta por verificar OU ja verificada) enviava um email por tentativa; o limite por IP nao impede varios IPs bombardearem a caixa de alguem (e queimar a reputacao do dominio no Resend). Agora no maximo 5 emails/hora por destinatario (`AuthService.mailBudgetLeft`); a resposta HTTP continua uniforme.
- SEC-12 (ALTO operacional): sem `BFF_SHARED_SECRET` (>=32 chars) em producao o IP do cliente nao e verificavel e todo o site cai no MESMO contador de auth (10/min). `BffSecretPolicy` recusa o arranque em `prod` sem o segredo.
- Teste `RefreshTokenTest.concurrent refresh` era instavel (429 do limite por IP partilhado); agora limpa `rate_limits` antes. Nao era falha do refresh.
- Config a cargo do fundador (nao e codigo): `FAL_MAX_SUBMITS_PER_HOUR` (default 10, global por instancia: o 11.o cliente da hora e recusado e estornado) tem de ser decidido com o teto de gasto da fal; nunca `AUTH_AUTO_VERIFY_EMAIL` fora de local.

## ADR-038 — Invariantes de dinheiro impostas pelo banco (V18) + reconciliacao (17/12/2026)
- Contexto: o ledger ja era append-only e a role de runtime sem UPDATE/DELETE, mas o runtime ainda podia `UPDATE wallets SET balance`, inserir `PURCHASE` sem pagamento ou reabrir pagamentos. Uma app comprometida (bug, SQLi, credencial roubada) criaria moedas.
- Decisao: triggers em Postgres (V18) que valem para a role de runtime (a dona/humano e isenta so onde indicado): (1) `wallets.balance` = soma do ledger; (2) `PURCHASE` so com pagamento `PAID` do mesmo utilizador, mesmas moedas, chave `purchase:<id>`; (3) `REFUND` so de job `FAILED` debitado, valor exato, chave `job:<id>:refund`; (4) `ADJUSTMENT` positivo so pela role dona (humano), negativo so por `REFUNDED/DISPUTED`; (5) `payments` nasce `CREATED`, valores/dono congelados, estados so para a frente (REFUNDED/DISPUTED/FAILED/MISMATCH terminais); (6) `generation_jobs.coins_charged`/dono imutaveis, FAILED/SUCCEEDED finais.
- Codigo: `fulfill` marca `PAID` ANTES de creditar; `reverse` marca `REFUNDED/DISPUTED` ANTES do clawback; `LedgerService.credit` so aceita PURCHASE/REFUND; pagamento MISMATCH/FAILED que chega "pago" fica para revisao humana.
- `LedgerIntegrityService` (hora a hora, so leitura) prova de forma independente: saldo = ledger, PURCHASE com pagamento PAID, pagamento PAID com exatamente 1 PURCHASE, REFUND com job FAILED, job FAILED sem estorno, pagamentos a rever (log ERROR `REVISAO HUMANA NECESSARIA`).
- Testes: `CoinFraudTest` (35 burlas: criar/duplicar/apagar/adulterar moedas, webhook falsificado/repetido/concorrente/antigo, chargeback com moedas gastas, rotas HTTP sem escrita de saldo, gastar em paralelo, reconciliacao). Testes antigos passam por `fund()`/`paidPayment()` (unico caminho legitimo).
- Risco residual (aceite, documentado): quem controla a role de runtime E forja uma linha `payments` CREATED->PAID consegue creditar essa linha. Mitigacao: reconciliacao + alerta + (futuro) cruzar `PAID` com o Stripe via API antes de entregar volumes altos. Credito manual por suporte = role dona, nunca a app.

## ADR-039 — Previa gratis com teto, aviso por email, alertas e partilha por link (2026-12-17)
- **Previa gratis**: 1 por conta, so PERSON_SWAP (modelo mais barato), sem ledger (coins_charged = 0, is_preview). Prejuizo maximo = teto diario GLOBAL (`PREVIEW_DAILY_CAP_CENTS`, 500 = 5 EUR), reservado sob advisory lock. Anti-abuso: email descartavel, max 2/IP/dia, email verificado. **Desligada por defeito** (`PREVIEW_ENABLED=false`): gastar dinheiro e decisao humana. Nao tem marca de agua nem 3 s (exige ffmpeg testavel): ver backlog.
- **Email "video pronto"**: mensagem de servico, idempotente (`ready_notified_at`), desativavel (`users.notify_ready`), sem conteudo do video.
- **Alertas** (`OpsMonitor`/`OpsAlerts`, `ALERT_EMAIL`): jobs presos, taxa de falhas, gasto diario, fila de copia, disputas, violacoes do ledger. Cooldown atomico em Postgres. Sem dados pessoais.
- **Partilha**: link privado, token 256 bits, so o hash na base, revogavel, 404 uniforme. Galeria publica curada fica para depois (RGPD: consentimento proprio + aprovacao humana).

## ADR-040 — Som do video final por template, desligado por defeito (V24, 2026-12-18)
- Contexto: o fundador rejeitou video mudo ("video mudo nao, precisa de audio, musica"). O fal so mantem o som do video de REFERENCIA (`keep_original_sound` no Kling Motion Control, `original_sound_switch` no PixVerse Swap); nao gera musica nem fala. Ate aqui os dois modos enviavam o som desligado.
- Decisao: coluna `templates.keeps_original_sound` (default `false`). So um template curado, de producao propria com musica original e **ouvido por uma pessoa**, pode ligar o som. Vale para MOTION_TRANSFER, MOTION_TRANSFER_STD, MOTION_TRANSFER_SCRIPT, PERSON_SWAP e para a previa gratis (seguem a flag do template). Videos de referencia enviados por utilizadores **nunca** mantem o som (musica de terceiros com direitos de autor).
- Codigo: `ProviderRequest.keepOriginalSound` (default `false`), `TemplateRef.keepsOriginalSound`, corpos do fal em `FalRequestBodies` (sem rede, testaveis). Testes: `FalRequestBodiesTest` (6) e `TemplateSoundTest` (5); verificada por mutacao (som sempre ligado faz 3 testes falharem).
- Ativar (decisao humana, role dona): `UPDATE templates SET keeps_original_sound = true WHERE slug = '...';` so depois de ouvir o ficheiro (sem voz, sem letra, sem melodia reconhecivel) e de confirmar os termos comerciais da musica gerada.
- VERIFICADO no fal real (18/12/2026, teto aprovado 5 EUR) com um clip do piloto (8 s) e uma foto fictícia distinta:
  - **Kling 2.6 pro motion control, `keep_original_sound=true`:** faturado 0,896 US$ = 8 s x 0,112 US$/s (`x-fal-billable-units: 8`; confirmado em `/v1/models/usage`). Sem acrescimo pelo som: o preco de tabela e unico (`/v1/models/pricing`). A faixa do resultado e a do template (RMS -18,2 dB nos dois, centroide 2039 vs 2043 Hz, correlacao do envelope 0,98 com 40 ms de desvio). Imagem: identidade da foto e cenario da foto mantidos, coreografia transferida, sem membros a mais; fotograma inicial com palmas abertas e desfocagem nas maos rapidas.
  - **PixVerse swap (person, 720p), `original_sound_switch=true`:** faturado 0,40 US$ para 8 s (`x-fal-billable-units: 8`, unidade "videos" a 0,05 US$). Ou seja, **0,05 US$ por segundo de saida, linear**: um clip de 10 s custa 0,50 US$ (~46,5c), nao os 40c estimados na V13 (que assumia o dobro acima de 5 s). Com templates de 8 s (37c) a estimativa aguenta; **corrigido na V25** (`job_prices.est_provider_cost_cents` do PERSON_SWAP: 40 -> 47; margem ~2,1x, PricingGuard ok; o teto da previa gratis passa a contar 47c por previa, 500c = 10 previas/dia em vez de 12). `SwapCostTest` prende o custo ao preco medido x `max-video-seconds`. Som: mesma faixa do template (RMS -18,2 dB, correlacao do envelope 0,96). Imagem: mantem a sala e a coreografia do video, troca a pessoa pela da foto (cabelo, rosto e tom de pele coerentes), mas a roupa e so aproximada (sapatos pretos em vez de bege, botao preto, bainha nas calcas); saida 720x1280 a 24 fps, mais macia que a do Kling (1072x1936 a 30 fps).
  - Gasto real do teste: 1,296 US$ (~1,21 EUR) de um teto de 5 EUR, 2 geracoes, sem repeticoes. Nenhuma foto de utilizador real; entradas = clip e still ficticios do piloto.
- Fora de ambito (decisao de preco do fundador): o campo `script` do "roteiro" continua a nao chegar ao fal, logo MOTION_TRANSFER_SCRIPT (80 moedas) nao gera fala. Rever o preco ou a promessa antes de a vender.

## ADR-041 — Pacote do catálogo: inserir inativo, publicar em passo separado (18/12/2026)
- **Contexto:** o catálogo de produção está vazio (`GET /templates` = `[]`) e os 6 clips do piloto só existem em disco. Inserir e publicar são decisões com dinheiro, direitos e exposição legal (VALIDAÇÃO HUMANA).
- **Decisão:** `scripts/catalogo-2026-12/` com 3 SQL de dono do schema, cada um uma decisão: (1) inserir os 6 **inativos** (idempotente), (2) ligar o som por template (ADR-040), (3) publicar. Nada nasce visível. Rótulo `NOVO` em todos (não há dados para `TOP`/`EM_ALTA`). A Consoada vai primeiro (janela de Natal). `supports_swap` só nos 4 pensados para troca de pessoa.
- **Ficheiros:** referências 1080x1920 com som no storage **privado** (`template/<slug>/reference.mp4`); previews 720x1280 **sem áudio** num URL público (`web/public/previews/` na Vercel, porque o bucket é privado e `STORAGE_PUBLIC_ENDPOINT` não está definido). Os previews são mudos porque a página só os mostra mudos e em loop.
- **Verificação:** `CatalogPackageTest` corre os SQL reais contra o schema migrado (e o Gradle trata os `.sql` como entrada do teste); `preparar_media.py` compara a contagem de fotogramas de cada saída com o original; `upload_referencias.py` tem simulação por defeito, verificação de tamanho/ETag/sha256 e nunca sobrescreve.
- **Risco aceite:** os previews na Vercel Hobby (não é para uso comercial) e o URL fixa o domínio; trocar de domínio exige `UPDATE ... replace(preview_url, ...)`.
- **Por validar (humano):** áudio dos 6 ficheiros, termos da música, upload ao bucket de produção, deploy dos previews, parecer jurídico, uma compra real de teste.

## ADR-042 — Catálogo inicial publicado por migration V26, ativo e com som (18/12/2026)
- **Contexto:** depois de ouvir os 6 ficheiros, o fundador pediu "insere tudo nas trends, já". Eu não tenho credenciais da base de produção (o `DB_URL` é interno ao Railway, sem `psql`) nem a chave secreta do bucket (o conector só dá leitura); o Flyway corre no deploy com a role dona.
- **Decisão:** `V26__catalogo_inicial_piloto.sql` insere os 6 templates **ativos** e com `keeps_original_sound = true`. Os scripts 1/2/3 de `scripts/catalogo-2026-12/` ficam como referência e para reverter por template. É uma exceção ao ADR-041 (inserir inativo, publicar em passo separado), por decisão explícita do fundador.
- **Ordem obrigatória:** primeiro as 6 referências no bucket privado (`template/<slug>/reference.mp4`), verificadas por listagem e sha256; só depois o push da V26. Se um template ficasse ativo sem ficheiro, a geração falharia e o estorno automático devolveria as moedas.
- **Não verificado, aceite pelo fundador:** compra real de teste, chave live do Stripe, parecer jurídico (rótulo de IA, art. 50 do AI Act), NIF placeholder e linha `[RASCUNHO…]` do consentimento. Música: o centro de ajuda do Higgsfield diz que os outputs, áudio incluído, são de uso comercial e não dá indemnização (só Enterprise); termos completos por ler. Responsabilidade por semelhança com obras existentes é do utilizador.
- **Reversão:** `UPDATE templates SET active = false WHERE slug = '...'` e, para o som, `SET keeps_original_sound = false`. Mudar o domínio dos previews = nova migration com `UPDATE ... replace(preview_url, ...)`.
- **Risco do preview grátis:** com templates ativos, o preview grátis passa a estar exposto a visitantes; o teto diário `PREVIEW_DAILY_CAP_CENTS` e `PREVIEW_MAX_PER_IP` já em produção limitam o gasto no fal.
- **Prefixo das chaves = `template/` (singular):** o painel do bucket não deixa renomear pastas e o fundador subiu os 6 ficheiros para `template/<slug>/reference.mp4` (mais um `reference.mp4` solto na raiz, inútil e inofensivo). Em vez de pedir um novo upload, alinhámos V26, scripts, testes e manifesto com o que está no bucket. Sha256 dos 6 verificado contra os originais.

## ADR-043 — Os 7 vídeos do fundador no catálogo, apesar de 6 não cumprirem as regras (V27, 18/12/2026)
- **Contexto:** a 17/12 o fundador enviou 7 vídeos (reproduções por IA de vídeos virais de terceiros). A validação (`memory/pesquisa/10-kit-prompts-piloto-v2.md`, secção 7) deu 0/7 conformes e 1 condicional, e no lugar deles publicámos 6 originais (V26). A 18/12 o fundador respondeu **"Todos os 7"** depois de lhe ser dito por escrito o que cada um implica.
- **Decisão:** `V27__catalogo_fundador_7_videos.sql` insere os 7 **ativos**, **sem som** (`keeps_original_sound = false`: nunca ouvidos, origem da música desconhecida), **sem "No vídeo do trend"** (`supports_swap = false`: nunca testado com 2–6 pessoas ou nenhuma), `sort_order` 7–13 (a seguir aos 6 do piloto), `rights_basis` a dizer a verdade ("direitos NÃO verificados, risco aceito" + o motivo de cada um). Títulos sem nomes de pessoas nem de marcas.
- **Preparação (`scripts/catalogo-2026-12/preparar_media_fundador.py`, 10 testes offline):** a base recusa mais de 10 s (`template_max_duration`), por isso os de 15 s (e o de 10,0 s) foram cortados aos primeiros 238 fotogramas (9,92 s; 298 a 30 fps) com o som a acabar com o vídeo; o de 7 s foi copiado sem recodificar. Os 2 horizontais (1280x720 e 1280x668) tiveram barras pretas no preview (cartão vertical); **substituído a 18/12 pela V29** (ver abaixo): preview em 960 px no formato original e cartão deitado. A referência fica sempre no formato original.
- **Ordem obrigatória (igual à ADR-042):** previews na Vercel (feito, commit `c2e83c8` do front) → 7 referências no bucket privado em `template/<slug>/reference.mp4`, verificadas por listagem e sha256 → só então o push da V27. Se um template ficasse ativo sem ficheiro, a geração falharia.
- **Riscos aceites pelo fundador (por template):**
  - `dupla-no-teclado`: horizontal, 2 pessoas, uma parece personagem de videojogo (direitos).
  - `cantor-e-o-rato`: o único aproveitável (1 pessoa), mas com um rato ao ombro e nunca testado.
  - `pontape-de-bicicleta`: marca Hello Kitty no fato e publicidade nos painéis (marcas).
  - `detido-com-estilo`: 3 pessoas, polícia e detenção; um utilizador pode pôr a foto de **terceiros**, risco de difamação e assédio (reservas do assistente registadas).
  - `cachorros-no-teclado`: **sem pessoa**; o motion transfer humano não tem de quem copiar o movimento: provável resultado estranho, sem estorno se "correr bem".
  - `chegada-ao-evento`: multidão e marcas visíveis; pode ser filmagem real de terceiros.
  - `dueto-no-microfone`: horizontal, 2 jogadores que parecem reais (camisolas de Portugal n.º 7 e Argentina n.º 10), logótipo Adidas, emblemas e uma **marca de água de terceiros** no canto inferior esquerdo (direito de imagem, marcas).
- **Cliente que paga:** 2 ou mais pessoas na referência podem dar um vídeo estragado. O estorno automático só cobre falha do fornecedor, não "saiu feio". Esperar pedidos de estorno e de apoio nestes 7.
- **Por validar (humano):** uma geração real com cada um (custa dinheiro, precisa de OK e teto), ouvir o som antes de ligar, parecer jurídico sobre imagem de jogadores reais, marcas e polícia.
- **Reversão:** `UPDATE templates SET active = false WHERE slug = '...'` (um ou mais). Para tirar os 7 de uma vez: `WHERE slug IN (...)` com os slugs acima.
- **Publicado (18/12/2026):** o fundador pediu-me para criar as pastas e subir eu os ficheiros (o conector do Railway não tem upload e o `.env` só aponta para o armazenamento local). Fi-lo pelo painel do Railway no Chrome do fundador (sessão dele já iniciada): 7 pastas novas em `template/` e 7 `reference.mp4`. Verificado: tamanho e sha256 de 7/7 iguais ao manifesto (download por link assinado, em memória). Só depois o push da V27 (`e91cc64`). Em produção: `GET /api/v1/templates` devolve 13 (6 do piloto + 7), estável em 4 leituras, sem expor chave nem `rights_basis`; a landing mostra 13 cartões com 13 vídeos a tocar (mudos, sem erros); `/t/dueto-no-microfone` abre sem a opção "No vídeo do trend". Suite completa: 208 testes, 0 falhas, 12 saltados.
- **Ainda sem teste real:** nenhuma geração, em produção, com estes 7 (nem com os 6 do piloto). O `reference.mp4` solto na raiz do bucket continua lá (14 MB, inofensivo).
- **Teste real no fal (18/12/2026, teto aprovado pelo fundador 4 EUR, 3 geracoes, Kling 2.6 Pro, sem repeticoes, still FICTICIO):**
  - `cachorros-no-teclado`: **recusado pelo fornecedor** (HTTP 422, "No complete upper body detected in the video"; 0 unidades faturadas). O motion control exige um corpo humano na referencia. **Retirado do ar na V28** (nao apaga linha nem ficheiro; reativar so com outro clip na mesma chave). Aparecem 12 templates, nao 13.
  - `cantor-e-o-rato`: funciona. Gestos e expressao do cantor passam para a pessoa da foto, no cenario da foto, 1072x1920, 9,87 s, 30 fps, sem som (como definido). **Perde o rato e o microfone** (so o movimento e transferido): o gancho do titulo nao aparece no resultado.
  - `dupla-no-teclado`: tecnicamente gera, mas **fraco**: so segue UMA das duas pessoas (a de fato, inclinada sobre o teclado) e o teclado desaparece, por isso a pessoa fica inclinada a gesticular para o vazio, com uma careta num fotograma. Nao entrega a promessa "dupla". Candidato a retirar (decisao do fundador).
  - Custo real: 2 x 10 s x 0,112 US$ = 2,24 US$ (~2,1 EUR) de um teto de 4 EUR; a recusa nao fatura. Tempos: 6 min (recusa), 16 a 17 min (2 geracoes em paralelo, fila).
  - **Por testar:** pontape-de-bicicleta, detido-com-estilo, chegada-ao-evento, dueto-no-microfone (todos tem pessoas, mas 2 a varias: esperar o mesmo problema da dupla). ~4,2 EUR para os 4.
  - Licao: o motion control transfere SO movimento. Um titulo que promete um objeto ou animal da referencia (rato, teclado, microfone) nao se cumpre sem o cliente pedir o cenario ("Mudar o cenario", +10 moedas), o que nao foi testado.
- **Decisao do fundador (18/12/2026), depois de ver o resultado do teste:** `dupla-no-teclado` **fica no ar**, apesar de o teste mostrar que so segue uma das duas pessoas e perde o teclado (recomendacao do assistente era retirar). Risco aceite: cliente que pague 65 moedas (~3,24 EUR) por um video que nao entrega a "dupla"; o estorno automatico so cobre falha do fornecedor, nao "ficou fraco". Retirar: `UPDATE templates SET active = false WHERE slug = 'dupla-no-teclado';` (migracao nova, role dona).
- **Cartão deitado para os 2 horizontais (V29, 18/12/2026, pedido do fundador):** "dupla no teclado" e "dueto no microfone" apareciam num cartão vertical com barras pretas. Coluna `templates.landscape_preview` (default false; true nesses dois), exposta na API pública como `landscapePreview`. Previews regenerados sem barras (960x540 e 960x500; `preparar_media_fundador.py` passou a fazer isto, sem letterbox). Front: os cartões deitados (16:9) ficam juntos, lado a lado, numa grelha própria depois dos verticais (2 por linha, 1 no telemóvel); no ecrã de gerar o palco também é 16:9; na biblioteca (vídeo à espera) usa `object-fit: contain`. Só muda a apresentação: a referência, o custo e o resultado (sempre 9:16) não mudam. Reverter: `UPDATE templates SET landscape_preview = false WHERE slug = '...'` (o front volta ao cartão vertical com corte ao centro).
- **Segundo teste real no fal (18/12/2026, teto aprovado 5 EUR, 4 geracoes, Kling 2.6 Pro, sem repeticoes, o mesmo still ficticio):**
  - `dueto-no-microfone`: **recusado pelo fornecedor** (HTTP 422, "No complete upper body detected in the video"; 0 faturado). Os jogadores sao pequenos num plano largo. **Retirado do ar na V30** (nao apaga linha nem ficheiro). Ficam 11 templates; o cartao deitado da dupla fica sozinho na grelha.
  - `chegada-ao-evento`: funciona, 7,6 s. Segue o homem de oculos: pessoa da foto a gesticular e a falar animadamente no quarto dela. Perde a multidao, a camara e o cenario (so o movimento passa).
  - `detido-com-estilo`: funciona, 8,0 s. Pose de detido (maos atras das costas, sorriso, vira-se de costas) na sala da foto; **sem a policia**. Mantem-se o risco juridico aceite (gesto de detencao aplicado a fotos de terceiros).
  - `pontape-de-bicicleta`: **fraco**, so 5,5 s. A pessoa da foto faz o pontape de bicicleta bem na primeira metade; depois a referencia corta para a baliza/guarda-redes, o modelo perde a pessoa e o resto do video e um quarto vazio.
  - **Duracao:** o resultado dura MENOS que a referencia (5,5 s, 8,0 s e 7,6 s contra 9,92 s; antes 9,87 s). O fal so gera enquanto ha uma pessoa a seguir. A pagina diz "10 s": para os clips com cortes de plano a promessa nao se cumpre. A faturacao e por segundo de saida, por isso a margem so melhora.
  - Custo real do 2.o teste: 21 s x 0,112 US$ = 2,35 US$ (~2,2 EUR) de um teto de 5 EUR. **Total dos dois testes: 41 s = 4,59 US$ (~4,3 EUR).**
  - Estado final dos 7: 11 no ar com 2 testados e bons (cantor, chegada), 2 testados e aceitaveis/fracos (detido, dupla), 1 testado e fraco (pontape), 2 retirados (cachorros V28, dueto V30). Todos continuam sem som e sem troca de pessoa.
- **Decisao do fundador (18/12/2026), depois de ver o resultado do 2.o teste:** `pontape-de-bicicleta` **fica no ar**, apesar de o teste mostrar so 5,5 s e um quarto vazio na segunda metade (recomendacao do assistente era retirar). Risco aceite: cliente que pague 65 moedas (~3,24 EUR) por um video curto que acaba sem ninguem; o estorno automatico so cobre falha do fornecedor, nao "ficou fraco". Retirar: `UPDATE templates SET active = false WHERE slug = 'pontape-de-bicicleta';` (migracao nova, role dona). **No ar: 11 templates** (6 do piloto + dupla, cantor, pontape, detido, chegada).

## ADR-044 — Recuperador de pagamentos e previews com som e player (18/12/2026)

- **Contexto:** o fundador fez uma compra real (Starter, 4,99 EUR, modo live) e as 100 moedas nao entraram: a conta Stripe `ONE APP Tech` so tinha o webhook de OUTRA app (OneAppFit), nenhum do MotionMe. O Stripe nao reenvia um evento antigo para um endereco criado depois (so pela CLI deles), por isso registar o webhook sozinho nao libertava essas moedas.
- **Decisao:** `PaymentReconciler` (de 5 em 5 min) pergunta AO STRIPE (chave do backend) pelos pagamentos `CREATED` ha mais de 3 min com sessao conhecida (ultimos 10 dias, 50 por volta, mais recentes primeiro). Sessao paga e `client_reference_id` igual ao nosso id => `PaymentService.fulfill` (o mesmo caminho do webhook: valor, moeda e sessao conferidos, idempotente, `FOR UPDATE`) e alerta `payment_webhook_missed`. Sessao `expired` => `expire`. Nunca credita por um pedido recebido. O webhook continua a ser o caminho principal (e o unico para reembolsos e disputas).
- **Risco registado:** a conta Stripe live e PARTILHADA com a OneAppFit. Cada endpoint recebe os eventos de TODAS as apps da conta: (a) os `checkout.session.completed` do MotionMe batem no webhook da OneAppFit (erro 100 % no painel deles); (b) um `charge.refunded`/`charge.dispute.created` da OneAppFit chegaria ao nosso endpoint com um `payment_intent` desconhecido e o controller responde 503 (para cobrir reembolso antes do credito), logo o Stripe reenvia durante dias. Mitigacao recomendada: conta Stripe propria do MotionMe (ou marcar as nossas sessoes com `metadata.app=motionme` e ignorar o resto).
- **Previews com som:** os 12 previews no ar levam o som da referencia (AAC 96 kbps, +~100 KB cada). A grelha continua muda em loop; o ecra da trend tem player com controlos nativos (play/pausa, barra, volume, ecra inteiro) e botao "Ligar som". Os videos GERADOS so levam som nos templates com `keeps_original_sound = true` (os 6 do piloto, V26); os 5 do fundador saem mudos (V27) ate o fundador decidir e testar.
- **Webhook criado (19/12/2026, autorizacao explicita do fundador no chat):** endpoint `we_1UoO2MFLYNz4nRbqcme27TLN` na conta Stripe live `ONE APP Tech`, URL `/api/v1/webhooks/stripe` do backend de producao, so com os 6 eventos que o controller trata (`checkout.session.completed`, `.async_payment_succeeded`, `.async_payment_failed`, `.expired`, `charge.refunded`, `charge.dispute.created`), `metadata.app=motionme`. O segredo de assinatura foi para `STRIPE_WEBHOOK_SECRET` no Railway (nunca no repo nem no chat). Verificado: o servidor reiniciou e recusa pedidos sem assinatura (400). **Por provar com um evento real assinado** (primeiro `checkout.session.expired` ou a proxima compra); entretanto o recuperador cobre os pagamentos.

## ADR-045 — Troca de pessoa no cantor-e-o-rato e som nos 5 videos do fundador (V31, 19/12/2026)

- **Contexto:** a 1.a geracao real do fundador (O cantor e o rato, modo Normal, 40 moedas) saiu como "a foto dele a mexer-se como o cantor" e MUDA. Esperava a cara dele DENTRO do video original e com som. As duas coisas eram o desenho da V27 (7 do fundador: sem troca de pessoa, mudos ate serem ouvidos), mas o ecra nao o dizia (texto generico "resultado do modo escolhido", sem seletor de modo nestes trends).
- **Teste real (fal, teto aprovado 3 EUR, 2 pedidos, foto fictícia, estimativa <= 1,05 EUR):** (A) PixVerse Swap com `original_sound_switch=true`: a pessoa da foto entra no estudio vermelho original (cenario, microfone e coreografia mantidos), 720p, 9,9 s, 2 min 9 s, COM audio AAC. (B) Kling 2.6 Standard com `keep_original_sound=true`: pessoa no cenario da foto, 9,9 s, 4 min 18 s, COM audio. Nos dois o envelope do audio acompanha o original (correlacao 0,97 e 0,99, sincronizado). Prova que o fal devolve o som quando a flag esta ligada (antes so se sabia que as flags eram enviadas).
- **Decisao (V31):** `supports_swap = true` so no `cantor-e-o-rato` (uma so pessoa; os outros tem 2 a 6 pessoas ou nenhuma, continuam sem troca) e `keeps_original_sound = true` nos 5 do fundador no ar. Reverter: `UPDATE templates SET keeps_original_sound = false WHERE slug = '...'` / `SET supports_swap = false`. Texto do ecra da trend corrigido (front `ff62172`): sem troca de pessoa diz que a foto ganha o movimento no cenario da foto.
- **Riscos aceites/por confirmar:** (1) direitos da musica/voz do som (IA gerada pelo fundador; termos comerciais do Higgsfield por confirmar); (2) com som ligado, o video do cliente leva a VOZ/musica do original (formato "trend sound"); (3) so 1 teste de troca de pessoa, com foto de mulher sobre clip de homem: falta ver com uma cara real do publico; (4) o rato do ombro nao aparece na troca de pessoa.

## ADR-046 — Troca de pessoa nos 4 trends do fundador sem troca: so o pontape liga (V32, 19/12/2026)

- **Teste real (fal, teto 3 EUR aprovado, 4 pedidos PixVerse Swap, foto fictícia, ~1,6 EUR est.):** todos devolveram video com som (correlacao com o original 0,86 a 0,93), mas o modelo troca UMA pessoa e o schema NAO tem campo para escolher qual (so `keyframe_id`). Resultado: pontape-de-bicicleta OK (pessoa de fato cor-de-rosa trocada por inteiro); detido-com-estilo FALHOU (trocou um policia, o detido ficou igual); dupla-no-teclado PARCIAL (trocou um dos dois homens); chegada-ao-evento AMBIGUO (trocou a pessoa em primeiro plano, de costas; falta o fundador confirmar que e a protagonista).
- **Decisao (V32):** `supports_swap = true` so no `pontape-de-bicicleta`. Os outros tres ficam sem troca ate haver modelo/teste que acerte na pessoa certa. Suite completa 220/220.
- **Pedido do fundador (dupla):** identificar os dois rostos e pedir uma foto por rosto. Com PixVerse Swap nao e possivel (uma imagem, sem escolha da pessoa; duas passagens em cadeia nao tem alvo garantido). Pesquisa: existem modelos de troca so do ROSTO em video (mantem roupa e corpo do original) com ate 2 rostos: Half Moon AI Video Face Swap Multi (WaveSpeed, ~0,024 USD/s, par por genero), Akool (mapeamento origem->destino), Magic Hour (`face_mappings`). Na fal so se confirmou o `half-moon-ai/ai-face-swap/faceswapvideo` (entradas e preco por confirmar). Nenhum testado. Qualquer teste e custo: VALIDACAO HUMANA do teto.
- **Se avancar:** front com 2 slots de foto na dupla (1 por rosto, ordem esquerda/direita ou por genero), backend novo tipo de job com 2 imagens, ledger/estorno iguais aos outros tipos, consentimento para 2 rostos (cada foto = rosto de uma pessoa; a pessoa que sobe a foto declara os direitos).

## Auditoria pre-teste da troca de pessoa (19/12/2026) — achados
- **OK (verificado):** corpo do pedido do backend (`FalRequestBodies.swap`) = o dos testes reais; rota de consulta `fal-ai/pixverse/requests/{id}` responde 200 e o video vem em `v3b.fal.media` (passa o `isFalHost`); resultado `video.url`; falha do fal/submit -> `failAndRefund` (idempotente); timeout de processamento 30 min estorna; arquivo/exportacao nao dependem do tipo de job (ja correram em producao com o job Kling 1001f260). Suite completa 220/220.
- **NAO provado:** (1) a troca de pessoa NUNCA correu em producao (so 1 `fal_submit` desde sempre, Kling): falta provar que o PixVerse vai buscar o video/foto por URL assinado do bucket privado (pior caso: estorno automatico); (2) os testes usaram foto de CORPO INTEIRO (1152x2048); selfie so do rosto nunca foi testada; o cartao dizia que servia, corrigido (front 0a29053); (3) previa gratis: `PREVIEW_ENABLED` default false, nao confirmado se esta ligada em producao (nao se le o valor sem despejar todos os segredos).
- **Regra a manter:** nada de copy de produto a prometer o que nao foi testado com o formato de entrada real do cliente.

## ADR-047 — Conta Stripe partilhada: cada app trata so dos seus eventos (19/12/2026)

- **Contexto:** a conta live `acct_1L8u0YFLYNz4nRbq` e partilhada com o OneAppFit. Um reembolso/disputa de la chegava ao nosso webhook, nao encontrava o payment_intent e respondia 503 (Stripe reenvia durante dias: ruido e risco de alertas falsos); eventos de checkout de la caiam em `fulfill` e geravam ERROR "REVISAO HUMANA" falso.
- **Decisao do fundador:** separar POR CODIGO por agora (conta propria fica como recomendacao para antes dos primeiros clientes, ainda em aberto: o risco/disputas do Stripe e avaliado por conta e o saldo/relatorios continuam misturados).
- **Implementacao:** (1) toda a compra nova leva `metadata.app=motionme` na sessao E no payment_intent (`PaymentService.checkoutParams`); (2) eventos de sessao so contam se levam a marca nossa, ou, sem marca (sessoes anteriores), se o pagamento existe na nossa base; marca de outra app = ignorado com 200 e `event=stripe_event_not_ours`; (3) reembolso/disputa de pi desconhecido: pergunta ao Stripe pela marca do pi (`StripeSessions.paymentIntentApp`): outra app/sem marca/404 => 200 ignora; marca nossa (credito ainda por chegar, QA-19) ou Stripe indisponivel => 503 (nunca se ignora por duvida); pi conhecido nao pergunta nada ao Stripe.
- **Limites aceites:** um pagamento nosso criado ANTES da marca, ainda por pagar e reembolsado antes de o credito chegar, seria ignorado (praticamente impossivel; so existe 1 sessao assim, a Pro abandonada). Nao protege contra o risco de conta partilhada, so o ruido e o cruzamento de eventos.
- **Testes:** 8 novos (StripeOwnEventsTest); suite completa 228/228.

## ADR-048 — Politica de reembolsos: pendente ate confirmado no Stripe (19/12/2026)

- **Decisao do fundador:** reembolso fica PENDENTE ate se resolver com o Stripe; nunca se entrega/anuncia nada ao cliente antes de resolvido no Stripe; o primeiro cliente pode esperar; prazos em dias uteis.
- **Como o sistema ja se comporta (verificado no codigo):** a app nunca move dinheiro (reembolso = pessoa no painel do Stripe); o saldo de moedas so muda quando chega `charge.refunded`/disputa do Stripe (`PaymentService.reverse`); a devolucao de moedas por geracao falhada e automatica e nao envolve o Stripe.
- **Feito (front 5081e40):** secao "6. Reembolsos" nos Termos (pedido por email, analise em ate 5 dias uteis [numero a confirmar pelo fundador], pendente ate confirmado no Stripe, prazos por meio: MB WAY minutos, Multibanco ~1 dia, cartao 5-10 dias uteis, segundo a documentacao do Stripe) e uma frase em /moedas e /precos. Texto de rascunho: precisa da revisao juridica ja prevista.
- **Lacunas conhecidas (nao feitas):** (1) o webhook live so assina `charge.refunded` e `charge.dispute.created`: um reembolso que FALHA depois (`refund.failed`/`refund.updated`, Stripe devolve o dinheiro ao saldo e pede outra via) nao e detetado, o saldo de moedas ja foi retirado => a pessoa ve-lo no email/painel do Stripe e repoe as moedas (credito manual so pela role dona); (2) nao ha botao "pedir reembolso" nem estado `refund_pending` na app: um pedido silencioso sem alerta nao serve enquanto `ALERT_EMAIL` estiver desligado; (3) durante a analise o cliente ainda pode gastar as moedas (so o shortfall bloqueia a conta depois do reembolso).


## ADR-049 — Escolha da pessoa do video (Magic Hour) e marca de agua (V33/V34, 20/12/2026)

- **Pedido do fundador:** ver na app as pessoas do video do trend, cada uma com o seu lugar de foto (layout do Magic Hour "Face Images / Specific faces"), e marca de agua nos videos gerados, tambem nos pagos.
- **Decisao (pessoa):** novo tipo de job `CHARACTER_REPLACE` (Magic Hour `POST /v1/character-replace`, modo `replace`, selecao por ponto). O cliente escolhe QUAL pessoa do trend passa a ser ele; os pontos (x, y, segundo) vivem em `template_people` (V33/V34; 12 pessoas em 11 trends, pontos lidos a mao dos frames, NAO testados no Magic Hour). Porta tripla `PersonPickGate` (seguro por defeito): so liga com (a) provider que suporta (`MAGICHOUR_API_KEY` definida), (b) preco ATIVO de `CHARACTER_REPLACE` em `job_prices`, (c) o trend ter pessoas. Desligada: a API nao mostra pessoas, o create devolve 400 `PERSON_PICK_NOT_AVAILABLE`, nada e debitado, o ecra e o de sempre.
- **Preco:** linha `CHARACTER_REPLACE` semeada INATIVA (65 moedas / 60c sao marcadores, custo NAO medido). VALIDACAO HUMANA: o fundador decide o preco depois de medir o custo real num teste com teto; so o dono do schema ativa (a app tem so SELECT em `job_prices` e `template_people`).
- **Decisao (marca):** `WATERMARK_MODE` = ALL (por defeito, como pedido: tambem pagos) | PREVIEW | OFF. A decisao fica gravada no job (`generation_jobs.watermark`) na criacao. Com marca, `result_key` = copia carimbada (ffmpeg, logo 30% da largura, canto inferior direito acima da zona de UI) e `clean_key` = copia limpa PRIVADA. Enquanto a copia carimbada nao existe o job aparece `finalizing` e o link limpo do fornecedor NUNCA e entregue; esgotadas as tentativas de arquivo entrega-se o link do fornecedor (pagar e nao receber e pior). Os dois caminhos de apagamento (retencao e conta) apagam tambem `clean_key`.
- **Limites/por confirmar:** API do Magic Hour so lida na documentacao (sem chave, sem gasto); host do resultado `d28dkohlqf5vwj.cloudfront.net` e o do exemplo da doc; termos comerciais (plano gratis tem marca e sem uso comercial) por ler; a dupla (2 pessoas) escolhe UMA por geracao (duas fotos/jobs encadeados fica para depois); prévia gratis so se oferece em trends de uma pessoa.
- **Verificado:** suite backend com Docker+ffmpeg; teste real de ffmpeg (tamanho/duracao/audio mantidos, so o canto muda); fluxo no browser contra pilha local descartavel (simulado): grelha de pessoas, foto no lugar escolhido, debito 65, job `CHARACTER_REPLACE` com alvo e `watermark=true`, estado "A finalizar" no ecra; com o preco inativo as pessoas desaparecem.

## ADR-050 — Motor da escolha de pessoa passa a ser o H3 Max Recast da fal (V35, 20/12/2026)

- **Pedido do fundador:** "Sim, liga" depois de ver o teste real do H3 Max com a selfie dele (aprovado com teto de 3 EUR; 1 geracao, ~1,08 US$).
- **Decisao:** `PERSON_PICK_ENGINE` = `FAL` (defeito) | `MAGICHOUR` (so com `MAGICHOUR_API_KEY`) | `OFF` (travao de emergencia: desliga tudo sem mexer no preco). Com `FAL`, o `CHARACTER_REPLACE` vai para `minimax/h3-max/recast` na mesma conta e chave do resto (`FAL_KEY`): uma foto em `reference_image_urls`, `resolution` por `FAL_RECAST_RESOLUTION` (768P por defeito; 1080P custa ~2,7x), `enable_safety_checker=true`. O id do job leva o prefixo `rc:` e o poll pergunta a `minimax/h3-max/requests/{id}` (rota confirmada contra um job real concluido, so leitura). Magic Hour fica como motor alternativo, nunca testado a sério.
- **Escolha da pessoa:** o H3 Max nao escolhe por ponto: escolhe por ordem (esquerda->direita) ou por texto. Trends com uma so pessoa nao levam texto (verificado no teste real: troca a pessoa principal). A dupla leva `template_people.prompt_en` (V35): "the man in the dark suit standing on the left" / "the man in the t-shirt standing on the right" + "Keep every other person exactly as in the original video." A descricao NUNCA sai pela API (a vista `PersonView` nao a tem). A pessoa 2 da dupla por texto NAO foi testada.
- **Som:** o endpoint nao tem interruptor de som e o resultado leva sempre o audio do video original. Por isso `withPeople` e `target()` so servem trends com `keeps_original_sound` (V24/V31); sem som aprovado = sem escolha de pessoa e o pedido e recusado. Hoje as 11 trends com pessoas (V34) tem som aprovado (V26/V31), por isso nada fica de fora; se o fundador tirar o som a um trend, esse trend perde a escolha de pessoa em vez de a servir com o audio errado.
- **Duracao:** o endpoint pede 5-30 s. Os 13 previews medidos (ffprobe) vao de 6,04 s a 9,93 s: todos servem. Fora do intervalo falha ANTES de gastar uma vaga do teto por hora e antes de ir para a fal (estorno completo no `GenerationService`).
- **Custo medido (nao estimado):** 21,56 unidades x 0,05 US$ = ~1,08 US$ por 5 s a 768P (~0,216 US$/s). Pior caso do catalogo = 10 s = ~2,16 US$ = ~2,06 EUR. V35 poe `est_provider_cost_cents = 215` e `coins = 100` (marcador que cobre a margem 1,5x do `PricingGuard`: receita liquida do pior pacote ~3,30 c/moeda -> >= 98 moedas). **A linha CONTINUA INATIVA.** VALIDACAO HUMANA: o preco final e do fundador. Ativar so pelo dono do schema (a app so tem SELECT).
- **Interruptor triplo mantido:** (a) motor capaz, (b) preco ativo, (c) trend com pessoas (e som aprovado). Hoje (b) falta: a API devolve 0 pessoas e o create devolve 400 `PERSON_PICK_NOT_AVAILABLE` sem debitar.
- **Seguranca:** `app.fal.base-url` (so para testes) so aceita `https://` ou `http://127.0.0.1:` para a chave nunca seguir para um destino arbitrario; resultado so aceite de `*.fal.media`/`*.fal.run` em HTTPS; id do pedido validado; erros nunca incluem a chave.
- **Por confirmar (limites honestos):** 1 so amostra (semente aleatoria, a cara pode variar); termos comerciais do MiniMax H3 Max na fal por ler; pessoa 2 da dupla por texto e as outras 10 trends por testar; a qualidade a 768P e a do teste; a roupa vem da selfie (nao ha "roupa que condiga com o trend").

### ADR-050 — addendum (20/12/2026, V36): teste da dupla e custo corrigido

- **Teste real aprovado ("Sim, teto 3 EUR", 2 geracoes, corte de 5 s da dupla, 768P, selfie do fundador):** o texto em ingles escolhe a pessoa certa nas duas. Pessoa 1 ("the man in the dark suit standing on the left" — o fato e cinzento, funcionou na mesma): o homem de fato passa a ser o fundador e o de t-shirt fica igual. Pessoa 2 ("the man in the t-shirt standing on the right"): o de t-shirt passa a ser o fundador e o de fato fica igual. Cara muito proxima da selfie (cabelo, pera, brinco); roupa da selfie (camisola branca); cenario, movimentos e audio mantidos; 85 s cada, saida 1344x768 24 fps com audio. A descricao em V35 fica como esta.
- **Custo:** 27,99 unidades por geracao = ~1,40 US$ / 5 s (~0,28 US$/s), contra 21,56 unidades (~0,22 US$/s) no trend vertical. Gasto total deste teste ~2,80 US$ (~2,67 EUR), abaixo do teto de 3 EUR. O custo depende do video e nao so da duracao.
- **Correcao (V36, linha continua INATIVA):** pior caso = 0,28 US$/s x 10 s = ~2,80 US$ = ~2,67 EUR -> `est_provider_cost_cents = 280`; margem 1,5x pede >= 128 moedas -> marcador `coins = 130` (~1,53x). O V35 (215c / 100 moedas) dava so ~1,2x na dupla: nao ativar nunca com esses valores. Ao cliente, 130 moedas = ~5,50 a 6,50 EUR com IVA. VALIDACAO HUMANA: preco final e ativacao sao do fundador.
- **Ainda por confirmar:** termos comerciais do MiniMax H3 Max na fal; as outras 9 trends de 1 pessoa (so testada a "chegada-ao-evento"); variacao entre amostras (2 amostras por pessoa na dupla, 1 na chegada); custo por trend (varia com o video: medir os outros se se quiser preco por trend).

## ADR-051 — Uma foto por pessoa do video (V37, 20/12/2026)

**Contexto:** o fundador pediu, desde o inicio, "na dupla, identificar o rosto dos dois e pedir uma foto em cada rosto". A 1.a versao (ADR-050) so deixava escolher UMA pessoa e dar UMA foto: erro de leitura do pedido, corrigido aqui. Pergunta do fundador: "como ela vai saber em qual rosto?".

- **Ligacao foto -> rosto:** cada pessoa do trend aparece no ecra com a sua cara e, ao lado, o SEU espaco de foto. O cliente liga cada foto a uma pessoa pelo `personId` (nao por ordem de upload). Quem fica sem foto fica como no video original. Pelo menos uma foto.
- **API (retrocompativel):** `photoAssetId` + `targetPersonId` continuam a ser o par 1; `morePeople: [{personId, photoAssetId}]` (max. 3) traz os restantes. Tabela `job_person_photos(job_id, person_id, photo_asset_id)` (V37, PK `(job_id, person_id)`, grant SELECT+INSERT ao papel da app: nunca se altera nem apaga) guarda TODOS os pares.
- **Validacao (400, nada debitado, nada enviado):** pessoa repetida (`PERSON_DUPLICATED`); mais pessoas do que o motor troca (`TOO_MANY_PEOPLE`); pessoa de outro trend ou de trend sem som aprovado (`PERSON_NOT_FOUND`); foto de outro utilizador ou ja apagada (404 do `assetKey`). `maxPeople` por trend vai na API para o ecra bloquear os espacos a mais.
- **Motor:** `VideoProvider.maxPersonReplacements` (FAL 4, limite do H3 Max; Magic Hour 1; por defeito 1). O H3 Max recebe `reference_image_urls` por ORDEM DA POSICAO no video (esquerda -> direita, a ordem por defeito do modelo) e um texto "Replace <homem de fato> with the person in reference image 1, and <homem de t-shirt> with the person in reference image 2, keeping each person's exact face identity" (+ "Keep every other person exactly as in the original video" so quando sobram pessoas). Sem descricao de TODAS as pessoas trocadas nao ha texto e vale a ordem por defeito.
- **Preco:** um preco por video (130 moedas, inativo), seja 1 ou 2 fotos. O custo com DUAS referencias na mesma geracao NAO esta medido: a estimativa de 280c assume o mesmo custo (a fal cobra por segundo de video, nao por referencia, no que medimos).
- **RGPD:** a limpeza de uploads (`purgeOldUploads`) nao apaga nenhuma das fotos de um job em curso (as extras estao protegidas via `job_person_photos`); apagar a conta continua a apagar todos os assets do utilizador.
- **Ecra:** rascunho no dispositivo guarda uma foto por pessoa (IndexedDB, 1 h); fotos so sobem no "Gerar"; cada foto sobe uma vez mesmo que a criacao falhe e se repita.
- **Verificado:** suite completa 297/297; ecra testado em pilha local descartavel (provedor simulado, preco ativado so nessa base): 2 fotos diferentes -> 130 moedas -> 2 pares ligados as 2 pessoas certas; recarregar a pagina repoe as 2 fotos. Bug apanhado nesse teste: o provedor simulado so aceitava 1 pessoa.
- **Teste real aprovado ("Sim, teto 3 EUR", 21/12/2026) — mapeamento CONFIRMADO:** dupla (corte de 5 s, 768P), selfie do fundador + mulher ficticia (frame de um preview nosso, cabelo curto escuro). Ordem A (imagem 1 = selfie, imagem 2 = mulher): selfie no homem de fato (esquerda), mulher no de t-shirt (direita). Ordem B (trocadas): mulher na esquerda, selfie na direita. Ou seja, a foto segue o NUMERO DA IMAGEM (e logo a ordem esquerda->direita que o backend envia), nao o genero nem a "pessoa principal". Roupa e corpo vem das fotos; cenario, movimento e som originais mantidos. Saida 1344x768 com audio.
- **Custo com 2 referencias MEDIDO:** 27,99 unidades = 1,40 US$ por geracao, IGUAL ao de 1 referencia (cobra por segundo de video, nao por foto). Gasto do teste: 2 x 1,40 = 2,80 US$ (~2,67 EUR), abaixo do teto de 3 EUR. `est_provider_cost_cents = 280` e `coins = 130` mantem-se (margem ~1,53x no pior caso de 10 s).
- **Ainda por confirmar:** termos comerciais do MiniMax H3 Max na fal; as outras 9 trends de 1 pessoa; variacao entre amostras (1 amostra por ordem); direitos do clip da dupla (conteudo de terceiros, "Direitos NAO verificados"). Preco CONTINUA inativo ate ao sim do fundador.

### ADR-051 — ativacao (21/12/2026, V38): "Ativar a 130"

- **Decisao do fundador (VALIDACAO HUMANA, dinheiro):** ligar a escolha de pessoa a 130 moedas. A V38 faz `UPDATE job_prices SET active = true WHERE job_type = 'CHARACTER_REPLACE' AND coins = 130 AND est_provider_cost_cents = 280 AND NOT active`: so liga o preco aprovado; se a linha tiver outro valor nao ativa em silencio e o arranque nao falha.
- **Base:** custo medido 1,40 US$/5 s (igual com 1 ou 2 fotos), pior caso 10 s = 280c; margem ~1,53x no pior pacote (minimo 1,5x); mapeamento foto -> pessoa provado nas duas ordens. Travoes que ficam: teto `FAL_MAX_SUBMITS_PER_HOUR`, duracao 5-30 s, so trends com som aprovado, estorno automatico se falhar.
- **Desligar (sem deploy):** `UPDATE job_prices SET active = false WHERE job_type = 'CHARACTER_REPLACE';` pelo dono do schema; o ecra volta ao de sempre e o create devolve 400 `PERSON_PICK_NOT_AVAILABLE` sem debitar.
- **Risco aceite e a vigiar:** a dupla e um clip de terceiros com direitos NAO verificados; termos comerciais do H3 Max na fal por ler; so 1 das 10 trends de 1 pessoa testada; custo real por video (fal) a comparar com 280c nas primeiras vendas.

## ADR-052 — Ops do MotionMe: saldo do fal, metricas e copias de seguranca (V39, 24/12/2026)
- Pedido do fundador: painel do MotionMe dentro do Ops, com troca de projeto como a troca de conta do Instagram; o mais importante e saber quanto resta no fal ANTES de acabar.
- Saldo lido na API de faturacao do fal (so leitura) de 10 em 10 min e guardado. Avisa abaixo de 10 USD (1x/dia) e de 5 USD (de 6 em 6 h). Se nao conseguir ler, tambem avisa: "sem noticias" nao e "tudo bem".
- Custo REAL por video: `provider_costs` (fal) cruza com `generation_jobs.provider_job_id`. O que nao cruza aparece como "fora do site" (testes).
- Login unico: o Ops valida a sessao no OneAppFit e chama o MotionMe com `X-Ops-Key`. O MotionMe nao tem contas de administrador; sem chave, a API de Ops esta fechada.
- Privacidade: `request_log` guarda so a rota-modelo (sem IP, sem utilizador, sem query), 30 dias; `email_log` mascara o destinatario e nunca guarda o texto; os erros passam por `Scrub` (emails, chaves e links assinados).
- Copia diaria em SQL (`COPY`) numa so fotografia, relida e comparada por SHA-256 antes de contar como boa. O restauro e manual (runbook), de proposito.
- Nada aqui gasta dinheiro: carregar saldo no fal continua a ser feito por uma pessoa no site do fal (VALIDACAO HUMANA).

## ADR-053 — Videos pagos sem marca de agua (25/12/2026)
- **Pedido do fundador:** "tira a marca de agua dos videos pagos". Substitui a parte da marca da ADR-049 (que a punha tambem nos pagos).
- **Decisao:** `WATERMARK_MODE` passa a ter `PREVIEW` por defeito: o video pago sai limpo, a previa gratis (hoje desligada) continua com marca. Voltar atras: `WATERMARK_MODE=ALL`, sem mexer no codigo.
- **Porque:** quem paga na Magic Hour, Viggle e Pollo recebe o video sem marca (estudo de precos, 24/12/2026).
- **So afeta videos NOVOS:** a decisao fica gravada no job. Os ja feitos com marca mantem-na (a copia limpa privada existe em `clean_key`, se um dia se quiser trocar).
- **Efeito lateral bom:** sem carimbo o ficheiro do fornecedor e guardado byte a byte (nao passa pelo ffmpeg) e deixa de haver a espera "A finalizar". Os formatos de publicacao (9:16, 4:5) continuam a ser recodificados.
- **Nao e o aviso de IA:** a marca so dizia "MotionMe". Os termos prometem videos identificados como "Gerado por IA"; esse texto esta nas paginas do site e NAO dentro do ficheiro. Fica por resolver a parte (AI Act, art. 50.o; confirmar com advogado).

## ADR-054 — 1 video = 4,99 EUR nos trends ate 8 s (V40, 25/12/2026)
- **Decisao do fundador (VALIDACAO HUMANA, dinheiro):** "vai ser isso mesmo, 4,99" (proposta B do estudo de precos). `CHARACTER_REPLACE` passa de 130 para 100 moedas, o que o pacote de 4,99 EUR da. Os pacotes e o Stripe nao mudam: 100 / 500 / 1300 moedas = 1 / 5 / 13 videos.
- **Trends com mais de 8 s:** linha propria `CHARACTER_REPLACE_LONG`, 130 moedas / 280c, exatamente como estavam. A 100 moedas ficavam abaixo da margem minima. A regra vive em `PersonPickPrice` (8 s) e vale para cobrar, mostrar (`pickCoins` na API de trends) e somar custos no Ops. O tipo de job nao muda. Desligar so os longos: `active = false` nessa linha.
- **Custo guardado (215c):** ritmo mais caro ja medido (0,28 US$/s) x 8,04 s = 2,25 US$ = 2,11 EUR, mais folga. Margem 1,53x no pior pacote. Foi por isto que se avancou sem o video de teste.
- **Por confirmar:** nenhum dos 6 trends de 6-8 s foi gerado com o H3 Max; falta ver se a cara fica reconhecivel e o custo real (`provider_costs`). Se um video de 8 s passar de 2,29 US$ (215c), rever o preco.
- **Ecra:** os pacotes passam a contar o video recomendado (100 moedas), nao o da propria foto (65).
- **Voltar atras:** `UPDATE job_prices SET coins = 130, est_provider_cost_cents = 280 WHERE job_type = 'CHARACTER_REPLACE';` pelo dono do schema.

## ADR-055 — Nome e dominio escrevem-se uma vez (25/12/2026)
- **Contexto:** o fundador vai trocar o nome e comprar um dominio, e quer vender no proprio dia. O dominio vivia em 5 variaveis do Railway (`APP_PUBLIC_URL`, `CORS_ALLOWED_ORIGINS`, `STRIPE_SUCCESS_URL`, `STRIPE_CANCEL_URL`, `EMAIL_FROM`) e o nome antigo estava escrito a mao em ecras, icones e na marca de agua. Esquecer uma mandava quem pagou para o site antigo.
- **Decisao:** no backend bastam `APP_PUBLIC_URL` e `APP_BRAND_NAME`; o resto deriva (`SiteAddress`). As variaveis antigas do Stripe so contam se `APP_PUBLIC_URL` for invalido; `CORS_ALLOWED_ORIGINS` so acrescenta. No site bastam `NEXT_PUBLIC_BRAND_NAME` e `NEXT_PUBLIC_SITE_URL`.
- **Emails:** sem dominio proprio ficam como estavam (nao saem), por decisao do fundador. Com dominio, um `EMAIL_FROM` por preencher passa sozinho a "Marca <no-reply@dominio>". Um `EMAIL_FROM` valido continua a mandar.
- **Desenho dos emails (26/12/2026):** o fundador achou o texto simples "horrivel". Cada email escreve-se uma vez em blocos (`EmailMessages`) e o `EmailTemplate` tira dai o HTML e o texto. Sem imagens (o Outlook bloqueia-as em remetentes novos). Ver em `build/email-preview` depois de correr `EmailTemplateTest`.
- **Respostas dos clientes:** `no-reply@` nao tem caixa. Os emails so pedem "responda a este email" se `EMAIL_REPLY_TO` tiver um endereco que alguem le; sem ele, dizem que o endereco nao recebe respostas.
- **Amostras das trends:** a base guarda-as com o endereco da Vercel; o site abre-as pelo caminho, no dominio atual (`previews.ts`). Nao e preciso mexer na base.
- **Marca de agua:** usa `/watermark/<marca>.png`; sem ficheiro para o nome novo, so o simbolo. Nunca o nome antigo.
- **NAO muda com o nome:** `StripeOrigin.VALUE` ("motionme"), que separa os pagamentos desta app dos do OneAppFit na conta partilhada. Muda-lo fazia perder pagamentos.
- **Travao:** `tests/brand.test.ts` falha se alguem voltar a escrever o nome ou o dominio num ecra; `RenameDayTest` faz a troca com o `application.yml` verdadeiro.
- **Resolvido no ADR-056:** a pagina de pagamento do Stripe mostrava "ONE APP Tech" (nome da conta).
- **Nome escolhido pelo fundador (2026-12-25): SelfieMotion, em `selfiemotion.com`** (comprado na GoDaddy). Logotipo da marca de agua em `watermark/selfiemotion.png`. O nome so muda quando as variaveis mudarem (passos no `deploy-runbook.md`). Marca registada: por confirmar no registo europeu.

## ADR-056 - A pagina de pagamento mostra o nome da app (2026-12-25)
**Decisao do fundador:** mostrar o nome da app no Checkout em vez de "ONE APP Tech", sem mexer na conta Stripe (partilhada com o OneAppFit). Fecha o ponto pendente do ADR-055.
- Cada sessao de Checkout leva `branding_settings.display_name` = `APP_BRAND_NAME`: muda sozinho no dia da troca de nome.
- O campo so existe desde a versao `2025-09-30.clover` da API; o stripe-java 28.1.0 fixa uma anterior. A versao nova vale so para este pedido (webhooks e leituras ficam como estavam), para nao atualizar a biblioteca inteira.
- Se o Stripe recusar o pedido (400), repete sem o nome e com outra chave de idempotencia; log `event=checkout_brand_refused`. Avarias (5xx/rede) nao repetem: o pagamento fica FAILED como antes.
- Limite: o Stripe diz que o nome do negocio continua a aparecer nos termos, recibos e outros sitios. O extrato do cartao tambem nao muda.
- Testes: `CheckoutBrandTest`. Confirmado ao vivo em 2026-12-25: compra real aberta (sem pagar) com "MotionMe" no topo e `display_name` = MotionMe no Stripe.
- **Visto na mesma pagina e que o codigo nao muda** (vem da conta): o titulo do separador e a linha "ONE APP Tech contribuira com 1% da sua compra" (Stripe Climate). O 1% e cobrado: 5 centimos na venda de 4,99 EUR de 2026-12-18.
- **Decisao do fundador (2026-12-25): fica a conta partilhada**, com o nome dela no separador, recibos e extrato. Alternativa recusada por agora: conta Stripe propria para esta app, criada ja com o nome final. O Stripe pede contas separadas para projetos independentes (docs: get-started/account/multiple-accounts). Resolve separador, recibos e extrato, e separa metodos de pagamento e Climate do OneAppFit. No servidor muda `STRIPE_SECRET_KEY` e `STRIPE_WEBHOOK_SECRET`.

## ADR-057 - Comprar um so video: 1,99 / 3,00 / 4,99 / 5,99 EUR (V41 e V42, 2026-12-25)
**Decisao do fundador (VALIDACAO HUMANA, dinheiro):** "na minha foto deixar 3 euros, no video do trend deixar 4,99, deixar os combos mas poder comprar unitario tambem, se nao a galera ve o valor, ja assusta e sai". Antes, um trend de 10 s (130 moedas) so se pagava com o pacote de 21,99 EUR.
- **Dois pacotes novos:** `FOTO_1` 65 moedas = 3,00 EUR; `TREND_LONGO_1` 130 moedas = 5,99 EUR. O `STARTER` (100 moedas, 4,99 EUR) e o video avulso no trend. Os combos (500 e 1300) e os precos em moedas nao mudam.
- **Trends acima de 8 s a 5,99 EUR e nao 4,99:** a 4,99 EUR ficam 366 c liquidos e o `PricingGuard` exige 420 c (280 c x 1,5): a app nao arrancava. 5,99 EUR (445 c) passa, e o fundador tinha referido esse valor na mesma mensagem. Passar para 4,99 EUR obriga a baixar a margem minima ou a medir um custo menor: decisao dele.
- **A folga e minima:** o pacote de 3,00 EUR e agora o pior valor por moeda (3,234 c). A 2,99 EUR, ou com um combo mais barato, ou com um custo estimado mais alto, a app nao arranca. Testar antes de mexer (`SingleVideoPurchaseTest`).
- **O site nao tem lista propria:** um pacote e "um so video" quando da exatamente as moedas de um tipo de video (`singleVideoOf`). Se mudar o preco em moedas, mudar tambem o pacote, senao passa a aparecer como combo.
- **Ecra:** com um video em curso, a compra abre em "So este video" e os combos vem depois. O preco em euros so aparece se se puder mesmo pagar esse valor por um video. A escolha de qualidade so aparece se "Normal" ficar mesmo mais barata (`normalIsCheaper`).
- **"Normal" a 1,99 EUR (V42):** o fundador viu que "Normal" (40 moedas, 720p) se pagava ao mesmo preco que a maxima (3,00 EUR) e decidiu: "Sim, a 1,99 EUR". Pacote `NORMAL_1`, 40 moedas. Sobram cerca de 0,65 EUR por video (131 c liquidos menos 65 c de custo estimado), antes de imposto, anuncios e custos fixos.
- **Voltar atras:** `UPDATE coin_packages SET active = false WHERE code IN ('NORMAL_1', 'FOTO_1', 'TREND_LONGO_1');` pelo dono do schema. Compras ja feitas ficam validas.

## ADR-058 - Custo real por video, com o que sobrou (2026-12-25)
**Pedido do fundador:** ver quanto cada video custou de verdade, logo depois de gerado, guardar e usar para analise.
- **O custo ja era guardado** (`provider_costs`, V39): vem da faturacao do fal, por pedido, e liga-se ao video por `provider_job_id`. Faltava a analise.
- **Quase na hora:** `FalAccountWatcher.catchUp` pergunta ao fal de 2 em 2 minutos enquanto houver um video acabado ha menos de 2 horas sem custo; sem videos a espera nao faz pedidos. Quanto tempo o fal demora a fechar a conta de um pedido NAO foi medido.
- **`GET /api/v1/ops/video-costs?days=&limit=`** (`VideoCosts`): por video, por tipo e por trend; custo real, previsto, rendeu, sobrou. Sem email nem conta. Painel: Ops > MotionMe > Custo por video, com ficheiro para Excel.
- **"Rendeu"** = moedas gastas x valor liquido (sem IVA nem taxa do pagamento) de cada moeda desse cliente = o que pagou / TODAS as moedas que recebeu. Moedas oferecidas nao sao receita e baixam o valor. Video falhado e previa gratis renderam zero, mesmo que o fal tenha cobrado.
- **Sem custo ainda = nulo, nunca zero.** Entram nas somas so os videos com custo apurado.
- **Trends ate 8 s e acima de 8 s aparecem separadas** (tambem em `/ops/fal`): antes a media juntava as duas e escondia se os 4,99 EUR aguentam.
- **Cambio fixo** (`app.ops.usd-to-eur`, 0,955): serve para comparar com o previsto; nao e contabilidade.
