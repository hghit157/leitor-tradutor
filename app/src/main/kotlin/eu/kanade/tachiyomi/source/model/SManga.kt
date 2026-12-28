// Implementação HOST da API Tachiyomi (extensions-lib 1.6/1.7).
//
// Estes ficheiros são a outra metade do contrato que as extensões
// Mihon/Komikku compilam contra (ver o stub keiyoushi
// `stub/src/main/java/eu/kanade/tachiyomi/...`): a extensão traz o
// código da fonte no dex dela, e o host TEM de fornecer estas
// classes com os mesmos nomes, assinaturas e comportamento. O stub
// só lança "Stub!" — aqui está a implementação real.
//
// Regras que o dex verifica por reflexão (keiyoushi AppSupport):
// - SManga/SChapter têm TODOS os getters/setters 1.7 (altTitles,
//   banner, trackers, contentRating, rating, stats, externalLinks,
//   extraInfo, language, originalLanguage, readingMode, thumbnail,
//   number, volume, language, contentAccess, note, stats, hasMusic)
//   e os setters setGenres(List)/setScanlators(List).
// - SManga.DROPPED tem de ser um campo ESTÁTICO na classe
//   (getField("DROPPED")) — os `const val` do companion geram-no
//   (verificado com kotlinc 2.4.21 em 28/12/2026).
// - SMangaUpdate tem de ter o construtor primário com 3 lambdas
//   suspend (Function1 x3 no JVM).
// - Page tem de ter o construtor (index, url, imageUrl, uri) e a
//   propriedade `index` a funcionar (LibConversions usa-os).
package eu.kanade.tachiyomi.source.model

import kotlinx.serialization.json.JsonObject

@Suppress("UNUSED", "PropertyName")
interface SManga {

    var url: String

    var title: String

    /**
     * Alternative titles for the manga.
     *
     * @since tachiyomix 1.7
     */
    var altTitles: List<String>

    var thumbnail_url: String?

    /**
     * URL of the manga's banner image.
     *
     * @since tachiyomix 1.7
     */
    var banner: String?

    var artist: String?

    var author: String?

    var status: Int

    /**
     * Primary language of the manga (IETF BCP 47 tag).
     *
     * @since tachiyomix 1.7
     */
    var language: String?

    /**
     * Language the manga was originally published in.
     *
     * @since tachiyomix 1.7
     */
    var originalLanguage: String?

    /**
     * Age-based content rating of the manga.
     *
     * @since tachiyomix 1.7
     */
    var contentRating: ContentRating?

    /**
     * Source-provided rating of the manga.
     *
     * @since tachiyomix 1.7
     */
    var rating: Rating?

    var description: String?

    @Deprecated("Provide SManga.genres instead")
    var genre: String?

    /**
     * Genres of the manga.
     *
     * @since tachiyomix 1.7
     */
    var genres: List<String>

    /**
     * Links to other sites about the manga.
     *
     * @since tachiyomix 1.7
     */
    var externalLinks: List<ExternalLink>

    /**
     * Labelled information about the manga that has no property of its own.
     *
     * @since tachiyomix 1.7
     */
    var extraInfo: List<ExtraInfo>

    /**
     * Ids of the manga on trackers, keyed by tracker.
     *
     * @since tachiyomix 1.7
     */
    var trackers: Map<Tracker, String>

    /**
     * Counts for the whole manga.
     *
     * @since tachiyomix 1.7
     */
    var stats: Stats

    /**
     * Preferred reading mode provided by the source.
     *
     * @since tachiyomix 1.7
     */
    var readingMode: ReadingMode?

    var update_strategy: UpdateStrategy

    /**
     * Extra metadata associated with the manga.
     *
     * @since tachiyomix 1.6
     */
    var memo: JsonObject

    var initialized: Boolean

    /**
     * Rating of a manga on the source.
     *
     * @property score Percentile score, between 0 and 100.
     * @property votes Number of ratings behind [score], `null` if unknown.
     * @since tachiyomix 1.7
     */
    class Rating(
        val score: Int,
        val votes: Int? = null,
    )

    /**
     * Link to another site about a manga.
     *
     * @since tachiyomix 1.7
     */
    class ExternalLink(
        val label: String,
        val url: String,
        val language: String? = null,
    )

    /**
     * Entry of [SManga.extraInfo].
     *
     * @since tachiyomix 1.7
     */
    class ExtraInfo(
        val label: String,
        val value: String,
    )

    /**
     * Trackers a source can give the manga's id for in [SManga.trackers].
     *
     * @since tachiyomix 1.7
     */
    enum class Tracker {
        AniList,
        Bangumi,
        Comick,
        Hikka,
        Kitsu,
        MangaBaka,
        MangaUpdates,
        MyAnimeList,
        Shikimori,
        AnimePlanet,
        NovelUpdates,
    }

    /**
     * Counts for a manga on the source. A count is `null` if the source does not provide it.
     *
     * @since tachiyomix 1.7
     */
    data class Stats(
        val views: Long? = null,
        val likes: Long? = null,
        val followers: Long? = null,
    )

    enum class ContentRating {
        /** Suitable for all ages. */
        Everyone,

        /** Suitable for teens. May contain violence, suggestive themes or strong language. */
        Teen,

        /** Suitable for mature readers. May contain intense violence, gore, sexual content or strong language. */
        Mature,

        /** Suitable for adults only. */
        Adults,
    }

    enum class ReadingMode {
        /** Pages read from right to left, as in most manga. */
        RightToLeft,

        /** Pages read from left to right, as in most comics. */
        LeftToRight,

        /** One continuous vertical strip, as in most webtoons. */
        LongStrip,
    }

    companion object {
        const val UNKNOWN = 0
        const val ONGOING = 1
        const val COMPLETED = 2
        const val LICENSED = 3
        const val PUBLISHING_FINISHED = 4

        /** The manga's publication stopped before its planned end. */
        const val CANCELLED = 5
        const val ON_HIATUS = 6

        /**
         * The source stopped releasing the manga, while its publication goes on.
         *
         * @since tachiyomix 1.7
         */
        const val DROPPED = 7

        /**
         * The manga is announced but hasn't started publishing.
         *
         * @since tachiyomix 1.7
         */
        const val UPCOMING = 8

        fun create(): SManga = SMangaImpl()
    }
}

/** Implementação mutável usada por [SManga.create]. */
class SMangaImpl : SManga {
    override var url: String = ""
    override var title: String = ""
    override var altTitles: List<String> = emptyList()
    override var thumbnail_url: String? = null
    override var banner: String? = null
    override var artist: String? = null
    override var author: String? = null
    override var status: Int = SManga.UNKNOWN
    override var language: String? = null
    override var originalLanguage: String? = null
    override var contentRating: SManga.ContentRating? = null
    override var rating: SManga.Rating? = null
    override var description: String? = null
    @Suppress("DEPRECATION")
    override var genre: String? = null
    override var genres: List<String> = emptyList()
    override var externalLinks: List<SManga.ExternalLink> = emptyList()
    override var extraInfo: List<SManga.ExtraInfo> = emptyList()
    override var trackers: Map<SManga.Tracker, String> = emptyMap()
    override var stats: SManga.Stats = SManga.Stats()
    override var readingMode: SManga.ReadingMode? = null
    override var update_strategy: UpdateStrategy = UpdateStrategy.ALWAYS_UPDATE
    override var memo: JsonObject = JsonObject(emptyMap())
    override var initialized: Boolean = false
}
