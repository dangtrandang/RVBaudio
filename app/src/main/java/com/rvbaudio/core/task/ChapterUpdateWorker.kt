package com.rvbaudio.core.task

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.rvbaudio.RvbAudioApp
import com.rvbaudio.domain.model.DownloadStatus
import com.rvbaudio.domain.service.ImportNovelResult
import java.util.concurrent.TimeUnit

class ChapterUpdateWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? RvbAudioApp ?: return Result.failure()
        val container = app.appContainer

        val novels = container.novelDao.getAutoUpdateNovels()
        for (novel in novels) {
            val res = container.importCoordinator.refreshNovelToc(novel.id)
            if (res is ImportNovelResult.Success && res.addedChapterCount > 0 && novel.autoDownloadNew) {
                val pendingIds = container.chapterDao.getByNovelId(novel.id)
                    .filter { it.downloadStatus == DownloadStatus.NOT_DOWNLOADED && !it.sourceUrl.isNullOrBlank() }
                    .map { it.id }
                if (pendingIds.isNotEmpty()) {
                    container.taskQueueManager.enqueueDownloadChapters(novel.id, pendingIds)
                }
            }
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "rvbaudio_chapter_update_check"

        fun schedulePeriodicCheck(context: Context, intervalHours: Long = 12L) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<ChapterUpdateWorker>(
                intervalHours.coerceIn(12L, 24L),
                TimeUnit.HOURS,
            )
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }

        fun cancelPeriodicCheck(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
