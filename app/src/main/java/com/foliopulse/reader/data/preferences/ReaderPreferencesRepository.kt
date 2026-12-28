package com.foliopulse.reader.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.foliopulse.reader.data.model.AmazonRegion
import com.foliopulse.reader.data.model.ReaderFont
import com.foliopulse.reader.data.model.ReaderSettings
import com.foliopulse.reader.data.model.ReaderTheme
import com.foliopulse.reader.data.model.ReadingMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "reader_settings")

class ReaderPreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME = stringPreferencesKey("reader_theme")
        val FONT = stringPreferencesKey("reader_font")
        val FONT_SIZE = floatPreferencesKey("font_size_sp")
        val LINE_HEIGHT = floatPreferencesKey("line_height_multiplier")
        val MARGIN_DP = intPreferencesKey("horizontal_margin_dp")
        val READING_MODE = stringPreferencesKey("reading_mode")
        val AMAZON_REGION = stringPreferencesKey("amazon_region")
        val KINDLE_DESKTOP_MODE = booleanPreferencesKey("kindle_desktop_mode")
        val KINDLE_TINT_MODE = stringPreferencesKey("kindle_tint_mode")
    }

    val settingsFlow: Flow<ReaderSettings> = context.dataStore.data.map { prefs ->
        ReaderSettings(
            theme = ReaderTheme.fromString(prefs[Keys.THEME] ?: ReaderTheme.SEPIA.name),
            font = ReaderFont.fromString(prefs[Keys.FONT] ?: ReaderFont.SERIF.name),
            fontSizeSp = prefs[Keys.FONT_SIZE] ?: 18f,
            lineHeightMultiplier = prefs[Keys.LINE_HEIGHT] ?: 1.6f,
            horizontalMarginDp = prefs[Keys.MARGIN_DP] ?: 20,
            readingMode = ReadingMode.fromString(prefs[Keys.READING_MODE] ?: ReadingMode.PAGED.name),
            amazonRegion = AmazonRegion.fromString(prefs[Keys.AMAZON_REGION] ?: AmazonRegion.US.name),
            kindleDesktopMode = prefs[Keys.KINDLE_DESKTOP_MODE] ?: false,
            kindleTintMode = prefs[Keys.KINDLE_TINT_MODE] ?: "NONE"
        )
    }

    suspend fun setTheme(theme: ReaderTheme) {
        context.dataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun setFont(font: ReaderFont) {
        context.dataStore.edit { it[Keys.FONT] = font.name }
    }

    suspend fun setFontSize(sizeSp: Float) {
        context.dataStore.edit { it[Keys.FONT_SIZE] = sizeSp.coerceIn(13f, 30f) }
    }

    suspend fun setLineHeight(multiplier: Float) {
        context.dataStore.edit { it[Keys.LINE_HEIGHT] = multiplier.coerceIn(1.2f, 2.2f) }
    }

    suspend fun setHorizontalMargin(marginDp: Int) {
        context.dataStore.edit { it[Keys.MARGIN_DP] = marginDp.coerceIn(12, 40) }
    }

    suspend fun setReadingMode(mode: ReadingMode) {
        context.dataStore.edit { it[Keys.READING_MODE] = mode.name }
    }

    suspend fun setAmazonRegion(region: AmazonRegion) {
        context.dataStore.edit { it[Keys.AMAZON_REGION] = region.name }
    }

    suspend fun setKindleDesktopMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.KINDLE_DESKTOP_MODE] = enabled }
    }

    suspend fun setKindleTintMode(mode: String) {
        context.dataStore.edit { it[Keys.KINDLE_TINT_MODE] = mode }
    }
}
