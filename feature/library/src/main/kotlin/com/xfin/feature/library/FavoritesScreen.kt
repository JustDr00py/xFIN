package com.xfin.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.xfin.core.designsystem.component.EmptyState
import com.xfin.core.designsystem.component.LocalIsTv
import com.xfin.core.model.MediaItem
import com.xfin.core.model.MediaKind
import com.xfin.data.library.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class FavoritesState(
    val movies: List<MediaItem> = emptyList(),
    val shows: List<MediaItem> = emptyList(),
    /** Source names for the poster badge, only when there's more than one source. */
    val sources: Map<Long, String> = emptyMap(),
    val loading: Boolean = true,
) {
    val isEmpty get() = movies.isEmpty() && shows.isEmpty()
}

/** Favorite movies and shows from every source in one place: Jellyfin's own, or kept on the device for IPTV. */
@HiltViewModel
class FavoritesViewModel @Inject constructor(private val library: LibraryRepository) : ViewModel() {
    private val _state = MutableStateFlow(FavoritesState())
    val state: StateFlow<FavoritesState> = _state.asStateFlow()
    private var loadJob: Job? = null

    /** Reloads; called on every visit, since favorites change on a title's page (or in another Jellyfin app). */
    fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val servers = library.observeServers().first()
            // One unreachable server shouldn't hide the others' favorites.
            val items = servers.map { s -> async { runCatching { library.favorites(s.id, LIMIT) }.getOrDefault(emptyList()) } }
                .awaitAll().flatten()
                .sortedBy { it.name.lowercase() }
            _state.value = FavoritesState(
                movies = items.filter { it.kind == MediaKind.MOVIE },
                shows = items.filter { it.kind == MediaKind.SERIES },
                sources = if (servers.size > 1) servers.associate { it.id to it.name } else emptyMap(),
                loading = false,
            )
        }
    }

    private companion object {
        const val LIMIT = 500
    }
}

@Composable
internal fun FavoritesScreen(
    onOpenItem: (sourceId: Long, itemId: String) -> Unit,
    viewModel: FavoritesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isTv = LocalIsTv.current
    val firstFocus = remember { FocusRequester() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.load() }

    when {
        state.loading && state.isEmpty -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        state.isEmpty -> EmptyState(
            icon = Icons.Rounded.FavoriteBorder,
            title = "No favorites yet",
            message = "Open a movie or show and choose Add to favorites. They'll all be collected here.",
            modifier = Modifier.fillMaxSize(),
        )
        else -> LazyVerticalGrid(
            columns = GridCells.Adaptive(if (isTv) 124.dp else 112.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = if (isTv) 32.dp else 16.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(if (isTv) 24.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(if (isTv) 24.dp else 16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "title", span = { GridItemSpan(maxLineSpan) }) {
                Text("Favorites", style = MaterialTheme.typography.headlineSmall)
            }
            val first = (state.movies.firstOrNull() ?: state.shows.firstOrNull())?.let { it.sourceId to it.id }
            section("Movies", state.movies, state.sources, first, firstFocus, onOpenItem)
            section("Shows", state.shows, state.sources, first, firstFocus, onOpenItem)
        }
    }
    // On TV, land on the first title so the remote can move through them right away.
    LaunchedEffect(state.isEmpty) {
        if (isTv && !state.isEmpty) runCatching { firstFocus.requestFocus() }
    }
}

private fun LazyGridScope.section(
    title: String,
    items: List<MediaItem>,
    sources: Map<Long, String>,
    first: Pair<Long, String>?,
    firstFocus: FocusRequester,
    onOpenItem: (sourceId: Long, itemId: String) -> Unit,
) {
    if (items.isEmpty()) return
    item(key = "header-$title", span = { GridItemSpan(maxLineSpan) }) {
        Text(
            "$title · ${items.size}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
    // Ids are only unique within a source.
    items(items, key = { "${it.sourceId}|${it.id}" }) { item ->
        PosterCard(
            item,
            width = Dp.Unspecified,
            onClick = { onOpenItem(item.sourceId, item.id) },
            badge = sources[item.sourceId],
            modifier = if (first == item.sourceId to item.id) Modifier.focusRequester(firstFocus) else Modifier,
        )
    }
}
