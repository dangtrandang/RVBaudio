package com.rvbaudio.app.di

import android.content.Context
import androidx.room.Room
import com.rvbaudio.core.ai.AiConfigStore
import com.rvbaudio.core.ai.AiGateway
import com.rvbaudio.core.database.RvbDatabase
import com.rvbaudio.core.database.dao.AudioSegmentDao
import com.rvbaudio.core.database.dao.BackgroundTaskDao
import com.rvbaudio.core.database.dao.ChapterDao
import com.rvbaudio.core.database.dao.ChapterVersionDao
import com.rvbaudio.core.database.dao.MemoryDao
import com.rvbaudio.core.database.dao.NovelDao
import com.rvbaudio.core.database.dao.ReadingProgressDao
import com.rvbaudio.core.database.dao.SiteProfileDao
import com.rvbaudio.core.database.dao.SpeechDao
import com.rvbaudio.core.media.PlaybackManager
import com.rvbaudio.core.network.DomSimplifier
import com.rvbaudio.core.network.HttpFetcher
import com.rvbaudio.core.network.WebViewFetcher
import com.rvbaudio.core.storage.AudioCacheManager
import com.rvbaudio.core.storage.ChapterVersionStore
import com.rvbaudio.core.storage.FileStorageManager
import com.rvbaudio.core.storage.ReaderPreferences
import com.rvbaudio.core.task.ChapterDownloadExecutor
import com.rvbaudio.core.task.ChapterTranslateExecutor
import com.rvbaudio.core.task.TaskQueueManager
import com.rvbaudio.core.task.TaskRecoveryCoordinator
import com.rvbaudio.core.tts.ApiTtsEngine
import com.rvbaudio.core.tts.AudioSynthesisManager
import com.rvbaudio.core.tts.LocalAndroidTtsEngine
import com.rvbaudio.core.tts.TtsConfigStore
import com.rvbaudio.data.repository.ChapterRepository
import com.rvbaudio.data.repository.NovelRepository
import com.rvbaudio.data.repository.SiteProfileRepository
import com.rvbaudio.domain.service.AudiobookExporter
import com.rvbaudio.domain.service.BackupManager
import com.rvbaudio.domain.service.ExtractionEngine
import com.rvbaudio.domain.service.ImportCoordinator
import com.rvbaudio.domain.service.LlmSiteAnalyzer
import com.rvbaudio.domain.service.MemoryContextBuilder
import com.rvbaudio.domain.service.MemoryManager
import com.rvbaudio.domain.service.ReadabilityFallback
import com.rvbaudio.domain.service.ReadingPositionResolver
import com.rvbaudio.domain.service.SpeechScriptManager
import com.rvbaudio.domain.service.StaleSegmentDetector
import com.rvbaudio.domain.service.TextBlockParser
import com.rvbaudio.domain.service.TranslationManager
import com.rvbaudio.domain.service.TxtImporter
import com.rvbaudio.domain.service.VersionEditService

/**
 * Manual DI container scoped to the Application lifecycle.
 * Holds only applicationContext to prevent leaking Activity instances.
 */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    val textBlockParser: TextBlockParser by lazy { TextBlockParser() }
    val aiConfigStore: AiConfigStore by lazy { AiConfigStore(appContext) }
    val aiGateway: AiGateway by lazy { AiGateway(aiConfigStore) }

    val fileStorageManager: FileStorageManager by lazy {
        FileStorageManager(
            rootDir = appContext.filesDir,
            textBlockParser = textBlockParser,
        )
    }

    val database: RvbDatabase by lazy {
        Room.databaseBuilder(
            appContext,
            RvbDatabase::class.java,
            DATABASE_NAME,
        )
            .addMigrations(
                RvbDatabase.MIGRATION_1_2,
                RvbDatabase.MIGRATION_2_3,
                RvbDatabase.MIGRATION_3_4,
            )
            .build()
    }

    val novelDao: NovelDao by lazy { database.novelDao() }
    val chapterDao: ChapterDao by lazy { database.chapterDao() }
    val chapterVersionDao: ChapterVersionDao by lazy { database.chapterVersionDao() }
    val readingProgressDao: ReadingProgressDao by lazy { database.readingProgressDao() }
    val backgroundTaskDao: BackgroundTaskDao by lazy { database.backgroundTaskDao() }
    val siteProfileDao: SiteProfileDao by lazy { database.siteProfileDao() }
    val memoryDao: MemoryDao by lazy { database.memoryDao() }
    val speechDao: SpeechDao by lazy { database.speechDao() }
    val audioSegmentDao: AudioSegmentDao by lazy { database.audioSegmentDao() }

    val httpFetcher: HttpFetcher by lazy { HttpFetcher() }
    val webViewFetcher: WebViewFetcher by lazy { WebViewFetcher(appContext) }
    val domSimplifier: DomSimplifier by lazy { DomSimplifier() }
    val readabilityFallback: ReadabilityFallback by lazy { ReadabilityFallback() }
    val extractionEngine: ExtractionEngine by lazy { ExtractionEngine(readabilityFallback) }

    val chapterVersionStore: ChapterVersionStore by lazy {
        ChapterVersionStore(
            database = database,
            fileStorageManager = fileStorageManager,
        )
    }

    val novelRepository: NovelRepository by lazy {
        NovelRepository(
            novelDao = novelDao,
            chapterDao = chapterDao,
            readingProgressDao = readingProgressDao,
            fileStorageManager = fileStorageManager,
        )
    }

    val txtImporter: TxtImporter by lazy { TxtImporter() }
    val readingPositionResolver: ReadingPositionResolver by lazy { ReadingPositionResolver() }
    val readerPreferences: ReaderPreferences by lazy { ReaderPreferences(appContext) }

    val chapterRepository: ChapterRepository by lazy {
        ChapterRepository(
            novelDao = novelDao,
            chapterDao = chapterDao,
            chapterVersionDao = chapterVersionDao,
            readingProgressDao = readingProgressDao,
            chapterVersionStore = chapterVersionStore,
            textBlockParser = textBlockParser,
        )
    }

    val siteProfileRepository: SiteProfileRepository by lazy {
        SiteProfileRepository(siteProfileDao)
    }

    val importCoordinator: ImportCoordinator by lazy {
        ImportCoordinator(
            httpFetcher = httpFetcher,
            webViewFetcher = webViewFetcher,
            extractionEngine = extractionEngine,
            siteProfileRepository = siteProfileRepository,
            novelRepository = novelRepository,
            novelDao = novelDao,
            chapterDao = chapterDao,
            chapterVersionStore = chapterVersionStore,
            textBlockParser = textBlockParser,
        )
    }

    val taskRecoveryCoordinator: TaskRecoveryCoordinator by lazy {
        TaskRecoveryCoordinator(
            backgroundTaskDao = backgroundTaskDao,
            fileStorageManager = fileStorageManager,
        )
    }

    val taskQueueManager: TaskQueueManager by lazy {
        TaskQueueManager(
            appContext = appContext,
            backgroundTaskDao = backgroundTaskDao,
        )
    }

    val chapterDownloadExecutor: ChapterDownloadExecutor by lazy {
        ChapterDownloadExecutor(
            backgroundTaskDao = backgroundTaskDao,
            chapterDao = chapterDao,
            chapterVersionDao = chapterVersionDao,
            siteProfileRepository = siteProfileRepository,
            importCoordinator = importCoordinator,
            extractionEngine = extractionEngine,
            textBlockParser = textBlockParser,
            chapterVersionStore = chapterVersionStore,
        )
    }

    val memoryContextBuilder: MemoryContextBuilder by lazy {
        MemoryContextBuilder(memoryDao)
    }

    val memoryManager: MemoryManager by lazy {
        MemoryManager(
            aiGateway = aiGateway,
            chapterDao = chapterDao,
            chapterRepository = chapterRepository,
            memoryDao = memoryDao,
        )
    }

    val translationManager: TranslationManager by lazy {
        TranslationManager(
            aiGateway = aiGateway,
            novelDao = novelDao,
            chapterDao = chapterDao,
            chapterVersionDao = chapterVersionDao,
            chapterVersionStore = chapterVersionStore,
            textBlockParser = textBlockParser,
        ).apply {
            memoryContextProvider = { novelId, chapterOrder, rawText ->
                memoryContextBuilder.buildContextForChapter(novelId, chapterOrder, rawText)
            }
        }
    }

    val chapterTranslateExecutor: ChapterTranslateExecutor by lazy {
        ChapterTranslateExecutor(
            backgroundTaskDao = backgroundTaskDao,
            chapterDao = chapterDao,
            translationManager = translationManager,
        )
    }

    val staleSegmentDetector: StaleSegmentDetector by lazy {
        StaleSegmentDetector(speechDao)
    }

    val versionEditService: VersionEditService by lazy {
        VersionEditService(
            textBlockParser = textBlockParser,
            chapterVersionStore = chapterVersionStore,
        ).apply {
            onVersionEdited = { chapterId, updatedBlocks ->
                staleSegmentDetector.markStaleForChapter(chapterId, updatedBlocks)
            }
        }
    }

    val speechScriptManager: SpeechScriptManager by lazy {
        SpeechScriptManager(
            chapterRepository = chapterRepository,
            speechDao = speechDao,
            textBlockParser = textBlockParser,
            aiGateway = aiGateway,
        )
    }

    val ttsConfigStore: TtsConfigStore by lazy { TtsConfigStore(appContext) }
    val localAndroidTtsEngine: LocalAndroidTtsEngine by lazy { LocalAndroidTtsEngine(appContext) }
    val apiTtsEngine: ApiTtsEngine by lazy { ApiTtsEngine() }

    val audioCacheManager: AudioCacheManager by lazy {
        AudioCacheManager(
            cacheRootDir = appContext.cacheDir,
            audioSegmentDao = audioSegmentDao,
        )
    }

    val audioSynthesisManager: AudioSynthesisManager by lazy {
        AudioSynthesisManager(
            ttsConfigStore = ttsConfigStore,
            localTtsEngine = localAndroidTtsEngine,
            apiTtsEngine = apiTtsEngine,
            audioSegmentDao = audioSegmentDao,
            audioCacheManager = audioCacheManager,
            speechScriptManager = speechScriptManager,
            textBlockParser = textBlockParser,
        )
    }

    val playbackManager: PlaybackManager by lazy {
        PlaybackManager(
            appContext = appContext,
            chapterDao = chapterDao,
            chapterRepository = chapterRepository,
            speechDao = speechDao,
            speechScriptManager = speechScriptManager,
            audioSynthesisManager = audioSynthesisManager,
            audioCacheManager = audioCacheManager,
            ttsConfigStore = ttsConfigStore,
        )
    }

    val audiobookExporter: AudiobookExporter by lazy {
        AudiobookExporter(
            filesDir = appContext.filesDir,
            speechScriptManager = speechScriptManager,
            speechDao = speechDao,
            audioSynthesisManager = audioSynthesisManager,
            audioSegmentDao = audioSegmentDao,
        )
    }

    val backupManager: BackupManager by lazy {
        BackupManager(
            filesDir = appContext.filesDir,
            database = database,
        )
    }

    val llmSiteAnalyzer: LlmSiteAnalyzer by lazy {
        LlmSiteAnalyzer(
            aiGateway = aiGateway,
            domSimplifier = domSimplifier,
            extractionEngine = extractionEngine,
        )
    }

    private companion object {
        const val DATABASE_NAME = "rvbaudio.db"
    }
}
