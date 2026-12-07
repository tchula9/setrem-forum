package br.com.setrem.forum.ui.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import br.com.setrem.forum.data.AuthState
import br.com.setrem.forum.data.ServiceLocator
import br.com.setrem.forum.model.UserProfile
import br.com.setrem.forum.ui.auth.AuthFlow
import br.com.setrem.forum.ui.auth.VerifyEmailScreen
import br.com.setrem.forum.ui.components.BrandMark
import br.com.setrem.forum.ui.components.DemoBanner
import br.com.setrem.forum.ui.components.LocalNow
import br.com.setrem.forum.ui.components.rememberTickingNow
import br.com.setrem.forum.ui.compose.ComposeScreen
import br.com.setrem.forum.ui.explore.CategoryScreen
import br.com.setrem.forum.ui.explore.ExploreScreen
import br.com.setrem.forum.ui.home.HomeScreen
import br.com.setrem.forum.ui.notifications.NotificationsScreen
import br.com.setrem.forum.ui.profile.ProfileScreen
import br.com.setrem.forum.ui.thread.ThreadScreen

/** Raiz do app: decide a tela pelo [AuthState] e mostra a faixa do modo demonstração. */
@Composable
fun AppRoot() {
    val authState by ServiceLocator.auth.state.collectAsStateWithLifecycle()
    val demo = ServiceLocator.isDemoMode
    val snackbar = remember { SnackbarHostState() }

    CompositionLocalProvider(
        LocalSnackbarHostState provides snackbar,
        LocalNow provides rememberTickingNow(),
    ) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                if (demo) DemoBanner()
                Box(
                    Modifier
                        .weight(1f)
                        .then(if (demo) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier),
                ) {
                    AnimatedContent(
                        targetState = authState,
                        contentKey = { it::class },
                        transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(250)) },
                        label = "authState",
                    ) { state ->
                        when (state) {
                            AuthState.Loading -> LoadingContent()
                            AuthState.SignedOut -> AuthFlow()
                            is AuthState.NeedsVerification -> VerifyEmailScreen(state.email)
                            is AuthState.SignedIn -> MainApp(state.user)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LoadingContent() {
    Column(
        Modifier.fillMaxSize().semantics { contentDescription = "Carregando" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        BrandMark(size = 72.dp)
        Spacer(Modifier.height(24.dp))
        CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
    }
}

private enum class TopLevel(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val icon: ImageVector,
) {
    HOME(Routes.HOME, "Início", Icons.Filled.Home, Icons.Outlined.Home),
    EXPLORE(Routes.EXPLORE, "Explorar", Icons.Filled.Search, Icons.Outlined.Search),
    NOTIFICATIONS(Routes.NOTIFICATIONS, "Notificações", Icons.Filled.Notifications, Icons.Outlined.Notifications),
    PROFILE(Routes.ME, "Perfil", Icons.Filled.Person, Icons.Outlined.Person),
}

/** App autenticado: barra inferior com 4 destinos e o grafo de navegação. */
@Composable
fun MainApp(me: UserProfile) {
    val nav = rememberNavController()
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbarHostState.current
    val actions = remember(nav, me.uid) { AppActions(nav, me.uid, scope, snackbar) }
    val unreadFlow = remember { ServiceLocator.forum.unreadNotificationCount() }
    val unread by unreadFlow.collectAsStateWithLifecycle(initialValue = 0)

    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    // A aba ativa é a raiz de aba mais recente na pilha (ex.: um fio aberto no Explorar mantém Explorar).
    val currentTabRoute = remember(entry) { actions.currentTab() }
    val current = TopLevel.entries.firstOrNull { it.route == currentTabRoute }
    // Composição e fio têm a própria barra inferior (publicar / responder).
    val showBottomBar = route != Routes.THREAD && route != Routes.COMPOSE

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (showBottomBar) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                    ) {
                        TopLevel.entries.forEach { dest ->
                            val selected = dest == current
                            NavigationBarItem(
                                selected = selected,
                                onClick = { actions.openTab(dest.route) },
                                icon = {
                                    val icon = if (selected) dest.selectedIcon else dest.icon
                                    if (dest == TopLevel.NOTIFICATIONS && unread > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge(
                                                    Modifier.clearAndSetSemantics {
                                                        contentDescription = "$unread não lidas"
                                                    },
                                                ) { Text(if (unread > 99) "99+" else unread.toString()) }
                                            },
                                        ) {
                                            Icon(icon, contentDescription = null)
                                        }
                                    } else {
                                        Icon(icon, contentDescription = null)
                                    }
                                },
                                label = {
                                    Text(
                                        dest.label,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onSurface,
                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
            enterTransition = { fadeIn(tween(200)) },
            exitTransition = { fadeOut(tween(150)) },
        ) {
            composable(Routes.HOME) { HomeScreen(me, actions) }
            composable(Routes.EXPLORE) { ExploreScreen(actions) }
            composable(Routes.NOTIFICATIONS) { NotificationsScreen(actions) }
            composable(Routes.ME) { ProfileScreen(uid = me.uid, showBack = false, actions = actions) }
            composable(
                Routes.PROFILE,
                arguments = listOf(navArgument("uid") { type = NavType.StringType }),
                enterTransition = { slideInHorizontally(tween(220)) { it / 5 } + fadeIn(tween(220)) },
                popExitTransition = { slideOutHorizontally(tween(200)) { it / 5 } + fadeOut(tween(200)) },
            ) { backStack ->
                val uid = backStack.arguments?.getString("uid").orEmpty()
                ProfileScreen(uid = uid, showBack = uid != me.uid, actions = actions)
            }
            composable(
                Routes.THREAD,
                arguments = listOf(navArgument("postId") { type = NavType.StringType }),
                enterTransition = { slideInHorizontally(tween(220)) { it / 5 } + fadeIn(tween(220)) },
                popExitTransition = { slideOutHorizontally(tween(200)) { it / 5 } + fadeOut(tween(200)) },
            ) { backStack ->
                ThreadScreen(postId = backStack.arguments?.getString("postId").orEmpty(), actions = actions)
            }
            composable(
                Routes.COMPOSE,
                arguments = listOf(
                    navArgument("parentId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
                enterTransition = { slideInVertically(tween(240)) { it / 6 } + fadeIn(tween(240)) },
                popExitTransition = { slideOutVertically(tween(200)) { it / 6 } + fadeOut(tween(200)) },
            ) { backStack ->
                ComposeScreen(parentId = backStack.arguments?.getString("parentId"), actions = actions)
            }
            composable(
                Routes.CATEGORY,
                arguments = listOf(navArgument("id") { type = NavType.StringType }),
                enterTransition = { slideInHorizontally(tween(220)) { it / 5 } + fadeIn(tween(220)) },
                popExitTransition = { slideOutHorizontally(tween(200)) { it / 5 } + fadeOut(tween(200)) },
            ) { backStack ->
                CategoryScreen(categoryId = backStack.arguments?.getString("id").orEmpty(), actions = actions)
            }
        }
    }
}
