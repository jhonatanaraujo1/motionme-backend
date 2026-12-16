# Auditoria local completa — dia do lancamento (16/12/2026)

Nivel L2 (dinheiro + dados pessoais + upload). Escopo: backend Kotlin, BFF/web Next, Docker, segredos, dependencias, testes.

## Veredicto
Sem findings CRITICOS. 2 findings corrigidos (SEC-11, SEC-12). Restam itens de configuracao do fundador (abaixo).

## Resultados verificados
- Testes backend (com Docker): 123 executados, 0 falhas, 12 ignorados (testes que precisam de ffmpeg no host). Inclui 3 novos (`SecurityHardeningTest`).
- Web: `tsc` limpo, `eslint` limpo, vitest 48/48, `npm audit --omit=dev`: 0 vulnerabilidades.
- Segredos: 0 padroes `sk_live`/`whsec_` reais/AKIA/BEGIN KEY no repo. `.env` ignorado por `.gitignore` e `.dockerignore`. So placeholders em `.env.example`.
- Nao ha repositorio git neste diretorio: historico de commits nao auditado.

## O que esta solido (verificado no codigo)
- Senhas bcrypt custo 12, min 12 / max 72 bytes. Login com hash descartavel (tempo igual), lockout por conta, reset por codigo de 6 digitos com 5 tentativas atomicas e 10/h por conta.
- Cadastro: resposta uniforme (anti enumeracao), sem JWT ate verificar email, anti pre-hijacking (a senha viaja com o token enviado ao dono do email), token so guardado em hash.
- Sessao: JWT 15 min + refresh opaco rotativo, reuso revoga a familia, cookie httpOnly/secure/lax com path restrito, CSRF por Origin no BFF.
- Dinheiro: ledger append-only com triggers, debito+job na mesma transacao, estorno idempotente, webhook com assinatura Stripe, corpo limitado, valor/moeda comparados com a NOSSA linha, reembolso/disputa com clawback e bloqueio de conta.
- Upload: tipo por magic bytes, fotos re-codificadas sem EXIF, videos remuxados, chave gerada no servidor, quotas por utilizador.
- Download do resultado: so https, allowlist de hosts, sem redirects, tamanho maximo, assinatura `ftyp`.
- BFF: allowlist de rotas (nao e proxy aberto), webhook Stripe NAO passa pelo BFF.
- Container: multi-stage, non-root, `read_only`, `cap_drop ALL`, DB exige `sslmode` em prod, flag de dev recusada fora de local/test.

## Corrigido hoje
- SEC-11 (MEDIO): teto de 5 emails/hora por destinatario no registo repetido.
- SEC-12 (ALTO operacional): arranque recusa `prod` sem `BFF_SHARED_SECRET` de 32+ chars.
- Teste instavel `RefreshTokenTest.concurrent refresh` estabilizado.

## Para o fundador (nao e codigo)
1. `BFF_SHARED_SECRET` identico no Railway e no Vercel (agora obrigatorio, senao o backend nao sobe).
2. `FAL_MAX_SUBMITS_PER_HOUR`: default 10 por instancia. Com trafego pago, o 11.o cliente da hora e recusado (e estornado). Decidir o valor junto com o teto de gasto na fal.
3. Nunca definir `AUTH_AUTO_VERIFY_EMAIL` no Railway (o boot recusa).
4. Chaves Stripe live + webhook, Resend com dominio verificado: so em producao, VALIDACAO HUMANA.

## Backlog (nao bloqueia)
CSP sem `unsafe-inline`, CAPTCHA no registo, MFA, moderacao/denuncia, separar credencial dona/runtime no Railway, access token vale ate 15 min apos logout/troca de senha (documentado), historico git nao existe.
