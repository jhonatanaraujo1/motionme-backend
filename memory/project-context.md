# MotionMe — contexto do projeto

## Produto
Usuario envia sua FOTO + um VIDEO DE REFERENCIA (ex.: danca) e o app gera um video com a pessoa
da foto executando o movimento (motion transfer / character swap). Opcoes: trocar o CENARIO
(prompt) e, quando necessario, ROTEIRO (campo separado) para video com fala.

## Modelo de negocio
Moedas (creditos). Usuario compra pacotes via Stripe Checkout (Pix/cartao, BRL); moedas sao
liberadas SO apos webhook assinado confirmar pagamento. Cada geracao debita moedas:
- MOTION_TRANSFER (video a partir de video): 30 moedas
- MOTION_TRANSFER_SCRIPT (com roteiro): 50 moedas
- SCENERY_ADDON (trocar cenario): +10 moedas
Pacotes: STARTER 100/R$29,90 · PRO 500/R$129 · MAX 1200/R$269.
Metricas: margem por geracao (receita em moedas vs custo do provedor), CAC, LTV, ARPPU, taxa de estorno.

## Stack
Kotlin 2.3 + Spring Boot 4.1 (JDBC puro) · Postgres 16 + Flyway · Stripe Checkout · storage S3-compativel
(SeaweedFS local) · JWT (HS256) · Docker multi-stage · Railway (API) + Vercel (front, ainda nao criado).

## Estado
Backend fundado e testado. Front (dashboard) NAO existe ainda. Adapter de provedor de video real NAO existe
(so `simulated`). Precos de custo do provedor sao PLACEHOLDER.

## Principios
- Saldo so muda via LedgerService (atomico, idempotente, append-only).
- Debito antes da geracao; falha => estorno automatico idempotente.
- Webhook nunca decide quantas moedas creditar: usa a linha `payments` congelada no checkout.
- Zero acao financeira automatica sem humano: reembolso/chargeback/ajuste de saldo = manual.
- Upload validado por magic bytes; geracao exige consentimento de uso de imagem (versionado).
