package com.xfin.feature.player

import com.xfin.core.model.MediaSegment
import com.xfin.core.model.SegmentType

/** How long the skip button stays up on its own at the start of a segment; later it shows with the controls. */
internal const val SKIP_PROMPT_MS = 10_000L

/** Near the end of a segment skipping saves nothing, so the button is gone. */
private const val SKIP_MIN_LEFT_MS = 2_000L

/** The segment playback is in, if enough of it is left to be worth skipping. */
internal fun List<MediaSegment>.skippableAt(positionMs: Long): MediaSegment? =
    firstOrNull { positionMs >= it.startMs && positionMs < it.endMs - SKIP_MIN_LEFT_MS }

internal val MediaSegment.skipLabel: String
    get() = when (type) {
        SegmentType.INTRO -> "Skip intro"
        SegmentType.RECAP -> "Skip recap"
        SegmentType.OUTRO -> "Skip credits"
    }

/**
 * Waits before each new ask for segments. The server may read a file's chapter markers only once
 * something asks, answering empty until then, so a first play needs more than one ask.
 */
internal val SEGMENT_RETRY_DELAYS_MS = listOf(5_000L, 15_000L, 40_000L)

/**
 * Segments from [fetch], asked again after each of [delaysMs] while it returns none. A failed ask
 * counts as none; the last answer stands. [onAttempt] sees each answer (null when the ask failed).
 */
internal suspend fun fetchSegmentsWithRetry(
    fetch: suspend () -> List<MediaSegment>,
    delaysMs: List<Long> = SEGMENT_RETRY_DELAYS_MS,
    wait: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },
    onAttempt: (attempt: Int, result: Result<List<MediaSegment>>) -> Unit = { _, _ -> },
): List<MediaSegment> {
    for (attempt in 0..delaysMs.size) {
        if (attempt > 0) wait(delaysMs[attempt - 1])
        val result = try {
            Result.success(fetch())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
        onAttempt(attempt, result)
        val segments = result.getOrNull().orEmpty()
        if (segments.isNotEmpty()) return segments
    }
    return emptyList()
}

/**
 * The server's markers, with TheIntroDB's filling in each kind (intro, recap, credits) the server
 * has none of. The server analysed this very file, so where both have a kind the server's wins.
 */
internal fun mergeSegments(server: List<MediaSegment>, community: List<MediaSegment>): List<MediaSegment> {
    val serverTypes = server.mapTo(HashSet()) { it.type }
    return (server + community.filter { it.type !in serverTypes }).sortedBy { it.startMs }
}
