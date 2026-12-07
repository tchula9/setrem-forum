package br.com.setrem.forum.data.firebase

import br.com.setrem.forum.data.AuthRepository
import br.com.setrem.forum.data.AuthState
import br.com.setrem.forum.data.ForumErrors
import br.com.setrem.forum.data.ForumException
import br.com.setrem.forum.data.ForumRepository
import br.com.setrem.forum.data.NotificationIds
import br.com.setrem.forum.data.SavedPostsStore
import br.com.setrem.forum.data.TextSearch
import br.com.setrem.forum.data.Validation
import br.com.setrem.forum.model.AppNotification
import br.com.setrem.forum.model.FeedTab
import br.com.setrem.forum.model.NotificationType
import br.com.setrem.forum.model.Post
import br.com.setrem.forum.model.UserProfile
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.tasks.await

/**
 * Fórum sobre o Firestore (modelo em docs/DESIGN.md §3).
 * Cada escrita vai no mesmo lote/transação que o evento que a justifica, porque as regras conferem isso:
 * resposta + replyCount/replyOp da pergunta + notificação; like + likeCount + notificação; etc.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FirebaseForumRepository(
    private val db: FirebaseFirestore,
    private val auth: AuthRepository,
    private val saved: SavedPostsStore,
    scope: CoroutineScope,
) : ForumRepository {

    private val posts: CollectionReference get() = db.collection("posts")
    private fun notificationsOf(uid: String) = db.collection("users").document(uid).collection("notifications")

    private fun me(): UserProfile =
        (auth.state.value as? AuthState.SignedIn)?.user ?: throw ForumException(ForumErrors.NOT_SIGNED_IN)

    /** uid do usuário logado e verificado; null fora da sessão (as regras negariam a leitura). */
    private val uidFlow: Flow<String?> =
        auth.state.map { (it as? AuthState.SignedIn)?.user?.uid }.distinctUntilChanged()

    /** Só com sessão; o listener é refeito com espera crescente se falhar (ver [withRetry]). */
    private fun <T> whenSignedIn(empty: T, label: String, block: (String) -> Flow<T>): Flow<T> =
        uidFlow.flatMapLatest { uid ->
            if (uid == null) flowOf(empty) else block(uid).withRetry(empty, label)
        }

    /** Sem cache depois que ninguém observa (evita mostrar dados de outra sessão). */
    private val sharing = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000, replayExpirationMillis = 0)

    /** As 200 perguntas mais recentes, compartilhadas por feed e busca. */
    private val recentQuestions: Flow<List<Post>> = whenSignedIn(emptyList(), "perguntas recentes") {
        posts.whereEqualTo("parentId", null)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(FEED_LIMIT)
            .listen()
            .map { snap -> snap.documents.mapNotNull { it.toPost() } }
    }.shareIn(scope, sharing, replay = 1)

    private val notificationList: Flow<List<AppNotification>> = whenSignedIn(emptyList(), "notificações") { uid ->
        notificationsOf(uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(NOTIFICATION_LIMIT)
            .listen()
            .map { snap -> snap.documents.mapNotNull { it.toNotification() } }
    }.shareIn(scope, sharing, replay = 1)

    private val likedIds: Flow<Set<String>> = whenSignedIn(emptySet(), "úteis") { uid ->
        db.collectionGroup("likes").whereEqualTo("uid", uid)
            .listen()
            .map { snap -> snap.documents.mapNotNull { it.reference.parent.parent?.id }.toSet() }
    }.shareIn(scope, sharing, replay = 1)

    override fun feed(tab: FeedTab, category: String?): Flow<List<Post>> = recentQuestions.map { list ->
        list.filter { p ->
            (category == null || p.category == category) &&
                (tab != FeedTab.UNANSWERED || p.replyCount == 0)
        }
    }

    override fun post(postId: String): Flow<Post?> = whenSignedIn(null, "post") {
        posts.document(postId).listen().map { it.toPost() }
    }

    override fun replies(rootId: String): Flow<List<Post>> = whenSignedIn(emptyList(), "respostas") {
        posts.whereEqualTo("rootId", rootId)
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .listen()
            .map { snap -> snap.documents.mapNotNull { it.toPost() }.filter { !it.isQuestion } }
    }

    override fun postsByUser(uid: String, questions: Boolean): Flow<List<Post>> =
        whenSignedIn(emptyList(), "posts do usuário") {
            posts.whereEqualTo("authorId", uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(FEED_LIMIT)
                .listen()
                .map { snap -> snap.documents.mapNotNull { it.toPost() }.filter { it.isQuestion == questions } }
        }

    /** E-mail só aparece no perfil do próprio usuário (não fica no Firestore). */
    override fun user(uid: String): Flow<UserProfile?> = whenSignedIn(null, "perfil público") { myUid ->
        val email = if (uid == myUid) (auth.state.value as? AuthState.SignedIn)?.user?.email.orEmpty() else ""
        db.collection("users").document(uid).listen().map { it.toUserProfile(email) }
    }

    override fun search(query: String): Flow<List<Post>> =
        recentQuestions.map { TextSearch.filter(it, query) }

    override fun likedPostIds(): Flow<Set<String>> = likedIds

    override fun savedPostIds(): Flow<Set<String>> =
        uidFlow.flatMapLatest { uid -> if (uid == null) flowOf(emptySet()) else saved.savedIds(uid) }

    override fun savedPosts(): Flow<List<Post>> = savedPostIds().flatMapLatest { ids ->
        if (ids.isEmpty()) {
            flowOf(emptyList())
        } else {
            // Cada post emite null se o listener dele falhar, então o combine nunca fica travado.
            combine(ids.map { id -> post(id) }) { arr ->
                arr.filterNotNull().sortedByDescending { it.createdAt }
            }
        }
    }

    override fun notifications(): Flow<List<AppNotification>> = notificationList

    override fun unreadNotificationCount(): Flow<Int> =
        notificationList.map { list -> list.count { !it.read } }.distinctUntilChanged()

    override suspend fun createPost(text: String, category: String, parentId: String?): Result<String> =
        firebaseResult(notFound = ForumErrors.POST_NOT_FOUND) {
            val me = me()
            val clean = text.trim()
            Validation.postError(clean, category, isReply = parentId != null)?.let { throw ForumException(it) }

            val ref = posts.document()
            val batch = db.batch()
            if (parentId == null) {
                batch.set(ref, postData(me, clean, category, parentId = null, rootId = ref.id))
            } else {
                val parent = posts.document(parentId).get().await().toPost()
                    ?: throw ForumException(ForumErrors.POST_NOT_FOUND)
                // Respostas são planas: responder a uma resposta vira resposta da pergunta raiz.
                val root = if (parent.isQuestion) parent else {
                    posts.document(parent.rootId).get().await().toPost()
                        ?: throw ForumException(ForumErrors.POST_NOT_FOUND)
                }
                // A resposta herda a categoria da pergunta (as regras conferem).
                batch.set(ref, postData(me, clean, root.category, parentId = root.id, rootId = root.id))
                batch.update(
                    posts.document(root.id),
                    mapOf("replyCount" to FieldValue.increment(1), "replyOp" to ref.id),
                )
                if (root.authorId != me.uid) {
                    batch.set(
                        notificationsOf(root.authorId).document(NotificationIds.reply(ref.id)),
                        notificationData(NotificationType.REPLY, me, postId = ref.id, rootId = root.id, snippet = clean),
                    )
                }
            }
            batch.commit().awaitWrite()
            ref.id
        }

    override suspend fun toggleLike(postId: String): Result<Unit> = firebaseResult(notFound = ForumErrors.POST_NOT_FOUND) {
        val me = me()
        val postRef = posts.document(postId)
        val likeRef = postRef.collection("likes").document(me.uid)
        db.runTransaction { tx ->
            val post = tx.get(postRef).toPost() ?: throw ForumException(ForumErrors.POST_NOT_FOUND)
            val liked = tx.get(likeRef).exists()
            if (liked) {
                tx.delete(likeRef)
                tx.update(postRef, "likeCount", FieldValue.increment(-1))
                // Apaga a própria notificação LIKE (id determinístico) para poder curtir de novo.
                // Se o destinatário já a apagou, o delete é um no-op permitido pelas regras.
                if (post.authorId != me.uid) {
                    tx.delete(notificationsOf(post.authorId).document(NotificationIds.like(post.id, me.uid)))
                }
            } else {
                tx.set(likeRef, mapOf("uid" to me.uid, "createdAt" to FieldValue.serverTimestamp()))
                tx.update(postRef, "likeCount", FieldValue.increment(1))
                if (post.authorId != me.uid) {
                    tx.set(
                        notificationsOf(post.authorId).document(NotificationIds.like(post.id, me.uid)),
                        notificationData(NotificationType.LIKE, me, postId = post.id, rootId = post.rootId, snippet = post.text),
                    )
                }
            }
            Unit
        }.await()
    }

    override suspend fun toggleSaved(postId: String): Result<Unit> = firebaseResult {
        saved.toggle(me().uid, postId)
    }

    override suspend fun setSolution(questionId: String, replyId: String?): Result<Unit> =
        firebaseResult(notFound = ForumErrors.POST_NOT_FOUND) {
            val me = me()
            val question = posts.document(questionId).get().await().toPost()
                ?: throw ForumException(ForumErrors.POST_NOT_FOUND)
            if (!question.isQuestion || question.authorId != me.uid) {
                throw ForumException(ForumErrors.NOT_QUESTION_AUTHOR)
            }
            if (question.solutionId == replyId) return@firebaseResult
            val batch = db.batch()
            batch.update(posts.document(questionId), "solutionId", replyId)
            // Desmarcar/trocar: apaga a notificação SOLUTION da resposta anterior no mesmo lote,
            // para que ela possa ser marcada de novo depois (id determinístico).
            question.solutionId?.let { oldId ->
                val old = posts.document(oldId).get().await().toPost()
                if (old != null && old.authorId != me.uid) {
                    batch.delete(notificationsOf(old.authorId).document(NotificationIds.solution(oldId)))
                }
            }
            if (replyId != null) {
                val reply = posts.document(replyId).get().await().toPost()
                    ?: throw ForumException(ForumErrors.POST_NOT_FOUND)
                if (reply.parentId != questionId) throw ForumException(ForumErrors.INVALID_SOLUTION)
                if (reply.authorId != me.uid) {
                    batch.set(
                        notificationsOf(reply.authorId).document(NotificationIds.solution(reply.id)),
                        notificationData(NotificationType.SOLUTION, me, postId = reply.id, rootId = questionId, snippet = reply.text),
                    )
                }
            }
            batch.commit().awaitWrite()
        }

    override suspend fun deletePost(postId: String): Result<Unit> = firebaseResult(notFound = ForumErrors.POST_NOT_FOUND) {
        val me = me()
        val post = posts.document(postId).get().await().toPost()
            ?: throw ForumException(ForumErrors.POST_NOT_FOUND)
        if (post.authorId != me.uid) throw ForumException(ForumErrors.NOT_AUTHOR)

        if (!post.isQuestion) {
            val batch = db.batch()
            batch.delete(posts.document(postId))
            val root = posts.document(post.rootId).get().await().toPost()
            if (root != null) {
                // replyOp = resposta excluída: as regras amarram o -1 a esta exclusão.
                val updates = mutableMapOf<String, Any?>(
                    "replyCount" to FieldValue.increment(-1),
                    "replyOp" to postId,
                )
                if (root.solutionId == postId) updates["solutionId"] = null
                batch.update(posts.document(root.id), updates)
            }
            batch.commit().awaitWrite()
        } else {
            // Lista do SERVIDOR: offline falha com "sem rede" em vez de excluir pela metade.
            val replies = posts.whereEqualTo("rootId", postId).get(Source.SERVER).await().documents
                .map { it.reference }
                .filter { it.id != postId }
            // Respostas primeiro; a pergunta vai no último lote (se algo falhar, ela continua visível).
            val refs: List<DocumentReference> = replies + posts.document(postId)
            refs.chunked(BATCH_SIZE).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().awaitWrite()
            }
        }
        saved.remove(me.uid, postId)
    }

    override suspend fun report(postId: String, reason: String): Result<Unit> = firebaseResult {
        val me = me()
        Validation.reportError(reason)?.let { throw ForumException(it) }
        db.collection("reports").document().set(
            mapOf(
                "postId" to postId,
                "reporterId" to me.uid,
                "reason" to reason.trim(),
                "createdAt" to FieldValue.serverTimestamp(),
            )
        ).awaitWrite()
    }

    override suspend fun markNotificationsRead(): Result<Unit> = firebaseResult {
        val me = me()
        val unread = notificationsOf(me.uid).whereEqualTo("read", false).get().await().documents
        unread.chunked(BATCH_SIZE).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { batch.update(it.reference, "read", true) }
            batch.commit().awaitWrite()
        }
    }

    private fun postData(me: UserProfile, text: String, category: String, parentId: String?, rootId: String) =
        mapOf(
            "authorId" to me.uid,
            "authorName" to me.name,
            "authorHandle" to me.handle,
            "authorCourse" to me.course,
            "text" to text,
            "category" to category,
            "parentId" to parentId,
            "rootId" to rootId,
            "replyCount" to 0,
            "replyOp" to null,
            "likeCount" to 0,
            "solutionId" to null,
            "createdAt" to FieldValue.serverTimestamp(),
        )

    /** [snippet] é o texto COMPLETO do post (as regras exigem); a UI trunca na exibição. */
    private fun notificationData(
        type: NotificationType,
        from: UserProfile,
        postId: String,
        rootId: String,
        snippet: String,
    ) = mapOf(
        "type" to type.name,
        "fromUid" to from.uid,
        "fromName" to from.name,
        "postId" to postId,
        "rootId" to rootId,
        "snippet" to snippet,
        "createdAt" to FieldValue.serverTimestamp(),
        "read" to false,
    )

    private companion object {
        const val FEED_LIMIT = 200L
        const val NOTIFICATION_LIMIT = 100L
        const val BATCH_SIZE = 400
    }
}
