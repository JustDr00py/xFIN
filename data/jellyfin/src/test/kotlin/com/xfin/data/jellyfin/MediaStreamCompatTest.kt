package com.xfin.data.jellyfin

import kotlinx.serialization.SerializationException
import org.jellyfin.sdk.api.client.util.ApiSerializer
import org.jellyfin.sdk.model.api.PlaybackInfoResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class MediaStreamCompatTest {

    private fun playbackInfo(streamExtra: String = "") = """
        {"MediaSources":[{"Protocol":"Http","Type":"Default","IsRemote":false,"ReadAtNativeFramerate":false,
        "IgnoreDts":false,"IgnoreIndex":false,"GenPtsInput":false,"SupportsTranscoding":true,
        "SupportsDirectStream":true,"SupportsDirectPlay":true,"IsInfiniteStream":false,"RequiresOpening":false,
        "RequiresClosing":false,"RequiresLooping":false,"SupportsProbing":true,"TranscodingSubProtocol":"http",
        "HasSegments":false,"Bitrate":5000000,"MediaStreams":[{"Type":"Video","Index":0,"IsInterlaced":false,
        "IsDefault":true,"IsForced":false,"IsHearingImpaired":false,"IsExternal":false,
        "IsTextSubtitleStream":false,"SupportsExternalStream":false$streamExtra}]}]}
    """.trimIndent()

    private fun decode(json: String) =
        ApiSerializer.json.decodeFromString(PlaybackInfoResponse.serializer(), json).mediaSources.single()

    @Test
    fun `a stream without IsOriginal decodes once filled in`() {
        assertThrows(SerializationException::class.java) { decode(playbackInfo()) }
        val source = decode(fillMissingIsOriginal(playbackInfo()))
        assertEquals(false, source.mediaStreams!!.single().isOriginal)
        assertEquals(5_000_000, source.bitrate)
    }

    @Test
    fun `a server's own value is kept`() {
        val source = decode(fillMissingIsOriginal(playbackInfo(""","IsOriginal":true""")))
        assertEquals(true, source.mediaStreams!!.single().isOriginal)
    }

    @Test
    fun `other responses are left alone`() {
        for (json in listOf("""{"Items":[]}""", "", """{"MediaStreams":[""")) assertSame(json, fillMissingIsOriginal(json))
    }
}
