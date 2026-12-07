package br.com.setrem.forum.ui.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import br.com.setrem.forum.model.AppNotification
import br.com.setrem.forum.model.NotificationType
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import br.com.setrem.forum.data.ForumRepository
import br.com.setrem.forum.data.ServiceLocator
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import br.com.setrem.forum.ui.components.Avatar
import br.com.setrem.forum.ui.components.EmptyState
import br.com.setrem.forum.ui.components.LoadingBox
import br.com.setrem.forum.ui.components.LocalNow
import br.com.setrem.forum.ui.components.relativeTime
import br.com.setrem.forum.ui.components.relativeTimeSpoken
import br.com.setrem.forum.ui.navigation.AppActions
import br.com.setrem.forum.ui.theme.ForumTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NotificationsUiState(
    val loading: Boolean = true,
    val items: List<AppNotification> = emptyList(),
    /** Não lidas durante esta exibição da tela: seguem destacadas mesmo depois de marcadas. */
    val highlighted: Set<String> = emptySet(),
)

class NotificationsViewModel(
    private val forum: ForumRepository = ServiceLocator.forum,
) : ViewModel() {
    private val highlighted = MutableStateFlow<Set<String>>(emptySet())

    private val list: StateFlow<List<AppNotification>?> = forum.notifications()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val uiState: StateFlow<NotificationsUiState> = combine(list, highlighted) { items, h ->
        NotificationsUiState(loading = items == null, items = items.orEmpty(), highlighted = h)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotificationsUiState())

    private var watcher: Job? = null

    /**
     * Chamado sempre que a tela fica visível. Recalcula o destaque desta exibição e, enquanto
     * ela estiver aberta, marca como lidas as notificações não lidas que existirem ou chegarem.
     */
    fun onShown() {
        highlighted.value = emptySet()
        watcher?.cancel()
        watcher = viewModelScope.launch {
            list.filterNotNull().collect { items ->
                val unread = items.filter { !it.read }.map { it.id }
                if (unread.isNotEmpty()) {
                    highlighted.update { it + unread }
                    forum.markNotificationsRead()
                }
            }
        }
    }

    fun onHidden() {
        watcher?.cancel()
        watcher = null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(actions: AppActions) {
    val vm = viewModel { NotificationsViewModel() }
    val state by vm.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(vm) {
        vm.onShown()
        onPauseOrDispose { vm.onHidden() }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text("Notificações", modifier = Modifier.semantics { heading() }) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when {
                state.loading -> LoadingBox()
                state.items.isEmpty() -> EmptyState(
                    icon = Icons.Outlined.Notifications,
                    title = "Nada por aqui ainda",
                    message = "Quando alguém responder suas perguntas, marcar algo seu como útil ou escolher sua resposta como solução, você fica sabendo aqui.",
                )
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(state.items, key = { it.id }) { n ->
                        NotificationRow(
                            notification = n,
                            unread = n.id in state.highlighted || !n.read,
                            onClick = { if (n.rootId.isNotBlank()) actions.openThread(n.rootId) },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationRow(notification: AppNotification, unread: Boolean, onClick: () -> Unit) {
    val now = LocalNow.current
    val (icon, tint, action) = when (notification.type) {
        NotificationType.REPLY -> Triple(Icons.Filled.ChatBubble, MaterialTheme.colorScheme.primary, "respondeu sua pergunta")
        NotificationType.LIKE -> Triple(Icons.Filled.ThumbUp, ForumTheme.colors.like, "marcou sua publicação como útil")
        NotificationType.SOLUTION -> Triple(Icons.Filled.CheckCircle, ForumTheme.colors.success, "escolheu sua resposta como solução")
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (unread) ForumTheme.colors.unreadBackground else Color.Transparent)
            .clickable(onClickLabel = "Abrir conversa", onClick = onClick)
            .semantics { if (unread) stateDescription = "Nova" }
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp),
    ) {
        Box(Modifier.width(40.dp), contentAlignment = Alignment.TopEnd) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(uid = notification.fromUid, name = notification.fromName, size = 32.dp)
                Spacer(Modifier.weight(1f))
                Text(
                    relativeTime(notification.createdAt, now),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clearAndSetSemantics {
                        contentDescription = relativeTimeSpoken(notification.createdAt, now)
                    },
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(notification.fromName) }
                    append(" ")
                    append(action)
                },
                style = MaterialTheme.typography.bodyLarge,
            )
            if (notification.snippet.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    notification.snippet,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
