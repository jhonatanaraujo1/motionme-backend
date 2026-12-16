# /hm-security L2 — MotionMe (2026-12-14)
Veredicto: BLOQUEADO para producao com usuarios reais por 2 findings ALTOS nao-tecnicos (LGPD e conteudo). Tecnicamente: 0 CRITICO, 0 ALTO explorado.

## PoCs executadas ao vivo (stack em container)
- BOLA (API1): usuario B usando assets de A em /generations => 404; GET job de A como B => 404; lista de B vazia.
- Double-spend: 12 geracoes simultaneas com saldo para 1 => 1x 202, 8x 402, 3x 429; saldo 10, 1 job, 1 debito no ledger.
- JWT: alg=none => 401; token adulterado => 401.
- Superficie: /actuator/{env,beans,heapdump,mappings}, swagger, api-docs, h2-console, TRACE => 401 (deny by default); so /health publico sem detalhes.
- CORS com Origin evil => sem Allow-Origin. Headers: nosniff, X-Frame DENY, CSP default-src none, Referrer no-referrer, no-store (HSTS so sai em HTTPS).
- Host header poisoning (Host/X-Forwarded-Host evil) => link de verificacao usa APP_PUBLIC_URL.
- Storage S3: GET e listagem sem credencial => 403.
- Entradas: script 200KB => 400 (max 2000); type invalido => 400; campo extra (mass assignment) => 400; limit negativo/gigante/texto => 200(clamp)/400/400; checkout pacote inexistente => 404, coins/amount forjados => 400; JSON 5000 niveis => 400; foto 11MB => 413.
- Webhook Stripe sem assinatura / assinatura falsa => 400. (Cenarios assinados cobertos na suite: mismatch, replay, idempotencia.)
- Dependencias: OSV 132 artefatos, 0 advisories. Segredos: 0 no codigo; .env nao esta na imagem; logs sem PII/segredo (so tag hash).

## Findings
- SEC-L2-01 MEDIO (A02/1.4) DB sem SSL garantido em prod. CORRIGIDO: `DbSslGuard` derruba o boot em prod sem `sslmode=require|verify-*` no DB_URL.
- SEC-L2-02 BAIXO (API10) result_url vindo do provedor era gravada sem validar (javascript:/data:/http:). CORRIGIDO: so https, sem espaco/controle, <=1000; senao FAILED + estorno. Teste novo.
- SEC-L2-03 ALTO (LGPD art.18, dominio 5) Nao ha exclusao de conta nem exportacao de dados, nem retencao/expurgo das fotos e videos de pessoas reais (dado pessoal, potencialmente biometrico). ABERTO. Precisa: DELETE /me (apaga assets no storage + anonimiza), politica de retencao (ex.: expurgo em N dias), base legal e DPO/contato no texto de consentimento. Bloqueia lancamento.
- SEC-L2-04 ALTO (negocio/legal) Servico de troca de rosto sem moderacao: so checkbox de consentimento. Risco de deepfake/nao consentido/menores. ABERTO. Precisa: moderacao de entrada (nudez/menores/figuras publicas) e de saida, canal de denuncia, marca d'agua/metadado de IA, termos revisados por advogado, rate limit de abuso por conta. Bloqueia lancamento.
- SEC-L2-05 MEDIO (A07/ASVS) Sem MFA; sem fluxo admin de ajuste de saldo com dupla aprovacao (SEC-E). ABERTO.
- SEC-L2-06 MEDIO (operacao) URL do resultado do provedor expira: copiar o video para o storage proprio ao concluir. ABERTO (depende do provedor real).
- SEC-L2-07 BAIXO access token vale ate 15 min apos logout (aceito, ADR-014). SEC-L2-08 BAIXO janela fixa do rate limit permite 2x na virada (aceito, ADR-015).

## Nao verificado
- Trivy rodou na imagem (so a cauda da saida foi lida; o topo da tabela foi cortado por `tail -40`). Vistos: openssl/libcrypto3/libssl3 (DoS em QUIC), sqlite-libs (FTS5), ssl_client (busybox) — todos com correcao no Alpine. CORRIGIDO no Dockerfile com `apk upgrade --no-cache`; versoes instaladas agora = versoes corrigidas. RESCAN completo (Trivy, HIGH/CRITICAL com correcao disponivel, saida inteira): alpine 3.24.4 = 0 vulnerabilidades, app.jar = 0. Cobre o ffmpeg do Alpine. Nao inclui CVEs sem correcao publicada (--ignore-unfixed).
- Fluxo Stripe com chaves reais de teste; timing estatistico de enumeracao; IP real atras do proxy do Railway (forward-headers).
- Dominio 12 (LLM) nao se aplica: nao ha LLM. Dominio 13: isolamento por usuario testado (BOLA), nao ha tenants.
