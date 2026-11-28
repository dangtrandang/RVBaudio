package com.rvbaudio

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rvbaudio.core.database.RvbDatabase
import com.rvbaudio.core.database.entity.BackgroundTaskEntity
import com.rvbaudio.core.database.entity.ChapterEntity
import com.rvbaudio.core.database.entity.ChapterVersionEntity
import com.rvbaudio.core.database.entity.NovelEntity
import com.rvbaudio.core.database.entity.ReadingProgressEntity
import com.rvbaudio.core.storage.ChapterVersionStore
import com.rvbaudio.core.storage.FileStorageManager
import com.rvbaudio.core.storage.SaveVersionResult
import com.rvbaudio.core.storage.StorageReadResult
import com.rvbaudio.domain.model.ReadingStatus
import com.rvbaudio.domain.model.TaskStatus
import com.rvbaudio.domain.model.TaskType
import com.rvbaudio.domain.model.VersionStatus
import com.rvbaudio.domain.model.VersionType
import com.rvbaudio.domain.service.TextBlockParser
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class RvbDataFoundationTest {

    private lateinit var db: RvbDatabase
    private lateinit var testRootDir: File
    private lateinit var fileStorage: FileStorageManager
    private lateinit var versionStore: ChapterVersionStore
    private val parser = TextBlockParser()

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, RvbDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        testRootDir = File(context.cacheDir, "rvb_test_${UUID.randomUUID()}").apply { mkdirs() }
        fileStorage = FileStorageManager(testRootDir, parser)
        versionStore = ChapterVersionStore(db, fileStorage)
    }

    @After
    fun tearDown() {
        db.close()
        testRootDir.deleteRecursively()
    }

    @Test
    fun novelAndChapterCrud_queriesInChapterOrder() = runTest {
        val now = 1_700_000_000_000L
        val novelId = UUID.randomUUID().toString()
        val novel = NovelEntity(
            id = novelId,
            titleOriginal = "Kiếm Lai",
            author = "Phong Hỏa Hí Chư Hầu",
            readingStatus = ReadingStatus.READING,
            createdAt = now,
            updatedAt = now,
        )
        db.novelDao().upsert(novel)

        val fetchedNovel = db.novelDao().getById(novelId)
        assertNotNull(fetchedNovel)
        assertEquals("Kiếm Lai", fetchedNovel?.titleOriginal)

        val ch2 = ChapterEntity(
            id = UUID.randomUUID().toString(),
            novelId = novelId,
            chapterOrder = 2,
            titleOriginal = "Chương 2",
            createdAt = now,
            updatedAt = now,
        )
        val ch1 = ChapterEntity(
            id = UUID.randomUUID().toString(),
            novelId = novelId,
            chapterOrder = 1,
            titleOriginal = "Chương 1",
            createdAt = now,
            updatedAt = now,
        )
        db.chapterDao().upsertAll(listOf(ch2, ch1))

        val chapters = db.chapterDao().getByNovelId(novelId)
        assertEquals(listOf(1, 2), chapters.map { it.chapterOrder })
        assertEquals(listOf("Chương 1", "Chương 2"), chapters.map { it.titleOriginal })
    }

    @Test
    fun chapterVersion_immutabilityRevisionAndReadyOnlyActiveConstraint() = runTest {
        val now = 1_700_000_000_000L
        val novelId = UUID.randomUUID().toString()
        val chapterId = UUID.randomUUID().toString()
        db.novelDao().upsert(
            NovelEntity(id = novelId, titleOriginal = "Test Novel", createdAt = now, updatedAt = now),
        )
        db.chapterDao().upsert(
            ChapterEntity(
                id = chapterId,
                novelId = novelId,
                chapterOrder = 1,
                titleOriginal = "Ch 1",
                createdAt = now,
                updatedAt = now,
            ),
        )

        // 1. Save ORIGINAL
        val originalBlocks = parser.parseToBlocks("Đoạn gốc 1.\n\nĐoạn gốc 2.")
        val origResult = versionStore.saveNewVersion(
            novelId = novelId,
            chapterId = chapterId,
            versionType = VersionType.ORIGINAL,
            blocks = originalBlocks,
            setAsActive = true,
            nowMillis = now,
        )
        assertTrue(origResult is SaveVersionResult.Success)
        val origVersion = (origResult as SaveVersionResult.Success).version
        assertEquals(1, origVersion.revision)
        assertEquals(VersionStatus.READY, origVersion.status)
        assertEquals(origVersion.id, db.chapterDao().getById(chapterId)?.activeVersionId)

        // 2. Attempting to overwrite ORIGINAL must be rejected
        val secondOrig = versionStore.saveNewVersion(
            novelId = novelId,
            chapterId = chapterId,
            versionType = VersionType.ORIGINAL,
            blocks = parser.parseToBlocks("Ghi đè"),
            nowMillis = now + 1,
        )
        assertTrue(secondOrig is SaveVersionResult.Rejected)

        // 3. Save TRANSLATION rev 1 & rev 2 (does not overwrite rev 1)
        val trans1 = (
            versionStore.saveNewVersion(
                novelId = novelId,
                chapterId = chapterId,
                versionType = VersionType.TRANSLATION,
                blocks = parser.parseToBlocks("Bản dịch 1."),
                createdFromVersionId = origVersion.id,
                setAsActive = true,
                nowMillis = now + 2,
            ) as SaveVersionResult.Success
        ).version
        val trans2 = (
            versionStore.saveNewVersion(
                novelId = novelId,
                chapterId = chapterId,
                versionType = VersionType.TRANSLATION,
                blocks = parser.parseToBlocks("Bản dịch 2."),
                createdFromVersionId = origVersion.id,
                setAsActive = true,
                nowMillis = now + 3,
            ) as SaveVersionResult.Success
        ).version

        assertEquals(1, trans1.revision)
        assertEquals(2, trans2.revision)
        assertEquals(origVersion.id, trans2.createdFromVersionId)
        assertFalse(db.chapterVersionDao().getById(trans1.id)!!.isCurrent)
        assertTrue(db.chapterVersionDao().getById(trans2.id)!!.isCurrent)
        assertEquals(trans2.id, db.chapterDao().getById(chapterId)?.activeVersionId)

        // 4. Draft / non-READY version cannot be set as activeVersionId
        val draftId = UUID.randomUUID().toString()
        db.chapterVersionDao().insert(
            ChapterVersionEntity(
                id = draftId,
                chapterId = chapterId,
                versionType = VersionType.EDITED,
                revision = 1,
                createdFromVersionId = trans2.id,
                status = VersionStatus.DRAFT,
                isCurrent = false,
                filePath = "novels/$novelId/chapters/$chapterId/EDITED_$draftId.json",
                contentHash = "pending",
                blockCount = 0,
                wordCount = 0,
                createdAt = now + 4,
                updatedAt = now + 4,
            ),
        )
        assertFalse(versionStore.setActiveVersion(chapterId, draftId))
        assertFalse(versionStore.setActiveVersion(chapterId, "non-existent-version"))
        assertEquals(trans2.id, db.chapterDao().getById(chapterId)?.activeVersionId)

        // 5. Load snapshot back from FileStorage and verify integrity
        val loaded = versionStore.loadVersionSnapshot(origVersion.id)
        assertTrue(loaded is StorageReadResult.Success)
        assertEquals(2, (loaded as StorageReadResult.Success).snapshot.blocks.size)
    }

    @Test
    fun writeFileFailure_doesNotMarkRoomMetadataReady() = runTest {
        val now = 1_700_000_000_000L
        val novelId = UUID.randomUUID().toString()
        val chapterId = UUID.randomUUID().toString()
        db.novelDao().upsert(
            NovelEntity(id = novelId, titleOriginal = "Fail Write Novel", createdAt = now, updatedAt = now),
        )
        db.chapterDao().upsert(
            ChapterEntity(
                id = chapterId,
                novelId = novelId,
                chapterOrder = 1,
                titleOriginal = "Ch 1",
                createdAt = now,
                updatedAt = now,
            ),
        )

        // Create a regular file named "novels" so mkdirs() fails deterministically
        val brokenRoot = File(testRootDir, "broken_root").apply { mkdirs() }
        File(brokenRoot, "novels").writeText("block-directory-creation")
        val failingStorage = FileStorageManager(brokenRoot, parser)
        val failingStore = ChapterVersionStore(db, failingStorage)

        val result = failingStore.saveNewVersion(
            novelId = novelId,
            chapterId = chapterId,
            versionType = VersionType.ORIGINAL,
            blocks = parser.parseToBlocks("Nội dung không thể ghi."),
            setAsActive = true,
            nowMillis = now,
        )

        assertTrue(result is SaveVersionResult.StorageError)
        assertTrue(db.chapterVersionDao().getByChapterId(chapterId).isEmpty())
        assertNull(db.chapterDao().getById(chapterId)?.activeVersionId)
    }

    @Test
    fun backgroundTask_saveUpdateProgressAndQueryByStatus() = runTest {
        val now = 1_700_000_000_000L
        val taskId = UUID.randomUUID().toString()
        val task = BackgroundTaskEntity(
            id = taskId,
            taskType = TaskType.DOWNLOAD_CHAPTERS,
            novelId = "novel-1",
            payloadJson = """{"chapterIds":["c1","c2","c3"]}""",
            status = TaskStatus.QUEUED,
            autoResume = true,
            totalItems = 3,
            completedItems = 0,
            currentItemId = null,
            retryCount = 0,
            maxRetries = 3,
            createdAt = now,
            updatedAt = now,
        )
        db.backgroundTaskDao().insert(task)

        assertEquals(1, db.backgroundTaskDao().getByStatus(TaskStatus.QUEUED).size)

        db.backgroundTaskDao().updateStatus(
            taskId = taskId,
            status = TaskStatus.RUNNING,
            errorMessage = null,
            retryCount = 0,
            updatedAt = now + 10,
        )
        db.backgroundTaskDao().updateProgress(
            taskId = taskId,
            completedItems = 2,
            currentItemId = "c2",
            updatedAt = now + 20,
        )

        val updated = db.backgroundTaskDao().getById(taskId)
        assertNotNull(updated)
        assertEquals(TaskStatus.RUNNING, updated?.status)
        assertEquals(2, updated?.completedItems)
        assertEquals("c2", updated?.currentItemId)
        assertEquals(1, db.backgroundTaskDao().getByStatus(TaskStatus.RUNNING).size)
    }

    @Test
    fun foreignKeys_enforceIntegrityAndCascadeDelete() = runTest {
        val now = 1_700_000_000_000L

        // Inserting Chapter with non-existent novelId must fail FK constraint
        try {
            db.chapterDao().upsert(
                ChapterEntity(
                    id = UUID.randomUUID().toString(),
                    novelId = "missing-novel",
                    chapterOrder = 1,
                    titleOriginal = "Orphan",
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            fail("Expected SQLiteConstraintException for missing novelId FK")
        } catch (_: SQLiteConstraintException) {
            // Expected
        }

        // Cascade delete from Novel -> Chapter -> ChapterVersion & ReadingProgress
        val novelId = UUID.randomUUID().toString()
        val chapterId = UUID.randomUUID().toString()
        db.novelDao().upsert(
            NovelEntity(id = novelId, titleOriginal = "Cascade Novel", createdAt = now, updatedAt = now),
        )
        db.chapterDao().upsert(
            ChapterEntity(
                id = chapterId,
                novelId = novelId,
                chapterOrder = 1,
                titleOriginal = "Ch 1",
                createdAt = now,
                updatedAt = now,
            ),
        )
        val saved = versionStore.saveNewVersion(
            novelId = novelId,
            chapterId = chapterId,
            versionType = VersionType.ORIGINAL,
            blocks = parser.parseToBlocks("Test cascade."),
            nowMillis = now,
        ) as SaveVersionResult.Success
        db.readingProgressDao().upsert(
            ReadingProgressEntity(
                novelId = novelId,
                lastChapterId = chapterId,
                lastVersionId = saved.version.id,
                lastBlockId = null,
                lastBlockOrdinal = 0,
                scrollOffsetPx = 0,
                updatedAt = now,
            ),
        )

        db.novelDao().hardDelete(novelId)

        assertTrue(db.chapterDao().getByNovelId(novelId).isEmpty())
        assertTrue(db.chapterVersionDao().getByChapterId(chapterId).isEmpty())
        assertNull(db.readingProgressDao().getByNovelId(novelId))
    }
}
