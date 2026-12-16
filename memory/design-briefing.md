# MotionMe — Briefing de design (Portugal, pt-PT, EUR) — 2026-12-15

Base: `memory/pesquisa/00..07`, `memory/frontend-context.md`, ADR-016 a ADR-020.
Legenda: [PESQUISA] = tem fonte nos relatórios. [HIPÓTESE] = proposta a testar, sem dado. [DECISÃO] = escolha de design aqui tomada.

## 1. Objetivo e métricas

Quem chega por um vídeo no TikTok/Instagram escolhe uma trend, envia uma foto e tem o vídeo na mão em poucos minutos, sem sentir que está a ser enganado no preço.

Tipo de página: baixo ticket de impulso (pacotes de EUR 4,99 a 54,99) + app. Regra do `/hm-designer`: eliminar fricção, não convencer. Mobile-first, dark-first.

| Métrica | Definição | Meta (HIPÓTESE, sem benchmark) |
|---|---|---|
| Ativação | % de visitantes que chegam a carregar uma foto | medir; sem meta antes do teste |
| Tempo até 1.º vídeo | clique na trend → vídeo pronto | só dá para medir com fornecedor real |
| Conversão no ponto de falta de saldo | % que compra quando o botão pede moedas | medir |
| Abandono na espera | % que sai antes de o vídeo ficar pronto | medir; email de aviso reduz |
| Recompra D7 | % que gera 2.º vídeo em 7 dias | medir |

## 2. Utilizador e contexto (Portugal)

- TikTok 4,47 M adultos, Instagram 6,10 M (DataReportal nov. 2026), Marktest: Instagram é a rede mais usada [PESQUISA, relatório 07]. Chegada = telemóvel, via vídeo curto. Desktop é secundário.
- 77% já usaram IA generativa; 95% exigem rotulagem; só 41% sabem identificá-la [PESQUISA 07]. Consequência: o rótulo "Gerado por IA" é confiança, não só obrigação.
- MB WAY é o método online mais usado (4 M+ compradores); Multibanco 3,8 M [PESQUISA 07]. Disposição para pagar abaixo da média UE (streaming 22% vs 33%) [PESQUISA 07]: pacote de entrada barato e custo sempre visível.
- Concorrência: nenhum concorrente lista MB WAY/Multibanco; só a Photoroom mostra IVA incluído; não há concorrente português direto [PESQUISA 05]. Lacuna a ocupar: pagar como em Portugal, preço final claro, pt-PT.
- Não há trend de foto→vídeo viral verificada em Portugal [PESQUISA 07]. As categorias "Portugal" e "Família" são [HIPÓTESE].

## 3. Princípios (cada um com origem)

1. **A landing é a ferramenta.** Grelha de trends logo abaixo de um título de 2 linhas. Sem hero longo. [PESQUISA 02: Viggle, Magic Hour]
2. **Abrir o ecrã Gerar sem conta.** Conta só ao clicar "Gerar". O sacou.ai bloqueia no 1.º clique de template; Viggle e Magic Hour não. [PESQUISA 02]
3. **Custo dentro do botão e saldo ao lado.** "Gerar vídeo · 30 moedas". Hailuo e Dreamina fazem; sacou.ai mostra 140 num sítio e 75 noutro — nunca duas verdades. [PESQUISA 02]
4. **Comprar sem sair do contexto.** Falta saldo → o botão diz "Faltam 20 moedas · comprar", abre uma folha com 3 pacotes; depois do pagamento volta à mesma tela com foto e trend intactas. [PESQUISA 02 rec. 5]
5. **Pagar como em Portugal.** MB WAY primeiro, depois cartão, depois Multibanco. Preço final com IVA incluído, em EUR, sem riscado falso. [DECISÃO + PESQUISA 05/07]
6. **Falha = estorno automático e visível.** "Não deu certo. Devolvemos 30 moedas." + "Tentar de novo" já preenchido. [PESQUISA 02 rec. 7]
7. **Espera honesta.** Etapas reais (A enviar → Na fila → A gerar → A finalizar), sem percentagem falsa, sem estimativa numérica enquanto não houver fornecedor medido; pode sair e é avisado por email. [PESQUISA 02 rec. 8]
8. **Biblioteca fixa na navegação.** "Meus vídeos", filtros Todos / Prontos / A gerar / Falhou; prazo de validade visível em cada vídeo. [PESQUISA 02 rec. 9/10]
9. **Zero ruído.** Nada de relógio de urgência, pop-ups sobrepostos, 5 ofertas ao mesmo tempo. 3 pacotes, 1 destacado. Cookies com "Recusar" ao lado de "Aceitar". [PESQUISA 02 rec. 12]
10. **Rótulo de IA em todo o vídeo.** Selo visível "Gerado por IA" no cartão, no leitor e (a implementar no backend) dentro do próprio ficheiro. [AI Act art. 50, PESQUISA 06]

## 4. Arquitetura de informação

```
/                  Landing = grelha de trends (público)
/t/{slug}          Gerar (público; trend carregada)
/videos            Meus vídeos (conta)
/precos            3 pacotes + FAQ de preço (rota própria e estável)
/conta             Saldo, extrato, consentimento, apagar dados
/legal/*           Termos, Privacidade, Livro de Reclamações (link visível)
```

Fluxo principal (cliques contados a partir da landing):
1. Toca numa trend (1) → ecrã Gerar com a trend já escolhida.
2. Toca "Adicionar foto" (2) → escolhe do telemóvel.
3. Toca "Gerar vídeo · 30 moedas" (3):
   - sem conta → folha "Criar conta" (email + palavra-passe, verificação por email — contrato já existe);
   - sem consentimento v2 → folha de consentimento (1 caixa + 1 botão);
   - sem saldo → folha de compra → pagamento → volta e gera.
4. Vai para "Meus vídeos" com o cartão "A gerar…".

Meta de design: 3 toques até ao botão de gerar para quem já tem conta e saldo.

## 5. Sistema visual [DECISÃO]

Direção: noite de estreia. Fundo quase preto com tom violeta, vídeos a brilhar, um único botão quente (âmbar, "sol de Portugal") que é sempre o CTA. Violeta é a marca; âmbar é só ação principal. Vermelho nunca é CTA.

**Cores** (contraste verificado: texto primário sobre fundo ≈ 17:1; secundário ≈ 7:1; terciário só para legendas ≥ 5:1)
```
Neutral  950 #0C0B10 fundo | 900 #15141C superfície | 800 #1D1B27 elevada | 700 #2A2838 linha
         600 #4A4760 | 500 #6E6A87 (só decorativo) | 300 #A9A5BF | 200 #CFCCDD | 100 #E9E7F1 | 50 #F6F5FA
Texto    primário #F4F3F8 | secundário #A9A5BF | terciário #8B87A3 | desativado #6E6A87 | sobre-CTA #1A1200
Marca    violeta 50 #F1EDFF 100 #E0D8FF 200 #C4B5FF 300 #A28DFF 500 #7C5CFF 600 #6642F0 700 #5231CC 900 #2C1A7A
CTA      âmbar 50 #FFF7E6 100 #FFE9B8 200 #FFD98A 300 #FFC95C 500 #FFB020 600 #E69500 700 #B87300 900 #5C3A00
Semânt.  sucesso #3DDC97 (fundo #0F3D2B) | aviso âmbar (fundo #3A2A05) | erro #FF6B6B (fundo #3D1519) | info #5BC0FF
```

**Tipografia:** Plus Jakarta Sans (UI e títulos) + Instrument Serif itálico só para a palavra de destaque do título. Fallback `system-ui`. `font-display: swap`.
```
Display  clamp(36px,6vw,64px) 800  -0.03em  1.05
H1       clamp(28px,3.5vw,44px) 700 -0.02em 1.1
H2       clamp(22px,2.5vw,32px) 700 -0.015em 1.2
H3       18-20px 600 -0.01em
Body     16px 400 1.6 | Small 14px | Eyebrow 12px 700 uppercase +0.1em
```

**Espaço:** grelha 8 pt (4/8/12/16/24/32/48/64). Raios 12 (campos), 16 (cartões), 24 (folhas), pílula 999 (chips/saldo). Alvo de toque ≥ 44 px; inputs 16 px (evita zoom iOS).

**Movimento:** 150 ms micro; 250 ms folhas com mola `cubic-bezier(0.34,1.56,0.64,1)`; saída ease-out; skeleton shimmer em vez de spinner; `prefers-reduced-motion` desliga mola e brilho.

## 6. Especificação por ecrã

### 6.1 Landing
- Cabeçalho: logo, "Trends", "Meus vídeos", pílula de saldo (só com conta), "Entrar". Mobile: barra inferior com 2 itens + safe-area.
- Título (2 linhas, pt-PT): "Escolha a trend. Mande uma foto. **Já está a dançar.**" Subtítulo 1 linha: "Pague em euros, com MB WAY. Se falhar, devolvemos as moedas."
- Chips de categoria (Todas, Dança, Cenas, Portugal, Família) com scroll horizontal.
- Grelha de cartões 9:16: 2 colunas (≤ 600 px), 3 (≤ 960), 4 depois. Cartão = vídeo em loop silencioso (só o visível), selo (NOVO / TOP / EM ALTA), duração, nome, botão "Usar esta trend" (≥ 44 px). Contagem de usos só quando for real e acima de um mínimo — nunca inventada.
- Abaixo da grelha: "Como funciona" (3 passos), 3 pacotes, FAQ de 5 perguntas, rodapé legal.
- Skeleton: 8 cartões shimmer enquanto `GET /templates` carrega. Vazio: "Estamos a preparar novas trends" + botão para enviar vídeo próprio.

### 6.2 Gerar
- Mobile: vídeo da trend em cima (9:16, altura máx 45 vh), passos por baixo, barra CTA fixa no fundo (zona do polegar). Desktop: duas colunas.
- Passo 1 Trend (já escolhida; "Trocar"). Passo 2 Foto: caixa tracejada ≥ 160 px, dica "Rosto de frente, boa luz, só uma pessoa", formatos JPEG/PNG até 10 MB, aviso "Removemos a localização da foto". Passo 3 Opções recolhidas: "Mudar o cenário (+10 moedas)", "Adicionar roteiro (total 50 moedas)".
- Botão (4 estados): sem foto → desativado "Adicione a sua foto"; pronto → "Gerar vídeo · 30 moedas"; sem saldo → "Faltam 20 moedas · comprar"; a enviar → "A enviar…". Ao lado: "O seu saldo: 10 moedas". Linha de garantia: "Se falhar, não paga."
- Erros: formato inválido (400), foto sem rosto/recusada pelo filtro do fornecedor ("Esta foto não pode ser usada. Não gastou moedas."), consentimento em falta.

### 6.3 Folha de compra (bottom sheet no telemóvel, modal no desktop)
- Cabeçalho "Faltam 20 moedas". 3 cartões de pacote, o do meio "Mais escolhido": "500 moedas · 21,99 € · ≈ 16 vídeos · 1,32 € por vídeo · IVA incluído". Preços do backend (ADR-018): 100/4,99 €; 500/21,99 €; 1300/54,99 €.
- Métodos (separadores): **MB WAY** (telemóvel +351, 9 dígitos, "aprove na app MB WAY, até 4 minutos"), **Cartão** (abre Stripe seguro), **Multibanco** (mostra entidade/referência; "tem até 7 dias; as moedas chegam quando o pagamento for confirmado").
- Caixa obrigatória antes de pagar: "Quero as moedas já e perco o direito de livre resolução de 14 dias." (sem ela o botão fica desativado — a API devolve 400.)
- Sucesso: "+500 moedas. Enviámos a confirmação por email." + botão "Gerar vídeo".
- Multibanco pendente: estado "A aguardar pagamento" na pílula de saldo; moedas só aparecem após confirmação por webhook.

### 6.4 Consentimento v2
- Folha curta com os 7 pontos do texto (pt-PT), 1 caixa "Li e aceito", botão. Texto integral recolhível. Aparece uma vez (e de novo se a versão mudar). Rascunho jurídico: não publicar sem revisão.

### 6.5 Meus vídeos
- Grelha de cartões 9:16 com selo "IA". Estados:
  - **A gerar:** miniatura da foto desfocada, 4 etapas, "Pode sair desta página — avisamos por email". Sem % falsa.
  - **Pronto:** play abre leitor; "Baixar", "Partilhar", "Refazer". Linha "Disponível até {data}". ≤ 7 dias: faixa âmbar "Expira em N dias · Baixar agora".
  - **Expirado:** cartão apagado, "Vídeo expirado" + "Refazer · 30 moedas".
  - **Falhou:** "Não deu certo. Devolvemos 30 moedas." + "Tentar de novo".
- Filtros: Todos / Prontos / A gerar / Falhou. Vazio: "Ainda não tem vídeos" + "Escolher uma trend". 
- Dependência: os 90 dias só podem ser prometidos quando o resultado for copiado para o nosso storage (SEC-L2-06, ADR-017). Até lá o texto na loja não afirma 90 dias.

## 7. Copy (pt-PT, tom direto e próximo, sem "clique aqui")
- CTA: "Usar esta trend", "Gerar vídeo · 30 moedas", "Pagar 21,99 €", "Tentar de novo", "Baixar".
- Preço: "21,99 € · IVA incluído". Nunca "R$", nunca "você" brasileiro: usar "o seu/a sua".
- Segurança: "A sua foto só serve para gerar este vídeo." / "Se falhar, devolvemos as moedas."
- Erros com saída: "Não conseguimos ler esta foto. Use JPEG ou PNG até 10 MB."

## 8. Regras legais no ecrã (de `06`; texto a rever por advogado)
- Caixa de renúncia aos 14 dias antes de pagar; email de confirmação (já implementado, ADR-019).
- Selo "Gerado por IA" visível; marca dentro do ficheiro (C2PA) = backend, pendente.
- Preços sempre "IVA incluído". Link do Livro de Reclamações Eletrónico no rodapé.
- Cookies: "Recusar" com o mesmo peso de "Aceitar". Sem gate de idade (ADR-020): só a declaração 18+ no consentimento.
- Moderação: foto recusada → mensagem + estorno automático (backend a ligar com o fornecedor).

## 9. Matriz de estados
| Ecrã | Loading | Vazio | Erro | Sucesso |
|---|---|---|---|---|
| Landing | skeleton 8 cartões | "Novas trends em breve" | "Não conseguimos carregar as trends" + tentar de novo | grelha |
| Gerar | skeleton do vídeo | — | formato/tamanho/recusa/rede | botão ativo |
| Compra | botão "A processar…" | — | cartão recusado, MB WAY expirou, Stripe indisponível (502) | moedas + confirmação |
| Biblioteca | skeleton | convite a escolher trend | falhou + estorno | pronto |

## 10. Acessibilidade e desempenho
- Contraste AA em todo o texto; foco visível (anel violeta 2 px); folhas com `role="dialog"`, foco preso e Esc para fechar; vídeos com legenda de texto alternativo ("Trend: nome"); `prefers-reduced-motion`.
- Landing: só um vídeo a reproduzir por vez no telemóvel; imagens de capa WebP; sem layout shift (cartões com `aspect-ratio`). Meta LCP/CLS: medir no real.

## 11. Anti-padrões a evitar (visto nos concorrentes)
Relógio de urgência no hero (Higgsfield), 3 pop-ups sobrepostos (Dreamina), preço só após login (Dreamina, Hedra), 5 ofertas ao mesmo tempo e duas verdades de custo (sacou.ai), créditos presos a subscrição (Viggle), "preço só para referência".

## 12. Como testar (HIPÓTESES, não benchmarks)
1. 5 a 10 pessoas em Portugal, no telemóvel, tarefa: "faça um vídeo seu a dançar". Medir: toques até ao botão, onde hesitam, o que acham que custa.
2. Preço: perguntar o que esperavam pagar antes de ver os pacotes; comparar com 1,32–1,50 € por vídeo.
3. Categorias: que trends escolhem primeiro (Dança vs Portugal vs Família).
4. Pagamento: preferem MB WAY ou cartão; percebem a caixa dos 14 dias?
5. Critério para avançar para o front real: ≥ 8 em 10 chegam ao botão sem ajuda e ninguém acha o preço "escondido".

## 13. O que o protótipo NÃO prova
Não usa vídeo real, fornecedor, tempos reais de geração, nem pagamento real. Contagens de uso, nomes de trends e tempos são exemplos. Serve para validar fluxo, hierarquia e copy — não para prever conversão.

## 14. Protótipo (2026-12-15)
`prototype/index.html` (abrir no browser, sem servidor). Cobre: landing com grelha e skeleton, Gerar (2 passos: foto, opções; trend vem do título), conta, consentimento v2, folha de compra (MB WAY / cartão / Multibanco, caixa dos 14 dias, validação do telemóvel), geração simulada com etapas, estorno em falha, biblioteca (a gerar, pronto, a expirar ≤ 7 dias, expirado, falhou), leitor, cookies com "Recusar", "Modo demo" (botão roxo) para dar moedas, carregar vídeos de exemplo e simular falha.
Verificado no browser em 375 px (via emulação) e 1280 px: sem overflow horizontal; fluxo completo e estorno testados por script. NÃO verificado: Safari/iOS, leitor de ecrã, fonte Plus Jakarta (sem rede no preview, usou fallback), toque real.
Mudança face ao briefing: o passo "Trend escolhida" foi removido do ecrã Gerar (repetia o título) para a foto ficar visível sem scroll.
