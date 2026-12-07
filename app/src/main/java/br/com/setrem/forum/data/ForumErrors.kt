package br.com.setrem.forum.data

import kotlinx.coroutines.CancellationException

/** Mensagens em português exibidas ao usuário (via [ForumException]). */
object ForumErrors {
    const val INVALID_CREDENTIALS = "E-mail ou senha incorretos."
    const val EMAIL_IN_USE = "Já existe uma conta com este e-mail. Entre ou recupere a senha."
    const val WEAK_PASSWORD = "A senha precisa ter pelo menos 8 caracteres."
    const val NO_NETWORK = "Sem conexão com a internet. Verifique a rede e tente de novo."
    const val TOO_MANY_REQUESTS = "Muitas tentativas seguidas. Aguarde alguns minutos e tente de novo."
    const val PERMISSION_DENIED = "Você não tem permissão para fazer isso."
    const val GENERIC = "Algo deu errado. Tente de novo em instantes."
    const val ACCOUNT_DISABLED = "Esta conta foi desativada."
    const val INVALID_EMAIL = "Informe um e-mail válido."
    const val NOT_SIGNED_IN = "Entre na sua conta para continuar."
    const val NAME_REQUIRED = "Informe seu nome."
    const val NAME_TOO_LONG = "O nome pode ter no máximo 50 caracteres."
    const val COURSE_TOO_LONG = "O curso pode ter no máximo 60 caracteres."
    const val BIO_TOO_LONG = "A bio pode ter no máximo 160 caracteres."
    const val POST_EMPTY = "Escreva algo antes de publicar."
    const val POST_TOO_LONG = "O texto pode ter no máximo 500 caracteres."
    const val INVALID_CATEGORY = "Escolha uma categoria."
    const val POST_NOT_FOUND = "Esta publicação não existe mais."
    const val PROFILE_NOT_FOUND = "Seu perfil ainda não foi criado. Saia e entre de novo."
    const val DEMO_SEED_ACCOUNT = "Este e-mail é de um usuário de exemplo da demonstração. Use outro e-mail."
    const val NOT_AUTHOR = "Só o autor pode excluir esta publicação."
    const val NOT_QUESTION_AUTHOR = "Só quem fez a pergunta pode marcar a solução."
    const val INVALID_SOLUTION = "Escolha uma resposta desta pergunta."
    const val REPORT_REASON_REQUIRED = "Informe o motivo da denúncia."
    const val REPORT_REASON_TOO_LONG = "O motivo pode ter no máximo 300 caracteres."

    fun domainNotAllowed(domain: String) =
        "Use seu e-mail institucional (@$domain ou um subdomínio)."
}

/**
 * Executa [block] convertendo falhas em [Result.failure] com [ForumException].
 * Cancelamento de corrotina é repassado.
 */
internal inline fun <T> forumResult(
    mapError: (Exception) -> ForumException,
    block: () -> T,
): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(mapError(e))
}

/** Procura uma [ForumException] na cadeia de causas (ex.: lançada dentro de uma transação). */
internal fun Throwable.findForumException(): ForumException? {
    var t: Throwable? = this
    var depth = 0
    while (t != null && depth < 8) {
        if (t is ForumException) return t
        t = t.cause
        depth++
    }
    return null
}
