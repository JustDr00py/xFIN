package com.xfin.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.xfin.core.designsystem.component.LocalIsTv
import com.xfin.core.model.MediaItem
import com.xfin.data.library.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class PersonState(val items: List<MediaItem> = emptyList(), val loading: Boolean = true, val error: String? = null)

/** A cast or crew member's page: their movies and shows on the same server. */
@HiltViewModel
class PersonViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val library: LibraryRepository,
) : ViewModel() {
    val route = savedState.toRoute<PersonRoute>()

    private val _state = MutableStateFlow(PersonState())
    val state: StateFlow<PersonState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            _state.value = runCatching { library.personItems(route.sourceId, route.personId) }.fold(
                onSuccess = { PersonState(items = it, loading = false) },
                onFailure = { PersonState(loading = false, error = it.message ?: "Couldn't load their titles") },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PersonScreen(
    onOpenItem: (sourceId: Long, itemId: String) -> Unit,
    onBack: () -> Unit,
    viewModel: PersonViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val route = viewModel.route
    val isTv = LocalIsTv.current
    val firstFocus = remember { FocusRequester() }

    Scaffold(
        topBar = {
            TopAppBar(
                // The header below shows the name with the photo.
                title = {},
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(if (isTv) 124.dp else 112.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(if (isTv) 24.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(if (isTv) 24.dp else 16.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                PersonHeader(route, state)
            }
            items(state.items, key = { it.id }) { item ->
                val first = item.id == state.items.firstOrNull()?.id
                PosterCard(
                    item,
                    width = Dp.Unspecified,
                    onClick = { onOpenItem(item.sourceId, item.id) },
                    modifier = if (first) Modifier.focusRequester(firstFocus) else Modifier,
                )
            }
        }
    }
    // On TV, land on the first title so the remote can start moving through them right away.
    LaunchedEffect(state.items.isNotEmpty()) {
        if (isTv && state.items.isNotEmpty()) runCatching { firstFocus.requestFocus() }
    }
}

@Composable
private fun PersonHeader(route: PersonRoute, state: PersonState) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Box(Modifier.size(96.dp).clip(CircleShape)) {
            Artwork(route.imageUrl, route.name, Modifier.fillMaxSize(), fallback = initials(route.name))
        }
        Column {
            Text(route.name, style = MaterialTheme.typography.headlineSmall)
            val line = when {
                state.loading -> null
                state.error != null -> state.error
                state.items.isEmpty() -> "Nothing else of theirs in your library"
                state.items.size == 1 -> "1 title in your library"
                else -> "${state.items.size} titles in your library"
            }
            line?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (state.loading) CircularProgressIndicator(Modifier.padding(top = 8.dp).size(24.dp), strokeWidth = 3.dp)
        }
    }
}
