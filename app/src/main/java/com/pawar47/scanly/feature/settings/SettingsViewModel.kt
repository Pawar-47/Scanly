package com.pawar47.scanly.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pawar47.scanly.core.share.ShareManager
import com.pawar47.scanly.data.prefs.AppSettings
import com.pawar47.scanly.data.prefs.SettingsRepository
import com.pawar47.scanly.data.prefs.ThemePreference
import com.pawar47.scanly.data.repo.DocumentRepository
import com.pawar47.scanly.data.security.LockStore
import com.pawar47.scanly.di.AppContainer
import com.pawar47.scanly.domain.model.DocumentFilter
import com.pawar47.scanly.domain.model.FilterPreset
import com.pawar47.scanly.domain.model.LibraryQuery
import com.pawar47.scanly.domain.pdf.PdfPageSize
import com.pawar47.scanly.domain.pdf.PdfQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val documentCount: Int = 0,
    val totalBytes: Long = 0,
    val message: String? = null,
)

class SettingsViewModel(
    private val settings: SettingsRepository,
    documents: DocumentRepository,
    private val share: ShareManager,
    private val lock: LockStore,
) : ViewModel() {

    private val message = MutableStateFlow<String?>(null)

    val state: StateFlow<SettingsUiState> = combine(
        settings.settings,
        documents.observeDocuments(),
        message,
    ) { preferences, documentList, currentMessage ->
        val live = LibraryQuery.applyFilter(documentList, DocumentFilter.All)
        SettingsUiState(
            settings = preferences,
            documentCount = live.size,
            totalBytes = live.sumOf { it.sizeBytes },
            message = currentMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(),
    )

    fun setTheme(value: ThemePreference) = launch { settings.setTheme(value) }
    fun setAutoCapture(value: Boolean) = launch { settings.setAutoCapture(value) }
    fun setDefaultFilter(value: FilterPreset) = launch { settings.setDefaultFilter(value) }
    fun setJpegQuality(value: Int) = launch { settings.setJpegQuality(value) }
    fun setGridLayout(value: Boolean) = launch { settings.setGridLayout(value) }
    fun setPdfPageSize(value: PdfPageSize) = launch { settings.setPdfPageSize(value) }
    fun setPdfQuality(value: PdfQuality) = launch { settings.setPdfQuality(value) }
    fun setOcrLatin(value: Boolean) = launch { settings.setOcrLatin(value) }
    fun setOcrDevanagari(value: Boolean) = launch { settings.setOcrDevanagari(value) }
    fun setOcrChinese(value: Boolean) = launch { settings.setOcrChinese(value) }
    fun setOcrJapanese(value: Boolean) = launch { settings.setOcrJapanese(value) }
    fun setOcrArabic(value: Boolean) = launch { settings.setOcrArabic(value) }
    fun setOcrUrdu(value: Boolean) = launch { settings.setOcrUrdu(value) }

    fun clearExportCache() {
        viewModelScope.launch {
            val freed = withContext(Dispatchers.IO) { share.clearCache() }
            message.value = if (freed > 0) "Cleared ${com.pawar47.scanly.domain.model.Formatting.fileSize(freed)}" else "Nothing to clear"
        }
    }

    /** Stores a PIN and turns the lock on. The PIN policy decides whether it is acceptable. */
    fun enableLock(pin: String) {
        viewModelScope.launch {
            val stored = withContext(Dispatchers.IO) { lock.setPin(pin) }
            if (stored) {
                settings.setAppLockEnabled(true)
                message.value = "App lock enabled"
            } else {
                message.value = "That PIN is too easy to guess. Use 4–8 digits that are not a run."
            }
        }
    }

    /** Turns the lock off only with the current PIN. */
    fun disableLock(pin: String) {
        viewModelScope.launch {
            val cleared = withContext(Dispatchers.IO) { lock.clearWithPin(pin) }
            if (cleared) {
                settings.setAppLockEnabled(false)
                message.value = "App lock turned off"
            } else {
                message.value = "That PIN is not right"
            }
        }
    }

    fun clearMessage() {
        message.value = null
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                SettingsViewModel(
                    settings = container.settings,
                    documents = container.documents,
                    share = container.share,
                    lock = container.lockStore,
                )
            }
        }
    }
}
