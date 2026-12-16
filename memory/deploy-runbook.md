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
