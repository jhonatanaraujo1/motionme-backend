# Pacote do catálogo — 6 templates do piloto (18/12/2026)

> **Segundo lote — os 7 vídeos do fundador (V27, ADR-043): NO AR desde 18/12/2026.** Preparados com `preparar_media_fundador.py` (corta a 9,92 s; previews dos 2 horizontais em 960 px, no formato original e sem barras, com cartão deitado no site desde a V29) em `arsenal/pacote-catalogo-fundador-2026-12/`. Previews no site (commit `c2e83c8` do front), 7 referências no bucket (sha256 verificado) e V27 em produção (a API devolve 13 templates). Ver ADR-043 para os riscos aceites. Sem geração real de teste ainda.
> Para acrescentar mais vídeos no futuro: copiar este padrão (script → previews no front → bucket → migration).

**Estado (18/12/2026): previews online no site (passo 2 feito); referências, base de dados e ativação por fazer.** O catálogo de produção continua vazio (`GET /api/v1/templates` = `[]`), o bucket e a base de produção não foram tocados. Cada passo abaixo é do fundador (VALIDAÇÃO HUMANA).

Os ficheiros pesados estão em `arsenal/pacote-catalogo-2026-12/` (ignorado pelo git, por causa dos `.mp4`):

| Pasta | O que é | Para onde vai |
|---|---|---|
| `referencias/<slug>.mp4` | 1080x1920, H.264, **com som**, 6–8 s | storage **privado** (nunca exposto) |
| `previews/<slug>.mp4` | 720x1280, **sem áudio**, 0,7–1,7 MB | URL https **público** |
| `manifesto.json` | slug, chave de storage, tamanho, sha256, resolução, duração | usado pelo script de upload |

## Os 6 templates

| Ordem | Slug | Título | Categoria | Duração | "No vídeo do trend" (troca) |
|---|---|---|---|---|---|
| 1 | `danca-da-consoada` | Dança da Consoada | danca | 6 s | não |
| 2 | `onda-de-ombros` | Onda de ombros | danca | 8 s | não |
| 3 | `vira-e-olha` | Vira e olha | trend | 8 s | sim |
| 4 | `neon-sem-cortes` | Néon sem cortes | cinema | 8 s | sim |
| 5 | `reencontro` | Reencontro | cenas | 8 s | sim |
| 6 | `postal-da-falesia` | Postal da Falésia | cenas | 8 s | sim |

Todos com o selo `NOVO` (o único verdadeiro: não há dados de que alguma esteja "em alta"). A Consoada vai primeiro por causa do Natal.

## Passos (por esta ordem)

**0. Ouvir** os 6 ficheiros de `referencias/` até ao fim. Sem voz, sem letra, sem melodia reconhecível. Confirmar os termos comerciais da música gerada no Higgsfield. Quem não passar, sai da lista nos passos 2 e 3.

**1. Subir as referências para o storage privado.** Duas formas:
- *Painel do Railway (sem código):* abrir o bucket e carregar cada `referencias/<slug>.mp4` com a chave exata `template/<slug>/reference.mp4`.
- *Script (com verificação de tamanho, ETag e sha256):*
  ```powershell
  python -I scripts\catalogo-2026-12\upload_referencias.py arsenal\pacote-catalogo-2026-12            # simulação, não envia nada
  # depois de exportar STORAGE_ENDPOINT, STORAGE_REGION, STORAGE_BUCKET, STORAGE_ACCESS_KEY, STORAGE_SECRET_KEY, STORAGE_PATH_STYLE do bucket DE PRODUÇÃO:
  python -I scripts\catalogo-2026-12\upload_referencias.py arsenal\pacote-catalogo-2026-12 --enviar
  ```
  Nunca sobrescreve; se a chave já existir com outro tamanho, pára.

**2. Previews no site — FEITO a 18/12/2026** (commit `6f166c6` no repositório do front). Os 6 `previews/*.mp4` estão em `web/public/previews/` e servidos em `https://motionme-ai.vercel.app/previews/<slug>.mp4`. Verificado em produção: HTTP 200, `video/mp4`, e o sha256 de cada ficheiro descarregado é igual ao do manifesto. Estar online não ativa nada: sem a linha na tabela `templates` ninguém os vê. Se o domínio mudar, os URLs mudam (ver o comentário no passo 1 do SQL). Nota: a Vercel Hobby não é para uso comercial. Cache atual: `max-age=0, must-revalidate`; se um dia quiserem cache longa, mudem o nome do ficheiro ao substituir um preview.

**3. `1-inserir-templates.sql`** (role DONA do schema). Insere os 6 **inativos**: ninguém os vê nem os pode usar. Idempotente.

**4. Teste interno antes de publicar.** Com os templates inativos não dá para gerar. Faz-se ativando **um só** slug (ex.: `UPDATE templates SET active = true WHERE slug = 'onda-de-ombros';`) e usando uma conta de teste: **uma compra real de valor mínimo (4,99 €)** e uma geração até ao fim (custo do fornecedor ≈ 0,4 a 1,1 €). Enquanto estiver ativo, qualquer visitante o vê; sem tráfego ainda, o risco é baixo, e retira-se com `UPDATE templates SET active = false WHERE slug = 'onda-de-ombros';`. É dinheiro: só com a vossa decisão.

**5. `2-ligar-som.sql`** (opcional, por template, só depois do passo 0): faz o vídeo final sair com a música do template (ADR-040). Sem isto, sai mudo.

**6. `3-ativar-templates.sql`**: publica. Só depois de: parecer jurídico (RGPD, AI Act art. 50, rótulo de IA), NIF/morada reais nos Termos, e a linha `[RASCUNHO…]` retirada do consentimento v2.

## O que já foi verificado

- `preparar_media.py`: contagem de **fotogramas** igual à do original em todos os 12 ficheiros (apanhou um bug meu que perdia 2 fotogramas por recodificação; corrigido), 1080x1920 e 720x1280, sem áudio nos previews, ≤ 10 s. Áudio recodificado com correlação do envelope 1,000 e desvio 0 ms em relação ao original.
- `upload_referencias.py`: 10 testes offline (inclui o vetor oficial de assinatura da AWS) e um envio real contra o S3 local de desenvolvimento: enviou, verificou, no 2.º envio saltou, e o ficheiro de teste foi apagado. **Não foi testado contra o bucket do Railway.**
- `CatalogPackageTest` (6 testes, na suite do backend): corre os 3 SQL reais contra o schema migrado. Prova que nascem inativos, que o passo 1 é idempotente, que respeitam as regras do produto, que o som só liga no passo 2 e que a role da app não os consegue publicar. Verificado também que falha se um template nascer ativo.

## O que NÃO foi verificado

O som dos 6 ficheiros (ninguém ouviu), os termos da música, o bucket de produção, o deploy dos previews na Vercel, e qualquer compra ou geração real com estes templates em produção. Os 6 usam pessoas fictícias; a base de direitos registada é "geração própria Higgsfield", com o job de cada um.

## Notas de qualidade dos clips (do QA do piloto)

P1: desfocagem nos braços rápidos; palmas abertas no 1.º fotograma. P3: cabelo ligeiramente mais curto que no still. P4: desfoque forte no último segundo (intencional). P5: o cenário parece falésias brancas tipo Normandia, **não chamar Algarve**; camisa aberta até ao esterno. P6: braços cortados pelo topo em alguns fotogramas.
