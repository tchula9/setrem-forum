package br.com.setrem.forum.ui.profile

import androidx.lifecycle.viewModelScope
import br.com.setrem.forum.data.Validation
import br.com.setrem.forum.model.Post
import br.com.setrem.forum.model.UserProfile
import br.com.setrem.forum.ui.common.PostActionsViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class ProfileTab(val label: String) {
    QUESTIONS("Perguntas"),
    REPLIES("Respostas"),
    SAVED("Salvos"),
}

data class ProfileUiState(
    val loading: Boolean = true,
    val user: UserProfile? = null,
    val isMe: Boolean = false,
    val tab: ProfileTab = ProfileTab.QUESTIONS,
    val posts: List<Post> = emptyList(),
    val postsLoading: Boolean = true,
    val saving: Boolean = false,
    /** Folha "Editar perfil" aberta; fecha sozinha quando o salvamento dá certo. */
    val editing: Boolean = false,
)

private sealed interface UserLoad {
    data object Pending : UserLoad
    data class Ready(val user: UserProfile?) : UserLoad
}

private data class TabPosts(val tab: ProfileTab, val posts: List<Post>?)

class ProfileViewModel(private val uid: String) : PostActionsViewModel() {
    private val tab = MutableStateFlow(ProfileTab.QUESTIONS)
    private val saving = MutableStateFlow(false)
    private val editing = MutableStateFlow(false)

    private val user: Flow<UserLoad> = forum.user(uid)
        .map<UserProfile?, UserLoad> { UserLoad.Ready(it) }
        .onStart { emit(UserLoad.Pending) }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val posts: Flow<TabPosts> = tab.flatMapLatest { t ->
        val source = when (t) {
            ProfileTab.QUESTIONS -> forum.postsByUser(uid, questions = true)
            ProfileTab.REPLIES -> forum.postsByUser(uid, questions = false)
            ProfileTab.SAVED -> forum.savedPosts()
        }
        source
            .map { TabPosts(t, it) }
            .onStart { emit(TabPosts(t, null)) }
    }

    val uiState: StateFlow<ProfileUiState> = combine(user, me, tab, posts, combine(saving, editing, ::Pair)) { u, myself, t, p, (s, e) ->
        val isMe = myself?.uid == uid
        // No meu perfil, o perfil da sessão serve de reserva enquanto o documento carrega.
        val resolved = when (u) {
            UserLoad.Pending -> if (isMe) myself else null
            is UserLoad.Ready -> u.user ?: if (isMe) myself else null
        }
        ProfileUiState(
            loading = u == UserLoad.Pending && resolved == null,
            user = resolved,
            isMe = isMe,
            tab = t,
            posts = if (p.tab == t) p.posts.orEmpty() else emptyList(),
            postsLoading = p.tab != t || p.posts == null,
            saving = s,
            editing = e && isMe,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileUiState())

    fun selectTab(value: ProfileTab) {
        tab.value = value
    }

    fun openEditor() {
        editing.value = true
    }

    fun closeEditor() {
        if (!saving.value) editing.value = false
    }

    /** O resultado volta pelo estado: em caso de sucesso [ProfileUiState.editing] vira false. */
    fun saveProfile(name: String, course: String, bio: String) {
        if (saving.value) return
        Validation.profileError(name, course, bio)?.let {
            say(it)
            return
        }
        saving.value = true
        viewModelScope.launch {
            auth.updateProfile(name.trim(), course, bio.trim())
                .onSuccess {
                    say("Perfil atualizado")
                    editing.value = false
                }
                .sayOnFailure()
            saving.value = false
        }
    }

    fun signOut() = auth.signOut()
}
