package br.com.setrem.forum.data

import br.com.setrem.forum.model.UserProfile
import kotlinx.coroutines.flow.StateFlow

sealed interface AuthState {
    /** Ainda descobrindo se há sessão salva. */
    data object Loading : AuthState
    data object SignedOut : AuthState
    /** Conta criada, mas o e-mail institucional ainda não foi confirmado. */
    data class NeedsVerification(val email: String) : AuthState
    data class SignedIn(val user: UserProfile) : AuthState
}

/**
 * Contrato de autenticação. As falhas voltam como [Result.failure] com uma mensagem
 * em português pronta para exibir (exceção [ForumException]).
 */
interface AuthRepository {
    val state: StateFlow<AuthState>

    suspend fun signIn(email: String, password: String): Result<Unit>

    /** Cria a conta, grava o perfil e envia o e-mail de verificação. */
    suspend fun signUp(name: String, email: String, password: String, course: String): Result<Unit>

    suspend fun resendVerification(): Result<Unit>

    /** Recarrega o usuário; se o e-mail já foi confirmado, o estado passa a [AuthState.SignedIn]. */
    suspend fun refreshVerification(): Result<Boolean>

    suspend fun sendPasswordReset(email: String): Result<Unit>

    suspend fun updateProfile(name: String, course: String, bio: String): Result<Unit>

    fun signOut()
}

class ForumException(message: String, cause: Throwable? = null) : Exception(message, cause)
