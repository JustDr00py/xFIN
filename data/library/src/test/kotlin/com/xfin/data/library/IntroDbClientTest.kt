package com.xfin.data.library

import com.xfin.core.model.ExternalIds
import com.xfin.core.model.MediaSegment
import com.xfin.core.model.SegmentType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntroDbClientTest {

    @Test
    fun episodeUrlPrefersTvdbAndCarriesNumbersAndLength() {
        val url = IntroDbClient.urlFor(
            IntroDbQuery(ExternalIds(tvdb = "328724", tmdb = "71728"), season = 2, episode = 3, durationMs = 1_211_000),
        )
        assertEquals(
            "https://api.theintrodb.org/v4/media?tvdb_id=328724&season=2&episode=3&duration_ms=1211000&details=true",
            url,
        )
    }

    @Test
    fun movieUrlUsesTmdbThenImdb() {
        assertEquals(
            "https://api.theintrodb.org/v4/media?tmdb_id=603&details=true",
            IntroDbClient.urlFor(IntroDbQuery(ExternalIds(tmdb = "603", imdb = "tt0133093"))),
        )
        assertEquals(
            "https://api.theintrodb.org/v4/media?imdb_id=tt0133093&details=true",
            IntroDbClient.urlFor(IntroDbQuery(ExternalIds(imdb = "tt0133093"))),
        )
    }

    @Test
    fun noUrlWithoutIdsOrWithHalfAnEpisode() {
        assertNull(IntroDbClient.urlFor(IntroDbQuery(ExternalIds())))
        assertNull(IntroDbClient.urlFor(IntroDbQuery(ExternalIds(tvdb = "1"), season = 1, episode = null)))
    }

    @Test
    fun parsesMarkersAndRunsOpenCreditsToTheEnd() {
        val body = """{"tvdb_id":328724,"type":"tv","season":2,"episode":3,"group_duration_ms":1219000,
            "intro":[{"start_ms":76568,"end_ms":91934,"confidence":0.85,"submission_count":7}],
            "credits":[{"start_ms":1192542,"end_ms":null}]}"""
        assertEquals(
            listOf(
                MediaSegment(SegmentType.INTRO, 76_568, 91_934),
                MediaSegment(SegmentType.OUTRO, 1_192_542, 1_211_000),
            ),
            IntroDbClient.parseSegments(body, durationMs = 1_211_000),
        )
    }

    @Test
    fun openStartIsTheBeginning() {
        val body = """{"type":"movie","intro":[{"start_ms":null,"end_ms":40000}]}"""
        assertEquals(listOf(MediaSegment(SegmentType.INTRO, 0, 40_000)), IntroDbClient.parseSegments(body, durationMs = null))
    }

    @Test
    fun dropsMarkersPastTheEndOfTheFile() {
        // A real answer: one submitter put the credits after the end of the release.
        val body = """{"group_duration_ms":1218000,"credits":[{"start_ms":1245000,"end_ms":null}]}"""
        assertTrue(IntroDbClient.parseSegments(body, durationMs = 1_218_000).isEmpty())
    }

    @Test
    fun aReleaseOfADifferentLengthKeepsItsIntroButNotItsCredits() {
        // Real answers for Young Sheldon S7E10: releases 142 s apart share the intro to the second.
        val body = """{"group_duration_ms":1260000,"recap":[{"start_ms":2000,"end_ms":27000}],
            "intro":[{"start_ms":166599,"end_ms":183627}],"credits":[{"start_ms":1228100,"end_ms":null}]}"""
        assertEquals(
            listOf(MediaSegment(SegmentType.RECAP, 2_000, 27_000), MediaSegment(SegmentType.INTRO, 166_599, 183_627)),
            IntroDbClient.parseSegments(body, durationMs = 1_118_000),
        )
        assertEquals(3, IntroDbClient.parseSegments(body, durationMs = 1_255_000).size)
    }

    @Test
    fun openCreditsNeedAKnownLength() {
        val body = """{"credits":[{"start_ms":1000000,"end_ms":null}]}"""
        assertTrue(IntroDbClient.parseSegments(body, durationMs = null).isEmpty())
    }

    @Test
    fun badBodyIsNoMarkers() {
        assertTrue(IntroDbClient.parseSegments("<html>", durationMs = 1_000_000).isEmpty())
        assertTrue(IntroDbClient.parseSegments("""{"error":"no submissions for this media"}""", durationMs = 1_000_000).isEmpty())
    }
}
