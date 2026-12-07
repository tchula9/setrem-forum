package br.com.setrem.forum.data.demo

import br.com.setrem.forum.data.AuthRepository
import br.com.setrem.forum.data.AuthState
import br.com.setrem.forum.data.ForumErrors
import br.com.setrem.forum.data.ForumException
import br.com.setrem.forum.data.ForumRepository
import br.com.setrem.forum.data.NotificationIds
import br.com.setrem.forum.data.SavedPostsStore
import br.com.setrem.forum.data.TextSearch
import br.com.setrem.forum.data.Validation
import br.com.setrem.forum.data.forumResult
import br.com.setrem.forum.model.AppNotification
import br.com.setrem.forum.model.FeedTab
import br.com.setrem.forum.model.NotificationType
import br.com.setrem.forum.model.Post
import br.com.setrem.forum.model.UserProfile
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Fórum em memória (modo demonstração), com o mesmo comportamento do Firestore. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class DemoForumRepository(
    private val db: DemoDatabase,
    private val auth: AuthRepository,
    private val saved: SavedPostsStore?,
    private val scope: CoroutineScope,
) : ForumRepository {

    private val uidFlow: Flow<String?> =
        auth.state.map { (it as? AuthState.SignedIn)?.user?.uid }.distinctUntilChanged()

    /** Se não houver [SavedPostsStore] (ex.: testes), os salvos ficam só em memória. */
    private val memorySaved = MutableStateFlow<Map<String, Set<String>>>(emptyMap())

    /** Respostas automáticas pendentes, por id da pergunta. */
    private val autoReplies = ConcurrentHashMap<String, Job>()

    init {
        // Saiu da conta: nenhuma resposta automática chega depois.
        scope.launch {
            auth.state.collect { state ->
                if (state !is AuthState.SignedIn) {
                    autoReplies.values.toList().forEach { it.cancel() }
                    autoReplies.clear()
                }
            }
        }
    }

    private fun me(): UserProfile =
        (auth.state.value as? AuthState.SignedIn)?.user ?: throw ForumException(ForumErrors.NOT_SIGNED_IN)

    private inline fun <T> demoResult(block: () -> T): Result<T> = forumResult(
        mapError = { it as? ForumException ?: ForumException(ForumErrors.GENERIC, it) },
        block = block,
    )

    private val questions: Flow<List<Post>> = db.posts.map { all ->
        all.values.filter { it.isQuestion }.sortedByDescending { it.createdAt }.take(FEED_LIMIT)
    }

    override fun feed(tab: FeedTab, category: String?): Flow<List<Post>> = questions.map { list ->
        list.filter { p ->
            (category == null || p.category == category) &&
                (tab != FeedTab.UNANSWERED || p.replyCount == 0)
        }
    }

    override fun post(postId: String): Flow<Post?> = db.posts.map { it[postId] }.distinctUntilChanged()

    override fun replies(rootId: String): Flow<List<Post>> = db.posts.map { all ->
        all.values.filter { it.parentId == rootId }.sortedBy { it.createdAt }
    }.distinctUntilChanged()

    override fun postsByUser(uid: String, questions: Boolean): Flow<List<Post>> = db.posts.map { all ->
        all.values.filter { it.authorId == uid && it.isQuestion == questions }.sortedByDescending { it.createdAt }
    }.distinctUntilChanged()

    /** E-mail só no perfil do próprio usuário (os perfis guardados não têm e-mail, como no Firestore). */
    override fun user(uid: String): Flow<UserProfile?> = combine(db.users, auth.state) { users, state ->
        val profile = users[uid] ?: return@combine null
        val mine = (state as? AuthState.SignedIn)?.user
        if (mine != null && mine.uid == uid) profile.copy(email = mine.email) else profile.copy(email = "")
    }.distinctUntilChanged()

    override fun search(query: String): Flow<List<Post>> = questions.map { TextSearch.filter(it, query) }

    override fun likedPostIds(): Flow<Set<String>> = combine(uidFlow, db.likes) { uid, likes ->
        if (uid == null) emptySet() else likes.filter { it.second == uid }.map { it.first }.toSet()
    }.distinctUntilChanged()

    override fun savedPostIds(): Flow<Set<String>> = uidFlow.flatMapLatest { uid ->
        when {
            uid == null -> flowOf(emptySet())
            saved != null -> saved.savedIds(uid)
            else -> memorySaved.map { it[uid].orEmpty() }
        }
    }

    override fun savedPosts(): Flow<List<Post>> = combine(savedPostIds(), db.posts) { ids, all ->
        ids.mapNotNull { all[it] }.sortedByDescending { it.createdAt }
    }

    override fun notifications(): Flow<List<AppNotification>> = combine(uidFlow, db.notifications) { uid, map ->
        if (uid == null) emptyList() else map[uid].orEmpty()
    }.distinctUntilChanged()

    override fun unreadNotificationCount(): Flow<Int> =
        notifications().map { list -> list.count { !it.read } }.distinctUntilChanged()

    override suspend fun createPost(text: String, category: String, parentId: String?): Result<String> = demoResult {
        val me = me()
        val clean = text.trim()
        Validation.postError(clean, category, isReply = parentId != null)?.let { throw ForumException(it) }
        val id = if (parentId == null) {
            val q = newPost(me, clean, category, parentId = null, rootId = null)
            db.posts.update { it + (q.id to q) }
            scheduleAutoReply(q)
            q.id
        } else {
            addReply(me, parentId, clean)
        }
        id
    }

    private fun newPost(author: UserProfile, text: String, category: String, parentId: String?, rootId: String?): Post {
        val id = db.newId(if (parentId == null) "q" else "r")
        return Post(
            id = id, authorId = author.uid, authorName = author.name, authorHandle = author.handle,
            authorCourse = author.course, text = text, category = category,
            parentId = parentId, rootId = rootId ?: id, createdAt = System.currentTimeMillis(),
        )
    }

    /** Cria a resposta, incrementa replyCount e avisa o autor da pergunta. */
    private fun addReply(author: UserProfile, parentId: String, text: String): String {
        val parent = db.posts.value[parentId] ?: throw ForumException(ForumErrors.POST_NOT_FOUND)
        val root = if (parent.isQuestion) parent else {
            db.posts.value[parent.rootId] ?: throw ForumException(ForumErrors.POST_NOT_FOUND)
        }
        val reply = newPost(author, text, root.category, parentId = root.id, rootId = root.id)
        db.posts.update { all ->
            val r = all[root.id] ?: return@update all
            all + (reply.id to reply) + (r.id to r.copy(replyCount = r.replyCount + 1))
        }
        if (root.authorId != author.uid) {
            notify(root.authorId, NotificationType.REPLY, author, postId = reply.id, rootId = root.id, snippet = text)
        }
        return reply.id
    }

    /** Toque da demonstração: alguém do seed responde ~5 s depois de uma pergunta nova. */
    private fun scheduleAutoReply(question: Post) {
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                delay(AUTO_REPLY_DELAY_MS)
                if (db.posts.value[question.id] == null) return@launch
                runCatching {
                    val responder = DemoSeed.users.filter { it.uid != question.authorId }.random()
                    addReply(responder, question.id, AUTO_REPLIES.random())
                }
            } finally {
                autoReplies.remove(question.id)
            }
        }
        autoReplies[question.id] = job
        job.start()
    }

    /** Mesmo id determinístico do Firebase (NotificationIds): no máximo uma notificação por evento. */
    private fun notify(
        toUid: String,
        type: NotificationType,
        from: UserProfile,
        postId: String,
        rootId: String,
        snippet: String,
    ) {
        val id = when (type) {
            NotificationType.REPLY -> NotificationIds.reply(postId)
            NotificationType.LIKE -> NotificationIds.like(postId, from.uid)
            NotificationType.SOLUTION -> NotificationIds.solution(postId)
        }
        val n = AppNotification(
            id = id, type = type, fromUid = from.uid, fromName = from.name,
            postId = postId, rootId = rootId, snippet = snippet,
            createdAt = System.currentTimeMillis(),
        )
        db.notifications.update { map ->
            val others = map[toUid].orEmpty().filterNot { it.id == id }
            map + (toUid to (listOf(n) + others).take(NOTIFICATION_LIMIT))
        }
    }

    /** Desfaz o evento: apaga a notificação dele (se o destinatário ainda não apagou). */
    private fun unnotify(toUid: String, id: String) {
        db.notifications.update { map ->
            val list = map[toUid] ?: return@update map
            map + (toUid to list.filterNot { it.id == id })
        }
    }

    override suspend fun toggleLike(postId: String): Result<Unit> = demoResult {
        val me = me()
        val post = db.posts.value[postId] ?: throw ForumException(ForumErrors.POST_NOT_FOUND)
        val key = postId to me.uid
        val liked = key in db.likes.value
        db.likes.update { if (liked) it - key else it + key }
        db.posts.update { all ->
            val p = all[postId] ?: return@update all
            val count = (p.likeCount + if (liked) -1 else 1).coerceAtLeast(0)
            all + (postId to p.copy(likeCount = count))
        }
        if (post.authorId != me.uid) {
            if (liked) {
                unnotify(post.authorId, NotificationIds.like(post.id, me.uid))
            } else {
                notify(post.authorId, NotificationType.LIKE, me, postId = post.id, rootId = post.rootId, snippet = post.text)
            }
        }
    }

    override suspend fun toggleSaved(postId: String): Result<Unit> = demoResult {
        val uid = me().uid
        if (saved != null) {
            saved.toggle(uid, postId)
        } else {
            memorySaved.update { m ->
                val cur = m[uid].orEmpty()
                m + (uid to if (postId in cur) cur - postId else cur + postId)
            }
        }
    }

    override suspend fun setSolution(questionId: String, replyId: String?): Result<Unit> = demoResult {
        val me = me()
        val question = db.posts.value[questionId] ?: throw ForumException(ForumErrors.POST_NOT_FOUND)
        if (!question.isQuestion || question.authorId != me.uid) throw ForumException(ForumErrors.NOT_QUESTION_AUTHOR)
        if (question.solutionId == replyId) return@demoResult
        val reply = replyId?.let { db.posts.value[it] ?: throw ForumException(ForumErrors.POST_NOT_FOUND) }
        if (reply != null && reply.parentId != questionId) throw ForumException(ForumErrors.INVALID_SOLUTION)
        db.posts.update { all ->
            val q = all[questionId] ?: return@update all
            all + (questionId to q.copy(solutionId = replyId))
        }
        // Desmarcar/trocar: some a notificação SOLUTION da resposta anterior (como no Firebase).
        question.solutionId?.let { oldId ->
            val old = db.posts.value[oldId]
            if (old != null && old.authorId != me.uid) unnotify(old.authorId, NotificationIds.solution(oldId))
        }
        if (reply != null && reply.authorId != me.uid) {
            notify(reply.authorId, NotificationType.SOLUTION, me, postId = reply.id, rootId = questionId, snippet = reply.text)
        }
    }

    override suspend fun deletePost(postId: String): Result<Unit> = demoResult {
        val me = me()
        val post = db.posts.value[postId] ?: throw ForumException(ForumErrors.POST_NOT_FOUND)
        if (post.authorId != me.uid) throw ForumException(ForumErrors.NOT_AUTHOR)
        val removed: Set<String>
        if (post.isQuestion) {
            autoReplies.remove(postId)?.cancel()
            removed = db.posts.value.values.filter { it.rootId == postId }.map { it.id }.toSet() + postId
            db.posts.update { all -> all - removed }
        } else {
            removed = setOf(postId)
            db.posts.update { all ->
                val root = all[post.rootId]
                val next = all - postId
                if (root == null) next else next + (root.id to root.copy(
                    replyCount = (root.replyCount - 1).coerceAtLeast(0),
                    solutionId = root.solutionId.takeIf { it != postId },
                ))
            }
        }
        db.likes.update { likes -> likes.filterNot { it.first in removed }.toSet() }
        saved?.remove(me.uid, postId)
    }

    override suspend fun report(postId: String, reason: String): Result<Unit> = demoResult {
        me()
        Validation.reportError(reason)?.let { throw ForumException(it) }
        // Na demonstração a denúncia não vai a lugar nenhum.
    }

    override suspend fun markNotificationsRead(): Result<Unit> = demoResult {
        val uid = me().uid
        db.notifications.update { map ->
            val list = map[uid] ?: return@update map
            map + (uid to list.map { if (it.read) it else it.copy(read = true) })
        }
    }

    private companion object {
        const val FEED_LIMIT = 200
        const val NOTIFICATION_LIMIT = 100
        const val AUTO_REPLY_DELAY_MS = 5_000L
        val AUTO_REPLIES = listOf(
            "Boa pergunta! Também quero saber. Se alguém descobrir, compartilha aqui.",
            "Também tenho essa dúvida. Acho que vale perguntar na secretaria acadêmica.",
            "Boa! Se ninguém souber por aqui, a coordenação do curso costuma ajudar.",
        )
    }
}
