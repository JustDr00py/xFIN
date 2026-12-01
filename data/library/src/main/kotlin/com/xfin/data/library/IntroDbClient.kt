package com.xfin.data.library

import com.xfin.core.model.ExternalIds
import com.xfin.core.model.MediaSegment
import com.xfin.core.model.SegmentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/** What to look up: a movie, or one episode of a show ([season] and [episode] both set). */
data class IntroDbQuery(
    val ids: ExternalIds,
    val season: Int? = null,
    val episode: Int? = null,
    /** Length of the file being played; picks the matching release and bounds the markers. */
    val durationMs: Long? = null,
)

/**
 * Crowd-sourced intro, recap and credits timestamps from TheIntroDB (api.theintrodb.org). Reads
 * need no key. Used to fill in what the media server has no markers for.
 */
@Singleton
class IntroDbClient @Inject constructor(private val http: OkHttpClient) {

    /** Markers for [query]; empty when the title isn't known there or the lookup fails. */
    suspend fun segments(query: IntroDbQuery): List<MediaSegment> {
        val url = urlFor(query) ?: return emptyList()
        return withContext(Dispatchers.IO) {
            http.newCall(Request.Builder().url(url).build()).execute().use { response ->
                // 404 is the normal answer for a title nobody has submitted yet.
                if (!response.isSuccessful) return@use emptyList()
                parseSegments(response.body.string(), query.durationMs)
            }
        }
    }

    companion object {
        private const val BASE_URL = "https://api.theintrodb.org/v4/media"

        /**
         * A release whose length differs from the file's by more than this was cut differently,
         * so its timestamps would land in the wrong place.
         */
        internal const val MAX_LENGTH_DIFF_MS = 60_000L

        /** Shorter than this isn't worth a skip button (and a 0-length submission means "none"). */
        private const val MIN_SEGMENT_MS = 3_000L

        internal fun urlFor(query: IntroDbQuery): String? {
            val (ids, season, episode) = query
            val builder = BASE_URL.toHttpUrl().newBuilder()
            when {
                ids.tvdb != null -> builder.addQueryParameter("tvdb_id", ids.tvdb)
                ids.tmdb != null -> builder.addQueryParameter("tmdb_id", ids.tmdb)
                ids.imdb != null -> builder.addQueryParameter("imdb_id", ids.imdb)
                else -> return null
            }
            if (season != null || episode != null) {
                // An episode needs both numbers; a show id without them would be read as a movie.
                if (season == null || episode == null) return null
                builder.addQueryParameter("season", season.toString())
                builder.addQueryParameter("episode", episode.toString())
            }
            query.durationMs?.takeIf { it > 0 }?.let { builder.addQueryParameter("duration_ms", it.toString()) }
            builder.addQueryParameter("details", "true")
            return builder.build().toString()
        }

        private val json = Json { ignoreUnknownKeys = true }

        /**
         * The markers in a /v4/media answer that fit a file of [durationMs]: a missing start is the
         * beginning, a missing end is the end of the file, and anything past the end is dropped.
         */
        internal fun parseSegments(body: String, durationMs: Long?): List<MediaSegment> {
            val root = runCatching { json.parseToJsonElement(body) }.getOrNull() as? JsonObject ?: return emptyList()
            val duration = durationMs?.takeIf { it > 0 }
            val releaseMs = root.long("group_duration_ms")?.takeIf { it > 0 }
            if (duration != null && releaseMs != null && abs(duration - releaseMs) > MAX_LENGTH_DIFF_MS) return emptyList()
            return listOf(
                "intro" to SegmentType.INTRO,
                "recap" to SegmentType.RECAP,
                "credits" to SegmentType.OUTRO,
            ).flatMap { (key, type) ->
                (root[key] as? JsonArray).orEmpty().mapNotNull { element ->
                    val o = element as? JsonObject ?: return@mapNotNull null
                    val start = o.long("start_ms") ?: 0L
                    val end = (o.long("end_ms") ?: duration ?: return@mapNotNull null)
                        .let { if (duration != null) minOf(it, duration) else it }
                    if (start < 0 || end - start < MIN_SEGMENT_MS) return@mapNotNull null
                    MediaSegment(type, start, end)
                }
            }.sortedBy { it.startMs }
        }

        private fun JsonObject.long(key: String): Long? = (get(key) as? JsonPrimitive)?.longOrNull
    }
}
