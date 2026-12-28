// Implementação HOST da API Tachiyomi (extensions-lib 1.6/1.7).
// Ver o comentário no topo de SManga.kt para o contrato.
@file:OptIn(ExperimentalTime::class)

package eu.kanade.tachiyomi.source.model

import kotlinx.serialization.json.JsonObject
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@Suppress("UNUSED", "PropertyName")
interface SChapter {

    var url: String

    var name: String

    /**
     * Thumbnail image of the chapter.
     *
     * @since tachiyomix 1.7
     */
    var thumbnail: Thumbnail?

    /**
     * Volume the chapter belongs to, in string format.
     *
     * @since tachiyomix 1.7
     */
    var volume: String?

    var chapter_number: Float

    /**
     * Chapter number in string format.
     *
     * @since tachiyomix 1.7
     */
    var number: String?

    @Deprecated("Provide SChapter.scanlators instead")
    var scanlator: String?

    /**
     * Scanlators of the chapter.
     *
     * @since tachiyomix 1.7
     */
    var scanlators: List<String>

    var date_upload: Long

    /**
     * Language of the chapter content (IETF BCP 47 tag).
     *
     * @since tachiyomix 1.7
     */
    var language: String?

    /**
     * Access state of the chapter.
     *
     * @since tachiyomix 1.7
     */
    var contentAccess: ContentAccess

    /**
     * Optional note associated with the chapter.
     *
     * @since tachiyomix 1.7
     */
    var note: String?

    /**
     * Counts for the chapter.
     *
     * @since tachiyomix 1.7
     */
    var stats: Stats

    /**
     * Whether the chapter has background music.
     *
     * @since tachiyomix 1.7
     */
    var hasMusic: Boolean

    /**
     * Extra metadata associated with the chapter.
     *
     * @since tachiyomix 1.6
     */
    var memo: JsonObject

    /**
     * Thumbnail image of a chapter.
     *
     * @property url Absolute URL of the image.
     * @property aspectRatio Width divided by height of the image.
     * @since tachiyomix 1.7
     */
    class Thumbnail(
        val url: String,
        val aspectRatio: Double = 1.0,
    )

    /**
     * Counts for a chapter on the source.
     *
     * @since tachiyomix 1.7
     */
    data class Stats(
        val views: Long? = null,
        val likes: Long? = null,
    )

    sealed interface ContentAccess {
        /** Readable without unlocking. */
        data object Open : ContentAccess

        /** Unlocked by the user. */
        data object Unlocked : ContentAccess

        /** Needs unlocking before it can be read. */
        data object Locked : ContentAccess

        /** Locked, and unlocks on its own at [unlockAt]. */
        data class Scheduled(val unlockAt: Instant) : ContentAccess
    }

    companion object {
        fun create(): SChapter = SChapterImpl()
    }
}

/** Implementação mutável usada por [SChapter.create]. */
class SChapterImpl : SChapter {
    override var url: String = ""
    override var name: String = ""
    override var thumbnail: SChapter.Thumbnail? = null
    override var volume: String? = null
    override var chapter_number: Float = 0f
    override var number: String? = null
    @Suppress("DEPRECATION")
    override var scanlator: String? = null
    override var scanlators: List<String> = emptyList()
    override var date_upload: Long = 0L
    override var language: String? = null
    override var contentAccess: SChapter.ContentAccess = SChapter.ContentAccess.Open
    override var note: String? = null
    override var stats: SChapter.Stats = SChapter.Stats()
    override var hasMusic: Boolean = false
    override var memo: JsonObject = JsonObject(emptyMap())
}
