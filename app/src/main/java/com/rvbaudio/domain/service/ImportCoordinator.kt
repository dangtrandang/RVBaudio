package com.rvbaudio.domain.service

import com.rvbaudio.core.database.dao.ChapterDao
import com.rvbaudio.core.database.dao.NovelDao
import com.rvbaudio.core.database.entity.ChapterEntity
import com.rvbaudio.core.network.HttpFetcher
import com.rvbaudio.core.network.WebViewFetcher
import com.rvbaudio.core.storage.ChapterVersionStore
import com.rvbaudio.core.storage.SaveVersionResult
import com.rvbaudio.data.repository.NovelRepository
import com.rvbaudio.data.repository.SiteProfileRepository
import com.rvbaudio.domain.model.DownloadStatus
import com.rvbaudio.domain.model.FetchStrategy
import com.rvbaudio.domain.model.PageSnapshot
import com.rvbaudio.domain.model.ReadingStatus
import com.rvbaudio.domain.model.VersionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

sealed interface ImportNovelResult {
    data class Success(
        val novelId: String,
        val novelTitle: String,
        val addedChapterCount: Int,
        val isExistingNovel: Boolean,
        val usedFallback: Boolean,
    ) : ImportNovelResult

    data class Failure(val reason: String) : ImportNovelResult
}

/**
 * Single unified web import coordinator shared by URL Import and integrated Browser.
 */
class ImportCoordinator(
    private val httpFetcher: HttpFetcher,
    private val webViewFetcher: WebViewFetcher,
    private val extractionEngine: ExtractionEngine,
    private val siteProfileRepository: SiteProfileRepository,
    private val novelRepository: NovelRepository,
    private val novelDao: NovelDao,
    private val chapterDao: ChapterDao,
    private val chapterVersionStore: ChapterVersionStore,
    private val textBlockParser: TextBlockParser,
) {
    suspend fun fetchSnapshot(url: String, forceWebView: Boolean = false): PageSnapshot {
        val normalizedUrl = normalizeUrl(url)
        val domain = extractionEngine.extractDomain(normalizedUrl)
        val profile = siteProfileRepository.getByDomain(domain)
        val rules = profile?.let { siteProfileRepository.parseRules(it) }
        val useWebView = forceWebView || rules?.fetchStrategy == FetchStrategy.WEBVIEW_ONLY

        return if (useWebView) {
            webViewFetcher.fetch(normalizedUrl)
        } else {
            try {
                val snapshot = httpFetcher.fetch(normalizedUrl)
                if (snapshot.httpStatusCode in listOf(403, 503) || snapshot.rawHtml.length < 300) {
                    webViewFetcher.fetch(normalizedUrl)
                } else {
                    snapshot
                }
            } catch (_: Throwable) {
                webViewFetcher.fetch(normalizedUrl)
            }
        }
    }

    suspend fun importFromUrl(url: String, forceWebView: Boolean = false): ImportNovelResult {
        val normalizedUrl = normalizeUrl(url)
        if (normalizedUrl.isBlank()) return ImportNovelResult.Failure("URL không hợp lệ.")
        return try {
            val snapshot = fetchSnapshot(normalizedUrl, forceWebView)
            importFromSnapshot(snapshot)
        } catch (t: Throwable) {
            ImportNovelResult.Failure(t.message ?: "Không thể tải trang web.")
        }
    }

    suspend fun importFromSnapshot(snapshot: PageSnapshot): ImportNovelResult = withContext(Dispatchers.IO) {
        if (snapshot.rawHtml.isBlank()) {
            return@withContext ImportNovelResult.Failure("Trang web không có nội dung HTML.")
        }

        val domain = extractionEngine.extractDomain(snapshot.finalUrl)
        val profile = siteProfileRepository.getByDomain(domain)
        val rules = profile?.let { siteProfileRepository.parseRules(it) }

        val metadata = extractionEngine.extractMetadata(snapshot, rules)
        val toc = extractionEngine.extractToc(snapshot, rules)

        val existingNovel = novelDao.getBySourceUrl(snapshot.finalUrl)
        val novel = if (existingNovel != null) {
            existingNovel
        } else {
            val coverBytes = metadata.coverUrl?.let { httpFetcher.fetchBytes(it) }
            novelRepository.createNovel(
                title = metadata.title,
                author = metadata.author,
                description = metadata.description,
                readingStatus = ReadingStatus.PLAN_TO_READ,
                coverBytes = coverBytes,
                sourceUrl = snapshot.finalUrl,
                siteProfileId = profile?.id,
            )
        }

        val existingChapters = chapterDao.getByNovelId(novel.id)
        val existingUrls = existingChapters.mapNotNull { it.sourceUrl }.toHashSet()
        var nextOrder = (chapterDao.getMaxChapterOrder(novel.id) ?: 0) + 1
        val now = System.currentTimeMillis()

        if (toc.items.isNotEmpty()) {
            val newChapters = mutableListOf<ChapterEntity>()
            for (item in toc.items) {
                if (existingUrls.add(item.url)) {
                    newChapters.add(
                        ChapterEntity(
                            id = UUID.randomUUID().toString(),
                            novelId = novel.id,
                            chapterOrder = nextOrder++,
                            titleOriginal = item.title,
                            sourceUrl = item.url,
                            downloadStatus = DownloadStatus.NOT_DOWNLOADED,
                            createdAt = now,
                            updatedAt = now,
                        ),
                    )
                }
            }
            if (newChapters.isNotEmpty()) {
                chapterDao.upsertAll(newChapters)
            }
            profile?.let { siteProfileRepository.recordSuccess(it.id) }
            return@withContext ImportNovelResult.Success(
                novelId = novel.id,
                novelTitle = novel.titleOriginal,
                addedChapterCount = newChapters.size,
                isExistingNovel = existingNovel != null,
                usedFallback = rules == null,
            )
        }

        // Single-chapter page fallback: extract content directly from current page
        val extractedChapter = extractionEngine.extractChapter(snapshot, rules)
        val blocks = textBlockParser.parseToBlocks(extractedChapter.content)
        if (blocks.isEmpty()) {
            profile?.let { siteProfileRepository.recordFailure(it.id) }
            return@withContext ImportNovelResult.Failure(
                "Không tìm thấy mục lục hoặc nội dung chương trên trang này. Hãy thử mở trong Trình duyệt hoặc tạo Site Profile cho $domain.",
            )
        }

        var addedCount = 0
        if (existingUrls.add(snapshot.finalUrl)) {
            val chapterId = UUID.randomUUID().toString()
            chapterDao.upsert(
                ChapterEntity(
                    id = chapterId,
                    novelId = novel.id,
                    chapterOrder = nextOrder,
                    titleOriginal = extractedChapter.title,
                    sourceUrl = snapshot.finalUrl,
                    downloadStatus = DownloadStatus.DOWNLOADED,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            val saveRes = chapterVersionStore.saveNewVersion(
                novelId = novel.id,
                chapterId = chapterId,
                versionType = VersionType.ORIGINAL,
                blocks = blocks,
                setAsActive = true,
                nowMillis = now,
            )
            if (saveRes is SaveVersionResult.Success) {
                addedCount = 1
            }
        }
        profile?.let { siteProfileRepository.recordSuccess(it.id) }
        ImportNovelResult.Success(
            novelId = novel.id,
            novelTitle = novel.titleOriginal,
            addedChapterCount = addedCount,
            isExistingNovel = existingNovel != null,
            usedFallback = extractedChapter.usedFallback,
        )
    }

    suspend fun refreshNovelToc(novelId: String): ImportNovelResult {
        val novel = novelDao.getById(novelId)
            ?: return ImportNovelResult.Failure("Không tìm thấy truyện.")
        val sourceUrl = novel.sourceUrl
            ?: return ImportNovelResult.Failure("Truyện thêm thủ công không có URL nguồn.")
        return importFromUrl(sourceUrl)
    }

    private fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }
}
