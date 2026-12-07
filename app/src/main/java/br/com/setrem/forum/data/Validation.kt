package br.com.setrem.forum.data

import br.com.setrem.forum.model.Categories
import br.com.setrem.forum.model.MAX_POST_LENGTH

/**
 * Validações feitas no aparelho antes de chamar o back-end (iguais no modo Firebase e demo).
 * Cada função devolve a mensagem de erro ou null se estiver tudo certo.
 */
object Validation {
    const val MIN_PASSWORD = 8
    const val MAX_NAME = 50
    const val MAX_COURSE = 60
    const val MAX_BIO = 160
    const val MAX_REPORT_REASON = 300
    const val DEFAULT_COURSE = "Outro"

    fun signUpError(name: String, email: String, password: String, domain: String): String? = when {
        name.isBlank() -> ForumErrors.NAME_REQUIRED
        name.trim().length > MAX_NAME -> ForumErrors.NAME_TOO_LONG
        !EmailPolicy.isAllowed(email, domain) -> ForumErrors.domainNotAllowed(domain)
        password.length < MIN_PASSWORD -> ForumErrors.WEAK_PASSWORD
        else -> null
    }

    fun signInError(email: String, password: String, domain: String): String? = when {
        !EmailPolicy.isAllowed(email, domain) -> ForumErrors.domainNotAllowed(domain)
        password.isEmpty() -> ForumErrors.INVALID_CREDENTIALS
        else -> null
    }

    fun profileError(name: String, course: String, bio: String): String? = when {
        name.isBlank() -> ForumErrors.NAME_REQUIRED
        name.trim().length > MAX_NAME -> ForumErrors.NAME_TOO_LONG
        course.trim().length > MAX_COURSE -> ForumErrors.COURSE_TOO_LONG
        bio.trim().length > MAX_BIO -> ForumErrors.BIO_TOO_LONG
        else -> null
    }

    /** [text] já deve vir sem espaços nas pontas. Respostas herdam a categoria da pergunta. */
    fun postError(text: String, category: String, isReply: Boolean): String? = when {
        text.isEmpty() -> ForumErrors.POST_EMPTY
        text.length > MAX_POST_LENGTH -> ForumErrors.POST_TOO_LONG
        !isReply && Categories.all.none { it.id == category } -> ForumErrors.INVALID_CATEGORY
        else -> null
    }

    fun reportError(reason: String): String? = when {
        reason.isBlank() -> ForumErrors.REPORT_REASON_REQUIRED
        reason.trim().length > MAX_REPORT_REASON -> ForumErrors.REPORT_REASON_TOO_LONG
        else -> null
    }

    fun courseOrDefault(course: String): String = course.trim().ifEmpty { DEFAULT_COURSE }.take(MAX_COURSE)
}
