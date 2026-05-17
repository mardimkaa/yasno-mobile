package app.yasno.feature.profile.navigation

import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import app.yasno.feature.profile.ui.EditProfileScreen
import app.yasno.feature.profile.ui.ProfileScreen
import app.yasno.feature.profile.viewmodel.EditProfileViewModel
import app.yasno.feature.profile.viewmodel.ProfileViewModel

object ProfileRoutes {
    const val GRAPH = "profile_graph"
    const val VIEW = "profile/view"
    const val EDIT = "profile/edit"
}

fun NavGraphBuilder.profileNavGraph(
    navController: NavController,
    onLogout: () -> Unit,
) {
    navigation(
        startDestination = ProfileRoutes.VIEW,
        route = ProfileRoutes.GRAPH,
    ) {
        composable(ProfileRoutes.VIEW) {
            val viewModel: ProfileViewModel = hiltViewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            ProfileScreen(
                uiState = uiState,
                onEditClick = { navController.navigate(ProfileRoutes.EDIT) },
                onLogout = onLogout,
                onRetry = viewModel::retry,
            )
        }

        composable(ProfileRoutes.EDIT) {
            val viewModel: EditProfileViewModel = hiltViewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            EditProfileScreen(
                uiState = uiState,
                onEvent = viewModel::onEvent,
                onNavigateBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack() },
                events = viewModel.events,
            )
        }
    }
}
