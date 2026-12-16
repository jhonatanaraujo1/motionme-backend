# Exportacao para redes (Reels, TikTok, Facebook Reels, YouTube Shorts)

Decisao do fundador (2026-12-15): qualidade excelente, um corte certo por rede, capa boa. O cliente paga e tem de voltar.

## Principio: um master, nao quatro cortes
As 4 redes aceitam o MESMO ficheiro vertical: **1080x1920, 9:16, H.264 High, 30 fps, MP4**. Fontes (blogs, nao documentos oficiais; confirmar nas ajudas de cada app antes de prometer): Sprout Social, SocialPilot, Kapwing, Wyzowl. Divergem em limites de duracao do Facebook Reels (90 s vs mais) -> nossos videos tem <= 10 s, abaixo de todos.
Por isso exportamos **1 master + capa**; o que muda por rede e a **zona segura** (mostrada na app como guia, nunca gravada no video).

## Zonas seguras (aproximadas; fontes divergem: topo 14-17%, fundo 13-24%)
Regra conservadora para as 4 redes: deixar rosto/corpo/texto dentro de **x 6%-94%, y 14%-76%** do quadro (1080x1920 -> y 270..1460). Os templates devem ser feitos com isto.

## Testes reais (video gerado fal Kling Std 720x1280, 14,5 s)
- Master: scale lanczos 720->1080 + `cas=0.5`, libx264 `-preset slow -crf 17 -maxrate 14M`, bt709, faststart. 11 s de CPU, 26 MB. Melhora ligeira vs. bilinear; **nao inventa detalhe: o limite e a fonte 720p**. Para 1080p real: Kling Pro / upscaler de IA (teste pago, NAO feito).
- Feed 4:5 (1080x1350): corte central **corta o topo da cabeca/boné** (era o "zoom que come o conteudo"). Usar **blur-fill** (video inteiro por cima de fundo desfocado), nunca corte cego. Alternativa futura: corte guiado por rosto.
- Capa: escolher por nitidez FALHA (escolheu frames com a mao a tapar a cara). Precisa de rosto visivel/olhos abertos. Decisao: a app propoe 6 quadros (sem borrao de movimento, espacados) e **o cliente escolhe a capa**; deteccao de rosto automatica fica para depois.
- Capa no Instagram: a grelha do perfil mostra um recorte central 3:4 (~1013x1350 de 1080x1920; fontes divergem). Manter rosto no centro e mostrar essa moldura na escolha da capa.

## Pipeline proposto (backend, ffmpeg)
1. Descarregar o resultado do fal (host allowlist) para storage proprio (tambem resolve a promessa de 90 dias).
2. ffmpeg -> master 1080x1920 + variante 4:5 blur-fill + 6 candidatos de capa (JPEG 1080x1920, q2).
3. Seguranca: ffmpeg so le ficheiro local (`-protocol_whitelist file`), timeout, utilizador nao-root, tmpfs (hoje 400 MB: dimensionar), sem rede. Nota: a imagem so remuxava; passar a descodificar video de terceiro (fal) e decisao a registar (ADR).
4. Front: ecra "Pronto para publicar": separadores Instagram / TikTok / Facebook / YouTube Shorts (guia de zona segura sobreposto), escolha de capa, descarregar master e 4:5.

## Por fazer
- Implementar o pipeline e o ecra. Teste de qualidade 1080p real (custo, precisa de OK com teto).
- Validar 9:16 e >=512 px dos templates na criacao (ffprobe).
