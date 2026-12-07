package br.com.setrem.forum.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.viewmodel.compose.viewModel
import br.com.setrem.forum.model.Categories
import br.com.setrem.forum.model.FeedTab
import br.com.setrem.forum.model.UserProfile
import br.com.setrem.forum.ui.components.Avatar
import br.com.setrem.forum.ui.components.BrandMark
import br.com.setrem.forum.ui.components.EmptyState
import br.com.setrem.forum.ui.components.LoadingBox
import br.com.setrem.forum.ui.components.PostItem
import br.com.setrem.forum.ui.navigation.AppActions
import br.com.setrem.forum.ui.navigation.CollectMessages
import br.com.setrem.forum.ui.navigation.rememberPostCallbacks

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(me: UserProfile, actions: AppActions) {
    val vm = viewModel { HomeViewModel() }
    val state by vm.uiState.collectAsStateWithLifecycle()
    val interactions by vm.interactions.collectAsStateWithLifecycle()
    CollectMessages(vm.messages)
    val callbacks = rememberPostCallbacks(vm, actions)
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val listState = rememberLazyListState()

    var showNewPill by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // Volta ao topo só quando aba ou categoria mudam de fato (não ao retornar de um fio).
    var lastFeedKey by rememberSaveable { mutableStateOf<String?>(null) }
    val feedKey = "${state.tab}:${state.category}"
    LaunchedEffect(feedKey) {
        if (lastFeedKey != null && lastFeedKey != feedKey) listState.scrollToItem(0)
        lastFeedKey = feedKey
        showNewPill = false
    }

    // Depois de publicar uma pergunta, o feed volta ao topo, e continua "preso" ao topo por
    // alguns segundos para mostrar a pergunta quando ela chegar pelo tempo real.
    var handledTopRequest by rememberSaveable { mutableIntStateOf(0) }
    var followTopUntil by remember { mutableLongStateOf(0L) }
    LaunchedEffect(actions.feedTopRequest) {
        if (actions.feedTopRequest != handledTopRequest) {
            handledTopRequest = actions.feedTopRequest
            followTopUntil = SystemClock.uptimeMillis() + FOLLOW_TOP_MS
            showNewPill = false
            listState.scrollToItem(0)
        }
    }

    // Itens novos no início da lista: a LazyColumn com chaves mantém ancorado o item que estava
    // visível, então a novidade ficaria acima da tela. Quem estava no topo é levado até ela;
    // quem estava lendo mais abaixo vê a pílula "Novas perguntas".
    val topThreshold = with(LocalDensity.current) { TOP_THRESHOLD.roundToPx() }
    val firstId = state.posts.firstOrNull()?.id
    var prevFirstId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(firstId, feedKey) {
        val previous = prevFirstId
        prevFirstId = firstId
        if (previous == null || firstId == null || previous == firstId) return@LaunchedEffect
        val inserted = state.posts.indexOfFirst { it.id == previous }
        if (inserted <= 0) return@LaunchedEffect // feed trocado ou item antigo removido
        val wasAtTop = listState.firstVisibleItemIndex <= inserted &&
            listState.firstVisibleItemScrollOffset < topThreshold
        if (wasAtTop || SystemClock.uptimeMillis() < followTopUntil) {
            showNewPill = false
            listState.animateScrollToItem(0)
        } else {
            showNewPill = true
        }
    }
    // Chegou ao topo por conta própria: a pílula some.
    LaunchedEffect(listState) {
        snapshotFlow {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < topThreshold
        }.collect { atTop -> if (atTop) showNewPill = false }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.surface)) {
                CenterAlignedTopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { actions.openProfile(me.uid) }) {
                            Avatar(uid = me.uid, name = me.name, size = 32.dp, description = "Abrir seu perfil")
                        }
                    },
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.semantics(mergeDescendants = true) { heading() },
                        ) {
                            BrandMark(size = 28.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "SETREM Fórum",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    },
                    scrollBehavior = scrollBehavior,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        scrolledContainerColor = MaterialTheme.colorScheme.surface,
                    ),
                )
                FeedTabs(selected = state.tab, onSelect = vm::selectTab)
                CategoryChips(selected = state.category, onSelect = vm::selectCategory)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = dropUnlessResumed { actions.compose(null) },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Nova pergunta")
            }
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = vm::refresh,
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            when {
                state.loading -> LoadingBox()
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 96.dp),
                ) {
                    if (state.posts.isEmpty()) {
                        item(key = "empty") {
                            HomeEmptyState(
                                tab = state.tab,
                                category = state.category,
                                onAsk = { actions.compose(null) },
                            )
                        }
                    }
                    items(state.posts, key = { it.id }) { post ->
                        PostItem(
                            post = post,
                            liked = post.id in interactions.liked,
                            saved = post.id in interactions.saved,
                            isMine = post.authorId == interactions.myUid,
                            callbacks = callbacks,
                            modifier = Modifier.animateItem(),
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
            NewPostsPill(
                visible = showNewPill && !state.loading,
                onClick = {
                    showNewPill = false
                    scope.launch { listState.animateScrollToItem(0) }
                },
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
            )
        }
    }
}

private val TOP_THRESHOLD = 48.dp
private const val FOLLOW_TOP_MS = 5_000L

/** Pílula flutuante que leva às perguntas que chegaram acima da posição de leitura. */
@Composable
private fun NewPostsPill(visible: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { -it },
        exit = fadeOut() + slideOutVertically { -it },
        modifier = modifier,
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shadowElevation = 6.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.ArrowUpward, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Novas perguntas", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedTabs(selected: FeedTab, onSelect: (FeedTab) -> Unit) {
    val tabs = listOf(FeedTab.RECENT to "Recentes", FeedTab.UNANSWERED to "Sem resposta")
    PrimaryTabRow(
        selectedTabIndex = tabs.indexOfFirst { it.first == selected }.coerceAtLeast(0),
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        divider = {},
    ) {
        tabs.forEach { (tab, label) ->
            val isSelected = tab == selected
            Tab(
                selected = isSelected,
                onClick = { onSelect(tab) },
                selectedContentColor = MaterialTheme.colorScheme.onSurface,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                text = {
                    Text(
                        label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    )
                },
            )
        }
    }
}

@Composable
private fun CategoryChips(selected: String?, onSelect: (String?) -> Unit) {
    val options = listOf<Pair<String?, String>>(null to "Todas") + Categories.all.map { it.id to it.label }
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(options, key = { it.first ?: "all" }) { (id, label) ->
            val isSelected = id == selected
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(id) },
                label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                shape = CircleShape,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    labelColor = MaterialTheme.colorScheme.onSurface,
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = isSelected,
                    borderColor = MaterialTheme.colorScheme.outlineVariant,
                    selectedBorderColor = MaterialTheme.colorScheme.primary,
                ),
            )
        }
    }
}

@Composable
private fun HomeEmptyState(tab: FeedTab, category: String?, onAsk: () -> Unit) {
    val where = category?.let { " em ${Categories.label(it)}" } ?: ""
    if (tab == FeedTab.UNANSWERED) {
        EmptyState(
            icon = Icons.Outlined.TaskAlt,
            title = "Tudo respondido por aqui",
            message = "Nenhuma pergunta$where está esperando resposta agora. Que tal ajudar em outra categoria?",
        )
    } else {
        EmptyState(
            icon = Icons.Outlined.Forum,
            title = if (category == null) "Ainda não há perguntas" else "Nada$where ainda",
            message = "Comece a conversa: sua dúvida pode ser a mesma de muitos colegas.",
            actionLabel = "Fazer uma pergunta",
            onAction = onAsk,
        )
    }
}
