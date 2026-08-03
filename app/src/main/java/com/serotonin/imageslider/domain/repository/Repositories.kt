package com.serotonin.imageslider.domain.repository

import android.net.Uri
import com.serotonin.imageslider.domain.model.*
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun update(settings: AppSettings)
}

interface FolderRepository {
    fun folders(type: MediaType): Flow<List<StorageFolder>>
    fun allFolders(): Flow<List<StorageFolder>>
    suspend fun addFolder(type: MediaType, uri: Uri): Result<Long>
    suspend fun update(folder: StorageFolder)
    suspend fun regrant(id: Long, uri: Uri): Result<Unit>
    suspend fun refresh(id: Long)
    suspend fun delete(id: Long)
    suspend fun verifyPersistedPermissions()
}

interface MediaRepository {
    fun observe(type: MediaType): Flow<List<MediaRecord>>
    suspend fun items(type: MediaType): List<MediaRecord>


    suspend fun hide(uri: String)
    suspend fun restoreHidden()
}

interface PlaybackRepository {
    fun state(type: MediaType): Flow<PlaybackState>
    suspend fun save(state: PlaybackState)
}
