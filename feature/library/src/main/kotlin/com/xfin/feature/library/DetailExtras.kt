package com.xfin.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xfin.core.designsystem.component.FocusSurface
import com.xfin.core.designsystem.component.LocalIsTv
import com.xfin.core.model.CastMember
import com.xfin.core.model.MediaItem

/** A titled row on the details page, below the overview and episodes. */
@Composable
private fun DetailRow(title: String, gutter: Dp, content: @Composable () -> Unit) {
    Column(Modifier.padding(top = 28.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = gutter, end = gutter, bottom = 12.dp),
        )
        content()
    }
}

/**
 * Cast and crew as round headshots (initials when there is none) with the character or job below.
 * Selecting someone with a source id opens their other titles; on TV every card takes focus so the
 * D-pad can scroll the row.
 */
@Composable
internal fun CastRow(people: List<CastMember>, gutter: Dp, onOpen: (CastMember) -> Unit) {
    if (people.isEmpty()) return
    val isTv = LocalIsTv.current
    val width = if (isTv) 112.dp else 88.dp
    DetailRow("Cast & crew", gutter) {
        LazyRow(
            modifier = Modifier.focusRestorer(),
            contentPadding = PaddingValues(horizontal = gutter),
            horizontalArrangement = Arrangement.spacedBy(if (isTv) 20.dp else 12.dp),
        ) {
            // Names can repeat (an actor who also directs), so the key includes the position.
            itemsIndexed(people, key = { index, p -> "$index:${p.name}" }) { _, person ->
                CastCard(person, width, onClick = { onOpen(person) })
            }
        }
    }
}

@Composable
private fun CastCard(person: CastMember, width: Dp, onClick: () -> Unit) {
    Column(Modifier.width(width), horizontalAlignment = Alignment.CenterHorizontally) {
        val photo: @Composable () -> Unit = {
            Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                if (person.imageUrl != null) {
                    Artwork(person.imageUrl, person.name, Modifier.fillMaxSize(), fallback = initials(person.name))
                } else {
                    Initials(person.name)
                }
            }
        }
        if (LocalIsTv.current) {
            FocusSurface(onClick = onClick, shape = CircleShape, focusedScale = 1.08f) { photo() }
        } else {
            Box(Modifier.clip(CircleShape).then(if (person.id != null) Modifier.clickable(onClick = onClick) else Modifier)) { photo() }
        }
        Text(
            person.name,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
        castSubtitle(person)?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun Initials(name: String) {
    Box(
        Modifier
            .fillMaxSize()
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(0xFF2E3748), Color(0xFF1A202B)))),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials(name), style = MaterialTheme.typography.titleLarge, color = Color.White.copy(alpha = 0.8f))
    }
}

/** "Keanu Reeves" → "KR"; one letter for a single name. */
internal fun initials(name: String): String =
    name.split(' ').filter { it.isNotBlank() }.let { words ->
        listOfNotNull(words.firstOrNull(), words.drop(1).lastOrNull()).joinToString("") { it.take(1).uppercase() }
    }

/** The line under a name: the character for actors, the job for crew. */
internal fun castSubtitle(person: CastMember): String? = when (person.kind) {
    CastMember.Kind.ACTOR -> person.role
    CastMember.Kind.DIRECTOR -> "Director"
    CastMember.Kind.WRITER -> "Writer"
    CastMember.Kind.OTHER -> person.role
}

/** "More like this": posters that open their own details page. */
@Composable
internal fun SimilarRow(items: List<MediaItem>, gutter: Dp, onOpenItem: (sourceId: Long, itemId: String) -> Unit) {
    if (items.isEmpty()) return
    val isTv = LocalIsTv.current
    DetailRow("More like this", gutter) {
        LazyRow(
            modifier = Modifier.focusRestorer(),
            contentPadding = PaddingValues(horizontal = gutter),
            horizontalArrangement = Arrangement.spacedBy(if (isTv) 20.dp else 12.dp),
        ) {
            itemsIndexed(items, key = { _, item -> item.id }) { _, item ->
                PosterCard(item, if (isTv) 124.dp else 112.dp, onClick = { onOpenItem(item.sourceId, item.id) })
            }
        }
    }
}
