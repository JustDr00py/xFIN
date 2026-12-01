package com.xfin.data.sources

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Whether skip markers may be looked up on TheIntroDB, which tells that service what's playing. */
@Singleton
class SkipPreferences @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("skip_markers", Context.MODE_PRIVATE)
    private val _useIntroDb = MutableStateFlow(prefs.getBoolean(KEY_INTRO_DB, true))
    val useIntroDb: StateFlow<Boolean> = _useIntroDb.asStateFlow()

    fun setUseIntroDb(on: Boolean) {
        prefs.edit().putBoolean(KEY_INTRO_DB, on).apply()
        _useIntroDb.value = on
    }

    private companion object {
        const val KEY_INTRO_DB = "use_introdb"
    }
}
