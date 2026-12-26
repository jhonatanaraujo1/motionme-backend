# Runbook de deploy (Railway + Vercel) — PREPARADO, NADA PUBLICADO

Nada foi publicado nem criado em Railway, Vercel ou Stripe. Cada passo abaixo é do fundador (conta, dinheiro, segredos).

## Backend (Railway) — `railway.json` na raiz, Dockerfile multi-stage, non-root
Serviços: 1) app (este repo) 2) Postgres 16 (plugin Railway) 3) bucket S3-compatível (Railway Bucket/R2/Tigris).
Variáveis (todas obrigatórias, sem valores por defeito inseguros): DB_URL (jdbc:postgresql://…), DB_USER/DB_PASSWORD (dono do schema, só Flyway), DB_APP_USER/DB_APP_PASSWORD (runtime, ≥16 chars), JWT_SECRET (≥32 bytes), CORS_ALLOWED_ORIGINS (domínio Vercel, nunca `*`), STRIPE_SECRET_KEY, STRIPE_WEBHOOK_SECRET, STRIPE_SUCCESS_URL, STRIPE_CANCEL_URL, STORAGE_*, APP_PUBLIC_URL (domínio do front), EMAIL_PROVIDER=resend, RESEND_API_KEY, EMAIL_FROM (domínio verificado), VIDEO_PROVIDER (por decidir), SPRING_PROFILES_ACTIVE=prod.
Health: `/actuator/health`. Migrações V1–V10 correm no arranque (Flyway).

## Front (Vercel) — pasta `web/`
Root Directory = `web`. Variáveis: ver `web/.env.example` (API_BASE_URL server-only apontando ao Railway). O refresh token fica em cookie httpOnly no domínio do front (BFF).

## Stripe (humano)
1. Pedir ao suporte confirmação escrita sobre venda de "moedas/créditos" (lista de negócios restritos) — BLOQUEIA lançamento.
2. Dashboard: ativar MB WAY e Multibanco (métodos dinâmicos), moeda EUR, IVA incluído no preço.
3. Webhook → `https://<api>/api/v1/webhooks/stripe` com eventos: checkout.session.completed, checkout.session.async_payment_succeeded, checkout.session.async_payment_failed, checkout.session.expired, charge.refunded, charge.dispute.created.
4. Reembolsos/disputas decididos por humano no Dashboard; o app só retira as moedas não gastas (shortfall vai para o log "REVISAO HUMANA").
5. Faturação certificada (ATCUD) com contabilista: o recibo do Stripe pode não bastar.

## Antes de ligar tráfego (VALIDAÇÃO HUMANA)
Parecer jurídico (consentimento v2, termos, privacidade), DPA com o fornecedor de IA, marca de IA/C2PA nos vídeos, cópia dos resultados para o nosso storage (SEC-L2-06), licenças de música/coreografia dos templates, qualquer gasto em ads.

## Variáveis novas (2026-12-15)
- `BFF_SHARED_SECRET` (>= 32 chars aleatórios): MESMO valor no Railway e na Vercel. Sem ele, o limite por IP trata todos os utilizadores como um só.
- `UPLOAD_RETENTION_DAYS` (omissão 30).
- O `Dockerfile` arranca com perfil `prod`: exige email real (Resend) e SSL no DB; se faltar, a app não sobe (intencional).

## Ops do MotionMe (24/12/2026)
O painel vive no projeto `actflow-ops` (menu de projetos, MotionMe) e fala com `/api/v1/ops/**` por uma chave entre servidores.
- Railway (backend): `OPS_API_SECRET` (>= 32 chars). Vazia ou curta = API de Ops fechada (401).
- Vercel (actflow-ops): `MOTIONME_OPS_KEY` com o MESMO valor, sem `NEXT_PUBLIC_`. `MOTIONME_BACKEND_URL` so se o endereco mudar.
- Opcionais no Railway: `FAL_BALANCE_WARN_USD` (10), `FAL_BALANCE_CRITICAL_USD` (5), `BACKUP_KEEP_DAYS` (30), `OPS_TELEGRAM_BOT_TOKEN` + `OPS_TELEGRAM_CHAT_ID` (alertas no telemovel; so com os dois).
- A `FAL_KEY` precisa de permissao de faturacao. Sem ela o painel mostra "sem permissao" e sai o alerta `fal_balance_unreadable`.
- Trocar a chave: por a nova no Railway e na Vercel e publicar os dois. No intervalo o painel diz "chave recusada"; o site dos clientes nao e afetado.

### Restaurar uma copia (APAGA os dados atuais; decisao de uma pessoa)
O ficheiro `.sql.gz` tem SO dados: o schema vem das migracoes. Precisa de uma role superuser (a `postgres` do Railway), nao da role de runtime.
1. Ensaiar primeiro numa base vazia: criar a base e arrancar o backend uma vez apontado a ela (o Flyway cria as tabelas). Usar a mesma versao do codigo ou mais nova que a da copia (a versao esta na 1.a linha do ficheiro).
2. Parar o backend, para nada escrever a meio.
3. Fazer uma copia do estado atual, mesmo estragado.
4. `gunzip -c motionme-AAAAMMDD-HHMMSS-xxxxxxxx.sql.gz | psql "<ligacao>"`. Corre numa so transacao: se falhar, fica tudo como estava.
5. Arrancar o backend e confirmar no Ops: contas, saldos e ultimos pagamentos.
6. Voltar a apagar as contas que pediram eliminacao DEPOIS da data da copia (RGPD): o restauro traz os dados delas de volta.
7. Comparar os pagamentos do Stripe desde a data da copia: o recuperador de pagamentos so olha para tras um periodo curto.
Os ficheiros (fotos e videos) estao no bucket e nao entram na copia.

## Dia da troca de nome e dominio (ADR-055)
Pela ordem. "Fundador" = conta, dinheiro ou segredo.
**Valores (2026-12-25):** nome `SelfieMotion`, endereco `https://selfiemotion.com` (sem `www`; o `www` redireciona). Dominio comprado na GoDaddy; o DNS gere-se la. Nao mudar o passo 3 antes de o endereco abrir: o regresso do pagamento segue-o.
1. **Dominio (fundador):** comprar. Na Vercel, projeto do site > Domains: juntar o dominio e por o DNS que ela pedir. Escolher um so endereco principal (com ou sem `www`) e usa-lo igual nos passos 2 e 3.
2. **Vercel, variaveis:** `NEXT_PUBLIC_BRAND_NAME` = nome novo; `NEXT_PUBLIC_SITE_URL` = `https://dominio`. Depois Redeploy (sem ele nada muda).
3. **Railway, motionme-backend:** `APP_BRAND_NAME` = nome novo; `APP_PUBLIC_URL` = `https://dominio`. As de Stripe, CORS e `EMAIL_FROM` podem ficar como estao.
   Confirmar no log de arranque: `event=site_address brand="..." site=https://dominio checkout_return=https://dominio/?checkout=success` e `event=email_sender ... valid=true`.
4. **Resend (fundador):** juntar o dominio, por os registos DNS e esperar por "verified". A chave `RESEND_API_KEY` tem de poder enviar por esse dominio.
   Feito em 26/12/2026: `selfiemotion.com` aprovado no Resend (Irlanda), chave nova no Railway, primeiro email entregue (caiu no lixo do Hotmail: dominio comprado no proprio dia). Falta `EMAIL_REPLY_TO` com a caixa que recebe as respostas.
5. **Dados legais, Vercel (fundador):** `NEXT_PUBLIC_LEGAL_NAME`, `NEXT_PUBLIC_LEGAL_NIF`, `NEXT_PUBLIC_LEGAL_ADDRESS`, `NEXT_PUBLIC_CONTACT_EMAIL`. O aviso "Versao de trabalho" esta em `web/src/components/LegalLayout.tsx` e so sai com a revisao feita.
6. **Stripe:** MB WAY e Multibanco ja estao ligados (fundador, 2026-12-25). O webhook aponta ao Railway: nao muda.
7. **fal (fundador):** carregar saldo.
8. **Prova final, com uma conta nova:** registo > email chega > confirmar > comprar 4,99 EUR > voltar ao site certo > gerar 1 video. So depois anuncios.
Opcional: `src/main/resources/watermark/<nome>.png` (520x120, nome em minusculas so com a-z e 0-9) para a marca de agua levar o nome novo.
