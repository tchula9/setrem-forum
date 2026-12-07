package br.com.setrem.forum.ui.thread

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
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
import br.com.setrem.forum.model.MAX_POST_LENGTH
import br.com.setrem.forum.model.Post
import br.com.setrem.forum.model.UserProfile
import br.com.setrem.forum.ui.components.Avatar
import br.com.setrem.forum.ui.components.CategoryTag
import br.com.setrem.forum.ui.components.CenteredMessage
import br.com.setrem.forum.ui.components.CharCounterRing
import br.com.setrem.forum.ui.components.LoadingBox
import br.com.setrem.forum.ui.components.PostActionsRow
import br.com.setrem.forum.ui.components.PostCallbacks
import br.com.setrem.forum.ui.components.PostItem
import br.com.setrem.forum.ui.components.PostMenuButton
import br.com.setrem.forum.ui.components.StatusBadge
import br.com.setrem.forum.ui.components.fullDateTime
import br.com.setrem.forum.ui.components.plural
import br.com.setrem.forum.ui.navigation.AppActions
import br.com.setrem.forum.ui.navigation.CollectMessages
import br.com.setrem.forum.ui.navigation.rememberPostCallbacks
import br.com.setrem.forum.ui.theme.ForumTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadScreen(postId: String, actions: AppActions) {
    val vm = viewModel { ThreadViewModel(postId, createSavedStateHandle()) }
    val state by vm.uiState.collectAsStateWithLifecycle()
    val interactions by vm.interactions.collectAsStateWithLifecycle()
    val me by vm.me.collectAsStateWithLifecycle()
    CollectMessages(vm.messages)

    val replyFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusReply: (Post) -> Unit = remember {
        {
            replyFocus.requestFocus()
            keyboard?.show()
        }
    }
    val callbacks = rememberPostCallbacks(vm, actions, openable = false, onReply = focusReply)

    LaunchedEffect(state.closed) {
        if (state.closed) {
            actions.showMessage("Pergunta excluída")
            actions.back()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Pergunta", modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = dropUnlessResumed { actions.back() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        bottomBar = {
            if (state.content is ThreadContent.Loaded) {
                ReplyBar(
                    me = me,
                    text = vm.draft,
                    onTextChange = vm::onDraftChange,
                    canSend = vm.canSend(),
                    sending = state.sending,
                    onSend = vm::sendReply,
                    focusRequester = replyFocus,
                )
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (val content = state.content) {
                ThreadContent.Loading -> LoadingBox()
                ThreadContent.Missing -> CenteredMessage(
                    title = "Esta pergunta não está mais disponível",
                    message = "Ela pode ter sido excluída pelo autor ou removida pela moderação.",
                    modifier = Modifier.padding(top = 48.dp),
                )
                is ThreadContent.Loaded -> ThreadList(
                    content = content,
                    myUid = interactions.myUid,
                    liked = interactions.liked,
                    saved = interactions.saved,
                    callbacks = callbacks,
                    onSetSolution = vm::setSolution,
                )
            }
        }
    }
}

@Composable
private fun ThreadList(
    content: ThreadContent.Loaded,
    myUid: String?,
    liked: Set<String>,
    saved: Set<String>,
    callbacks: PostCallbacks,
    onSetSolution: (String?) -> Unit,
) {
    val question = content.question
    val isAsker = myUid != null && myUid == question.authorId
    val divider = MaterialTheme.colorScheme.outlineVariant

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item(key = "question") {
            QuestionHeader(
                question = question,
                liked = question.id in liked,
                saved = question.id in saved,
                isMine = question.authorId == myUid,
                callbacks = callbacks,
            )
            HorizontalDivider(color = divider)
        }

        content.solution?.let { solution ->
            item(key = "solution-label") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ForumTheme.colors.successContainer)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = ForumTheme.colors.success,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Solução aceita",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = ForumTheme.colors.onSuccessContainer,
                        modifier = Modifier.semantics { heading() },
                    )
                }
            }
            item(key = solution.id) {
                PostItem(
                    post = solution,
                    liked = solution.id in liked,
                    saved = solution.id in saved,
                    isMine = solution.authorId == myUid,
                    callbacks = callbacks,
                    isSolution = true,
                    footer = if (isAsker) {
                        { SolutionToggle(isSolution = true, onClick = { onSetSolution(null) }) }
                    } else {
                        null
                    },
                    modifier = Modifier.animateItem(),
                )
                HorizontalDivider(color = divider, thickness = 6.dp)
            }
        }

        if (content.replies.isEmpty() && content.solution == null) {
            item(key = "no-replies") {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        Icons.Outlined.ChatBubbleOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        "Ainda sem respostas. Seja a primeira pessoa a ajudar!",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        items(content.replies, key = { it.id }) { reply ->
            PostItem(
                post = reply,
                liked = reply.id in liked,
                saved = reply.id in saved,
                isMine = reply.authorId == myUid,
                callbacks = callbacks,
                // Quem perguntou não marca a própria resposta como solução.
                footer = if (isAsker && reply.authorId != question.authorId) {
                    { SolutionToggle(isSolution = false, onClick = { onSetSolution(reply.id) }) }
                } else {
                    null
                },
                modifier = Modifier.animateItem(),
            )
            HorizontalDivider(color = divider)
        }
    }
}

/** A pergunta em destaque: texto maior, data completa e contadores em linha. */
@Composable
private fun QuestionHeader(
    question: Post,
    liked: Boolean,
    saved: Boolean,
    isMine: Boolean,
    callbacks: PostCallbacks,
) {
    Column(Modifier.padding(top = 8.dp)) {
        Box(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .padding(start = 10.dp, end = 52.dp)
                    .clickable(onClickLabel = "Abrir perfil de ${question.authorName}") {
                        callbacks.onAuthor(question.authorId)
                    }
                    .padding(vertical = 4.dp, horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(uid = question.authorId, name = question.authorName, size = 44.dp)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        question.authorName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOf("@${question.authorHandle}", question.authorCourse)
                            .filter { it.isNotBlank() }
                            .joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            PostMenuButton(
                post = question,
                isMine = isMine,
                callbacks = callbacks,
                modifier = Modifier.align(Alignment.TopEnd).padding(end = 4.dp),
            )
        }

        Column(Modifier.padding(horizontal = 16.dp)) {
            Row(
                modifier = Modifier.padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CategoryTag(Categories.label(question.category))
                if (question.isSolved) StatusBadge("Resolvido")
            }
            Text(
                question.text,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 26.sp),
                modifier = Modifier.padding(top = 10.dp),
            )
            Text(
                fullDateTime(question.createdAt),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 14.dp),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription = plural(question.replyCount, "resposta", "respostas") + ", " +
                            plural(question.likeCount, "marcação de útil", "marcações de útil")
                    },
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                InlineCount(question.replyCount, if (question.replyCount == 1) "Resposta" else "Respostas")
                InlineCount(question.likeCount, "Útil")
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            PostActionsRow(
                post = question,
                liked = liked,
                saved = saved,
                callbacks = callbacks,
                showCounts = false,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun InlineCount(count: Int, label: String) {
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)) {
                append(count.toString())
            }
            append(" ")
            append(label)
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SolutionToggle(isSolution: Boolean, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 8.dp),
        modifier = Modifier.padding(bottom = 2.dp).heightIn(min = 40.dp),
    ) {
        Icon(
            if (isSolution) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle,
            contentDescription = null,
            tint = if (isSolution) MaterialTheme.colorScheme.onSurfaceVariant else ForumTheme.colors.success,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            if (isSolution) "Desmarcar solução" else "Marcar como solução",
            color = if (isSolution) MaterialTheme.colorScheme.onSurfaceVariant else ForumTheme.colors.success,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

/** Barra fixa "Postar sua resposta": compacta, expande ao focar e acompanha o teclado. */
@Composable
private fun ReplyBar(
    me: UserProfile?,
    text: String,
    onTextChange: (String) -> Unit,
    canSend: Boolean,
    sending: Boolean,
    onSend: () -> Unit,
    focusRequester: FocusRequester,
) {
    var focused by remember { mutableStateOf(false) }
    val expanded = focused || text.isNotEmpty()
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                if (me != null) {
                    Avatar(uid = me.uid, name = me.name, size = 32.dp, modifier = Modifier.padding(bottom = 8.dp))
                    Spacer(Modifier.width(8.dp))
                }
                BasicTextField(
                    value = text,
                    onValueChange = onTextChange,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    maxLines = if (expanded) 6 else 1,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .onFocusChanged { focused = it.isFocused }
                        .semantics { contentDescription = "Postar sua resposta" },
                    decorationBox = { inner ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .background(
                                    MaterialTheme.colorScheme.surfaceContainerHigh,
                                    if (expanded) RoundedCornerShape(20.dp) else CircleShape,
                                )
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (text.isEmpty()) {
                                Text(
                                    "Postar sua resposta",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            inner()
                        }
                    },
                )
                if (expanded) {
                    CharCounterRing(
                        length = text.length,
                        max = MAX_POST_LENGTH,
                        modifier = Modifier.padding(start = 6.dp, bottom = 9.dp),
                    )
                }
                IconButton(
                    onClick = onSend,
                    enabled = canSend,
                    colors = IconButtonDefaults.iconButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
                ) {
                    if (sending) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Enviar resposta")
                    }
                }
            }
        }
    }
}
