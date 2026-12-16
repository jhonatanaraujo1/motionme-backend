# MotionMe — Regras PT/UE que o fundador tem de cumprir

Data: 2026-12-15 | Idioma: pt-PT | Âmbito: venda em PT, EUR, B2C, vídeo gerado por IA a partir da foto do rosto, fornecedor de IA possivelmente fora do EEE, biblioteca 90 dias, moedas pré-pagas, Stripe (cartão, MB WAY, Multibanco).

**Aviso:** isto é pesquisa, não aconselhamento jurídico. Os pontos marcados com [ADVOGADO] ou [CONTABILISTA] exigem validação profissional antes do lançamento.

## Como ler os níveis de certeza

- **VERIFICADO (oficial):** li a fonte oficial ou da própria entidade nesta sessão (Stripe docs, Comissão Europeia, DPC, AT, EFTA/EUR-Lex em metadados).
- **VERIFICADO (secundária):** confirmado por duas ou mais fontes secundárias coerentes (escritórios de advogados, imprensa jurídica, bancos) mas **não** li o texto no Diário da República / EUR-Lex. Há que confirmar o artigo exato.
- **NÃO VERIFICADO:** afirmação de conhecimento geral ou fonte contraditória. Não usar sem confirmação.

**Limitação técnica desta sessão:** EUR-Lex, Diário da República, consumidor.gov.pt e partes do site da CNPD devolveram conteúdo vazio, 403 ou 404 às ferramentas (páginas JavaScript). Por isso os **números de artigo** de PT (DL 24/2014, DL 84/2021) vêm de fontes secundárias e estão assinalados. Não inventei artigos nem taxas.

---

## 1. AI Act (Regulamento (UE) 2024/1689), artigo 50

### 1.1 Datas reais (a data de hoje, 2026-12-15, é posterior a todas)

| Facto | Estado | Fonte |
|---|---|---|
| Art. 50 aplica-se desde **2 de agosto de 2026** | VERIFICADO (oficial) | Comissão: [Code of Practice](https://digital-strategy.ec.europa.eu/en/policies/code-practice-ai-generated-content) e [FAQ art. 50](https://digital-strategy.ec.europa.eu/en/faqs/transparency-obligations-under-article-50-ai-act) |
| Digital Omnibus on AI = Regulamento (UE) **2026/1744**, de 8-7-2026, JO L de 24-7-2026 (entrada em vigor reportada: 27-7-2026) | VERIFICADO (oficial, só metadados) | [EFTA EEA-Lex](https://www.efta.int/eea-lex/32026R1744); ELI: https://eur-lex.europa.eu/eli/reg/2026/1744/oj (não abriu, JS) |
| Período de graça só para o **art. 50(2)** (marcação legível por máquina) e **só para sistemas já colocados no mercado antes de 2-8-2026**, até **2-12-2026** | VERIFICADO (oficial, FAQ da Comissão) + secundária ([Cuatrecasas](https://www.cuatrecasas.com/en/global/intellectual-property/art/digital-omnibus-ai-has-been-published)) | FAQ Comissão (link acima) |
| Art. 50(4) (rotular deepfakes) **sem** período de graça | VERIFICADO (oficial, FAQ) | idem |
| Coima art. 50: até 15 M EUR ou 3% do volume de negócios mundial (proporcionalidade para PME) | VERIFICADO (oficial, FAQ) | idem |
| Orientações finais da Comissão sobre o art. 50 publicadas (20-7-2026 segundo imprensa/Comissão; um registo EUR-Lex C/2026/6005 tem data diferente) | VERIFICADO (secundária) | [Stephenson Harwood](https://www.stephensonharwood.com/post/102nfqh/eu-ai-act-update-european-commission-adopts-guidelines-on-article-50-transparenc/), [GT Law](https://www.gtlaw.com/en/insights/2026/6/deepfakes-chatbots-ai-generated-text-european-commission-details-transparency-obligations-under-the-ai-act) |
| Código de Práticas sobre marcação/rotulagem de conteúdo IA: versão final publicada (plenário 10-6-2026), voluntário, "ferramenta adequada" confirmada pela Comissão/AI Board | VERIFICADO (oficial) | [Comissão](https://digital-strategy.ec.europa.eu/en/policies/code-practice-ai-generated-content) |

**Consequência para o MotionMe:** se lança agora, **não beneficia de nenhum período de graça** (o de 2-12-2026 só cobria sistemas já no mercado antes de 2-8-2026 e já expirou). Tudo no art. 50 é exigível no dia 1.

### 1.2 Fornecedor ou deployer?

- **Fornecedor** (art. 3(3)): quem desenvolve um sistema de IA **ou o manda desenvolver** e o coloca no mercado sob o seu nome. Fonte: FAQ da Comissão. VERIFICADO (oficial).
- **Deployer:** quem usa o sistema sob a sua autoridade, **excluindo uso pessoal não profissional**. VERIFICADO (oficial, FAQ).
- As obrigações são **cumulativas**; podem recair sobre fornecedor e deployer pelo mesmo sistema (orientações, via Stephenson Harwood, VERIFICADO secundária).

**Leitura provável (inferência minha, NÃO é conclusão jurídica) [ADVOGADO]:**
- O MotionMe é **fornecedor** do sistema de IA que o consumidor vê (o produto "foto + template -> vídeo"), mesmo que o modelo seja de terceiros, porque o oferece sob a sua marca. Logo recai-lhe o **art. 50(2)**: marcar a saída em formato legível por máquina e detetável como gerada/manipulada. Se o fornecedor de IA a montante já marca, o MotionMe tem de demonstrar que a marca sobrevive ao seu pipeline (transcodificação, cortes) (orientações, via Stephenson Harwood).
- O **utilizador final** que gera um vídeo para uso pessoal está fora do conceito de deployer. Mas o MotionMe, se publicar vídeos (marketing, galeria, redes sociais da marca), é **deployer** desse conteúdo e tem o dever do **art. 50(4)** (rótulo visível).
- Não encontrei o texto que diga expressamente quem rotula o vídeo entregue ao consumidor numa app B2C. A medida segura é MotionMe rotular **sempre** (ver abaixo).

### 1.3 O vídeo é "deepfake"?

Art. 3(60): conteúdo de imagem/áudio/vídeo gerado ou manipulado por IA que se assemelha a pessoas existentes e pareceria autêntico (FAQ Comissão, VERIFICADO oficial). Um vídeo com o rosto real do utilizador a dançar um template **cumpre a descrição** com elevada probabilidade. Obras manifestamente artísticas/criativas/ficcionais têm regime mais leve, mas a Comissão interpreta isso de forma estrita (Stephenson Harwood, secundária).

### 1.4 O que implica em código e texto

1. **Marca legível por máquina** em cada ficheiro (metadados C2PA/Content Credentials e/ou marca de água invisível). Verificar que **sobrevive** ao processamento e à descarga. A Comissão diz que a IA de consumo **não** beneficia das exceções do 50(2) (secundária).
2. **Rótulo visível** "Gerado por IA" no vídeo ou no player, e na biblioteca. Divulgar "no máximo na primeira exposição", de forma clara e percetível sem ferramentas (art. 50(5), VERIFICADO via [artificialintelligenceact.eu](https://artificialintelligenceact.eu/article/50/), espelho não oficial; texto oficial em EUR-Lex não abriu).
3. **Termos de utilização**: proibir fotos de terceiros sem consentimento, menores, figuras públicas, uso enganoso; obrigar o utilizador a manter o rótulo se partilhar. Garantia/declaração de consentimento no upload.
4. Decidir se o utilizador pode **remover** o rótulo: recomendado que não (risco de coima recai também no fornecedor).
5. Registar a decisão fornecedor/deployer num documento interno (prova de diligência).

**Certeza:** datas e coimas VERIFICADO (oficial); classificação fornecedor/deployer do MotionMe e quem rotula = **NÃO VERIFICADO / exige advogado**.

### 1.5 Itens do AI Act não verificados
- Literacia em IA (art. 4) e eventuais alterações do Omnibus: NÃO VERIFICADO.
- Autoridade nacional de fiscalização do art. 50 em PT (qual): NÃO VERIFICADO.

---

## 2. RGPD e proteção de dados

### 2.1 Foto do rosto é dado biométrico (art. 9)?

- **Regra:** fotografias **não** são sistematicamente categoria especial. Só são biométricas quando tratadas por meios técnicos específicos que permitam identificar ou autenticar univocamente uma pessoa (Considerando 51). VERIFICADO (texto do considerando, via [gdpr-info.eu](https://gdpr-info.eu/recitals/no-51/), espelho não oficial; EDPB Guidelines 3/2019 não abriram).
- **Risco:** se o fornecedor de IA (ou o MotionMe) extrai **embeddings/templates faciais** para identidade, o tratamento pode cair no art. 9. Isto depende da arquitetura do fornecedor, que não conheço. NÃO VERIFICADO.
- **Recomendação defensiva:** tratar como **potencialmente art. 9** e recolher **consentimento explícito** (art. 9(2)(a)) com checkbox próprio, separado dos termos. Custa pouco e elimina o argumento. [ADVOGADO]

### 2.2 Bases legais (proposta) 
| Tratamento | Base |
|---|---|
| Gerar o vídeo pedido | Execução de contrato, art. 6(1)(b) |
| Enviar a foto a fornecedor de IA fora do EEE | Consentimento explícito (e garantia de transferência, 2.3) |
| Biblioteca 90 dias | Contrato (serviço pedido), com justificação documentada |
| Faturação, IVA | Obrigação legal, art. 6(1)(c) |
| Marketing | Consentimento separado (Lei 41/2004, NÃO VERIFICADO) |

Consentimento: específico, informado, retirável tão facilmente como dado (art. 7(3)). Retirar consentimento = apagar fotos/vídeos e parar o tratamento. Texto do RGPD: NÃO li o EUR-Lex nesta sessão; artigos citados são do texto conhecido, confirmar.

### 2.3 Transferências para países terceiros

- **EUA:** o Data Privacy Framework (Decisão de Execução 2023/1795) continua em vigor. O Tribunal Geral rejeitou a ação (T-553/23, 3-9-2025); recurso **C-703/25 P** pendente, sem efeito suspensivo; Microsoft admitida como interveniente em 4-6-2026. VERIFICADO (secundária; confirmar no registo do Tribunal). Fontes: [EDPL](https://edpl.lexxion.eu/article/EDPL/2026/1/15), [DataGuidance](https://www.dataguidance.com/news/eu-cjeu-admits-microsoft-intervener-appeal-concerning). Só vale se o fornecedor estiver **certificado no DPF** (verificar em dataprivacyframework.gov, NÃO verificado). Ter **SCC como plano B** (Decisão 2021/914, NÃO li).
- **China:** **sem decisão de adequação** (conhecimento geral, NÃO VERIFICADO nesta sessão). Exige SCC + avaliação de impacto da transferência (TIA). **Precedente:** a DPC irlandesa multou o TikTok em **530 M EUR** (30-4-2025; 485 M por transferências à luz do art. 46(1)) porque as SCC não demonstraram proteção essencialmente equivalente sem avaliar a lei chinesa. VERIFICADO (oficial): [DPC](https://www.dataprotection.ie/en/news-media/latest-news/irish-data-protection-commission-fines-tiktok-eu530-million-and-orders-corrective-measures-following). Decisão de recurso: não encontrei.
- **Recomendação de negócio:** preferir fornecedor com **região UE** ou, no mínimo, EUA com DPF. Evitar enviar rostos de consumidores UE para a China.

### 2.4 DPA (art. 28) com o fornecedor de IA

- Obrigatório se o fornecedor for subcontratante. Conteúdo mínimo: instruções documentadas, confidencialidade, segurança, subcontratantes ulteriores, apoio a direitos dos titulares, **apagamento/devolução no fim**, auditorias. (Art. 28(3), texto conhecido, NÃO VERIFICADO nesta sessão.)
- **Cláusulas a exigir ao fornecedor:** **sem treino** de modelos com os dados; retenção zero ou mínima; sem reutilização; lista de sub-subcontratantes e países; notificação de violação.
- Se o fornecedor só oferecer termos de consumidor/API sem DPA e se reservar o uso para treino, **não é utilizável** para fotos de rostos de clientes UE.
- Também ter DPA/relação de subcontratação com alojamento, e-mail, analytics. Stripe: papel próprio (responsável pelo tratamento para muitas finalidades); DPA do Stripe NÃO verificado.

### 2.5 DPIA (art. 35)

- A CNPD tem uma **lista de tratamentos sujeitos a AIPD** (Regulamento n.º 1/2018, DR Regulamento 798/2018). Inclui, entre outros, dados biométricos para identificação unívoca, categorias do art. 9, criação de perfis em larga escala e tecnologias inovadoras. VERIFICADO (secundária; texto em cnpd.pt não aberto): [Legiscope](https://www.legiscope.com/blog/lista-cnpd-aipd-triagem-tratamentos.html), [Abreu](https://abreuadvogados.com/en/knowledge/publications/articles-en/list-of-personal-data-processing-activities-subject-to-a-data/).
- **Recomendação:** fazer **DPIA antes do lançamento** (rosto + IA nova + transferência + possivelmente menores). Mesmo que não seja estritamente obrigatória, é a prova de diligência. Se o risco residual for alto, consulta prévia à CNPD (art. 36). [ADVOGADO/EPD]
- Se não for obrigatória a nomeação de EPD (art. 37), documentar a análise. NÃO VERIFICADO.

### 2.6 Retenção, apagamento, direitos

- Princípio de minimização e limitação de conservação (art. 5). **90 dias** é decisão sua e tem de ser **justificada e publicada**. Sugestão: apagar a **foto original** logo após a geração (ou no máximo em 24-72 h) e manter só o vídeo 90 dias; apagamento automático (job) + apagamento manual imediato pelo utilizador.
- **Apagamento (art. 17):** botão "apagar tudo" que remova ficheiros, derivados, caches/CDN e pedidos ao fornecedor de IA; resposta em 1 mês (art. 12(3), NÃO verificado nesta sessão). Backups: política com rotação documentada.
- Informação (arts. 13-14): identificar fornecedor de IA, países de destino, mecanismo de transferência, prazos.
- Incidentes: notificação à CNPD em 72 h (art. 33, NÃO verificado nesta sessão).

### 2.7 Menores

- **Idade de consentimento digital em PT: 13 anos** (Lei 58/2019, art. 16.º). VERIFICADO (secundária, várias fontes): [Bird & Bird](https://childreninthedigitalworld.twobirds.com/home/portugal), [Garrigues](https://www.garrigues.com/en_GB/new/new-portuguese-data-protection-act). Abaixo disso, consentimento dos representantes legais.
- **Proposta pendente:** projeto do PSD (PL 398/XVII) para elevar para **16 anos** foi aprovado **na generalidade** a 12-2-2026 e baixou à especialidade; não consegui confirmar aprovação final nem publicação. VERIFICADO (secundária): [ECO](https://eco.sapo.pt/descodificador/o-que-pode-mudar-nas-redes-sociais-para-as-criancas-e-jovens/), [DECO Proteste](https://www.deco.proteste.pt/tecnologia/ciberseguranca/noticias/proibicao-redes-sociais-ate-16-anos-aprovada-parlamento). Estado atual: **NÃO VERIFICADO**.
- **Recomendação:** **18+** (autodeclaração com bloqueio + termos) por três motivos: contrato de compra (capacidade negocial do menor, NÃO verificado), deepfake de menor, e risco reputacional/regulatório. Se aceitar 16+, confirmar o diploma. Nunca aceitar fotos de crianças de terceiros.

### 2.8 CNPD
- Não encontrei orientação da CNPD específica sobre deepfakes ou fotos em apps de IA. A CNPD subscreveu a declaração conjunta de reguladores sobre imagens geradas por IA sem consentimento (imprensa: [RTP](https://www.rtp.pt/noticias/pais/protecao-de-dados-junta-se-a-alerta-mundial-para-imagens-intimas-geradas-por-ia_n1721181)). VERIFICADO (secundária). Consultar cnpd.pt diretamente: NÃO feito.

### 2.9 Terceiros nas fotos
Fotos com outras pessoas = dados de terceiros. Termos: o utilizador declara ter consentimento. Técnica: detetar mais de um rosto e bloquear/avisar; moderação de nudez; denúncia/retirada rápida. Ver ponto 5.

---

## 3. Direito do consumidor

### 3.1 Diplomas
- **DL 24/2014** (contratos à distância e fora do estabelecimento), alterado após a Diretiva Omnibus. VERIFICADO (secundária): [DRE (referência antiga)](https://diariodarepublica.pt/redirect/LinkAntigo.aspx?referencia=20140255), [Madeira.gov](https://www.madeira.gov.pt//Portals/35/Documentos/Regime%20dos%20Contratos%20celebrados%20%C3%A0%20dist%C3%A2ncia%20e%20fora%20do%20estabelecimento%20comercial.pdf).
- **DL 84/2021**, de 18-10 (transpõe as Diretivas 2019/770 e 2019/771; conteúdos e serviços digitais), em vigor desde 1-1-2022. VERIFICADO (secundária): [CMS](https://cms.law/en/prt/publication/meet-the-law-publicacao-do-decreto-lei-n.o-84-2021), [MLGTS](https://www.mlgts.pt/xms/files/site_2018/Newsletters/2021/Direitos_do_consumidor_na_compra_e_venda_de_bens_moveis_e_imoveis_e_de_conteudos_e_servicos_digitais_-_Legal_Alert.pdf).

### 3.2 Livre resolução (14 dias) e renúncia expressa

- Regra geral: **14 dias** (secundária, Madeira.gov / DRE).
- **Perda do direito** para conteúdo digital não fornecido em suporte material (DL 24/2014, art. 17.º, n.º 1, alínea m), segundo fonte secundária): só se **(1)** a execução começou durante o prazo, **(2)** o consumidor deu **consentimento prévio e expresso**, **(3)** declarou que sabe que perde o direito, **(4)** o profissional **confirmou o contrato em suporte duradouro**. VERIFICADO (secundária; a fonte que enumera as 4 condições é uma reclamação DECO, fraca): [DECO](https://www.deco.proteste.pt/reclamar/todas-as-reclamacoes/viola-C3-A7-C3-A3o-do-direito-de-livre-r/41e2a6b935013a42da). **Confirmar o texto no DRE e na Diretiva 2011/83, art. 16(m).** [ADVOGADO]
- Para **serviços** (o vídeo gerado pode ser lido como serviço), se o consumidor pedir início durante o prazo e resolver, paga o proporcional ao já prestado (secundária, [DECO](https://www.deco.proteste.pt/casa-energia/tarifarios-tv-net-telefone/dicas/contrato-telecomunicacoes-distancia-conheca-direitos)). Classificação como conteúdo digital vs. serviço: NÃO VERIFICADO.

**Implicação em código/UX:**
1. Antes de pagar: checkbox **não pré-marcada** (texto no pt-PT): "Peço o início imediato do fornecimento e reconheço que perco o direito de livre resolução quando o conteúdo/serviço for fornecido."
2. **E-mail de confirmação** (suporte duradouro) com termos, prazo, informação do direito e da perda; guardar prova (timestamp, IP, texto da versão aceite).
3. **Moedas:** o ponto mais frágil. A perda do direito liga-se ao **início da execução**. Comprar moedas não é consumir. Opções: (a) tratar a **compra de pacote** como sujeita aos 14 dias até à primeira utilização, com reembolso das moedas **não gastas**; (b) pedir o consentimento no momento do **primeiro uso**. Recomendo (a) por segurança. [ADVOGADO]
4. **Multibanco** (pagamento assíncrono): só iniciar execução e creditar moedas depois da confirmação do pagamento.
5. Botão final com a indicação **"encomenda com obrigação de pagar"** ou equivalente inequívoco. Obrigação do art. 8.º do DL 24/2014: número do artigo NÃO verificado; princípio da Diretiva 2011/83, art. 8(2), NÃO li nesta sessão.
6. Fornecer modelo de formulário de resolução e fluxo no site para exercer o direito (reembolso em 14 dias pelo mesmo meio de pagamento: [CGD](https://www.cgd.pt/Site/Saldo-Positivo/protecao/Pages/direitos-consumidores-conteudos-servicos-digitais.aspx), secundária).

### 3.3 Informação pré-contratual
O DL 24/2014 (art. 4.º, NÃO aberto) exige informação clara antes da contratação: identidade e morada do prestador, características, **preço total com impostos**, forma de pagamento, existência do direito de livre resolução e sua perda, duração, **compatibilidade/funcionalidade** de conteúdo digital, meios de reclamação e RAL. Lista exata de itens: NÃO VERIFICADO neste texto. Implementar página "Informação pré-contratual" + resumo no checkout.

### 3.4 Conformidade e garantia (DL 84/2021)
- Fornecimento único/ato individual (como um vídeo entregue): **2 anos**; presunção de falta de conformidade nos primeiros 12 meses (CGD, secundária). Fornecimento contínuo: enquanto durar.
- Remédios: reposição, redução do preço, resolução (idem).
- **Implica:** política de reembolso/regeneração quando o vídeo sai defeituoso (falha de IA, rosto distorcido). Não prometer "sem reembolsos": cláusula nula (NÃO verificado o artigo). Prever **regeneração gratuita ou devolução de moedas** como resposta padrão. Atualizações: informar o utilizador se mudar o serviço.

### 3.5 Moedas pré-pagas, validade
- **Não encontrei norma portuguesa específica** sobre prazo de validade de créditos de apps. NÃO VERIFICADO.
- Aplicam-se regras gerais: transparência, cláusulas contratuais gerais, práticas comerciais desleais. Evitar expiração curta ou escondida. Mostrar validade antes da compra, avisar antes de expirar, reembolsar por resolução do contrato por culpa do prestador. **Advogado** deve validar um prazo (se houver).
- **Risco Stripe (ver 6.4):** a lista de negócios restritos fala em "créditos virtuais".

### 3.6 Livro de Reclamações Eletrónico
- Obrigatório para fornecedores que operam por **meios digitais** (DL 156/2005 alterado pelo DL 74/2017, + Portaria 201-A/2017). VERIFICADO (secundária): [Garrigues](https://www.garrigues.com/pt/pt-PT/news/obrigatoriedade-de-dispor-de-um-livro-de-reclamacoes-eletronico), [AMT/DL 74/2017](https://www.amt-autoridade.pt/media/1405/decreto-lei-nº-74_2017-de-21-de-junho.pdf).
- **Registo** na plataforma (livroreclamacoes.pt): NÃO VERIFICADO o passo exato; confirmar.
- **Site:** ligação à plataforma **em local visível e destacado** (Garrigues, 2018; confirmar nova versão da lei). Coima **1.500 a 15.000 EUR** por não disponibilizar/ligar; **500 a 5.000 EUR** por não responder no prazo de **15 dias úteis** (Garrigues, secundária, valores de 2018; podem ter mudado). 
- Código: botão/footer em todas as páginas; processo interno para responder em 15 dias úteis.

### 3.7 Outros textos no site (não verificados)
- Termos e condições em PT, política de privacidade, política de cookies (Lei 41/2004 + consentimento granular), identificação do prestador (DL 7/2004), RAL (Lei 144/2015). Todos **NÃO VERIFICADOS**: [ADVOGADO].

---

## 4. IVA e faturação

### 4.1 Taxa
- Serviços eletrónicos B2C a consumidor em PT continental: **23%** (CIVA art. 18.º, n.º 1, al. c), segundo informação vinculativa AT [PIV 22941](https://info.portaldasfinancas.gov.pt/pt/informacao_fiscal/informacoes_vinculativas/despesa/civa/Documents/PIV_22941.pdf). VERIFICADO (secundária/AT; a PIV é caso concreto).
- **Regiões:** Açores 16%, Madeira 22% (Portugal Global e PIV 22941): [Portugal Global](https://portugalglobal.pt/investimento/investir-em-portugal/sistema-fiscal/iva). VERIFICADO (secundária).
- **Atenção:** o **Stripe Tax não calcula imposto para Açores e Madeira**, mesmo com registo PT. VERIFICADO (oficial): [Stripe Tax PT](https://docs.stripe.com/tax/supported-countries/european-union/collect-tax?tax-jurisdiction-european-union=portugal&locale=en-GB). Implica: lógica própria para clientes dessas regiões, ou excluí-los. Decisão de negócio + [CONTABILISTA].
- O vídeo gerado por IA qualifica como serviço prestado por via eletrónica (automatizado, intervenção humana mínima; critério do Anexo D CIVA). Classificação: NÃO VERIFICADO texto do CIVA.

### 4.2 Vendas a outros Estados-Membros e OSS
- **Limiar de 10.000 EUR/ano** para B2C de serviços TBE e vendas à distância de bens, **somados**, do Estado-Membro onde está estabelecido (ano corrente ou anterior). Abaixo, IVA do Estado de estabelecimento (PT, 23%); acima, **IVA do país do cliente** e uso do **OSS (Balcão Único)**. VERIFICADO (oficial, resultados do guia da Comissão): [Guia OSS](https://vat-one-stop-shop.ec.europa.eu/one-stop-shop_en). O PDF do guia citado nos resultados é de julho de 2026; não o li por inteiro.
- OSS em PT: portaldasfinancas.gov.pt/oss (link oficial indicado pela Stripe). Não abri.
- **Stripe Tax** monitoriza limiares e calcula, mas **o registo e a declaração são seus**; "Registration threshold: 1 transaction" para PT (oficial Stripe). **Hoje o MotionMe vende em PT**, por isso o OSS só entra se vender a clientes noutros países da UE.
- Moedas pré-pagas: tratamento de IVA de vouchers (monofinalidade vs multifinalidade) é matéria própria da Diretiva IVA; NÃO VERIFICADO. [CONTABILISTA]

### 4.3 Faturação certificada e ATCUD
- **Portaria 195/2020** define o código QR e o **ATCUD**; séries comunicadas à AT desde 1-1-2021. VERIFICADO (AT/Portal das Finanças): [Portaria 195/2020](https://info.portaldasfinancas.gov.pt/pt/informacao_fiscal/legislacao/diplomas_legislativos/Documents/Portaria_195_2020.pdf).
- **Quem tem de usar software certificado:** fontes contraditórias (limiar de 50.000 EUR segundo OCC; "todos os sujeitos passivos com contabilidade organizada" segundo Sage). **NÃO VERIFICADO.** [CONTABILISTA] confirma. Em regra, para uma empresa a faturar em escala assume-se obrigatório.
- **Stripe fatura ou recibo não substitui** a fatura portuguesa certificada: a plataforma de pagamento não fornece automaticamente os dados/certificação (InvoiceXpress, secundária fraca: [artigo](https://invoicexpress.com/?p=33486)). Não encontrei documento da Stripe a afirmar conformidade com ATCUD/software certificado; a página de faturação da Stripe consultada não menciona. **Hipótese a validar:** usar software de faturação certificado pela AT, integrado por webhook com o Stripe (emite fatura-recibo FR/FT com ATCUD e QR), e o recibo do Stripe só como comprovativo de pagamento.
- Contabilista deve confirmar: série, comunicação de séries, SAF-T, e-fatura B2C (NIF opcional do consumidor), comunicação de faturas à AT (e-Fatura).
- Coimas citadas por fornecedores de software (200-1.000 EUR por fatura; 3.000-18.750 EUR): NÃO VERIFICADO, não usar.

### 4.4 Sobre o Stripe Tax
- Ajuda a calcular e a monitorizar; **não** é a sua obrigação de faturação nem de registo (ver acima). VERIFICADO (oficial Stripe).

---

## 5. Direitos de imagem e de autor

### 5.1 Direito à imagem (Código Civil, art. 79.º)
- N.º 1: o retrato de uma pessoa **não pode ser exposto, reproduzido ou lançado no comércio sem o consentimento dela** (citado em jurisprudência: Tribunal da Relação de Lisboa, [jurisprudencia.pt](https://jurisprudencia.pt/acordao/201834)). VERIFICADO (secundária, citação de acórdão). Exceções: figuras públicas/lugares públicos/fins científicos (conhecimento geral, NÃO verificado o texto do n.º 2).
- Aplicação ao MotionMe:
  - **Rosto do utilizador:** consentimento do próprio (e dos termos).
  - **Fotos com terceiros:** só com o consentimento deles. Garantia contratual + moderação + remoção rápida (ponto 2.9).
  - **Figuras públicas:** bloquear (deteção de celebridade) ou proibir; risco de deepfake abusivo. [ADVOGADO]
  - Responsabilidade penal por fotografias/gravações ilícitas (Código Penal, art. 199.º, n.º 2, segundo resultado de pesquisa): NÃO verificado. Cuidado com uso para assédio/pornografia; incluir proibição explícita e bloqueio de conteúdo íntimo.

### 5.2 Direito de autor em templates (coreografia, música, imagem)
- Coreografias e pantomimas são obras protegidas pelo Código do Direito de Autor e dos Direitos Conexos (art. 2.º; alínea provável "d)"), desde que expressas em forma fixada. VERIFICADO (secundária) [PGDL](https://pgdlisboa.pt/leis/lei_print_articulado.php?nid=484&tabela=leis). Numeração atual: NÃO VERIFICADO.
- **Implicações práticas:**
  - **Música:** licença de sincronização + comunicação ao público/uso comercial. Usar apenas música **licenciada para uso comercial em apps/IA** (bibliotecas com licença expressa) ou música própria. Gestão coletiva (SPA em PT) para execução pública: NÃO VERIFICADO.
  - **Coreografia/movimento:** se o template reproduz uma dança de um coreógrafo (ex.: dança viral de terceiro), pedir licença; usar movimentos originais encomendados com **contrato de cessão de direitos**.
  - **Imagem do modelo/ator:** se o template deriva de vídeo de pessoa real, **consentimento + cessão** escritos (inclui uso para treino/geração).
  - **Resultado final:** definir nos termos quem detém o vídeo (licença ao utilizador para uso pessoal; uso comercial só se permitido).
  - Termos de uso do fornecedor de IA: confirmar que permitem uso comercial dos outputs e que não impõem restrições de conteúdo incompatíveis.
- Titularidade de outputs de IA (se há obra protegida): NÃO VERIFICADO. [ADVOGADO]

---

## 6. Stripe em Portugal

Todos os dados abaixo: **VERIFICADO (oficial, docs Stripe, 2026-12-15)**, exceto onde indicado.

### 6.1 MB WAY — [docs](https://docs.stripe.com/payments/mb-way)
- Disponível em **Checkout** (full page, embedded, Payment Links, Payment Element). Só **B2C**; cliente em **PT**; moeda **EUR**; ativação **imediata**; confirmação **imediata**.
- Limites: **0,50 a 5.000 EUR** por transação. Limite diário do utilizador MB WAY: 1.000 EUR por defeito (ajustável até 10.000).
- Fluxo: telefone -> push na app MB WAY -> **aprovar em 4 minutos**. Sem redirect. Página do cliente fica aberta.
- **Só pagamentos únicos** (sem recorrência), sem captura manual. Reembolso total/parcial até **365 dias**. Disputas existem (7 dias para evidência).
- Contas elegíveis: sede em PT, entre outras.
- **Implica:** não vender subscrição automática por MB WAY; UX de "aprove no telemóvel" com contagem de 4 min; tratar expiração/falha.

### 6.2 Multibanco — [docs](https://docs.stripe.com/payments/multibanco)
- Disponível em Checkout. B2B e B2C. Cliente em PT, **EUR**, **0,50 a 99.999 EUR**.
- Ativação: **imediata, sujeita a revisão** (a conta pode ser revista após ativação). Website tem de cumprir os requisitos de ativação da Stripe.
- **Assíncrono:** gera **entidade + referência + montante**; **voucher expira 7 dias após criação**; confirmação pode demorar **vários dias** (fins de semana); após expirar, o PaymentIntent pode ficar em `processing` até **4 dias** à espera de notificações atrasadas. Não há redirect de regresso.
- Reembolso até **456 dias** (~1 dia útil). Sem disputas/chargebacks.
- **Implica:** creditar moedas **só no evento de sucesso assíncrono** (webhook). Não usar o redirect de sucesso como prova. Mostrar a referência, enviar por e-mail, estado "pendente". Tratar expiração (cancelar pedido, não creditar). Não conseguir aplicar "início imediato" do 3.2 antes do pagamento. Nomes de eventos webhook (por ex. `checkout.session.async_payment_succeeded`): NÃO verificado nesta sessão, confirmar na doc de Checkout.

### 6.3 Taxas (página oficial de preços, Portugal) — [Stripe pricing](https://stripe.com/en-pt/pricing/local-payment-methods)
| Método | Taxa |
|---|---|
| MB WAY | **1,5% + 0,25 EUR** (+1,5% se transação internacional; +2% se conversão de moeda) |
| Multibanco | **2,95% + 0,25 EUR** por cobrança com sucesso (+2% se conversão) |
| Cartões EEE padrão | **1,5% + 0,25 EUR** (cartões do Reino Unido 2,5% + 0,25 EUR) |

A página foi lida em 2026-12-15. As taxas podem mudar; confirmar na dashboard. Custo de fixo de 0,25 EUR: relevante para pacotes de moedas baratos (margem).

### 6.4 Riscos de conta Stripe (ALTA PRIORIDADE)
- A lista de [Negócios Restritos da Stripe](https://stripe.com/legal/restricted-businesses) **proíbe** (na categoria "moeda não fiduciária e valor armazenado") "cartões pré-carregados, cartões-presente, **créditos virtuais**", e vender moeda virtual de jogos "a menos que o negócio seja o operador do ambiente virtual". Também proíbe conteúdo gerado por IA que se enquadre em conteúdo adulto. **Deepfakes/face swap não aparecem listados** (lido em PT/EN a 2026-12-15).
- **Interpretação (NÃO VERIFICADA):** créditos de uso exclusivo do próprio serviço (circuito fechado, sem transferência nem levantamento) parecem diferentes de "valor armazenado", mas **a Stripe decide**. **Perguntar ao suporte Stripe por escrito antes do lançamento** e guardar a resposta. Alternativa: vender "pacotes de vídeos" em vez de "moedas". Também descrever claramente o produto nos dados da conta e no site.
- Ativação: requisitos de website (Stripe support); sede PT.

---

## 7. Checklist final priorizada

### BLOQUEIA LANÇAMENTO
1. **Marcação legível por máquina + rótulo visível "gerado por IA"** em todos os vídeos (AI Act art. 50(2) e 50(4)); sem período de graça. [ADVOGADO confirma papel fornecedor/deployer]
2. **Consentimento explícito e específico** para tratar a foto do rosto e enviá-la ao fornecedor de IA (art. 6/9 RGPD), com checkbox separado e retirada fácil.
3. **Fornecedor de IA decidido e com DPA (art. 28)**, sem treino com os dados, e mecanismo de transferência válido (DPF certificado ou SCC+TIA). **Evitar China.**
4. **Política de privacidade e termos** em PT (finalidades, fornecedor, países, 90 dias, direitos); **retenção** implementada (apagar foto original cedo; apagar vídeo aos 90 dias); **botão apagar tudo**.
5. **Gate de idade** (recomendado 18+) e bloqueios: fotos de menores, de terceiros sem consentimento, de figuras públicas, conteúdo íntimo/nudez.
6. **Direito de livre resolução**: consentimento expresso de início imediato + confirmação por e-mail em suporte duradouro + botão "com obrigação de pagar" + política clara para moedas. [ADVOGADO]
7. **Livro de Reclamações Eletrónico**: registo + ligação visível no site.
8. **Faturação certificada AT com ATCUD/QR** ligada ao Stripe (a fatura/recibo Stripe não chega, hipótese a validar) + IVA 23% (e decisão sobre Açores/Madeira, onde o Stripe Tax não calcula). [CONTABILISTA]
9. **Música e templates com licenças comerciais** e cessões escritas (modelos, coreógrafos).
10. **Confirmação escrita do suporte Stripe** sobre "créditos virtuais" e deepfakes no modelo de negócio.
11. **Multibanco assíncrono**: creditar só após confirmação por webhook; tratar expiração aos 7 dias.

### FAZER EM 30 DIAS
12. **DPIA** documentada (rosto + IA + transferência) e registo de atividades de tratamento (art. 30). Consultar CNPD se risco residual elevado.
13. Política de **reembolso/regeneração** conforme DL 84/2021 (garantia legal 2 anos; defeitos de IA).
14. **Moderação e canal de denúncia/retirada** (uma pessoa que aparece num vídeo sem consentimento).
15. **Cookies/analytics** com consentimento (Lei 41/2004, não verificada).
16. **Plano de monitorização do limiar de 10.000 EUR** (vendas UE fora de PT) e registo no OSS quando aplicável.
17. Verificar se o fornecedor de IA está no **DPF** e acompanhar o **C-703/25 P**.
18. Plano de resposta a incidentes (72 h à CNPD) e testes de apagamento.
19. Revisão por advogado dos termos, política de moedas e validade.

### DEPOIS
20. Adesão ao **Código de Práticas** de rotulagem (voluntário), C2PA mais robusto.
21. Auditoria periódica do fornecedor de IA (sub-subcontratantes, regiões).
22. Atualizar idade de consentimento se o PL 398/XVII for promulgado (16 anos).
23. Programa de literacia em IA interna (art. 4 AI Act, não verificado).
24. Otimização de taxas Stripe (mix cartão/MB WAY/Multibanco) e eventual faturação para clientes noutros países.

---

## 8. O que NÃO foi possível verificar

1. **Texto oficial** no EUR-Lex (AI Act art. 50, Regulamento 2026/1744, RGPD, Diretiva 2011/83) e no Diário da República (DL 24/2014, DL 84/2021, DL 156/2005, CIVA): sites devolveram conteúdo vazio/JS. Artigos PT citados de fontes secundárias.
2. Se o MotionMe é **fornecedor ou deployer** em concreto (classificação final) e quem rotula o vídeo entregue ao consumidor.
3. Se a foto, na arquitetura do fornecedor de IA, constitui **dado biométrico (art. 9)**.
4. **Estado do PL 398/XVII** (idade 16) e idade em vigor após fevereiro de 2026.
5. Orientações **da CNPD** sobre deepfakes/fotos em apps de IA e o texto atual do Regulamento 1/2018 em cnpd.pt.
6. **Obrigação exata de software certificado** (limiar de volume de negócios) e se Stripe Invoicing é aceite (não encontrei fonte oficial; hipótese: não é).
7. Tratamento de IVA de **moedas pré-pagas** (voucher) e classificação do vídeo como serviço eletrónico no CIVA.
8. Validade de **créditos pré-pagos** em lei portuguesa (não encontrei norma específica).
9. Confirmação do **registo** e valores atuais das coimas do Livro de Reclamações (fonte de 2018).
10. Se a Stripe aceita **créditos virtuais** de circuito fechado e serviços de deepfake.
11. Estado atual do **recurso C-703/25 P** (DPF) além de outubro de 2026; certificação DPF do fornecedor.
12. DPA da Stripe e papel (responsável/subcontratante).
13. Autoridade fiscalizadora do AI Act em PT.
14. Nomes de eventos webhook Stripe para Multibanco assíncrono (não confirmados).
15. Capacidade negocial de menores para contratos online (CC) e o art. 8.º do DL 24/2014 (botão).

## 9. Fontes principais consultadas
- Comissão Europeia, [FAQ art. 50 AI Act](https://digital-strategy.ec.europa.eu/en/faqs/transparency-obligations-under-article-50-ai-act); [Code of Practice](https://digital-strategy.ec.europa.eu/en/policies/code-practice-ai-generated-content); [EFTA EEA-Lex 2026/1744](https://www.efta.int/eea-lex/32026R1744)
- Stripe: [MB WAY](https://docs.stripe.com/payments/mb-way), [Multibanco](https://docs.stripe.com/payments/multibanco), [preços PT](https://stripe.com/en-pt/pricing/local-payment-methods), [Stripe Tax PT](https://docs.stripe.com/tax/supported-countries/european-union/collect-tax?tax-jurisdiction-european-union=portugal&locale=en-GB), [negócios restritos](https://stripe.com/legal/restricted-businesses)
- AT: [Portaria 195/2020](https://info.portaldasfinancas.gov.pt/pt/informacao_fiscal/legislacao/diplomas_legislativos/Documents/Portaria_195_2020.pdf); [PIV 22941](https://info.portaldasfinancas.gov.pt/pt/informacao_fiscal/informacoes_vinculativas/despesa/civa/Documents/PIV_22941.pdf)
- Comissão (OSS): [vat-one-stop-shop.ec.europa.eu](https://vat-one-stop-shop.ec.europa.eu/one-stop-shop_en)
- DPC Irlanda: [TikTok 530 M EUR](https://www.dataprotection.ie/en/news-media/latest-news/irish-data-protection-commission-fines-tiktok-eu530-million-and-orders-corrective-measures-following)
- Secundárias: ver links inline (Garrigues, CGD, Cuatrecasas, Stephenson Harwood, EDPL, ECO, DECO).
