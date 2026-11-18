package com.pawar47.scanly.feature.home

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pawar47.scanly.data.prefs.SettingsRepository
import com.pawar47.scanly.data.repo.DocumentRepository
import com.pawar47.scanly.data.repo.ImportManager
import com.pawar47.scanly.di.AppContainer
import com.pawar47.scanly.domain.model.Document
import com.pawar47.scanly.domain.model.DocumentFilter
import com.pawar47.scanly.domain.model.LibraryQuery
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val recent: List<Document> = emptyList(),
    val totalDocuments: Int = 0,
    val totalPages: Int = 0,
    val totalBytes: Long = 0,
    val loading: Boolean = true,
    val importing: Boolean = false,
    val message: String? = null,
)

class HomeViewModel(
    documents: DocumentRepository,
    settings: SettingsRepository,
    private val imports: ImportManager,
) : ViewModel() {

    private val importing = MutableStateFlow(false)
    private val message = MutableStateFlow<String?>(null)

    val state: StateFlow<HomeUiState> = combine(
        documents.observeDocuments(),
        settings.settings,
        importing,
        message,
    ) { documentsList, preferences, isImporting, currentMessage ->
        val live = LibraryQuery.applyFilter(documentsList, DocumentFilter.All)
        val sorted = LibraryQuery.applySort(live, preferences.sort)
        HomeUiState(
            recent = sorted.take(5),
            totalDocuments = live.size,
            totalPages = live.sumOf { it.pageCount },
            totalBytes = live.sumOf { it.sizeBytes },
            loading = false,
            importing = isImporting,
            message = currentMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(),
    )

    fun import(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            importing.value = true
            message.value = null
            when (val outcome = imports.importSelection(uris)) {
                is ImportManager.Outcome.Imported -> Unit
                is ImportManager.Outcome.Failed -> message.value = outcome.reason
            }
            importing.value = false
        }
    }

    fun clearMessage() {
        message.value = null
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                HomeViewModel(
                    documents = container.documents,
                    settings = container.settings,
                    imports = container.imports,
                )
            }
        }
    }
}
