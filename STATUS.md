# STATUS — Otaku Translate 1.0.0

## 1.0.0 — Leitor de mangá com tradução por IA em tempo real (28/12/2026)

Versão **1.0.0 / versionCode 1**, app NOVO e SEPARADO (package
`com.multifontes.leitor.tradutor`, nome "Otaku Translate"). Pedido do
Malavia em 28/12/2026 ~11:18: um leitor com um objetivo só —
traduzir com IA, em tempo real, os mangás que estão mais à frente
na gringa, sem esperar sair tradução. Sem anime, só tradução.
Layout igual ao do Komikku (abas inferiores). App novo separado
(escolha dele, em vez de botar no Teste). **NADA publicado no
GitHub nesta entrega — ficheiros prontos localmente; a publicação
fica para o agente principal.** Otaku Life normal e Otaku Life
Teste intocados.

### 1. Fonte embutida: MangaDex (inglês)
- `data/api/MangaDexApi.kt` implementa `MangaSource` contra a API
  pública https://api.mangadex.org, só capítulos em inglês
  (`translatedLanguage[]=en`) — é o que está mais à frente.
- Popular (por seguidores), últimos lançamentos, busca por título,
  detalhes + feed de capítulos, páginas via `/at-home/server/`.
  Capa por `uploads.mangadex.org/covers/{mangaId}/{ficheiro}`.
- Só conteúdo `safe`/`suggestive` na query — nada pornográfico /
  erótico; `isAdult=false` sempre. O repositório continua a filtrar
  obras adultas e a bloquear os detalhes — nada de +18 no app.
- Feed limitado a 500 capítulos; capítulos sem número viram `0f`.

### 2. Tradução no aparelho, grátis (OCR + ML Kit Translate)
- Reutilizado do Teste 1.4.0 (`data/translation/`): OCR com ML Kit
  Text Recognition (latim + japonês + coreano + chinês, bundled) +
  tradução com ML Kit Translate (modelo en->pt baixado sob demanda
  via Play Services, gerido pelo `ModelDownloader`).
- Par por omissão passou de ja->pt para **en->pt**; `ocrScriptFor("en")`
  cai em LATIN. Sem API paga de LLM, sem servidor — tudo no aparelho.
- `TranslationCache.kt` (NOVO): LRU em memória, máx. 20 páginas,
  chave `chapterId:pageIndex` — voltar a uma página não retraduz.
- `PageBitmapLoader.kt` (NOVO): bitmap da página via Coil 2
  (`allowHardware(false)`, o OCR precisa de ler os píxeis).
- No leitor, botão "Traduzir página": OCR + tradução linha a linha
  e overlay por cima da página — cada caixa vira retângulo branco
  com texto preto traduzido; tocar numa caixa mostra o original;
  toggle "Tradução" liga/desliga a camada. Se o modelo en->pt
  ainda não estiver baixado, mostra "A baixar modelo de
  tradução…" com progresso; sem texto detetado, avisa.
- Ajustes têm secção "Tradução" com o estado do modelo en->pt e
  botão para o baixar antes de ler.

### 3. Layout Komikku
- Abas inferiores: **Biblioteca / Atualizações / Histórico /
  Explorar / Mais**. Grade de capas na Biblioteca (só favoritos),
  Atualizações com os últimos lançamentos, Histórico de leitura,
  Explorar com busca global + populares (selo da fonte no cartão:
  "MangaDex" ou nome da extensão), Mais com Extensões, Ajustes e
  Sobre (1.0.0).
- Detalhes: capa, sinopse, géneros, estado, favoritar, "Continuar
  a ler" e lista de capítulos em inglês por número. Leitor paginado
  / vertical com zoom por toque duplo, modo por obra e leitor de
  texto para novels. Visual teal já aprovado nos apps dele.
- Sem anime, sem player, sem tracker, sem download de capítulos,
  sem "Atualizar tudo" nesta v1.

### 4. Extensões v1 (requisito dele, 28/12 ~11:19)
- Sistema de extensões v1 do Teste 1.5.0 adaptado para este app:
  intent-filter com a ação
  `com.multifontes.leitor.tradutor.EXTENSION_SOURCE` (descoberta por
  `PackageManager.queryIntentServices`, sem `QUERY_ALL_PACKAGES`),
  tela de Extensões (a partir de Mais) com adicionar repositório
  por URL, instalar APK por seletor de ficheiro, toggle com diálogo
  de confiança e desinstalar. Fontes de extensão ativas entram na
  Buscar/Explorar e na Biblioteca como as embutidas, via adaptador
  genérico por API REST (`ExtensionRegistry` + `GenericApiSource`).
- O MangaDex continua embutido como fonte principal em inglês.
- Contrato documentado em `docs/extensions-v1.md` (adaptado do
  teste). **Limitação honesta: formato próprio v1, sem
  compatibilidade direta com extensões do Mihon/Tachiyomi (outro
  formato); sem download automático de extensão por repositório
  nesta v1; sem fontes de anime por extensão.**
- `MainActivity.onResume()` chama `ExtensionRegistry.refresh()` —
  apanha instalações/desinstalações feitas fora do app.

### 5. O que saiu da base do Teste
- Removidos: AnimeFire/MangaFlix/Manhastro (APIs + DTOs), player
  (libmpv + Media3), AniSkip, OPDS, WebDAV/sync, feed, stats,
  atalhos, tracker, upscale (OpenCV/ONNX), downloads, backup
  .tachibk, biblioteca (categorias/mesclar/migração) e o detetor
  de balões `BalloonDetector` (importava ONNX, removido com a
  dependência — sem modelo verificado nem uso na v1).
- Dependências removidas do `app/build.gradle.kts`: libmpv 0.5.1,
  Media3 (3), NanoHTTPD, ONNX Runtime, OpenCV. Mantidas: Compose,
  Coil 2.7.0, Telephoto, Lottie, DataStore, OkHttp, serialization,
  coroutines, Room, Palette, ML Kit OCR (+ja/ko/zh) e Translate
  17.0.3.
- Toolchain fixa: Kotlin 2.2.21, KSP 2.2.21-2.0.5, Compose Compiler
  2.2.21, AGP 8.9.2, Gradle 8.14, compileSdk/targetSdk 35, minSdk
  26. Só arm64-v8a. Workflow do Actions com artefacto
  `leitor-tradutor-debug-apk`; keystore de debug fixa reutilizada
  (`debug.keystore.b64`, mesma assinatura do Otaku Life/Teste).
- Base de dados local nova: `otaku-translate.db` (não toca nos
  dados do app Teste).

### Verificação (integração final, 28/12/2026)
- **Compile-check local: EXIT=0, 0 erros, 0 warnings, 38
  ficheiros não-Compose** (`data/`, `db/`, `model/`,
  `ui/viewmodel/`, `ui/settings/` + stub `LifecycleObserver`;
  script em `~/workspace/.compile-check/check-tradutor.sh`, log
  em `~/workspace/.compile-check/out-tradutor.log`). Harness:
  kotlinc 2.4.21 + JDK 17 + android.jar 35 real + jars reais
  (ML Kit, Translate, Vision, lifecycle, Palette, Play Services,
  OkHttp, serialization) + coil-base 2.7.0 (baixado do Maven
  Central — o `coil-2.7.0.aar` só traz o singleton; o núcleo
  está no `coil-base-2.7.0.aar`) + stubs Room/DataStore.
  A 1ª passagem falhou só pelo stub do `LifecycleObserver` em
  falta (4 erros no `Translator.kt`, artefacto conhecido da
  1.4.0) — incluído o stub, passou limpo. **Nada corrigido no
  código por causa do check.**
- **Auditoria dos 4 padrões (todo o projeto, incluindo Compose,
  por grep + leitura):** (a) `const val` só literais (o único
  const-para-const é `ExtensionDiscovery.ACTION_EXTENSION_SOURCE`,
  expressão constante legal, igual à 1.5.0); (b) sem smart cast
  em propriedade delegada — os `when` das telas capturam `val
  currentState = state` primeiro, os `var ... by remember` têm
  `setValue` importado e o `textChapter` é capturado em `val`
  local antes de usar; (c) nomes repetidos só em classes
  diferentes ou interface + `override` (ex.: `popular`/`search`
  no `MangaSource` e nas duas implementações) — sem choque de
  assinatura JVM; (d) nenhum `launch` sem o import
  `kotlinx.coroutines.launch`.
- **Integração (coordenador):** as duas ondas correram em
  paralelo e divergiram em 3 pontos, corrigidos aqui — o
  `sourceLabel` do `WorkCard` não tinha o ramo `MANGADEX` (o
  `when` exaustivo falhava); o `ReaderViewModel` da UI usava
  cache/mapa e loader próprios porque os ficheiros da camada de
  dados ainda não existiam quando a UI foi escrita — agora usa
  `TranslationCache` + `PageBitmapLoader` (com `remove()` novo
  no cache); o `mangaSourceFor` do `ReaderScreen` ainda apontava
  para `Sources.mangaFlix/manhastro` (apagados) — agora
  `MANGADEX -> Sources.mangaDex`, legados -> null. Também:
  fallback do `parseWorkKey` sem ":" passou de MANGAFLIX para
  MANGADEX. Verificado à mão que cada Composable chamado no
  `NavGraph` existe com a assinatura exata.
- **Compose só no GitHub Actions:** o check local não cobre
  `ui/screens/`, `ui/nav/`, `ui/components/`, `ui/theme/` nem a
  `MainActivity`. Riscos que só o Actions valida: as 5 telas
  novas, o `NavGraph` reescrito, o `ReaderViewModel` instanciado
  no `ReaderScreen` e o KSP do Room.

### Ficheiros da 1.0.0 (48 ficheiros Kotlin)
- Base copiada do Teste 1.5.0 e adaptada; ver `README.md`.
- Novos: `data/api/MangaDexApi.kt`,
  `data/translation/TranslationCache.kt`,
  `data/translation/PageBitmapLoader.kt`,
  `ui/screens/UpdatesScreen.kt`, `HistoryScreen.kt`,
  `ExploreScreen.kt`, `MoreScreen.kt`, `docs/extensions-v1.md`.
- Reescritos: `data/api/Sources.kt`,
  `data/repo/LibraryRepository.kt`, `model/Models.kt`,
  `data/translation/Translator.kt` (par por omissão en->pt),
  `db/Entities.kt` + `LibraryDao.kt` + `AppDatabase.kt` +
  `DatabaseProvider.kt`, `app/build.gradle.kts`,
  `AndroidManifest.xml`, `MainActivity.kt` (só comentários),
  `ui/nav/NavGraph.kt`, `ui/viewmodel/ViewModels.kt`,
  `ui/viewmodel/SettingsViewModel.kt`,
  `ui/screens/LibraryScreen.kt`, `DetailsScreen.kt`,
  `ReaderScreen.kt`, `SettingsScreen.kt`, `README.md`,
  `STATUS.md` (este ficheiro).
- Apagados: fontes legadas, player, AniSkip, OPDS, sync, feed,
  stats, atalhos, tracker, upscale, downloads, backup, biblioteca
  (ferramentas), `BalloonDetector.kt`, telas Anime/Feed/Stats/
  Recents/LibraryTools/Home/Search.

### Limitações honestas da v1
- Nada validado ao vivo: os endpoints do MangaDex foram copiados
  da documentação pública da API; a VM devolve Cloudflare 403
  nalgumas APIs — a validação real é no aparelho/IP dele.
- MangaDex sem login: feed limitado a 500 capítulos por obra;
  capítulos sem número viram `0f` (só fica o primeiro na dedup).
- OCR erra fonte estilizada e onomatopeia; a tradução do ML Kit
  erra gíria; o overlay tapa o texto original (não o apaga nem
  faz inpainting). Tradução só página a página, sem traduzir o
  capítulo todo de uma vez.
- Tradução exige Google Play Services no aparelho (modelo
  en->pt); sem ele, o botão mostra erro.
- Extensões: formato próprio v1, sem compatibilidade com
  Mihon/Tachiyomi; sem APK de extensão real para testar a
  descoberta ao vivo; a Vegitoons continua por confirmar (base da
  API por verificar — sem URL inventada).
- Favoritos antigos das fontes legadas (vindos da cópia do Teste)
  já não resolvem detalhes/páginas — erro explícito, sem fallback.

### Teste no aparelho (Edge 30 Pro) — passo a passo
1. **Instalar e abrir:** instala a APK por cima de nada (app
   novo, não atualiza o Teste nem o normal). Abre — tem de
   mostrar as 5 abas: Biblioteca, Atualizações, Histórico,
   Explorar, Mais. Em Mais > Sobre confirma "Otaku Translate
   1.0.0".
2. **Explorar (MangaDex):** Explorar > vê os populares; pesquisa
   um título em inglês (ex.: "One Piece") — cada cartão mostra
   o selo "MangaDex". Sem rede, mostra erro com "Tentar de novo".
3. **Detalhes:** abre uma obra — capa, sinopse em inglês,
   géneros, estado e lista de capítulos em inglês por número.
   Favorita — vai para a Biblioteca.
4. **Leitor + tradução:** abre um capítulo — as páginas têm de
   aparecer. Toca em "Traduzir página": na 1ª vez mostra "A
   baixar modelo de tradução…" e depois as caixas brancas com o
   texto em PT-BR por cima dos balões. Toca numa caixa — mostra
   o original em inglês. Desliga o toggle "Tradução" — as caixas
   somem. Volta à mesma página — não volta a traduzir (cache).
5. **Histórico e Atualizações:** volta atrás — o capítulo lido
   aparece no Histórico; Atualizações mostra os últimos
   lançamentos do MangaDex.
6. **Extensões:** Mais > Extensões — abre, mostra "Nenhuma
   extensão instalada" e "Nenhum repositório adicionado".
   Adicionar repositório com URL inválida (`exemplo.com`) dá
   erro; com `https://exemplo.com/repo` aparece na lista.
   Sem nenhuma extensão instalada, nada muda no app.
7. **Ajustes > Tradução:** mostra o estado do modelo en->pt;
   "Baixar modelo de tradução" deixa-o pronto antes de ler.
