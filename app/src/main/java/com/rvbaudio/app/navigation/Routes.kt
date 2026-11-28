package com.rvbaudio.app.navigation

object Routes {
    const val HOME = "home"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"

    const val ARG_NOVEL_ID = "novelId"
    const val ARG_CHAPTER_ID = "chapterId"

    const val NOVEL_DETAIL = "novel/{$ARG_NOVEL_ID}"
    const val READER = "reader/{$ARG_NOVEL_ID}/{$ARG_CHAPTER_ID}"

    fun novelDetail(novelId: String): String = "novel/$novelId"
    fun reader(novelId: String, chapterId: String): String = "reader/$novelId/$chapterId"
}
