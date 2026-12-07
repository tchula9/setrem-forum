package br.com.setrem.forum.data

import br.com.setrem.forum.model.Post
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ValidationTest {
    private val domain = "setrem.com.br"

    @Test
    fun cadastroValidaNomeDominioESenha() {
        assertEquals(ForumErrors.NAME_REQUIRED, Validation.signUpError("  ", "a@setrem.com.br", "12345678", domain))
        assertEquals(
            ForumErrors.domainNotAllowed(domain),
            Validation.signUpError("Ana", "a@gmail.com", "12345678", domain),
        )
        assertEquals(ForumErrors.WEAK_PASSWORD, Validation.signUpError("Ana", "a@setrem.com.br", "1234567", domain))
        assertEquals(ForumErrors.NAME_TOO_LONG, Validation.signUpError("a".repeat(51), "a@setrem.com.br", "12345678", domain))
        assertNull(Validation.signUpError("Ana", "a@setrem.com.br", "12345678", domain))
    }

    @Test
    fun postValidaTextoECategoria() {
        assertEquals(ForumErrors.POST_EMPTY, Validation.postError("", "geral", isReply = false))
        assertEquals(ForumErrors.POST_TOO_LONG, Validation.postError("a".repeat(501), "geral", isReply = false))
        assertEquals(ForumErrors.INVALID_CATEGORY, Validation.postError("oi", "inexistente", isReply = false))
        assertNull(Validation.postError("a".repeat(500), "geral", isReply = false))
        assertNull(Validation.postError("resposta", "", isReply = true))
    }

    @Test
    fun buscaIgnoraAcentosEMaiusculas() {
        val posts = listOf(
            post("1", "Como renovar livro na Biblioteca?"),
            post("2", "Dúvida sobre matrícula e rematrícula"),
            post("3", "Wi-Fi caindo no bloco"),
        )
        assertEquals(listOf("2"), TextSearch.filter(posts, "MATRICULA").map { it.id })
        assertEquals(listOf("1"), TextSearch.filter(posts, "biblioteca renovar").map { it.id })
        assertEquals(emptyList<Post>(), TextSearch.filter(posts, "   "))
    }

    private fun post(id: String, text: String) = Post(
        id = id, authorId = "u", authorName = "Fulano", authorHandle = "fulano", authorCourse = "Outro",
        text = text, category = "geral", parentId = null, rootId = id, createdAt = 0L,
    )
}
