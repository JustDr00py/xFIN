package com.xfin.data.sources

import com.xfin.core.model.CastMember
import org.junit.Assert.assertEquals
import org.junit.Test

class SimilarTest {

    private fun c(key: String, genres: List<String> = emptyList(), rating: Float? = null) =
        SimilarCandidate(key, key, genres, rating)

    @Test
    fun `more shared genres rank first, then rating`() {
        val result = rankSimilar(
            genres = listOf("Action", "Sci-Fi"),
            byGenre = listOf(
                c("action-only-high", listOf("Action"), 9f),
                c("both-low", listOf("action", "Sci-Fi"), 5f),
                c("both-high", listOf("Action", "Sci-Fi", "Drama"), 8f),
                c("action-only-unrated", listOf("Action")),
            ),
            fill = emptyList(),
            excludeKey = "self",
            limit = 10,
        )
        assertEquals(listOf("both-high", "both-low", "action-only-high", "action-only-unrated"), result)
    }

    @Test
    fun `the title itself and non-matching genre hits are left out`() {
        val result = rankSimilar(
            genres = listOf("Drama"),
            // LIKE '%Drama%' also matches "Melodrama"; only exact genres count.
            byGenre = listOf(c("self", listOf("Drama")), c("melo", listOf("Melodrama")), c("other", listOf("Drama"))),
            fill = emptyList(),
            excludeKey = "self",
            limit = 10,
        )
        assertEquals(listOf("other"), result)
    }

    @Test
    fun `category titles fill up without repeats, to the limit`() {
        val result = rankSimilar(
            genres = listOf("Comedy"),
            byGenre = listOf(c("a", listOf("Comedy"))),
            fill = listOf(c("self"), c("a"), c("b"), c("c"), c("d")),
            excludeKey = "self",
            limit = 3,
        )
        assertEquals(listOf("a", "b", "c"), result)
    }

    @Test
    fun `no genres falls back to the category alone`() {
        val result = rankSimilar(emptyList(), emptyList(), listOf(c("b"), c("c")), excludeKey = "self", limit = 20)
        assertEquals(listOf("b", "c"), result)
    }

    @Test
    fun `xtream people list actors then directors`() {
        val people = xtreamPeople(listOf("A", "B"), listOf("D"))
        assertEquals(listOf("A", "B", "D"), people.map { it.name })
        assertEquals(
            listOf(CastMember.Kind.ACTOR, CastMember.Kind.ACTOR, CastMember.Kind.DIRECTOR),
            people.map { it.kind },
        )
    }
}
