package com.xfin.data.iptv.xtream

import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class XtreamParsingTest {

    private fun json(text: String) = XtreamParsing.json.parseToJsonElement(text)

    @Test
    fun `account accepts string typed numbers`() {
        val account = XtreamParsing.account(
            json("""{"user_info":{"auth":1,"status":"Active","exp_date":"1767225600","max_connections":"2"}}"""),
        )
        assertEquals(1767225600000L, account.expiresAt)
        assertEquals(2, account.maxConnections)
    }

    @Test(expected = XtreamAuthException::class)
    fun `auth zero is rejected`() {
        XtreamParsing.account(json("""{"user_info":{"auth":0}}"""))
    }

    @Test(expected = XtreamAuthException::class)
    fun `expired account is rejected`() {
        XtreamParsing.account(json("""{"user_info":{"auth":1,"status":"Expired"}}"""))
    }

    @Test
    fun `live stream maps lenient fields`() {
        val stream = XtreamParsing.liveStream(
            json(
                """{"num":"3","name":" News ","stream_id":"101","stream_icon":"","epg_channel_id":null,
                "category_id":"7","tv_archive":"1","tv_archive_duration":"5"}""",
            ),
        )!!
        assertEquals(101L, stream.streamId)
        assertEquals(3, stream.number)
        assertEquals("News", stream.name)
        assertNull(stream.icon)
        assertNull(stream.epgChannelId)
        assertEquals(5, stream.archiveDays)
    }

    @Test
    fun `stream without id is skipped`() {
        assertNull(XtreamParsing.liveStream(json("""{"name":"x"}""") as JsonElement))
    }

    @Test
    fun `credentials are normalized from playlist link`() {
        val creds = XtreamCredentials.normalize("example.com:8080/get.php?username=u&password=p&type=m3u", "", "")!!
        assertEquals("http://example.com:8080", creds.baseUrl)
        assertEquals("u", creds.username)
        assertEquals("p", creds.password)
    }

    @Test
    fun `stream url encodes credentials`() {
        val creds = XtreamCredentials("http://h:80", "user", "p/w")
        assertEquals("http://h:80/live/user/p%2Fw/9.ts", XtreamClient.liveStreamUrl(creds, "9", "ts"))
    }

    @Test
    fun `category icon is optional`() {
        val categories = XtreamParsing.categories(
            json(
                """[
                {"category_id":"12","category_name":"Sports","parent_id":0,"category_icon":"https://my-host/logos/uploads/sports.png"},
                {"category_id":"13","category_name":"News","parent_id":0},
                {"category_id":"14","category_name":"Kids","category_icon":""},
                {"category_id":"15","category_name":"Music","category_icon":null},
                {"category_id":"16","category_name":"Docs","category_icon":"/relative.png"}
                ]""",
            ),
        )
        assertEquals(listOf("12", "13", "14", "15", "16"), categories.map { it.id })
        assertEquals("https://my-host/logos/uploads/sports.png", categories[0].icon)
        assertEquals(listOf(null, null, null, null), categories.drop(1).map { it.icon })
    }

    @Test
    fun `movie and series info carry tmdb and imdb ids`() {
        val movie = XtreamVodParsing.movieInfo(json("""{"info":{"tmdb_id":603,"imdb_id":"tt0133093"},"movie_data":{}}"""))
        assertEquals("603", movie?.tmdbId)
        assertEquals("tt0133093", movie?.imdbId)
        val series = XtreamVodParsing.seriesInfo(json("""{"info":{"tmdb":"71728"},"episodes":{}}"""))
        assertEquals("71728", series?.tmdbId)
        assertNull(series?.imdbId)
    }

    @Test
    fun `blank or zero tmdb ids are unknown`() {
        assertNull(XtreamVodParsing.movieInfo(json("""{"info":{"tmdb_id":"0","imdb_id":""}}"""))?.tmdbId)
        assertNull(XtreamVodParsing.movieInfo(json("""{"info":{"tmdb_id":""}}"""))?.tmdbId)
        assertNull(XtreamVodParsing.seriesInfo(json("""{"info":{"tmdb":"n/a"}}"""))?.tmdbId)
    }

    @Test
    fun `movie info splits cast and director lists`() {
        val movie = XtreamVodParsing.movieInfo(
            json("""{"info":{"cast":"Keanu Reeves,  Laurence   Fishburne , Carrie-Anne Moss,Keanu Reeves","director":"Lana Wachowski, Lilly Wachowski"}}"""),
        )
        assertEquals(listOf("Keanu Reeves", "Laurence Fishburne", "Carrie-Anne Moss"), movie?.cast)
        assertEquals(listOf("Lana Wachowski", "Lilly Wachowski"), movie?.directors)
    }

    @Test
    fun `series info reads actors when cast is missing and drops placeholders`() {
        val series = XtreamVodParsing.seriesInfo(json("""{"info":{"cast":"","actors":"Bryan Cranston / Aaron Paul","director":"N/A"},"episodes":{}}"""))
        assertEquals(listOf("Bryan Cranston", "Aaron Paul"), series?.cast)
        assertEquals(emptyList<String>(), series?.directors)
    }

    @Test
    fun `movie list keeps genre when the provider sends it`() {
        assertEquals("Action, Drama", XtreamVodParsing.movie(json("""{"stream_id":1,"name":"X","genre":"Action, Drama"}"""))?.genre)
        assertNull(XtreamVodParsing.movie(json("""{"stream_id":1,"name":"X"}"""))?.genre)
    }
}
