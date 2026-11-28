package com.rvbaudio.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.rvbaudio.core.database.entity.BackgroundTaskEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BackgroundTaskDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(task: BackgroundTaskEntity)

    @Query("SELECT * FROM background_tasks WHERE id = :taskId LIMIT 1")
    suspend fun getById(taskId: String): BackgroundTaskEntity?

    @Query("SELECT * FROM background_tasks WHERE status = :status ORDER BY createdAt ASC")
    suspend fun getByStatus(status: String): List<BackgroundTaskEntity>

    @Query("SELECT * FROM background_tasks WHERE novelId = :novelId ORDER BY createdAt DESC")
    suspend fun getByNovelId(novelId: String): List<BackgroundTaskEntity>

    @Query("SELECT * FROM background_tasks ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<BackgroundTaskEntity>>

    @Query(
        "UPDATE background_tasks SET status = :status, errorMessage = :errorMessage, " +
            "retryCount = :retryCount, updatedAt = :updatedAt WHERE id = :taskId",
    )
    suspend fun updateStatus(
        taskId: String,
        status: String,
        errorMessage: String?,
        retryCount: Int,
        updatedAt: Long,
    )

    @Query(
        "UPDATE background_tasks SET completedItems = :completedItems, currentItemId = :currentItemId, " +
            "updatedAt = :updatedAt WHERE id = :taskId",
    )
    suspend fun updateProgress(
        taskId: String,
        completedItems: Int,
        currentItemId: String?,
        updatedAt: Long,
    )
}
