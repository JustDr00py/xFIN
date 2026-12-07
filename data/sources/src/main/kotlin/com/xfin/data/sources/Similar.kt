package com.xfin.data.sources

import com.xfin.core.model.CastMember

/** One title considered for "More like this". */
internal data class SimilarCandidate<T>(val value: T, val key: String, val genres: List<String>, val rating: Float?)

/**
 * Picks "More like this" titles: those sharing the most of [genres] first, then by rating; then
 * [fill] (titles from the same category, already in the order to show them) until [limit]. Each
 * [SimilarCandidate.key] appears once and [excludeKey] (the title itself) never does.
 */
internal fun <T> rankSimilar(
    genres: List<String>,
    byGenre: List<SimilarCandidate<T>>,
    fill: List<SimilarCandidate<T>>,
    excludeKey: String,
    limit: Int,
): List<T> {
    val wanted = genres.map { it.lowercase() }.toSet()
    val ranked = byGenre
        .map { c -> c to c.genres.count { it.lowercase() in wanted } }
        .filter { (_, shared) -> shared > 0 }
        .sortedWith(compareByDescending<Pair<SimilarCandidate<T>, Int>> { it.second }.thenByDescending { it.first.rating ?: -1f })
        .map { it.first }
    return (ranked + fill)
        .filter { it.key != excludeKey }
        .distinctBy { it.key }
        .take(limit)
        .map { it.value }
}

/** Cast and crew from an Xtream provider's plain-text lists: actors in billing order, then directors. */
internal fun xtreamPeople(cast: List<String>, directors: List<String>): List<CastMember> =
    (cast.map { CastMember(name = it) } + directors.map { CastMember(name = it, kind = CastMember.Kind.DIRECTOR) })
        .take(MAX_XTREAM_PEOPLE)

private const val MAX_XTREAM_PEOPLE = 30
