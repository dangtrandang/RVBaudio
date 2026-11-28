package com.rvbaudio.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class TextBlock(
    val blockId: String,
    val ordinal: Int,
    val text: String,
    val textHash: String,
    val sourceBlockId: String? = null,
)

@Serializable
data class ChapterVersionSnapshot(
    val versionId: String,
    val chapterId: String,
    val versionType: String,
    val revision: Int,
    val createdFromVersionId: String? = null,
    val blocks: List<TextBlock>,
)

object ReadingStatus {
    const val READING = "READING"
    const val PLAN_TO_READ = "PLAN_TO_READ"
    const val COMPLETED = "COMPLETED"
    const val ON_HOLD = "ON_HOLD"
    const val DROPPED = "DROPPED"
}

object DownloadStatus {
    const val NOT_DOWNLOADED = "NOT_DOWNLOADED"
    const val DOWNLOADING = "DOWNLOADING"
    const val DOWNLOADED = "DOWNLOADED"
    const val FAILED = "FAILED"
}

object TranslationStatus {
    const val NONE = "NONE"
    const val QUEUED = "QUEUED"
    const val TRANSLATING = "TRANSLATING"
    const val TRANSLATED = "TRANSLATED"
    const val FAILED = "FAILED"
}

object VersionType {
    const val ORIGINAL = "ORIGINAL"
    const val TRANSLATION = "TRANSLATION"
    const val EDITED = "EDITED"
}

object VersionStatus {
    const val DRAFT = "DRAFT"
    const val GENERATING = "GENERATING"
    const val READY = "READY"
    const val FAILED = "FAILED"
}

object TaskType {
    const val DOWNLOAD_CHAPTERS = "DOWNLOAD_CHAPTERS"
    const val TRANSLATE_CHAPTERS = "TRANSLATE_CHAPTERS"
    const val ANALYZE_MEMORY = "ANALYZE_MEMORY"
    const val GENERATE_SCRIPT = "GENERATE_SCRIPT"
    const val SYNTH_AUDIO = "SYNTH_AUDIO"
    const val CHECK_UPDATES = "CHECK_UPDATES"
}

object TaskStatus {
    const val QUEUED = "QUEUED"
    const val RUNNING = "RUNNING"
    const val PAUSED = "PAUSED"
    const val COMPLETED = "COMPLETED"
    const val FAILED = "FAILED"
    const val CANCELLED = "CANCELLED"
}
