package com.xfin.feature.player

import com.xfin.core.model.MediaSegment
import com.xfin.core.model.SegmentType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SkipSegmentsTest {
    private val recap = MediaSegment(SegmentType.RECAP, startMs = 0, endMs = 45_000)
    private val intro = MediaSegment(SegmentType.INTRO, startMs = 60_000, endMs = 120_000)
    private val credits = MediaSegment(SegmentType.OUTRO, startMs = 1_300_000, endMs = 1_380_000)
    private val segments = listOf(recap, intro, credits)

    @Test
    fun findsTheSegmentPlaybackIsIn() {
        assertEquals(recap, segments.skippableAt(0))
        assertEquals(intro, segments.skippableAt(60_000))
        assertEquals(intro, segments.skippableAt(100_000))
        assertEquals(credits, segments.skippableAt(1_350_000))
    }

    @Test
    fun nothingBetweenSegments() {
        assertNull(segments.skippableAt(50_000))
        assertNull(segments.skippableAt(120_000))
        assertNull(emptyList<MediaSegment>().skippableAt(60_000))
    }

    @Test
    fun goneInTheLastTwoSeconds() {
        assertEquals(intro, segments.skippableAt(117_999))
        assertNull(segments.skippableAt(118_000))
    }

    @Test
    fun labels() {
        assertEquals("Skip recap", recap.skipLabel)
        assertEquals("Skip intro", intro.skipLabel)
        assertEquals("Skip credits", credits.skipLabel)
    }

    @Test
    fun communityMarkersFillOnlyKindsTheServerLacks() {
        val communityIntro = MediaSegment(SegmentType.INTRO, startMs = 61_000, endMs = 118_000)
        val communityCredits = MediaSegment(SegmentType.OUTRO, startMs = 1_290_000, endMs = 1_380_000)
        assertEquals(
            listOf(recap, intro, communityCredits),
            mergeSegments(server = listOf(recap, intro), community = listOf(communityIntro, communityCredits)),
        )
        assertEquals(listOf(communityIntro), mergeSegments(server = emptyList(), community = listOf(communityIntro)))
        assertEquals(segments, mergeSegments(server = segments, community = emptyList()))
    }
}

class SegmentRetryTest {
    private val intro = MediaSegment(SegmentType.INTRO, startMs = 60_000, endMs = 120_000)

    private fun run(answers: List<() -> List<MediaSegment>>, waits: MutableList<Long>): Pair<List<MediaSegment>, Int> {
        var calls = 0
        val got = kotlinx.coroutines.runBlocking {
            fetchSegmentsWithRetry(
                fetch = { answers[calls++]() },
                delaysMs = listOf(5L, 15L, 40L),
                wait = { waits += it },
            )
        }
        return got to calls
    }

    @Test
    fun firstAnswerWithSegmentsIsKept() {
        val waits = mutableListOf<Long>()
        val (got, calls) = run(listOf({ listOf(intro) }), waits)
        assertEquals(listOf(intro), got)
        assertEquals(1, calls)
        assertEquals(emptyList<Long>(), waits)
    }

    @Test
    fun asksAgainWhileTheServerHasNoneYet() {
        val waits = mutableListOf<Long>()
        val (got, calls) = run(listOf({ emptyList() }, { error("network") }, { listOf(intro) }), waits)
        assertEquals(listOf(intro), got)
        assertEquals(3, calls)
        assertEquals(listOf(5L, 15L), waits)
    }

    @Test
    fun givesUpAfterTheLastDelay() {
        val waits = mutableListOf<Long>()
        val (got, calls) = run(List(4) { { emptyList<MediaSegment>() } }, waits)
        assertEquals(emptyList<MediaSegment>(), got)
        assertEquals(4, calls)
        assertEquals(listOf(5L, 15L, 40L), waits)
    }
}
