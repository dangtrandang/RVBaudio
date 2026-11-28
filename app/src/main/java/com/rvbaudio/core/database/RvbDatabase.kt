package com.rvbaudio.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.rvbaudio.core.database.dao.BackgroundTaskDao
import com.rvbaudio.core.database.dao.ChapterDao
import com.rvbaudio.core.database.dao.ChapterVersionDao
import com.rvbaudio.core.database.dao.NovelDao
import com.rvbaudio.core.database.dao.ReadingProgressDao
import com.rvbaudio.core.database.dao.SiteProfileDao
import com.rvbaudio.core.database.entity.BackgroundTaskEntity
import com.rvbaudio.core.database.entity.ChapterEntity
import com.rvbaudio.core.database.entity.ChapterVersionEntity
import com.rvbaudio.core.database.entity.NovelEntity
import com.rvbaudio.core.database.entity.ReadingProgressEntity
import com.rvbaudio.core.database.entity.SiteProfileEntity

@Database(
    entities = [
        NovelEntity::class,
        ChapterEntity::class,
        ChapterVersionEntity::class,
        ReadingProgressEntity::class,
        BackgroundTaskEntity::class,
        SiteProfileEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class RvbDatabase : RoomDatabase() {
    abstract fun novelDao(): NovelDao
    abstract fun chapterDao(): ChapterDao
    abstract fun chapterVersionDao(): ChapterVersionDao
    abstract fun readingProgressDao(): ReadingProgressDao
    abstract fun backgroundTaskDao(): BackgroundTaskDao
    abstract fun siteProfileDao(): SiteProfileDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `site_profiles` (
                        `id` TEXT NOT NULL,
                        `domain` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `rulesJson` TEXT NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `healthStatus` TEXT NOT NULL,
                        `consecutiveFailures` INTEGER NOT NULL,
                        `version` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_site_profiles_domain` ON `site_profiles` (`domain`)",
                )
            }
        }
    }
}
