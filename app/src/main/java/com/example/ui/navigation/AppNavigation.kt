package com.example.ui.navigation

import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.example.ui.components.LocalTabReselectEvent
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
import com.example.data.JkAnimeRepository
import com.example.model.AnimeProvider
import com.example.model.AppWallpaperConfig
import com.example.model.LaunchDeepLink
import com.example.model.UserPreferences
import com.example.model.UserProfile
import com.example.notifications.PremiereAlertScheduler
import com.example.ui.components.AppWallpaperLayer
import com.example.ui.components.CloudflareUnlockDialog
import com.example.ui.components.LocalAnimatedVisibilityScope
import com.example.ui.components.LocalAppWallpaperConfig
import com.example.ui.components.LocalPipController
import com.example.ui.components.LocalSharedTransitionScope
import com.example.ui.screens.AnimeDetailScreen
import com.example.ui.screens.CommunityScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LaunchProfileGateScreen
import com.example.ui.screens.NewsScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.ScheduleScreen
import com.example.ui.viewmodel.AnimeDetailViewModel
import com.example.ui.viewmodel.CommunityViewModel
import com.example.ui.viewmodel.ExploreViewModel
import com.example.ui.viewmodel.HistoryViewModel
import com.example.ui.viewmodel.HomeViewModel
import com.example.ui.viewmodel.JkAnimeViewModelFactory
import com.example.ui.viewmodel.NewsViewModel
import com.example.ui.viewmodel.PlayerViewModel
import com.example.ui.viewmodel.ScheduleViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
object HomeRoute

@Serializable
object ExploreRoute

@Serializable
object ScheduleRoute

@Serializable
object HistoryRoute

@Serializable
object CommunityRoute

@Serializable
object NewsRoute

@Serializable
data class AnimeDetailRoute(
    val slug: String,
    val providerId: String = AnimeProvider.JKANIME.id
)

@Serializable
data class PlayerRoute(
    val slug: String,
    val episodeNumber: Int,
    val animeTitle: String = "",
    val coverUrl: String = "",
    val providerId: String = AnimeProvider.JKANIME.id,
    val episodeUrl: String = ""
)

private data class TopLevelDestination(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val TOP_DESTINATIONS = listOf(
    TopLevelDestination(
        route = HomeRoute,
        labelRes = R.string.nav_home,
        selectedIcon = Icons.Rounded.Home,
        unselectedIcon = Icons.Outlined.Home,
        testTag = "nav_home"
    ),
    TopLevelDestination(
        route = ExploreRoute,
        labelRes = R.string.nav_explore,
        selectedIcon = Icons.Rounded.Explore,
        unselectedIcon = Icons.Outlined.Explore,
        testTag = "nav_explore"
    ),
    TopLevelDestination(
        route = ScheduleRoute,
        labelRes = R.string.nav_schedule,
        selectedIcon = Icons.Rounded.CalendarMonth,
        unselectedIcon = Icons.Outlined.CalendarMonth,
        testTag = "nav_schedule"
    ),
    TopLevelDestination(
        route = NewsRoute,
        labelRes = R.string.nav_news,
        selectedIcon = Icons.Rounded.Newspaper,
        unselectedIcon = Icons.Outlined.Newspaper,
        testTag = "nav_news"
    ),
    TopLevelDestination(
        route = CommunityRoute,
        labelRes = R.string.nav_community,
        selectedIcon = Icons.Rounded.Forum,
        unselectedIcon = Icons.Outlined.Forum,
        testTag = "nav_community"
    ),
    TopLevelDestination(
        route = HistoryRoute,
        labelRes = R.string.nav_history,
        selectedIcon = Icons.Rounded.History,
        unselectedIcon = Icons.Outlined.History,
        testTag = "nav_history"
    )
)

@Composable
fun KitsuneApp(
    repository: JkAnimeRepository,
    deepLinkState: StateFlow<LaunchDeepLink?> = remember { MutableStateFlow(null) },
    onConsumeDeepLink: () -> Unit = {}
) {
    val defaultProfile = remember { UserProfile("default", "Otaku", "kitsune") }
    val profiles by (repository.profiles ?: flowOf(listOf(defaultProfile)))
        .collectAsStateWithLifecycle(initialValue = listOf(defaultProfile))
    val activeProfile by (repository.activeProfile ?: flowOf(defaultProfile))
        .collectAsStateWithLifecycle(initialValue = defaultProfile)
    val prefsFlow: Flow<UserPreferences?> = remember(repository) {
        repository.userPreferences ?: flowOf(UserPreferences())
    }
    val userPreferencesOrNull by prefsFlow.collectAsStateWithLifecycle(initialValue = null)
    val preferencesReady = userPreferencesOrNull != null
    val prefs = userPreferencesOrNull ?: UserPreferences()
    val pendingDeepLink by deepLinkState.collectAsStateWithLifecycle()
    val appContext = LocalContext.current.applicationContext

    var showLaunchGate by rememberSaveable { mutableStateOf(true) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(pendingDeepLink) {
        if (pendingDeepLink != null) {
            showLaunchGate = false
        }
    }

    LaunchedEffect(prefs.premiereAlertsEnabled, prefs.followedPremiereAnimes) {
        if (prefs.premiereAlertsEnabled || prefs.followedPremiereAnimes.isNotEmpty()) {
            PremiereAlertScheduler.schedulePeriodic(appContext)
            repository.syncPremiereScheduleAlerts(fetchIfMissing = true)
        } else {
            PremiereAlertScheduler.cancelPeriodic(appContext)
        }
    }

    DisposableEffect(repository) {
        onDispose {
            repository.cloudflareBridge.destroy()
        }
    }

    val wallpaperConfig = remember(prefs.appWallpaperUri, prefs.appWallpaperDimAlpha) {
        AppWallpaperConfig(
            wallpaperSource = prefs.appWallpaperUri,
            dimAlpha = prefs.appWallpaperDimAlpha
        )
    }

    val wallpaperLuminance by androidx.compose.runtime.produceState(
        initialValue = 0.12f,
        key1 = prefs.appWallpaperUri
    ) {
        value = if (prefs.appWallpaperUri.isBlank()) {
            0.12f
        } else {
            com.example.data.AppWallpaperStorage.estimateLuminance(appContext, prefs.appWallpaperUri)
        }
    }
    val isLightWallpaper = wallpaperConfig.isEnabled && wallpaperLuminance >= 0.56f
    val baseScheme = MaterialTheme.colorScheme
    val adaptedColorScheme = remember(baseScheme, wallpaperConfig.isEnabled, isLightWallpaper) {
        if (!wallpaperConfig.isEnabled) {
            baseScheme
        } else if (isLightWallpaper) {
            baseScheme.copy(
                onBackground = Color(0xFF0E1320),
                onSurface = Color(0xFF101626),
                onSurfaceVariant = Color(0xFF333D52),
                surface = Color(0xDDF4F6FC),
                surfaceVariant = Color(0xCCE3E8F5),
                outline = Color(0xFF7D89A6),
                outlineVariant = Color(0xFFBAC3D8)
            )
        } else {
            baseScheme.copy(
                onBackground = Color(0xFFF4F7FD),
                onSurface = Color(0xFFF2F5FC),
                onSurfaceVariant = Color(0xFFC2CADB),
                surface = baseScheme.surface.copy(alpha = 0.88f),
                surfaceVariant = baseScheme.surfaceVariant.copy(alpha = 0.82f)
            )
        }
    }

    CompositionLocalProvider(LocalAppWallpaperConfig provides wallpaperConfig) {
        MaterialTheme(
            colorScheme = adaptedColorScheme,
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes
        ) {
        AnimatedContent(
            targetState = showLaunchGate,
            transitionSpec = {
                (fadeIn(tween(420)) + scaleIn(initialScale = 0.96f, animationSpec = tween(420))) togetherWith
                    fadeOut(tween(300))
            },
            label = "launch_gate_to_app",
            modifier = Modifier.fillMaxSize()
        ) { inLaunchGate ->
            if (inLaunchGate) {
                LaunchProfileGateScreen(
                    profiles = profiles,
                    activeProfile = activeProfile,
                    hasCompletedOnboarding = prefs.hasCompletedOnboarding,
                    preferencesReady = preferencesReady,
                    onSelectProfile = { profileId ->
                        scope.launch {
                            repository.switchProfile(profileId)
                        }
                    },
                    onCreateProfile = { name, avatarKey, customAvatarPath, pin ->
                        scope.launch {
                            repository.createProfile(name, avatarKey, customAvatarPath, pin)
                        }
                    },
                    onUpdateProfile = { profileId, name, avatarKey, customAvatarPath, pinUpdate ->
                        scope.launch {
                            repository.updateProfile(profileId, name, avatarKey, customAvatarPath, pinUpdate)
                        }
                    },
                    onDeleteProfile = { profileId ->
                        scope.launch {
                            repository.deleteProfile(profileId)
                        }
                    },
                    onCompleteOnboarding = {
                        scope.launch {
                            repository.setOnboardingCompleted(true)
                        }
                    },
                    onSignInWithGoogle = {
                        scope.launch {
                            val cm = androidx.credentials.CredentialManager.create(appContext)
                            com.example.ui.components.GoogleAuthUiHelper.signInInteractive(appContext, cm)
                        }
                    },
                    onEnterApp = {
                        showLaunchGate = false
                    }
                )
            } else {
                KitsuneMainShell(
                    repository = repository,
                    deepLinkState = deepLinkState,
                    isLightWallpaper = isLightWallpaper,
                    onConsumeDeepLink = onConsumeDeepLink
                )
            }
        }
        }
    }
}

@Composable
private fun KitsuneMainShell(
    repository: JkAnimeRepository,
    deepLinkState: StateFlow<LaunchDeepLink?>,
    isLightWallpaper: Boolean = false,
    onConsumeDeepLink: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    val pendingDeepLink by deepLinkState.collectAsStateWithLifecycle()
    val pipController = LocalPipController.current
    val isInPipMode by (pipController?.isInPictureInPictureMode ?: remember { MutableStateFlow(false) })
        .collectAsStateWithLifecycle()

    var unlockRequest by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    LaunchedEffect(pendingDeepLink) {
        val link = pendingDeepLink ?: return@LaunchedEffect
        val handled = runCatching {
            when (link) {
                is LaunchDeepLink.OpenPlayer -> {
                    navController.navigate(
                        PlayerRoute(
                            slug = link.slug,
                            episodeNumber = link.episodeNumber,
                            animeTitle = link.animeTitle,
                            coverUrl = link.coverUrl,
                            providerId = link.providerId,
                            episodeUrl = link.episodeUrl
                        )
                    ) {
                        launchSingleTop = true
                    }
                }
                is LaunchDeepLink.OpenAnimeDetail -> {
                    navController.navigate(
                        AnimeDetailRoute(
                            slug = link.slug,
                            providerId = link.providerId
                        )
                    ) {
                        launchSingleTop = true
                    }
                }
                is LaunchDeepLink.OpenTab -> {
                    val targetRoute: Any = when (link.tabId) {
                        com.example.notifications.DeepLinkIntentHelper.TAB_EXPLORE -> ExploreRoute
                        com.example.notifications.DeepLinkIntentHelper.TAB_SCHEDULE -> ScheduleRoute
                        com.example.notifications.DeepLinkIntentHelper.TAB_HISTORY -> HistoryRoute
                        else -> HomeRoute
                    }
                    navController.navigate(targetRoute) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
                is LaunchDeepLink.PayPalReturn,
                is LaunchDeepLink.PayPalCancel -> Unit
            }
        }.isSuccess
        if (handled) {
            onConsumeDeepLink()
        }
    }

    unlockRequest?.let { (targetUrl, onUnlocked) ->
        CloudflareUnlockDialog(
            targetUrl = targetUrl,
            httpClient = repository.httpClient,
            onUnlocked = {
                unlockRequest = null
                onUnlocked()
            },
            onDismiss = { unlockRequest = null }
        )
    }

    val openCloudflareUnlock: (String, () -> Unit) -> Unit = { url, callback ->
        unlockRequest = url to callback
    }

    val bridgeActive by repository.cloudflareBridge.bridgeActive.collectAsStateWithLifecycle()
    val needsInteractive by repository.cloudflareBridge.needsInteractiveChallenge.collectAsStateWithLifecycle()

    val isTopLevel = currentDest?.let { dest ->
        dest.hasRoute<HomeRoute>() ||
            dest.hasRoute<ExploreRoute>() ||
            dest.hasRoute<ScheduleRoute>() ||
            dest.hasRoute<NewsRoute>() ||
            dest.hasRoute<CommunityRoute>() ||
            dest.hasRoute<HistoryRoute>()
    } ?: true

    fun navigateTopLevel(target: Any) {
        val alreadyHere = when (target) {
            is HomeRoute -> currentDest?.hasRoute<HomeRoute>() == true
            is ExploreRoute -> currentDest?.hasRoute<ExploreRoute>() == true
            is ScheduleRoute -> currentDest?.hasRoute<ScheduleRoute>() == true
            is NewsRoute -> currentDest?.hasRoute<NewsRoute>() == true
            is CommunityRoute -> currentDest?.hasRoute<CommunityRoute>() == true
            is HistoryRoute -> currentDest?.hasRoute<HistoryRoute>() == true
            else -> false
        }
        if (alreadyHere) return
        navController.navigate(target) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    var lastDetailNavAtMs by remember { mutableLongStateOf(0L) }
    var lastDetailNavKey by remember { mutableStateOf("") }
    fun navigateToAnimeDetail(slug: String, providerId: String) {
        val cleanSlug = slug.trim().trim('/')
        if (cleanSlug.isBlank()) return
        val targetKey = "${providerId.lowercase()}:$cleanSlug"
        val now = System.currentTimeMillis()
        if (targetKey == lastDetailNavKey && now - lastDetailNavAtMs < 450L) return
        val topEntry = navController.currentBackStackEntry
        if (topEntry?.destination?.hasRoute<AnimeDetailRoute>() == true) {
            val currentRoute = runCatching { topEntry.toRoute<AnimeDetailRoute>() }.getOrNull()
            if (currentRoute != null &&
                currentRoute.slug.equals(cleanSlug, ignoreCase = true) &&
                currentRoute.providerId.equals(providerId, ignoreCase = true)
            ) {
                return
            }
        }
        lastDetailNavKey = targetKey
        lastDetailNavAtMs = now
        navController.navigate(AnimeDetailRoute(cleanSlug, providerId))
    }

    val wallpaperConfig = LocalAppWallpaperConfig.current
    val navHaptics = LocalHapticFeedback.current
    var tabReselectEvent by remember { mutableStateOf("" to 0) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (wallpaperConfig.isEnabled) {
            AppWallpaperLayer(
                config = wallpaperConfig,
                isLightWallpaper = isLightWallpaper,
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(0.5f)
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(1f)
        ) {
            val useRail = maxWidth >= 600.dp
            val isCompactPhone = maxWidth < 360.dp

            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                containerColor = if (wallpaperConfig.isEnabled) {
                    Color.Transparent
                } else {
                    MaterialTheme.colorScheme.background
                },
                bottomBar = {
                    AnimatedVisibility(
                        visible = isTopLevel && !useRail && !isInPipMode,
                        enter = slideInVertically { it } + fadeIn(tween(220)),
                        exit = slideOutVertically { it } + fadeOut(tween(180))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(
                                    horizontal = if (isCompactPhone) 14.dp else 20.dp,
                                    vertical = 10.dp
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                                tonalElevation = 6.dp,
                                shadowElevation = 14.dp,
                                border = BorderStroke(
                                    width = 1.dp,
                                    brush = Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.24f),
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                        )
                                    )
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 560.dp)
                            ) {
                                NavigationBar(
                                    containerColor = Color.Transparent,
                                    tonalElevation = 0.dp,
                                    windowInsets = WindowInsets(0, 0, 0, 0),
                                    modifier = Modifier
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(
                                                    Color.White.copy(alpha = 0.06f),
                                                    Color.Transparent
                                                )
                                            )
                                        )
                                        .height(if (isCompactPhone) 62.dp else 66.dp)
                                ) {
                                    TOP_DESTINATIONS.forEach { dest ->
                                        val selected = when (dest.route) {
                                            is HomeRoute -> currentDest?.hasRoute<HomeRoute>() == true
                                            is ExploreRoute -> currentDest?.hasRoute<ExploreRoute>() == true
                                            is ScheduleRoute -> currentDest?.hasRoute<ScheduleRoute>() == true
                                            is NewsRoute -> currentDest?.hasRoute<NewsRoute>() == true
                                            is CommunityRoute -> currentDest?.hasRoute<CommunityRoute>() == true
                                            is HistoryRoute -> currentDest?.hasRoute<HistoryRoute>() == true
                                            else -> false
                                        }
                                        val labelText = stringResource(dest.labelRes)
                                        val iconScale by animateFloatAsState(
                                            targetValue = if (selected) 1.12f else 1f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            ),
                                            label = "bottom_nav_icon_scale"
                                        )
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = {
                                                navHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                if (selected) {
                                                    tabReselectEvent = dest.testTag to (tabReselectEvent.second + 1)
                                                } else {
                                                    navigateTopLevel(dest.route)
                                                }
                                            },
                                            alwaysShowLabel = false,
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                    contentDescription = labelText,
                                                    modifier = Modifier
                                                        .size(if (isCompactPhone) 22.dp else 24.dp)
                                                        .graphicsLayer {
                                                            scaleX = iconScale
                                                            scaleY = iconScale
                                                        }
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = labelText,
                                                    style = if (isCompactPhone) {
                                                        MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp)
                                                    } else {
                                                        MaterialTheme.typography.labelSmall
                                                    },
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                            ),
                                            modifier = Modifier.testTag(dest.testTag)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    AnimatedVisibility(
                        visible = isTopLevel && useRail && !isInPipMode,
                        enter = fadeIn(tween(220)),
                        exit = fadeOut(tween(180))
                    ) {
                        val railWidth = 84.dp
                        Surface(
                            shape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            tonalElevation = 4.dp,
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier.width(railWidth)
                        ) {
                            NavigationRail(
                                containerColor = Color.Transparent,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState()),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    TOP_DESTINATIONS.forEach { dest ->
                                        val selected = when (dest.route) {
                                            is HomeRoute -> currentDest?.hasRoute<HomeRoute>() == true
                                            is ExploreRoute -> currentDest?.hasRoute<ExploreRoute>() == true
                                            is ScheduleRoute -> currentDest?.hasRoute<ScheduleRoute>() == true
                                            is NewsRoute -> currentDest?.hasRoute<NewsRoute>() == true
                                            is CommunityRoute -> currentDest?.hasRoute<CommunityRoute>() == true
                                            is HistoryRoute -> currentDest?.hasRoute<HistoryRoute>() == true
                                            else -> false
                                        }
                                        val labelText = stringResource(dest.labelRes)
                                        val railIconScale by animateFloatAsState(
                                            targetValue = if (selected) 1.12f else 1f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            ),
                                            label = "rail_nav_icon_scale"
                                        )
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = {
                                                navHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                if (selected) {
                                                    tabReselectEvent = dest.testTag to (tabReselectEvent.second + 1)
                                                } else {
                                                    navigateTopLevel(dest.route)
                                                }
                                            },
                                            alwaysShowLabel = false,
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                    contentDescription = labelText,
                                                    modifier = Modifier.graphicsLayer {
                                                        scaleX = railIconScale
                                                        scaleY = railIconScale
                                                    }
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = labelText,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            colors = NavigationRailItemDefaults.colors(
                                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                            ),
                                            modifier = Modifier.testTag(dest.testTag)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    @OptIn(ExperimentalSharedTransitionApi::class)
                    SharedTransitionLayout(modifier = Modifier.weight(1f)) {
                        CompositionLocalProvider(
                            LocalSharedTransitionScope provides this,
                            LocalTabReselectEvent provides tabReselectEvent
                        ) {
                            NavHost(
                                navController = navController,
                                startDestination = HomeRoute,
                                enterTransition = {
                                    fadeIn(tween(175, easing = FastOutSlowInEasing)) +
                                        scaleIn(initialScale = 0.988f, animationSpec = tween(185, easing = FastOutSlowInEasing))
                                },
                                exitTransition = {
                                    fadeOut(tween(125, easing = FastOutSlowInEasing)) +
                                        scaleOut(targetScale = 0.994f, animationSpec = tween(125, easing = FastOutSlowInEasing))
                                },
                                popEnterTransition = {
                                    fadeIn(tween(170, easing = FastOutSlowInEasing)) +
                                        scaleIn(initialScale = 0.99f, animationSpec = tween(175, easing = FastOutSlowInEasing))
                                },
                                popExitTransition = {
                                    fadeOut(tween(125, easing = FastOutSlowInEasing))
                                },
                                modifier = Modifier.fillMaxSize()
                            ) {
                                composable<HomeRoute> {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        val vm: HomeViewModel = viewModel(
                                            factory = JkAnimeViewModelFactory(repository)
                                        )
                                        HomeScreen(
                                            viewModel = vm,
                                            onOpenAnime = { slug, providerId ->
                                                navigateToAnimeDetail(slug, providerId)
                                            },
                                            onPlayEpisode = { slug, ep, title, cover, providerId, epUrl ->
                                                navController.navigate(
                                                    PlayerRoute(
                                                        slug = slug,
                                                        episodeNumber = ep,
                                                        animeTitle = title,
                                                        coverUrl = cover,
                                                        providerId = providerId,
                                                        episodeUrl = epUrl
                                                    )
                                                )
                                            },
                                            onOpenSearch = { navigateTopLevel(ExploreRoute) },
                                            onOpenExplore = { navigateTopLevel(ExploreRoute) },
                                            onOpenSchedule = { navigateTopLevel(ScheduleRoute) },
                                            onOpenNews = { navigateTopLevel(NewsRoute) },
                                            onOpenGenre = { genreSlug ->
                                                vm.openGenreInExplore(genreSlug)
                                                navigateTopLevel(ExploreRoute)
                                            },
                                            onOpenCategory = { status, type ->
                                                vm.openCategoryInExplore(status, type)
                                                navigateTopLevel(ExploreRoute)
                                            },
                                            onUnlockCloudflare = openCloudflareUnlock,
                                            modifier = Modifier.statusBarsPadding()
                                        )
                                    }
                                }

                                composable<ExploreRoute> {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        val vm: ExploreViewModel = viewModel(
                                            factory = JkAnimeViewModelFactory(repository)
                                        )
                                        ExploreScreen(
                                            viewModel = vm,
                                            onOpenAnime = { slug, providerId ->
                                                navigateToAnimeDetail(slug, providerId)
                                            },
                                            onUnlockCloudflare = openCloudflareUnlock,
                                            modifier = Modifier.statusBarsPadding()
                                        )
                                    }
                                }

                                composable<ScheduleRoute> {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        val vm: ScheduleViewModel = viewModel(
                                            factory = JkAnimeViewModelFactory(repository)
                                        )
                                        ScheduleScreen(
                                            viewModel = vm,
                                            onOpenAnime = { slug, providerId ->
                                                navigateToAnimeDetail(slug, providerId)
                                            },
                                            onUnlockCloudflare = openCloudflareUnlock,
                                            modifier = Modifier.statusBarsPadding()
                                        )
                                    }
                                }

                                composable<NewsRoute> {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        val vm: NewsViewModel = viewModel(
                                            factory = JkAnimeViewModelFactory(repository)
                                        )
                                        NewsScreen(
                                            viewModel = vm,
                                            onSearchAnimeInCatalog = { query ->
                                                repository.requestExploreSearch(query)
                                                navigateTopLevel(ExploreRoute)
                                            },
                                            onUnlockCloudflare = openCloudflareUnlock,
                                            modifier = Modifier.statusBarsPadding()
                                        )
                                    }
                                }

                                composable<CommunityRoute> {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        val vm: CommunityViewModel = viewModel(
                                            factory = JkAnimeViewModelFactory(repository)
                                        )
                                        CommunityScreen(
                                            viewModel = vm,
                                            onOpenAnimeDetail = { slug, providerId ->
                                                navigateToAnimeDetail(slug, providerId)
                                            },
                                            onPlayEpisode = { slug, ep, title, cover, providerId, epUrl ->
                                                navController.navigate(
                                                    PlayerRoute(
                                                        slug = slug,
                                                        episodeNumber = ep,
                                                        animeTitle = title,
                                                        coverUrl = cover,
                                                        providerId = providerId,
                                                        episodeUrl = epUrl
                                                    )
                                                )
                                            },
                                            okHttpClient = repository.httpClient.okHttpClient,
                                            modifier = Modifier.statusBarsPadding()
                                        )
                                    }
                                }

                                composable<HistoryRoute> {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        val vm: HistoryViewModel = viewModel(
                                            factory = JkAnimeViewModelFactory(repository)
                                        )
                                        HistoryScreen(
                                            viewModel = vm,
                                            onPlayEpisode = { slug, ep, title, cover, providerId, epUrl ->
                                                navController.navigate(
                                                    PlayerRoute(
                                                        slug = slug,
                                                        episodeNumber = ep,
                                                        animeTitle = title,
                                                        coverUrl = cover,
                                                        providerId = providerId,
                                                        episodeUrl = epUrl
                                                    )
                                                )
                                            },
                                            onOpenAnime = { slug, providerId ->
                                                navigateToAnimeDetail(slug, providerId)
                                            },
                                            modifier = Modifier.statusBarsPadding()
                                        )
                                    }
                                }

                                composable<AnimeDetailRoute>(
                                    enterTransition = {
                                        slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { it / 7 } +
                                            fadeIn(tween(220, easing = FastOutSlowInEasing))
                                    },
                                    exitTransition = {
                                        slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { -it / 10 } +
                                            fadeOut(tween(170, easing = FastOutSlowInEasing))
                                    },
                                    popEnterTransition = {
                                        slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 10 } +
                                            fadeIn(tween(200, easing = FastOutSlowInEasing))
                                    },
                                    popExitTransition = {
                                        slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 6 } +
                                            fadeOut(tween(190, easing = FastOutSlowInEasing))
                                    }
                                ) { entry ->
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        val route: AnimeDetailRoute = entry.toRoute()
                                        val vm: AnimeDetailViewModel = viewModel(
                                            key = "anime_detail_${route.providerId}_${route.slug}",
                                            factory = JkAnimeViewModelFactory(
                                                repository = repository,
                                                slug = route.slug,
                                                providerId = route.providerId
                                            )
                                        )
                                        AnimeDetailScreen(
                                            viewModel = vm,
                                            onBack = { navController.popBackStack() },
                                            onPlayEpisode = { slug, ep, title, cover, providerId, epUrl ->
                                                navController.navigate(
                                                    PlayerRoute(
                                                        slug = slug,
                                                        episodeNumber = ep,
                                                        animeTitle = title,
                                                        coverUrl = cover,
                                                        providerId = providerId,
                                                        episodeUrl = epUrl
                                                    )
                                                )
                                            },
                                            onOpenAnime = { nextSlug, nextProviderId ->
                                                navigateToAnimeDetail(nextSlug, nextProviderId)
                                            },
                                            onNavigateToGenreExplore = {
                                                navController.navigate(ExploreRoute) {
                                                    popUpTo(navController.graph.findStartDestination().id) {
                                                        saveState = false
                                                    }
                                                    launchSingleTop = true
                                                    restoreState = false
                                                }
                                            },
                                            onUnlockCloudflare = openCloudflareUnlock
                                        )
                                    }
                                }

                                composable<PlayerRoute>(
                                    enterTransition = {
                                        scaleIn(initialScale = 0.94f, animationSpec = tween(250, easing = FastOutSlowInEasing)) +
                                            fadeIn(tween(210, easing = FastOutSlowInEasing))
                                    },
                                    exitTransition = {
                                        fadeOut(tween(170, easing = FastOutSlowInEasing))
                                    },
                                    popEnterTransition = {
                                        fadeIn(tween(200, easing = FastOutSlowInEasing))
                                    },
                                    popExitTransition = {
                                        scaleOut(targetScale = 0.95f, animationSpec = tween(210, easing = FastOutSlowInEasing)) +
                                            fadeOut(tween(180, easing = FastOutSlowInEasing))
                                    }
                                ) { entry ->
                                    val route: PlayerRoute = entry.toRoute()
                                    val vm: PlayerViewModel = viewModel(
                                        key = "player_${route.providerId}_${route.slug}_${route.episodeNumber}",
                                        factory = JkAnimeViewModelFactory(
                                            repository = repository,
                                            slug = route.slug,
                                            episodeNumber = route.episodeNumber,
                                            animeTitle = route.animeTitle,
                                            coverUrl = route.coverUrl,
                                            providerId = route.providerId,
                                            episodeUrl = route.episodeUrl
                                        )
                                    )
                                    PlayerScreen(
                                        viewModel = vm,
                                        okHttpClient = repository.httpClient.okHttpClient,
                                        onBack = { navController.popBackStack() },
                                        onUnlockCloudflare = openCloudflareUnlock
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Attached WebView bridge: sits behind Scaffold at realistic size during silent auto-verification;
        // rises above Scaffold via zIndex only if Turnstile requires a tap.
        if (bridgeActive) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(if (needsInteractive) 2f else 0f)
                    .then(
                        if (needsInteractive) {
                            Modifier
                                .background(Color(0xB8000000))
                                .padding(20.dp)
                        } else {
                            Modifier.alpha(0f)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(500.dp)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (needsInteractive) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shield,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Verificando acceso a jkanime.net",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                                IconButton(
                                    onClick = { repository.cloudflareBridge.dismissInteractiveChallenge() }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Cerrar"
                                    )
                                }
                            }
                        }

                        AndroidView(
                            factory = { ctx ->
                                repository.cloudflareBridge.obtainOrCreateWebView(ctx) ?: View(ctx)
                            },
                            update = { view ->
                                view.importantForAccessibility = if (needsInteractive) {
                                    View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                                } else {
                                    View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                }
            }
        }
    }
}
