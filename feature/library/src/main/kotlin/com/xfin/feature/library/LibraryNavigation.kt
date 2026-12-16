package com.xfin.feature.library

import androidx.compose.runtime.Composable
import androidx.lifecycle.SavedStateHandle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.xfin.core.model.MediaKind
import kotlinx.serialization.Serializable

@Serializable
data object LibraryRoute

@Serializable
data class LibraryGridRoute(val sourceId: Long, val viewId: String, val name: String, val collectionType: String?)

/** A row of the Movies or Series tab in full; [categoryId] null is every title. [kind] and [sort] are enum names. */
@Serializable
data class CategoryGridRoute(val sourceId: Long, val kind: String, val categoryId: String?, val name: String, val sort: String)

@Serializable
data class ItemRoute(val sourceId: Long, val itemId: String)

/** A cast or crew member's titles on [sourceId]; [name] and [imageUrl] show while they load. */
@Serializable
data class PersonRoute(val sourceId: Long, val personId: String, val name: String, val imageUrl: String? = null)

/**
 * Asks the title page owning this handle to reopen the version picker for [itemId] (the title or one
 * of its episodes), marking [failedVersionId] as the one that didn't play.
 */
fun SavedStateHandle.requestVersionRetry(itemId: String, failedVersionId: String, startMs: Long) {
    set(RETRY_FAILED_VERSION, failedVersionId)
    set(RETRY_START_MS, startMs)
    // Set last: the page reacts to this key.
    set(RETRY_ITEM, itemId)
}

internal const val RETRY_ITEM = "versionRetry.itemId"
internal const val RETRY_FAILED_VERSION = "versionRetry.failedVersionId"
internal const val RETRY_START_MS = "versionRetry.startMs"

@Serializable
data object MoviesRoute

@Serializable
data object ShowsRoute

/** Favorite movies and shows from every source. */
@Serializable
data object FavoritesRoute

/** [scope] is a [SearchScope] name; Library by default so huge channel lists don't drown titles. */
@Serializable
data class SearchRoute(val scope: String = SearchScope.LIBRARY.name)

fun NavGraphBuilder.libraryScreens(
    onOpenItem: (sourceId: Long, itemId: String) -> Unit,
    onOpenLibrary: (LibraryGridRoute) -> Unit,
    onOpenCategory: (CategoryGridRoute) -> Unit,
    onOpenPerson: (PersonRoute) -> Unit,
    onPlay: (sourceId: Long, itemId: String, startMs: Long, mediaSourceId: String?) -> Unit,
    onConnect: () -> Unit,
    onSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlayChannel: (channelId: Long) -> Unit,
    onOpenGuide: () -> Unit,
    onBack: () -> Unit,
    shell: @Composable (content: @Composable () -> Unit) -> Unit,
) {
    composable<LibraryRoute> {
        shell {
            LibraryHomeScreen(
                onOpenItem = onOpenItem,
                onOpenLibrary = onOpenLibrary,
                onPlay = onPlay,
                onConnect = onConnect,
                onSearch = onSearch,
                onOpenSettings = onOpenSettings,
                onPlayChannel = onPlayChannel,
                onOpenGuide = onOpenGuide,
            )
        }
    }
    composable<MoviesRoute> {
        shell { CatalogScreen(MediaKind.MOVIE, onOpenItem = onOpenItem, onOpenCategory = onOpenCategory, onSearch = onSearch, onConnect = onConnect, onOpenSettings = onOpenSettings) }
    }
    composable<ShowsRoute> {
        shell { CatalogScreen(MediaKind.SERIES, onOpenItem = onOpenItem, onOpenCategory = onOpenCategory, onSearch = onSearch, onConnect = onConnect, onOpenSettings = onOpenSettings) }
    }
    composable<FavoritesRoute> {
        shell { FavoritesScreen(onOpenItem = onOpenItem) }
    }
    composable<SearchRoute> {
        SearchScreen(onOpenItem = onOpenItem, onPlayChannel = onPlayChannel, onBack = onBack)
    }
    composable<LibraryGridRoute> {
        LibraryGridScreen(onOpenItem = onOpenItem, onBack = onBack)
    }
    composable<CategoryGridRoute> {
        CategoryGridScreen(onOpenItem = onOpenItem, onBack = onBack)
    }
    composable<ItemRoute> {
        ItemDetailScreen(onOpenItem = onOpenItem, onOpenPerson = onOpenPerson, onPlay = onPlay, onBack = onBack)
    }
    composable<PersonRoute> {
        PersonScreen(onOpenItem = onOpenItem, onBack = onBack)
    }
}
