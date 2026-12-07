package com.xfin.data.library

import androidx.paging.PagingData
import com.xfin.core.model.LibraryCategory
import com.xfin.core.model.LibraryView
import com.xfin.core.model.MediaItem
import com.xfin.core.model.MediaKind
import com.xfin.core.model.MediaSegment
import com.xfin.core.model.Source
import com.xfin.core.model.SourceType
import com.xfin.core.model.VodStream
import com.xfin.data.jellyfin.JellyfinRepository
import com.xfin.data.jellyfin.LibrarySort
import com.xfin.data.sources.SkipPreferences
import com.xfin.data.sources.SourceRepository
import com.xfin.data.sources.VodRepository
import com.xfin.data.sources.VodSort
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One library over every on-demand source: Jellyfin servers and Xtream providers' movies and
 * series. Screens talk only to this; each call is routed by the source's type.
 */
@Singleton
class LibraryRepository @Inject constructor(
    private val jellyfin: JellyfinRepository,
    private val vod: VodRepository,
    private val sources: SourceRepository,
    private val introDb: IntroDbClient,
    private val skipPrefs: SkipPreferences,
) {
    private val types = ConcurrentHashMap<Long, SourceType>()

    /** Sources with something to browse: Jellyfin servers and Xtream providers that have VOD. */
    fun observeServers(): Flow<List<Source>> = sources.observeSources().map { list ->
        list.onEach { types[it.id] = it.type }
            .filter { it.type == SourceType.JELLYFIN || it.type == SourceType.XTREAM && it.vodMovieCount + it.vodSeriesCount > 0 }
    }

    fun observeProgressVersion(): Flow<Long> = vod.observeProgressVersion()

    suspend fun views(sourceId: Long): List<LibraryView> = if (isVod(sourceId)) {
        val source = sources.observeSources().first().firstOrNull { it.id == sourceId }
        buildList {
            if ((source?.vodMovieCount ?: 0) > 0) add(LibraryView(VIEW_MOVIES, sourceId, "Movies", "movies", null))
            if ((source?.vodSeriesCount ?: 0) > 0) add(LibraryView(VIEW_SERIES, sourceId, "Series", "tvshows", null))
        }
    } else {
        jellyfin.views(sourceId)
    }

    suspend fun resume(sourceId: Long, limit: Int = 20): List<MediaItem> =
        if (isVod(sourceId)) vod.inProgress(sourceId, limit) else jellyfin.resume(sourceId, limit)

    suspend fun nextUp(sourceId: Long, limit: Int = 20): List<MediaItem> =
        if (isVod(sourceId)) emptyList() else jellyfin.nextUp(sourceId, limit)

    suspend fun latest(sourceId: Long, viewId: String, limit: Int = 24): List<MediaItem> =
        if (isVod(sourceId)) vod.latest(sourceId, viewKind(viewId), limit) else jellyfin.latest(sourceId, viewId, limit)

    fun pagedItems(sourceId: Long, view: LibraryView, sort: LibrarySort): Flow<PagingData<MediaItem>> =
        if (view.id == VIEW_MOVIES || view.id == VIEW_SERIES) {
            vod.paged(sourceId, viewKind(view.id), sort.toVod())
        } else {
            jellyfin.pagedItems(sourceId, view, sort)
        }

    /** All movies or all shows of a source; [favoritesOnly] narrows it to the user's favorites. */
    suspend fun pagedAll(sourceId: Long, kind: MediaKind, sort: LibrarySort, favoritesOnly: Boolean = false): Flow<PagingData<MediaItem>> =
        when {
            !isVod(sourceId) -> jellyfin.pagedAll(sourceId, kind, sort, favoritesOnly)
            favoritesOnly -> vod.pagedFavorites(sourceId, kind)
            else -> vod.paged(sourceId, kind, sort.toVod())
        }

    /** Shelves for the Movies and Series tabs: the provider's categories (Xtream) or genres (Jellyfin). */
    suspend fun categories(sourceId: Long, kind: MediaKind): List<LibraryCategory> =
        if (isVod(sourceId)) vod.categories(sourceId, kind) else jellyfin.genres(sourceId, kind)

    /** The first titles of a category, for its row. */
    suspend fun categoryItems(sourceId: Long, kind: MediaKind, categoryId: String, sort: LibrarySort, limit: Int = 20): List<MediaItem> =
        if (isVod(sourceId)) {
            vod.categoryItems(sourceId, kind, categoryId, sort.toVod(), limit)
        } else {
            jellyfin.genreItems(sourceId, kind, categoryId, sort, limit)
        }

    /** Every title in a category, for its "View all" grid. */
    suspend fun pagedCategory(sourceId: Long, kind: MediaKind, categoryId: String, sort: LibrarySort): Flow<PagingData<MediaItem>> =
        if (isVod(sourceId)) vod.pagedCategory(sourceId, kind, categoryId, sort.toVod()) else jellyfin.pagedGenre(sourceId, kind, categoryId, sort)

    /** Recently added movies or shows across a source, for the top row. */
    suspend fun latestOf(sourceId: Long, kind: MediaKind, limit: Int = 20): List<MediaItem> =
        if (isVod(sourceId)) vod.latest(sourceId, kind, limit) else jellyfin.latestOf(sourceId, kind, limit)

    /** Favorite movies and shows: Jellyfin's own (synced with its other apps), or kept on the device for Xtream. */
    suspend fun favorites(sourceId: Long, limit: Int = 24): List<MediaItem> =
        if (isVod(sourceId)) vod.favorites(sourceId, limit) else jellyfin.favorites(sourceId, limit)

    suspend fun setFavorite(item: MediaItem, favorite: Boolean) =
        if (isVod(item.sourceId)) vod.setFavorite(item, favorite) else jellyfin.setFavorite(item.sourceId, item.id, favorite)

    suspend fun search(sourceId: Long, term: String): List<MediaItem> =
        if (isVod(sourceId)) vod.search(sourceId, term) else jellyfin.search(sourceId, term)

    suspend fun item(sourceId: Long, itemId: String): MediaItem =
        if (isVod(sourceId)) vod.item(sourceId, itemId) else jellyfin.item(sourceId, itemId)

    /**
     * Titles a cast or crew member is in, for their page. Only media servers know who is in what;
     * Xtream cast is plain names, so it has no [CastMember.id] to ask with.
     */
    suspend fun personItems(sourceId: Long, personId: String): List<MediaItem> =
        if (isVod(sourceId)) emptyList() else jellyfin.personItems(sourceId, personId)

    /** "More like this" for a details page: titles from the same source, never [item] itself. */
    suspend fun similar(item: MediaItem, limit: Int = 20): List<MediaItem> =
        if (isVod(item.sourceId)) vod.similar(item.sourceId, item, limit) else jellyfin.similar(item.sourceId, item, limit)

    suspend fun seasons(sourceId: Long, seriesId: String): List<MediaItem> =
        if (isVod(sourceId)) vod.seasons(sourceId, seriesId) else jellyfin.seasons(sourceId, seriesId)

    suspend fun episodes(sourceId: Long, seriesId: String, seasonId: String): List<MediaItem> =
        if (isVod(sourceId)) vod.episodes(sourceId, seriesId, seasonId) else jellyfin.episodes(sourceId, seriesId, seasonId)

    suspend fun seriesNextEpisode(sourceId: Long, seriesId: String): MediaItem? =
        if (isVod(sourceId)) vod.nextEpisodeOf(sourceId, seriesId) else jellyfin.seriesNextEpisode(sourceId, seriesId)

    suspend fun nextEpisode(sourceId: Long, seriesId: String, episodeId: String): MediaItem? =
        if (isVod(sourceId)) vod.nextEpisodeAfter(sourceId, seriesId, episodeId) else jellyfin.nextEpisode(sourceId, seriesId, episodeId)

    suspend fun setPlayed(item: MediaItem, played: Boolean) =
        if (isVod(item.sourceId)) vod.setPlayed(item, played) else jellyfin.setPlayed(item.sourceId, item.id, played)

    suspend fun playback(
        sourceId: Long,
        itemId: String,
        startMs: Long,
        allowDirect: Boolean = true,
        mediaSourceId: String? = null,
    ): VodStream = if (isVod(sourceId)) {
        vod.stream(sourceId, itemId, startMs, versionId = mediaSourceId)
    } else {
        jellyfin.playback(sourceId, itemId, startMs, allowDirect = allowDirect, mediaSourceId = mediaSourceId)
    }

    /** Intro, recap and credits markers to offer skipping; provider VOD has none. */
    suspend fun segments(sourceId: Long, itemId: String): List<MediaSegment> =
        if (isVod(sourceId)) emptyList() else jellyfin.segments(sourceId, itemId)

    /**
     * Crowd-sourced markers from TheIntroDB for a movie or episode playing a file of [durationMs],
     * found by the ids the server or provider has for it. Empty when turned off in settings, when
     * the title has no ids, or when nobody has submitted it.
     */
    suspend fun communitySegments(item: MediaItem, durationMs: Long?): List<MediaSegment> {
        if (!skipPrefs.useIntroDb.value) return emptyList()
        val episode = item.kind == MediaKind.EPISODE
        if (!episode && item.kind != MediaKind.MOVIE) return emptyList()
        val idsOf = if (episode) item.seriesId ?: return emptyList() else item.id
        val ids = (if (isVod(item.sourceId)) vod.externalIds(item.sourceId, item.id) else jellyfin.externalIds(item.sourceId, idsOf))
        android.util.Log.i("xFIN-vod", "introdb ids for ${item.seriesName ?: item.name} ${item.episodeLabel.orEmpty()}: $ids")
        if (ids == null) return emptyList()
        val query = IntroDbQuery(
            ids = ids,
            season = if (episode) item.seasonNumber ?: return emptyList() else null,
            episode = if (episode) item.episodeNumber ?: return emptyList() else null,
            durationMs = durationMs,
        )
        return introDb.segments(query)
    }

    /** Whether a failed direct play can be retried as a server transcode. */
    suspend fun canTranscode(sourceId: Long): Boolean = !isVod(sourceId)

    suspend fun reportStart(stream: VodStream, positionMs: Long) {
        if (!isVod(stream.sourceId)) jellyfin.reportStart(stream, positionMs)
    }

    suspend fun reportProgress(stream: VodStream, item: MediaItem?, positionMs: Long, durationMs: Long, paused: Boolean) {
        if (isVod(stream.sourceId)) {
            if (item != null && positionMs > 0) vod.saveProgress(item, positionMs, durationMs)
        } else {
            jellyfin.reportProgress(stream, positionMs, paused)
        }
    }

    suspend fun reportStopped(stream: VodStream, item: MediaItem?, positionMs: Long, durationMs: Long) {
        if (isVod(stream.sourceId)) {
            if (item != null && positionMs > 0) vod.saveProgress(item, positionMs, durationMs)
        } else {
            jellyfin.reportStopped(stream, positionMs)
        }
    }

    private suspend fun isVod(sourceId: Long): Boolean {
        val type = types[sourceId] ?: sources.observeSources().first().onEach { types[it.id] = it.type }
            .firstOrNull { it.id == sourceId }?.type
        return type == SourceType.XTREAM || type == SourceType.M3U
    }

    private fun viewKind(viewId: String) = if (viewId == VIEW_SERIES) MediaKind.SERIES else MediaKind.MOVIE

    private fun LibrarySort.toVod() = when (this) {
        LibrarySort.NAME -> VodSort.NAME
        LibrarySort.ADDED -> VodSort.ADDED
        LibrarySort.YEAR -> VodSort.YEAR
        LibrarySort.RATING -> VodSort.RATING
    }

    private companion object {
        const val VIEW_MOVIES = "xtream-movies"
        const val VIEW_SERIES = "xtream-series"
    }
}
