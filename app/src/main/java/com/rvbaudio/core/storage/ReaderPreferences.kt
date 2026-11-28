package com.rvbaudio.core.storage

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ReaderThemeMode(val label: String) {
    LIGHT("Sáng"),
    SEPIA("Sepia"),
    DARK("Tối"),
}

enum class ReaderFontFamily(val label: String) {
    SANS("Sans"),
    SERIF("Serif"),
    MONOSPACE("Mono"),
}

data class ReaderSettings(
    val fontSizeSp: Float = 18f,
    val lineHeightMultiplier: Float = 1.65f,
    val paragraphSpacingDp: Float = 14f,
    val fontFamily: ReaderFontFamily = ReaderFontFamily.SERIF,
    val themeMode: ReaderThemeMode = ReaderThemeMode.SEPIA,
)

class ReaderPreferences(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<ReaderSettings> = _settings.asStateFlow()

    private fun load(): ReaderSettings {
        val fontName = prefs.getString(KEY_FONT_FAMILY, ReaderFontFamily.SERIF.name)
        val themeName = prefs.getString(KEY_THEME_MODE, ReaderThemeMode.SEPIA.name)
        return ReaderSettings(
            fontSizeSp = prefs.getFloat(KEY_FONT_SIZE, 18f).coerceIn(14f, 28f),
            lineHeightMultiplier = prefs.getFloat(KEY_LINE_HEIGHT, 1.65f).coerceIn(1.3f, 2.2f),
            paragraphSpacingDp = prefs.getFloat(KEY_PARAGRAPH_SPACING, 14f).coerceIn(8f, 24f),
            fontFamily = ReaderFontFamily.entries.firstOrNull { it.name == fontName }
                ?: ReaderFontFamily.SERIF,
            themeMode = ReaderThemeMode.entries.firstOrNull { it.name == themeName }
                ?: ReaderThemeMode.SEPIA,
        )
    }

    fun update(transform: (ReaderSettings) -> ReaderSettings) {
        val next = transform(_settings.value).let {
            it.copy(
                fontSizeSp = it.fontSizeSp.coerceIn(14f, 28f),
                lineHeightMultiplier = it.lineHeightMultiplier.coerceIn(1.3f, 2.2f),
                paragraphSpacingDp = it.paragraphSpacingDp.coerceIn(8f, 24f),
            )
        }
        _settings.value = next
        prefs.edit()
            .putFloat(KEY_FONT_SIZE, next.fontSizeSp)
            .putFloat(KEY_LINE_HEIGHT, next.lineHeightMultiplier)
            .putFloat(KEY_PARAGRAPH_SPACING, next.paragraphSpacingDp)
            .putString(KEY_FONT_FAMILY, next.fontFamily.name)
            .putString(KEY_THEME_MODE, next.themeMode.name)
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "rvb_reader_prefs"
        const val KEY_FONT_SIZE = "font_size_sp"
        const val KEY_LINE_HEIGHT = "line_height_mult"
        const val KEY_PARAGRAPH_SPACING = "paragraph_spacing_dp"
        const val KEY_FONT_FAMILY = "font_family"
        const val KEY_THEME_MODE = "theme_mode"
    }
}
