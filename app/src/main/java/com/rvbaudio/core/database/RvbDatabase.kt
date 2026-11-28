package com.rvbaudio.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.rvbaudio.core.database.dao.BackgroundTaskDao
import com.rvbaudio.core.database.dao.ChapterDao
import com.rvbaudio.core.database.dao.ChapterVersionDao
import com.rvbaudio.core.database.dao.NovelDao
import com.rvbaudio.core.database.dao.ReadingProgressDao
import com.rvbaudio.core.database.entity.BackgroundTaskEntity
import com.rvbaudio.core.database.entity.ChapterEntity
import com.rvbaudio.core.database.entity.ChapterVersionEntity
import com.rvbaudio.core.database.entity.NovelEntity
import com.rvbaudio.core.database.entity.ReadingProgressEntity

@Database(
    entities = [
        NovelEntity::class,
        ChapterEntity::class,
        ChapterVersionEntity::class,
        ReadingProgressEntity::class,
        BackgroundTaskEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class RvbDatabase : RoomDatabase() {
    abstract fun novelDao(): NovelDao
    abstract fun chapterDao(): ChapterDao
    abstract fun chapterVersionDao(): ChapterVersionDao
    abstract fun readingProgressDao(): ReadingProgressDao
    abstract fun backgroundTaskDao(): BackgroundTaskDao
}
