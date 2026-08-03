package com.serotonin.imageslider.control

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class PlaybackMode { RULES, FORCE_RUNNING, FORCE_STOPPED }

/** Persists whether remote control temporarily overrides the configured schedule. */
object PlaybackModeController {
    private const val PREFS = "playback_mode"
    private const val KEY_MODE = "mode"
    private val mutableMode = MutableStateFlow(PlaybackMode.RULES)
    val mode: StateFlow<PlaybackMode> = mutableMode.asStateFlow()

    fun sync(context: Context): PlaybackMode {
        val stored = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_MODE, PlaybackMode.RULES.name)
        val value = runCatching { PlaybackMode.valueOf(stored.orEmpty()) }.getOrDefault(PlaybackMode.RULES)
        mutableMode.value = value
        return value
    }

    fun current(context: Context): PlaybackMode = sync(context)

    fun set(context: Context, value: PlaybackMode) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_MODE, value.name).apply()
        mutableMode.value = value
    }
}
