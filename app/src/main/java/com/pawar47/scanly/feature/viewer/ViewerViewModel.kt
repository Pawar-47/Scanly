package com.pawar47.scanly.feature.viewer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pawar47.scanly.data.repo.DocumentRepository
import com.pawar47.scanly.di.AppContainer
import com.pawar47.scanly.domain.model.Document
import com.pawar47.scanly.domain.model.DocumentPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ViewerUiState(
    val document: Document? = null,
    val pages: List<DocumentPage> = emptyList(),
    val loading: Boolean = true,
)

class ViewerViewModel(
    private val documents: DocumentRepository,
    private val documentId: Long,
) : ViewModel() {

    val state: StateFlow<ViewerUiState> = combine(
        documents.observeDocument(documentId),
        documents.observePages(documentId),
    ) { document, pages ->
        ViewerUiState(document = document, pages = pages, loading = false)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ViewerUiState(),
    )

    fun rename(title: String) {
        viewModelScope.launch(Dispatchers.IO) { documents.rename(documentId, title) }
    }

    fun setFavourite(favourite: Boolean) {
        viewModelScope.launch(Dispatchers.IO) { documents.setFavourite(documentId, favourite) }
    }

    fun moveToTrash(onDone: () -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { documents.setTrashed(documentId, true) }
            onDone()
        }
    }

    fun deleteForever(onDone: () -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { documents.deleteForever(documentId) }
            onDone()
        }
    }

    fun deletePage(pageId: Long) {
        viewModelScope.launch(Dispatchers.IO) { documents.deletePage(pageId) }
    }

    companion object {
        fun factory(container: AppContainer, documentId: Long): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { ViewerViewModel(container.documents, documentId) }
            }
    }
}
