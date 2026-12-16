# Backend — modulos e contratos

Pacote base: `com.motionme`. Estrutura: controller / service / provider / storage / security / config / domain / dto / exception.

## Endpoints (/api/v1)
| Metodo | Rota | Auth | Funcao |
|---|---|---|---|
| POST | /auth/register, /auth/resend-verification, /auth/verify-email, /auth/login, /auth/refresh, /auth/logout | publico (10/min/IP; lockout 5 falhas/15min por conta) | register=202 sem JWT; login exige e-mail verificado |
| GET | /wallet, /wallet/ledger | JWT | saldo e extrato |
| GET | /coin-packages | JWT | pacotes de moedas |
| POST | /payments/checkout {packageCode} | JWT | URL do Stripe Checkout |
| POST | /webhooks/stripe | assinatura Stripe | libera moedas (idempotente) |
| GET/POST | /consent | JWT | texto/versao e aceite de uso de imagem |
| POST | /assets (multipart kind=PHOTO\|REFERENCE_VIDEO) | JWT | upload validado |
| GET | /pricing | JWT | preco em moedas |
| POST/GET | /generations, /generations/{id} | JWT | cria (debita) / consulta job |
Health: GET /actuator/health (DB + storage reais).

## Tabelas
users, wallets, ledger_entries (append-only via trigger), coin_packages, payments, consents, assets,
job_prices, generation_jobs. Migrations: src/main/resources/db/migration.

## Fluxos criticos
1. Compra: checkout cria `payments` (coins/valor congelados) -> webhook -> `fulfill` -> credit idempotente `purchase:{paymentId}`.
2. Geracao: tx{debit `job:{id}:debit` + insert job PENDING} -> submit ao provedor (fora da tx) -> PROCESSING.
   Falha no submit => `failAndRefund` (`job:{id}:refund`). JobWorker: poll PROCESSING; PENDING > 5min => estorno.
3. Pricing: PricingGuard derruba o boot se coins*menor_valor_da_moeda < custo_provedor*margem(2x).

## Midia
`media/ImageSanitizer` re-codifica fotos (sem metadados); `AssetService` so grava no storage a imagem limpa. `media/VideoSanitizer` remuxa video com ffmpeg (sem metadados). Requer ffmpeg (FFMPEG_PATH/FFMPEG_REQUIRED).

## Rate limit
`security/RateLimitStore` (Postgres, compartilhado entre replicas); 503 se o banco falhar.

## Banco
Duas roles: dona (Flyway) e runtime (privilegio minimo). Matriz de grants em `db/RuntimeRoleProvisioner.kt`; guard em `db/DbPrivilegeGuard.kt`.

## Operacao
Env vars em .env.example. Logs JSON no profile prod. Testes: `./gradlew test` (Testcontainers => Docker ligado).
