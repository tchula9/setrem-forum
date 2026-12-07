package br.com.setrem.forum.data.demo

import br.com.setrem.forum.model.AppNotification
import br.com.setrem.forum.model.Post
import br.com.setrem.forum.model.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.atomic.AtomicLong

/** "Banco" em memória do modo demonstração, compartilhado pelos repositórios demo. */
internal class DemoDatabase {
    /** [seed] = pessoa fictícia dos dados de exemplo (não dá para entrar com ela). */
    data class Account(
        val uid: String,
        val email: String,
        val password: String,
        val verified: Boolean,
        val seed: Boolean = false,
    )

    /** Contas criadas nesta execução, por e-mail normalizado. */
    val accounts = MutableStateFlow<Map<String, Account>>(emptyMap())
    val users = MutableStateFlow<Map<String, UserProfile>>(emptyMap())
    val posts = MutableStateFlow<Map<String, Post>>(emptyMap())

    /** Pares (postId, uid) de quem marcou o post como útil. */
    val likes = MutableStateFlow<Set<Pair<String, String>>>(emptySet())

    /** Notificações por uid do destinatário, mais recentes primeiro. */
    val notifications = MutableStateFlow<Map<String, List<AppNotification>>>(emptyMap())

    private val counter = AtomicLong()

    fun newId(prefix: String): String = "$prefix-${System.currentTimeMillis().toString(36)}-${counter.incrementAndGet()}"
}
