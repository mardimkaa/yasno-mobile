package app.yasno.feature.home.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navigation
import app.yasno.feature.events.navigation.EventsRoutes
import app.yasno.feature.events.navigation.eventsNavGraph
import app.yasno.feature.home.ui.HomeScreen
import app.yasno.feature.home.viewmodel.HomeViewModel
import app.yasno.feature.profile.navigation.ProfileRoutes
import app.yasno.feature.profile.navigation.profileNavGraph
import app.yasno.feature.admin.navigation.adminNavGraph
import app.yasno.feature.notifications.navigation.NotificationsRoutes
import app.yasno.feature.notifications.navigation.notificationsNavGraph
import app.yasno.feature.sno.navigation.snoRoutes

// ── Routes ───────────────────────────────────────────────────

object HomeRoutes {
    const val GRAPH = "home"
    const val FEED = "home/feed"
}

// ── Bottom nav items ─────────────────────────────────────────

enum class BottomTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    FEED(HomeRoutes.FEED, "Главная", Icons.Filled.Home),
    EVENTS(EventsRoutes.GRAPH, "Мероприятия", Icons.Filled.DateRange),
    NOTIFICATIONS(NotificationsRoutes.GRAPH, "Уведомления", Icons.Filled.Notifications),
    PROFILE(ProfileRoutes.GRAPH, "Профиль", Icons.Filled.Person),
}

// ── Root composable with bottom bar ──────────────────────────

@Composable
fun HomeRootScreen() {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    Scaffold(
        bottomBar = {
            NavigationBar {
                BottomTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentDestination?.hierarchy?.any {
                            it.route == tab.route
                        } == true,
                        onClick = {
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = HomeRoutes.FEED,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(HomeRoutes.FEED) {
                val viewModel: HomeViewModel = hiltViewModel()
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()

                HomeScreen(
                    uiState = uiState,
                    onEvent = viewModel::onEvent,
                    onEventClick = { eventId ->
                        navController.navigate(EventsRoutes.detail(eventId))
                    },
                )
            }

            eventsNavGraph(navController)

            notificationsNavGraph(
                navController = navController,
                onNavigateToEvent = { eventId ->
                    navController.navigate(EventsRoutes.detail(eventId))
                },
            )

            profileNavGraph(
                navController = navController,
                onLogout = {
                    // TODO: navigate to auth graph, clear back stack
                },
            )

            snoRoutes(
                navController = navController,
                onNavigateToEvent = { eventId ->
                    navController.navigate(EventsRoutes.detail(eventId))
                },
            )

            adminNavGraph(navController = navController)
        }
    }
}

// ── NavGraphBuilder extension for root NavHost ───────────────

fun NavGraphBuilder.homeNavGraph() {
    composable(HomeRoutes.GRAPH) {
        HomeRootScreen()
    }
}
