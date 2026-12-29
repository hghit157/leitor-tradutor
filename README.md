# Otaku Translate — 1.0.8

Leitor de mangá com UM objetivo: **traduzir com IA no aparelho, em
tempo real, capítulos das extensões instaladas**. Sem anime.
Layout Komikku. 1.0.5: sem MangaDex e sem filtro de conteúdo —
só extensões (ver STATUS.md). 1.0.6: o host fornece as libs que as
extensões esperam (json-okio, protobuf, RxJava — ver STATUS.md).
1.0.7: tradução automática ao abrir a página, com deteção do
idioma no aparelho (ver STATUS.md). 1.0.8: capítulos bloqueados
desbloqueiam numa WebView dentro do app (ver STATUS.md).

Pacote `com.multifontes.leitor.tradutor`, instala ao lado do Otaku Life
e do Otaku Life Teste sem apagar nenhum dos dois.

## O que faz a v1

- Catálogo das **extensões instaladas** (Mihon/Komikku e v1):
  populares, últimos lançamentos, busca, detalhes e capítulos.
- Tradução no aparelho, grátis: **ML Kit OCR + ML Kit Translate**
  (OCR bundled no APK; modelo de tradução en→pt baixado sob demanda
  via Play Services). O overlay tocável é da UI.
- Biblioteca local (Room): favoritos, progresso e histórico.
- **Extensões v1**: fontes de mangá por API genérica, declaradas por
  APKs instalados — formato próprio, sem executar código da extensão
  (ver `docs/extensions-v1.md`). Sem compatibilidade com extensões do
  Mihon/Tachiyomi.

## O que NÃO faz a v1

- Anime (sem player, sem Media3/libmpv), novel só-texto, downloads
  offline, backup `.tachibk`, OPDS, sincronização WebDAV, trackers,
  estatísticas, upscaling, deteção de balões por ONNX.
- 1.0.5: sem filtro de conteúdo, por decisão do usuário — todas
  as extensões instaladas carregam, incluindo as adultas.

## Stack

| Peça | Escolha |
|---|---|
| UI base | Compose + Material 3 |
| Imagens | Coil 2.7.0 |
| Leitor/zoom | Telephoto 0.19.0 |
| Animações | Lottie 6.7.1 |
| Banco | Room 2.7.1 |
| Preferências | DataStore |
| OCR/tradução | ML Kit text-recognition (+ja/ko/zh) e translate 17.0.3 |

## Fontes

1.0.5: sem fonte embutida — o MangaDex foi removido. Todas as
fontes chegam por extensões (Mihon/Komikku instaladas ou v1).
A Vegitoons continua por confirmar (sem URL inventada) — ver
`docs/extensions-v1.md` §4.

## Build

Kotlin 2.2.21, KSP 2.2.21-2.0.5, AGP 8.9.2, Gradle 8.14,
compileSdk/targetSdk 35, minSdk 26, só arm64-v8a. Cada push na `main`
gera a APK de debug no GitHub Actions (artefacto
`leitor-tradutor-debug-apk`).

A keystore de debug é a mesma do Otaku Life (`debug.keystore.b64` no
repo; chave de debug pública, sem identidade real) — garante a mesma
assinatura em todos os builds.
