package app.yasno.feature.notifications.navigation

import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import app.yasno.feature.notifications.ui.NotificationsScreen
import app.yasno.feature.notifications.viewmodel.NotificationsViewModel

object NotificationsRoutes {
    const val GRAPH = "notifications_graph"
    const val LIST = "notifications/list"
}

fun NavGraphBuilder.notificationsNavGraph(
    navController: NavController,
    onNavigateToEvent: (String) -> Unit,
) {
    navigation(
        startDestination = NotificationsRoutes.LIST,
        route = NotificationsRoutes.GRAPH,
    ) {
        composable(NotificationsRoutes.LIST) {
            val viewModel: NotificationsViewModel = hiltViewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            NotificationsScreen(
                uiState = uiState,
                onEvent = viewModel::onEvent,
                onNotificationClick = { notification ->
                    val eventId = notification.payload["event_id"]
                    if (eventId != null) {
                        onNavigateToEvent(eventId)
                    }
                },
            )
        }
    }
}
