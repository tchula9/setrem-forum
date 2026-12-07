package br.com.setrem.forum.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.setrem.forum.data.AuthRepository
import br.com.setrem.forum.data.ForumErrors
import br.com.setrem.forum.data.ServiceLocator
import br.com.setrem.forum.ui.common.userMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUiState(
    val loading: Boolean = false,
    val error: String? = null,
    val resetSending: Boolean = false,
    val resetSentTo: String? = null,
    val resetError: String? = null,
)

class LoginViewModel(
    private val auth: AuthRepository = ServiceLocator.auth,
) : ViewModel() {
    private val _state = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _state.asStateFlow()

    fun signIn(email: String, password: String) {
        if (_state.value.loading) return
        if (email.isBlank() || password.isBlank()) {
            _state.update { it.copy(error = "Informe e-mail e senha.") }
            return
        }
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val result = auth.signIn(email.trim(), password)
            _state.update { it.copy(loading = false, error = result.exceptionOrNull()?.userMessage()) }
        }
    }

    fun sendReset(email: String) {
        if (_state.value.resetSending) return
        if (email.isBlank()) {
            _state.update { it.copy(resetError = "Informe seu e-mail institucional.") }
            return
        }
        _state.update { it.copy(resetSending = true, resetError = null) }
        viewModelScope.launch {
            val result = auth.sendPasswordReset(email.trim())
            _state.update {
                it.copy(
                    resetSending = false,
                    resetSentTo = if (result.isSuccess) email.trim() else null,
                    resetError = result.exceptionOrNull()?.userMessage(),
                )
            }
        }
    }

    fun clearReset() = _state.update { it.copy(resetSentTo = null, resetError = null, resetSending = false) }

    fun clearError() {
        if (_state.value.error != null) _state.update { it.copy(error = null) }
    }
}

data class SignUpUiState(
    val loading: Boolean = false,
    val error: String? = null,
) {
    /** E-mail já cadastrado: a tela sugere recuperar a senha. */
    val emailInUse: Boolean get() = error == ForumErrors.EMAIL_IN_USE
}

class SignUpViewModel(
    private val auth: AuthRepository = ServiceLocator.auth,
) : ViewModel() {
    private val _state = MutableStateFlow(SignUpUiState())
    val uiState: StateFlow<SignUpUiState> = _state.asStateFlow()

    fun signUp(name: String, email: String, password: String, course: String) {
        if (_state.value.loading) return
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val result = auth.signUp(name.trim(), email.trim(), password, course)
            _state.update { it.copy(loading = false, error = result.exceptionOrNull()?.userMessage()) }
        }
    }

    /** Chamado ao editar qualquer campo: o erro antigo deixa de valer. */
    fun clearError() {
        if (_state.value.error != null) _state.update { it.copy(error = null) }
    }
}

data class VerifyUiState(
    val checking: Boolean = false,
    val resending: Boolean = false,
    /** Segundos até poder reenviar de novo (evita disparos repetidos). */
    val resendCooldown: Int = 0,
    val message: String? = null,
    val isError: Boolean = false,
)

class VerifyEmailViewModel(
    private val auth: AuthRepository = ServiceLocator.auth,
) : ViewModel() {
    private val _state = MutableStateFlow(VerifyUiState())
    val uiState: StateFlow<VerifyUiState> = _state.asStateFlow()
    private var cooldownJob: Job? = null

    fun checkVerified() {
        if (_state.value.checking) return
        _state.update { it.copy(checking = true, message = null) }
        viewModelScope.launch {
            val result = auth.refreshVerification()
            _state.update {
                when {
                    result.isFailure -> it.copy(
                        checking = false,
                        isError = true,
                        message = result.exceptionOrNull()?.userMessage(),
                    )
                    result.getOrNull() == true -> it.copy(checking = false, message = null)
                    else -> it.copy(
                        checking = false,
                        isError = true,
                        message = "Ainda não identificamos a confirmação. Abra o link do e-mail e tente de novo.",
                    )
                }
            }
        }
    }

    fun resend() {
        val current = _state.value
        if (current.resending || current.resendCooldown > 0) return
        _state.update { it.copy(resending = true, message = null) }
        viewModelScope.launch {
            val result = auth.resendVerification()
            _state.update {
                it.copy(
                    resending = false,
                    isError = result.isFailure,
                    message = if (result.isSuccess) {
                        "E-mail reenviado. Confira também a caixa de spam."
                    } else {
                        result.exceptionOrNull()?.userMessage()
                    },
                )
            }
            if (result.isSuccess) startCooldown()
        }
    }

    private fun startCooldown() {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            for (s in 30 downTo 1) {
                _state.update { it.copy(resendCooldown = s) }
                delay(1_000)
            }
            _state.update { it.copy(resendCooldown = 0) }
        }
    }

    /** Limpa mensagens e espera de reenvio (ao sair da tela ou trocar de conta). */
    fun reset() {
        cooldownJob?.cancel()
        cooldownJob = null
        _state.value = VerifyUiState()
    }

    fun signOut() {
        reset()
        auth.signOut()
    }
}
