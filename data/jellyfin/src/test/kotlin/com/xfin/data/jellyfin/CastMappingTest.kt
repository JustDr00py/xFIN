package com.xfin.data.jellyfin

import com.xfin.core.model.CastMember
import org.jellyfin.sdk.model.api.BaseItemPerson
import org.jellyfin.sdk.model.api.PersonKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.UUID

class CastMappingTest {

    private fun person(name: String?, type: PersonKind, role: String? = null, tag: String? = null) =
        BaseItemPerson(name = name, id = UUID.randomUUID(), role = role, type = type, primaryImageTag = tag)

    private val url: (UUID, String) -> String = { id, tag -> "img/$id?tag=$tag" }

    @Test
    fun `actors keep billing order and come before crew`() {
        val cast = listOf(
            person("Director One", PersonKind.DIRECTOR, role = "Director"),
            person("Lead", PersonKind.ACTOR, role = "Neo"),
            person("Composer", PersonKind.COMPOSER),
            person("Guest", PersonKind.GUEST_STAR, role = "Agent"),
            person("Writer One", PersonKind.WRITER),
        ).toCast(url)
        assertEquals(listOf("Lead", "Guest", "Director One", "Writer One"), cast.map { it.name })
        assertEquals(
            listOf(CastMember.Kind.ACTOR, CastMember.Kind.ACTOR, CastMember.Kind.DIRECTOR, CastMember.Kind.WRITER),
            cast.map { it.kind },
        )
        assertEquals("Neo", cast[0].role)
        // A crew member's "role" is just their job again; the kind says it.
        assertNull(cast[2].role)
    }

    @Test
    fun `headshot url only when the server has an image`() {
        val cast = listOf(person("With", PersonKind.ACTOR, tag = "abc"), person("Without", PersonKind.ACTOR)).toCast(url)
        assertEquals(true, cast[0].imageUrl?.endsWith("?tag=abc"))
        assertNull(cast[1].imageUrl)
    }

    @Test
    fun `each member keeps the server's person id, for their page`() {
        val p = person("Someone", PersonKind.ACTOR)
        assertEquals(p.id.toString(), listOf(p).toCast(url).single().id)
    }

    @Test
    fun `nameless and duplicate entries are dropped and the list is capped`() {
        val many = (1..50).map { person("Actor $it", PersonKind.ACTOR) }
        val cast = (listOf(person(" ", PersonKind.ACTOR), person("Actor 1", PersonKind.ACTOR)) + many).toCast(url)
        assertEquals(MAX_CAST, cast.size)
        assertEquals("Actor 1", cast[0].name)
        assertEquals("Actor 2", cast[1].name)
    }
}
