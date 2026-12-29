# STATUS — Otaku Translate 1.0.8

## 1.0.8 — desbloqueio de capítulo em WebView (29/12/2026)

Versão **1.0.8 / versionCode 9**. **NADA publicado no GitHub —
fix pronto localmente; a publicação fica para o agente
principal.** Otaku Life normal e Otaku Life Teste intocados.
Sem MangaDex e sem filtros — a 1.0.5 fica como está.

### 1. O bug (print do usuário, 29/12 às 11:54)
- Ao abrir um capítulo no Comikey: "Não foi possível carregar o
  capítulo: Fonte Comikey (en): falha ao carregar páginas
  (java.lang.IllegalStateException: Locked chapter, unlock in
  WebView.)".
- Não é erro de rede nem de tradução: a fonte bloqueia o capítulo
  e exige desbloqueio (login/verificação no site) numa WebView —
  igual ao Mihon, que resolve isto com o WebViewActivity. O app
  só mostrava o erro cru da exceção, sem saída nenhuma.

### 2. O que foi implementado
- **Deteção do capítulo bloqueado:** `data/mihon/
  LockedChapterException.kt` (novo) — exceção tipada com a URL do
  capítulo + `isLockedChapterError()` (deteta a mensagem "Locked
  chapter" na exceção ou em qualquer causa dela). O
  `MihonMangaSource.pages()` já não embrulha este erro numa
  Exception genérica: lança a tipada com a URL do capítulo, obtida
  por `HttpSource.getChapterUrl()` (com fallback para a URL
  relativa resolvida contra o baseUrl da fonte).
- **Tela de desbloqueio em WebView:** `ui/screens/UnlockScreen.kt`
  (novo) — abre a página do capítulo numa WebView dentro do app
  (JavaScript e DOM storage ligados, cookies de terceiros aceites,
  navegação fica dentro da WebView). O usuário desbloqueia lá
  dentro (login/verificação/captcha) e toca em "Já desbloqueei —
  carregar capítulo": o capítulo carrega sozinho, sem voltar à
  tela de erro nem tocar em "Tentar de novo".
- **Ponte de cookies (o ponto que faz isto funcionar):**
  `data/mihon/WebViewCookieSync.kt` (novo) + `NetworkHelper.
  addCookies()`. O `CookieManager` da WebView e o `CookieJar` do
  OkHttp são dois mundos separados — sem a ponte, desbloquear no
  WebView não servia de nada e a fonte voltava a falhar. A cada
  página carregada na WebView (e ao tocar em "Já desbloqueei"),
  os cookies são lidos do `CookieManager` e injetados no jar das
  fontes; o cliente do KeiSource deriva do `network.client`, por
  isso herda o jar. A tela mostra quantos cookies foram guardados
  ("Sessão guardada (N cookies)").
- **Estado novo no leitor:** `ReaderState.Locked(chapterUrl)` —
  o `ReaderViewModel.load()` mapeia o erro bloqueado para este
  estado e o `ReaderScreen` mostra o UnlockScreen. O botão
  "Tentar de novo" da tela de erro passa a limpar a marca de
  desbloqueio tentado (`load(..., resetUnlockAttempt = true)`),
  para o usuário poder voltar ao WebView.
- **Sem ciclo, erro honesto:** `retryAfterUnlock()` marca o
  capítulo como "desbloqueio tentado" e recarrega; se continuar
  bloqueado depois do desbloqueio, o leitor mostra, em português
  claro, "Este capítulo continua bloqueado na fonte mesmo depois
  do desbloqueio. Tenta de novo mais tarde ou abre o capítulo no
  site da fonte." — sem o erro cru da exceção e sem repetir o
  WebView em ciclo.
- **Reaproveitamento do resolvedor 1.0.3:** o padrão é o mesmo
  (WebView + guardar cookies + botão de concluir), mas o código
  da 1.0.3 já não existe — o `CloudflareScreen`, o
  `CloudflareStore` e a rota foram removidos na 1.0.5 com o
  MangaDex — por isso a tela foi feita do zero, mais simples (sem
  DataStore: os cookies vivem só no jar em memória) e genérica
  (vale para qualquer fonte Mihon que lance "Locked chapter", não
  só o Comikey). O `CloudflareInterceptor` continua pass-through.

### 3. Limites honestos
- Os cookies do desbloqueio vivem só em memória (o jar do
  `NetworkHelper` não persiste): ao fechar o app, o desbloqueio
  pode ter de ser repetido — a mesma limitação já documentada
  para sessões das fontes. A própria WebView mantém os seus
  cookies persistidos, mas o OkHttp continua a precisar da
  sincronização a cada arranque.
- Se o desbloqueio exigir algo que a WebView não resolve (ex.:
  captcha que não carrega), só resta tentar noutra rede ou no
  site da fonte — o app mostra isso na mensagem de erro.
- Nada disto foi testado no aparelho: a tela UnlockScreen e o
  `ReaderScreen` são Compose e só o GitHub Actions os valida;
  o desbloqueio ao vivo (cookies do Comikey a chegarem ao
  `getPageList`) só se prova no Edge 30 Pro dele.

### 4. Verificação — compile-check + auditoria + teste JVM
- Compile-check (`~/workspace/.compile-check/check-tradutor.sh`):
  **EXIT=0, 66 ficheiros, 0 erros, 0 warnings** (64 na 1.0.7 +
  os 2 ficheiros novos não-Compose: `LockedChapterException.kt`
  e `WebViewCookieSync.kt`).
- Auditoria dos 4 padrões limpa (grep + leitura): nenhum `const
  val` novo (os existentes são literais); nenhum `launch` novo
  (os do ReaderScreen já têm o import); nenhum smart cast em
  propriedade delegada (os dois `by remember` do UnlockScreen só
  são lidos/atribuídos); nenhuma sobrecarga nova com mesma
  assinatura JVM.
- Prova da deteção (teste JVM `/tmp/locked-test/Test.kt`, contra
  as classes compiladas): **8/8** — a mensagem exata do print
  dele detetada; a mesma mensagem embrulhada no wrapper do
  adaptador detetada; na cadeia de causas detetada; a exceção
  tipada deteta-se e preserva a URL; erro de rede, 404 e outro
  IllegalStateException NÃO são confundidos com capítulo
  bloqueado. A sincronização de cookies em si não dá para provar
  na JVM (precisa do `CookieManager` do Android) — só no aparelho.

### 5. Como testar no Edge 30 Pro
1. Instalar o APK 1.0.8 (quando o agente principal publicar) e
   confirmar em Mais > Sobre que diz 1.0.8.
2. Abrir o capítulo bloqueado do Comikey — em vez do erro, tem
   de abrir a tela "Capítulo bloqueado" com a WebView da página
   do capítulo.
3. Desbloquear na página (login/verificação) e tocar em "Já
   desbloqueei — carregar capítulo" — o capítulo tem de carregar
   sozinho, sem tocar em "Tentar de novo".
4. Abrir um capítulo NÃO bloqueado (outra obra ou outro capítulo)
   — tem de abrir direto no leitor, sem WebView.
5. Se o capítulo continuar bloqueado depois do desbloqueio, tem
   de aparecer a mensagem em português claro ("continua
   bloqueado…"), não o erro cru nem a WebView em ciclo; tocar em
   "Tentar de novo" nessa tela volta a abrir o WebView.

### 6. Ficheiros da 1.0.8
- Criados: `data/mihon/LockedChapterException.kt`,
  `data/mihon/WebViewCookieSync.kt`,
  `ui/screens/UnlockScreen.kt`.
- Alterados: `app/build.gradle.kts` (1.0.8/vc9),
  `eu/kanade/tachiyomi/network/NetworkHelper.kt`
  (`addCookies()`), `data/mihon/MihonMangaSource.kt`
  (deteção do locked + `chapterUrlFor()`),
  `ui/viewmodel/ViewModels.kt` (`ReaderState.Locked`,
  `retryAfterUnlock()`, `findLockedChapter()`),
  `ui/screens/ReaderScreen.kt` (ramo Locked + retry com
  `resetUnlockAttempt`), `ui/screens/SettingsScreen.kt` +
  `ui/screens/MoreScreen.kt` (versão 1.0.8),
  `data/mihon/MihonRuntime.kt` (defaults 1.0.8/vc9),
  `README.md`, `docs/extensions-v1.md` (§10 nova),
  `STATUS.md` (esta secção).
- Fora do projeto (não publicado):
  `~/workspace/.compile-check/check-tradutor.sh` (cabeçalho
  1.0.7 → 1.0.8).

## 1.0.7 — tradução automática + deteção do idioma (28/12/2026)

Versão **1.0.7 / versionCode 8**. **NADA publicado no GitHub —
fix pronto localmente; a publicação fica para o agente
principal.** Otaku Life normal e Otaku Life Teste intocados.
Sem MangaDex e sem filtros — a 1.0.5 fica como está.

### 1. A causa real do "não traduzia" (print dele, 28/12 às 23:43)
- Print: leitor na obra "ST☆R: Strike it Rich", Cap. 1.1,
  página 2 de 23, com o banner "Página traduzida — toca num
  balão para ver o original" — mas TODOS os balões continuam em
  inglês e não há nenhuma caixa branca de tradução por cima.
- Causa real, provada no código (não era o OCR nem o modelo):
  o `TranslationUiState` era do CAPÍTULO TODO, não da página.
  O `translatePage()` punha `Done` para a página traduzida e
  nada repunha o estado ao mudar de página — por isso o banner
  "Página traduzida" de uma página ficava nas páginas seguintes,
  que nunca tinham sido traduzidas. A tradução era ainda manual
  (botão por página) e com a origem fixa em "en".
- Por isso o fix não é só "traduzir sozinho": o estado da
  tradução passou a ser POR PÁGINA (`onPageShown()` repõe o
  estado a cada página) e a tradução passou a ser automática ao
  abrir a página.

### 2. O que foi implementado
- **Deteção automática do idioma:** `MlKitTranslator.
  translatePageAuto()` — OCR latim primeiro; se encontrar pouco
  texto (< 20 caracteres — página em japonês/coreano/chinês, em
  que o latim só apanha as onomatopeias), tenta japonês, coreano
  e chinês e fica com o que encontrar mais texto. Depois deteta o
  idioma no texto com ML Kit Language Identification
  (`com.google.mlkit:language-id:17.0.6`, modelo bundled dentro
  do AAR, ~315 KB — funciona SEM internet, sem download). Sem
  deteção fiável, cai no idioma do reconhecedor que encontrou o
  texto (ex.: japonês). Nada disto existia: a origem era fixa
  em "en".
- **Tradução automática ao abrir a página:** `ReaderContent`
  chama `viewModel.onPageShown(url, pageIndex)` a cada mudança
  de página; se a página ainda não foi traduzida, traduz
  sozinha para PT-BR. O botão "Traduzir página" continua lá
  (e limpa a tradução se a página já estiver traduzida) e o
  toggle "Tradução" liga/desliga a camada — ao religar, retoma
  a tradução da página atual.
- **Modelo em falta baixa sozinho:** `translatePageAuto()`
  chama `ensureTranslateModel()` com o idioma DETETADO (antes
  era sempre en→pt); o progresso aparece em
  `TranslationUiState.Downloading` com a barra na página. Para
  o download aparecer de verdade, o `translationProgress` do
  `ModelDownloader` passa a começar em 1f ("sem download a
  decorrer") — o ViewModel recolhe o fluxo com `drop(1)` e só
  mostra "A baixar modelo…" quando o valor MUDA para 0f
  (StateFlow só emite mudanças; a começar em 0f, o download
  ficava invisível).
- **Erro honesto:** `translationErrorMessage()` — sem internet
  para baixar o modelo: "Sem internet para baixar o modelo de
  tradução. Liga o Wi-Fi ou os dados e tenta de novo."; idioma
  sem suporte: "Idioma sem suporte para tradução no aparelho.";
  o resto usa o erro original. A página NUNCA é marcada como
  traduzida quando nada foi traduzido.
- **Página já em português:** se o idioma detetado for "pt"
  (fontes PT-BR), não traduz — novo estado
  `TranslationUiState.SameLanguage`, "Esta página já está em
  português." (sem overlay por cima do texto original).
- **Sem texto:** continua `NoText`, "Sem texto detetado nesta
  página".
- **Proteções novas:** `translatingPages` (não traduz a mesma
  página 2x); se o capítulo mudar enquanto traduzia, o resultado
  NÃO é aplicado à página do capítulo novo (bug latente do
  `translatePage` antigo).

### 3. Verificação
- Compile-check local: **EXIT=0, 64 ficheiros, 0 erros,
  0 warnings** (`~/workspace/.compile-check/check-tradutor.sh`).
  O harness ganhou os jars reais do language-id 17.0.6 e do
  language-id-common 16.1.0 (AARs do Google Maven, extraídos
  para `deps-140/classes/`).
- Auditoria dos 4 padrões limpa: `const val` só literais (o novo
  é `MIN_LATIN_CHARS_FOR_AUTO_DETECT = 20`); sem smart cast em
  propriedade delegada; sem choque de assinatura JVM (o novo
  `translatePageAuto` não colide com `translatePage`); os
  `launch` têm o import `kotlinx.coroutines.launch` (ViewModels
  e ReaderScreen). Compose só é validado pelo GitHub Actions
  (tela do leitor: `LaunchedEffect(chapter.id, pageIndex)` +
  estado `SameLanguage`).
- Nada testado no aparelho — só o Actions valida o Compose e o
  runtime do ML Kit no Edge 30 Pro.

### 4. Teste no Edge 30 Pro (passo a passo)
1. Instalar a APK 1.0.7 e confirmar em Mais > Sobre que diz 1.0.7.
2. Abrir uma obra de extensão em INGLÊS (ex.: a do print,
   "ST☆R: Strike it Rich", Cap. 1.1) — a página 1 tem de
   aparecer traduzida em PT-BR SOZINHA, sem tocar no botão
   (pode aparecer "A baixar modelo de tradução…" na primeira
   vez, com a barra).
3. Tocar num balão — tem de mostrar o original em inglês.
4. Passar para a página 2 — tem de traduzir sozinha também
   (era o bug: na 1.0.6 o banner mentia aqui). O banner
   "Página traduzida" só aparece na página que foi mesmo
   traduzida.
5. Abrir uma obra de extensão em JAPONÊS, se houver — também
   tem de traduzir sozinha (OCR japonês + deteção).
6. Abrir uma obra de extensão em PORTUGUÊS (ex.: Argos Scan)
   — tem de dizer "Esta página já está em português.", sem
   overlay.
7. Desligar os dados/Wi-Fi e abrir uma página em inglês com o
   modelo ainda por baixar — tem de mostrar o erro de sem
   internet, NÃO o banner "Página traduzida".

### 5. Ficheiros da 1.0.7
- Alterados: `app/build.gradle.kts` (1.0.7/vc8 + dep
  `com.google.mlkit:language-id:17.0.6`),
  `data/translation/Translator.kt` (`translatePageAuto`,
  OCR multi-escrita, deteção do idioma, `translateLines`
  partilhado), `data/translation/ModelDownloader.kt`
  (progresso começa em 1f), `ui/viewmodel/ViewModels.kt`
  (`TranslationUiState.SameLanguage`, `translationErrorMessage`,
  `onPageShown`, `translatePage` automático, guardas),
  `ui/screens/ReaderScreen.kt` (gatilho automático por página,
  linha `SameLanguage`), `ui/screens/SettingsScreen.kt` +
  `ui/screens/MoreScreen.kt` (versão 1.0.7),
  `data/mihon/MihonRuntime.kt` (defaults 1.0.7/vc8),
  `README.md`, `STATUS.md` (esta secção).
- Fora do projeto (não publicado):
  `~/workspace/.compile-check/check-tradutor.sh` (cabeçalho
  1.0.6 → 1.0.7) e os jars do language-id em
  `~/workspace/.compile-check/deps-140/classes/`
  (`language-id-17.0.6-classes.jar`,
  `language-id-common-16.1.0-classes.jar`).

## 1.0.6 — libs do host para as extensões Mihon (28/12/2026)

Versão **1.0.6 / versionCode 7**. **NADA publicado no GitHub —
fix pronto localmente; a publicação fica para o agente
principal.** Otaku Life normal e Otaku Life Teste intocados.
Sem MangaDex e sem filtros — a 1.0.5 fica como está.

### 1. O bug da 1.0.5 (print do usuário, 28/12 às 21:38)
- Ao abrir os detalhes de uma obra do Comikey: "Não foi possível
  carregar os detalhes: Fonte Comikey (en): falha ao carregar
  detalhes (java.lang.NoClassDefFoundError: Failed resolution of:
  Lkotlinx/serialization/json/okio/OkioStreamsKt;)".
- A extensão carregava e aparecia nas listas, mas ao executar o
  código da fonte faltava uma classe que ela espera do host.
- Causa raiz: `kotlinx.serialization.json.okio.OkioStreamsKt`
  vive no artefacto separado `kotlinx-serialization-json-okio`
  (desde a 1.8.0) — o artefacto `kotlinx-serialization-json`
  normal NÃO o traz — e o host 1.0.5 não tinha esse artefacto.
  As extensões compilam contra estas libs com compileOnly (não
  vêm no dex delas) e esperam que o host as forneça, igual ao
  Mihon. O `ChildFirstClassLoader` já delegava `kotlinx.*` ao
  pai — mas o pai também não tinha a classe.

### 2. Prever em vez de corrigir um por um (pergunta dele)
- Em vez de corrigir só o OkioStreamsKt, o conjunto que o host
  fornece às extensões foi varrido de uma vez: os dex REAIS de 7
  extensões (Comikey 1.6.15, MangaDex 1.6.9, Argos Scan 1.6.30,
  HipercooL 1.6.67, Hunters Scans 1.6.81, Leitura Manga 1.6.4,
  Manga Flix 1.6.2, do repo keiyoushi) foram lidos classe a
  classe — referenciadas mas não definidas no dex, cruzadas com
  as classes que o host fornece. Resultado: a ÚNICA classe em
  falta nas 7 era o `OkioStreamsKt` (a varredura ampla, fora dos
  pacotes parent-first, só encontrou ainda o
  `dalvik.annotation.Signature`, que é metadado do dex e nunca é
  carregado em runtime). Prova em `/tmp/dexscan/scan.py`
  (script) e `/tmp/hostlibs-test/Test.kt` (teste JVM).
- Por isso o fix junta o artefacto em falta E, por prevenção
  igual ao Mihon, os outros dois do conjunto canónico do Mihon
  que nenhuma das 7 referencia hoje (protobuf e RxJava 1) — ver
  o registo abaixo.

### 3. Registo: libs que o host fornece às extensões
- `kotlinx-serialization-json 1.11.0` — já estava.
- `kotlinx-serialization-json-okio 1.11.0` — NOVO na 1.0.6, o
  fix do bug (traz `OkioStreamsKt`, `decodeFromBufferedSource`,
  `encodeToBufferedSink`).
- `kotlinx-serialization-protobuf 1.11.0` — NOVO na 1.0.6, por
  prevenção igual ao Mihon; nenhuma das 7 extensões varridas o
  referencia.
- `io.reactivex:rxjava 1.3.8` (pacote `rx.*`) — NOVO na 1.0.6,
  por prevenção igual ao Mihon; nenhuma das 7 extensões varridas
  o referencia (a lib 1.6 é suspend-first). NÃO é o RxJava 3
  (`io.reactivex.rxjava3`) — o Mihon também não o expõe.
- OkHttp 5.4.0 (+ brotli/zstd), Okio 3.18.1, Jsoup 1.18.3,
  kotlinx-coroutines 1.11.0, Injekt (fork null2264),
  androidx.preference 1.2.1 — já estavam.
- NÃO adicionados (verificado): Gson — não está no catálogo do
  Mihon e nenhuma das 7 extensões o referencia; xmlutil — o
  Mihon expõe-no, mas nenhuma das 7 extensões o referencia.
- Se uma fonte futura falhar com NoClassDefFoundError, a mensagem
  de erro já diz a classe em falta (`MihonExtensionLoader`
  mostra a causa raiz): é só ver a que artefacto ela pertence
  neste registo e juntá-la a `app/build.gradle.kts`.
- Delegação (`ChildFirstClassLoader`, sem mudança de lista na
  1.0.6 — já cobria tudo): `kotlin.*`, `kotlinx.*`, `okhttp3.*`,
  `okio.*`, `org.jsoup.*`, `rx.*`, `io.reactivex.*`,
  `eu.kanade.tachiyomi.*`, `uy.kohesive.injekt.*`,
  `com.squareup.zstd.*`, `org.brotli.*`, `com.google.gson.*`,
  `android.*`, `androidx.*`, `java.*`, `javax.*`, `org.json.*`.

### 4. Verificação
- Compile-check local: **EXIT=0, 64 ficheiros, 0 erros,
  0 warnings** (`~/workspace/.compile-check/check-tradutor.sh`).
- Prova JVM (`/tmp/hostlibs-test/Test.kt`, 4/4 PASS): o jar
  json-okio-jvm 1.11.0 contém o `OkioStreamsKt`; o jar json
  1.11.0 NÃO o contém (causa raiz); o `ChildFirstClassLoader`
  REAL (compilado pelo compile-check) delega a classe ao pai; um
  classloader-pai com o jar resolve a classe.
- Auditoria dos 4 padrões limpa: `const val` só literais (o único
  caso é `ACTION_EXTENSION_SOURCE = ExtensionManifest.…`, referência
  a outro const — pré-existente); sem smart cast em propriedade
  delegada; sem choque de assinatura JVM; o único `launch` sem
  import de coroutines é o `apkPicker.launch(...)`
  (ActivityResultLauncher, falso positivo já conhecido). Compose só
  é validado pelo GitHub Actions.

### 5. Teste no Edge 30 Pro (passo a passo)
1. Instalar a APK 1.0.6 e confirmar em Mais > Sobre que diz 1.0.6.
2. Abrir os detalhes de uma obra do Comikey — têm de carregar
   sem NoClassDefFoundError (o bug da 1.0.5).
3. Abrir os detalhes de uma obra de outra extensão (ex.: Argos
   Scan e Manga Flix) — também sem erro.
4. Ver capítulos e abrir uma página com tradução
   ("Traduzir página") numa obra de extensão.
5. Explorar/Buscar continuam a agregar as fontes ativas; sem
   MangaDex e sem filtros, como na 1.0.5.

### 6. Ficheiros da 1.0.6
- Alterados: `app/build.gradle.kts` (1.0.6/vc7 + 3 deps novas),
  `data/mihon/MihonRuntime.kt` (defaults 1.0.6/vc7),
  `data/mihon/ChildFirstClassLoader.kt` (só comentário: aponta
  para este registo), `README.md`, `docs/extensions-v1.md`,
  `STATUS.md` (esta secção).
- Fora do projeto (não publicado):
  `~/workspace/.compile-check/check-tradutor.sh` (cabeçalho
  1.0.5 → 1.0.6).
- Scripts de prova (não publicados): `/tmp/dexscan/scan.py` +
  7 APKs reais do keiyoushi; `/tmp/hostlibs-test/Test.kt`.

## 1.0.5 — sem MangaDex + todas as extensões, sem filtro nenhum (28/12/2026)

Versão **1.0.5 / versionCode 6**. **NADA publicado no GitHub —
fix pronto localmente; a publicação fica para o agente
principal.** Otaku Life normal e Otaku Life Teste intocados.

Decisão do usuário (28/12/2026 às 21:09, confirmada por ele):
desistir do MangaDex e aceitar TODAS as extensões Mihon
instaladas de uma vez, sem filtro nenhum, só para testar se
aparecem e funcionam.

### 1. MangaDex removido
- Removido: `data/api/MangaDexApi.kt` (apagado), a tela/rota
  "Resolver Cloudflare" (`ui/screens/CloudflareScreen.kt`,
  apagada; rota `cloudflare` e link em Mais removidos do
  `NavGraph`/`MoreScreen`), `data/cloudflare/CloudflareStore.kt`
  (apagado, pasta removida) e o carregamento do cookie no
  `MainActivity`. `Sources.mangaSources` ficou vazio — sem fonte
  embutida; `ExtensionRegistry.activeMangaSources()` agrega só as
  extensões ativas. `SourceId.MANGADEX` continua no enum só para
  favoritos antigos não quebrarem (details/páginas/leitor de texto
  dessas obras dão "Fonte removida").
- `ApiClient` continua (usado pelas extensões v1 e pelo índice de
  repo), mas sem deteção de HTML nem cookie Cloudflare.
- A tradução por IA (OCR + ML Kit) continua como está — funciona
  nas páginas das fontes de extensão.
- Explorar sem extensão ativa: os Populares e a busca vêm vazios e
  a tela mostra "Nenhuma fonte ativa — instala uma extensão em
  Mais > Extensões."

### 2. Todas as extensões, sem filtro nenhum
- Removido o bloqueio de extensões adultas em
  `MihonExtensionLoader` (nsfw=1 / contentWarning=2 carregam como
  as outras) e o filtro `nsfw != 1` no `MihonRepoIndex` (o índice
  passa a listar extensões nsfw também).
- Removidos os filtros de obra adulta: `MihonMangaSource`
  (contentRating Adults nas listas e nos detalhes),
  `GenericApiSource` (isAdult nas listas e nos detalhes) e
  `LibraryRepository` (filtro nas listas, throws em favoritos e
  detalhes). `Work.isAdult` continua no modelo só como campo, sem
  filtrar nada. Os toggles por extensão continuam (o usuário
  liga/desliga cada uma).

### 3. Verificação
- Compile-check local: **EXIT=0, 64 ficheiros, 0 erros,
  0 warnings** (`~/workspace/.compile-check/check-tradutor.sh`).
- Auditoria dos 4 padrões limpa: `const val` só literais (o único
  caso é `ACTION_EXTENSION_SOURCE = ExtensionManifest.…`, referência
  a outro const — pré-existente); sem smart cast em propriedade
  delegada; sem choque de assinatura JVM; o único `launch` sem
  import de coroutines é o `apkPicker.launch(...)`
  (ActivityResultLauncher, falso positivo já conhecido). Compose só
  é validado pelo GitHub Actions.

### 4. Teste no Edge 30 Pro (passo a passo)
1. Instalar a APK 1.0.5 e confirmar em Mais > Sobre que diz 1.0.5.
2. Mais > Extensões: Argos Scan, Comikey, MultiFontes, Manga Flix,
   Leitura Manga, Kagane, Hunters Scans e HipercooL têm de carregar
   SEM "Extensão adulta — bloqueada" (toggle ligado, sem
   "Não carregou").
3. Explorar: os Populares têm de trazer obras das extensões ativas.
4. Buscar: procurar um título PT-BR de uma das extensões — tem de
   trazer resultados.
5. Sem MangaDex em lado nenhum: sem linha "MangaDex" nas Extensões,
   sem "Resolver Cloudflare" em Mais.
6. Abrir uma obra de extensão, ver capítulos e ler uma página com
   tradução ("Traduzir página").

### 5. Ficheiros da 1.0.5
- Apagados: `data/api/MangaDexApi.kt`,
  `data/cloudflare/CloudflareStore.kt`,
  `ui/screens/CloudflareScreen.kt`.
- Alterados: `app/build.gradle.kts` (1.0.5/vc6),
  `data/api/Sources.kt` (sem embutida),
  `data/api/ApiClient.kt` (sem Cloudflare),
  `data/repo/LibraryRepository.kt` (só extensões, sem filtro),
  `data/extensions/ExtensionRegistry.kt` (sem builtInInfos),
  `data/extensions/MihonRepoIndex.kt` (sem filtro nsfw),
  `data/extensions/GenericApiSource.kt` (sem filtro adulto),
  `data/mihon/MihonExtensionLoader.kt` (sem bloqueio adulto),
  `data/mihon/MihonMangaSource.kt` (sem filtro adulto),
  `MainActivity.kt` (sem cookie), `ui/nav/NavGraph.kt` (sem rota),
  `ui/screens/MoreScreen.kt` (sem linha Cloudflare, Sobre 1.0.5),
  `ui/screens/ExploreScreen.kt` (estado vazio sem fontes),
  `ui/screens/ReaderScreen.kt` (MANGADEX sem leitor de texto),
  `ui/screens/SettingsScreen.kt` (Sobre 1.0.5),
  `README.md`, `docs/extensions-v1.md`, `STATUS.md` (esta secção).

## 1.0.4 — fix lib Mihon 1.6 rejeitada + instrução Cloudflare no erro genérico (28/12/2026)

Versão **1.0.4 / versionCode 5**. **NADA publicado no GitHub —
fix pronto localmente; a publicação fica para o agente
principal.** Otaku Life normal e Otaku Life Teste intocados.

### 1. Bug da 1.0.3 — "Lib 1.600000023841858 não suportada (só 1.6)"
- Achado do usuário testando a 1.0.3 no Edge 30 Pro (print 28/12 às
  19:36, tela Extensões): as extensões Mihon instaladas agora SÃO
  detetadas, mas TODAS falham com "Não carregou: Lib
  1.600000023841858 não suportada (só 1.6)" — Argos Scan 1.6.30,
  Comikey 1.6.15, MultiFontes 1.6.5.
- Causa: `MihonExtensionLoader` lia a lib com
  `meta.getFloat(...)` (float32) e convertia a Double para comparar
  com `1.6` (Double). 1.6 em float32 é 1.600000023841858 em Double,
  e a comparação exata falhava sempre.
- Fix (`data/mihon/MihonExtensionLoader.kt`): `SUPPORTED_LIB_VERSION`
  passou a `1.6f` (Float) e a comparação usa tolerância —
  `abs(lib - 1.6f) < 0.01f` aceita 1.6.x e recusa 1.5/1.7. O erro
  mostra "1.6", não o artefacto.
- Prova com teste JVM (`/tmp/libver-test/Test.kt`, kotlinc do
  harness): `1.6f.toDouble()` = 1.600000023841858; a comparação
  velha rejeita 1.6 (bug reproduzido); a nova aceita 1.6, 1.59 e
  1.61 e recusa 1.5, 1.7 e 2.0 — TODOS OK.
- Bloqueio de extensões adultas NÃO mexido: HipercooL e Hunters
  Scans continuam "Extensão adulta — bloqueada" (nada +18 no app,
  por decisão do usuário).

### 2. Erro da busca na 1.0.3 — instrução Cloudflare em falta
- O print dele (28/12 às 19:36) mostra: "A busca falhou: O
  servidor devolveu uma página HTML em vez de JSON em
  https://api.mangadex.org/manga?..." — SEM a instrução de ir em
  Mais > Resolver Cloudflare. Ou seja, esse HTML caiu no ramo
  genérico do `ApiClient.getJson` (a deteção de Cloudflare não o
  reconheceu), e a mensagem não dizia o que fazer.
- Fix (`data/api/ApiClient.kt`): a mensagem genérica de HTML em
  vez de JSON agora inclui a mesma instrução — "Vai em Mais >
  Resolver Cloudflare, resolve o desafio e tenta de novo. Se não
  resultar, tenta outra rede (Wi-Fi ou dados móveis)." O resolvedor
  em si não mudou nesta volta.

### 3. Verificação
- Compile-check local: **EXIT=0, 66 ficheiros, 0 erros,
  0 warnings** (`~/workspace/.compile-check/check-tradutor.sh`).
- Auditoria dos 4 padrões limpa: `const val` só literais; sem
  smart cast em propriedade delegada; sem choque de assinatura JVM;
  o único `launch` sem import de coroutines é o
  `apkPicker.launch(...)` (ActivityResultLauncher, falso positivo
  já conhecido). Compose só é validado pelo GitHub Actions.

### 4. Teste no Edge 30 Pro (passo a passo)
1. Instalar a APK 1.0.4 e confirmar em Mais > Sobre que diz 1.0.4.
2. Mais > Extensões: Argos Scan, Comikey e MultiFontes têm de
   aparecer SEM o erro da lib — com as fontes carregadas (toggle
   ligado, sem "Não carregou").
3. Explorar/Buscar: as fontes Mihon entram na busca — procurar um
   título que só existe numa delas (ex.: obra PT-BR no Argos Scan)
   tem de trazer resultados.
4. HipercooL e Hunters Scans continuam "Extensão adulta —
   bloqueada" (esperado).
5. Explorar > busca "one": se a rede ainda devolver HTML, o erro
   agora traz a instrução "Vai em Mais > Resolver Cloudflare".

### 5. Ficheiros da 1.0.4
- Alterados: `app/build.gradle.kts` (1.0.4/vc5),
  `data/mihon/MihonExtensionLoader.kt` (comparação da lib),
  `data/api/ApiClient.kt` (instrução no erro genérico),
  `STATUS.md` (esta secção).

## 1.0.3 — compileSdk 36 + Cloudflare do MangaDex + repo .pb (28/12/2026)

Versão **1.0.3 / versionCode 4**. **NADA publicado no GitHub —
fix pronto localmente; a publicação fica para o agente
principal.** Otaku Life normal e Otaku Life Teste intocados.

### 1. Build #4 falhou — OkHttp 5.4.0 exige compileSdk 36
- Falha lida no log do GitHub Actions (run nº 4, commit ff60915):
  a dependência nova OkHttp 5.4.0, trazida pelo runtime das
  extensões Mihon (1.0.2), exige compileSdk 36 — o projeto estava
  no 35. O build parou nessa verificação, antes de compilar o
  código. Não é erro no código da 1.0.2.
- Fix: `compileSdk = 36` e `buildToolsVersion = "36.0.0"` em
  `app/build.gradle.kts` (targetSdk fica 35, minSdk 26); o
  workflow instala `"platforms;android-36"` e
  `"build-tools;36.0.0"` no sdkmanager
  (`.github/workflows/build-apk.yml`). Versão 1.0.3 / versionCode 4
  — a 1.0.2 nunca gerou APK, mas o número já foi publicado no
  GitHub, por isso não se reutiliza.
- Risco honesto: o AGP ficou no 8.9.2, que foi testado até à API
  35 — o AGP deve aceitar o 36 com aviso, mas só o Actions
  valida. Se o Actions recusar o AGP, o fallback é subir o AGP
  para 8.10+ (Gradle 8.14 já serve). Nada mais precisou de mudar
  para o 36 (sem APIs novas usadas).
- **Build #6 falhou (run nº 6, commit 9c90804):** erro Kotlin em
  `SChapter.kt:125` — o `Instant` do `kotlin.time` é experimental
  no Kotlin 2.2.21 e falta o opt-in. Fix: `@file:OptIn(ExperimentalTime::class)`
  no topo de `SChapter.kt` (antes do package). Compile-check local
  EXIT=0, 0 erros. Não muda a versão: continua 1.0.3/vc4.
- **Build #7 falhou (run nº 7, commit 570fad9):** o opt-in
  funcionou e a compilação Kotlin passou; quebrou depois, no
  empacotamento — ficheiro duplicado
  `META-INF/versions/9/OSGI-INF/MANIFEST.MF` (okhttp-brotli 5.4.0
  e jspecify 1.0.0). Fix: `packaging.resources.excludes` em
  `app/build.gradle.kts` (só metadado OSGi, sem uso em runtime).
  Compile-check local EXIT=0. Continua 1.0.3/vc4.

### 2. Cloudflare do MangaDex na rede dele — o que acontece e o fix
- Achado novo do usuário testando a 1.0.1 no Edge 30 Pro (prints
  de 28/12 às 17:55): Populares E busca "one" agora mostram o erro
  de verdade (a 1.0.1 funcionou nisso): "Unexpected JSON token at
  offset 0: Expected start of the object '{', but had '<' instead
  — JSON input: <!doctype html> <html lang="en..."". Ou seja, no
  celular dele (Vivo LTE) o api.mangadex.org devolve a página HTML
  do desafio do Cloudflare em vez de JSON. A API responde JSON
  normal ao vivo daqui — é bloqueio por IP/rede dele, não erro no
  app.
- Mitigação nesta 1.0.3 (estilo Mihon/Komikku, sem proxy inventado
  — não há rota alternativa oficial para a API do MangaDex; o único
  endereço é api.mangadex.org):
  - `data/api/ApiClient.kt` — o `getJson` deteta HTML em vez de
    JSON e lança `CloudflareBlockedException` com a instrução
    ("Vai em Mais > Resolver Cloudflare...") em vez do erro cru de
    parse; HTML sem marca de Cloudflare dá
    `IllegalStateException` com a URL. O `getText` (usado pelas
    fontes de extensão, que fazem scraping de HTML) não muda.
  - `data/cloudflare/CloudflareStore.kt` (novo) — `CloudflareCookies`
    (cookie em memória para o ApiClient, sem Context) +
    `CloudflareStore` (DataStore "cloudflare") + deteção pura
    (`isHtml`/`isCloudflareHtml`/`extractCfClearance`).
  - `ui/screens/CloudflareScreen.kt` (novo) + rota `cloudflare` +
    linha em Mais ("Resolver Cloudflare"): WebView a abrir o
    mangadex.org com o mesmo User-Agent do ApiClient; quando o
    desafio é resolvido, o cookie `cf_clearance` é guardado e o
    ApiClient passa a enviá-lo nos pedidos ao mangadex.org.
    Botão "Abrir a API" carrega o endpoint da API na mesma
    WebView, para o caso de o desafio só aparecer lá. Botão
    "Verificar" relê os cookies; "Concluir" só ativa depois de
    resolvido.
  - `MainActivity.kt` — carrega o cookie guardado no arranque
    (`CloudflareStore.load()`; o `currentCookie()` não servia —
    o coletor ainda não tinha corrido nessa altura).
- Limites honestos: o cookie expira (horas/dias) e o desafio pode
  voltar; se o desafio for um captcha que a WebView não resolve,
  só resta trocar de rede (Wi-Fi/dados). O `CloudflareInterceptor`
  do cliente das fontes Mihon continua pass-through — o resolvedor
  é da app, não das fontes.
- Prova da deteção (teste JVM `/tmp/cf-test/Test.kt`, contra as
  classes compiladas): 10/10 — HTML de desafio detetado como
  Cloudflare, JSON normal não é HTML, 404 genérico é HTML mas não
  é Cloudflare, extração do cf_clearance (com/sem/ null/vazio).

### 3. Repositório Mihon — o .pb nunca é lido como JSON
- A 1.0.1 tentou ler o index.pb binário como JSON ("Expected
  start of the array '[', but had '\"'...") e o repo vinha vazio.
  A 1.0.2 já lia index.json — nesta 1.0.3 o `.pb` saiu também dos
  candidatos (`MihonRepoIndex.normalizeIndexUrls`): para a URL do
  usuário só restam `index.min.json` e `index.json`. Se um repo só
  tiver .pb, o índice não é suportado (a UI mostra o erro).
- Confirmado ao vivo (28/12/2026): o `index.json` do keiyoushi
  existe e tem o formato `{extensionList: {extensions: [{name,
  packageName, resources: {apkUrl}, extensionLib, versionCode
  (string), versionName, contentWarning, sources: [{id (string),
  name, language, homeUrl}]}]}}` — bate com o parser da 1.0.2.
  Prova local (`/tmp/cf-test/TestPb.kt`, contra as classes
  compiladas): candidatos sem .pb, index.json primeiro a seguir
  ao min.json, e parse de uma entrada keiyoushi devolve
  nome/pacote/apkUrl certos. (A 1ª corrida do teste falhou por
  falta do jar de runtime do kotlinx-serialization no classpath
  do teste — não era o código.)

### 4. Extensões Mihon instaladas — QUERY_ALL_PACKAGES mantida
- Confirmado nesta 1.0.3: o `AndroidManifest.xml` continua com
  `android.permission.QUERY_ALL_PACKAGES` (adicionada na 1.0.2, com
  a justificação no comentário — o app distribui-se por APK no
  GitHub, não pela Play Store) e a descoberta
  (`MihonExtensionDiscovery.discoverInstalled`, por
  `getInstalledPackages` + feature `tachiyomi.extension` e
  prefixo de pacote) não mudou. A 1.0.1 dizia "Nenhuma extensão
  Mihon detetada" porque não tinha a permissão. Nada a corrigir
  aqui — só a confirmação pedida.

### 5. Verificação — compile-check + auditoria + testes JVM
- Compile-check (`~/workspace/.compile-check/check-tradutor.sh`):
  **EXIT=0, 66 ficheiros, 0 erros, 0 warnings.** O harness mantém
  o android-35.jar como stub (a VM não baixa o android-36.jar):
  o kotlinc não impõe compileSdk — só o AGP o faz — por isso o
  check continua a validar o código; o compileSdk 36 só é validado
  pelo GitHub Actions. A tela CloudflareScreen e o NavGraph são
  Compose e também só são validados pelo Actions, como sempre.
- Auditoria dos 4 padrões limpa (grep + leitura): `const val` só
  literais (o `ACTION_EXTENSION_SOURCE` referencia outro const —
  permitido); sem smart cast em propriedade delegada (`headers`/
  `client` `by lazy` nunca sofrem smart cast); nenhuma sobrecarga
  com mesma assinatura JVM; todos os `launch` de coroutine têm o
  import `kotlinx.coroutines.launch` — o único `launch` sem ele é
  o `apkPicker.launch(...)` da ExtensionsScreen (ActivityResult-
  Launcher, não é coroutine), já documentado na 1.0.2.
- Testes JVM: deteção Cloudflare 10/10 e repo .pb/index.json
  3/3 (ver secções 2 e 3).

### 6. Como testar no Edge 30 Pro
1. Instalar o APK 1.0.3 (quando o agente principal publicar).
2. Explorar > Populares e buscar "one": se a rede dele continuar
   bloqueada, agora aparece o erro do Cloudflare com a instrução
   em vez do erro de parse — é o comportamento esperado até
   resolver.
3. Mais > Resolver Cloudflare: abre o mangadex.org; se aparecer o
   desafio ("Verify you are human"), resolver; tocar "Verificar"
   — tem de mostrar "Resolvido!" e ativar "Concluir". Voltar e
   tentar os Populares outra vez — têm de aparecer.
4. Se o desafio não resolver ou o cookie expirar, tentar outra
   rede (Wi-Fi/dados) e mandar o que aparece.
5. Extensões > repositório keiyoushi: a lista de extensões tem de
   aparecer (index.json); instalar uma extensão Mihon e confirmar
   que aparece em "Instaladas" com o selo Mihon (QUERY_ALL_PACKAGES).
6. Confirmar que a tela "Sobre" diz 1.0.3.

### 7. Ficheiros da 1.0.3
- Criados: `data/cloudflare/CloudflareStore.kt`,
  `ui/screens/CloudflareScreen.kt`.
- Alterados: `app/build.gradle.kts` (compileSdk 36, buildTools
  36.0.0, 1.0.3/vc4), `.github/workflows/build-apk.yml`
  (platforms;android-36 + build-tools;36.0.0),
  `data/api/ApiClient.kt` (deteção de HTML no getJson + Cookie
  cf_clearance), `data/extensions/MihonRepoIndex.kt` (.pb fora
  dos candidatos), `data/mihon/MihonRuntime.kt` (versão por
  omissão 1.0.3/vc4), `MainActivity.kt` (carrega o cookie no
  arranque), `ui/nav/NavGraph.kt` (rota `cloudflare`),
  `ui/screens/MoreScreen.kt` (linha Resolver Cloudflare + Sobre
  1.0.3), `ui/screens/SettingsScreen.kt` (Sobre 1.0.3),
  `ui/theme/CoverPalette.kt` (comentário compileSdk 36),
  `docs/extensions-v1.md` (nota do resolvedor),
  `~/workspace/.compile-check/check-tradutor.sh` (cabeçalho 1.0.3
  + nota do android-35.jar), este STATUS.md.
- Não alterado: `AndroidManifest.xml` (QUERY_ALL_PACKAGES já lá
  estava desde a 1.0.2).

## 1.0.2 — Execução de extensões Mihon/Komikku (28/12/2026)

Versão **1.0.2 / versionCode 3**. **NADA publicado no GitHub —
runtime pronto localmente; a publicação fica para o agente
principal.** Otaku Life normal e Otaku Life Teste intocados.

### 1. Pedido do usuário
Em 28/12/2026 às 16:30: "você não pode comer que funciona então
porque meio que eu já tenho as extensões instaladas então se ele
ganhasse suporte pra funcionar nesse estilo igual ele também aí
daria pra só ele reutilizar as extensões que já estão instaladas".
Ou seja: o app tem de falar a língua do Mihon e carregar as
fontes das extensões já instaladas no celular dele, não só
listar/instalar APKs. A 1.0.1 só listava o repo e instalava o APK;
as instaladas apareciam como "execução não suportada".

### 2. O que foi feito — runtime mínimo da ABI Tachiyomi (lib 1.6)
- Pesquisa (código real lido, não só docs): `ExtensionLoader`
  do Mihon (521 linhas), `KeiSource` do keiyoushi (581 linhas —
  a classe base atual das extensões, que estende `HttpSource`),
  os stubs 1.6 do keiyoushi (28 ficheiros), `LibConversions`
  (275 linhas) e `AppSupport` (46 linhas), e inspeção do APK/JAR
  real da extensão MangaDex 1.6.9 (1838 extensões no índice).
  Descobertas que mandaram no desenho: as extensões atuais usam
  `KeiSource` (entrada fixa `keiyoushi.source.Generated`); o
  `init` do KeiSource substitui por reflexão o campo
  `headers$delegate` do `HttpSource` (por isso o `headers` do
  host TEM de ser `by lazy`); o `client` do KeiSource EXIGE os
  interceptores `UncaughtExceptionInterceptor`,
  `UserAgentInterceptor` e `CloudflareInterceptor` e PROÍBE
  `IgnoreGzipInterceptor`/`BrotliInterceptor`; o keiyoushi
  compila contra OkHttp **5.4.0** (não 5.5.1) e o Injekt é o fork
  `com.github.null2264.injekt:injekt-core:4135455a2a` (JitPack —
  o `injekt-api:1.0.0` do Maven Central não existe).
- API host (`app/src/main/kotlin/eu/kanade/tachiyomi/`):
  `Source`/`CatalogueSource`/`ConfigurableSource`/`SourceFactory`/
  `UnmeteredSource`, `source/online/HttpSource.kt` (`headers`
  `open` + `by lazy`, `network` por getter, `client` por omissão
  = `network.client`), modelos `SManga`/`SChapter`/`Page`/
  `MangasPage`/`SMangaUpdate`/`UpdateStrategy`/`Filter`/
  `FilterList`, `network/NetworkHelper.kt` (OkHttp 5.4.0, os 3
  interceptores obrigatórios, CookieJar em memória, cache 32 MB)
  + `HttpException` + os 3 interceptores, `AppInfo.kt`. Sem
  RxJava: o stub 1.6 já é suspend-first; extensões pré-1.6
  ficam sem suporte, igual ao Mihon atual.
- Runtime (`data/mihon/`): `ChildFirstClassLoader.kt` (subclasse
  de `PathClassLoader` — funciona no minSdk 26; o
  `DelegateLastClassLoader` do Mihon exige API 27 — whitelist
  parent-first: `java.`, `kotlin.`, `android.`, `androidx.`,
  `org.json.`, `org.jsoup.`, `okhttp3.`, `okio.`, `eu.kanade.`,
  `uy.kohesive.injekt.`, `com.squareup.zstd.`, `org.brotli.`,
  `com.google.gson.`); `MihonRuntime.kt` (init idempotente:
  regista `Application`, `Json { ignoreUnknownKeys = true;
  explicitNulls = false }` e `NetworkHelper` no Injekt);
  `MihonExtensionLoader.kt` (descoberta por `reqFeatures` +
  fallback por prefixo de pacote, lib 1.6, assinaturas SHA-256,
  nsfw, instanciação `Source`/`SourceFactory`, erro por pacote
  isolado); `MihonMangaSource.kt` (adaptador Source →
  `MangaSource`; id de fonte `mihon:<pacote>:<id>`; Work.id
  `<extensão>::<url remota>`; `pageHeaders()` com os headers da
  fonte; filtro adulto por obra).
- Integração: `ExtensionRegistry` reescrito (mapa de fontes;
  `sourceForExtensionId`/`sourceForWork`/`sourceForChapter`;
  `refresh()` carrega v1 + Mihon; `extensionInfos()` inclui os
  pacotes Mihon com manifesto sintético e erro/contagem);
  `MihonRepoIndex.kt` lê `index.min.json` E `index.json` (o repo
  real do keiyoushi é `index.json`, com estrutura
  `{extensionList: {extensions: [...]}}` — na 1.0.1 o repo dele
  vinha sempre vazio por causa disto); `Sources.kt` ganha
  `MangaSource.pageHeaders(chapter)`; o `ReaderScreen` passa os
  headers da fonte ao Coil (sem eles, sites que exigem Referer
  devolvem 403); a tela de Extensões mostra as Mihon na lista
  "Instaladas" com toggle e diálogo de confiança próprio
  ("executa código no aparelho, como no Mihon/Komikku"), e mostra
  "Não carregou: <motivo>" em vermelho ou "N fonte(s) ativa(s)".
- Dependências (`app/build.gradle.kts`, `settings.gradle.kts`):
  OkHttp 5.4.0 + `okhttp-brotli`/`okhttp-zstd` 5.4.0, Jsoup
  1.18.3, `injekt-core` fork (JitPack), `androidx.preference`
  1.2.1, coroutines 1.11.0. Manifest: `QUERY_ALL_PACKAGES` —
  justificação no comentário: o usuário pediu reutilizar as
  extensões já instaladas; sem ela, no Android 11+ o
  `getInstalledPackages` esconde pacotes; o app só usa a lista
  para encontrar pacotes de extensão que o usuário ativar;
  distribui-se por APK no GitHub, não pela Play Store.

### 3. Segurança honesta (o mesmo que Mihon/Komikku fazem)
- Só carrega APKs de extensões que o usuário instalou E ativou
  com o diálogo de confiança; APKs sem assinatura não carregam;
  extensões adultas (`nsfw=1` ou `contentWarning=2`) não
  carregam; MIXED (ex.: o próprio MangaDex) carrega, com filtro
  por obra (`contentRating == Adults` descartado no adaptador).
- Não executa nada que o usuário não tenha instalado. O código
  da extensão corre dentro do processo do app, como no Mihon —
  sem sandbox. Isto está documentado aqui e no
  `docs/extensions-v1.md`, não escondido.
- Sem extensões privadas (`.ext` em `filesDir`); sem Gson.

### 4. Verificação — compile-check + teste de ligação real
- Compile-check (`~/workspace/.compile-check/check-tradutor.sh`):
  **EXIT=0, 65 ficheiros, 0 erros, 0 warnings.** Dois erros
  intermédios corrigidos: `getClassLoadingLock` não existe no
  stub do android.jar (trocado por `synchronized(this)` com
  comentário) e `Headers.toMap()` não existe no OkHttp 5.4.0
  (é `toMultimap()` — o `toMap()` da stdlib sobre o Iterable
  de pares é que causava o erro). O contador "erros: 0" do
  script continua enganador (o grep `^e: ` nunca casa com o
  formato do kotlinc) — o EXIT code é o sinal real.
- Auditoria dos 4 padrões: `const val` só literais; nenhum
  smart cast em propriedade delegada (`headers`/`client` `by
  lazy` nunca sofrem smart cast); nenhuma sobrecarga com mesma
  assinatura JVM; o único `launch` sem import de coroutines é
  `apkPicker.launch(...)` (ActivityResultLauncher, não é
  coroutine).
- **Teste de ligação JVM** (`/tmp/mihon-probe/LinkTest.kt`,
  com o dex REAL do MangaDex 1.6.9): **todos os checks
  passaram.** 29 checks de reflexão (campo `headers$delegate`,
  todos os membros 1.7 que o `AppSupport` verifica — `getAltTitles`,
  `getReadingMode`, `getBanner`, `getTrackers`, `getContentRating`,
  `getRating`, `getStats`, `getExternalLinks`, `getExtraInfo`,
  `getLanguage`, `getOriginalLanguage`, `setGenres(List)`, campo
  estático `DROPPED`, `getThumbnail`/`getNumber`/`getVolume`/
  `getLanguage`/`getContentAccess`/`getNote`/`getStats`/
  `getHasMusic` + `setScanlators(List)` no SChapter,
  `getMusicKey` na Page, construtor Page 4-arg, construtor
  SMangaUpdate (Function1 x3), `SManga.create()`/`SChapter.create()`);
  `Generated.createSources()` devolveu **62 fontes** (a `en`
  id 2499283573021220255); o `client` do KeiSource construiu-se
  com os 3 interceptores obrigatórios + `CompressionInterceptor`;
  `headers` com Referer `https://mangadex.org/`; `getMangaUrl`/
  `getChapterUrl`/`getHomeUrl`/`imageRequestFor` ok. O
  `getFilterList` do MangaDex só falha no stub Android da JVM
  (o `getSharedPreferences` do stub lança "Stub!" — no aparelho
  real funciona). Para o teste, o `NetworkHelper` aceita
  `Context?` (a assinatura JVM é igual, o dex não nota).

### 5. O que funciona e o que NÃO funciona nesta 1.0.2
- Funciona: carregar fontes de extensões Mihon/Komikku lib 1.6
  já instaladas (ex.: MangaDex em inglês); Populares, busca,
  detalhes, capítulos e páginas dessas fontes; headers da fonte
  nas imagens; toggle por extensão; repo Mihon com `index.json`
  real (lista e instala APK).
- Não funciona (honesto): fontes de anime por extensão; tela de
  configurações da fonte (`ConfigurableSource` usa os valores
  por omissão — a extensão pode não respeitar os filtros
  guardados no Mihon); `CloudflareInterceptor` é pass-through
  (sites com challenge dão 403); extensões pré-1.6 (RxJava);
  extensões privadas (`.ext`); filtro de idioma — extensões
  multi-idioma (MangaDex, 66 fontes) carregam TODAS as fontes e
  o mesmo título pode repetir-se na busca (follow-up);
  `getFilterList` com `supportsFilterFetching` não testado ao
  vivo (o cache de filtros usa `cacheDir/source_<id>/`); só a
  1ª página nas listas (`FIRST_PAGE = 1`).
- **Não testado no aparelho ainda** — tudo acima é verificação
  local (compile-check + dex real na JVM). O teste no Edge 30
  Pro é o passo seguinte (ver secção 6).

### 6. Como testar no Edge 30 Pro
1. Instalar o APK 1.0.2 (quando o agente principal publicar).
2. Confirmar que já tens uma extensão Mihon/Komikku instalada
   (ex.: MangaDex) — se não tiveres, instalar pelo repo
   keiyoushi na tela de Extensões.
3. Abrir a tela de Extensões: a extensão Mihon aparece na lista
   "Instaladas" com o selo Mihon. Ativar (aparece o diálogo de
   confiança — "executa código no aparelho, como no
   Mihon/Komikku") e confirmar que mostra "N fonte(s) ativa(s)"
   (o MangaDex mostra 66).
4. Explorar > Populares e buscar "one": os resultados da
   extensão aparecem junto aos do MangaDex embutido (o mesmo
   título pode aparecer duas vezes — limitação conhecida, ver
   secção 5).
5. Abrir uma obra da extensão, ver detalhes e capítulos, abrir
   um capítulo e confirmar que as páginas carregam (headers com
   Referer).
6. Se uma extensão mostrar "Não carregou: <motivo>", a app não
   quebra — as outras fontes continuam. Mandar o motivo.
7. Desativar a extensão na tela: a fonte some da busca.

### 7. Ficheiros da 1.0.2
- Criados (`eu/kanade/tachiyomi/`): `source/model/SManga.kt`,
  `SChapter.kt`, `Page.kt`, `MangasPage.kt`, `SMangaUpdate.kt`,
  `UpdateStrategy.kt`, `Filter.kt`, `FilterList.kt`,
  `source/Source.kt`, `CatalogueSource.kt`,
  `ConfigurableSource.kt`, `SourceFactory.kt`,
  `UnmeteredSource.kt`, `source/online/HttpSource.kt`,
  `network/NetworkHelper.kt`, `network/HttpException.kt`,
  `network/interceptor/UncaughtExceptionInterceptor.kt`,
  `UserAgentInterceptor.kt`, `CloudflareInterceptor.kt`,
  `AppInfo.kt`.
- Criados (`data/mihon/`): `ChildFirstClassLoader.kt`,
  `MihonRuntime.kt`, `MihonExtensionLoader.kt`,
  `MihonMangaSource.kt`.
- Alterados: `data/api/Sources.kt` (`pageHeaders`),
  `data/extensions/ExtensionInfo.kt` (`mihonError`,
  `mihonSourceCount`), `ExtensionManifest.kt` (`TYPE_MIHON`),
  `ExtensionRegistry.kt` (reescrito), `MihonRepoIndex.kt`
  (`index.json` + `index.min.json`), `ui/screens/ReaderScreen.kt`
  (headers no Coil), `ui/screens/ExtensionsScreen.kt` (Mihon na
  lista Instaladas + diálogo de confiança),
  `AndroidManifest.xml` (`QUERY_ALL_PACKAGES`),
  `app/build.gradle.kts` (1.0.2 / versionCode 3 + deps),
  `settings.gradle.kts` (JitPack),
  `~/workspace/.compile-check/check-tradutor.sh` (deps-mihon
  primeiro, fontes `eu/`).
- Docs: este STATUS.md (secção 1.0.2) e
  `docs/extensions-v1.md` (secções 6–7 reescritas).

## 1.0.1 — Fix da busca/Populares vazios + repositório Mihon/Komikku (28/12/2026)

Versão **1.0.1 / versionCode 2**. **NADA publicado no GitHub —
fix pronto localmente; a publicação fica para o agente
principal.** Otaku Life normal e Otaku Life Teste intocados.

### 1. Bug da busca/Populares vazios — causa encontrada (com prova)
- Sintoma do usuário (28/12/2026, prints): Explorar > buscar
  "one" mostra "Nada encontrado para \"one\""; com a busca limpa,
  os Populares também ficam vazios. A API devolve resultados ao
  vivo (o agente principal verificou o GET com `title=one`).
- Causa real: o parse da resposta do MangaDex. Os DTOs declaravam
  `title`, `description`, `status` (e o `name` das tags) como
  não-anuláveis, mas a API devolve `null` explícito nesses campos
  (o esquema marca-os como anuláveis). No kotlinx.serialization,
  um `null` explícito num campo não-anulável falha o parse da
  LISTA TODA — e bastava UM item mau entre os 20 para a busca e
  os Populares virem vazios. Prova local (teste com kotlinc +
  serialization 1.6.2, `/tmp/deser-test/Test.kt`): baseline OK;
  `status: null` → FAIL ("Expected string literal but 'null'
  literal was found at path: $.data[0].attributes.status");
  `description: null` → FAIL; `title: null` → FAIL; nome da tag
  `null` → FAIL; e "um item mau mata a lista" confirmado (o 2º
  item com `status: null` falha a lista toda).
- Agravante: o `aggregateManga` do `LibraryRepository` fazia
  try/catch POR FONTE com `getOrDefault(emptyList())` — o erro
  de parse era engolido e a UI mostrava "Nada encontrado" em vez
  do erro real. E o `ExploreViewModel.setQuery()` disparava uma
  busca por tecla, sem debounce nem cancelamento — corridas
  podiam trocar o resultado final.
- Fix (`data/api/MangaDexApi.kt`): campos anuláveis com default
  (`title`/`description`/`status`/`name` da tag passam a
  `Map?`/`String?` com null tratado como vazio; título sem texto
  cai para o id); e a lista e o feed passam a ser decodificados
  item a item (`List<JsonElement>` + `decodeFromJsonElement` com
  serializer explícito + `runCatching` por item — um item mau é
  descartado, não mata a lista). Prova local do fix
  (`/tmp/deser-test/Test2.kt`): todos os variantes passam —
  `status: null`, `description: null`, `title: null`, nome da tag
  `null`, lista mista (2 itens mantidos) e todos os campos null
  (título cai para o id). Detalhe: o `decodeFromJsonElement`
  reified NÃO compila dentro do lambda do `runCatching` — usa-se
  o serializer explícito (`MangaDto.serializer()`).
- Fix (`data/repo/LibraryRepository.kt`): a fonte EMBUTIDA
  (MangaDex) NÃO tem mais o erro engolido — se ela falhar, a
  exceção sobe e a UI mostra o erro real com "Tentar de novo"
  (a tela já tinha o estado de erro com retry; só nunca chegava
  lá). Só as EXTENSÕES mantêm o try/catch por fonte.
- Fix (`ui/viewmodel/ViewModels.kt` — `ExploreViewModel`):
  debounce de 400 ms (`SEARCH_DEBOUNCE_MS`) e cancelamento da
  busca anterior (`searchJob: Job?`); `CancellationException`
  volta a ser lançada, não vira erro na tela. O retry do botão
  continua sem debounce.
- Mitigação (`data/api/ApiClient.kt`): erro transitório (429,
  5xx, falha de rede) tem UMA repetição após 1 s; 403 do
  Cloudflare e outros 4xx não repetem.
- O que NÃO foi a causa: a URL da busca estava certa e a API
  responde ok; o filtro `isAdult`, a dedup por workKey e o
  `preferredTitle` não descartam resultados (verificado por
  leitura — `isAdult=false` sempre no MangaDex, dedup por chave
  única, título cai para o id quando não há "en").

### 2. Repositório Mihon/Komikku — lista e instala, sem executar
- Pedido dele em 28/12/2026: fazer o repositório do Komikku
  funcionar no app. Ele já tinha adicionado o repo do keiyoushi
  (`https://github.com/keiyoushi/extensions/raw/repo/index.pb`).
- O que funciona nesta 1.0.1:
  - `data/extensions/MihonRepoIndex.kt`: normaliza a URL colada
    (`github.com/.../raw` e `/blob` → `raw.githubusercontent.com`;
    `index.pb` → `index.min.json`; raiz do repo → tenta
    `/index.min.json` e `/repo/index.min.json`) e lê o
    `index.min.json` (array: name, pkg, apk, lang, code, version,
    nsfw, sources[]); resolve a URL do APK contra a pasta do
    índice; filtra `nsfw=1`.
  - `data/extensions/MihonRepoInstaller.kt`: baixa o APK para o
    cache (`mihon-extensions/`) e abre o instalador do sistema
    com Uri `content://` via FileProvider (declarado no
    `AndroidManifest.xml` + `res/xml/file_paths.xml`; o usuário
    confirma a instalação no sistema).
  - `data/extensions/MihonExtensionDiscovery.kt`: lista as
    extensões Mihon/Komikku instaladas (pacotes
    `eu.kanade.tachiyomi.extension.*`) com nome, pacote e versão.
  - Tela de Extensões: secção "Extensões do repositório
    (Mihon/Komikku)" com botão Instalar ("A baixar…" enquanto
    baixa; "Instalada" quando o pacote já está instalado) e
    secção "Extensões Mihon instaladas".
  - `ExtensionsViewModel`: lê os índices no `refresh()` (um repo
    mau não quebra a tela — o erro fica no `repoIndexError`) e
    `installMihon(entry)`.
- O que NÃO funciona (honesto): executar as fontes das extensões
  Mihon/Komikku. O formato Mihon mete o código da fonte dentro do
  APK (classe fonte por DexClassLoader, API Tachiyomi/Mihon com
  OkHttp/RxJava/Jsoup) — carregar isso exigiria um runtime com a
  ABI do Tachiyomi mais RxJava e Jsoup, e executar código de
  terceiros sem sandbox. Nada disso existe neste app: as
  extensões instaladas aparecem como "execução não suportada" e
  não entram na Buscar/Biblioteca. Falta para isso: runtime
  mínimo da ABI Tachiyomi (stubs `Source`/`HttpSource`, RxJava,
  Jsoup), DexClassLoader com verificação de assinatura, e teste
  ao vivo com extensões reais.
- Descoberta limitada: no Android 11+, sem `QUERY_ALL_PACKAGES`
  (que este app NÃO pede), o `getInstalledPackages` pode não ver
  extensões instaladas — a lista pode vir incompleta. Decisão por
  tomar com o usuário antes de pedir essa permissão.
- Sistema v1 próprio e MangaDex embutido intocados no
  comportamento (só o erro da embutida passou a subir — ver
  secção 1). Contrato atualizado em `docs/extensions-v1.md`
  (secção 6).

### Verificação (28/12/2026)
- **Compile-check local: EXIT=0, 0 erros** (`~/workspace/.compile-check/check-tradutor.sh`,
  41 ficheiros não-Compose). O harness ganhou o
  `androidx.core:core:1.16.0` (AAR do Google Maven, classes.jar
  extraído para `out-tradutor/jars/core/`) porque o
  `MihonRepoInstaller` usa o FileProvider — sem ele o check
  falhava com `unresolved reference 'FileProvider'`. O check
  também apanhou 1 erro real meu no `ApiClient` (`while (true)`
  como última expressão do `withContext` — reescrito com
  variável de resultado). 1 aviso só do harness (stub do
  `android.jar` marca `PackageInfo.versionName` como não-anulável
  — no SDK real é anulável; o `.orEmpty()` fica e é seguro).
- **Auditoria dos 4 padrões (todo o projeto, por grep + leitura):**
  (a) `const val` só literais (novos: `MAX_ATTEMPTS = 2`,
  `RETRY_DELAY_MS = 1000L`, `SEARCH_DEBOUNCE_MS = 400L`,
  `EXTENSION_PACKAGE_PREFIX` literal); (b) sem smart cast em
  propriedade delegada — o `ExploreViewModel` usa `searchJob`
  (var normal, não delegada) e a tela captura `val currentState`
  antes do `when`; (c) sem choque de assinatura JVM (só
  interface + `override`); (d) nenhum `launch` sem o import
  `kotlinx.coroutines.launch` (o único `launch` da
  `ExtensionsScreen` é `apkPicker.launch(...)`, do seletor de
  ficheiros — não é coroutine).
- **Compose e manifest só no GitHub Actions:** o check local não
  cobre `ui/screens/` (secções Mihon da `ExtensionsScreen`),
  `AndroidManifest.xml` (FileProvider) nem `res/xml/file_paths.xml`.
  Risco que só o Actions valida: o provider declarado e o XML de
  caminhos.

### Ficheiros da 1.0.1
- Alterados: `data/api/MangaDexApi.kt` (DTOs anuláveis + decode
  item a item), `data/api/ApiClient.kt` (retry transitório),
  `data/repo/LibraryRepository.kt` (erro da embutida sobe),
  `ui/viewmodel/ViewModels.kt` (debounce/cancelamento),
  `ui/viewmodel/ExtensionsViewModel.kt` (índices Mihon +
  instalar), `ui/screens/ExtensionsScreen.kt` (secções Mihon),
  `data/extensions/ExtensionIntents.kt` (só o comentário do
  FileProvider), `app/build.gradle.kts` (1.0.1 / versionCode 2),
  `AndroidManifest.xml` (FileProvider),
  `docs/extensions-v1.md` (secção 6), `STATUS.md` (este ficheiro),
  `.compile-check/check-tradutor.sh` (core no classpath).
- Novos: `data/extensions/MihonRepoIndex.kt`,
  `data/extensions/MihonExtensionDiscovery.kt`,
  `data/extensions/MihonRepoInstaller.kt`,
  `app/src/main/res/xml/file_paths.xml`.
- Teste do `Test.kt`/`Test2.kt` ficou em `/tmp/deser-test/` (não
  entra no projeto).

### Teste no aparelho (Edge 30 Pro) — passo a passo
1. **Busca e Populares (fix):** Explorar > os Populares têm de
   aparecer (antes ficavam vazios). Pesquisar "one" — têm de
   aparecer resultados (ex.: Solo Leveling), não "Nada
   encontrado". Escrever letra a letra ("o", "on", "one") — o
   resultado final tem de ser o de "one", não o de uma tecla
   anterior. Sem rede, a tela mostra erro com "Tentar de novo"
   (não lista vazia).
2. **Repo Mihon:** Mais > Extensões — o repo do keiyoushi já
   está na lista (ele adicionou). A secção "Extensões do
   repositório" tem de listar as extensões (nome, idioma,
   versão). Escolher uma (ex.: MangaDex) e tocar "Instalar" —
   baixa o APK e abre o instalador do sistema; confirmar lá.
   Depois de instalar, "Extensões Mihon instaladas" mostra-a
   com "execução não suportada" — as fontes dela NÃO aparecem
   na Buscar (é o comportamento esperado nesta versão).
3. **Nada partido:** Biblioteca, Detalhes, Leitor + tradução e
   extensões v1 continuam como na 1.0.0.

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
