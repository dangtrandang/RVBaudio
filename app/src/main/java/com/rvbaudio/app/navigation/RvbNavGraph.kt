package com.rvbaudio.app.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.rvbaudio.app.di.AppContainer
import com.rvbaudio.feature.browser.BrowserScreen
import com.rvbaudio.feature.home.HomeScreen
import com.rvbaudio.feature.home.HomeViewModel
import com.rvbaudio.feature.library.LibraryScreen
import com.rvbaudio.feature.library.LibraryViewModel
import com.rvbaudio.feature.memory.NovelMemoryScreen
import com.rvbaudio.feature.novel.NovelDetailScreen
import com.rvbaudio.feature.novel.NovelDetailViewModel
import com.rvbaudio.feature.player.MiniPlayerBar
import com.rvbaudio.feature.reader.ReaderScreen
import com.rvbaudio.feature.reader.ReaderViewModel
import com.rvbaudio.feature.settings.AiSettingsScreen
import com.rvbaudio.feature.settings.SettingsScreen
import com.rvbaudio.feature.settings.StorageAndBackupScreen
import com.rvbaudio.feature.settings.TtsSettingsScreen
import com.rvbaudio.feature.speech.SpeechScriptScreen
import com.rvbaudio.feature.webimport.WebImportScreen
import com.rvbaudio.feature.webimport.WebImportViewModel

private data class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val topLevelDestinations = listOf(
    TopLevelDestination(
        route = Routes.HOME,
        label = "Home",
        icon = Icons.Outlined.Home,
    ),
    TopLevelDestination(
        route = Routes.LIBRARY,
        label = "Library",
        icon = Icons.AutoMirrored.Outlined.List,
    ),
    TopLevelDestination(
        route = Routes.SETTINGS,
        label = "Settings",
        icon = Icons.Outlined.Settings,
    ),
)

@Composable
fun RvbAudioRoot(
    appContainer: AppContainer,
    navController: NavHostController = rememberNavController(),
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showBottomBar = topLevelDestinations.any { it.route == currentRoute }
    val playbackState by appContainer.playbackManager.state.collectAsStateWithLifecycle()

    Scaffold(
        bottomBar = {
            Column {
                MiniPlayerBar(
                    state = playbackState,
                    onTogglePlayPause = appContainer.playbackManager::togglePlayPause,
                    onPrevious = appContainer.playbackManager::skipPreviousSegment,
                    onNext = appContainer.playbackManager::skipNextSegment,
                    onStop = appContainer.playbackManager::stop,
                )
                if (showBottomBar) {
                    NavigationBar {
                        topLevelDestinations.forEach { destination ->
                            val selected = currentRoute == destination.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (!selected) {
                                        navController.navigate(destination.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = destination.icon,
                                        contentDescription = destination.label,
                                    )
                                },
                                label = { Text(text = destination.label) },
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        RvbNavGraph(
            appContainer = appContainer,
            navController = navController,
            activeAudioBlockId = playbackState.activeBlockId,
            modifier = Modifier.padding(innerPadding),
        )
    }
}

@Composable
fun RvbNavGraph(
    appContainer: AppContainer,
    navController: NavHostController,
    activeAudioBlockId: String? = null,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
        modifier = modifier,
    ) {
        composable(Routes.HOME) {
            val vm: HomeViewModel = viewModel(
                factory = HomeViewModel.Factory(appContainer.novelRepository),
            )
            HomeScreen(
                viewModel = vm,
                onOpenNovel = { novelId ->
                    navController.navigate(Routes.novelDetail(novelId))
                },
                onContinueReading = { novelId, chapterId ->
                    navController.navigate(Routes.reader(novelId, chapterId))
                },
            )
        }
        composable(Routes.LIBRARY) {
            val vm: LibraryViewModel = viewModel(
                factory = LibraryViewModel.Factory(appContainer.novelRepository),
            )
            LibraryScreen(
                viewModel = vm,
                onOpenNovel = { novelId ->
                    navController.navigate(Routes.novelDetail(novelId))
                },
                onOpenWebImport = {
                    navController.navigate(Routes.WEB_IMPORT)
                },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                onOpenAiSettings = { navController.navigate(Routes.AI_SETTINGS) },
                onOpenTtsSettings = { navController.navigate(Routes.TTS_SETTINGS) },
                onOpenStorageBackup = { navController.navigate(Routes.STORAGE_BACKUP) },
                onOpenWebImport = { navController.navigate(Routes.WEB_IMPORT) },
                onOpenBrowser = { navController.navigate(Routes.browser()) },
            )
        }
        composable(Routes.AI_SETTINGS) {
            AiSettingsScreen(
                configStore = appContainer.aiConfigStore,
                aiGateway = appContainer.aiGateway,
                onBack = { navController.popBackStack() },
            )
        }
        composable(Routes.TTS_SETTINGS) {
            TtsSettingsScreen(
                ttsConfigStore = appContainer.ttsConfigStore,
                onBack = { navController.popBackStack() },
            )
        }
        composable(Routes.STORAGE_BACKUP) {
            StorageAndBackupScreen(
                backupManager = appContainer.backupManager,
                audioCacheManager = appContainer.audioCacheManager,
                audioSegmentDao = appContainer.audioSegmentDao,
                fileStorageManager = appContainer.fileStorageManager,
                onBack = { navController.popBackStack() },
            )
        }
        composable(
            route = Routes.SPEECH_SCRIPT,
            arguments = listOf(navArgument(Routes.ARG_CHAPTER_ID) { type = NavType.StringType }),
        ) { backStackEntry ->
            val chapterId = backStackEntry.arguments?.getString(Routes.ARG_CHAPTER_ID) ?: return@composable
            SpeechScriptScreen(
                chapterId = chapterId,
                speechDao = appContainer.speechDao,
                speechScriptManager = appContainer.speechScriptManager,
                onBack = { navController.popBackStack() },
            )
        }
        composable(Routes.WEB_IMPORT) {
            val vm: WebImportViewModel = viewModel(
                factory = WebImportViewModel.Factory(
                    importCoordinator = appContainer.importCoordinator,
                    siteProfileRepository = appContainer.siteProfileRepository,
                    llmSiteAnalyzer = appContainer.llmSiteAnalyzer,
                ),
            )
            WebImportScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onOpenBrowser = { initialUrl ->
                    navController.navigate(Routes.browser(initialUrl))
                },
                onNovelImported = { novelId ->
                    navController.navigate(Routes.novelDetail(novelId))
                },
            )
        }
        composable(
            route = Routes.BROWSER,
            arguments = listOf(
                navArgument(Routes.ARG_URL) {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) { backStackEntry ->
            val initialUrl = backStackEntry.arguments?.getString(Routes.ARG_URL).orEmpty()
            BrowserScreen(
                initialUrl = initialUrl,
                importCoordinator = appContainer.importCoordinator,
                onBack = { navController.popBackStack() },
                onNovelImported = { novelId ->
                    navController.navigate(Routes.novelDetail(novelId))
                },
            )
        }
        composable(
            route = Routes.NOVEL_DETAIL,
            arguments = listOf(navArgument(Routes.ARG_NOVEL_ID) { type = NavType.StringType }),
        ) { backStackEntry ->
            val novelId = backStackEntry.arguments?.getString(Routes.ARG_NOVEL_ID) ?: return@composable
            val vm: NovelDetailViewModel = viewModel(
                key = "novel_$novelId",
                factory = NovelDetailViewModel.Factory(
                    novelId = novelId,
                    novelRepository = appContainer.novelRepository,
                    chapterRepository = appContainer.chapterRepository,
                    txtImporter = appContainer.txtImporter,
                    importCoordinator = appContainer.importCoordinator,
                    taskQueueManager = appContainer.taskQueueManager,
                    translationManager = appContainer.translationManager,
                ),
            )
            NovelDetailScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onOpenChapter = { chapterId ->
                    navController.navigate(Routes.reader(novelId, chapterId))
                },
                onOpenMemory = {
                    navController.navigate(Routes.novelMemory(novelId))
                },
            )
        }
        composable(
            route = Routes.NOVEL_MEMORY,
            arguments = listOf(navArgument(Routes.ARG_NOVEL_ID) { type = NavType.StringType }),
        ) { backStackEntry ->
            val novelId = backStackEntry.arguments?.getString(Routes.ARG_NOVEL_ID) ?: return@composable
            NovelMemoryScreen(
                novelId = novelId,
                memoryDao = appContainer.memoryDao,
                memoryManager = appContainer.memoryManager,
                onBack = { navController.popBackStack() },
            )
        }
        composable(
            route = Routes.READER,
            arguments = listOf(
                navArgument(Routes.ARG_NOVEL_ID) { type = NavType.StringType },
                navArgument(Routes.ARG_CHAPTER_ID) { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            val novelId = backStackEntry.arguments?.getString(Routes.ARG_NOVEL_ID) ?: return@composable
            val chapterId = backStackEntry.arguments?.getString(Routes.ARG_CHAPTER_ID) ?: return@composable
            val vm: ReaderViewModel = viewModel(
                key = "reader_${novelId}_$chapterId",
                factory = ReaderViewModel.Factory(
                    novelId = novelId,
                    initialChapterId = chapterId,
                    novelRepository = appContainer.novelRepository,
                    chapterRepository = appContainer.chapterRepository,
                    chapterVersionDao = appContainer.chapterVersionDao,
                    readerPreferences = appContainer.readerPreferences,
                    positionResolver = appContainer.readingPositionResolver,
                    translationManager = appContainer.translationManager,
                    versionEditService = appContainer.versionEditService,
                ),
            )
            ReaderScreen(
                viewModel = vm,
                activeAudioBlockId = activeAudioBlockId,
                onPlayAudiobook = { nId, cId ->
                    appContainer.playbackManager.playChapter(nId, cId)
                },
                onOpenSpeechScript = { cId ->
                    navController.navigate(Routes.speechScript(cId))
                },
                onBack = { navController.popBackStack() },
            )
        }
    }
}
