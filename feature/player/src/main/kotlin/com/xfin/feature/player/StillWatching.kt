package com.xfin.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.xfin.core.player.IdleTracker
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first

/** How long the "Still watching?" card waits for an answer before stopping playback. */
internal const val STILL_WATCHING_ANSWER_SECONDS = 60

/** Time left before asking, given how long nobody has pressed anything; null when the check is off. */
internal fun remainingMs(idleMs: Long, timeoutMs: Long): Long? =
    if (timeoutMs <= 0) null else (timeoutMs - idleMs).coerceAtLeast(0)

@Stable
internal class StillWatchingState {
    enum class Phase { Watching, Asking, Stopped }

    var phase by mutableStateOf(Phase.Watching)

    /** The card is up, so the remote's keys belong to its buttons. */
    val showing: Boolean get() = phase != Phase.Watching

    /** Playback was stopped for nobody watching; coming back from the background shouldn't restart it. */
    val stopped: Boolean get() = phase == Phase.Stopped
}

@Composable
internal fun rememberStillWatchingState() = remember { StillWatchingState() }

/**
 * Asks "Still watching?" once playback has run for [timeoutMs] without a key press or touch, and stops
 * it if nobody answers. Stopped, the screen may sleep (TV screensaver, standby).
 */
@Composable
internal fun StillWatching(
    state: StillWatchingState,
    playing: Boolean,
    timeoutMs: Long,
    idle: IdleTracker,
    visible: Boolean,
    onStop: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isPlaying by rememberUpdatedState(playing)
    fun keepWatching() {
        idle.touch()
        state.phase = StillWatchingState.Phase.Watching
    }

    LaunchedEffect(state.phase, playing, timeoutMs) {
        if (state.phase != StillWatchingState.Phase.Watching || !playing) return@LaunchedEffect
        while (true) {
            // Recomputed after each wait: a key press in the meantime moves the deadline.
            val left = remainingMs(idle.idleMs(), timeoutMs) ?: return@LaunchedEffect
            if (left == 0L) break
            delay(left)
        }
        state.phase = StillWatchingState.Phase.Asking
    }

    when (state.phase) {
        StillWatchingState.Phase.Watching -> Unit
        StillWatchingState.Phase.Asking -> {
            var seconds by remember { mutableIntStateOf(STILL_WATCHING_ANSWER_SECONDS) }
            LaunchedEffect(Unit) {
                while (seconds > 0) {
                    delay(1_000)
                    seconds--
                }
                onStop()
                state.phase = StillWatchingState.Phase.Stopped
            }
            if (visible) {
                StillWatchingCard(
                    title = "Still watching?",
                    detail = "Stopping in $seconds",
                    onContinue = ::keepWatching,
                    onStop = {
                        onStop()
                        state.phase = StillWatchingState.Phase.Stopped
                    },
                    modifier = modifier,
                )
            }
        }
        StillWatchingState.Phase.Stopped -> {
            val view = LocalView.current
            // Let the screen sleep. The player's FullscreenEffect was remembered earlier, so it's disposed
            // after this and still has the last word on keepScreenOn when the player closes.
            DisposableEffect(view) {
                view.keepScreenOn = false
                onDispose { view.keepScreenOn = true }
            }
            // Started again some other way (PiP or notification controls): the card has nothing to say.
            LaunchedEffect(Unit) {
                snapshotFlow { isPlaying }.dropWhile { it }.first { it }
                keepWatching()
            }
            if (visible) {
                StillWatchingCard(
                    title = "Paused because nobody was watching",
                    detail = null,
                    onContinue = {
                        keepWatching()
                        onContinue()
                    },
                    onStop = null,
                    modifier = modifier,
                )
            }
        }
    }
}

@Composable
private fun StillWatchingCard(
    title: String,
    detail: String?,
    onContinue: () -> Unit,
    onStop: (() -> Unit)?,
    modifier: Modifier,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(title) {
        withFrameNanos { }
        runCatching { focus.requestFocus() }
    }
    Column(
        modifier = modifier
            .safeDrawingPadding()
            .padding(32.dp)
            .widthIn(max = 400.dp)
            .background(Color(0xF0151A23), MaterialTheme.shapes.large)
            .padding(20.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
        if (detail != null) {
            Spacer(Modifier.height(6.dp))
            Text(detail, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onStop != null) TextButton(onClick = onStop) { Text("Stop") }
            Button(onClick = onContinue, modifier = Modifier.focusRequester(focus)) { Text("Continue watching") }
        }
    }
}
