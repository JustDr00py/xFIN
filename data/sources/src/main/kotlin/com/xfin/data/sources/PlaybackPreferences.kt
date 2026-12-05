package com.xfin.data.sources

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** How long playback runs without a button press before asking "Still watching?"; 0 is off. */
@Singleton
class PlaybackPreferences @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("playback", Context.MODE_PRIVATE)
    private val _stillWatchingMinutes = MutableStateFlow(prefs.getInt(KEY_STILL_WATCHING, DEFAULT_STILL_WATCHING_MINUTES))
    val stillWatchingMinutes: StateFlow<Int> = _stillWatchingMinutes.asStateFlow()

    fun setStillWatchingMinutes(minutes: Int) {
        prefs.edit().putInt(KEY_STILL_WATCHING, minutes).apply()
        _stillWatchingMinutes.value = minutes
    }

    companion object {
        const val DEFAULT_STILL_WATCHING_MINUTES = 180
        /** The choices the setting steps through, in order; 0 is off. */
        val STILL_WATCHING_CHOICES = listOf(0, 60, 120, 180, 240)
        private const val KEY_STILL_WATCHING = "still_watching_minutes"
    }
}
