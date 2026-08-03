package com.serotonin.imageslider.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.ForeignKey
import androidx.room.Index
import com.serotonin.imageslider.domain.model.*

@Entity(tableName = "storage_folders")
data class StorageFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: MediaType,
    val displayName: String,
    val treeUri: String,
    val storageType: StorageType,
    val enabled: Boolean,
    val includeSubfolders: Boolean,
    val status: FolderStatus,
    val itemCount: Int,
    val lastScannedAt: Long?,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "playback_states")
data class PlaybackStateEntity(
    @PrimaryKey val mediaType: MediaType,
    val currentUri: String?,
    val currentIndex: Int,
    val positionMs: Long,
    val shuffleEnabled: Boolean,
    val shuffleOrder: String,
    val repeatMode: RepeatMode,
    val resumeMode: ResumeMode,
    val paused: Boolean,
    val updatedAt: Long,
)

@Entity(tableName = "schedule_rules")
data class ScheduleRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mediaType: MediaType,
    val enabled: Boolean,
    val daysOfWeek: String,
    val startTime: String,
    val endTime: String,
    val sortOrder: Int,
)

@Entity(
    tableName = "media_items",
    foreignKeys = [ForeignKey(entity = StorageFolderEntity::class, parentColumns = ["id"], childColumns = ["folderId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("folderId"), Index(value = ["uri"], unique = true)],
)
data class MediaItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val folderId: Long,
    val mediaType: MediaType,
    val uri: String,
    val displayName: String,
    val mimeType: String?,
    val size: Long,
    val modifiedAt: Long,
    val duration: Long = 0,
    val favorite: Boolean = false,
    val hidden: Boolean = false,
)

fun StorageFolderEntity.toDomain() = StorageFolder(id, type, displayName, treeUri, storageType, enabled, includeSubfolders, status, itemCount, lastScannedAt, createdAt, updatedAt)
fun StorageFolder.toEntity() = StorageFolderEntity(id, type, displayName, treeUri, storageType, enabled, includeSubfolders, status, itemCount, lastScannedAt, createdAt, updatedAt)
