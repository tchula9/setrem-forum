package br.com.setrem.forum.ui.profile

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.viewmodel.compose.viewModel
import br.com.setrem.forum.data.ServiceLocator
import br.com.setrem.forum.data.Validation
import br.com.setrem.forum.model.UserProfile
import br.com.setrem.forum.ui.components.LightStatusBarIcons
import br.com.setrem.forum.ui.components.Avatar
import br.com.setrem.forum.ui.components.CenteredMessage
import br.com.setrem.forum.ui.components.CourseField
import br.com.setrem.forum.ui.components.EmptyState
import br.com.setrem.forum.ui.components.LoadingBox
import br.com.setrem.forum.ui.components.PostItem
import br.com.setrem.forum.ui.components.avatarColor
import br.com.setrem.forum.ui.components.joinedDate
import br.com.setrem.forum.ui.navigation.AppActions
import br.com.setrem.forum.ui.navigation.CollectMessages
import br.com.setrem.forum.ui.navigation.rememberPostCallbacks
import kotlinx.coroutines.launch

private val BIO_MAX = Validation.MAX_BIO
private val NAME_MAX = Validation.MAX_NAME
private val BANNER_HEIGHT = 104.dp
private val AVATAR_OVERLAP = 42.dp

/**
 * Desenha o elemento [amount] acima da própria posição (sobre o irmão anterior) e ocupa no
 * layout só a parte que sobra abaixo. Mede sem limite de altura, então nada é espremido.
 */
private fun Modifier.overlapUp(amount: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    val shift = amount.roundToPx().coerceAtMost(placeable.height)
    layout(placeable.width, placeable.height - shift) {
        placeable.place(0, -shift)
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(uid: String, showBack: Boolean, actions: AppActions) {
    val vm = viewModel(key = "profile-$uid") { ProfileViewModel(uid) }
    val state by vm.uiState.collectAsStateWithLifecycle()
    val interactions by vm.interactions.collectAsStateWithLifecycle()
    CollectMessages(vm.messages)
    val callbacks = rememberPostCallbacks(vm, actions)
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }

    val user = state.user
    if (user == null) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            if (showBack) {
                IconButton(onClick = dropUnlessResumed { actions.back() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                }
            }
            if (state.loading) {
                LoadingBox()
            } else {
                CenteredMessage(
                    title = "Perfil indisponível",
                    message = "Não encontramos este usuário. A conta pode ter sido removida.",
                    modifier = Modifier.padding(top = 48.dp),
                )
            }
        }
        return
    }

    val tabs = if (state.isMe) ProfileTab.entries else listOf(ProfileTab.QUESTIONS, ProfileTab.REPLIES)
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val statusTop = WindowInsets.statusBars.getTop(density)
    // A capa colorida só passa por trás da barra de status enquanto está na tela.
    val bannerVisible by remember(density, statusTop) {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 &&
                listState.firstVisibleItemScrollOffset < with(density) { BANNER_HEIGHT.roundToPx() } + statusTop
        }
    }
    // Abas fixadas no topo: o cabeçalho deixa de cobrir a status bar e ganha o recuo dela.
    val tabsPinned by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    // Ícones claros só sobre a capa (e nunca com a faixa demo, que fica no topo).
    LightStatusBarIcons(enabled = !ServiceLocator.isDemoMode && bannerVisible)
    val onBack = dropUnlessResumed { actions.back() }

    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "header") {
            ProfileHeader(
                user = user,
                isMe = state.isMe,
                showBack = showBack,
                onBack = onBack,
                onEdit = vm::openEditor,
                onSignOut = { confirmSignOut = true },
            )
        }
        stickyHeader(key = "tabs") {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(if (tabsPinned) Modifier.windowInsetsPadding(WindowInsets.statusBars) else Modifier) {
                    PrimaryTabRow(
                        selectedTabIndex = tabs.indexOf(state.tab).coerceAtLeast(0),
                        containerColor = MaterialTheme.colorScheme.surface,
                        divider = {},
                    ) {
                        tabs.forEach { t ->
                            val selected = t == state.tab
                            Tab(
                                selected = selected,
                                onClick = { vm.selectTab(t) },
                                selectedContentColor = MaterialTheme.colorScheme.onSurface,
                                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                text = {
                                    Text(
                                        t.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    )
                                },
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
        when {
            state.postsLoading -> item(key = "loading") { LoadingBox(Modifier.height(160.dp)) }
            state.posts.isEmpty() -> item(key = "empty-${state.tab}") {
                ProfileEmpty(tab = state.tab, isMe = state.isMe, name = user.name.substringBefore(' '))
            }
            else -> items(state.posts, key = { it.id }) { post ->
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

    if (state.editing) {
        EditProfileSheet(
            user = user,
            saving = state.saving,
            onDismiss = vm::closeEditor,
            onSave = vm::saveProfile,
        )
    }
    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("Sair da conta?") },
            text = { Text("Você pode entrar de novo quando quiser com seu e-mail institucional.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmSignOut = false
                    vm.signOut()
                }) { Text("Sair", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun ProfileHeader(
    user: UserProfile,
    isMe: Boolean,
    showBack: Boolean,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onSignOut: () -> Unit,
) {
    val base = avatarColor(user.uid)
    val banner = Brush.linearGradient(
        listOf(
            lerp(base, Color.White, 0.18f),
            base,
            lerp(base, Color.Black, 0.45f),
        ),
    )
    val surface = MaterialTheme.colorScheme.surface

    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .background(banner)
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(BANNER_HEIGHT),
        ) {
            if (showBack) {
                BannerIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    description = "Voltar",
                    onClick = onBack,
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                )
            }
            if (isMe) {
                var menu by remember { mutableStateOf(false) }
                Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                    BannerIconButton(icon = Icons.Filled.MoreVert, description = "Mais opções", onClick = { menu = true })
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Sair") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null) },
                            onClick = {
                                menu = false
                                onSignOut()
                            },
                        )
                    }
                }
            }
        }

        // Avatar grande: metade sobre a faixa, metade sobre o conteúdo; edição à direita.
        // A altura da linha não pode limitar o avatar (antes ele era espremido para 52 dp e
        // só a metade de cima aparecia), por isso [overlapUp] mede sem limite de altura.
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Avatar(
                uid = user.uid,
                name = user.name,
                size = 84.dp,
                borderColor = surface,
                borderWidth = 4.dp,
                modifier = Modifier.overlapUp(AVATAR_OVERLAP),
            )
            Spacer(Modifier.weight(1f))
            if (isMe) {
                OutlinedButton(
                    onClick = onEdit,
                    shape = CircleShape,
                    modifier = Modifier.padding(top = 10.dp).height(40.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp),
                ) { Text("Editar perfil", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold) }
            }
        }

        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
            Text(
                user.name,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                "@${user.handle}",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (user.bio.isNotBlank()) {
                Text(
                    user.bio,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
            Row(
                modifier = Modifier.padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (user.course.isNotBlank()) MetaItem(Icons.Outlined.School, user.course)
                MetaItem(Icons.Outlined.CalendarMonth, joinedDate(user.createdAt))
            }
        }
    }
}

@Composable
private fun MetaItem(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(17.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BannerIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = Color.Black.copy(alpha = 0.40f),
            contentColor = Color.White,
        ),
    ) {
        Icon(icon, contentDescription = description, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun ProfileEmpty(tab: ProfileTab, isMe: Boolean, name: String) {
    when (tab) {
        ProfileTab.QUESTIONS -> EmptyState(
            icon = Icons.AutoMirrored.Outlined.HelpOutline,
            title = if (isMe) "Você ainda não perguntou nada" else "$name ainda não perguntou nada",
            message = if (isMe) {
                "Quando publicar uma pergunta, ela aparece aqui."
            } else {
                "As perguntas publicadas aparecem aqui."
            },
        )
        ProfileTab.REPLIES -> EmptyState(
            icon = Icons.Outlined.ChatBubbleOutline,
            title = if (isMe) "Nenhuma resposta sua ainda" else "$name ainda não respondeu",
            message = "Respostas em perguntas de colegas aparecem aqui.",
        )
        ProfileTab.SAVED -> EmptyState(
            icon = Icons.Outlined.BookmarkBorder,
            title = "Salve para ler depois",
            message = "Toque no marcador de qualquer publicação para guardá-la aqui. Só você vê seus salvos.",
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditProfileSheet(
    user: UserProfile,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, course: String, bio: String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(user.name) }
    var course by rememberSaveable { mutableStateOf(user.course) }
    var bio by rememberSaveable { mutableStateOf(user.bio) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                "Editar perfil",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(20.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(NAME_MAX) },
                label = { Text("Nome") },
                singleLine = true,
                isError = name.isBlank(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            CourseField(course = course, onCourseChange = { course = it }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = bio,
                onValueChange = { bio = it.take(BIO_MAX) },
                label = { Text("Bio") },
                placeholder = { Text("Conte um pouco sobre você") },
                supportingText = { Text("${bio.length}/$BIO_MAX") },
                minLines = 3,
                maxLines = 5,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    onClick = { scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() } },
                    modifier = Modifier.height(48.dp),
                ) { Text("Cancelar") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { if (!saving) onSave(name, course, bio) },
                    enabled = name.isNotBlank() || saving,
                    shape = CircleShape,
                    modifier = Modifier.height(48.dp),
                ) {
                    if (saving) {
                        CircularProgressIndicator(
                            Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Text("Salvar")
                    }
                }
            }
        }
    }
}
