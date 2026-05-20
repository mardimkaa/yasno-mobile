package ru.yasno.app.core.navigation

import android.content.Intent
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.util.Consumer
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.flow.collectLatest
import ru.yasno.app.R
import ru.yasno.app.auth.AuthRepository
import ru.yasno.app.ui.screen.activity.ActivityHistoryScreen
import ru.yasno.app.ui.screen.auth.ForgotPasswordScreen
import ru.yasno.app.ui.screen.auth.LoginScreen
import ru.yasno.app.ui.screen.auth.ProfileSetupScreen
import ru.yasno.app.ui.screen.auth.RegisterScreen
import ru.yasno.app.ui.screen.auth.ResetPasswordConfirmScreen
import ru.yasno.app.ui.screen.create.CreateEventScreen
import ru.yasno.app.ui.screen.create.CreateSnoScreen
import ru.yasno.app.ui.screen.events.EventCatalogScreen
import ru.yasno.app.ui.screen.events.EventDetailScreen
import ru.yasno.app.ui.screen.home.HomeScreen
import ru.yasno.app.ui.screen.messages.ChatScreen
import ru.yasno.app.ui.screen.messages.MessagesScreen
import ru.yasno.app.ui.screen.moderation.ModerationCaseScreen
import ru.yasno.app.ui.screen.notifications.NotificationsScreen
import ru.yasno.app.ui.screen.onboarding.OnboardingScreen
import ru.yasno.app.ui.screen.profile.ChangePasswordScreen
import ru.yasno.app.ui.screen.profile.EditProfileScreen
import ru.yasno.app.ui.screen.profile.LinkedAccountsScreen
import ru.yasno.app.ui.screen.profile.ProfileScreen
import ru.yasno.app.ui.screen.profile.ProfileSection
import ru.yasno.app.ui.screen.profile.ProfileSectionScreen
import ru.yasno.app.ui.screen.profile.PublicProfileScreen
import ru.yasno.app.ui.screen.profile.SettingsScreen
import ru.yasno.app.ui.screen.search.SearchScreen
import ru.yasno.app.ui.screen.sno.SnoDetailScreen
import ru.yasno.app.ui.screen.sno.SnoListScreen
import ru.yasno.app.ui.screen.sno.SnoMembersManagementScreen
import ru.yasno.app.ui.screen.sno.SnoPeopleScreen
import ru.yasno.app.ui.screen.sno.cabinet.SnoAuditScreen
import ru.yasno.app.ui.screen.sno.cabinet.SnoCabinetScreen
import ru.yasno.app.ui.screen.social.CreatePostScreen
import ru.yasno.app.ui.screen.social.PostDetailScreen
import ru.yasno.app.ui.screen.social.PostMediaViewerScreen
import timber.log.Timber

private data class NavItem(
    val route: String,
    val labelResId: Int,
    val icon: ImageVector,
)

private val navItems =
    listOf(
        NavItem(Routes.HOME, R.string.nav_feed, Icons.Default.Home),
        // Заменили пункт «Сообщения» на «Мероприятия» в нижнем меню.
        // Экран сообщений и его роуты остаются в проекте без изменений —
        // их функциональность не затрагивается этим UI-изменением.
        NavItem(Routes.EVENT_CATALOG, R.string.nav_events, Icons.Default.Event),
        NavItem(Routes.SNO_LIST, R.string.nav_sno, Icons.Default.Groups),
        NavItem(Routes.PROFILE, R.string.nav_profile, Icons.Default.Person),
    )

private val profileRoutes =
    setOf(
        Routes.PROFILE,
        Routes.PROFILE_POSTS,
        Routes.PROFILE_EVENTS,
        Routes.PROFILE_REGISTERED_EVENTS,
        Routes.PROFILE_SNO,
    )

private fun isNavItemSelected(
    currentDestination: NavDestination?,
    item: NavItem,
): Boolean {
    val itemRoutes =
        when (item.route) {
            Routes.PROFILE -> profileRoutes
            else -> setOf(item.route)
        }
    return currentDestination?.hierarchy?.any { it.route in itemRoutes } == true
}

private fun navBadgeCount(
    itemRoute: String,
    chatUnreadCount: Long,
    notificationUnreadCount: Long,
): Long =
    when (itemRoute) {
        Routes.MESSAGES -> chatUnreadCount
        Routes.PROFILE -> notificationUnreadCount
        else -> 0
    }

@Composable
fun YasnoNavHost(
    authRepository: AuthRepository,
    intent: Intent? = null,
    windowWidthSizeClass: WindowWidthSizeClass = WindowWidthSizeClass.Compact,
) {
    // Compute the initial destination once from the persistent launch matrix.
    // Both reads are synchronous, so the value is stable before first composition.
    // Using remember ensures recompositions never recalculate or change the start.
    val launchVm: LaunchViewModel = hiltViewModel()
    val notificationBadgeVm: NotificationBadgeViewModel = hiltViewModel()
    val chatBadgeVm: ChatBadgeViewModel = hiltViewModel()
    val startDestination = remember { launchVm.startDestination }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val authState by authRepository.authState.collectAsState()
    val notificationBadgeState by notificationBadgeVm.uiState.collectAsState()
    val chatBadgeState by chatBadgeVm.uiState.collectAsState()
    val hasSession = authState.isAuthenticated || authRepository.isLoggedIn()

    // Track a pending deep link route that requires authentication.
    var pendingDeepLink by rememberSaveable { mutableStateOf<String?>(null) }

    // When user becomes authenticated, replay the pending deep link.
    LaunchedEffect(authState.isAuthenticated, pendingDeepLink) {
        if (authState.isAuthenticated && pendingDeepLink != null) {
            val target = pendingDeepLink!!
            pendingDeepLink = null
            navController.navigate(target) {
                popUpTo(Routes.HOME) { inclusive = false }
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(authRepository, navController) {
        authRepository.authEvents.collectLatest {
            pendingDeepLink = null
            notificationBadgeVm.clear()
            chatBadgeVm.clear()
            navController.navigate(Routes.LOGIN) {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(authState.isAuthenticated, currentDestination?.route) {
        if (authState.isAuthenticated) {
            notificationBadgeVm.refresh()
            chatBadgeVm.refresh()
        } else {
            notificationBadgeVm.clear()
            chatBadgeVm.clear()
        }
    }

    // Handle new intents (singleTop re-opens).
    val context = LocalContext.current
    DisposableEffect(context) {
        val activity = context as? androidx.activity.ComponentActivity
        val listener =
            Consumer<Intent> { newIntent ->
                navController.handleDeepLink(newIntent)
            }
        activity?.addOnNewIntentListener(listener)
        onDispose { activity?.removeOnNewIntentListener(listener) }
    }

    val showNav =
        currentDestination?.route in
            listOf(
                Routes.HOME,
                Routes.MESSAGES,
                Routes.EVENT_CATALOG,
                Routes.SNO_LIST,
                *profileRoutes.toTypedArray(),
            )

    val useRail = showNav && windowWidthSizeClass == WindowWidthSizeClass.Expanded

    Scaffold(
        bottomBar = {
            if (showNav && !useRail) {
                NavigationBar(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                            .shadow(8.dp, RoundedCornerShape(24.dp), clip = false)
                            .clip(RoundedCornerShape(24.dp))
                            .height(64.dp),
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    tonalElevation = 0.dp,
                ) {
                    navItems.forEach { item ->
                        val selected = isNavItemSelected(currentDestination, item)
                        val badgeCount =
                            navBadgeCount(
                                item.route,
                                chatBadgeState.unreadCount,
                                notificationBadgeState.unreadCount,
                            )

                        NavigationBarItem(
                            icon = {
                                if (badgeCount > 0) {
                                    BadgedBox(
                                        badge = {
                                            Badge {
                                                Text(badgeCount.coerceAtMost(99).toString())
                                            }
                                        },
                                    ) {
                                        Icon(
                                            imageVector = item.icon,
                                            contentDescription = stringResource(item.labelResId),
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = stringResource(item.labelResId),
                                    )
                                }
                            },
                            label = {
                                Text(
                                    text = stringResource(item.labelResId),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            selected = selected,
                            onClick = {
                                val targetRoute =
                                    when (item.route) {
                                        Routes.MESSAGES -> Routes.messages()
                                        else -> item.route
                                    }
                                navController.navigate(targetRoute) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            colors =
                                NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                ),
                        )
                    }
                }
            }
        },
    ) { paddingValues ->
        Row(modifier = Modifier.padding(paddingValues)) {
            if (useRail) {
                NavigationRail(
                    modifier = Modifier.fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    navItems.forEach { item ->
                        val selected = isNavItemSelected(currentDestination, item)
                        val badgeCount =
                            navBadgeCount(
                                item.route,
                                chatBadgeState.unreadCount,
                                notificationBadgeState.unreadCount,
                            )

                        NavigationRailItem(
                            icon = {
                                if (badgeCount > 0) {
                                    BadgedBox(
                                        badge = {
                                            Badge {
                                                Text(badgeCount.coerceAtMost(99).toString())
                                            }
                                        },
                                    ) {
                                        Icon(
                                            imageVector = item.icon,
                                            contentDescription = stringResource(item.labelResId),
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = stringResource(item.labelResId),
                                    )
                                }
                            },
                            label = { Text(stringResource(item.labelResId)) },
                            selected = selected,
                            onClick = {
                                val targetRoute =
                                    when (item.route) {
                                        Routes.MESSAGES -> Routes.messages()
                                        else -> item.route
                                    }
                                navController.navigate(targetRoute) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            colors =
                                NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                ),
                        )
                    }
                }
            }

            val contentModifier = Modifier.weight(1f)

            NavHost(
                navController = navController,
                startDestination = startDestination,
                modifier = contentModifier,
            ) {
                // ── Onboarding ──────────────────────────────
                composable(Routes.ONBOARDING) {
                    OnboardingScreen(
                        onComplete = {
                            navController.navigate(Routes.LOGIN) {
                                popUpTo(Routes.ONBOARDING) { inclusive = true }
                            }
                        },
                    )
                }

                // ── Auth ────────────────────────────────────
                composable(Routes.LOGIN) {
                    val loginMessage by it.savedStateHandle
                        .getStateFlow<String?>(Routes.ResultKeys.LOGIN_MESSAGE, null)
                        .collectAsState()
                    LoginScreen(
                        onLoginSuccess = {
                            navController.navigate(Routes.HOME) {
                                popUpTo(Routes.LOGIN) { inclusive = true }
                            }
                        },
                        onRegisterClick = {
                            navController.navigate(Routes.REGISTER)
                        },
                        onForgotPasswordClick = {
                            navController.navigate(Routes.FORGOT_PASSWORD)
                        },
                        onProfileSetupRequired = {
                            navController.navigate(Routes.PROFILE_SETUP) {
                                // Replace LOGIN so back button doesn't return to login form;
                                // user is already authenticated, just needs to complete profile.
                                popUpTo(Routes.LOGIN) { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                        externalMessage = loginMessage,
                        onExternalMessageConsumed = {
                            it.savedStateHandle[Routes.ResultKeys.LOGIN_MESSAGE] = null
                        },
                    )
                }

                composable(Routes.PROFILE_SETUP) {
                    ProfileSetupScreen(
                        onCompleted = {
                            navController.navigate(Routes.HOME) {
                                popUpTo(0) { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                    )
                }

                composable(Routes.REGISTER) {
                    RegisterScreen(
                        onRegisterSuccess = {
                            navController.navigate(Routes.HOME) {
                                popUpTo(Routes.LOGIN) { inclusive = true }
                            }
                        },
                        onBackToLogin = {
                            navController.popBackStack()
                        },
                    )
                }

                composable(Routes.FORGOT_PASSWORD) {
                    ForgotPasswordScreen(
                        onBackClick = { navController.popBackStack() },
                        onEmailSent = { message ->
                            navController.previousBackStackEntry
                                ?.savedStateHandle
                                ?.set(Routes.ResultKeys.LOGIN_MESSAGE, message)
                            navController.popBackStack()
                        },
                    )
                }

                composable(
                    route = Routes.RESET_PASSWORD,
                    arguments =
                        listOf(
                            navArgument("token") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                        ),
                    deepLinks = Routes.DeepLink.resetPassword,
                ) {
                    ResetPasswordConfirmScreen(
                        onBackClick = {
                            if (!navController.popBackStack()) {
                                navController.navigate(Routes.LOGIN) {
                                    popUpTo(0) { inclusive = true }
                                    launchSingleTop = true
                                }
                            }
                        },
                        onOpenLoginClick = {
                            navController.navigate(Routes.LOGIN) {
                                popUpTo(Routes.RESET_PASSWORD) { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                    )
                }

                // ── Home ────────────────────────────────────
                composable(Routes.HOME) {
                    val homeMessage by it.savedStateHandle
                        .getStateFlow<String?>(Routes.ResultKeys.HOME_MESSAGE, null)
                        .collectAsState()
                    HomeScreen(
                        onEventClick = { eventId ->
                            navController.navigate(Routes.eventDetail(eventId))
                        },
                        onPostClick = { postId ->
                            navController.navigate(Routes.postDetail(postId))
                        },
                        onPostCommentClick = { postId ->
                            navController.navigate(Routes.postDetail(postId, focusComments = true))
                        },
                        onSnoClick = { snoId ->
                            navController.navigate(Routes.snoDetail(snoId))
                        },
                        onUserClick = { userId ->
                            navController.navigate(Routes.publicProfile(userId))
                        },
                        onProfileClick = {
                            navController.navigate(Routes.PROFILE) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onMessageUserClick = { userId ->
                            navController.navigate(Routes.messages(userId))
                        },
                        onSearchClick = {
                            navController.navigate(Routes.search())
                        },
                        onCreatePostClick = {
                            navController.navigate(Routes.createPost())
                        },
                        onMediaClick = { postId, index ->
                            navController.navigate(Routes.postMedia(postId, index))
                        },
                        onNotificationsClick = {
                            navController.navigate(Routes.NOTIFICATIONS)
                        },
                        notificationUnreadCount = notificationBadgeState.unreadCount,
                        externalMessage = homeMessage,
                        onExternalMessageConsumed = {
                            it.savedStateHandle[Routes.ResultKeys.HOME_MESSAGE] = null
                        },
                    )
                }

                composable(Routes.EVENT_CATALOG) {
                    if (!hasSession) {
                        LaunchedEffect(Unit) {
                            pendingDeepLink = Routes.eventCatalog()
                            navController.navigate(Routes.LOGIN) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else {
                        EventCatalogScreen(
                            onBackClick = { navController.popBackStack() },
                            onEventClick = { eventId ->
                                navController.navigate(Routes.eventDetail(eventId))
                            },
                        )
                    }
                }

                // ── Messages ────────────────────────────────
                composable(
                    route = Routes.MESSAGES,
                    arguments =
                        listOf(
                            navArgument("peerUserId") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                        ),
                ) {
                    if (!hasSession) {
                        LaunchedEffect(Unit) {
                            pendingDeepLink = Routes.messages()
                            navController.navigate(Routes.LOGIN) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else {
                        MessagesScreen(
                            onOpenChat = { chatId ->
                                navController.navigate(Routes.chat(chatId))
                            },
                            onOpenSnoList = {
                                navController.navigate(Routes.SNO_LIST) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                        )
                    }
                }

                composable(
                    route = Routes.CHAT,
                    arguments = listOf(navArgument("chatId") { type = NavType.StringType }),
                    deepLinks = Routes.DeepLink.chat,
                ) { backStackEntry ->
                    val chatId = backStackEntry.arguments?.getString("chatId") ?: ""

                    if (!hasSession) {
                        LaunchedEffect(Unit) {
                            pendingDeepLink = Routes.chat(chatId)
                            navController.navigate(Routes.LOGIN) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else if (chatId.isBlank()) {
                        LaunchedEffect(Unit) {
                            Timber.w("Chat: empty chatId, redirecting to messages")
                            navController.navigate(Routes.messages()) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else {
                        ChatScreen(
                            onBackClick = { navController.popBackStack() },
                            onMessagesChanged = chatBadgeVm::refresh,
                        )
                    }
                }

                // ── Event Detail ────────────────────────────
                composable(
                    route = Routes.EVENT_DETAIL,
                    arguments = listOf(navArgument("eventId") { type = NavType.StringType }),
                    deepLinks = Routes.DeepLink.event,
                ) { backStackEntry ->
                    val eventId = backStackEntry.arguments?.getString("eventId") ?: ""

                    if (!hasSession) {
                        LaunchedEffect(Unit) {
                            pendingDeepLink = Routes.eventDetail(eventId)
                            navController.navigate(Routes.LOGIN) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else if (eventId.isBlank()) {
                        LaunchedEffect(Unit) {
                            Timber.w("Deep link: empty eventId, redirecting to home")
                            navController.navigate(Routes.HOME) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else {
                        EventDetailScreen(
                            onBackClick = { navController.popBackStack() },
                            onEditClick = { targetEventId ->
                                navController.navigate(Routes.editEvent(targetEventId))
                            },
                            onTagClick = { tag ->
                                navController.navigate(Routes.search(query = tag, tab = "events"))
                            },
                            onSnoClick = { targetSnoId ->
                                navController.navigate(Routes.snoDetail(targetSnoId))
                            },
                            onUserClick = { userId ->
                                navController.navigate(Routes.publicProfile(userId))
                            },
                            onActivityHistoryClick = { targetEventId, title ->
                                navController.navigate(Routes.eventActivity(targetEventId, title))
                            },
                            onDeleted = { message ->
                                navController.previousBackStackEntry?.let { previous ->
                                    when (previous.destination.route) {
                                        Routes.HOME -> previous.savedStateHandle[Routes.ResultKeys.HOME_MESSAGE] = message
                                        Routes.SNO_LIST -> previous.savedStateHandle[Routes.ResultKeys.SNO_LIST_MESSAGE] = message
                                        Routes.SNO_DETAIL -> previous.savedStateHandle[Routes.ResultKeys.SNO_DETAIL_MESSAGE] = message
                                        Routes.PROFILE,
                                        Routes.PROFILE_EVENTS,
                                        -> previous.savedStateHandle[Routes.ResultKeys.PROFILE_MESSAGE] = message
                                    }
                                }
                                navController.popBackStack()
                            },
                        )
                    }
                }

                composable(
                    route = Routes.POST_DETAIL,
                    arguments =
                        listOf(
                            navArgument("postId") { type = NavType.StringType },
                            navArgument("focusComments") {
                                type = NavType.BoolType
                                defaultValue = false
                            },
                        ),
                    deepLinks = Routes.DeepLink.post,
                ) {
                    if (!hasSession) {
                        LaunchedEffect(Unit) {
                            navController.navigate(Routes.LOGIN) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else {
                        PostDetailScreen(
                            onBackClick = { navController.popBackStack() },
                            onEventClick = { eventId -> navController.navigate(Routes.eventDetail(eventId)) },
                            onUserClick = { userId -> navController.navigate(Routes.publicProfile(userId)) },
                            onSnoClick = { snoId -> navController.navigate(Routes.snoDetail(snoId)) },
                            onActivityHistoryClick = { targetPostId, title ->
                                navController.navigate(Routes.activityHistory("POST", targetPostId, title))
                            },
                            onMediaClick = { postId, index -> navController.navigate(Routes.postMedia(postId, index)) },
                            onDeleted = { message ->
                                navController.previousBackStackEntry?.let { previous ->
                                    when (previous.destination.route) {
                                        Routes.HOME -> previous.savedStateHandle[Routes.ResultKeys.HOME_MESSAGE] = message
                                        Routes.SNO_DETAIL -> previous.savedStateHandle[Routes.ResultKeys.SNO_DETAIL_MESSAGE] = message
                                        Routes.PROFILE,
                                        Routes.PROFILE_EVENTS,
                                        -> previous.savedStateHandle[Routes.ResultKeys.PROFILE_MESSAGE] = message
                                        Routes.PUBLIC_PROFILE ->
                                            previous.savedStateHandle[Routes.ResultKeys.PUBLIC_PROFILE_MESSAGE] = message
                                    }
                                }
                                navController.popBackStack()
                            },
                        )
                    }
                }

                composable(
                    route = Routes.POST_MEDIA,
                    arguments =
                        listOf(
                            navArgument("postId") { type = NavType.StringType },
                            navArgument("index") {
                                type = NavType.IntType
                                defaultValue = 0
                            },
                        ),
                ) {
                    if (!hasSession) {
                        LaunchedEffect(Unit) {
                            navController.navigate(Routes.LOGIN) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else {
                        PostMediaViewerScreen(
                            onBackClick = { navController.popBackStack() },
                        )
                    }
                }

                composable(
                    route = Routes.CREATE_POST,
                    arguments =
                        listOf(
                            navArgument("targetType") {
                                type = NavType.StringType
                                defaultValue = Routes.CREATE_POST_TARGET_USER
                            },
                            navArgument("targetId") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                            navArgument("attachedEventId") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                        ),
                ) { backStackEntry ->
                    val targetType = backStackEntry.arguments?.getString("targetType") ?: Routes.CREATE_POST_TARGET_USER
                    val targetId = backStackEntry.arguments?.getString("targetId").orEmpty()
                    val attachedEventId = backStackEntry.arguments?.getString("attachedEventId").orEmpty()

                    if (!hasSession) {
                        LaunchedEffect(Unit) {
                            pendingDeepLink =
                                Routes.createPost(
                                    targetType = targetType,
                                    targetId = targetId,
                                    attachedEventId = attachedEventId,
                                )
                            navController.navigate(Routes.LOGIN) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else {
                        CreatePostScreen(
                            onBackClick = { navController.popBackStack() },
                            onCreated = { _, message ->
                                navController.previousBackStackEntry?.let { previous ->
                                    when (previous.destination.route) {
                                        Routes.HOME -> previous.savedStateHandle[Routes.ResultKeys.HOME_MESSAGE] = message
                                        Routes.PROFILE,
                                        Routes.PROFILE_EVENTS,
                                        -> previous.savedStateHandle[Routes.ResultKeys.PROFILE_MESSAGE] = message
                                        Routes.SNO_DETAIL -> previous.savedStateHandle[Routes.ResultKeys.SNO_DETAIL_MESSAGE] = message
                                    }
                                }
                                navController.popBackStack()
                            },
                        )
                    }
                }

                // ── Edit Post ───────────────────────────────
                composable(
                    route = Routes.EDIT_POST,
                    arguments =
                        listOf(
                            navArgument("postId") { type = NavType.StringType },
                        ),
                ) {
                    if (!hasSession) {
                        LaunchedEffect(Unit) {
                            navController.navigate(Routes.LOGIN) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else {
                        ru.yasno.app.ui.screen.social.EditPostScreen(
                            onBack = { navController.popBackStack() },
                            onSaved = {
                                navController.previousBackStackEntry?.savedStateHandle
                                    ?.set(Routes.ResultKeys.HOME_MESSAGE, "Публикация обновлена")
                                navController.popBackStack()
                            },
                        )
                    }
                }

                // ── SNO List ────────────────────────────────
                composable(Routes.SNO_LIST) {
                    val snoListMessage by it.savedStateHandle
                        .getStateFlow<String?>(Routes.ResultKeys.SNO_LIST_MESSAGE, null)
                        .collectAsState()
                    SnoListScreen(
                        onSnoClick = { snoId ->
                            navController.navigate(Routes.snoDetail(snoId))
                        },
                        onCreateSnoClick = {
                            navController.navigate(Routes.CREATE_SNO)
                        },
                        externalMessage = snoListMessage,
                        onExternalMessageConsumed = {
                            it.savedStateHandle[Routes.ResultKeys.SNO_LIST_MESSAGE] = null
                        },
                    )
                }

                // ── SNO Detail ──────────────────────────────
                composable(
                    route = Routes.SNO_DETAIL,
                    arguments = listOf(navArgument("snoId") { type = NavType.StringType }),
                    deepLinks = Routes.DeepLink.sno,
                ) { backStackEntry ->
                    val snoId = backStackEntry.arguments?.getString("snoId") ?: ""

                    if (!hasSession) {
                        LaunchedEffect(Unit) {
                            pendingDeepLink = Routes.snoDetail(snoId)
                            navController.navigate(Routes.LOGIN) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else if (snoId.isBlank()) {
                        LaunchedEffect(Unit) {
                            Timber.w("Deep link: empty snoId, redirecting to home")
                            navController.navigate(Routes.HOME) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else {
                        val snoDetailMessage by backStackEntry.savedStateHandle
                            .getStateFlow<String?>(Routes.ResultKeys.SNO_DETAIL_MESSAGE, null)
                            .collectAsState()
                        SnoDetailScreen(
                            onBackClick = { navController.popBackStack() },
                            onEventClick = { eventId ->
                                navController.navigate(Routes.eventDetail(eventId))
                            },
                            onCreateEventClick = { targetSnoId ->
                                navController.navigate(Routes.createEvent(targetSnoId))
                            },
                            onCreatePostClick = { targetSnoId ->
                                navController.navigate(
                                    Routes.createPost(
                                        targetType = Routes.CREATE_POST_TARGET_SNO,
                                        targetId = targetSnoId,
                                    ),
                                )
                            },
                            onManageMembersClick = { targetSnoId ->
                                navController.navigate(Routes.snoMembersManagement(targetSnoId))
                            },
                            onSnoEventsClick = { targetSnoId ->
                                navController.navigate(Routes.search(tab = "events", snoId = targetSnoId))
                            },
                            onSnoMembersClick = { targetSnoId ->
                                navController.navigate(Routes.snoPeople(targetSnoId, tab = "members"))
                            },
                            onSnoSubscribersClick = { targetSnoId ->
                                navController.navigate(Routes.snoPeople(targetSnoId, tab = "subscribers"))
                            },
                            onCabinetClick = { targetSnoId ->
                                navController.navigate(Routes.snoCabinet(targetSnoId))
                            },
                            onPostClick = { postId ->
                                navController.navigate(Routes.postDetail(postId))
                            },
                            onPostCommentClick = { postId ->
                                navController.navigate(Routes.postDetail(postId, focusComments = true))
                            },
                            onUserClick = { userId ->
                                navController.navigate(Routes.publicProfile(userId))
                            },
                            onMessageUserClick = { userId ->
                                navController.navigate(Routes.messages(userId))
                            },
                            onChatClick = { chatId ->
                                navController.navigate(Routes.chat(chatId))
                            },
                            onMediaClick = { postId, index ->
                                navController.navigate(Routes.postMedia(postId, index))
                            },
                            onActivityHistoryClick = { targetSnoId, title ->
                                navController.navigate(Routes.snoActivity(targetSnoId, title))
                            },
                            externalMessage = snoDetailMessage,
                            onExternalMessageConsumed = {
                                backStackEntry.savedStateHandle[Routes.ResultKeys.SNO_DETAIL_MESSAGE] = null
                            },
                        )
                    }
                }

                composable(
                    route = Routes.SNO_CABINET,
                    arguments =
                        listOf(
                            navArgument("snoId") { type = NavType.StringType },
                            navArgument("tab") {
                                type = NavType.StringType
                                defaultValue = "overview"
                            },
                        ),
                ) { backStackEntry ->
                    val snoId = backStackEntry.arguments?.getString("snoId") ?: ""
                    if (!hasSession) {
                        LaunchedEffect(Unit) {
                            pendingDeepLink = Routes.snoCabinet(snoId)
                            navController.navigate(Routes.LOGIN) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else {
                        SnoCabinetScreen(
                            onBackClick = { navController.popBackStack() },
                            onCreatePostClick = { targetSnoId ->
                                navController.navigate(
                                    Routes.createPost(
                                        targetType = Routes.CREATE_POST_TARGET_SNO,
                                        targetId = targetSnoId,
                                    ),
                                )
                            },
                            onCreateEventClick = { targetSnoId ->
                                navController.navigate(Routes.createEvent(targetSnoId))
                            },
                            onEditEventClick = { eventId ->
                                navController.navigate(Routes.editEvent(eventId))
                            },
                            onPostClick = { postId ->
                                navController.navigate(Routes.postDetail(postId))
                            },
                            onAuditClick = { targetSnoId ->
                                navController.navigate(Routes.snoAudit(targetSnoId))
                            },
                        )
                    }
                }

                composable(
                    route = Routes.SNO_AUDIT,
                    arguments = listOf(navArgument("snoId") { type = NavType.StringType }),
                ) { backStackEntry ->
                    val snoId = backStackEntry.arguments?.getString("snoId") ?: ""
                    if (!hasSession) {
                        LaunchedEffect(Unit) {
                            pendingDeepLink = Routes.snoAudit(snoId)
                            navController.navigate(Routes.LOGIN) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else {
                        SnoAuditScreen(onBackClick = { navController.popBackStack() })
                    }
                }

                composable(
                    route = Routes.SNO_PEOPLE,
                    arguments =
                        listOf(
                            navArgument("snoId") { type = NavType.StringType },
                            navArgument("tab") {
                                type = NavType.StringType
                                defaultValue = "members"
                            },
                        ),
                ) {
                    SnoPeopleScreen(
                        onBackClick = { navController.popBackStack() },
                        onUserClick = { userId -> navController.navigate(Routes.publicProfile(userId)) },
                    )
                }

                // ── SNO Members Management ─────────────────
                composable(
                    route = Routes.SNO_MEMBERS_MANAGEMENT,
                    arguments = listOf(navArgument("snoId") { type = NavType.StringType }),
                ) { backStackEntry ->
                    val snoId = backStackEntry.arguments?.getString("snoId") ?: ""

                    if (!hasSession) {
                        LaunchedEffect(Unit) {
                            pendingDeepLink = Routes.snoMembersManagement(snoId)
                            navController.navigate(Routes.LOGIN) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else if (snoId.isBlank()) {
                        LaunchedEffect(Unit) {
                            Timber.w("SNO members: empty snoId, redirecting to SNO list")
                            navController.navigate(Routes.SNO_LIST) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else {
                        SnoMembersManagementScreen(
                            onBackClick = { navController.popBackStack() },
                            onOwnershipTransferred = { message ->
                                navController.previousBackStackEntry
                                    ?.savedStateHandle
                                    ?.set(Routes.ResultKeys.SNO_DETAIL_MESSAGE, message)
                                navController.popBackStack()
                            },
                        )
                    }
                }

                // ── Profile ─────────────────────────────────
                composable(
                    route = Routes.PROFILE,
                    deepLinks = Routes.DeepLink.profile,
                ) {
                    val profileMessage by it.savedStateHandle
                        .getStateFlow<String?>(Routes.ResultKeys.PROFILE_MESSAGE, null)
                        .collectAsState()
                    if (!hasSession) {
                        LaunchedEffect(Unit) {
                            pendingDeepLink = Routes.PROFILE
                            navController.navigate(Routes.LOGIN) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else {
                        ProfileScreen(
                            onSettingsClick = {
                                navController.navigate(Routes.SETTINGS)
                            },
                            onEditProfileClick = {
                                navController.navigate(Routes.EDIT_PROFILE)
                            },
                            onNotificationsClick = {
                                navController.navigate(Routes.NOTIFICATIONS)
                            },
                            onEventClick = { eventId ->
                                navController.navigate(Routes.eventDetail(eventId))
                            },
                            onUserClick = { userId ->
                                navController.navigate(Routes.publicProfile(userId))
                            },
                            onSnoClick = { snoId ->
                                navController.navigate(Routes.snoDetail(snoId))
                            },
                            onPostClick = { postId ->
                                navController.navigate(Routes.postDetail(postId))
                            },
                            onPostCommentClick = { postId ->
                                navController.navigate(Routes.postDetail(postId, focusComments = true))
                            },
                            onMessageUserClick = { userId ->
                                navController.navigate(Routes.messages(userId))
                            },
                            onMediaClick = { postId, index ->
                                navController.navigate(Routes.postMedia(postId, index))
                            },
                            onCreateEventClick = {
                                navController.navigate(Routes.createEvent())
                            },
                            onCreatePostClick = {
                                navController.navigate(Routes.createPost())
                            },
                            onProfilePostsClick = {
                                navController.navigate(Routes.profilePosts())
                            },
                            onProfileEventsClick = {
                                navController.navigate(Routes.profileEvents())
                            },
                            onProfileRegisteredEventsClick = {
                                navController.navigate(Routes.profileRegisteredEvents())
                            },
                            onProfileSnoClick = {
                                navController.navigate(Routes.profileSno())
                            },
                            externalMessage = profileMessage,
                            onExternalMessageConsumed = {
                                it.savedStateHandle[Routes.ResultKeys.PROFILE_MESSAGE] = null
                            },
                        )
                    }
                }

                composable(
                    route = Routes.PROFILE_POSTS,
                ) {
                    if (!hasSession) {
                        LaunchedEffect(Unit) {
                            pendingDeepLink = Routes.profilePosts()
                            navController.navigate(Routes.LOGIN) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else {
                        ProfileSectionScreen(
                            section = ProfileSection.POSTS,
                            onBackClick = { navController.popBackStack() },
                            onEventClick = { eventId ->
                                navController.navigate(Routes.eventDetail(eventId))
                            },
                            onUserClick = { userId ->
                                navController.navigate(Routes.publicProfile(userId))
                            },
                            onSnoClick = { snoId ->
                                navController.navigate(Routes.snoDetail(snoId))
                            },
                            onPostClick = { postId ->
                                navController.navigate(Routes.postDetail(postId))
                            },
                            onPostCommentClick = { postId ->
                                navController.navigate(Routes.postDetail(postId, focusComments = true))
                            },
                            onMessageUserClick = { userId ->
                                navController.navigate(Routes.messages(userId))
                            },
                            onMediaClick = { postId, index ->
                                navController.navigate(Routes.postMedia(postId, index))
                            },
                        )
                    }
                }

                composable(
                    route = Routes.PROFILE_EVENTS,
                    deepLinks = Routes.DeepLink.profileEvents,
                ) {
                    if (!hasSession) {
                        LaunchedEffect(Unit) {
                            pendingDeepLink = Routes.profileEvents()
                            navController.navigate(Routes.LOGIN) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else {
                        ProfileSectionScreen(
                            section = ProfileSection.MY_EVENTS,
                            onBackClick = { navController.popBackStack() },
                            onEventClick = { eventId ->
                                navController.navigate(Routes.eventDetail(eventId))
                            },
                            onUserClick = { userId ->
                                navController.navigate(Routes.publicProfile(userId))
                            },
                            onSnoClick = { snoId ->
                                navController.navigate(Routes.snoDetail(snoId))
                            },
                            onPostClick = { postId ->
                                navController.navigate(Routes.postDetail(postId))
                            },
                            onPostCommentClick = { postId ->
                                navController.navigate(Routes.postDetail(postId, focusComments = true))
                            },
                            onMessageUserClick = { userId ->
                                navController.navigate(Routes.messages(userId))
                            },
                            onMediaClick = { postId, index ->
                                navController.navigate(Routes.postMedia(postId, index))
                            },
                        )
                    }
                }

                composable(
                    route = Routes.PROFILE_REGISTERED_EVENTS,
                ) {
                    if (!hasSession) {
                        LaunchedEffect(Unit) {
                            pendingDeepLink = Routes.profileRegisteredEvents()
                            navController.navigate(Routes.LOGIN) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else {
                        ProfileSectionScreen(
                            section = ProfileSection.REGISTERED_EVENTS,
                            onBackClick = { navController.popBackStack() },
                            onEventClick = { eventId ->
                                navController.navigate(Routes.eventDetail(eventId))
                            },
                            onUserClick = { userId ->
                                navController.navigate(Routes.publicProfile(userId))
                            },
                            onSnoClick = { snoId ->
                                navController.navigate(Routes.snoDetail(snoId))
                            },
                            onPostClick = { postId ->
                                navController.navigate(Routes.postDetail(postId))
                            },
                            onPostCommentClick = { postId ->
                                navController.navigate(Routes.postDetail(postId, focusComments = true))
                            },
                            onMessageUserClick = { userId ->
                                navController.navigate(Routes.messages(userId))
                            },
                            onMediaClick = { postId, index ->
                                navController.navigate(Routes.postMedia(postId, index))
                            },
                        )
                    }
                }

                composable(
                    route = Routes.PROFILE_SNO,
                ) {
                    if (!hasSession) {
                        LaunchedEffect(Unit) {
                            pendingDeepLink = Routes.profileSno()
                            navController.navigate(Routes.LOGIN) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else {
                        ProfileSectionScreen(
                            section = ProfileSection.SNO,
                            onBackClick = { navController.popBackStack() },
                            onEventClick = { eventId ->
                                navController.navigate(Routes.eventDetail(eventId))
                            },
                            onUserClick = { userId ->
                                navController.navigate(Routes.publicProfile(userId))
                            },
                            onSnoClick = { snoId ->
                                navController.navigate(Routes.snoDetail(snoId))
                            },
                            onPostClick = { postId ->
                                navController.navigate(Routes.postDetail(postId))
                            },
                            onPostCommentClick = { postId ->
                                navController.navigate(Routes.postDetail(postId, focusComments = true))
                            },
                            onMessageUserClick = { userId ->
                                navController.navigate(Routes.messages(userId))
                            },
                            onMediaClick = { postId, index ->
                                navController.navigate(Routes.postMedia(postId, index))
                            },
                        )
                    }
                }

                composable(
                    route = Routes.PUBLIC_PROFILE,
                    arguments = listOf(navArgument("userId") { type = NavType.StringType }),
                    deepLinks = Routes.DeepLink.publicProfile,
                ) { backStackEntry ->
                    val userId = backStackEntry.arguments?.getString("userId") ?: ""

                    if (!hasSession) {
                        LaunchedEffect(Unit) {
                            pendingDeepLink = Routes.publicProfile(userId)
                            navController.navigate(Routes.LOGIN) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else if (userId.isBlank()) {
                        LaunchedEffect(Unit) {
                            Timber.w("Public profile: empty userId, redirecting to profile")
                            navController.navigate(Routes.PROFILE) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else {
                        val publicProfileMessage by backStackEntry.savedStateHandle
                            .getStateFlow<String?>(Routes.ResultKeys.PUBLIC_PROFILE_MESSAGE, null)
                            .collectAsState()
                        PublicProfileScreen(
                            onBackClick = { navController.popBackStack() },
                            onEventClick = { eventId -> navController.navigate(Routes.eventDetail(eventId)) },
                            onPostClick = { postId -> navController.navigate(Routes.postDetail(postId)) },
                            onPostCommentClick = { postId ->
                                navController.navigate(Routes.postDetail(postId, focusComments = true))
                            },
                            onUserClick = { targetUserId ->
                                navController.navigate(Routes.publicProfile(targetUserId))
                            },
                            onSnoClick = { snoId ->
                                navController.navigate(Routes.snoDetail(snoId))
                            },
                            onMessageUserClick = { targetUserId ->
                                navController.navigate(Routes.messages(targetUserId))
                            },
                            onMediaClick = { postId, index ->
                                navController.navigate(Routes.postMedia(postId, index))
                            },
                            onActivityHistoryClick = { targetUserId, title ->
                                navController.navigate(Routes.userActivity(targetUserId, title))
                            },
                            externalMessage = publicProfileMessage,
                            onExternalMessageConsumed = {
                                backStackEntry.savedStateHandle[Routes.ResultKeys.PUBLIC_PROFILE_MESSAGE] = null
                            },
                        )
                    }
                }

                composable(Routes.CHANGE_PASSWORD) {
                    ChangePasswordScreen(
                        onBackClick = { navController.popBackStack() },
                        onPasswordChanged = { message ->
                            navController.previousBackStackEntry
                                ?.savedStateHandle
                                ?.set(Routes.ResultKeys.PROFILE_MESSAGE, message)
                            navController.popBackStack()
                        },
                    )
                }

                composable(Routes.EDIT_PROFILE) {
                    if (!hasSession) {
                        LaunchedEffect(Unit) {
                            pendingDeepLink = Routes.EDIT_PROFILE
                            navController.navigate(Routes.LOGIN) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else {
                        EditProfileScreen(
                            onBackClick = { navController.popBackStack() },
                            onSaved = { message ->
                                navController.previousBackStackEntry
                                    ?.savedStateHandle
                                    ?.set(Routes.ResultKeys.PROFILE_MESSAGE, message)
                                navController.popBackStack()
                            },
                        )
                    }
                }

                composable(Routes.SETTINGS) {
                    if (!hasSession) {
                        LaunchedEffect(Unit) {
                            pendingDeepLink = Routes.SETTINGS
                            navController.navigate(Routes.LOGIN) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else {
                        SettingsScreen(
                            onBackClick = { navController.popBackStack() },
                            onChangePasswordClick = { navController.navigate(Routes.CHANGE_PASSWORD) },
                            onLinkedAccountsClick = { navController.navigate(Routes.LINKED_ACCOUNTS) },
                            onLoggedOut = {
                                navController.navigate(Routes.LOGIN) {
                                    popUpTo(0) { inclusive = true }
                                    launchSingleTop = true
                                }
                            },
                        )
                    }
                }

                composable(Routes.LINKED_ACCOUNTS) {
                    if (!hasSession) {
                        LaunchedEffect(Unit) {
                            pendingDeepLink = Routes.LINKED_ACCOUNTS
                            navController.navigate(Routes.LOGIN) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else {
                        LinkedAccountsScreen(onBackClick = { navController.popBackStack() })
                    }
                }

                // ── Search ──────────────────────────────────
                composable(
                    route = Routes.SEARCH,
                    arguments =
                        listOf(
                            navArgument("query") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                            navArgument("tab") {
                                type = NavType.StringType
                                defaultValue = "events"
                            },
                            navArgument("snoId") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                        ),
                ) {
                    SearchScreen(
                        onBackClick = { navController.popBackStack() },
                        onEventClick = { eventId ->
                            navController.navigate(Routes.eventDetail(eventId))
                        },
                        onSnoClick = { snoId ->
                            navController.navigate(Routes.snoDetail(snoId))
                        },
                        onUserClick = { userId ->
                            navController.navigate(Routes.publicProfile(userId))
                        },
                    )
                }

                // ── Notifications ───────────────────────────
                composable(Routes.NOTIFICATIONS) {
                    NotificationsScreen(
                        onBackClick = { navController.popBackStack() },
                        onTargetClick = { notification ->
                            when (notification.targetType.uppercase()) {
                                "EVENT" -> navController.navigate(Routes.eventDetail(notification.targetId))
                                "POST" -> navController.navigate(Routes.postDetail(notification.targetId))
                                "CHAT" -> navController.navigate(Routes.chat(notification.targetId))
                                "SNO" -> navController.navigate(Routes.snoDetail(notification.targetId))
                                "USER" -> navController.navigate(Routes.publicProfile(notification.targetId))
                                "MODERATION_CASE" -> navController.navigate(Routes.moderationCase(notification.targetId))
                            }
                        },
                        onNotificationsChanged = notificationBadgeVm::refresh,
                    )
                }

                composable(
                    route = Routes.ACTIVITY_HISTORY,
                    arguments =
                        listOf(
                            navArgument("scopeType") { type = NavType.StringType },
                            navArgument("scopeId") { type = NavType.StringType },
                            navArgument("title") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                        ),
                ) { backStackEntry ->
                    val scopeType = backStackEntry.arguments?.getString("scopeType") ?: ""
                    val scopeId = backStackEntry.arguments?.getString("scopeId") ?: ""
                    val title = backStackEntry.arguments?.getString("title") ?: ""

                    if (!hasSession) {
                        LaunchedEffect(Unit) {
                            pendingDeepLink = Routes.activityHistory(scopeType, scopeId, title)
                            navController.navigate(Routes.LOGIN) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    } else {
                        ActivityHistoryScreen(
                            onBackClick = { navController.popBackStack() },
                        )
                    }
                }

                // ── Moderation Case ─────────────────────────
                composable(
                    route = Routes.MODERATION_CASE,
                    arguments = listOf(navArgument("caseId") { type = NavType.StringType }),
                    deepLinks = Routes.DeepLink.moderationCase,
                ) {
                    ModerationCaseScreen(
                        onBackClick = { navController.popBackStack() },
                        onTargetClick = { targetType, targetId ->
                            when (targetType.uppercase()) {
                                "EVENT" -> navController.navigate(Routes.eventDetail(targetId))
                                "POST" -> navController.navigate(Routes.postDetail(targetId))
                                "CHAT", "CHAT_MESSAGE" -> navController.navigate(Routes.chat(targetId))
                                "SNO" -> navController.navigate(Routes.snoDetail(targetId))
                                "USER" -> navController.navigate(Routes.publicProfile(targetId))
                            }
                        },
                    )
                }

                // ── Create Event ────────────────────────────
                composable(
                    route = Routes.CREATE_EVENT,
                    arguments =
                        listOf(
                            navArgument("snoId") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                            navArgument("eventId") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                        ),
                ) { backStackEntry ->
                    val editingEventId = backStackEntry.arguments?.getString("eventId").orEmpty()
                    CreateEventScreen(
                        onBackClick = { navController.popBackStack() },
                        onPublished = { message ->
                            if (editingEventId.isNotBlank()) {
                                navController.navigate(Routes.eventDetail(editingEventId)) {
                                    popUpTo(Routes.CREATE_EVENT) { inclusive = true }
                                    launchSingleTop = true
                                }
                            } else {
                                navController.previousBackStackEntry?.let { previous ->
                                    when (previous.destination.route) {
                                        Routes.HOME -> previous.savedStateHandle[Routes.ResultKeys.HOME_MESSAGE] = message
                                        Routes.SNO_LIST -> previous.savedStateHandle[Routes.ResultKeys.SNO_LIST_MESSAGE] = message
                                        Routes.SNO_DETAIL -> previous.savedStateHandle[Routes.ResultKeys.SNO_DETAIL_MESSAGE] = message
                                    }
                                }
                                navController.popBackStack()
                            }
                        },
                    )
                }

                // ── Create SNO ──────────────────────────────
                composable(Routes.CREATE_SNO) {
                    CreateSnoScreen(
                        onBackClick = { navController.popBackStack() },
                        onCreated = { snoId, message ->
                            navController.navigate(Routes.snoDetail(snoId)) {
                                popUpTo(Routes.CREATE_SNO) { inclusive = true }
                                launchSingleTop = true
                            }
                            navController.currentBackStackEntry
                                ?.savedStateHandle
                                ?.set(Routes.ResultKeys.SNO_DETAIL_MESSAGE, message)
                        },
                    )
                }
            }
        }
    }
}
