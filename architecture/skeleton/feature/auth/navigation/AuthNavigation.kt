package app.yasno.feature.auth.navigation

import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import app.yasno.feature.auth.ui.AdminLoginScreen
import app.yasno.feature.auth.ui.LoginScreen
import app.yasno.feature.auth.ui.SignUpScreen
import app.yasno.feature.auth.viewmodel.AuthViewModel

/**
 * Auth feature navigation routes.
 * Nested graph with login as start destination.
 */
object AuthRoutes {
    const val GRAPH = "auth"
    const val LOGIN = "auth/login"
    const val SIGN_UP = "auth/signup"
    const val ADMIN_LOGIN = "auth/admin"
}

// Home route — declared here to decouple from home module
object HomeRoute {
    const val GRAPH = "home"
}

/**
 * Auth navigation graph.
 * Call from the root NavHost to register all auth screens.
 *
 * @param onNavigateToHome Called after successful login/registration
 */
fun NavGraphBuilder.authNavGraph(
    navController: NavController,
    onNavigateToHome: () -> Unit,
) {
    navigation(
        startDestination = AuthRoutes.LOGIN,
        route = AuthRoutes.GRAPH,
    ) {
        composable(AuthRoutes.LOGIN) {
            val viewModel: AuthViewModel = hiltViewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            LoginScreen(
                uiState = uiState,
                events = viewModel.events,
                onEmailChange = viewModel::onEmailChange,
                onPasswordChange = viewModel::onPasswordChange,
                onLoginClick = viewModel::onLogin,
                onGoogleSignInResult = viewModel::onGoogleSignIn,
                onNavigateToSignUp = { navController.navigate(AuthRoutes.SIGN_UP) },
                onNavigateToAdminLogin = { navController.navigate(AuthRoutes.ADMIN_LOGIN) },
                onNavigateToHome = onNavigateToHome,
                onClearError = viewModel::clearError,
            )
        }

        composable(AuthRoutes.SIGN_UP) {
            val viewModel: AuthViewModel = hiltViewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            SignUpScreen(
                uiState = uiState,
                events = viewModel.events,
                onEmailChange = viewModel::onEmailChange,
                onPasswordChange = viewModel::onPasswordChange,
                onFirstNameChange = viewModel::onFirstNameChange,
                onLastNameChange = viewModel::onLastNameChange,
                onMiddleNameChange = viewModel::onMiddleNameChange,
                onRegisterClick = viewModel::onRegister,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToLogin = {
                    navController.popBackStack(AuthRoutes.LOGIN, inclusive = false)
                },
                onClearError = viewModel::clearError,
            )
        }

        composable(AuthRoutes.ADMIN_LOGIN) {
            val viewModel: AuthViewModel = hiltViewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            AdminLoginScreen(
                uiState = uiState,
                events = viewModel.events,
                onEmailChange = viewModel::onEmailChange,
                onPasswordChange = viewModel::onPasswordChange,
                onLoginClick = viewModel::onAdminLogin,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToHome = onNavigateToHome,
                onClearError = viewModel::clearError,
            )
        }
    }
}
