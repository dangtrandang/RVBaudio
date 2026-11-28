package com.rvbaudio.domain.service

import com.rvbaudio.core.database.RvbDatabase
import com.rvbaudio.core.database.entity.ChapterEntity
import com.rvbaudio.core.database.entity.ChapterVersionEntity
import com.rvbaudio.core.database.entity.NovelEntity
import com.rvbaudio.core.database.entity.ReadingProgressEntity
import com.rvbaudio.core.database.entity.SiteProfileEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class BackupNovelDto(
    val id: String,
    val titleOriginal: String,
    val titleTranslated: String? = null,
    val author: String? = null,
    val descriptionOriginal: String? = null,
    val descriptionTranslated: String? = null,
    val coverPath: String? = null,
    val sourceUrl: String? = null,
    val siteProfileId: String? = null,
    val readingStatus: String,
    val autoCheckUpdate: Boolean,
    val autoDownloadNew: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
data class BackupChapterDto(
    val id: String,
    val novelId: String,
    val chapterOrder: Int,
    val titleOriginal: String,
    val titleTranslated: String? = null,
    val sourceUrl: String? = null,
    val downloadStatus: String,
    val translationStatus: String,
    val activeVersionId: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
data class BackupVersionDto(
    val id: String,
    val chapterId: String,
    val versionType: String,
    val revision: Int,
    val createdFromVersionId: String? = null,
    val status: String,
    val isCurrent: Boolean,
    val filePath: String,
    val contentHash: String,
    val blockCount: Int,
    val wordCount: Int,
    val modelUsed: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
data class BackupProgressDto(
    val novelId: String,
    val lastChapterId: String? = null,
    val lastVersionId: String? = null,
    val lastBlockId: String? = null,
    val lastBlockOrdinal: Int = 0,
    val scrollOffsetPx: Int = 0,
    val updatedAt: Long,
)

@Serializable
data class BackupSiteProfileDto(
    val id: String,
    val domain: String,
    val displayName: String,
    val rulesJson: String,
    val sourceType: String,
    val healthStatus: String,
    val version: Int,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
data class RvbBackupBundle(
    val schemaVersion: Int = 1,
    val exportedAt: Long,
    val novels: List<BackupNovelDto>,
    val chapters: List<BackupChapterDto>,
    val versions: List<BackupVersionDto>,
    val progress: List<BackupProgressDto>,
    val siteProfiles: List<BackupSiteProfileDto>,
)

/**
 * Exports and restores local RVBaudio data (Room JSON + TextBlock/cover files) as a ZIP archive.
 * Never includes AI or TTS API keys.
 */
class BackupManager(
    private val filesDir: File,
    private val database: RvbDatabase,
) {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    suspend fun exportToZip(outputStream: OutputStream): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val novels = database.novelDao().getActiveNovels()
            val chapters = novels.flatMap { database.chapterDao().getByNovelId(it.id) }
            val versions = chapters.flatMap { database.chapterVersionDao().getByChapterId(it.id) }
            val progresses = novels.mapNotNull { database.readingProgressDao().getByNovelId(it.id) }
            val profiles = database.siteProfileDao().getAll()

            val bundle = RvbBackupBundle(
                exportedAt = System.currentTimeMillis(),
                novels = novels.map {
                    BackupNovelDto(
                        id = it.id,
                        titleOriginal = it.titleOriginal,
                        titleTranslated = it.titleTranslated,
                        author = it.author,
                        descriptionOriginal = it.descriptionOriginal,
                        descriptionTranslated = it.descriptionTranslated,
                        coverPath = it.coverPath,
                        sourceUrl = it.sourceUrl,
                        siteProfileId = it.siteProfileId,
                        readingStatus = it.readingStatus,
                        autoCheckUpdate = it.autoCheckUpdate,
                        autoDownloadNew = it.autoDownloadNew,
                        createdAt = it.createdAt,
                        updatedAt = it.updatedAt,
                    )
                },
                chapters = chapters.map {
                    BackupChapterDto(
                        id = it.id,
                        novelId = it.novelId,
                        chapterOrder = it.chapterOrder,
                        titleOriginal = it.titleOriginal,
                        titleTranslated = it.titleTranslated,
                        sourceUrl = it.sourceUrl,
                        downloadStatus = it.downloadStatus,
                        translationStatus = it.translationStatus,
                        activeVersionId = it.activeVersionId,
                        createdAt = it.createdAt,
                        updatedAt = it.updatedAt,
                    )
                },
                versions = versions.map {
                    BackupVersionDto(
                        id = it.id,
                        chapterId = it.chapterId,
                        versionType = it.versionType,
                        revision = it.revision,
                        createdFromVersionId = it.createdFromVersionId,
                        status = it.status,
                        isCurrent = it.isCurrent,
                        filePath = it.filePath,
                        contentHash = it.contentHash,
                        blockCount = it.blockCount,
                        wordCount = it.wordCount,
                        modelUsed = it.modelUsed,
                        createdAt = it.createdAt,
                        updatedAt = it.updatedAt,
                    )
                },
                progress = progresses.map {
                    BackupProgressDto(
                        novelId = it.novelId,
                        lastChapterId = it.lastChapterId,
                        lastVersionId = it.lastVersionId,
                        lastBlockId = it.lastBlockId,
                        lastBlockOrdinal = it.lastBlockOrdinal,
                        scrollOffsetPx = it.scrollOffsetPx,
                        updatedAt = it.updatedAt,
                    )
                },
                siteProfiles = profiles.map {
                    BackupSiteProfileDto(
                        id = it.id,
                        domain = it.domain,
                        displayName = it.displayName,
                        rulesJson = it.rulesJson,
                        sourceType = it.sourceType,
                        healthStatus = it.healthStatus,
                        version = it.version,
                        createdAt = it.createdAt,
                        updatedAt = it.updatedAt,
                    )
                },
            )

            ZipOutputStream(outputStream).use { zos ->
                zos.putNextEntry(ZipEntry(MANIFEST_ENTRY))
                zos.write(json.encodeToString(bundle).toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                val novelsDir = File(filesDir, "novels")
                if (novelsDir.exists()) {
                    novelsDir.walkTopDown().filter { it.isFile && !it.name.endsWith(".tmp") }.forEach { file ->
                        val rel = file.relativeTo(filesDir).path.replace('\\', '/')
                        zos.putNextEntry(ZipEntry("files/$rel"))
                        FileInputStream(file).use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
            }
            novels.size
        }
    }

    suspend fun restoreFromZip(inputStream: InputStream): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            var bundle: RvbBackupBundle? = null
            ZipInputStream(inputStream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (name == MANIFEST_ENTRY) {
                        val text = zis.readBytes().toString(Charsets.UTF_8)
                        bundle = json.decodeFromString<RvbBackupBundle>(text)
                    } else if (name.startsWith("files/") && !name.contains("..")) {
                        val rel = name.removePrefix("files/")
                        val target = File(filesDir, rel).canonicalFile
                        if (target.path.startsWith(filesDir.canonicalPath + File.separator)) {
                            target.parentFile?.mkdirs()
                            FileOutputStream(target).use { fos ->
                                zis.copyTo(fos)
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val parsed = bundle ?: error("Gói backup không có file $MANIFEST_ENTRY hợp lệ.")
            parsed.siteProfiles.forEach { p ->
                database.siteProfileDao().upsert(
                    SiteProfileEntity(
                        id = p.id,
                        domain = p.domain,
                        displayName = p.displayName,
                        rulesJson = p.rulesJson,
                        sourceType = p.sourceType,
                        healthStatus = p.healthStatus,
                        consecutiveFailures = 0,
                        version = p.version,
                        createdAt = p.createdAt,
                        updatedAt = p.updatedAt,
                    ),
                )
            }
            parsed.novels.forEach { n ->
                database.novelDao().upsert(
                    NovelEntity(
                        id = n.id,
                        titleOriginal = n.titleOriginal,
                        titleTranslated = n.titleTranslated,
                        author = n.author,
                        descriptionOriginal = n.descriptionOriginal,
                        descriptionTranslated = n.descriptionTranslated,
                        coverPath = n.coverPath,
                        sourceUrl = n.sourceUrl,
                        siteProfileId = n.siteProfileId,
                        readingStatus = n.readingStatus,
                        autoCheckUpdate = n.autoCheckUpdate,
                        autoDownloadNew = n.autoDownloadNew,
                        createdAt = n.createdAt,
                        updatedAt = n.updatedAt,
                    ),
                )
            }
            parsed.chapters.forEach { c ->
                database.chapterDao().upsert(
                    ChapterEntity(
                        id = c.id,
                        novelId = c.novelId,
                        chapterOrder = c.chapterOrder,
                        titleOriginal = c.titleOriginal,
                        titleTranslated = c.titleTranslated,
                        sourceUrl = c.sourceUrl,
                        downloadStatus = c.downloadStatus,
                        translationStatus = c.translationStatus,
                        activeVersionId = c.activeVersionId,
                        createdAt = c.createdAt,
                        updatedAt = c.updatedAt,
                    ),
                )
            }
            parsed.versions.forEach { v ->
                if (database.chapterVersionDao().getById(v.id) == null) {
                    runCatching {
                        database.chapterVersionDao().insert(
                            ChapterVersionEntity(
                                id = v.id,
                                chapterId = v.chapterId,
                                versionType = v.versionType,
                                revision = v.revision,
                                createdFromVersionId = v.createdFromVersionId,
                                status = v.status,
                                isCurrent = v.isCurrent,
                                filePath = v.filePath,
                                contentHash = v.contentHash,
                                blockCount = v.blockCount,
                                wordCount = v.wordCount,
                                modelUsed = v.modelUsed,
                                createdAt = v.createdAt,
                                updatedAt = v.updatedAt,
                            ),
                        )
                    }
                }
            }
            parsed.progress.forEach { pr ->
                database.readingProgressDao().upsert(
                    ReadingProgressEntity(
                        novelId = pr.novelId,
                        lastChapterId = pr.lastChapterId,
                        lastVersionId = pr.lastVersionId,
                        lastBlockId = pr.lastBlockId,
                        lastBlockOrdinal = pr.lastBlockOrdinal,
                        scrollOffsetPx = pr.scrollOffsetPx,
                        updatedAt = pr.updatedAt,
                    ),
                )
            }
            parsed.novels.size
        }
    }

    private companion object {
        const val MANIFEST_ENTRY = "backup_manifest.json"
    }
}
