package app.yasno.feature.admin.navigation

import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import app.yasno.feature.admin.ui.AdminPanelScreen
import app.yasno.feature.admin.ui.ApplicationsModerationScreen
import app.yasno.feature.admin.viewmodel.AdminPanelViewModel
import app.yasno.feature.admin.viewmodel.ModerationViewModel

object AdminRoutes {
    const val GRAPH = "admin_graph"
    const val PANEL = "admin/panel"
    const val MODERATION = "admin/moderation"
}

/**
 * Admin feature navigation graph.
 * Accessible only when user has admin role — the ViewModel enforces access control.
 */
fun NavGraphBuilder.adminNavGraph(
    navController: NavController,
) {
    navigation(startDestination = AdminRoutes.PANEL, route = AdminRoutes.GRAPH) {
        composable(AdminRoutes.PANEL) {
            val viewModel: AdminPanelViewModel = hiltViewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            AdminPanelScreen(
                uiState = uiState,
                onEvent = viewModel::onEvent,
                onNavigateToModeration = {
                    navController.navigate(AdminRoutes.MODERATION)
                },
                onNavigateBack = { navController.popBackStack() },
            )
        }

        composable(AdminRoutes.MODERATION) {
            val viewModel: ModerationViewModel = hiltViewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            ApplicationsModerationScreen(
                uiState = uiState,
                onEvent = viewModel::onEvent,
                onNavigateBack = { navController.popBackStack() },
            )
        }
    }
}
