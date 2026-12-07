package br.com.setrem.forum.data

import br.com.setrem.forum.model.AppNotification
import br.com.setrem.forum.model.FeedTab
import br.com.setrem.forum.model.Post
import br.com.setrem.forum.model.UserProfile
import kotlinx.coroutines.flow.Flow

/**
 * Contrato do fórum. Os Flows emitem de novo a cada mudança (tempo real).
 * Operações que exigem login usam o usuário de [AuthRepository.state].
 * Falhas voltam como [Result.failure] com [ForumException] (mensagem em português).
 */
interface ForumRepository {
    /** Perguntas mais recentes primeiro. [category] null = todas. */
    fun feed(tab: FeedTab, category: String?): Flow<List<Post>>

    fun post(postId: String): Flow<Post?>

    /** Respostas da pergunta, mais antigas primeiro. */
    fun replies(rootId: String): Flow<List<Post>>

    /** Perguntas ([questions] = true) ou respostas do usuário, mais recentes primeiro. */
    fun postsByUser(uid: String, questions: Boolean): Flow<List<Post>>

    fun user(uid: String): Flow<UserProfile?>

    /** Busca simples (sem diferenciar maiúsculas/acentos) nas perguntas recentes. */
    fun search(query: String): Flow<List<Post>>

    /** Ids dos posts que o usuário atual marcou como úteis. */
    fun likedPostIds(): Flow<Set<String>>

    /** Ids dos posts salvos pelo usuário atual (guardados no aparelho). */
    fun savedPostIds(): Flow<Set<String>>

    fun savedPosts(): Flow<List<Post>>

    /** Notificações do usuário atual, mais recentes primeiro. */
    fun notifications(): Flow<List<AppNotification>>

    fun unreadNotificationCount(): Flow<Int>

    /** Cria pergunta (parentId null) ou resposta. Retorna o id do novo post. */
    suspend fun createPost(text: String, category: String, parentId: String?): Result<String>

    suspend fun toggleLike(postId: String): Result<Unit>

    suspend fun toggleSaved(postId: String): Result<Unit>

    /** Só o autor da pergunta. [replyId] null desmarca a solução. */
    suspend fun setSolution(questionId: String, replyId: String?): Result<Unit>

    /** Só o autor. Excluir uma pergunta também exclui as respostas. */
    suspend fun deletePost(postId: String): Result<Unit>

    suspend fun report(postId: String, reason: String): Result<Unit>

    suspend fun markNotificationsRead(): Result<Unit>
}
