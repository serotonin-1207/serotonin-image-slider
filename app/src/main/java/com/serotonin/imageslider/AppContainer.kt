package com.serotonin.imageslider

import android.content.Context
import com.serotonin.imageslider.data.database.AppDatabase
import com.serotonin.imageslider.data.datastore.SettingsRepositoryImpl
import com.serotonin.imageslider.data.datastore.PlaybackRepositoryImpl
import com.serotonin.imageslider.data.repository.FolderRepositoryImpl
import com.serotonin.imageslider.data.repository.MediaRepositoryImpl
import com.serotonin.imageslider.data.scanner.FolderScanner
import com.serotonin.imageslider.domain.repository.FolderRepository
import com.serotonin.imageslider.domain.repository.SettingsRepository
import com.serotonin.imageslider.domain.repository.MediaRepository
import com.serotonin.imageslider.domain.repository.PlaybackRepository

class AppContainer(val context: Context) {
    private val database = AppDatabase.create(context)
    val settingsRepository: SettingsRepository = SettingsRepositoryImpl(context)
    private val folderScanner = FolderScanner(context)
    val folderRepository: FolderRepository = FolderRepositoryImpl(context, database.appDao(), folderScanner)
    val mediaRepository: MediaRepository = MediaRepositoryImpl(context, database.appDao(), folderScanner, settingsRepository)
    val playbackRepository: PlaybackRepository = PlaybackRepositoryImpl(context)
}
