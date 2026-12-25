# Frontend — ainda nao criado

Planejado: Next.js na Vercel (SSR/rotas protegidas, deploy ja no padrao da casa) consumindo a API acima.
Telas: login/cadastro, dashboard (saldo + extrato), comprar moedas (redirect Stripe Checkout), novo video
(upload foto + video de referencia, cenario, roteiro opcional, preco em moedas ao vivo), lista de geracoes com status.
Regras: Bearer JWT em memoria (nao localStorage se possivel; avaliar cookie httpOnly via BFF), CORS so para a origem do front,
mostrar consentimento antes do primeiro upload. Acionar /hm-designer antes de construir.

## Contrato de autenticacao (atualizado)
- `POST /api/v1/auth/register {email,password}` -> 202 `{message}` (sem token). Mostrar sempre "confira seu e-mail".
- E-mail traz `${APP_PUBLIC_URL}/verify-email?token=...`: a pagina chama `POST /api/v1/auth/verify-email {token}` (204 ok, 400 invalido/expirado)
  e leva ao login. Oferecer "reenviar" -> `POST /api/v1/auth/resend-verification {email}` (sempre 202).
- `POST /auth/login` -> 200 `{token, refreshToken, expiresInSeconds}` (access 15 min). Renovar com `POST /auth/refresh {refreshToken}` (devolve novo par; o antigo morre). Fazer refresh SINGLE-FLIGHT (uma chamada por vez) e antes de expirar ou ao receber 401. 401 no refresh = ir para login. `POST /auth/logout {refreshToken}` -> 204.
- (antigo) `POST /auth/login` -> 200 `{token}` | 401 credenciais | 403 `EMAIL_NOT_VERIFIED` (mostrar reenviar) | 429 conta bloqueada 15 min.

## Upload de foto
- Aceitar so JPEG e PNG (ate 10 MB). WebP e HEIC retornam 400: converter no cliente. O servidor remove EXIF/GPS e aplica a rotacao; avisar o usuario que a localizacao nao e guardada.
- Video de referencia: MP4/MOV ate 50 MB; o servidor remove metadados (GPS, titulo) e rejeita arquivo corrompido com 400. Processamento e sincrono: mostrar spinner no upload.

## Templates (ADR-016)
- `GET /api/v1/templates?category=&limit=` (publico): `[{id, slug, title, category, badge(NOVO|TOP|EM_ALTA|null), previewUrl, durationSeconds}]`.
- `POST /api/v1/generations` body: `{type, photoAssetId, templateId | referenceVideoAssetId (exatamente um), sceneryPrompt?, script?}`.
- `JobView` ganhou `photoAssetId`, `templateId` (para "refazer com outra trend").

## Retencao da biblioteca (ADR-017)
`JobView` ganhou `expiresAt` (ISO, null ate ficar pronto) e `expired` (boolean). Prazo: 90 dias apos ficar pronto.
- Mostrar "Disponivel ate {expiresAt}" em cada card; destacar quando faltar <= 7 dias e oferecer "Baixar".
- `GET /generations` NAO devolve expirados. `GET /generations/{id}` de um expirado devolve `expired=true` e `resultUrl=null`: mostrar "Video expirado" com botao para refazer.
- Nunca prometer 90 dias no texto ate o resultado ser copiado para o nosso storage (SEC-L2-06).

## Portugal / EUR (ADR-018)
- `GET /coin-packages` devolve 6 pacotes (4 de um so video + 2 combos, ADR-057), `currency: "eur"`, `priceCents` com IVA incluido. Mostrar "EUR 4,99" (Intl.NumberFormat pt-PT) e "IVA incluido".
- `POST /payments/checkout` exige `{ packageCode, withdrawalWaiver: true }`. Mostrar checkbox obrigatorio ANTES do botao: "Aceito que as moedas sejam entregues de imediato e perco o direito de livre resolucao de 14 dias." Sem ele a API devolve 400.
- Consentimento: versao atual `v2` (pt-PT). Quem aceitou `v1` tem de aceitar de novo.
- Videos enviados sao cortados a 10 s: avisar no upload. Templates tem no maximo 10 s.
- Textos do site em pt-PT (nao pt-BR). Metodos de pagamento a mostrar: cartao, MB WAY, Multibanco (Multibanco gera referencia e paga depois: mostrar estado "a aguardar pagamento").

## Front real (web/) — 2026-12-15
Next.js 16 App Router, TS strict, sem libs além de next/react. Ver `web/README.md`. Aplicadas as 15 mudanças de `auditorias/01-design-conversao.md`. Verificado ponta a ponta contra o backend real (docker compose): registo, verificação, login BFF, consentimento, upload, geração simulada, ledger. NÃO verificado: pagamento Stripe real, Safari/iOS, leitor de ecrã.
