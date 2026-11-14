package com.cyberav3s.feature.search.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyberav3s.core.data.repository.MediaRepository
import com.cyberav3s.core.data.repository.RecentSearchRepository
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.model.FileKind
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SearchFilter(val kind: FileKind, val extensions: Set<String>? = null) {
    Image(FileKind.Image), Video(FileKind.Video), Music(FileKind.Audio), Documents(FileKind.Document),
    Code(FileKind.Code), Svg(FileKind.Image, setOf("svg")), Contacts(FileKind.Contact),
}

sealed interface SearchResults {
    data object Idle : SearchResults
    data object Loading : SearchResults
    data object Empty : SearchResults
    data class Found(val items: List<FileItem>) : SearchResults
}

data class SearchUiState(
    val query: String = "",
    val filters: Set<SearchFilter> = emptySet(),
    val recents: List<String> = emptyList(),
    val results: SearchResults = SearchResults.Idle,
)

sealed interface SearchAction {
    data class QueryChanged(val query: String) : SearchAction
    data class FilterToggled(val filter: SearchFilter) : SearchAction
    data object Submit : SearchAction
    data class RecentClicked(val query: String) : SearchAction
    data class RecentRemoved(val query: String) : SearchAction
    data object ClearHistory : SearchAction
    data object ResultOpened : SearchAction
}

@OptIn(FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val media: MediaRepository,
    private val history: RecentSearchRepository,
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val filters = MutableStateFlow<Set<SearchFilter>>(emptySet())

    private val results = combine(query, filters, ::Pair)
        .debounce(250)
        .transformLatest { (q, f) ->
            if (q.isBlank()) {
                emit(SearchResults.Idle)
            } else {
                emit(SearchResults.Loading)
                val wide = f.filter { it.extensions == null }.map { it.kind }.toSet()
                val found = media.search(q, f.map { it.kind }.toSet()).filter { item ->
                    f.isEmpty() || item.kind in wide ||
                        f.any { it.extensions?.contains(com.cyberav3s.core.model.FileTypes.extensionOf(item.name)) == true }
                }
                emit(if (found.isEmpty()) SearchResults.Empty else SearchResults.Found(found))
            }
        }

    val uiState: StateFlow<SearchUiState> = combine(query, filters, history.observe(), results) { q, f, recents, r ->
        SearchUiState(q, f, recents, r)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

    fun onAction(action: SearchAction) {
        when (action) {
            is SearchAction.QueryChanged -> query.value = action.query
            is SearchAction.FilterToggled -> filters.update { if (action.filter in it) it - action.filter else it + action.filter }
            SearchAction.Submit, SearchAction.ResultOpened -> remember(query.value)
            is SearchAction.RecentClicked -> { query.value = action.query; remember(action.query) }
            is SearchAction.RecentRemoved -> viewModelScope.launch { history.remove(action.query) }
            SearchAction.ClearHistory -> viewModelScope.launch { history.clear() }
        }
    }

    private fun remember(q: String) { viewModelScope.launch { history.add(q) } }
}
