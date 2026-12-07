package br.com.setrem.forum.ui.navigation

import android.net.Uri
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import br.com.setrem.forum.model.Post
import br.com.setrem.forum.ui.common.PostActionsViewModel
import br.com.setrem.forum.ui.components.PostCallbacks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** Rotas do app (strings, sem plugin de serialização). Todo argumento vai codificado. */
object Routes {
    const val HOME = "home"
    const val EXPLORE = "explore"
    const val NOTIFICATIONS = "notifications"
    /** Perfil próprio: destino separado do perfil de outras pessoas. */
    const val ME = "me"
    const val PROFILE = "profile/{uid}"
    const val THREAD = "thread/{postId}"
    const val COMPOSE = "compose?parentId={parentId}"
    const val CATEGORY = "category/{id}"

    fun profile(uid: String) = "profile/${Uri.encode(uid)}"
    fun thread(postId: String) = "thread/${Uri.encode(postId)}"
    fun compose(parentId: String?) =
        if (parentId.isNullOrBlank()) "compose" else "compose?parentId=${Uri.encode(parentId)}"
    fun category(id: String) = "category/${Uri.encode(id)}"
}

/** Host de snackbar único do app; as telas só publicam mensagens nele. */
val LocalSnackbarHostState = staticCompositionLocalOf<SnackbarHostState> {
    error("LocalSnackbarHostState não fornecido")
}

/**
 * Navegação e mensagens globais, entregues às telas no lugar do NavController.
 * Ids em branco são ignorados, e cliques durante uma transição (destino atual ainda não
 * RESUMED) são descartados para evitar telas duplicadas por toque duplo.
 */
@Stable
class AppActions(
    private val nav: NavHostController,
    private val myUid: String,
    private val scope: CoroutineScope,
    private val snackbar: SnackbarHostState,
) {
    private fun isResumed(): Boolean =
        nav.currentBackStackEntry?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true

    private fun push(route: String) {
        if (!isResumed()) return
        nav.navigate(route) { launchSingleTop = true }
    }

    fun openThread(post: Post) = openThread(post.rootId.ifBlank { post.id })

    fun openThread(rootId: String) {
        if (rootId.isBlank()) return
        push(Routes.thread(rootId))
    }

    fun openProfile(uid: String) {
        if (uid.isBlank()) return
        if (uid == myUid) openTab(Routes.ME) else push(Routes.profile(uid))
    }

    fun compose(parentId: String? = null) = push(Routes.compose(parentId))

    fun openCategory(id: String) {
        if (id.isBlank()) return
        push(Routes.category(id))
    }

    /** Volta uma tela, sem nunca esvaziar a pilha. */
    fun back() {
        if (nav.previousBackStackEntry != null) nav.popBackStack()
    }

    /**
     * Toque na barra inferior. Se a aba já é a atual, volta à raiz dela; senão troca de aba
     * preservando o estado de cada uma.
     */
    fun openTab(route: String) {
        if (currentTab() == route) {
            nav.popBackStack(route, inclusive = false)
            return
        }
        nav.navigate(route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    /**
     * Aba dona da tela atual. Como trocar de aba sempre volta até Início antes de navegar,
     * a pilha tem no máximo uma raiz de aba além de Início: se houver, é ela; senão, Início.
     */
    fun currentTab(): String? {
        if (nav.currentBackStackEntry == null) return null
        return listOf(Routes.EXPLORE, Routes.NOTIFICATIONS, Routes.ME)
            .firstOrNull { route -> runCatching { nav.getBackStackEntry(route) }.isSuccess }
            ?: Routes.HOME
    }

    /**
     * Pedido para o feed voltar ao topo (ex.: depois de publicar uma pergunta). O Início
     * compara o número com o último que já atendeu.
     */
    var feedTopRequest by mutableIntStateOf(0)
        private set

    fun requestFeedTop() {
        feedTopRequest++
    }

    /** Mensagem que sobrevive à troca de tela (ex.: após publicar e voltar). */
    fun showMessage(message: String) {
        scope.launch { snackbar.showSnackbar(message) }
    }
}

/** Liga a fileira de ações dos posts ao ViewModel e à navegação. */
@Composable
fun rememberPostCallbacks(
    vm: PostActionsViewModel,
    actions: AppActions,
    openable: Boolean = true,
    onReply: ((Post) -> Unit)? = null,
): PostCallbacks = remember(vm, actions, openable, onReply) {
    PostCallbacks(
        onOpen = if (openable) { post -> actions.openThread(post) } else null,
        onAuthor = actions::openProfile,
        onReply = onReply ?: { post -> actions.compose(post.rootId.ifBlank { post.id }) },
        onLike = vm::toggleLike,
        onSave = vm::toggleSaved,
        onReport = vm::report,
        onDelete = vm::delete,
    )
}

/** Exibe no snackbar global as mensagens emitidas pelo ViewModel. */
@Composable
fun CollectMessages(messages: Flow<String>) {
    val host = LocalSnackbarHostState.current
    LaunchedEffect(messages) {
        messages.collect { host.showSnackbar(it) }
    }
}
