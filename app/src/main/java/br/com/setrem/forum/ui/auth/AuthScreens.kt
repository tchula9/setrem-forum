package br.com.setrem.forum.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection

import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.text.style.TextAlign
import br.com.setrem.forum.BuildConfig
import br.com.setrem.forum.data.ServiceLocator
import br.com.setrem.forum.data.Validation
import br.com.setrem.forum.ui.components.BrandMark
import br.com.setrem.forum.ui.components.CourseField
import br.com.setrem.forum.ui.theme.ForumTheme

private val DOMAIN = BuildConfig.ALLOWED_EMAIL_DOMAIN

/** Alterna entre Entrar e Criar conta. */
@Composable
fun AuthFlow() {
    var signingUp by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = signingUp) { signingUp = false }
    AnimatedContent(
        targetState = signingUp,
        transitionSpec = {
            if (targetState) {
                (slideInHorizontally { it / 3 } + fadeIn()) togetherWith fadeOut()
            } else {
                fadeIn() togetherWith (slideOutHorizontally { it / 3 } + fadeOut())
            }
        },
        label = "auth",
    ) { up ->
        if (up) SignUpScreen(onBack = { signingUp = false }) else LoginScreen(onCreateAccount = { signingUp = true })
    }
}

// ---------------------------------------------------------------- Login

@Composable
fun LoginScreen(onCreateAccount: () -> Unit) {
    val vm = viewModel { LoginViewModel() }
    val state by vm.uiState.collectAsStateWithLifecycle()
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var showReset by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current

    AuthScaffold {
        BrandMark(size = 52.dp)
        Spacer(Modifier.height(28.dp))
        Text(
            "Dúvidas da SETREM, respondidas pela comunidade.",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Entre com seu e-mail institucional para perguntar, responder e ajudar colegas.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(28.dp))

        EmailField(
            value = email,
            onValueChange = {
                email = it
                vm.clearError()
            },
            imeAction = ImeAction.Next,
            onImeAction = { focus.moveFocus(FocusDirection.Down) },
        )
        Spacer(Modifier.height(12.dp))
        PasswordField(
            value = password,
            onValueChange = {
                password = it
                vm.clearError()
            },
            label = "Senha",
            imeAction = ImeAction.Done,
            onImeAction = {
                focus.clearFocus()
                vm.signIn(email, password)
            },
        )
        ErrorText(state.error)
        Spacer(Modifier.height(20.dp))
        PrimaryPillButton(
            text = "Entrar",
            loading = state.loading,
            enabled = !state.loading,
            onClick = {
                focus.clearFocus()
                vm.signIn(email, password)
            },
        )
        Spacer(Modifier.height(4.dp))
        TextButton(
            onClick = {
                vm.clearReset()
                showReset = true
            },
            modifier = Modifier.align(Alignment.CenterHorizontally).height(48.dp),
        ) { Text("Esqueci minha senha") }

        OrDivider()

        OutlinedButton(
            onClick = onCreateAccount,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text("Criar conta", style = MaterialTheme.typography.labelLarge) }
        Spacer(Modifier.height(16.dp))
        Text(
            "Somente e-mails @$DOMAIN podem participar.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        if (ServiceLocator.isDemoMode) {
            Spacer(Modifier.height(6.dp))
            Text(
                "Demonstração: entre com qualquer e-mail @$DOMAIN e uma senha de 8 ou mais caracteres.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showReset) {
        ResetPasswordDialog(
            initialEmail = email,
            sending = state.resetSending,
            sentTo = state.resetSentTo,
            error = state.resetError,
            onSend = vm::sendReset,
            onDismiss = {
                showReset = false
                vm.clearReset()
            },
        )
    }
}

@Composable
private fun ResetPasswordDialog(
    initialEmail: String,
    sending: Boolean,
    sentTo: String?,
    error: String?,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var email by rememberSaveable { mutableStateOf(initialEmail) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (sentTo != null) "Confira seu e-mail" else "Redefinir senha") },
        text = {
            if (sentTo != null) {
                Text(
                    buildAnnotatedString {
                        append("Enviamos um link para redefinir a senha para ")
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(sentTo) }
                        append(". Siga as instruções e depois volte para entrar.")
                    },
                )
            } else {
                Column {
                    Text(
                        "Informe o e-mail institucional da sua conta. Você vai receber um link para criar uma nova senha.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(16.dp))
                    EmailField(
                        value = email,
                        onValueChange = { email = it },
                        imeAction = ImeAction.Send,
                        onImeAction = { onSend(email) },
                    )
                    ErrorText(error)
                }
            }
        },
        confirmButton = {
            if (sentTo != null) {
                TextButton(onClick = onDismiss) { Text("OK") }
            } else {
                TextButton(onClick = { onSend(email) }, enabled = !sending) {
                    if (sending) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Enviar link")
                    }
                }
            }
        },
        dismissButton = if (sentTo == null) {
            { TextButton(onClick = onDismiss) { Text("Cancelar") } }
        } else {
            null
        },
    )
}

// ---------------------------------------------------------------- Cadastro

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignUpScreen(onBack: () -> Unit) {
    val vm = viewModel { SignUpViewModel() }
    val state by vm.uiState.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf("") }
    var course by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current

    val passwordShort = password.isNotEmpty() && password.length < 8
    val mismatch = confirm.isNotEmpty() && confirm != password
    val valid = name.isNotBlank() && email.contains('@') && password.length >= 8 &&
        confirm == password && course.isNotBlank()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Criar conta") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar para entrar")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        FormColumn(Modifier.padding(padding)) {
            Text(
                "Faça parte do fórum da SETREM",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Depois do cadastro, enviaremos um link de confirmação para o seu e-mail institucional.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it.take(Validation.MAX_NAME)
                    vm.clearError()
                },
                label = { Text("Nome completo") },
                leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            EmailField(
                value = email,
                onValueChange = {
                    email = it
                    vm.clearError()
                },
                imeAction = ImeAction.Next,
                onImeAction = { focus.moveFocus(FocusDirection.Down) },
                supporting = "Use seu e-mail @$DOMAIN",
            )
            Spacer(Modifier.height(12.dp))
            PasswordField(
                value = password,
                onValueChange = {
                    password = it
                    vm.clearError()
                },
                label = "Senha",
                imeAction = ImeAction.Next,
                onImeAction = { focus.moveFocus(FocusDirection.Down) },
                supporting = "Mínimo de 8 caracteres",
                isError = passwordShort,
            )
            Spacer(Modifier.height(12.dp))
            PasswordField(
                value = confirm,
                onValueChange = {
                    confirm = it
                    vm.clearError()
                },
                label = "Confirmar senha",
                imeAction = ImeAction.Done,
                onImeAction = { focus.clearFocus() },
                supporting = if (mismatch) "As senhas não conferem" else null,
                isError = mismatch,
            )
            Spacer(Modifier.height(12.dp))
            CourseField(
                course = course,
                onCourseChange = {
                    course = it
                    vm.clearError()
                },
                modifier = Modifier.fillMaxWidth(),
            )
            ErrorText(state.error)
            if (state.emailInUse) {
                Text(
                    "Se você não criou essa conta, use 'Esqueci minha senha' para recuperá-la.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 26.dp, top = 4.dp),
                )
            }
            Spacer(Modifier.height(24.dp))
            PrimaryPillButton(
                text = "Criar conta",
                loading = state.loading,
                enabled = valid && !state.loading,
                onClick = {
                    focus.clearFocus()
                    vm.signUp(name, email, password, course)
                },
            )
            Spacer(Modifier.height(12.dp))
            TextButton(
                onClick = onBack,
                modifier = Modifier.align(Alignment.CenterHorizontally).height(48.dp),
            ) { Text("Já tenho conta — entrar") }
        }
    }
}

// ---------------------------------------------------------------- Verificação

@Composable
fun VerifyEmailScreen(email: String) {
    val vm = viewModel { VerifyEmailViewModel() }
    // O ViewModel vive na Activity: zera mensagens e espera ao sair da tela ou trocar de conta.
    DisposableEffect(email) {
        onDispose { vm.reset() }
    }
    val state by vm.uiState.collectAsStateWithLifecycle()

    AuthScaffold {
        Box(
            Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.MarkEmailUnread,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(34.dp),
            )
        }
        Spacer(Modifier.height(24.dp))
        Text(
            "Confirme seu e-mail",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(10.dp))
        Text(
            buildAnnotatedString {
                append("Enviamos um link de confirmação para ")
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)) {
                    append(email)
                }
                append(". Abra o link e depois toque em \"Já confirmei\".")
            },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Não chegou? Confira a caixa de spam ou peça um novo envio.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        val msg = state.message
        if (msg != null) {
            Spacer(Modifier.height(16.dp))
            if (state.isError) {
                ErrorText(msg)
            } else {
                Text(
                    msg,
                    color = ForumTheme.colors.success,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }

        Spacer(Modifier.height(28.dp))
        PrimaryPillButton(
            text = "Já confirmei",
            loading = state.checking,
            enabled = !state.checking,
            onClick = vm::checkVerified,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = vm::resend,
            enabled = !state.resending && state.resendCooldown == 0,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            if (state.resending) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Text(
                    if (state.resendCooldown > 0) "Reenviar em ${state.resendCooldown} s" else "Reenviar e-mail",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        TextButton(
            onClick = vm::signOut,
            modifier = Modifier.align(Alignment.CenterHorizontally).height(48.dp),
        ) { Text("Sair e usar outra conta") }
    }
}

// ---------------------------------------------------------------- Peças compartilhadas

@Composable
private fun AuthScaffold(content: @Composable ColumnScope.() -> Unit) {
    Scaffold { padding ->
        FormColumn(Modifier.padding(padding).padding(top = 32.dp), content = content)
    }
}

@Composable
private fun FormColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            content = content,
        )
    }
}

@Composable
private fun EmailField(
    value: String,
    onValueChange: (String) -> Unit,
    imeAction: ImeAction,
    onImeAction: () -> Unit,
    supporting: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.trim()) },
        label = { Text("E-mail institucional") },
        placeholder = { Text("nome@$DOMAIN") },
        leadingIcon = { Icon(Icons.Outlined.Mail, contentDescription = null) },
        supportingText = supporting?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = imeAction),
        keyboardActions = KeyboardActions(onAny = { onImeAction() }),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    imeAction: ImeAction,
    onImeAction: () -> Unit,
    supporting: String? = null,
    isError: Boolean = false,
) {
    var visible by rememberSaveable { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (visible) "Ocultar senha" else "Mostrar senha",
                )
            }
        },
        supportingText = supporting?.let { { Text(it) } },
        isError = isError,
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
        keyboardActions = KeyboardActions(onAny = { onImeAction() }),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ErrorText(error: String?) {
    if (error == null) return
    Row(
        modifier = Modifier
            .padding(top = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Assertive },
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            Icons.Outlined.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun PrimaryPillButton(
    text: String,
    loading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Durante o carregamento o botão segue "ativo" (cor cheia) para o indicador ficar visível.
    Button(
        onClick = { if (!loading) onClick() },
        enabled = enabled || loading,
        shape = CircleShape,
        modifier = modifier.fillMaxWidth().height(52.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.5.dp,
                color = MaterialTheme.colorScheme.onPrimary,
            )
        } else {
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun OrDivider() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HorizontalDivider(Modifier.weight(1f))
        Text("ou", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        HorizontalDivider(Modifier.weight(1f))
    }
}
