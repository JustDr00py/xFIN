package com.xfin.core.player

import android.os.SystemClock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * When someone last pressed a key or touched the screen, anywhere in the app. App-wide so the time
 * carries across screens: Up Next opens a new player for each episode without anyone pressing a thing.
 */
@Singleton
class IdleTracker @Inject constructor() {
    @Volatile private var lastInteraction = SystemClock.elapsedRealtime()

    fun touch() {
        lastInteraction = SystemClock.elapsedRealtime()
    }

    fun idleMs(): Long = SystemClock.elapsedRealtime() - lastInteraction
}
