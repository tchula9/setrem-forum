package br.com.setrem.forum.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.setrem.forum.model.Categories
import br.com.setrem.forum.model.Post
import br.com.setrem.forum.ui.theme.ForumTheme

/** Ações de um post. Lambdas nulas escondem o comportamento correspondente. */
@Immutable
class PostCallbacks(
    val onOpen: ((Post) -> Unit)? = null,
    val onAuthor: (String) -> Unit = {},
    val onReply: (Post) -> Unit = {},
    val onLike: (Post) -> Unit = {},
    val onSave: (Post) -> Unit = {},
    val onReport: (Post, String) -> Unit = { _, _ -> },
    val onDelete: (Post) -> Unit = {},
)

/**
 * Item de feed denso, no padrão de rede social: avatar, nome em negrito, @usuário · curso · tempo,
 * selos, texto e a fileira de ações com contadores. Sem cartão: separado por divisórias finas.
 */
@Composable
fun PostItem(
    post: Post,
    liked: Boolean,
    saved: Boolean,
    isMine: Boolean,
    callbacks: PostCallbacks,
    modifier: Modifier = Modifier,
    showCategory: Boolean = true,
    isSolution: Boolean = false,
    footer: (@Composable () -> Unit)? = null,
) {
    val now = LocalNow.current
    val open = callbacks.onOpen
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (open != null) {
                    Modifier.clickable(onClickLabel = "Abrir conversa") { open(post) }
                } else {
                    Modifier
                },
            ),
    ) {
        Row(Modifier.padding(start = 10.dp, end = 12.dp, top = 8.dp)) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClickLabel = "Abrir perfil de ${post.authorName}") {
                        callbacks.onAuthor(post.authorId)
                    }
                    .semantics { contentDescription = "Perfil de ${post.authorName}" },
                contentAlignment = Alignment.Center,
            ) {
                Avatar(uid = post.authorId, name = post.authorName, size = 40.dp)
            }
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f).padding(top = 4.dp)) {
                PostHeader(post = post, now = now, modifier = Modifier.padding(end = 36.dp))
                PostBadges(post = post, showCategory = showCategory, isSolution = isSolution)
                Text(
                    text = post.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 3.dp),
                )
                PostActionsRow(
                    post = post,
                    liked = liked,
                    saved = saved,
                    callbacks = callbacks,
                    modifier = Modifier.offset(x = (-10).dp),
                )
                footer?.invoke()
                Spacer(Modifier.height(4.dp))
            }
        }
        PostOverflowMenu(
            post = post,
            isMine = isMine,
            callbacks = callbacks,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 2.dp),
        )
    }
}

@Composable
private fun PostHeader(post: Post, now: Long, modifier: Modifier = Modifier) {
    val handleAndCourse = listOf("@${post.authorHandle}", post.authorCourse)
        .filter { it.isNotBlank() && it != "@" }
        .joinToString(" · ")
    AuthorLine(
        name = post.authorName,
        handleAndCourse = handleAndCourse,
        time = relativeTime(post.createdAt, now),
        modifier = modifier.clearAndSetSemantics {
            contentDescription = "${post.authorName}, @${post.authorHandle}, ${post.authorCourse}, " +
                relativeTimeSpoken(post.createdAt, now)
        },
    )
}

/**
 * Linha "Nome @usuário · curso · tempo" com prioridade de espaço: o tempo nunca encolhe;
 * "@usuário · curso" encolhe primeiro (o curso some antes do usuário, pelas reticências no fim);
 * o nome só encolhe depois, e sempre fica com pelo menos [NAME_MIN_SHARE] da largura.
 */
@Composable
fun AuthorLine(
    name: String,
    handleAndCourse: String,
    time: String?,
    modifier: Modifier = Modifier,
) {
    val metaStyle = MaterialTheme.typography.bodyMedium
    val metaColor = MaterialTheme.colorScheme.onSurfaceVariant
    Layout(
        modifier = modifier,
        content = {
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = handleAndCourse,
                style = metaStyle,
                color = metaColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (time.isNullOrBlank()) "" else " · $time",
                style = metaStyle,
                color = metaColor,
                maxLines = 1,
                softWrap = false,
            )
        },
    ) { measurables, constraints ->
        val (nameM, metaM, timeM) = measurables
        val gap = 4.dp.roundToPx()
        val loose = constraints.copy(minWidth = 0)
        val timeP = timeM.measure(loose.copy(maxWidth = Constraints.Infinity))
        val total = if (constraints.hasBoundedWidth) constraints.maxWidth else Int.MAX_VALUE / 2
        val available = (total - timeP.width).coerceAtLeast(0)
        val nameWanted = nameM.maxIntrinsicWidth(constraints.maxHeight)
        val metaWanted = if (handleAndCourse.isEmpty()) 0 else metaM.maxIntrinsicWidth(constraints.maxHeight) + gap
        val nameWidth = when {
            nameWanted + metaWanted <= available -> nameWanted
            else -> minOf(nameWanted, maxOf((available * NAME_MIN_SHARE).toInt(), available - metaWanted))
        }
        val nameP = nameM.measure(loose.copy(maxWidth = nameWidth.coerceIn(0, available)))
        val metaRoom = (available - nameP.width - gap).coerceAtLeast(0)
        val metaP = metaM.measure(loose.copy(maxWidth = metaRoom))
        val placeables = listOf(nameP, metaP, timeP)
        val baseline = placeables.maxOf { it[FirstBaseline].takeIf { b -> b != AlignmentLine.Unspecified } ?: 0 }
        val height = placeables.maxOf { p ->
            val b = p[FirstBaseline].takeIf { it != AlignmentLine.Unspecified } ?: 0
            p.height + (baseline - b)
        }
        val width = nameP.width + (if (metaP.width > 0) gap + metaP.width else 0) + timeP.width
        layout(width.coerceAtMost(total), height) {
            var x = 0
            placeables.forEachIndexed { i, p ->
                if (i == 1 && p.width == 0) return@forEachIndexed
                if (i == 1) x += gap
                val b = p[FirstBaseline].takeIf { it != AlignmentLine.Unspecified } ?: 0
                p.place(x, baseline - b)
                x += p.width
            }
        }
    }
}

private const val NAME_MIN_SHARE = 0.45f

@Composable
private fun PostBadges(post: Post, showCategory: Boolean, isSolution: Boolean) {
    val showCat = showCategory && post.isQuestion
    val showSolved = post.isQuestion && post.isSolved
    if (!showCat && !showSolved && !isSolution) return
    Row(
        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showCat) CategoryTag(Categories.label(post.category))
        if (showSolved) StatusBadge("Resolvido")
        if (isSolution) StatusBadge("Solução")
    }
}

@Composable
fun CategoryTag(label: String, modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
        )
    }
}

/** Selo verde de "Resolvido"/"Solução". */
@Composable
fun StatusBadge(label: String, modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = ForumTheme.colors.successContainer,
        contentColor = ForumTheme.colors.onSuccessContainer,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(start = 5.dp, end = 9.dp, top = 3.dp, bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = ForumTheme.colors.success,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
    }
}

/** Fileira de ações: Responder · Útil · Salvar · Compartilhar. */
@Composable
fun PostActionsRow(
    post: Post,
    liked: Boolean,
    saved: Boolean,
    callbacks: PostCallbacks,
    modifier: Modifier = Modifier,
    showCounts: Boolean = true,
) {
    val context = LocalContext.current
    Row(
        modifier = modifier.fillMaxWidth().padding(end = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PostAction(
            icon = Icons.Outlined.ChatBubbleOutline,
            label = "Responder",
            count = if (showCounts && post.isQuestion) post.replyCount else 0,
            countLabel = { n -> plural(n, "resposta", "respostas") },
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            onClick = { callbacks.onReply(post) },
        )
        PostAction(
            icon = if (liked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
            label = "Útil",
            count = if (showCounts) post.likeCount else 0,
            countLabel = { n -> plural(n, "marcação de útil", "marcações de útil") },
            tint = if (liked) ForumTheme.colors.like else MaterialTheme.colorScheme.onSurfaceVariant,
            active = liked,
            stateLabel = if (liked) "marcado como útil" else "não marcado",
            onClick = { callbacks.onLike(post) },
        )
        PostAction(
            icon = if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
            label = "Salvar",
            count = 0,
            countLabel = { "" },
            tint = if (saved) ForumTheme.colors.saved else MaterialTheme.colorScheme.onSurfaceVariant,
            active = saved,
            stateLabel = if (saved) "salvo" else "não salvo",
            onClick = { callbacks.onSave(post) },
        )
        PostAction(
            icon = Icons.Outlined.Share,
            label = "Compartilhar",
            count = 0,
            countLabel = { "" },
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            onClick = { sharePost(context, post) },
        )
    }
}

@Composable
private fun PostAction(
    icon: ImageVector,
    label: String,
    count: Int,
    countLabel: (Int) -> String,
    tint: Color,
    onClick: () -> Unit,
    active: Boolean = false,
    stateLabel: String? = null,
) {
    // Pequeno "pulo" do ícone ao ativar, como feedback imediato do toque.
    val scale = remember { Animatable(1f) }
    var previous by remember { mutableStateOf(active) }
    LaunchedEffect(active) {
        if (active && !previous) {
            scale.animateTo(1.3f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh))
            scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
        }
        previous = active
    }
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                role = Role.Button
                contentDescription = if (count > 0) "$label, ${countLabel(count)}" else label
                if (stateLabel != null) stateDescription = stateLabel
            }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(19.dp).scale(scale.value),
        )
        val text = compactCount(count)
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = tint,
            modifier = Modifier.padding(start = if (text.isEmpty()) 0.dp else 5.dp),
        )
    }
}

@Composable
private fun PostOverflowMenu(
    post: Post,
    isMine: Boolean,
    callbacks: PostCallbacks,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var showReport by rememberSaveable { mutableStateOf(false) }
    var showDelete by rememberSaveable { mutableStateOf(false) }

    Box(modifier) {
        IconButton(onClick = { menuOpen = true }) {
            Icon(
                Icons.Filled.MoreHoriz,
                contentDescription = "Mais opções",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            if (isMine) {
                DropdownMenuItem(
                    text = { Text("Excluir", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = {
                        Icon(Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    },
                    onClick = {
                        menuOpen = false
                        showDelete = true
                    },
                )
            } else {
                DropdownMenuItem(
                    text = { Text("Denunciar") },
                    leadingIcon = { Icon(Icons.Outlined.Flag, contentDescription = null) },
                    onClick = {
                        menuOpen = false
                        showReport = true
                    },
                )
            }
        }
    }

    if (showReport) {
        ReportDialog(
            onDismiss = { showReport = false },
            onConfirm = { reason ->
                showReport = false
                callbacks.onReport(post, reason)
            },
        )
    }
    if (showDelete) {
        DeleteConfirmDialog(
            isQuestion = post.isQuestion,
            onDismiss = { showDelete = false },
            onConfirm = {
                showDelete = false
                callbacks.onDelete(post)
            },
        )
    }
}

/** Menu ⋯ reutilizável (ex.: pergunta em destaque no fio). */
@Composable
fun PostMenuButton(
    post: Post,
    isMine: Boolean,
    callbacks: PostCallbacks,
    modifier: Modifier = Modifier,
) = PostOverflowMenu(post, isMine, callbacks, modifier)
