package com.pawar47.scanly.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pawar47.scanly.domain.model.DocumentSort
import com.pawar47.scanly.domain.model.FilterPreset
import com.pawar47.scanly.domain.pdf.PdfPageSize
import com.pawar47.scanly.domain.pdf.PdfQuality
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class ThemePreference { System, Light, Dark }

/** Everything the user can change. Immutable so screens can diff cheaply. */
data class AppSettings(
    val theme: ThemePreference = ThemePreference.System,
    val autoCapture: Boolean = true,
    val defaultFilter: FilterPreset = FilterPreset.Auto,
    val jpegQuality: Int = 88,
    val keepOriginals: Boolean = true,
    val gridLayout: Boolean = true,
    val sort: DocumentSort = DocumentSort.DateNewest,
    val pdfPageSize: PdfPageSize = PdfPageSize.A4,
    val pdfQuality: PdfQuality = PdfQuality.Balanced,
    val ocrAutoIndex: Boolean = true,
    val ocrLatin: Boolean = true,
    val ocrDevanagari: Boolean = false,
    val ocrChinese: Boolean = false,
    val ocrJapanese: Boolean = false,
    val ocrArabic: Boolean = false,
    val ocrUrdu: Boolean = false,
    val aiEnabled: Boolean = false,
    val aiProviderId: String = AiProviderCatalog.openAiCompatibleId,
    val aiBaseUrl: String = AiProviderCatalog.openAiCompatibleBaseUrl,
    val aiModel: String = AiProviderCatalog.openAiCompatibleDefaultModel,
    val aiConsentGiven: Boolean = false,
    val appLockEnabled: Boolean = false,
    val biometricUnlock: Boolean = true,
    val introCompleted: Boolean = false,
) {
    fun resolveDark(systemDark: Boolean): Boolean = when (theme) {
        ThemePreference.System -> systemDark
        ThemePreference.Light -> false
        ThemePreference.Dark -> true
    }
}

/**
 * Catalogue of AI endpoints the assistant can talk to. Provider-independent by design: the
 * app stores a base URL and model name, never a hardcoded provider or a bundled key.
 */
object AiProviderCatalog {
    const val openAiCompatibleId = "openai-compatible"
    const val openAiCompatibleBaseUrl = "https://api.openai.com/v1"
    const val openAiCompatibleDefaultModel = "gpt-4o-mini"

    const val anthropicId = "anthropic"
    const val anthropicBaseUrl = "https://api.anthropic.com/v1"
    const val anthropicDefaultModel = "claude-sonnet-4-5"

    val entries: List<AiProviderDescriptor> = listOf(
        AiProviderDescriptor(
            id = openAiCompatibleId,
            label = "OpenAI-compatible",
            defaultBaseUrl = openAiCompatibleBaseUrl,
            defaultModel = openAiCompatibleDefaultModel,
            hint = "Works with OpenAI, Azure OpenAI, OpenRouter, Ollama and LM Studio endpoints.",
        ),
        AiProviderDescriptor(
            id = anthropicId,
            label = "Anthropic",
            defaultBaseUrl = anthropicBaseUrl,
            defaultModel = anthropicDefaultModel,
            hint = "Messages API. Requires your own API key.",
        ),
    )
}

data class AiProviderDescriptor(
    val id: String,
    val label: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val hint: String,
)

private val Context.scanlyStore: DataStore<Preferences> by preferencesDataStore(name = "scanly_settings")

/**
 * Typed settings on top of DataStore. Corruption or I/O failure falls back to defaults rather
 * than crashing the app on launch.
 */
class SettingsRepository(private val context: Context) {

    val settings: Flow<AppSettings> = context.scanlyStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs -> prefs.toSettings() }

    suspend fun setTheme(value: ThemePreference) = edit { it[Keys.theme] = value.name }
    suspend fun setAutoCapture(value: Boolean) = edit { it[Keys.autoCapture] = value }
    suspend fun setDefaultFilter(value: FilterPreset) = edit { it[Keys.defaultFilter] = value.name }
    suspend fun setJpegQuality(value: Int) = edit { it[Keys.jpegQuality] = value.coerceIn(60, 100) }
    suspend fun setKeepOriginals(value: Boolean) = edit { it[Keys.keepOriginals] = value }
    suspend fun setGridLayout(value: Boolean) = edit { it[Keys.gridLayout] = value }
    suspend fun setSort(value: DocumentSort) = edit { it[Keys.sort] = value.name }
    suspend fun setPdfPageSize(value: PdfPageSize) = edit { it[Keys.pdfPageSize] = value.name }
    suspend fun setPdfQuality(value: PdfQuality) = edit { it[Keys.pdfQuality] = value.name }
    suspend fun setOcrAutoIndex(value: Boolean) = edit { it[Keys.ocrAutoIndex] = value }
    suspend fun setOcrLatin(value: Boolean) = edit { it[Keys.ocrLatin] = value }
    suspend fun setOcrDevanagari(value: Boolean) = edit { it[Keys.ocrDevanagari] = value }
    suspend fun setOcrChinese(value: Boolean) = edit { it[Keys.ocrChinese] = value }
    suspend fun setOcrJapanese(value: Boolean) = edit { it[Keys.ocrJapanese] = value }
    suspend fun setOcrArabic(value: Boolean) = edit { it[Keys.ocrArabic] = value }
    suspend fun setOcrUrdu(value: Boolean) = edit { it[Keys.ocrUrdu] = value }
    suspend fun setAiEnabled(value: Boolean) = edit { it[Keys.aiEnabled] = value }
    suspend fun setAiConsent(value: Boolean) = edit { it[Keys.aiConsent] = value }
    suspend fun setAiProvider(id: String, baseUrl: String, model: String) = edit {
        it[Keys.aiProviderId] = id
        it[Keys.aiBaseUrl] = baseUrl
        it[Keys.aiModel] = model
    }

    suspend fun setAppLockEnabled(value: Boolean) = edit { it[Keys.appLockEnabled] = value }
    suspend fun setBiometricUnlock(value: Boolean) = edit { it[Keys.biometricUnlock] = value }
    suspend fun setIntroCompleted(value: Boolean) = edit { it[Keys.introCompleted] = value }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.scanlyStore.edit { prefs -> block(prefs) }
    }

    private object Keys {
        val theme = stringPreferencesKey("theme")
        val autoCapture = booleanPreferencesKey("auto_capture")
        val defaultFilter = stringPreferencesKey("default_filter")
        val jpegQuality = intPreferencesKey("jpeg_quality")
        val keepOriginals = booleanPreferencesKey("keep_originals")
        val gridLayout = booleanPreferencesKey("grid_layout")
        val sort = stringPreferencesKey("sort")
        val pdfPageSize = stringPreferencesKey("pdf_page_size")
        val pdfQuality = stringPreferencesKey("pdf_quality")
        val ocrAutoIndex = booleanPreferencesKey("ocr_auto_index")
        val ocrLatin = booleanPreferencesKey("ocr_latin")
        val ocrDevanagari = booleanPreferencesKey("ocr_devanagari")
        val ocrChinese = booleanPreferencesKey("ocr_chinese")
        val ocrJapanese = booleanPreferencesKey("ocr_japanese")
        val ocrArabic = booleanPreferencesKey("ocr_arabic")
        val ocrUrdu = booleanPreferencesKey("ocr_urdu")
        val aiEnabled = booleanPreferencesKey("ai_enabled")
        val aiConsent = booleanPreferencesKey("ai_consent")
        val aiProviderId = stringPreferencesKey("ai_provider_id")
        val aiBaseUrl = stringPreferencesKey("ai_base_url")
        val aiModel = stringPreferencesKey("ai_model")
        val appLockEnabled = booleanPreferencesKey("app_lock_enabled")
        val biometricUnlock = booleanPreferencesKey("biometric_unlock")
        val introCompleted = booleanPreferencesKey("intro_completed")
    }

    private fun Preferences.toSettings(): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            theme = this[Keys.theme]?.let { name ->
                ThemePreference.entries.firstOrNull { it.name == name }
            } ?: defaults.theme,
            autoCapture = this[Keys.autoCapture] ?: defaults.autoCapture,
            defaultFilter = this[Keys.defaultFilter]?.let { name ->
                FilterPreset.entries.firstOrNull { it.name == name }
            } ?: defaults.defaultFilter,
            jpegQuality = (this[Keys.jpegQuality] ?: defaults.jpegQuality).coerceIn(60, 100),
            keepOriginals = this[Keys.keepOriginals] ?: defaults.keepOriginals,
            gridLayout = this[Keys.gridLayout] ?: defaults.gridLayout,
            sort = this[Keys.sort]?.let { name ->
                DocumentSort.entries.firstOrNull { it.name == name }
            } ?: defaults.sort,
            pdfPageSize = this[Keys.pdfPageSize]?.let { name ->
                PdfPageSize.entries.firstOrNull { it.name == name }
            } ?: defaults.pdfPageSize,
            pdfQuality = this[Keys.pdfQuality]?.let { name ->
                PdfQuality.entries.firstOrNull { it.name == name }
            } ?: defaults.pdfQuality,
            ocrAutoIndex = this[Keys.ocrAutoIndex] ?: defaults.ocrAutoIndex,
            ocrLatin = this[Keys.ocrLatin] ?: defaults.ocrLatin,
            ocrDevanagari = this[Keys.ocrDevanagari] ?: defaults.ocrDevanagari,
            ocrChinese = this[Keys.ocrChinese] ?: defaults.ocrChinese,
            ocrJapanese = this[Keys.ocrJapanese] ?: defaults.ocrJapanese,
            ocrArabic = this[Keys.ocrArabic] ?: defaults.ocrArabic,
            ocrUrdu = this[Keys.ocrUrdu] ?: defaults.ocrUrdu,
            aiEnabled = this[Keys.aiEnabled] ?: defaults.aiEnabled,
            aiProviderId = this[Keys.aiProviderId] ?: defaults.aiProviderId,
            aiBaseUrl = this[Keys.aiBaseUrl] ?: defaults.aiBaseUrl,
            aiModel = this[Keys.aiModel] ?: defaults.aiModel,
            aiConsentGiven = this[Keys.aiConsent] ?: defaults.aiConsentGiven,
            appLockEnabled = this[Keys.appLockEnabled] ?: defaults.appLockEnabled,
            biometricUnlock = this[Keys.biometricUnlock] ?: defaults.biometricUnlock,
            introCompleted = this[Keys.introCompleted] ?: defaults.introCompleted,
        )
    }
}
