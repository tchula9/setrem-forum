package br.com.setrem.forum.ui.explore

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.viewModelScope
import br.com.setrem.forum.model.FeedTab
import br.com.setrem.forum.model.Post
import br.com.setrem.forum.ui.common.PostActionsViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn

data class ExploreUiState(
    /** Termo efetivamente buscado (após o debounce). Vazio = mostrar categorias. */
    val activeQuery: String = "",
    val results: List<Post> = emptyList(),
    val searching: Boolean = false,
)

class ExploreViewModel : PostActionsViewModel() {
    /** Texto digitado, em estado do Compose para edição síncrona. */
    var query by mutableStateOf("")
        private set

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<ExploreUiState> = snapshotFlow { query.trim() }
        .debounce { if (it.isEmpty()) 0L else 300L }
        .distinctUntilChanged()
        .flatMapLatest { q ->
            if (q.isEmpty()) {
                flowOf(ExploreUiState())
            } else {
                forum.search(q)
                    .map { ExploreUiState(activeQuery = q, results = it) }
                    .onStart { emit(ExploreUiState(activeQuery = q, searching = true)) }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExploreUiState())

    fun onQueryChange(value: String) {
        query = value.take(80)
    }
}

data class CategoryUiState(
    val posts: List<Post> = emptyList(),
    val loading: Boolean = true,
)

class CategoryViewModel(categoryId: String) : PostActionsViewModel() {
    val uiState: StateFlow<CategoryUiState> = forum.feed(FeedTab.RECENT, categoryId)
        .map { CategoryUiState(posts = it, loading = false) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CategoryUiState())
}
