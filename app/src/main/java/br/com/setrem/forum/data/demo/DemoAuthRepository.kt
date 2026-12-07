package br.com.setrem.forum.data.demo

import br.com.setrem.forum.BuildConfig
import br.com.setrem.forum.data.AuthRepository
import br.com.setrem.forum.data.AuthState
import br.com.setrem.forum.data.EmailPolicy
import br.com.setrem.forum.data.ForumErrors
import br.com.setrem.forum.data.ForumException
import br.com.setrem.forum.data.Validation
import br.com.setrem.forum.data.forumResult
import br.com.setrem.forum.model.UserProfile
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Autenticação simulada em memória, com as mesmas validações do modo Firebase.
 * Qualquer e-mail permitido com senha de 8+ caracteres entra; "Já verifiquei" confirma na hora.
 */
internal class DemoAuthRepository(
    private val db: DemoDatabase,
    private val allowedDomain: String = BuildConfig.ALLOWED_EMAIL_DOMAIN,
) : AuthRepository {

    private val _state = MutableStateFlow<AuthState>(AuthState.SignedOut)
    override val state: StateFlow<AuthState> = _state.asStateFlow()

    /** Conta com sessão aberta (mesmo antes de verificar). */
    @Volatile
    private var current: DemoDatabase.Account? = null

    private fun fail(message: String): Nothing = throw ForumException(message)

    private inline fun <T> demoResult(block: () -> T): Result<T> = forumResult(
        mapError = { it as? ForumException ?: ForumException(ForumErrors.GENERIC, it) },
        block = block,
    )

    /** uid estável por e-mail, para os posts salvos no aparelho sobreviverem entre execuções. */
    private fun uidFor(email: String) = "demo-" + Integer.toHexString(email.hashCode())

    /** Perfil guardado sem e-mail (como no Firestore); o e-mail só entra no estado do próprio usuário. */
    private fun profileFor(account: DemoDatabase.Account, name: String?, course: String?): UserProfile {
        db.users.value[account.uid]?.let { return it.copy(email = account.email) }
        val handle = EmailPolicy.handleFrom(account.email)
        val profile = UserProfile(
            uid = account.uid,
            name = (name ?: handle).take(Validation.MAX_NAME),
            handle = handle,
            email = "",
            course = Validation.courseOrDefault(course.orEmpty()),
            createdAt = System.currentTimeMillis(),
        )
        db.users.update { it + (profile.uid to profile) }
        return profile.copy(email = account.email)
    }

    private fun enter(account: DemoDatabase.Account) {
        current = account
        _state.value = if (account.verified) {
            AuthState.SignedIn(profileFor(account, null, null))
        } else {
            AuthState.NeedsVerification(account.email)
        }
    }

    override suspend fun signIn(email: String, password: String): Result<Unit> = demoResult {
        Validation.signInError(email, password, allowedDomain)?.let { fail(it) }
        if (password.length < Validation.MIN_PASSWORD) fail(ForumErrors.INVALID_CREDENTIALS)
        delay(NETWORK_DELAY_MS)
        val e = EmailPolicy.normalize(email)
        val existing = db.accounts.value[e]
        val account = when {
            existing == null -> DemoDatabase.Account(uidFor(e), e, password, verified = true)
                .also { acc -> db.accounts.update { it + (e to acc) } }
            existing.seed -> fail(ForumErrors.DEMO_SEED_ACCOUNT)
            existing.password != password -> fail(ForumErrors.INVALID_CREDENTIALS)
            else -> existing
        }
        enter(account)
    }

    override suspend fun signUp(name: String, email: String, password: String, course: String): Result<Unit> =
        demoResult {
            Validation.signUpError(name, email, password, allowedDomain)?.let { fail(it) }
            delay(NETWORK_DELAY_MS)
            val e = EmailPolicy.normalize(email)
            val existing = db.accounts.value[e]
            if (existing?.seed == true) fail(ForumErrors.DEMO_SEED_ACCOUNT)
            if (existing != null) fail(ForumErrors.EMAIL_IN_USE)
            val account = DemoDatabase.Account(uidFor(e), e, password, verified = false)
            db.accounts.update { it + (e to account) }
            profileFor(account, name.trim(), course)
            enter(account)
        }

    override suspend fun resendVerification(): Result<Unit> = demoResult {
        current ?: fail(ForumErrors.NOT_SIGNED_IN)
        delay(NETWORK_DELAY_MS)
    }

    override suspend fun refreshVerification(): Result<Boolean> = demoResult {
        val account = current ?: fail(ForumErrors.NOT_SIGNED_IN)
        delay(NETWORK_DELAY_MS)
        // Na demonstração não há e-mail de verdade: confirmar é imediato.
        val verified = account.copy(verified = true)
        db.accounts.update { it + (verified.email to verified) }
        enter(verified)
        true
    }

    override suspend fun sendPasswordReset(email: String): Result<Unit> = demoResult {
        if (!EmailPolicy.isAllowed(email, allowedDomain)) fail(ForumErrors.domainNotAllowed(allowedDomain))
        delay(NETWORK_DELAY_MS)
    }

    override suspend fun updateProfile(name: String, course: String, bio: String): Result<Unit> = demoResult {
        val signedIn = _state.value as? AuthState.SignedIn ?: fail(ForumErrors.NOT_SIGNED_IN)
        Validation.profileError(name, course, bio)?.let { fail(it) }
        val updated = signedIn.user.copy(
            name = name.trim(),
            course = Validation.courseOrDefault(course),
            bio = bio.trim(),
        )
        db.users.update { it + (updated.uid to updated.copy(email = "")) }
        _state.value = AuthState.SignedIn(updated)
    }

    override fun signOut() {
        current = null
        _state.value = AuthState.SignedOut
    }

    private companion object {
        const val NETWORK_DELAY_MS = 400L
    }
}
