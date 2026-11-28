package com.rvbaudio.app.navigation

import android.net.Uri

object Routes {
    const val HOME = "home"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val AI_SETTINGS = "ai_settings"
    const val TTS_SETTINGS = "tts_settings"
    const val STORAGE_BACKUP = "storage_backup"
    const val WEB_IMPORT = "web_import"
    const val ARG_URL = "url"
    const val BROWSER = "browser?$ARG_URL={$ARG_URL}"

    const val ARG_NOVEL_ID = "novelId"
    const val ARG_CHAPTER_ID = "chapterId"

    const val NOVEL_DETAIL = "novel/{$ARG_NOVEL_ID}"
    const val NOVEL_MEMORY = "novel/{$ARG_NOVEL_ID}/memory"
    const val READER = "reader/{$ARG_NOVEL_ID}/{$ARG_CHAPTER_ID}"
    const val SPEECH_SCRIPT = "speech/{$ARG_CHAPTER_ID}"

    fun novelDetail(novelId: String): String = "novel/$novelId"
    fun novelMemory(novelId: String): String = "novel/$novelId/memory"
    fun reader(novelId: String, chapterId: String): String = "reader/$novelId/$chapterId"
    fun speechScript(chapterId: String): String = "speech/$chapterId"
    fun browser(initialUrl: String = ""): String = "browser?$ARG_URL=${Uri.encode(initialUrl)}"
}
