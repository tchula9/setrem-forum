package br.com.setrem.forum.data

import br.com.setrem.forum.BuildConfig
import java.util.Locale

/**
 * Regras do e-mail institucional. Só aceita o domínio configurado em
 * `ALLOWED_EMAIL_DOMAIN` (app/build.gradle.kts) ou um subdomínio dele.
 */
object EmailPolicy {
    private val LOCAL_PART = Regex("[a-z0-9!#$%&'*+/=?^_`{|}~.-]+")
    private val DOMAIN_LABEL = Regex("[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?")
    private val HANDLE_INVALID = Regex("[^a-z0-9._]")
    private const val MAX_LOCAL_PART = 64

    fun normalize(email: String): String = email.trim().lowercase(Locale.ROOT)

    /**
     * true se [email] é sintaticamente válido e pertence a [allowedDomain]
     * (igual ou subdomínio). Rejeita "x@evilsetrem.com.br", "x@setrem.com.br.evil.com",
     * mais de um "@", espaços no meio, rótulos de domínio inválidos e partes locais
     * que não gerariam um @handle (ex.: "+++@...").
     */
    fun isAllowed(email: String, allowedDomain: String = BuildConfig.ALLOWED_EMAIL_DOMAIN): Boolean {
        val allowed = normalize(allowedDomain).removePrefix("@")
        if (allowed.isEmpty()) return false
        val e = normalize(email)
        val at = e.indexOf('@')
        if (at <= 0 || at != e.lastIndexOf('@')) return false

        val local = e.substring(0, at)
        if (local.length > MAX_LOCAL_PART || !LOCAL_PART.matches(local)) return false
        if (local.startsWith('.') || local.endsWith('.') || ".." in local) return false
        if (handleFrom(e).isEmpty()) return false

        val domain = e.substring(at + 1)
        if (domain.isEmpty() || domain.length > 253) return false
        if (domain.split('.').any { !DOMAIN_LABEL.matches(it) }) return false

        return domain == allowed || domain.endsWith(".$allowed")
    }

    /**
     * Identificador público: parte local do e-mail em minúsculas, sem caracteres fora de [a-z0-9._]
     * (até 64 caracteres). Precisa ser IDÊNTICO ao que o firestore.rules calcula:
     * `request.auth.token.email.lower().split('@')[0].replace('[^a-z0-9._]', '')`.
     * Vazio só para e-mails que [isAllowed] já recusa.
     */
    fun handleFrom(email: String): String =
        normalize(email).substringBefore('@').replace(HANDLE_INVALID, "")
}
