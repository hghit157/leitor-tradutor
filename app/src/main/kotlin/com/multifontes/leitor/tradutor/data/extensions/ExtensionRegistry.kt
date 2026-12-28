// Registo das fontes de mangá ativas (v1 + Mihon 1.0.2): embutidas +
// extensões.
//
// Junta a fonte embutida (MangaDex, sempre ativa, marcada builtIn e
// não desinstalável) com as GenericApiSource das extensões v1
// ATIVADAS e com as MihonMangaSource das extensões Mihon/Komikku
// ATIVADAS (uma por fonte do pacote — ex.: o MangaDex traz uma por
// idioma). O mapa em memória é preenchido por [refresh] (a UI
// chama-o ao arrancar e quando o utilizador muda as extensões);
// enquanto não for chamado, só existem as embutidas — o repositório
// nunca fica sem fontes por a UI ainda não ter refrescado. As fontes
// embutidas ficam sempre PRIMEIRO nas listas.
//
// O LibraryRepository lê este registo (sem Context): é assim que
// popular/latest/search incluem as extensões e details()/pages()
// resolvem uma obra/capítulo de extensão. Se uma extensão for
// desinstalada ou desativada depois de refrescado, o mapa fica
// desatualizado até ao próximo refresh — a UI deve chamar refresh
// ao voltar às telas de catálogo (e o repositório trata a fonte em
// falta como erro claro, não como crash).
//
// Uma extensão Mihon que falhar ao carregar NÃO quebra as outras:
// o erro fica no [MihonLoadResult] e a extensão aparece na tela
// com o motivo (ver extensionInfos); as fontes dela é que não
// entram no mapa.
package com.multifontes.leitor.tradutor.data.extensions

import android.content.Context
import com.multifontes.leitor.tradutor.data.api.MangaSource
import com.multifontes.leitor.tradutor.data.api.Sources
import com.multifontes.leitor.tradutor.data.mihon.MihonExtensionLoader
import com.multifontes.leitor.tradutor.data.mihon.MihonLoadResult
import com.multifontes.leitor.tradutor.data.mihon.MihonMangaSource
import com.multifontes.leitor.tradutor.data.mihon.MihonPackageInfo
import com.multifontes.leitor.tradutor.model.Chapter
import com.multifontes.leitor.tradutor.model.SourceId
import com.multifontes.leitor.tradutor.model.Work

object ExtensionRegistry {

    /**
     * Fontes de extensão ativas em memória (chave: id da extensão).
     * Trocado por inteiro em [refresh], por isso a leitura é segura
     * sem sincronização extra.
     */
    @Volatile
    private var extensionSources: Map<String, MangaSource> = emptyMap()

    /** Últimos resultados de carregamento Mihon (um por pacote). */
    @Volatile
    private var mihonResults: List<MihonLoadResult>? = null

    /** Última descoberta de pacotes Mihon instalados. */
    @Volatile
    private var mihonDiscovered: List<MihonPackageInfo>? = null

    /** Fontes de extensão ativas (sem as embutidas). */
    fun activeExtensionSources(): List<MangaSource> =
        extensionSources.values.toList()

    /** Todas as fontes de mangá ativas: embutidas primeiro, extensões depois. */
    fun activeMangaSources(): List<MangaSource> =
        Sources.mangaSources + activeExtensionSources()

    /** Fonte de uma extensão pelo id dela (null quando não está ativa). */
    fun sourceForExtensionId(extensionId: String): MangaSource? =
        extensionSources[extensionId]

    /** Fonte de uma obra de extensão (pelo prefixo "<extensão>::" do Work.id). */
    fun sourceForWork(work: Work): MangaSource? {
        if (work.source != SourceId.EXTENSION) return null
        val extensionId = GenericApiSource.extensionIdOf(work.id)
        if (extensionId.isEmpty()) return null
        return extensionSources[extensionId]
    }

    /** Fonte de um capítulo de extensão (pelo Work.id composto em Chapter.workId). */
    fun sourceForChapter(chapter: Chapter): MangaSource? {
        if (chapter.source != SourceId.EXTENSION) return null
        val extensionId = GenericApiSource.extensionIdOf(chapter.workId)
        if (extensionId.isEmpty()) return null
        return extensionSources[extensionId]
    }

    /** Últimos resultados de carregamento Mihon (para a UI). */
    fun mihonResultsNow(): List<MihonLoadResult> = mihonResults.orEmpty()

    /**
     * Redescobre as extensões instaladas e reativa só as que estão
     * ativadas no ExtensionStore. A UI chama isto ao arrancar o app
     * e depois de ativar/desativar/instalar/desinstalar uma extensão.
     * Nunca lança: sem extensões, o mapa fica vazio e as embutidas
     * continuam a funcionar.
     */
    suspend fun refresh(context: Context) {
        val store = ExtensionStore(context)
        val enabled = runCatching { store.enabledPackagesNow() }
            .getOrDefault(emptySet())
        val discovered = runCatching { ExtensionDiscovery.discover(context) }
            .getOrDefault(emptyList())
        val active = mutableMapOf<String, MangaSource>()
        for (manifest in discovered) {
            if (manifest.packageName !in enabled) continue
            if (manifest.id in active) continue
            active[manifest.id] = GenericApiSource(manifest)
        }
        // Mihon/Komikku: carrega as fontes dos pacotes ativados. Um
        // pacote que falhe não quebra os outros nem as v1.
        val mihonDiscoveredNow = runCatching {
            MihonExtensionLoader.discoverInstalled(context)
        }.getOrDefault(emptyList())
        mihonDiscovered = mihonDiscoveredNow
        val mihonLoaded = runCatching {
            MihonExtensionLoader.loadEnabled(context, enabled)
        }.getOrDefault(emptyList())
        mihonResults = mihonLoaded
        for (result in mihonLoaded) {
            for (source in result.sources) {
                val adapter = MihonMangaSource(result.packageName, source)
                if (adapter.extensionId !in active) {
                    active[adapter.extensionId] = adapter
                }
            }
        }
        extensionSources = active
    }

    /**
     * Estado de todas as extensões conhecidas: embutidas primeiro,
     * depois as de APK descobertas (instaladas) e as Mihon/Komikku
     * instaladas. Uma extensão desativada aparece com enabled =
     * false; uma desinstalada não aparece (a descoberta só vê o que
     * está instalado). Se ainda não houve refresh, faz um primeiro.
     */
    suspend fun extensionInfos(context: Context): List<ExtensionInfo> {
        if (mihonResults == null || mihonDiscovered == null) {
            runCatching { refresh(context) }
        }
        val store = ExtensionStore(context)
        val enabled = runCatching { store.enabledPackagesNow() }
            .getOrDefault(emptySet())
        val discovered = runCatching { ExtensionDiscovery.discover(context) }
            .getOrDefault(emptyList())
        val infos = builtInInfos().toMutableList()
        val seen = HashSet<String>()
        for (manifest in discovered) {
            if (!seen.add(manifest.id)) continue
            infos += ExtensionInfo(
                manifest = manifest,
                installed = true,
                enabled = manifest.packageName in enabled,
                builtIn = false,
            )
        }
        val resultsByPkg = mihonResultsNow().associateBy { it.packageName }
        for (pkg in mihonDiscovered.orEmpty()) {
            if (!seen.add("mihon:${pkg.packageName}")) continue
            val result = resultsByPkg[pkg.packageName]
            infos += ExtensionInfo(
                manifest = mihonManifest(pkg, result),
                installed = true,
                enabled = pkg.packageName in enabled,
                builtIn = false,
                mihonError = if (pkg.packageName in enabled) result?.error else null,
                mihonSourceCount = result?.sources?.size ?: 0,
            )
        }
        return infos
    }

    /**
     * Manifesto sintético de uma extensão Mihon/Komikku para a UI:
     * o id é "mihon:<pacote>" (a chave da linha na tela e do
     * toggle), o idioma resume as fontes do pacote e o baseUrl fica
     * vazio — as fontes Mihon não usam endpoints genéricos.
     */
    private fun mihonManifest(
        pkg: MihonPackageInfo,
        result: MihonLoadResult?,
    ): ExtensionManifest {
        val loadedLangs = result?.sources?.mapNotNull {
            (it as? eu.kanade.tachiyomi.source.CatalogueSource)?.lang
        }?.toSet().orEmpty()
        val language = when {
            loadedLangs.size == 1 -> loadedLangs.first()
            loadedLangs.size > 1 -> "vários idiomas (${loadedLangs.size} fontes)"
            result != null -> "Mihon"
            else -> "Mihon"
        }
        return ExtensionManifest(
            id = "mihon:${pkg.packageName}",
            name = pkg.name,
            language = language,
            version = pkg.versionName.ifBlank { "?" },
            versionCode = pkg.versionCode.toInt(),
            packageName = pkg.packageName,
            type = ExtensionManifest.TYPE_MIHON,
            baseUrl = "",
        )
    }

    /** Infos da fonte embutida (manifesto sintético, sempre ativa). */
    fun builtInInfos(): List<ExtensionInfo> = listOf(
        ExtensionInfo(
            manifest = ExtensionManifest(
                id = "mangadex",
                name = "MangaDex",
                language = "en",
                version = "embutida",
                versionCode = 1,
                packageName = "com.multifontes.leitor.tradutor",
                baseUrl = "https://api.mangadex.org",
            ),
            installed = true,
            enabled = true,
            builtIn = true,
        ),
    )
}
