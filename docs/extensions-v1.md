# Extensões v1 — Otaku Translate 1.0.2

Formato PRÓPRIO do Otaku Translate, MAIS o runtime Mihon/Komikku
(1.0.2). As extensões no formato próprio continuam a só declarar
uma fonte de API genérica; o host lê a declaração e fala com a
API por HTTP, com o seu próprio OkHttp. **As extensões
Mihon/Komikku (lib 1.6) agora EXECUTAM**: o host carrega o dex do
APK instalado, instancia a fonte e chama a API Tachiyomi (ver
secção 7). A extensão é código de terceiros a correr dentro do
processo do app — o mesmo que o Mihon/Komikku fazem — e só
carrega o que o usuário instalou E ativou com o diálogo de
confiança.

**1.0.1 — repositórios Mihon/Komikku:** a tela de Extensões lê o
índice `index.min.json` **ou** `index.json` dos repositórios
adicionados (o repo real do keiyoushi é `index.json` — ver
secção 6), lista as extensões do repo (nome, idioma, versão) e
instala o APK (baixa e abre o instalador do sistema via
FileProvider).

## O que a v1 faz — e o que não faz

Faz: descobrir APKs de extensão instalados, ativar/desativar cada
um, e listar/buscar/detalhar/ler capítulos de mangá/manhwa das
fontes ativas (1.0.5: sem fonte embutida — só extensões).

Não faz: fontes de anime por extensão; download de extensão
a partir de repositório **no formato próprio v1** (a lista de
repositórios v1 é só guardada, a instalação é manual pelo
instalador do sistema — o download por URL existe só para os
repositórios Mihon/Komikku, ver secção 6); login, token ou
qualquer credencial na extensão; conteúdo +18 (1.0.5: sem filtro, por decisão do usuário),
a extensão não consegue contornar); executar extensões
pré-1.6 (RxJava) nem extensões privadas (`.ext`) — ver secção 7.

## 1. O APK da extensão

Um APK Android normal (qualquer `applicationId`, `minSdk` à escolha
do autor). O único requisito é declarar, no `AndroidManifest.xml`,
um `<service>` (não precisa de código — pode ser um Service vazio)
com:

```xml
<service
    android:name=".ExtensionSourceService"
    android:exported="true">
    <intent-filter>
        <action android:name="com.multifontes.leitor.tradutor.EXTENSION_SOURCE" />
    </intent-filter>
    <meta-data android:name="ext_id" android:value="vegitoons" />
    <meta-data android:name="ext_name" android:value="Vegitoons" />
    <meta-data android:name="ext_language" android:value="pt-BR" />
    <meta-data android:name="ext_version" android:value="1.0" />
    <meta-data android:name="ext_version_code" android:value="1" />
    <meta-data android:name="ext_type" android:value="MANGA_API" />
    <meta-data android:name="ext_base_url" android:value="https://api.exemplo.com/v1" />
    <!-- endpoints opcionais (estes são os defaults; omitir = usar o default) -->
    <meta-data android:name="ext_popular" android:value="/popular" />
    <meta-data android:name="ext_latest" android:value="/latest" />
    <meta-data android:name="ext_search" android:value="/search" />
    <meta-data android:name="ext_details" android:value="/details/{id}" />
    <meta-data android:name="ext_pages" android:value="/pages/{chapterId}" />
</service>
```

Exemplo completo em `../extensao-exemplo/AndroidManifest.xml`
(só documentação — não é um módulo do projeto, não entra no build).

Campos obrigatórios: `ext_id` (único, minúsculas, sem espaços),
`ext_name` (nome a mostrar), `ext_base_url` (sem `/` no fim).
Opcionais com default: `ext_language` (`pt-BR`), `ext_version`
(`1.0`), `ext_version_code` (`1`), `ext_type` (sempre `MANGA_API`
nesta v1 — outro valor faz a extensão ser ignorada), e os cinco
caminhos de endpoint (defaults na tabela acima).

O `android:exported="true"` é obrigatório: sem ele o host não vê
o Service. O host descobre com
`PackageManager.queryIntentServices` + `GET_META_DATA`, visibilidade
dada pelo bloco `<queries>` no manifest do host — sem a permissão
`QUERY_ALL_PACKAGES`.

## 2. Contrato JSON da API genérica

Base: o `baseUrl` do manifesto. Todas as respostas são JSON, sem
login. Os caminhos abaixo são os defaults; valem os declarados no
manifesto quando forem diferentes.

| Método | Endpoint | Resposta |
|---|---|---|
| `GET` | `{baseUrl}/popular` | `{ "works": [Work, ...] }` |
| `GET` | `{baseUrl}/latest` | `{ "works": [Work, ...] }` |
| `GET` | `{baseUrl}/search?q={texto}` | `{ "works": [Work, ...] }` |
| `GET` | `{baseUrl}/details/{id}` | `{ "work": Work, "chapters": [Chapter, ...] }` |
| `GET` | `{baseUrl}/pages/{chapterId}` | `{ "pages": ["https://...", ...] }` |

```jsonc
// Work
{
  "id": "12345",            // id remoto (string); o host prefixa "<ext_id>::"
  "title": "Nome da obra",
  "coverUrl": "https://.../capa.jpg",   // opcional (null = sem capa)
  "description": "Sinopse...",          // opcional
  "genres": ["Ação", "Aventura"],       // opcional
  "status": "Em andamento",             // opcional
  "totalChapters": 42,                  // opcional, 0 = desconhecido
  "isAdult": false                      // opcional, false = seguro
}
// Chapter
{ "id": "987", "number": 12, "name": "Capítulo 12" }
//   "number" pode ser decimal (ex. 12.5); "name" é opcional.
```

Notas:

- Em `/details/{id}` aceita-se também `{ "works": [Work] }` com um
  só elemento em vez de `"work"` (tolerância do host; o contrato é
  `"work"`).
- `isAdult: true` faz a obra sumir das listas e bloqueia os
  detalhes — o filtro é do host. Uma extensão que marque tudo como
  `false` e sirva +18 na mesma — 1.0.5: o host já não filtra +18;
  tem como detetar isso sem ler o conteúdo.
- Campos desconhecidos são ignorados (`ignoreUnknownKeys = true`).
- Falha de rede/HTTP nas listas de EXTENSÃO devolve lista vazia
  no host; 1.0.5: sem fonte embutida, o erro de qualquer fonte
  retry (1.0.1 — nunca lista vazia a fingir que não há resultados).
  Em detalhes/páginas, erro com retry. O host usa o mesmo
  User-Agent de navegador das fontes de extensão.

## 3. Como testar (sem APK de exemplo publicado)

**Não há APK de exemplo publicado.** Para testar, é preciso
construir um APK de extensão a partir do exemplo (secção 1) ou
apontar o manifesto para uma API real que siga o contrato da
secção 2. Passos no aparelho:

1. Instalar o APK da extensão (abrir o APK no instalador do sistema).
2. No Otaku Translate, abrir a tela de extensões (UI da 1.0.0),
   confirmar que a extensão aparece como instalada e ativá-la.
3. A UI chama `ExtensionRegistry.refresh(context)`; a partir daí,
   Buscar/Início incluem a fonte nova.
4. Desativar volta a esconder a fonte; desinstalar o APK faz a
   extensão sumir da lista (o host só descobre o instalado).

Sem extensão instalada, o catálogo fica vazio: sem embutida (1.0.5),
funciona como antes.

## 4. Próxima fonte da fila: Vegitoons

A Vegitoons é a próxima fonte pedida para a fila. Para a trazer
como extensão v1, basta preencher o manifesto de exemplo com:

- `ext_id`: `vegitoons`
- `ext_name`: `Vegitoons`
- `ext_base_url`: a base da API da Vegitoons (POR PREENCHER — a
  base real ainda não foi verificada; não inventar uma URL)
- endpoints: os cinco defaults, ou os caminhos reais da API quando
  forem conhecidos

Enquanto a base real não for confirmada, a Vegitoons NÃO entra
como fonte — nem embutida nem extensão. O trabalho de confirmar a
base e os endpoints é pesquisa, não código desta v1.

## 5. Limites conhecidos da v1

- Descoberta depende dos meta-data chegarem com `GET_META_DATA`;
  se uma ROM não os devolver, a extensão não aparece (o host não
  inventa manifesto).
- FileProvider configurado na 1.0.1 (manifest + `res/xml/file_paths.xml`):
  instalar a partir de um ficheiro interno do app já funciona
  (APKs Mihon baixadas do repositório).
- `textContent` (capítulos de novel só-texto) não existe nas
  extensões v1; capítulos de texto caem para `pages()` (lista
  vazia = sem conteúdo).
- Sem datas nos capítulos (`dateMillis = 0`); sem paginação
  (`page` é ignorado — a API devolve a lista toda).
- O mapa de fontes ativas vive em memória: a UI tem de chamar
  `ExtensionRegistry.refresh(context)` ao arrancar e após
  ativar/desativar/instalar/desinstalar.

## 6. Repositórios Mihon/Komikku (1.0.1, revisto na 1.0.2) — lista, instala E executa

O que funciona: adicionar o repo (ex. keiyoushi,
`https://github.com/keiyoushi/extensions/raw/repo/index.pb`),
ler o índice (a URL é normalizada para
`raw.githubusercontent.com/.../repo/index.min.json` OU
`index.json` — o repo real do keiyoushi é `index.json`, com
estrutura `{extensionList: {extensions: [...]}}`; na 1.0.1 só se
tentava `index.min.json` como array simples, por isso o repo do
usuário vinha sempre vazio), listar as extensões (nome, idioma,
versão, fontes) e instalar — o APK baixa para o cache e o
instalador do sistema abre para confirmar. As extensões
instaladas entram na lista "Instaladas" com toggle e, com a
1.0.2, **executam** (ver secção 7) — já não há "execução não
suportada".

Descoberta das instaladas: `MihonExtensionDiscovery` lista os
pacotes `eu.kanade.tachiyomi.extension.*` visíveis para o app. No
Android 11+, o app pede `QUERY_ALL_PACKAGES` (1.0.2 — o usuário
pediu reutilizar as extensões já instaladas; sem ela o
`getInstalledPackages` esconde pacotes; o app só usa a lista
para encontrar pacotes de extensão que o usuário ativar;
distribui-se por APK no GitHub, não pela Play Store). Entradas
`nsfw=1` do índice NÃO são filtradas desde a 1.0.5 (sem filtro, por decisão do usuário).

## 7. Runtime Mihon/Komikku (1.0.2) — como funciona

O host traz o mínimo viável da ABI Tachiyomi, lib 1.6 (igual ao
Mihon atual), em `eu/kanade/tachiyomi/`: `Source`,
`CatalogueSource`, `ConfigurableSource`, `SourceFactory`,
`HttpSource` (`headers` `by lazy` — o `init` do KeiSource
substitui o campo `headers$delegate` por reflexão), modelos
`SManga`/`SChapter`/`Page`/`MangasPage`/`SMangaUpdate`/
`UpdateStrategy`/`Filter`/`FilterList`, `NetworkHelper` (OkHttp
5.4.0 — a versão exata que o keiyoushi compila — com os 3
interceptores que o KeiSource exige: `UncaughtExceptionInterceptor`,
`UserAgentInterceptor`, `CloudflareInterceptor`; CookieJar em
memória; cache 32 MB) e `AppInfo`.

Carregamento (`data/mihon/`): `MihonExtensionLoader` descobre os
pacotes de extensão instalados (meta-data
`tachiyomi.extension.class`, `tachiyomix.name`,
`tachiyomix.extensionLib` — só lib 1.6; 1.0.4: a comparação é
como Float com tolerância, porque 1.6f convertido a Double é
1.600000023841858 e a comparação exata rejeitava todas as
extensões), verifica as assinaturas
SHA-256 (1.0.5: sem verificação de conteúdo adulto) e instancia
a fonte com um
`ChildFirstClassLoader` (subclasse de `PathClassLoader`, funciona
no minSdk 26; whitelist parent-first para os pacotes que o host
fornece: `eu.kanade.tachiyomi.*`, `okhttp3.`, `okio.`, `kotlin.*`,
`kotlinx.*`, `uy.kohesive.injekt.*`, `org.jsoup.`, `org.json.`,
`com.squareup.zstd.`, `org.brotli.`, `com.google.gson.`).
`MihonRuntime` regista `Application`, `Json` e `NetworkHelper`
no Injekt antes de carregar — é o que o dex da extensão lê.
`MihonMangaSource` adapta a fonte para o `MangaSource` interno
(id `mihon:<pacote>:<id>`); uma extensão que falhar ao carregar
não quebra as outras. Os headers da fonte
(Referer + User-Agent) vão para o Coil no leitor.

Segurança (honesta): executa-se código da extensão dentro do
processo do app, como no Mihon/Komikku — sem sandbox. Por isso
só carregam APKs que o usuário instalou E ativou com o diálogo
de confiança; APKs sem assinatura não carregam; 1.0.5: extensões
adultas (`nsfw=1` ou `contentWarning=2`) carregam como as outras,
sem filtro nenhum — decisão do usuário (28/12/2026, 21:09). Nada
é executado sem o usuário ter instalado.

Verificação: compile-check local EXIT=0 (65 ficheiros, 0 erros,
0 warnings) + teste de ligação na JVM com o dex REAL do MangaDex
1.6.9 — `Generated.createSources()` devolveu 62 fontes, o
`client` do KeiSource construiu-se com os interceptores
obrigatórios, e `getMangaUrl`/`getChapterUrl`/`getHomeUrl`/
`imageRequestFor` passaram (ver `STATUS.md` 1.0.2). **Não testado
no aparelho ainda.**

Limites conhecidos da 1.0.2: só lib 1.6 (sem pontes legadas
RxJava — extensões pré-1.6 não carregam); sem extensões privadas
(`.ext`); sem tela de configurações da fonte (a extensão usa os
valores por omissão); o `CloudflareInterceptor` do cliente das
fontes continua pass-through (o resolvedor da app da 1.0.3 e o
MangaDex foram removidos na 1.0.5); sem filtro de idioma —
extensões multi-idioma carregam todas as fontes e o
mesmo título pode repetir-se na busca; só a 1ª página nas listas;
`getFilterList` com `supportsFilterFetching` não testado ao vivo.

## 8. 1.0.5 — sem MangaDex, sem filtro (28/12/2026)

Decisão do usuário (21:09): desistir do MangaDex e aceitar TODAS
as extensões instaladas, sem filtro nenhum, só para testar se
aparecem e funcionam. Removidos: `MangaDexApi`, a tela/rota
"Resolver Cloudflare", o `CloudflareStore` e o cookie
cf_clearance; `Sources.mangaSources` vazio; `ExtensionRegistry`
sem `builtInInfos`. Sem filtro de conteúdo adulto no loader, no
índice de repo, no adaptador Mihon, na extensão v1 e no
repositório. Ver `STATUS.md` 1.0.5.

## 9. 1.0.6 — libs do host para as extensões (28/12/2026)

Bug da 1.0.5: os detalhes do Comikey rebentavam com
`NoClassDefFoundError: kotlinx/serialization/json/okio/OkioStreamsKt`
— classe que a extensão espera do host e o host não tinha
(o artefacto `json` não traz o pacote `.okio`; ele vive no
artefacto separado `json-okio`). Fix: o host passa a fornecer o
conjunto que o Mihon expõe às extensões — ver o registo completo
em `STATUS.md` 1.0.6, secção 3 (json-okio 1.11.0, protobuf
1.11.0 e RxJava 1.3.8 juntaram-se ao json, OkHttp, Okio, Jsoup,
coroutines, Injekt e preference). A varredura dos dex reais de 7
extensões (Comikey, MangaDex, Argos Scan, HipercooL, Hunters
Scans, Leitura Manga, Manga Flix) provou que o `OkioStreamsKt`
era a única classe em falta — depois do fix, zero em falta.
Se uma fonte futura falhar com `NoClassDefFoundError`, a mensagem
já diz a classe: ver a que artefacto pertence no registo do
`STATUS.md` e juntá-lo a `app/build.gradle.kts`.

## 10. 1.0.8 — capítulos bloqueados desbloqueiam em WebView (29/12/2026)

Fontes Mihon como o Comikey bloqueiam capítulos e lançam
`IllegalStateException: Locked chapter, unlock in WebView.` no
`getPageList()`. O app agora deteta esse erro
(`LockedChapterException`, com a URL do capítulo via
`HttpSource.getChapterUrl`) e abre a tela `UnlockScreen`: uma
WebView dentro do app com a página do capítulo, onde o usuário
desbloqueia (login/verificação/captcha). Os cookies da sessão são
sincronizados do `CookieManager` da WebView para o `CookieJar` do
`NetworkHelper` (`WebViewCookieSync` + `addCookies()`) — sem isto
o desbloqueio não chegava à fonte — e o capítulo recarrega
sozinho ao tocar em "Já desbloqueei". Se continuar bloqueado
depois do desbloqueio, o leitor mostra o motivo em português
claro, sem o erro cru e sem repetir o WebView em ciclo. Os
cookies vivem só em memória (o jar não persiste), por isso o
desbloqueio pode ter de ser repetido ao fechar o app. Ver
`STATUS.md` 1.0.8.
