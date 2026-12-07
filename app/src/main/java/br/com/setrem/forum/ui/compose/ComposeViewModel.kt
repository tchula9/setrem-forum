package br.com.setrem.forum.ui.compose

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.setrem.forum.data.AuthState
import br.com.setrem.forum.data.ServiceLocator
import br.com.setrem.forum.model.MAX_POST_LENGTH
import br.com.setrem.forum.model.Post
import br.com.setrem.forum.model.UserProfile
import androidx.lifecycle.SavedStateHandle
import br.com.setrem.forum.ui.common.userMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ComposeUiState(
    val me: UserProfile? = null,
    val isReply: Boolean = false,
    val parent: Post? = null,
    val sending: Boolean = false,
    val error: String? = null,
    /** Id do post publicado; a tela fecha ao receber. */
    val publishedId: String? = null,
)

private data class SendState(val sending: Boolean = false, val error: String? = null, val publishedId: String? = null)

class ComposeViewModel(
    private val parentId: String?,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val forum = ServiceLocator.forum
    private val auth = ServiceLocator.auth

    /**
     * Rascunho em estado do Compose (edição síncrona, sem saltos do cursor), espelhado no
     * SavedStateHandle para sobreviver à morte do processo.
     */
    var text by mutableStateOf(savedState.get<String>(KEY_TEXT).orEmpty())
        private set
    var category by mutableStateOf(savedState.get<String>(KEY_CATEGORY))
        private set

    private val send = MutableStateFlow(SendState())

    private val parentFlow = if (parentId == null) {
        flowOf(null)
    } else {
        forum.post(parentId)
    }

    val uiState: StateFlow<ComposeUiState> = combine(
        auth.state.map { (it as? AuthState.SignedIn)?.user },
        parentFlow,
        send,
    ) { me, parent, s ->
        ComposeUiState(
            me = me,
            isReply = parentId != null,
            parent = parent,
            sending = s.sending,
            error = s.error,
            publishedId = s.publishedId,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        ComposeUiState(isReply = parentId != null, me = (auth.state.value as? AuthState.SignedIn)?.user),
    )

    fun onTextChange(value: String) {
        text = value
        savedState[KEY_TEXT] = value
        if (send.value.error != null) send.update { it.copy(error = null) }
    }

    fun onCategoryChange(id: String) {
        category = id
        savedState[KEY_CATEGORY] = id
    }

    fun canSubmit(): Boolean {
        val len = text.trim().length
        return len > 0 && text.length <= MAX_POST_LENGTH && !send.value.sending &&
            (parentId != null || category != null)
    }

    fun submit() {
        if (!canSubmit()) return
        val cat = category ?: uiState.value.parent?.category ?: "geral"
        send.value = SendState(sending = true)
        viewModelScope.launch {
            forum.createPost(text.trim(), cat, parentId)
                .onSuccess { id -> send.value = SendState(publishedId = id) }
                .onFailure { e -> send.value = SendState(error = e.userMessage()) }
        }
    }

    private companion object {
        const val KEY_TEXT = "compose_text"
        const val KEY_CATEGORY = "compose_category"
    }
}
