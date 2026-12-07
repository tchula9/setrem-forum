package br.com.setrem.forum.data

import br.com.setrem.forum.data.demo.DemoAuthRepository
import br.com.setrem.forum.data.demo.DemoDatabase
import br.com.setrem.forum.data.demo.DemoForumRepository
import br.com.setrem.forum.data.demo.DemoSeed
import br.com.setrem.forum.model.FeedTab
import br.com.setrem.forum.model.NotificationType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DemoRepositoryTest {
    private val domain = "setrem.com.br"

    @Test
    fun fluxoCompletoDaDemonstracao() = runTest {
        val db = DemoDatabase().also { DemoSeed.populate(it) }
        val auth = DemoAuthRepository(db, domain)
        val forum = DemoForumRepository(db, auth, saved = null, scope = backgroundScope)

        assertTrue(auth.signUp("Ana", "ana@gmail.com", "12345678", "Outro").isFailure)
        assertTrue(auth.signUp("Ana", "ana@setrem.com.br", "123", "Outro").isFailure)

        assertTrue(auth.signUp("Ana", "ana@setrem.com.br", "12345678", "Direito").isSuccess)
        assertEquals(AuthState.NeedsVerification("ana@setrem.com.br"), auth.state.value)
        assertTrue(auth.refreshVerification().getOrThrow())
        val me = (auth.state.value as AuthState.SignedIn).user
        assertEquals("ana", me.handle)

        val seeded = forum.feed(FeedTab.RECENT, null).first()
        assertTrue(seeded.size >= 14)
        assertTrue(forum.feed(FeedTab.UNANSWERED, null).first().all { it.replyCount == 0 })

        val qid = forum.createPost("Como funciona a biblioteca?", "biblioteca", null).getOrThrow()
        assertEquals(qid, forum.feed(FeedTab.RECENT, "biblioteca").first().first().id)

        // Resposta automática do seed depois de ~5 s.
        advanceTimeBy(6_000)
        assertEquals(1, forum.replies(qid).first().size)
        val notes = forum.notifications().first()
        assertEquals(NotificationType.REPLY, notes.first().type)
        assertEquals(1, forum.unreadNotificationCount().first())
        forum.markNotificationsRead().getOrThrow()
        assertEquals(0, forum.unreadNotificationCount().first())

        val replyId = forum.replies(qid).first().first().id
        forum.toggleLike(replyId).getOrThrow()
        assertTrue(replyId in forum.likedPostIds().first())
        forum.setSolution(qid, replyId).getOrThrow()
        assertEquals(replyId, forum.post(qid).first()?.solutionId)

        forum.deletePost(qid).getOrThrow()
        assertEquals(null, forum.post(qid).first())
        assertEquals(null, forum.post(replyId).first())

        assertTrue(forum.setSolution("seed-q1", null).isFailure)
        assertTrue(forum.search("rematricula").first().any { it.id == "seed-q1" })
    }

    private suspend fun signedInDemo(scope: kotlinx.coroutines.CoroutineScope): Pair<DemoAuthRepository, DemoForumRepository> {
        val db = DemoDatabase().also { DemoSeed.populate(it) }
        val auth = DemoAuthRepository(db, domain)
        val forum = DemoForumRepository(db, auth, saved = null, scope = scope)
        auth.signIn("bia@aluno.setrem.com.br", "12345678").getOrThrow()
        return auth to forum
    }

    @Test
    fun contasDoSeedNaoPodemSerUsadas() = runTest {
        val db = DemoDatabase().also { DemoSeed.populate(it) }
        val auth = DemoAuthRepository(db, domain)
        val seedEmail = DemoSeed.emailOf(DemoSeed.users.first())
        assertEquals(ForumErrors.DEMO_SEED_ACCOUNT, auth.signIn(seedEmail, "12345678").exceptionOrNull()?.message)
        assertEquals(ForumErrors.DEMO_SEED_ACCOUNT, auth.signUp("X", seedEmail, "12345678", "").exceptionOrNull()?.message)
        assertEquals(AuthState.SignedOut, auth.state.value)
    }

    @Test
    fun emailSoApareceNoProprioPerfil() = runTest {
        val (auth, forum) = signedInDemo(backgroundScope)
        val me = (auth.state.value as AuthState.SignedIn).user
        assertEquals("bia@aluno.setrem.com.br", me.email)
        assertEquals("bia", me.handle)
        assertEquals("bia@aluno.setrem.com.br", forum.user(me.uid).first()?.email)
        assertEquals("", forum.user("seed-1").first()?.email)
    }

    @Test
    fun categoriaFechadaRespostaHerdaESnippetCompleto() = runTest {
        val (_, forum) = signedInDemo(backgroundScope)
        assertEquals(ForumErrors.INVALID_CATEGORY, forum.createPost("Oi", "inventada", null).exceptionOrNull()?.message)

        val longText = "Resposta comprida ".repeat(20).trim()
        val replyId = forum.createPost(longText, "qualquer", "seed-q1").getOrThrow()
        val reply = forum.post(replyId).first()!!
        assertEquals("matricula", reply.category)
        assertEquals("seed-q1", reply.rootId)
        assertEquals(3, forum.post("seed-q1").first()?.replyCount)

        // Notificação do auto-reply carrega o texto completo da resposta.
        val qid = forum.createPost("Pergunta de teste", "geral", null).getOrThrow()
        advanceTimeBy(6_000)
        val note = forum.notifications().first().first()
        val autoReply = forum.replies(qid).first().single()
        assertEquals(autoReply.text, note.snippet)
        assertEquals(qid, note.rootId)
    }

    @Test
    fun respostaAutomaticaCanceladaAoSair() = runTest {
        val (auth, forum) = signedInDemo(backgroundScope)
        val qid = forum.createPost("Alguém sabe?", "geral", null).getOrThrow()
        advanceTimeBy(1_000)
        auth.signOut()
        advanceTimeBy(10_000)
        assertEquals(0, forum.post(qid).first()?.replyCount)
    }

    @Test
    fun notificacoesTemIdPorEventoESomemAoDesfazer() = runTest {
        val db = DemoDatabase().also { DemoSeed.populate(it) }
        val auth = DemoAuthRepository(db, domain)
        val forum = DemoForumRepository(db, auth, saved = null, scope = backgroundScope)
        auth.signIn("bia@aluno.setrem.com.br", "12345678").getOrThrow()
        val me = (auth.state.value as AuthState.SignedIn).user
        fun inbox(uid: String) = db.notifications.value[uid].orEmpty().map { it.id }

        val likeId = NotificationIds.like("seed-q1", me.uid)
        forum.toggleLike("seed-q1").getOrThrow()
        assertEquals(listOf(likeId), inbox("seed-1").filter { it == likeId })
        forum.toggleLike("seed-q1").getOrThrow()
        assertTrue(likeId !in inbox("seed-1"))
        forum.toggleLike("seed-q1").getOrThrow()
        assertEquals(1, inbox("seed-1").count { it == likeId })

        // Pergunta da Bia com duas respostas de pessoas diferentes do seed.
        val qid = forum.createPost("Qual a melhor forma de estudar?", "geral", null).getOrThrow()
        advanceTimeBy(6_000)
        val first = forum.replies(qid).first().single()
        val other = DemoSeed.users.first { it.uid != first.authorId }
        val second = first.copy(
            id = "r-teste", authorId = other.uid, authorName = other.name, authorHandle = other.handle,
            text = "Outra resposta", createdAt = first.createdAt + 1,
        )
        db.posts.value = db.posts.value + (second.id to second)

        forum.setSolution(qid, first.id).getOrThrow()
        assertTrue(NotificationIds.solution(first.id) in inbox(first.authorId))
        forum.setSolution(qid, second.id).getOrThrow()
        assertTrue(NotificationIds.solution(first.id) !in inbox(first.authorId))
        assertTrue(NotificationIds.solution(second.id) in inbox(other.uid))
        forum.setSolution(qid, null).getOrThrow()
        assertTrue(NotificationIds.solution(second.id) !in inbox(other.uid))
        forum.setSolution(qid, second.id).getOrThrow()
        assertEquals(1, inbox(other.uid).count { it == NotificationIds.solution(second.id) })
        // Remarcar a mesma solução não duplica nada.
        forum.setSolution(qid, second.id).getOrThrow()
        assertEquals(1, inbox(other.uid).count { it == NotificationIds.solution(second.id) })
        // REPLY com id determinístico.
        assertTrue(NotificationIds.reply(first.id) in inbox(me.uid))
    }
}
