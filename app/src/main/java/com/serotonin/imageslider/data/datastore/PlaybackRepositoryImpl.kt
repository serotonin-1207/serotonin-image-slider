package com.serotonin.imageslider.data.datastore

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.serotonin.imageslider.domain.model.*
import com.serotonin.imageslider.domain.repository.PlaybackRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.playbackDataStore by preferencesDataStore(name = "playback_state")

class PlaybackRepositoryImpl(private val context: Context) : PlaybackRepository {
    override fun state(type: MediaType): Flow<PlaybackState> = context.playbackDataStore.data.map { p ->
        val key = type.name.lowercase()
        PlaybackState(
            mediaType = type,
            currentUri = p[stringPreferencesKey("${key}_uri")],
            currentIndex = p[intPreferencesKey("${key}_index")] ?: 0,
            positionMs = p[longPreferencesKey("${key}_position")] ?: 0,
            paused = p[booleanPreferencesKey("${key}_paused")] ?: false,
            updatedAt = p[longPreferencesKey("${key}_updated")] ?: 0,
        )
    }

    override suspend fun save(state: PlaybackState) {
        val key = state.mediaType.name.lowercase()
        context.playbackDataStore.edit { p ->
            state.currentUri?.let { p[stringPreferencesKey("${key}_uri")] = it }
            p[intPreferencesKey("${key}_index")] = state.currentIndex
            p[longPreferencesKey("${key}_position")] = state.positionMs
            p[booleanPreferencesKey("${key}_paused")] = state.paused
            p[longPreferencesKey("${key}_updated")] = System.currentTimeMillis()
        }
    }
}
