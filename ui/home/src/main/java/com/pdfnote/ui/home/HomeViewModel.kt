package com.pdfnote.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pdfnote.storage.entity.NotebookEntity
import com.pdfnote.storage.repository.NotebookRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val notebooks: List<NotebookEntity> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val searchQuery: String = ""
)

class HomeViewModel(
    private val repository: NotebookRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        loadNotebooks()
    }

    fun loadNotebooks() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            repository.getAllNotebooks()
                .catch { e ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = e.message
                        )
                    }
                }
                .collect { notebooks ->
                    _uiState.update {
                        it.copy(
                            notebooks = notebooks,
                            isLoading = false
                        )
                    }
                }
        }
    }

    fun searchNotebooks(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        viewModelScope.launch {
            if (query.isEmpty()) {
                loadNotebooks()
                return@launch
            }
            repository.searchNotebooks(query)
                .catch { e ->
                    _uiState.update {
                        it.copy(error = e.message)
                    }
                }
                .collect { notebooks ->
                    _uiState.update {
                        it.copy(notebooks = notebooks)
                    }
                }
        }
    }

    fun toggleFavorite(id: String) {
        viewModelScope.launch {
            repository.toggleFavorite(id)
        }
    }

    fun deleteNotebook(notebook: NotebookEntity) {
        viewModelScope.launch {
            repository.deleteNotebook(notebook)
        }
    }
}
