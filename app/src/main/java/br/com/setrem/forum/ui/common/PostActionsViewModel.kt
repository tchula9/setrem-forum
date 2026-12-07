package br.com.setrem.forum.ui.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.setrem.forum.data.AuthRepository
import br.com.setrem.forum.data.AuthState
import br.com.setrem.forum.data.ForumErrors
import br.com.setrem.forum.data.ForumRepository
import br.com.setrem.forum.data.ServiceLocator
import br.com.setrem.forum.model.Post
import br.com.setrem.forum.model.UserProfile
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Estado das interações do usuário atual com os posts exibidos (já com o otimismo aplicado). */
data class Interactions(
    val myUid: String? = null,
    val liked: Set<String> = emptySet(),
    val saved: Set<String> = emptySet(),
)

/** Mensagem da falha, que o repositório já entrega pronta em português. */
fun Throwable.userMessage(): String = message ?: ForumErrors.GENERIC

/** Aplica as alterações pendentes (postId → estado desejado) sobre o conjunto confirmado. */
private fun Set<String>.withPending(pending: Map<String, Boolean>): Set<String> {
    if (pending.isEmpty()) return this
    val out = toMutableSet()
    pending.forEach { (id, on) -> if (on) out += id else out -= id }
    return out
}

/**
 * Base dos ViewModels que mostram posts: expõe o usuário atual, curtidas/salvos e as ações
 * comuns (útil, salvar, denunciar, excluir), com mensagens prontas para snackbar.
 *
 * Útil e Salvar são otimistas: o ícone muda na hora, e cada post fica travado até o
 * repositório confirmar (toques rápidos não disparam operações concorrentes).
 */
abstract class PostActionsViewModel : ViewModel() {
    protected val forum: ForumRepository = ServiceLocator.forum
    protected val auth: AuthRepository = ServiceLocator.auth

    val me: StateFlow<UserProfile?> = auth.state
        .map { (it as? AuthState.SignedIn)?.user }
        .stateIn(viewModelScope, SharingStarted.Eagerly, (auth.state.value as? AuthState.SignedIn)?.user)

    private val confirmedLiked = forum.likedPostIds()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())
    private val confirmedSaved = forum.savedPostIds()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())
    private val pendingLike = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val pendingSave = MutableStateFlow<Map<String, Boolean>>(emptyMap())

    val interactions: StateFlow<Interactions> = combine(
        me,
        combine(confirmedLiked, pendingLike) { set, pending -> set.withPending(pending) },
        combine(confirmedSaved, pendingSave) { set, pending -> set.withPending(pending) },
    ) { user, liked, saved -> Interactions(user?.uid, liked, saved) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Interactions(me.value?.uid))

    private val _messages = Channel<String>(Channel.BUFFERED)
    /** Mensagens curtas para exibir em snackbar. */
    val messages: Flow<String> = _messages.receiveAsFlow()

    protected fun say(message: String) {
        _messages.trySend(message)
    }

    protected fun <T> Result<T>.sayOnFailure(): Result<T> = onFailure { say(it.userMessage()) }

    fun toggleLike(post: Post) {
        if (post.id in pendingLike.value) return
        val target = post.id !in interactions.value.liked
        pendingLike.update { it + (post.id to target) }
        viewModelScope.launch {
            val ok = forum.toggleLike(post.id).sayOnFailure().isSuccess
            // Mantém o estado otimista até o fluxo confirmar, para o ícone não "piscar".
            if (ok) withTimeoutOrNull(3_000) { confirmedLiked.first { (post.id in it) == target } }
            pendingLike.update { it - post.id }
        }
    }

    fun toggleSaved(post: Post) {
        if (post.id in pendingSave.value) return
        val target = post.id !in interactions.value.saved
        pendingSave.update { it + (post.id to target) }
        viewModelScope.launch {
            forum.toggleSaved(post.id)
                .onSuccess {
                    withTimeoutOrNull(3_000) { confirmedSaved.first { (post.id in it) == target } }
                    say(if (target) "Salvo para ler depois" else "Removido dos salvos")
                }
                .sayOnFailure()
            pendingSave.update { it - post.id }
        }
    }

    fun report(post: Post, reason: String) {
        viewModelScope.launch {
            forum.report(post.id, reason)
                .onSuccess { say("Denúncia enviada. Obrigado por avisar.") }
                .sayOnFailure()
        }
    }

    fun delete(post: Post) {
        viewModelScope.launch {
            forum.deletePost(post.id)
                .onSuccess {
                    if (!onDeleted(post)) say(if (post.isQuestion) "Pergunta excluída" else "Resposta excluída")
                }
                .sayOnFailure()
        }
    }

    /**
     * Gancho para telas que reagem à exclusão (ex.: fechar o fio).
     * Retorne true quando a tela mesma avisar o usuário.
     */
    protected open fun onDeleted(post: Post): Boolean = false
}
