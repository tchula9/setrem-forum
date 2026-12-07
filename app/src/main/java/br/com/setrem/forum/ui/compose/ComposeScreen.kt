package br.com.setrem.forum.ui.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import br.com.setrem.forum.model.Categories
import br.com.setrem.forum.ui.components.Avatar
import br.com.setrem.forum.ui.components.CharCounterRing
import br.com.setrem.forum.ui.components.categoryIcon
import br.com.setrem.forum.ui.navigation.AppActions

/** Tela cheia de composição: nova pergunta (parentId nulo) ou resposta. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposeScreen(parentId: String?, actions: AppActions) {
    val vm = viewModel { ComposeViewModel(parentId, createSavedStateHandle()) }
    val state by vm.uiState.collectAsStateWithLifecycle()
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }
    LaunchedEffect(state.publishedId) {
        if (state.publishedId != null) {
            keyboard?.hide()
            actions.showMessage(if (state.isReply) "Resposta publicada" else "Pergunta publicada")
            if (!state.isReply) actions.requestFeedTop()
            actions.back()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    TextButton(onClick = dropUnlessResumed { actions.back() }, modifier = Modifier.padding(start = 4.dp)) {
                        Text("Cancelar", color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp)
                    }
                },
                actions = {
                    val enabled = vm.canSubmit()
                    Button(
                        onClick = vm::submit,
                        enabled = enabled || state.sending,
                        shape = CircleShape,
                        modifier = Modifier.padding(end = 12.dp).heightIn(min = 40.dp),
                    ) {
                        if (state.sending) {
                            CircularProgressIndicator(
                                Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Text(if (state.isReply) "Responder" else "Publicar")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!state.isReply) {
                            CategoryPicker(selected = vm.category, onSelect = vm::onCategoryChange)
                        }
                        Spacer(Modifier.weight(1f))
                        CharCounterRing(length = vm.text.length)
                    }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            val parent = state.parent
            if (state.isReply && parent != null) {
                Column(Modifier.padding(start = 72.dp, end = 16.dp, top = 4.dp, bottom = 4.dp)) {
                    Text(
                        parent.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        buildAnnotatedString {
                            append("Respondendo a ")
                            withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                                append("@${parent.authorHandle}")
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp)) {
                val me = state.me
                if (me != null) {
                    Avatar(uid = me.uid, name = me.name, size = 40.dp, modifier = Modifier.padding(top = 10.dp))
                }
                TextField(
                    value = vm.text,
                    onValueChange = vm::onTextChange,
                    placeholder = {
                        Text(
                            if (state.isReply) "Escreva sua resposta" else "Qual é a sua dúvida?",
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 19.sp),
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 19.sp, lineHeight = 26.sp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,
                        errorContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        errorIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 160.dp)
                        .focusRequester(focusRequester),
                )
            }
            state.error?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 72.dp, end = 16.dp, top = 8.dp),
                )
            }
            if (!state.isReply && vm.category == null && vm.text.isNotBlank()) {
                Text(
                    "Escolha uma categoria para publicar.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(start = 72.dp, end = 16.dp, top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun CategoryPicker(selected: String?, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(
            onClick = { open = true },
            shape = CircleShape,
            modifier = Modifier.heightIn(min = 40.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 12.dp, end = 6.dp),
        ) {
            if (selected != null) {
                Icon(categoryIcon(selected), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(
                if (selected == null) "Escolher categoria" else Categories.label(selected),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Categories.all.forEach { cat ->
                DropdownMenuItem(
                    text = { Text(cat.label) },
                    leadingIcon = { Icon(categoryIcon(cat.id), contentDescription = null) },
                    onClick = {
                        onSelect(cat.id)
                        open = false
                    },
                )
            }
        }
    }
}
