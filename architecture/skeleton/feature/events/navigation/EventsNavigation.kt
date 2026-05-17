package app.yasno.feature.events.navigation

import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import androidx.navigation.navigation
import app.yasno.feature.events.ui.CreateEventScreen
import app.yasno.feature.events.ui.EventDetailScreen
import app.yasno.feature.events.ui.EventsListScreen
import app.yasno.feature.events.ui.SearchScreen
import app.yasno.feature.events.viewmodel.CreateEventViewModel
import app.yasno.feature.events.viewmodel.EventDetailViewModel
import app.yasno.feature.events.viewmodel.EventsListViewModel
import app.yasno.feature.events.viewmodel.SearchViewModel

object EventsRoutes {
    const val GRAPH = "events_graph"
    const val LIST = "events/list"
    const val DETAIL = "events/detail/{eventId}"
    const val CREATE = "events/create"
    const val SEARCH = "events/search"

    fun detail(eventId: String) = "events/detail/$eventId"
}

/**
 * Events feature navigation graph.
 * Designed to be hosted inside HomeNavigation's inner NavHost (Events tab).
 */
fun NavGraphBuilder.eventsNavGraph(
    navController: NavController,
) {
    navigation(
        startDestination = EventsRoutes.LIST,
        route = EventsRoutes.GRAPH,
    ) {
        composable(EventsRoutes.LIST) {
            val viewModel: EventsListViewModel = hiltViewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            EventsListScreen(
                uiState = uiState,
                onEvent = viewModel::onEvent,
                onEventClick = { eventId ->
                    navController.navigate(EventsRoutes.detail(eventId))
                },
                onSearchClick = {
                    navController.navigate(EventsRoutes.SEARCH)
                },
                onCreateClick = {
                    navController.navigate(EventsRoutes.CREATE)
                },
            )
        }

        composable(
            route = EventsRoutes.DETAIL,
            arguments = listOf(
                navArgument("eventId") { type = NavType.StringType },
            ),
        ) {
            val viewModel: EventDetailViewModel = hiltViewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            EventDetailScreen(
                uiState = uiState,
                onNavigateBack = { navController.popBackStack() },
                onRetry = viewModel::retry,
            )
        }

        composable(EventsRoutes.CREATE) {
            val viewModel: CreateEventViewModel = hiltViewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            CreateEventScreen(
                uiState = uiState,
                onEvent = viewModel::onEvent,
                onNavigateBack = { navController.popBackStack() },
                onCreated = { navController.popBackStack() },
                events = viewModel.events,
            )
        }

        composable(EventsRoutes.SEARCH) {
            val viewModel: SearchViewModel = hiltViewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            SearchScreen(
                uiState = uiState,
                onQueryChange = viewModel::onQueryChange,
                onFilterOnlineChange = viewModel::onFilterOnlineChange,
                onEventClick = { eventId ->
                    navController.navigate(EventsRoutes.detail(eventId))
                },
                onNavigateBack = { navController.popBackStack() },
            )
        }
    }
}
