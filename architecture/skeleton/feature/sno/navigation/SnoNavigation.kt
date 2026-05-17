package app.yasno.feature.sno.navigation

import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import app.yasno.feature.sno.ui.SnoManagementScreen
import app.yasno.feature.sno.ui.SnoProfileScreen
import app.yasno.feature.sno.viewmodel.SnoManagementViewModel
import app.yasno.feature.sno.viewmodel.SnoProfileViewModel

object SnoRoutes {
    const val PROFILE = "sno/profile/{snoId}"
    const val MANAGEMENT = "sno/manage/{snoId}"

    fun profile(snoId: String) = "sno/profile/$snoId"
    fun management(snoId: String) = "sno/manage/$snoId"
}

/**
 * SNO feature routes — not a bottom tab, accessed from other features.
 * Register in the inner NavHost of HomeNavigation.
 */
fun NavGraphBuilder.snoRoutes(
    navController: NavController,
    onNavigateToEvent: (String) -> Unit,
) {
    composable(
        route = SnoRoutes.PROFILE,
        arguments = listOf(navArgument("snoId") { type = NavType.StringType }),
    ) {
        val viewModel: SnoProfileViewModel = hiltViewModel()
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()

        SnoProfileScreen(
            uiState = uiState,
            onEvent = viewModel::onEvent,
            onNavigateBack = { navController.popBackStack() },
            onManageClick = { snoId ->
                navController.navigate(SnoRoutes.management(snoId))
            },
            onEventClick = onNavigateToEvent,
            onRetry = viewModel::retry,
        )
    }

    composable(
        route = SnoRoutes.MANAGEMENT,
        arguments = listOf(navArgument("snoId") { type = NavType.StringType }),
    ) {
        val viewModel: SnoManagementViewModel = hiltViewModel()
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()

        SnoManagementScreen(
            uiState = uiState,
            onEvent = viewModel::onEvent,
            onNavigateBack = { navController.popBackStack() },
        )
    }
}
