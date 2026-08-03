package com.serotonin.imageslider.data.database

import androidx.room.TypeConverter
import com.serotonin.imageslider.domain.model.*

class Converters {
    @TypeConverter fun mediaType(value: String) = MediaType.valueOf(value)
    @TypeConverter fun mediaType(value: MediaType) = value.name
    @TypeConverter fun storageType(value: String) = StorageType.valueOf(value)
    @TypeConverter fun storageType(value: StorageType) = value.name
    @TypeConverter fun folderStatus(value: String) = FolderStatus.valueOf(value)
    @TypeConverter fun folderStatus(value: FolderStatus) = value.name
    @TypeConverter fun repeatMode(value: String) = RepeatMode.valueOf(value)
    @TypeConverter fun repeatMode(value: RepeatMode) = value.name
    @TypeConverter fun resumeMode(value: String) = ResumeMode.valueOf(value)
    @TypeConverter fun resumeMode(value: ResumeMode) = value.name
}
