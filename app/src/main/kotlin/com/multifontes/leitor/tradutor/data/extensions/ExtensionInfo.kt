// Estado de uma extensão descoberta pelo host (v1).
package com.multifontes.leitor.tradutor.data.extensions

/**
 * Uma extensão conhecida pelo host: o manifesto declarado por ela
 * (ou um manifesto sintético, no caso das embutidas), se está
 * instalada, se está ativada e se é embutida no app.
 *
 * As embutidas (1.0.5: já não há nenhuma) têm [builtIn] = true e
 * [installed] = true sempre — não se desinstalam nem se desativam.
 * Uma extensão de APK tem [builtIn] = false; [installed] = true
 * significa que o PackageManager a encontrou (um APK desinstalado
 * deixa de aparecer na descoberta e, por isso, nunca chega aqui
 * como installed = false — o campo existe para a UI distinguir as
 * embutidas das de APK sem ler o manifesto).
 */
data class ExtensionInfo(
    val manifest: ExtensionManifest,
    val installed: Boolean,
    val enabled: Boolean,
    val builtIn: Boolean,
    /**
     * Extensões Mihon/Komikku: motivo curto quando o pacote não
     * carregou (lib não suportada, APK sem assinatura, extensão
     * adulta, falha ao instanciar). null quando carregou ou quando
     * não é Mihon. A UI mostra-o na linha da extensão.
     */
    val mihonError: String? = null,
    /**
     * Extensões Mihon/Komikku: quantas fontes do pacote estão
     * ativas (0 quando não carregou). 0 nas outras extensões.
     */
    val mihonSourceCount: Int = 0,
)
