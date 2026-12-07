package br.com.setrem.forum.data.firebase

import android.util.Log
import br.com.setrem.forum.data.ForumErrors
import br.com.setrem.forum.data.ForumException
import br.com.setrem.forum.data.findForumException
import br.com.setrem.forum.data.forumResult
import br.com.setrem.forum.model.AppNotification
import br.com.setrem.forum.model.NotificationType
import br.com.setrem.forum.model.Post
import br.com.setrem.forum.model.UserProfile
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

internal const val TAG = "SetremForum"

/** Escritas offline ficam na fila do Firestore; não deixamos a tela esperando para sempre. */
private const val WRITE_TIMEOUT_MS = 10_000L
private const val RETRY_FIRST_MS = 1_000L
private const val RETRY_MAX_MS = 30_000L

/**
 * Converte exceções do Firebase em mensagens em português.
 * [notFound] é a mensagem para NOT_FOUND, que depende do contexto (post ou perfil).
 */
internal fun Throwable.toForumException(notFound: String = ForumErrors.GENERIC): ForumException {
    findForumException()?.let { return it }
    val msg = when (this) {
        is FirebaseAuthWeakPasswordException -> ForumErrors.WEAK_PASSWORD
        is FirebaseAuthUserCollisionException -> ForumErrors.EMAIL_IN_USE
        is FirebaseAuthInvalidUserException ->
            if (errorCode == "ERROR_USER_DISABLED") ForumErrors.ACCOUNT_DISABLED else ForumErrors.INVALID_CREDENTIALS
        is FirebaseAuthInvalidCredentialsException ->
            if (errorCode == "ERROR_INVALID_EMAIL") ForumErrors.INVALID_EMAIL else ForumErrors.INVALID_CREDENTIALS
        is FirebaseTooManyRequestsException -> ForumErrors.TOO_MANY_REQUESTS
        is FirebaseNetworkException -> ForumErrors.NO_NETWORK
        is FirebaseAuthException -> when (errorCode) {
            "ERROR_TOO_MANY_REQUESTS" -> ForumErrors.TOO_MANY_REQUESTS
            "ERROR_EMAIL_ALREADY_IN_USE" -> ForumErrors.EMAIL_IN_USE
            else -> ForumErrors.GENERIC
        }
        is FirebaseFirestoreException -> when (code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            FirebaseFirestoreException.Code.UNAUTHENTICATED -> ForumErrors.PERMISSION_DENIED
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> ForumErrors.NO_NETWORK
            FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED -> ForumErrors.TOO_MANY_REQUESTS
            FirebaseFirestoreException.Code.NOT_FOUND -> notFound
            else -> ForumErrors.GENERIC
        }
        else -> {
            val c = cause
            if (c != null && c !== this) return c.toForumException(notFound)
            ForumErrors.GENERIC
        }
    }
    if (msg == ForumErrors.GENERIC) Log.w(TAG, "Falha não mapeada", this)
    return ForumException(msg, this)
}

internal inline fun <T> firebaseResult(
    notFound: String = ForumErrors.GENERIC,
    block: () -> T,
): Result<T> = forumResult(mapError = { it.toForumException(notFound) }, block = block)

/**
 * Espera a confirmação do servidor por até 10 s. Sem rede, a escrita continua na fila local
 * do Firestore e será enviada depois, então o tempo esgotado conta como sucesso.
 */
internal suspend fun Task<Void>.awaitWrite() {
    withTimeoutOrNull(WRITE_TIMEOUT_MS) { await() }
}

/** Snapshots em tempo real; erro encerra o Flow COM a causa; o listener sai quando o Flow é cancelado. */
internal fun Query.listen(): Flow<QuerySnapshot> = callbackFlow {
    val reg = addSnapshotListener { snap, err ->
        if (err != null) {
            close(err)
            return@addSnapshotListener
        }
        if (snap != null) trySend(snap)
    }
    awaitClose { reg.remove() }
}

internal fun DocumentReference.listen(): Flow<DocumentSnapshot> = callbackFlow {
    val reg = addSnapshotListener { snap, err ->
        if (err != null) {
            close(err)
            return@addSnapshotListener
        }
        if (snap != null) trySend(snap)
    }
    awaitClose { reg.remove() }
}

/**
 * Religa o listener com espera exponencial (1 s … 30 s) quando ele falha
 * (sem rede, índice ainda não publicado, permissão negada...).
 * Se nada foi emitido ainda, emite [empty] na primeira falha para a tela sair do "carregando".
 * Nenhuma exceção (exceto cancelamento) escapa para quem coleta.
 */
internal fun <T> Flow<T>.withRetry(empty: T, label: String): Flow<T> {
    val upstream = this
    return flow {
        var emittedAny = false
        var failures = 0
        emitAll(
            upstream
                .onEach {
                    emittedAny = true
                    failures = 0
                }
                .retryWhen { cause, _ ->
                    if (cause is CancellationException) return@retryWhen false
                    Log.w(TAG, "Listener \"$label\" falhou; tentando de novo", cause)
                    if (!emittedAny) {
                        emittedAny = true
                        emit(empty)
                    }
                    val wait = (RETRY_FIRST_MS shl failures.coerceAtMost(5)).coerceAtMost(RETRY_MAX_MS)
                    failures++
                    delay(wait)
                    true
                }
        )
    }
}

/** Timestamp em ms; escrita pendente (serverTimestamp ainda nulo) usa a hora local. */
internal fun DocumentSnapshot.millis(field: String = "createdAt"): Long =
    getTimestamp(field, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
        ?: System.currentTimeMillis()

private fun DocumentSnapshot.int(field: String): Int = (getLong(field) ?: 0L).toInt().coerceAtLeast(0)

/** null se o documento não existe ou está malformado (dado ruim nunca derruba o app). */
internal fun DocumentSnapshot.toPost(): Post? = runCatching {
    if (!exists()) return null
    val authorId = getString("authorId") ?: return null
    Post(
        id = id,
        authorId = authorId,
        authorName = getString("authorName").orEmpty(),
        authorHandle = getString("authorHandle").orEmpty(),
        authorCourse = getString("authorCourse").orEmpty(),
        text = getString("text").orEmpty(),
        category = getString("category") ?: "geral",
        parentId = getString("parentId"),
        rootId = getString("rootId") ?: id,
        replyCount = int("replyCount"),
        likeCount = int("likeCount"),
        solutionId = getString("solutionId"),
        createdAt = millis(),
    )
}.onFailure { Log.w(TAG, "Post malformado: $id", it) }.getOrNull()

/** O e-mail não fica no Firestore: só o do próprio usuário é preenchido (pelo Firebase Auth). */
internal fun DocumentSnapshot.toUserProfile(email: String = ""): UserProfile? = runCatching {
    if (!exists()) return null
    UserProfile(
        uid = id,
        name = getString("name").orEmpty(),
        handle = getString("handle").orEmpty(),
        email = email,
        course = getString("course").orEmpty(),
        bio = getString("bio").orEmpty(),
        createdAt = millis(),
    )
}.onFailure { Log.w(TAG, "Perfil malformado: $id", it) }.getOrNull()

internal fun DocumentSnapshot.toNotification(): AppNotification? = runCatching {
    if (!exists()) return null
    val type = runCatching { NotificationType.valueOf(getString("type").orEmpty()) }.getOrNull() ?: return null
    val postId = getString("postId")?.takeIf { it.isNotBlank() } ?: return null
    val rootId = getString("rootId")?.takeIf { it.isNotBlank() } ?: return null
    AppNotification(
        id = id,
        type = type,
        fromUid = getString("fromUid").orEmpty(),
        fromName = getString("fromName").orEmpty(),
        postId = postId,
        rootId = rootId,
        snippet = getString("snippet").orEmpty(),
        createdAt = millis(),
        read = getBoolean("read") ?: false,
    )
}.onFailure { Log.w(TAG, "Notificação malformada: $id", it) }.getOrNull()
