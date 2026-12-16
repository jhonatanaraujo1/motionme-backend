# MotionMe

Gera video com a pessoa do usuario a partir de um video de referencia (danca, etc.), com troca de cenario e roteiro opcional.
Monetizacao por moedas (Stripe). Detalhes de decisoes: [memory/decisions.md](memory/decisions.md).

## Rodar (um comando apos o setup)
```powershell
powershell -ExecutionPolicy Bypass -File scripts/setup.ps1   # gera .env com segredos aleatorios
# preencha STRIPE_SECRET_KEY e STRIPE_WEBHOOK_SECRET (modo teste) no .env
docker compose up --build
```
API: http://127.0.0.1:8080 · health: /actuator/health · S3 local (SeaweedFS): http://127.0.0.1:8333 · Postgres: 127.0.0.1:5433

E-mail de verificacao: em dev (`EMAIL_PROVIDER=log`) o link aparece no log do app (`docker compose logs app`).
Em prod use `EMAIL_PROVIDER=resend`, `RESEND_API_KEY` e `EMAIL_FROM` com dominio verificado no Resend.

Webhook local: `stripe listen --forward-to localhost:8080/api/v1/webhooks/stripe` (copie o `whsec_...` para o .env).

## Banco: duas roles
`DB_USER` e a dona do schema (so migracoes). A app usa `DB_APP_USER` (DML minimo, criada sozinha apos as migracoes). Rotacionar:
mude `DB_APP_PASSWORD` no `.env` e suba de novo. Tabela nova => adicionar em `RuntimeRoleProvisioner.GRANTS`.

## Testes
```powershell
./gradlew test    # requer Docker ligado (Testcontainers sobe Postgres 16)
```

## Front (Next.js, pasta `web/`)
```powershell
cd web; npm install; copy .env.example .env.local   # API_BASE_URL=http://localhost:8080
npm run dev    # http://localhost:3000   (typecheck, lint, test, build: npm run typecheck|lint|test|build)
```
Templates de desenvolvimento: `docker compose exec -T db sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB"' < scripts/seed-dev-templates.sql`
Deploy (Railway + Vercel + Stripe) e lista de validação humana: [memory/deploy-runbook.md](memory/deploy-runbook.md).
Auditorias: [memory/auditorias/](memory/auditorias/).
