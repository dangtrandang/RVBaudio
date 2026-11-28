package com.rvbaudio.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.rvbaudio.core.database.dao.AudioSegmentDao
import com.rvbaudio.core.database.dao.BackgroundTaskDao
import com.rvbaudio.core.database.dao.ChapterDao
import com.rvbaudio.core.database.dao.ChapterVersionDao
import com.rvbaudio.core.database.dao.MemoryDao
import com.rvbaudio.core.database.dao.NovelDao
import com.rvbaudio.core.database.dao.ReadingProgressDao
import com.rvbaudio.core.database.dao.SiteProfileDao
import com.rvbaudio.core.database.dao.SpeechDao
import com.rvbaudio.core.database.entity.AudioSegmentEntity
import com.rvbaudio.core.database.entity.BackgroundTaskEntity
import com.rvbaudio.core.database.entity.ChapterEntity
import com.rvbaudio.core.database.entity.ChapterSummaryEntity
import com.rvbaudio.core.database.entity.ChapterVersionEntity
import com.rvbaudio.core.database.entity.MemoryCharacterEntity
import com.rvbaudio.core.database.entity.MemoryEventEntity
import com.rvbaudio.core.database.entity.MemoryRelationshipEntity
import com.rvbaudio.core.database.entity.MemoryTermEntity
import com.rvbaudio.core.database.entity.NovelEntity
import com.rvbaudio.core.database.entity.ReadingProgressEntity
import com.rvbaudio.core.database.entity.SiteProfileEntity
import com.rvbaudio.core.database.entity.SpeechScriptEntity
import com.rvbaudio.core.database.entity.SpeechSegmentEntity

@Database(
    entities = [
        NovelEntity::class,
        ChapterEntity::class,
        ChapterVersionEntity::class,
        ReadingProgressEntity::class,
        BackgroundTaskEntity::class,
        SiteProfileEntity::class,
        MemoryCharacterEntity::class,
        MemoryRelationshipEntity::class,
        MemoryTermEntity::class,
        MemoryEventEntity::class,
        ChapterSummaryEntity::class,
        SpeechScriptEntity::class,
        SpeechSegmentEntity::class,
        AudioSegmentEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
abstract class RvbDatabase : RoomDatabase() {
    abstract fun novelDao(): NovelDao
    abstract fun chapterDao(): ChapterDao
    abstract fun chapterVersionDao(): ChapterVersionDao
    abstract fun readingProgressDao(): ReadingProgressDao
    abstract fun backgroundTaskDao(): BackgroundTaskDao
    abstract fun siteProfileDao(): SiteProfileDao
    abstract fun memoryDao(): MemoryDao
    abstract fun speechDao(): SpeechDao
    abstract fun audioSegmentDao(): AudioSegmentDao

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

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `memory_characters` (
                        `id` TEXT NOT NULL,
                        `novelId` TEXT NOT NULL,
                        `canonicalName` TEXT NOT NULL,
                        `aliasesJson` TEXT NOT NULL,
                        `pronouns` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `voiceProfileId` TEXT,
                        `sourceChapterId` TEXT NOT NULL,
                        `firstSeenChapterOrder` INTEGER NOT NULL,
                        `lastUpdatedChapterOrder` INTEGER NOT NULL,
                        `confidenceStatus` TEXT NOT NULL,
                        `evidenceSnippet` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `deletedAt` INTEGER,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`novelId`) REFERENCES `novels`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_characters_novelId` ON `memory_characters` (`novelId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_characters_novelId_firstSeenChapterOrder` ON `memory_characters` (`novelId`, `firstSeenChapterOrder`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `memory_relationships` (
                        `id` TEXT NOT NULL,
                        `novelId` TEXT NOT NULL,
                        `fromCharacterId` TEXT NOT NULL,
                        `toCharacterId` TEXT NOT NULL,
                        `relationType` TEXT NOT NULL,
                        `addressingStyle` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `sourceChapterId` TEXT NOT NULL,
                        `firstSeenChapterOrder` INTEGER NOT NULL,
                        `lastUpdatedChapterOrder` INTEGER NOT NULL,
                        `confidenceStatus` TEXT NOT NULL,
                        `evidenceSnippet` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`novelId`) REFERENCES `novels`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_relationships_novelId` ON `memory_relationships` (`novelId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `memory_terms` (
                        `id` TEXT NOT NULL,
                        `novelId` TEXT NOT NULL,
                        `termOriginal` TEXT NOT NULL,
                        `termTranslated` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `sourceChapterId` TEXT NOT NULL,
                        `firstSeenChapterOrder` INTEGER NOT NULL,
                        `lastUpdatedChapterOrder` INTEGER NOT NULL,
                        `confidenceStatus` TEXT NOT NULL,
                        `evidenceSnippet` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `deletedAt` INTEGER,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`novelId`) REFERENCES `novels`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_terms_novelId` ON `memory_terms` (`novelId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_terms_novelId_firstSeenChapterOrder` ON `memory_terms` (`novelId`, `firstSeenChapterOrder`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `memory_events` (
                        `id` TEXT NOT NULL,
                        `novelId` TEXT NOT NULL,
                        `sourceChapterId` TEXT NOT NULL,
                        `firstSeenChapterOrder` INTEGER NOT NULL,
                        `lastUpdatedChapterOrder` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `summary` TEXT NOT NULL,
                        `involvedCharacterIdsJson` TEXT NOT NULL,
                        `eventStatus` TEXT NOT NULL,
                        `confidenceStatus` TEXT NOT NULL,
                        `evidenceSnippet` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`novelId`) REFERENCES `novels`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_events_novelId` ON `memory_events` (`novelId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `chapter_summaries` (
                        `chapterId` TEXT NOT NULL,
                        `novelId` TEXT NOT NULL,
                        `chapterOrder` INTEGER NOT NULL,
                        `summaryText` TEXT NOT NULL,
                        `keyCharactersJson` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`chapterId`),
                        FOREIGN KEY(`chapterId`) REFERENCES `chapters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_chapter_summaries_novelId_chapterOrder` ON `chapter_summaries` (`novelId`, `chapterOrder`)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `speech_scripts` (
                        `id` TEXT NOT NULL,
                        `chapterId` TEXT NOT NULL,
                        `sourceVersionId` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`chapterId`) REFERENCES `chapters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_speech_scripts_chapterId` ON `speech_scripts` (`chapterId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_speech_scripts_sourceVersionId` ON `speech_scripts` (`sourceVersionId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `speech_segments` (
                        `id` TEXT NOT NULL,
                        `scriptId` TEXT NOT NULL,
                        `chapterId` TEXT NOT NULL,
                        `segmentOrder` INTEGER NOT NULL,
                        `sourceBlockId` TEXT NOT NULL,
                        `sourceBlockHash` TEXT NOT NULL,
                        `segmentType` TEXT NOT NULL,
                        `speakerCharacterId` TEXT,
                        `emotion` TEXT NOT NULL,
                        `speakingStyleJson` TEXT NOT NULL,
                        `spokenText` TEXT NOT NULL,
                        `spokenTextHash` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`scriptId`) REFERENCES `speech_scripts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_speech_segments_scriptId` ON `speech_segments` (`scriptId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_speech_segments_chapterId` ON `speech_segments` (`chapterId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_speech_segments_sourceBlockId` ON `speech_segments` (`sourceBlockId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `audio_segments` (
                        `id` TEXT NOT NULL,
                        `speechSegmentId` TEXT NOT NULL,
                        `renderConfigHash` TEXT NOT NULL,
                        `ttsEngineType` TEXT NOT NULL,
                        `voiceId` TEXT NOT NULL,
                        `filePath` TEXT,
                        `audioFormat` TEXT NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `fileSizeBytes` INTEGER NOT NULL,
                        `isPinned` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `lastAccessedAt` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`speechSegmentId`) REFERENCES `speech_segments`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_audio_segments_speechSegmentId` ON `audio_segments` (`speechSegmentId`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_audio_segments_speechSegmentId_renderConfigHash` ON `audio_segments` (`speechSegmentId`, `renderConfigHash`)")
            }
        }
    }
}
