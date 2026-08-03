package com.serotonin.imageslider.data.database

import androidx.room.*
import com.serotonin.imageslider.domain.model.MediaType
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    @Query("SELECT * FROM storage_folders ORDER BY createdAt")
    fun observeFolders(): Flow<List<StorageFolderEntity>>

    @Query("SELECT * FROM storage_folders WHERE type = :type ORDER BY createdAt")
    fun observeFolders(type: MediaType): Flow<List<StorageFolderEntity>>

    @Query("SELECT * FROM storage_folders WHERE id = :id")
    suspend fun folder(id: Long): StorageFolderEntity?

    @Query("SELECT * FROM storage_folders")
    suspend fun foldersOnce(): List<StorageFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(folder: StorageFolderEntity): Long

    @Delete
    suspend fun delete(folder: StorageFolderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(state: PlaybackStateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(rule: ScheduleRuleEntity): Long

    @Query("SELECT media_items.* FROM media_items INNER JOIN storage_folders ON media_items.folderId = storage_folders.id WHERE media_items.mediaType = :type AND storage_folders.enabled = 1 AND media_items.hidden = 0 ORDER BY media_items.displayName COLLATE NOCASE")
    fun observeMedia(type: MediaType): Flow<List<MediaItemEntity>>

    @Query("DELETE FROM media_items WHERE folderId = :folderId")
    suspend fun deleteMedia(folderId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMedia(items: List<MediaItemEntity>)

    @Transaction
    suspend fun replaceMedia(folderId: Long, items: List<MediaItemEntity>) {
        deleteMedia(folderId)
        if (items.isNotEmpty()) insertMedia(items)
    }
}
