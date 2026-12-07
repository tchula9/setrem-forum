package br.com.setrem.forum.ui.thread

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import br.com.setrem.forum.model.MAX_POST_LENGTH
import br.com.setrem.forum.model.Post
import br.com.setrem.forum.ui.common.userMessage
import androidx.lifecycle.SavedStateHandle
import br.com.setrem.forum.ui.common.PostActionsViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ThreadContent {
    data object Loading : ThreadContent
    data object Missing : ThreadContent
    data class Loaded(
        val question: Post,
        /** Resposta marcada como solução (fixada logo abaixo da pergunta). */
        val solution: Post?,
        /** Demais respostas, em ordem cronológica. */
        val replies: List<Post>,
    ) : ThreadContent
}

data class ThreadUiState(
    val content: ThreadContent = ThreadContent.Loading,
    val sending: Boolean = false,
    /** true depois que o autor exclui a pergunta: a tela volta. */
    val closed: Boolean = false,
)

private sealed interface Loadable<out T> {
    data object Pending : Loadable<Nothing>
    data class Ready<T>(val value: T) : Loadable<T>
}

class ThreadViewModel(
    private val postId: String,
    private val savedState: SavedStateHandle,
) : PostActionsViewModel() {
    /** Rascunho da resposta: estado do Compose (edição síncrona) espelhado no SavedStateHandle. */
    var draft by mutableStateOf(savedState.get<String>(KEY_DRAFT).orEmpty())
        private set

    private val sending = MutableStateFlow(false)
    private val closed = MutableStateFlow(false)

    private val question = forum.post(postId)
        .map<Post?, Loadable<Post?>> { Loadable.Ready(it) }
        .onStart { emit(Loadable.Pending) }

    private val replies = forum.replies(postId)
        .onStart { emit(emptyList()) }

    val uiState: StateFlow<ThreadUiState> = combine(question, replies, sending, closed) { q, r, s, c ->
        val content = when (q) {
            Loadable.Pending -> ThreadContent.Loading
            is Loadable.Ready -> {
                val post = q.value
                if (post == null) {
                    ThreadContent.Missing
                } else {
                    val solution = post.solutionId?.let { id -> r.firstOrNull { it.id == id } }
                    ThreadContent.Loaded(
                        question = post,
                        solution = solution,
                        replies = if (solution == null) r else r.filter { it.id != solution.id },
                    )
                }
            }
        }
        ThreadUiState(content = content, sending = s, closed = c)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThreadUiState())

    fun onDraftChange(value: String) {
        draft = value
        savedState[KEY_DRAFT] = value
    }

    fun canSend(): Boolean = draft.isNotBlank() && draft.length <= MAX_POST_LENGTH && !sending.value

    fun sendReply() {
        val loaded = uiState.value.content as? ThreadContent.Loaded ?: return
        if (!canSend()) return
        val text = draft.trim()
        sending.value = true
        viewModelScope.launch {
            forum.createPost(text, loaded.question.category, loaded.question.id)
                .onSuccess {
                    onDraftChange("")
                    say("Resposta publicada")
                }
                .onFailure { say(it.userMessage()) }
            sending.value = false
        }
    }

    /** [replyId] nulo desmarca a solução. */
    fun setSolution(replyId: String?) {
        viewModelScope.launch {
            forum.setSolution(postId, replyId)
                .onSuccess { say(if (replyId == null) "Solução desmarcada" else "Resposta marcada como solução") }
                .sayOnFailure()
        }
    }

    /** Excluir a própria pergunta fecha o fio; a tela avisa via snackbar global. */
    override fun onDeleted(post: Post): Boolean {
        if (post.id != postId) return false
        closed.value = true
        return true
    }

    private companion object {
        const val KEY_DRAFT = "thread_draft"
    }
}
