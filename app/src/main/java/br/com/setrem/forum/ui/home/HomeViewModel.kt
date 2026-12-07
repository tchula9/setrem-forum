package br.com.setrem.forum.ui.home

import androidx.lifecycle.viewModelScope
import br.com.setrem.forum.model.FeedTab
import br.com.setrem.forum.model.Post
import br.com.setrem.forum.ui.common.PostActionsViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val tab: FeedTab = FeedTab.RECENT,
    val category: String? = null,
    val posts: List<Post> = emptyList(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
)

private data class FeedKey(val tab: FeedTab, val category: String?)
private data class FeedResult(val key: FeedKey, val posts: List<Post>)

class HomeViewModel : PostActionsViewModel() {
    private val tab = MutableStateFlow(FeedTab.RECENT)
    private val category = MutableStateFlow<String?>(null)
    private val refreshTick = MutableStateFlow(0)
    private val refreshing = MutableStateFlow(false)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val feed = combine(tab, category, refreshTick) { t, c, _ -> FeedKey(t, c) }
        .flatMapLatest { key ->
            forum.feed(key.tab, key.category)
                .map { FeedResult(key, it) }
        }

    val uiState: StateFlow<HomeUiState> = combine(tab, category, feed, refreshing) { t, c, result, r ->
        // Sem onStart: ao voltar para a tela, a lista anterior continua visível até o fluxo emitir.
        val current = result.key == FeedKey(t, c)
        HomeUiState(
            tab = t,
            category = c,
            posts = if (current) result.posts else emptyList(),
            loading = !current,
            refreshing = r,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun selectTab(value: FeedTab) {
        tab.value = value
    }

    fun selectCategory(id: String?) {
        category.value = id
    }

    /** Os dados já chegam em tempo real: o "puxar" re-assina o feed e dá retorno visual. */
    fun refresh() {
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            refreshTick.value++
            delay(700)
            refreshing.value = false
        }
    }
}
