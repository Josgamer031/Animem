package com.example.ui.screens

import androidx.compose.material.icons.rounded.DeleteOutline

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SportsBasketball
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.TheaterComedy
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.ads.EpisodeAdCadence
import com.example.ads.InterstitialAdStatus
import com.example.ads.LocalInterstitialAdManager
import com.example.billing.LocalAdFreeCheckoutLauncher
import com.example.billing.LocalPayPalCheckoutManager
import com.example.billing.PayPalCheckoutUiState
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.data.AppWallpaperStorage
import com.example.model.AnimeProvider
import com.example.model.AnimeSummary
import com.example.model.AppColorTheme
import com.example.model.CloudSyncState
import com.example.model.FavoriteAnime
import com.example.model.HomeFeed
import com.example.model.HomeSupplementarySections
import com.example.model.UserPreferences
import com.example.model.UserProfile
import com.example.model.WatchHistoryEntry
import com.example.notifications.PremiereAlertScheduler
import com.example.tvcast.LocalTvCastController
import com.example.tvcast.TvCastUiState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.ui.unit.sp
import com.example.ui.components.AnimePosterCard
import com.example.ui.components.AnimeSakuraTwilightBackdrop
import com.example.ui.components.CoverPalette
import com.example.ui.components.ErrorStateView
import com.example.ui.components.GoogleAuthUiHelper
import com.example.ui.components.GoogleSignInOutcome
import com.example.ui.components.HomeLoadingSkeleton
import com.example.ui.components.LatestEpisodeCard
import com.example.ui.components.LocalAppWallpaperConfig
import com.example.ui.components.ProfileSwitcherDialog
import com.example.ui.components.ProviderMenuButton
import com.example.ui.components.SectionHeader
import com.example.ui.components.StaggeredReveal
import com.example.ui.components.TvCastBottomSheet
import com.example.ui.components.TvCastIconButton
import com.example.ui.components.animeAtmosphericHeader
import com.example.ui.components.animeCornerBrackets
import com.example.ui.components.kitsuneSharedPoster
import com.example.ui.components.posterSharedKey
import com.example.ui.components.rememberCoverPalette
import com.example.ui.components.tvFocusHighlight
import com.example.ui.viewmodel.HomeUiState
import com.example.ui.viewmodel.HomeViewModel
import com.example.widget.KitsuneHomeWidgetProvider
import com.example.widget.WidgetSnapshotStore
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenAnime: (slug: String, providerId: String) -> Unit,
    onPlayEpisode: (slug: String, episode: Int, title: String, coverUrl: String, providerId: String, episodeUrl: String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenExplore: () -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenNews: () -> Unit = {},
    onOpenGenre: (genreSlug: String) -> Unit,
    onOpenCategory: (status: String, type: String) -> Unit,
    onUnlockCloudflare: (targetUrl: String, onUnlocked: () -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val supplementary by viewModel.supplementarySections.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val selectedProvider by viewModel.selectedProvider.collectAsStateWithLifecycle()
    val continueWatching by viewModel.continueWatching.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val userPreferences by viewModel.userPreferences.collectAsStateWithLifecycle()
    val cloudSyncState by viewModel.cloudSyncState.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current

    var showProfileDialog by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showTvCastSheet by remember { mutableStateOf(false) }

    if (showTvCastSheet) {
        TvCastBottomSheet(onDismiss = { showTvCastSheet = false })
    }

    if (showProfileDialog) {
        ProfileSwitcherDialog(
            profiles = profiles,
            activeProfile = activeProfile,
            onSelectProfile = viewModel::switchProfile,
            onCreateProfile = viewModel::createProfile,
            onUpdateProfile = viewModel::updateProfile,
            onDeleteProfile = viewModel::deleteProfile,
            onOpenCloudflareConfig = {
                showProfileDialog = false
                onUnlockCloudflare("${selectedProvider.baseUrl}/") {
                    viewModel.loadHome(isRefresh = true, provider = selectedProvider)
                }
            },
            onDismiss = { showProfileDialog = false }
        )
    }

    if (showSettingsSheet) {
        PlaybackSettingsBottomSheet(
            preferences = userPreferences,
            cloudSyncState = cloudSyncState,
            activeProfile = activeProfile,
            selectedProvider = selectedProvider,
            onToggleAutoPlayNext = viewModel::setAutoPlayNext,
            onToggleAutoSkipOpening = viewModel::setAutoSkipOpening,
            onTogglePremiereAlerts = viewModel::setPremiereAlertsEnabled,
            onToggleDownloadsWifiOnly = viewModel::setDownloadsWifiOnly,
            onSelectColorTheme = viewModel::setColorTheme,
            onToggleAmoledBlack = viewModel::setAmoledBlack,
            onSetAppWallpaper = viewModel::setAppWallpaper,
            onSetAppWallpaperDimAlpha = viewModel::setAppWallpaperDimAlpha,
            onSyncCloudNow = viewModel::syncCloudNow,
            onOpenTvCast = {
                showSettingsSheet = false
                showTvCastSheet = true
            },
            onOpenProfileSwitcher = {
                showSettingsSheet = false
                showProfileDialog = true
            },
            onOpenConnectionConfig = {
                showSettingsSheet = false
                onUnlockCloudflare("${selectedProvider.baseUrl}/") {
                    viewModel.loadHome(isRefresh = true, provider = selectedProvider)
                }
            },
            onClearCache = viewModel::trimMemoryCaches,
            onDismiss = { showSettingsSheet = false }
        )
    }

    val savedScroll = remember(selectedProvider) { viewModel.getScrollPosition(selectedProvider) }
    val listState = remember(selectedProvider) {
        LazyListState(
            firstVisibleItemIndex = savedScroll.first,
            firstVisibleItemScrollOffset = savedScroll.second
        )
    }
    val isHomeFeedReady = (uiState as? HomeUiState.Success)?.feed?.provider == selectedProvider

    LaunchedEffect(listState, selectedProvider, isHomeFeedReady) {
        if (!isHomeFeedReady) return@LaunchedEffect
        snapshotFlow {
            listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }.collect { (idx, off) ->
            viewModel.saveScrollPosition(selectedProvider, idx, off)
        }
    }

    var activeHeroCoverUrl by remember { mutableStateOf<String?>(null) }
    val heroPalette = rememberCoverPalette(
        imageUrl = activeHeroCoverUrl,
        fallbackAccent = if (selectedProvider == AnimeProvider.LATANIME) {
            MaterialTheme.colorScheme.secondary
        } else {
            MaterialTheme.colorScheme.primary
        }
    )
    val isHeaderScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 20
        }
    }
    val topBarContainerColor by animateColorAsState(
        targetValue = if (isHeaderScrolled) {
            MaterialTheme.colorScheme.background.copy(alpha = 0.92f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(240),
        label = "home_topbar_bg"
    )

    val wallpaperEnabled = LocalAppWallpaperConfig.current.isEnabled

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (wallpaperEnabled) Color.Transparent else MaterialTheme.colorScheme.background)
    ) {
        // Anime-styled Neo-Tokyo atmospheric glow with faint manga speed-lines & halftone dots
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(310.dp)
                .animeAtmosphericHeader(
                    primaryAccent = heroPalette.vibrant,
                    secondaryAccent = MaterialTheme.colorScheme.secondary,
                    baseColor = if (wallpaperEnabled) Color.Transparent else MaterialTheme.colorScheme.background,
                    showSpeedLines = true
                )
        )

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.loadHome(isRefresh = true, provider = selectedProvider) },
            modifier = Modifier.fillMaxSize()
        ) {
            AnimatedContent(
                targetState = selectedProvider,
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    (slideInHorizontally(tween(240)) { if (forward) it / 8 else -it / 8 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(180)) { if (forward) -it / 10 else it / 10 } + fadeOut(tween(180)))
                },
                label = "home_provider_transition",
                modifier = Modifier.fillMaxSize()
            ) { _ ->
                when (val state = uiState) {
                    is HomeUiState.Loading -> HomeLoadingSkeleton(
                        modifier = Modifier.padding(top = 74.dp)
                    )
                    is HomeUiState.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = 74.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            ErrorStateView(
                                message = state.message,
                                onRetry = { viewModel.loadHome(isRefresh = false, provider = selectedProvider) },
                                onUnlockCloudflare = state.blockedUrl?.let { blocked ->
                                    {
                                        onUnlockCloudflare(blocked) {
                                            viewModel.loadHome(isRefresh = false, provider = selectedProvider)
                                        }
                                    }
                                }
                            )
                        }
                    }
                    is HomeUiState.Success -> {
                        val activeSupplementary = if (supplementary.provider == state.feed.provider) {
                            supplementary
                        } else {
                            HomeSupplementarySections(provider = state.feed.provider)
                        }
                        HomeFeedContent(
                            feed = state.feed,
                            supplementary = activeSupplementary,
                            listState = listState,
                            heroPalette = heroPalette,
                            onActiveHeroChanged = { cover -> activeHeroCoverUrl = cover },
                            continueWatching = continueWatching,
                            favorites = favorites,
                            hasPairedCounterpart = viewModel::hasPairedCounterpart,
                            onOpenAnime = onOpenAnime,
                            onPlayEpisode = onPlayEpisode,
                            onOpenExplore = onOpenExplore,
                            onOpenSchedule = onOpenSchedule,
                            onOpenNews = onOpenNews,
                            onOpenGenre = onOpenGenre,
                            onOpenCategory = onOpenCategory,
                            onSurpriseMe = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.pickRandomAnime()?.let { picked ->
                                    onOpenAnime(picked.slug, picked.provider.id)
                                }
                            }
                        )
                    }
                }
            }
        }

        // Compact Translucent Sticky Top Bar (providers tucked inside 3-lines menu)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(topBarContainerColor)
        ) {
            HomeTopHeader(
                selectedProvider = selectedProvider,
                onSelectProvider = viewModel::selectProvider,
                onRefresh = { viewModel.loadHome(isRefresh = true, provider = selectedProvider) },
                activeProfile = activeProfile,
                onCastTvClick = { showTvCastSheet = true },
                onAvatarClick = { showProfileDialog = true },
                onSearchClick = onOpenSearch,
                onSettingsClick = { showSettingsSheet = true }
            )

            AnimatedVisibility(visible = isHeaderScrolled) {
                HorizontalDivider(
                    color = heroPalette.vibrant.copy(alpha = 0.34f),
                    thickness = 1.dp
                )
            }
        }
    }
}

@Composable
private fun HomeTopHeader(
    selectedProvider: AnimeProvider,
    onSelectProvider: (AnimeProvider) -> Unit,
    onRefresh: () -> Unit,
    activeProfile: UserProfile,
    onCastTvClick: () -> Unit,
    onAvatarClick: () -> Unit,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(24.dp))
                .clickable(onClick = onAvatarClick)
                .padding(end = 6.dp, top = 2.dp, bottom = 2.dp)
                .testTag("home_avatar_button")
        ) {
            Box {
                com.example.ui.components.ProfileAvatarImage(
                    avatarKey = activeProfile.avatarKey,
                    customAvatarPath = activeProfile.customAvatarPath,
                    customAvatarData = activeProfile.customAvatarData,
                    contentDescription = stringResource(R.string.cd_app_avatar),
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .border(
                            width = 2.dp,
                            brush = Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.secondary
                                )
                            ),
                            shape = CircleShape
                        )
                )
                if (activeProfile.hasPin) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .border(1.5.dp, MaterialTheme.colorScheme.background, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(9.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                        shape = CutCornerShape(4.dp),
                        border = BorderStroke(
                            0.8.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                        )
                    ) {
                        Text(
                            text = "狐",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Cambiar perfil",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = "${activeProfile.name} · Doblado y Sub",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        val actionBorder = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TvCastIconButton(
                onClick = onCastTvClick,
                testTagName = "home_cast_tv_button"
            )
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                shape = CircleShape,
                border = actionBorder
            ) {
                IconButton(
                    onClick = onSearchClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("home_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.cd_search),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                shape = CircleShape,
                border = actionBorder
            ) {
                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("home_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.settings_title),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                shape = CircleShape,
                border = actionBorder
            ) {
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("home_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.retry),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private data class HomeGenreItem(
    val slug: String,
    val label: String,
    val icon: ImageVector,
    val accentHex: Long
)

private val HOME_GENRE_QUICK_LIST = listOf(
    HomeGenreItem("accion", "Acción", Icons.Rounded.LocalFireDepartment, 0xFFFF4D6D),
    HomeGenreItem("isekai", "Isekai", Icons.Rounded.Public, 0xFF7C4DFF),
    HomeGenreItem("fantasia", "Fantasía", Icons.Rounded.AutoAwesome, 0xFF00B4D8),
    HomeGenreItem("romance", "Romance", Icons.Rounded.Favorite, 0xFFF72585),
    HomeGenreItem("shounen", "Shounen", Icons.Rounded.Bolt, 0xFFFF9F1C),
    HomeGenreItem("sci-fi", "Sci-Fi", Icons.Rounded.Movie, 0xFF2EC4B6),
    HomeGenreItem("comedia", "Comedia", Icons.Rounded.TheaterComedy, 0xFFFFBF69),
    HomeGenreItem("sobrenatural", "Sobrenatural", Icons.Rounded.Visibility, 0xFF9D4EDD),
    HomeGenreItem("deportes", "Deportes", Icons.Rounded.SportsBasketball, 0xFF38B000),
    HomeGenreItem("seinen", "Seinen", Icons.Rounded.DoneAll, 0xFF5C6BC0)
)

@Composable
private fun HomeFeedContent(
    feed: HomeFeed,
    supplementary: HomeSupplementarySections,
    listState: LazyListState,
    heroPalette: CoverPalette,
    onActiveHeroChanged: (String?) -> Unit,
    continueWatching: List<WatchHistoryEntry>,
    favorites: List<FavoriteAnime>,
    hasPairedCounterpart: (providerId: String, slug: String) -> Boolean,
    onOpenAnime: (slug: String, providerId: String) -> Unit,
    onPlayEpisode: (slug: String, episode: Int, title: String, coverUrl: String, providerId: String, episodeUrl: String) -> Unit,
    onOpenExplore: () -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenNews: () -> Unit,
    onOpenGenre: (genreSlug: String) -> Unit,
    onOpenCategory: (status: String, type: String) -> Unit,
    onSurpriseMe: () -> Unit
) {
    val posterWidth = 142.dp
    val latestWidth = 188.dp

    val distinctTodaySchedule = remember(supplementary.todaySchedule) {
        supplementary.todaySchedule.distinctBy { "${it.provider.id}_${it.slug}" }
    }
    val distinctAiring = remember(feed.airing) {
        feed.airing.distinctBy { "${it.provider.id}_${it.slug}" }
    }
    val distinctMovies = remember(supplementary.movies) {
        supplementary.movies.distinctBy { "${it.provider.id}_${it.slug}" }
    }
    val distinctOvas = remember(supplementary.ovas) {
        supplementary.ovas.distinctBy { "${it.provider.id}_${it.slug}" }
    }
    val distinctCompleted = remember(supplementary.completed) {
        supplementary.completed.distinctBy { "${it.provider.id}_${it.slug}" }
    }
    val distinctRecent = remember(feed.recentAdded) {
        feed.recentAdded.distinctBy { "${it.provider.id}_${it.slug}" }
    }

    // Deduplicate sharedElement keys across all sections so Compose SharedTransitionScope never sees duplicate keys
    val featuredKeys = remember(feed.featured) {
        feed.featured.map { posterSharedKey(it.provider.id, it.slug) }.toSet()
    }
    val favoriteKeys = remember(favorites, featuredKeys) {
        favorites.take(12).map { posterSharedKey(it.providerId, it.animeSlug) }
            .filterNot { it in featuredKeys }
            .toSet()
    }
    val todayScheduleKeys = remember(distinctTodaySchedule, featuredKeys, favoriteKeys) {
        distinctTodaySchedule.map { posterSharedKey(it.provider.id, it.slug) }
            .filterNot { it in featuredKeys || it in favoriteKeys }
            .toSet()
    }
    val airingKeys = remember(distinctAiring, featuredKeys, favoriteKeys, todayScheduleKeys) {
        distinctAiring.map { posterSharedKey(it.provider.id, it.slug) }
            .filterNot { it in featuredKeys || it in favoriteKeys || it in todayScheduleKeys }
            .toSet()
    }
    val moviesKeys = remember(distinctMovies, featuredKeys, favoriteKeys, todayScheduleKeys, airingKeys) {
        distinctMovies.map { posterSharedKey(it.provider.id, it.slug) }
            .filterNot { it in featuredKeys || it in favoriteKeys || it in todayScheduleKeys || it in airingKeys }
            .toSet()
    }
    val ovasKeys = remember(distinctOvas, featuredKeys, favoriteKeys, todayScheduleKeys, airingKeys, moviesKeys) {
        distinctOvas.map { posterSharedKey(it.provider.id, it.slug) }
            .filterNot { it in featuredKeys || it in favoriteKeys || it in todayScheduleKeys || it in airingKeys || it in moviesKeys }
            .toSet()
    }
    val completedKeys = remember(distinctCompleted, featuredKeys, favoriteKeys, todayScheduleKeys, airingKeys, moviesKeys, ovasKeys) {
        distinctCompleted.map { posterSharedKey(it.provider.id, it.slug) }
            .filterNot { it in featuredKeys || it in favoriteKeys || it in todayScheduleKeys || it in airingKeys || it in moviesKeys || it in ovasKeys }
            .toSet()
    }

    val tabReselect = com.example.ui.components.LocalTabReselectEvent.current
    LaunchedEffect(tabReselect, listState) {
        if (tabReselect.first == "nav_home" && tabReselect.second > 0) {
            listState.animateScrollToItem(0)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 74.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        if (feed.featured.isNotEmpty()) {
            item(key = "hero_carousel", contentType = "hero_carousel") {
                FeaturedHeroCarousel(
                    items = feed.featured,
                    heroPalette = heroPalette,
                    onActiveHeroChanged = onActiveHeroChanged,
                    onOpenAnime = { slug, providerId -> onOpenAnime(slug, providerId) }
                )
            }
        }

        item(key = "quick_actions_row", contentType = "quick_actions") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                HomeSurpriseActionButton(
                    accentColor = heroPalette.vibrant,
                    onClick = onSurpriseMe,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (continueWatching.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(
                        title = stringResource(R.string.section_continue_watching),
                        accentLabel = "${continueWatching.size}"
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(
                            items = continueWatching.take(10),
                            key = { _, entry -> "${entry.providerId}_${entry.animeSlug}_${entry.episodeNumber}" }
                        ) { index, entry ->
                            StaggeredReveal(index = index, maxStaggerItems = 5) {
                                ContinueWatchingCard(
                                    entry = entry,
                                    onClick = {
                                        onPlayEpisode(
                                            entry.animeSlug,
                                            entry.episodeNumber,
                                            entry.animeTitle,
                                            entry.coverUrl,
                                            entry.providerId,
                                            entry.episodeUrl
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (favorites.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(
                        title = stringResource(R.string.my_list_title),
                        accentLabel = "${favorites.size}"
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(
                            items = favorites.take(12),
                            key = { _, fav -> "fav_${fav.profileId}_${fav.providerId}_${fav.animeSlug}" }
                        ) { index, fav ->
                            val sharedKey = posterSharedKey(fav.providerId, fav.animeSlug)
                            StaggeredReveal(index = index, maxStaggerItems = 5) {
                                val favProvider = AnimeProvider.fromId(fav.providerId)
                                val hasPair = remember(fav.providerId, fav.animeSlug) {
                                    hasPairedCounterpart(fav.providerId, fav.animeSlug)
                                }
                                AnimePosterCard(
                                    title = fav.animeTitle,
                                    coverUrl = fav.coverUrl,
                                    badge = fav.type.ifBlank { favProvider.audioTypeLabel() },
                                    subtitle = fav.status.ifBlank { fav.totalEpisodesText },
                                    sharedElementKey = if (sharedKey in favoriteKeys) sharedKey else null,
                                    onClick = { onOpenAnime(fav.animeSlug, fav.providerId) },
                                    hasDub = favProvider == AnimeProvider.LATANIME || hasPair,
                                    hasSub = favProvider == AnimeProvider.JKANIME || hasPair,
                                    modifier = Modifier.width(posterWidth),
                                    testTag = "home_fav_card_${fav.animeSlug}"
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section: Quick Genre Discovery Strip
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeader(
                    title = stringResource(R.string.section_genres),
                    actionLabel = stringResource(R.string.home_see_all),
                    onActionClick = onOpenExplore
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(
                        items = HOME_GENRE_QUICK_LIST,
                        key = { _, genre -> "home_genre_${genre.slug}" }
                    ) { index, genre ->
                        val accentColor = Color(genre.accentHex)
                        StaggeredReveal(index = index, maxStaggerItems = 6) {
                            Surface(
                                onClick = { onOpenGenre(genre.slug) },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.42f)),
                                tonalElevation = 2.dp,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .tvFocusHighlight(shape = RoundedCornerShape(14.dp))
                                    .testTag("home_genre_chip_${genre.slug}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(accentColor.copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = genre.icon,
                                            contentDescription = null,
                                            tint = accentColor,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Text(
                                        text = genre.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (feed.latestEpisodes.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(
                        title = stringResource(R.string.section_latest_episodes),
                        accentLabel = "Hoy"
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(
                            items = feed.latestEpisodes,
                            key = { _, ep -> "${ep.provider.id}_${ep.animeSlug}_${ep.episodeNumber}" }
                        ) { index, ep ->
                            StaggeredReveal(index = index, maxStaggerItems = 5) {
                                LatestEpisodeCard(
                                    animeTitle = ep.animeTitle,
                                    episodeLabel = "${ep.episodeLabel} · ${ep.provider.audioTypeLabel()}",
                                    coverUrl = ep.coverUrl,
                                    onPlayClick = {
                                        onPlayEpisode(
                                            ep.animeSlug,
                                            ep.episodeNumber,
                                            ep.animeTitle,
                                            ep.coverUrl,
                                            ep.provider.id,
                                            ep.episodeUrl
                                        )
                                    },
                                    onDetailClick = { onOpenAnime(ep.animeSlug, ep.provider.id) },
                                    modifier = Modifier.width(latestWidth),
                                    testTag = "latest_ep_${ep.animeSlug}_${ep.episodeNumber}"
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section: Today's Airing Schedule
        if (distinctTodaySchedule.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(
                        title = stringResource(R.string.section_today_schedule),
                        accentLabel = supplementary.todayDayLabel.ifBlank { "${distinctTodaySchedule.size}" },
                        actionLabel = stringResource(R.string.home_open_schedule),
                        onActionClick = onOpenSchedule
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(
                            items = distinctTodaySchedule,
                            key = { _, item -> "sched_${item.provider.id}_${item.slug}" }
                        ) { index, item ->
                            val sharedKey = posterSharedKey(item.provider.id, item.slug)
                            StaggeredReveal(index = index, maxStaggerItems = 5) {
                                AnimePosterCard(
                                    title = item.title,
                                    coverUrl = item.coverUrl,
                                    badge = item.releaseTime.ifBlank { supplementary.todayDayLabel.ifBlank { "Hoy" } },
                                    subtitle = item.episodeLabel,
                                    sharedElementKey = if (sharedKey in todayScheduleKeys) sharedKey else null,
                                    onClick = { onOpenAnime(item.slug, item.provider.id) },
                                    hasDub = item.hasDub,
                                    hasSub = item.hasSub,
                                    modifier = Modifier.width(posterWidth),
                                    testTag = "today_schedule_card_${item.slug}"
                                )
                            }
                        }
                    }
                }
            }
        }

        if (distinctAiring.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(
                        title = stringResource(R.string.section_airing_spotlight),
                        accentLabel = "${distinctAiring.size}",
                        actionLabel = stringResource(R.string.home_see_all),
                        onActionClick = { onOpenCategory("emision", "") }
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(
                            items = distinctAiring,
                            key = { _, anime -> "air_${anime.provider.id}_${anime.slug}" }
                        ) { index, anime ->
                            val sharedKey = posterSharedKey(anime.provider.id, anime.slug)
                            StaggeredReveal(index = index, maxStaggerItems = 5) {
                                AnimePosterCard(
                                    title = anime.title,
                                    coverUrl = anime.coverUrl,
                                    badge = anime.type.ifBlank { "Emisión" },
                                    subtitle = anime.episodeBadge,
                                    sharedElementKey = if (sharedKey in airingKeys) sharedKey else null,
                                    onClick = { onOpenAnime(anime.slug, anime.provider.id) },
                                    hasDub = anime.hasDub,
                                    hasSub = anime.hasSub,
                                    modifier = Modifier.width(posterWidth),
                                    testTag = "airing_card_${anime.slug}"
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section: Anime Movies
        if (distinctMovies.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(
                        title = stringResource(R.string.section_movies),
                        accentLabel = "${distinctMovies.size}",
                        actionLabel = stringResource(R.string.home_see_all),
                        onActionClick = { onOpenCategory("", "peliculas") }
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(
                            items = distinctMovies,
                            key = { _, anime -> "mov_${anime.provider.id}_${anime.slug}" }
                        ) { index, anime ->
                            val sharedKey = posterSharedKey(anime.provider.id, anime.slug)
                            StaggeredReveal(index = index, maxStaggerItems = 5) {
                                AnimePosterCard(
                                    title = anime.title,
                                    coverUrl = anime.coverUrl,
                                    badge = anime.type.ifBlank { "Película" },
                                    subtitle = anime.episodeBadge,
                                    sharedElementKey = if (sharedKey in moviesKeys) sharedKey else null,
                                    onClick = { onOpenAnime(anime.slug, anime.provider.id) },
                                    hasDub = anime.hasDub,
                                    hasSub = anime.hasSub,
                                    modifier = Modifier.width(posterWidth),
                                    testTag = "movie_card_${anime.slug}"
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section: OVAs & Specials
        if (distinctOvas.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(
                        title = stringResource(R.string.section_ovas),
                        accentLabel = "${distinctOvas.size}",
                        actionLabel = stringResource(R.string.home_see_all),
                        onActionClick = { onOpenCategory("", "ovas") }
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(
                            items = distinctOvas,
                            key = { _, anime -> "ova_${anime.provider.id}_${anime.slug}" }
                        ) { index, anime ->
                            val sharedKey = posterSharedKey(anime.provider.id, anime.slug)
                            StaggeredReveal(index = index, maxStaggerItems = 5) {
                                AnimePosterCard(
                                    title = anime.title,
                                    coverUrl = anime.coverUrl,
                                    badge = anime.type.ifBlank { "OVA" },
                                    subtitle = anime.episodeBadge,
                                    sharedElementKey = if (sharedKey in ovasKeys) sharedKey else null,
                                    onClick = { onOpenAnime(anime.slug, anime.provider.id) },
                                    hasDub = anime.hasDub,
                                    hasSub = anime.hasSub,
                                    modifier = Modifier.width(posterWidth),
                                    testTag = "ova_card_${anime.slug}"
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section: Completed Series for Binge-Watching
        if (distinctCompleted.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(
                        title = stringResource(R.string.section_completed),
                        accentLabel = "${distinctCompleted.size}",
                        actionLabel = stringResource(R.string.home_see_all),
                        onActionClick = { onOpenCategory("finalizado", "") }
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(
                            items = distinctCompleted,
                            key = { _, anime -> "comp_${anime.provider.id}_${anime.slug}" }
                        ) { index, anime ->
                            val sharedKey = posterSharedKey(anime.provider.id, anime.slug)
                            StaggeredReveal(index = index, maxStaggerItems = 5) {
                                AnimePosterCard(
                                    title = anime.title,
                                    coverUrl = anime.coverUrl,
                                    badge = anime.status.ifBlank { "Finalizado" },
                                    subtitle = anime.type,
                                    sharedElementKey = if (sharedKey in completedKeys) sharedKey else null,
                                    onClick = { onOpenAnime(anime.slug, anime.provider.id) },
                                    hasDub = anime.hasDub,
                                    hasSub = anime.hasSub,
                                    modifier = Modifier.width(posterWidth),
                                    testTag = "completed_card_${anime.slug}"
                                )
                            }
                        }
                    }
                }
            }
        }

        if (distinctRecent.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(
                        title = stringResource(R.string.section_recent_animes),
                        accentLabel = "${distinctRecent.size}",
                        actionLabel = stringResource(R.string.home_see_all),
                        onActionClick = onOpenExplore
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(
                            items = distinctRecent,
                            key = { _, anime -> "rec_${anime.provider.id}_${anime.slug}" }
                        ) { index, anime ->
                            val sharedKey = posterSharedKey(anime.provider.id, anime.slug)
                            val uniqueKey = if (
                                sharedKey !in featuredKeys &&
                                sharedKey !in favoriteKeys &&
                                sharedKey !in todayScheduleKeys &&
                                sharedKey !in airingKeys &&
                                sharedKey !in moviesKeys &&
                                sharedKey !in ovasKeys &&
                                sharedKey !in completedKeys
                            ) {
                                sharedKey
                            } else null
                            StaggeredReveal(index = index, maxStaggerItems = 5) {
                                AnimePosterCard(
                                    title = anime.title,
                                    coverUrl = anime.coverUrl,
                                    badge = anime.episodeBadge.ifBlank { anime.type },
                                    subtitle = if (anime.episodeBadge.isNotBlank()) anime.type else "",
                                    sharedElementKey = uniqueKey,
                                    onClick = { onOpenAnime(anime.slug, anime.provider.id) },
                                    hasDub = anime.hasDub,
                                    hasSub = anime.hasSub,
                                    modifier = Modifier.width(posterWidth),
                                    testTag = "recent_card_${anime.slug}"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeSurpriseActionButton(
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val actionShape = CutCornerShape(topStart = 12.dp, topEnd = 5.dp, bottomEnd = 12.dp, bottomStart = 5.dp)
    Surface(
        onClick = onClick,
        shape = actionShape,
        color = accentColor.copy(alpha = 0.20f),
        border = BorderStroke(
            width = 1.2.dp,
            brush = Brush.horizontalGradient(
                listOf(accentColor.copy(alpha = 0.85f), MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f))
            )
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag("home_surprise_button")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.home_surprise_me),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HomeSecondaryActionButton(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val actionShape = CutCornerShape(topStart = 12.dp, topEnd = 5.dp, bottomEnd = 12.dp, bottomStart = 5.dp)
    Surface(
        onClick = onClick,
        shape = actionShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.horizontalGradient(
                listOf(iconTint.copy(alpha = 0.48f), MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
            )
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FeaturedHeroCarousel(
    items: List<AnimeSummary>,
    heroPalette: CoverPalette,
    onActiveHeroChanged: (String?) -> Unit,
    onOpenAnime: (slug: String, providerId: String) -> Unit
) {
    val uniqueItems = remember(items) {
        items.distinctBy { "${it.provider.id}_${it.slug}" }
    }
    if (uniqueItems.isEmpty()) return

    val pagerState = rememberPagerState(pageCount = { uniqueItems.size })
    val lifecycleOwner = LocalLifecycleOwner.current
    var lastClickAtMs by remember { mutableLongStateOf(0L) }

    val triggerOpen: (AnimeSummary) -> Unit = remember(onOpenAnime) {
        { anime ->
            val now = System.currentTimeMillis()
            if (now - lastClickAtMs >= 500L) {
                lastClickAtMs = now
                onOpenAnime(anime.slug, anime.provider.id)
            }
        }
    }

    LaunchedEffect(pagerState, uniqueItems) {
        snapshotFlow { uniqueItems.getOrNull(pagerState.currentPage)?.coverUrl }
            .distinctUntilChanged()
            .collect { url -> onActiveHeroChanged(url) }
    }

    LaunchedEffect(lifecycleOwner, pagerState, uniqueItems.size) {
        if (uniqueItems.size <= 1) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(5_500L)
                if (!pagerState.isScrollInProgress) {
                    val next = (pagerState.currentPage + 1) % uniqueItems.size
                    pagerState.animateScrollToPage(next)
                }
            }
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(
            state = pagerState,
            key = { page ->
                val item = uniqueItems[page]
                "${item.provider.id}_${item.slug}"
            },
            contentPadding = PaddingValues(horizontal = 16.dp),
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            val anime = uniqueItems[page]
            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                .absoluteValue
                .coerceIn(0f, 1f)
            val cardScale = 1f - (0.05f * pageOffset)
            val cardAlpha = 1f - (0.22f * pageOffset)

            val heroShape = RoundedCornerShape(26.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(352.dp)
                    .graphicsLayer {
                        scaleX = cardScale
                        scaleY = cardScale
                        alpha = cardAlpha
                    }
                    .clip(heroShape)
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.28f),
                                heroPalette.vibrant.copy(alpha = 0.32f),
                                Color.White.copy(alpha = 0.06f)
                            )
                        ),
                        shape = heroShape
                    )
                    .clickable { triggerOpen(anime) }
                    .testTag("hero_card_${anime.slug}")
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_cinema_backdrop_1795549224193),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (anime.coverUrl.isNotBlank()) {
                    AsyncImage(
                        model = anime.coverUrl,
                        contentDescription = stringResource(R.string.cd_poster, anime.title),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color(0x4007090F),
                                    0.30f to Color.Transparent,
                                    0.58f to Color(0x9607090F),
                                    0.82f to Color(0xE807090F),
                                    1.0f to Color(0xFC07090F)
                                )
                            )
                        )
                )

                // Editorial Top Badges
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color(0xA607090F),
                        shape = CircleShape,
                        border = BorderStroke(0.8.dp, heroPalette.vibrant.copy(alpha = 0.72f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(heroPalette.vibrant)
                            )
                            Text(
                                text = "DESTACADO",
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    if (uniqueItems.size > 1) {
                        Surface(
                            color = Color(0x99090B12),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                        ) {
                            Text(
                                text = "${page + 1} / ${uniqueItems.size}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White.copy(alpha = 0.9f),
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(18.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (anime.type.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondary,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = anime.type,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (anime.episodeBadge.isNotBlank()) {
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = anime.episodeBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    if (anime.type.isNotBlank() || anime.episodeBadge.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    Text(
                        text = anime.title,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (anime.synopsisSnippet.isNotBlank()) {
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(
                            text = anime.synopsisSnippet,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.82f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    com.example.ui.components.AudioAvailabilityBadges(
                        hasDub = anime.hasDub,
                        hasSub = anime.hasSub,
                        onDarkSurface = true
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { triggerOpen(anime) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = heroPalette.vibrant,
                                contentColor = Color.White
                            ),
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(46.dp)
                                .border(
                                    width = 1.dp,
                                    color = Color.White.copy(alpha = 0.28f),
                                    shape = CircleShape
                                )
                                .testTag("hero_watch_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.hero_watch_now),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        OutlinedButton(
                            onClick = { triggerOpen(anime) },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.34f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color(0x8A07090F),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .height(46.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.hero_details),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        if (uniqueItems.size > 1) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                shape = CircleShape
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    repeat(uniqueItems.size) { index ->
                        val selected = pagerState.currentPage == index
                        val dotWidth by animateDpAsState(
                            targetValue = if (selected) 22.dp else 7.dp,
                            animationSpec = tween(220),
                            label = "hero_dot_width"
                        )
                        val dotColor by animateColorAsState(
                            targetValue = if (selected) heroPalette.vibrant else MaterialTheme.colorScheme.outline,
                            animationSpec = tween(220),
                            label = "hero_dot_color"
                        )
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(dotWidth)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaybackSettingsBottomSheet(
    preferences: UserPreferences,
    cloudSyncState: CloudSyncState,
    activeProfile: UserProfile,
    selectedProvider: AnimeProvider,
    onToggleAutoPlayNext: (Boolean) -> Unit,
    onToggleAutoSkipOpening: (Boolean) -> Unit,
    onTogglePremiereAlerts: (Boolean) -> Unit,
    onToggleDownloadsWifiOnly: (Boolean) -> Unit,
    onSelectColorTheme: (AppColorTheme) -> Unit,
    onToggleAmoledBlack: (Boolean) -> Unit,
    onSetAppWallpaper: (String) -> Unit,
    onSetAppWallpaperDimAlpha: (Float) -> Unit,
    onSyncCloudNow: () -> Unit,
    onOpenTvCast: () -> Unit,
    onOpenProfileSwitcher: () -> Unit,
    onOpenConnectionConfig: () -> Unit,
    onClearCache: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val tvCastController = LocalTvCastController.current
    val tvCastState by (tvCastController?.uiState ?: remember { MutableStateFlow(TvCastUiState()) })
        .collectAsStateWithLifecycle()
    var authBusy by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
    var expandedCategory by rememberSaveable { mutableStateOf<String?>("appearance") }
    var isImportingWallpaper by remember { mutableStateOf(false) }
    val wallpaperImportError = stringResource(R.string.settings_wallpaper_import_error)

    val wallpaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            isImportingWallpaper = true
            val importedPath = AppWallpaperStorage.importFromUri(context, uri)
            isImportingWallpaper = false
            if (importedPath != null) {
                onSetAppWallpaper(importedPath)
            } else {
                Toast.makeText(context, wallpaperImportError, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onTogglePremiereAlerts(true)
            PremiereAlertScheduler.schedulePeriodic(context)
        } else {
            onTogglePremiereAlerts(false)
            Toast.makeText(
                context,
                context.getString(R.string.settings_premiere_permission_denied),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val activity = context as? android.app.Activity
    val payPalManager = LocalPayPalCheckoutManager.current
    val adFreeCheckoutLauncher = LocalAdFreeCheckoutLauncher.current
    val payPalState by (payPalManager?.uiState ?: remember { MutableStateFlow(PayPalCheckoutUiState()) })
        .collectAsStateWithLifecycle()
    val isAdFreeActive = preferences.isAdFree
    val isSignedInWithGoogle = cloudSyncState.isSignedIn ||
        runCatching { Firebase.auth.currentUser != null }.getOrDefault(false)
    var showPayPalOrderDialog by remember { mutableStateOf(false) }
    var manualOrderIdInput by remember { mutableStateOf("") }

    if (showPayPalOrderDialog) {
        AlertDialog(
            onDismissRequest = { showPayPalOrderDialog = false },
            title = { Text(stringResource(R.string.paypal_restore_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.paypal_restore_dialog_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = manualOrderIdInput,
                        onValueChange = { manualOrderIdInput = it.trim() },
                        label = { Text(stringResource(R.string.paypal_restore_dialog_hint)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("paypal_restore_order_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val entered = manualOrderIdInput.trim()
                        showPayPalOrderDialog = false
                        payPalManager?.verifyPendingOrExistingOrder(
                            manualOrderId = entered,
                            captureIfApproved = true
                        )
                    },
                    enabled = manualOrderIdInput.trim().length >= 8 && !payPalState.isBusy,
                    modifier = Modifier.testTag("paypal_restore_confirm_button")
                ) {
                    Text(stringResource(R.string.ad_free_verify))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPayPalOrderDialog = false }) {
                    Text(stringResource(R.string.paypal_cancel_pending))
                }
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header with KitsuneStream kicker + title + close button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "KITSUNESTREAM",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.settings_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("settings_close_button")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Cerrar configuración",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Hero Profile & Account Status Card
                Surface(
                    shape = CutCornerShape(topStart = 18.dp, topEnd = 8.dp, bottomEnd = 18.dp, bottomStart = 8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                        1.2.dp,
                        Brush.horizontalGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)
                            )
                        )
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_profile_hero_card")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                        Color.Transparent,
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)
                                    )
                                )
                            )
                            .padding(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .border(
                                        width = 2.dp,
                                        brush = Brush.linearGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.primary,
                                                MaterialTheme.colorScheme.secondary
                                            )
                                        ),
                                        shape = CircleShape
                                    )
                            ) {
                                com.example.ui.components.ProfileAvatarImage(
                                    avatarKey = activeProfile.avatarKey,
                                    customAvatarPath = activeProfile.customAvatarPath,
                                    customAvatarData = activeProfile.customAvatarData,
                                    contentDescription = activeProfile.name,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = activeProfile.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isAdFreeActive) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.primary,
                                            shape = CutCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = "PRO",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Black,
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (cloudSyncState.isSignedIn) {
                                            Icons.Rounded.CloudDone
                                        } else {
                                            Icons.Rounded.CloudOff
                                        },
                                        contentDescription = null,
                                        tint = if (cloudSyncState.isSignedIn) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (cloudSyncState.isSignedIn) {
                                            cloudSyncState.userEmail.ifBlank { "Google conectado" }
                                        } else {
                                            "Modo invitado · Doblado y Sub"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            FilledTonalButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenProfileSwitcher()
                                },
                                shape = CutCornerShape(topStart = 10.dp, topEnd = 4.dp, bottomEnd = 10.dp, bottomStart = 4.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_hero_switch_profile")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapHoriz,
                                    contentDescription = "Cambiar perfil",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Quick-Access Action Tiles (Cast TV, Solo Wi-Fi, AMOLED)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingsQuickTile(
                        label = if (tvCastState.isPresentationShowing) "TV activa" else "Enviar TV",
                        icon = if (tvCastState.isPresentationShowing) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                        active = tvCastState.isPresentationShowing,
                        accentColor = MaterialTheme.colorScheme.secondary,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenTvCast()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_quick_cast")
                    )
                    SettingsQuickTile(
                        label = "Solo Wi-Fi",
                        icon = Icons.Rounded.Wifi,
                        active = preferences.downloadsWifiOnly,
                        accentColor = MaterialTheme.colorScheme.primary,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleDownloadsWifiOnly(!preferences.downloadsWifiOnly)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_quick_wifi")
                    )
                    SettingsQuickTile(
                        label = "AMOLED",
                        icon = Icons.Rounded.DarkMode,
                        active = preferences.amoledBlack,
                        accentColor = Color(preferences.colorTheme.primaryHex),
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleAmoledBlack(!preferences.amoledBlack)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_quick_amoled")
                    )
                }

                // Category quick-jump pill bar
                val categoryTabs = remember {
                    listOf(
                        "appearance" to R.string.settings_category_appearance,
                        "playback" to R.string.settings_category_playback,
                        "downloads" to R.string.settings_category_downloads,
                        "account" to R.string.settings_category_account
                    )
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(categoryTabs, key = { it.first }) { (key, labelRes) ->
                        val isSelected = expandedCategory == key
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                expandedCategory = if (isSelected) null else key
                            },
                            label = {
                                Text(
                                    text = stringResource(labelRes),
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            shape = CutCornerShape(topStart = 10.dp, topEnd = 4.dp, bottomEnd = 10.dp, bottomStart = 4.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("settings_tab_$key")
                        )
                    }
                }

            // 1. Reproducción
            val playbackSummary = remember(
                preferences.autoPlayNext,
                preferences.autoSkipOpening,
                tvCastState.isPresentationShowing,
                selectedProvider
            ) {
                buildList {
                    add(if (preferences.autoPlayNext) "Auto-siguiente" else "Manual")
                    if (preferences.autoSkipOpening) add("Saltar intro")
                    if (tvCastState.isPresentationShowing) add("TV conectada")
                    add("Doblado y Sub")
                }.joinToString(" · ")
            }
            SettingsCategoryCard(
                title = stringResource(R.string.settings_category_playback),
                summary = playbackSummary,
                icon = Icons.Rounded.PlayArrow,
                accentColor = MaterialTheme.colorScheme.primary,
                expanded = expandedCategory == "playback",
                onToggle = {
                    expandedCategory = if (expandedCategory == "playback") null else "playback"
                },
                testTag = "settings_category_playback"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_auto_next_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.settings_auto_next_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.autoPlayNext,
                        onCheckedChange = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleAutoPlayNext(it)
                        },
                        modifier = Modifier.testTag("settings_auto_next_switch")
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_auto_skip_op_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.settings_auto_skip_op_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.autoSkipOpening,
                        onCheckedChange = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleAutoSkipOpening(it)
                        },
                        modifier = Modifier.testTag("settings_auto_skip_switch")
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (tvCastState.isPresentationShowing) {
                            Icons.Rounded.CastConnected
                        } else {
                            Icons.Rounded.Cast
                        },
                        contentDescription = null,
                        tint = if (tvCastState.isPresentationShowing) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.cast_tv_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (tvCastState.isPresentationShowing) {
                                stringResource(R.string.cast_tv_connected_logo)
                            } else {
                                stringResource(R.string.cast_tv_not_connected_title)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (tvCastState.isPresentationShowing) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    if (tvCastState.activeDisplay != null && tvCastController != null) {
                        Switch(
                            checked = tvCastState.isSharingEnabled,
                            onCheckedChange = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                tvCastController.setSharingEnabled(it)
                            },
                            modifier = Modifier.testTag("settings_tv_cast_switch")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenTvCast,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_tv_cast_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tv,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.cast_tv_connect_button),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenConnectionConfig,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_connection_button")
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Conexión de red",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 2. Descargas
            val downloadsSummary = remember(preferences.downloadsWifiOnly, preferences.premiereAlertsEnabled) {
                buildString {
                    append(if (preferences.downloadsWifiOnly) "Solo Wi-Fi" else "Wi-Fi y datos")
                    append(" · ")
                    append(if (preferences.premiereAlertsEnabled) "Alertas activas" else "Alertas desactivadas")
                }
            }
            SettingsCategoryCard(
                title = stringResource(R.string.settings_category_downloads),
                summary = downloadsSummary,
                icon = Icons.Rounded.Download,
                accentColor = MaterialTheme.colorScheme.secondary,
                expanded = expandedCategory == "downloads",
                onToggle = {
                    expandedCategory = if (expandedCategory == "downloads") null else "downloads"
                },
                testTag = "settings_category_downloads"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_wifi_downloads_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.settings_wifi_downloads_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.downloadsWifiOnly,
                        onCheckedChange = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleDownloadsWifiOnly(it)
                        },
                        modifier = Modifier.testTag("settings_wifi_downloads_switch")
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_premiere_alerts_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.settings_premiere_alerts_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.premiereAlertsEnabled,
                        onCheckedChange = { wantEnabled ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (!wantEnabled) {
                                onTogglePremiereAlerts(false)
                                PremiereAlertScheduler.cancelPeriodic(context)
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onTogglePremiereAlerts(true)
                                PremiereAlertScheduler.schedulePeriodic(context)
                            }
                        },
                        modifier = Modifier.testTag("settings_premiere_alerts_switch")
                    )
                }

                OutlinedButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            PremiereAlertScheduler.triggerImmediateCheck(context)
                            Toast.makeText(
                                context,
                                context.getString(R.string.settings_premiere_check_queued),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_check_premieres_now")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.settings_check_premieres_now))
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                var cacheBytes by remember { mutableStateOf<Long?>(null) }
                var offlineBytes by remember { mutableStateOf<Long?>(null) }
                var isClearingCache by remember { mutableStateOf(false) }

                LaunchedEffect(expandedCategory) {
                    if (expandedCategory == "downloads") {
                        val (cSize, oSize) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            val dirSize = context.cacheDir?.walkTopDown()
                                ?.filter { it.isFile }
                                ?.sumOf { it.length() } ?: 0L
                            val offlineDir = java.io.File(context.applicationContext.filesDir, "kitsune_offline_media")
                            val offSize = if (offlineDir.exists()) {
                                offlineDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                            } else 0L
                            dirSize to offSize
                        }
                        cacheBytes = cSize
                        offlineBytes = oSize
                    }
                }

                fun formatStorageSize(bytes: Long): String {
                    return when {
                        bytes < 1024L -> "$bytes B"
                        bytes < 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
                        bytes < 1024L * 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
                        else -> String.format(java.util.Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Almacenamiento y caché",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = buildString {
                                    append("Caché: ")
                                    append(cacheBytes?.let { formatStorageSize(it) } ?: "Calculando…")
                                    offlineBytes?.takeIf { it > 0L }?.let {
                                        append(" · Descargas: ")
                                        append(formatStorageSize(it))
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedButton(
                        enabled = !isClearingCache,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            coroutineScope.launch {
                                isClearingCache = true
                                val before = cacheBytes ?: 0L
                                val after = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    runCatching {
                                        val loader = coil.Coil.imageLoader(context)
                                        loader.memoryCache?.clear()
                                        loader.diskCache?.clear()
                                    }
                                    runCatching {
                                        context.cacheDir?.listFiles()?.forEach { child ->
                                            child.deleteRecursively()
                                        }
                                    }
                                    onClearCache()
                                    context.cacheDir?.walkTopDown()
                                        ?.filter { it.isFile }
                                        ?.sumOf { it.length() } ?: 0L
                                }
                                cacheBytes = after
                                isClearingCache = false
                                val freed = (before - after).coerceAtLeast(0L)
                                Toast.makeText(
                                    context,
                                    if (freed > 1024L) {
                                        "Caché limpiada (${formatStorageSize(freed)} liberados)"
                                    } else {
                                        "Caché limpiada"
                                    },
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_clear_cache_button")
                    ) {
                        if (isClearingCache) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = if (isClearingCache) "Limpiando caché…" else "Limpiar caché")
                    }
                }
            }

            // 3. Apariencia
            val appearanceSummary = remember(
                preferences.colorTheme,
                preferences.amoledBlack,
                preferences.appWallpaperUri
            ) {
                buildList {
                    add(preferences.colorTheme.label)
                    add(if (preferences.amoledBlack) "AMOLED negro" else "Oscuro")
                    if (preferences.appWallpaperUri.isNotBlank()) add("Con fondo")
                }.joinToString(" · ")
            }
            SettingsCategoryCard(
                title = stringResource(R.string.settings_category_appearance),
                summary = appearanceSummary,
                icon = Icons.Rounded.Palette,
                accentColor = Color(preferences.colorTheme.primaryHex),
                expanded = expandedCategory == "appearance",
                onToggle = {
                    expandedCategory = if (expandedCategory == "appearance") null else "appearance"
                },
                testTag = "settings_category_appearance"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DarkMode,
                            contentDescription = null,
                            tint = if (preferences.amoledBlack) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.settings_amoled_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.settings_amoled_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = preferences.amoledBlack,
                        onCheckedChange = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleAmoledBlack(it)
                        },
                        modifier = Modifier.testTag("settings_amoled_switch")
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = stringResource(R.string.settings_color_theme_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(AppColorTheme.entries) { theme ->
                        val selected = preferences.colorTheme == theme
                        val primarySwatch = Color(theme.primaryHex)
                        val secondarySwatch = Color(theme.secondaryHex)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectColorTheme(theme)
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .testTag("settings_theme_${theme.name.lowercase()}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(listOf(primarySwatch, secondarySwatch))
                                    )
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.outlineVariant,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = theme.label,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Text(
                                text = theme.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) primarySwatch else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // App Wallpaper Customization inside Apariencia
                val activeWallpaper = preferences.appWallpaperUri
                val wallpaperOptions = remember {
                    listOf(
                        "" to R.string.settings_wallpaper_preset_none,
                        AppWallpaperStorage.PRESET_SAKURA_SKY to R.string.settings_wallpaper_preset_sakura,
                        AppWallpaperStorage.PRESET_CINEMA_SHRINE to R.string.settings_wallpaper_preset_shrine
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Wallpaper,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.settings_wallpaper_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = stringResource(R.string.settings_wallpaper_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(wallpaperOptions, key = { it.first }) { (sourceKey, labelRes) ->
                        val selected = activeWallpaper == sourceKey
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSetAppWallpaper(sourceKey)
                                }
                                .padding(4.dp)
                                .testTag(
                                    "settings_wallpaper_preset_${sourceKey.ifBlank { "none" }.replace(":", "_")}"
                                )
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 76.dp, height = 52.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .border(
                                        width = if (selected) 2.2.dp else 1.dp,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                when (sourceKey) {
                                    "" -> Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(labelRes),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    AppWallpaperStorage.PRESET_SAKURA_SKY -> AnimeSakuraTwilightBackdrop(
                                        modifier = Modifier.fillMaxSize(),
                                        animatePetals = false
                                    )
                                    AppWallpaperStorage.PRESET_CINEMA_SHRINE -> Image(
                                        painter = painterResource(id = R.drawable.img_cinema_backdrop_1795549224193),
                                        contentDescription = stringResource(labelRes),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1
                            )
                        }
                    }

                    if (AppWallpaperStorage.isCustomFile(activeWallpaper)) {
                        item(key = "custom_wallpaper_preview") {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 76.dp, height = 52.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(
                                            width = 2.2.dp,
                                            color = MaterialTheme.colorScheme.primary,
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                ) {
                                    val customFile = remember(activeWallpaper) { File(activeWallpaper) }
                                    val isAnimatedPreview = remember(activeWallpaper) {
                                        AppWallpaperStorage.isAnimatedWallpaperFile(activeWallpaper)
                                    }
                                    if (isAnimatedPreview) {
                                        com.example.ui.components.AnimatedWallpaperImage(
                                            file = customFile,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        AsyncImage(
                                            model = customFile,
                                            contentDescription = stringResource(R.string.settings_wallpaper_custom_label),
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.settings_wallpaper_custom_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = {
                            wallpaperPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isImportingWallpaper,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_wallpaper_pick_button")
                    ) {
                        if (isImportingWallpaper) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.settings_wallpaper_pick),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (activeWallpaper.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSetAppWallpaper("")
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("settings_wallpaper_clear_button")
                        ) {
                            Text(
                                text = stringResource(R.string.settings_wallpaper_clear),
                                maxLines = 1
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = activeWallpaper.isNotBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val dimPercent = (preferences.appWallpaperDimAlpha * 100f).roundToInt()
                        Text(
                            text = stringResource(R.string.settings_wallpaper_dim_label, dimPercent),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = preferences.appWallpaperDimAlpha.coerceIn(0.20f, 0.90f),
                            onValueChange = { onSetAppWallpaperDimAlpha(it) },
                            valueRange = 0.20f..0.90f,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_wallpaper_dim_slider")
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Home Screen Widget Controls inside Apariencia
                val widgetSnapshot = remember(context, preferences.colorTheme, preferences.amoledBlack) {
                    WidgetSnapshotStore.load(context)
                }
                val previewRootBg = if (preferences.amoledBlack) Color.Black else Color(0xFF0E1320)
                val previewCardBg = if (preferences.amoledBlack) Color(0xFF0A0D14) else Color(0xFF182034)
                val previewPrimary = Color(preferences.colorTheme.primaryHex)
                val previewSecondary = Color(preferences.colorTheme.secondaryHex)
                val previewTertiary = Color(preferences.colorTheme.tertiaryHex)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Widgets,
                        contentDescription = null,
                        tint = previewSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.settings_widget_section_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = stringResource(R.string.settings_widget_pin_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    color = previewRootBg,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_stat_kitsune),
                                    contentDescription = null,
                                    tint = previewPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "KitsuneStream · ${activeProfile.name}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Surface(color = Color.White.copy(alpha = 0.12f), shape = CircleShape) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.padding(4.dp).size(12.dp)
                                    )
                                }
                                Surface(color = Color.White.copy(alpha = 0.12f), shape = CircleShape) {
                                    Icon(
                                        imageVector = Icons.Rounded.CalendarMonth,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.padding(4.dp).size(12.dp)
                                    )
                                }
                                Surface(color = Color.White.copy(alpha = 0.12f), shape = CircleShape) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        tint = previewTertiary,
                                        modifier = Modifier.padding(4.dp).size(12.dp)
                                    )
                                }
                            }
                        }

                        Surface(
                            color = previewCardBg,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (widgetSnapshot.continueCoverUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = widgetSnapshot.continueCoverUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(width = 30.dp, height = 42.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                    )
                                } else {
                                    Surface(
                                        color = Color(0xFF232B40),
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier.size(width = 30.dp, height = 42.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                                tint = previewPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (widgetSnapshot.continueEpisodeNumber > 0) {
                                            "CONTINUAR VIENDO · ${widgetSnapshot.continueProgressPercent.coerceIn(5, 100)}%"
                                        } else {
                                            "CONTINUAR VIENDO"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = previewPrimary,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = widgetSnapshot.continueTitle.ifBlank {
                                            stringResource(R.string.widget_no_history)
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (widgetSnapshot.continueEpisodeNumber > 0) {
                                    Surface(color = previewPrimary, shape = CircleShape) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = stringResource(R.string.widget_resume),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        val topPremiere = widgetSnapshot.todayPremieres.firstOrNull()
                        if (topPremiere != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = topPremiere.title,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.88f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = topPremiere.badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = previewSecondary
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val manager = AppWidgetManager.getInstance(context)
                            val provider = ComponentName(context, KitsuneHomeWidgetProvider::class.java)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                                manager.isRequestPinAppWidgetSupported
                            ) {
                                manager.requestPinAppWidget(provider, null, null)
                            } else {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.settings_widget_pin_unsupported),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_pin_widget_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Widgets,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.settings_widget_pin_button),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    FilledTonalButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            KitsuneHomeWidgetProvider.triggerLiveRefresh(context)
                            Toast.makeText(
                                context,
                                context.getString(R.string.settings_widget_refreshed),
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("settings_refresh_widget_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.settings_widget_refresh_button),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.settings_widget_refresh_button),
                            maxLines = 1
                        )
                    }
                }
            }

            // 4. Cuenta
            val accountSummary = remember(
                activeProfile.name,
                cloudSyncState.isSignedIn,
                cloudSyncState.userEmail,
                isAdFreeActive
            ) {
                buildString {
                    append("Perfil: ${activeProfile.name}")
                    append(" · ")
                    append(
                        if (cloudSyncState.isSignedIn) {
                            cloudSyncState.userEmail.ifBlank { "Google activo" }
                        } else {
                            "Sin respaldo"
                        }
                    )
                    if (isAdFreeActive) {
                        append(" · Sin anuncios")
                    }
                }
            }
            SettingsCategoryCard(
                title = stringResource(R.string.settings_category_account),
                summary = accountSummary,
                icon = Icons.Rounded.AccountCircle,
                accentColor = if (cloudSyncState.isSignedIn) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.tertiary
                },
                expanded = expandedCategory == "account",
                onToggle = {
                    expandedCategory = if (expandedCategory == "account") null else "account"
                },
                testTag = "settings_category_account"
            ) {
                OutlinedButton(
                    onClick = onOpenProfileSwitcher,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_switch_profile_button")
                ) {
                    Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Perfil activo: ${activeProfile.name}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Cloud Backup & Sync
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = when {
                            cloudSyncState.isSyncing -> Icons.Rounded.CloudSync
                            cloudSyncState.isSignedIn -> Icons.Rounded.CloudDone
                            else -> Icons.Rounded.CloudOff
                        },
                        contentDescription = null,
                        tint = if (cloudSyncState.isSignedIn) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.cloud_sync_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (!cloudSyncState.isSignedIn) {
                    Text(
                        text = stringResource(R.string.cloud_sync_desc_signed_out),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (authError != null) {
                        Text(
                            text = authError.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Button(
                        onClick = {
                            if (!authBusy) {
                                authBusy = true
                                authError = null
                                coroutineScope.launch {
                                    when (val outcome = GoogleAuthUiHelper.signInInteractive(context, credentialManager)) {
                                        is GoogleSignInOutcome.Success -> onSyncCloudNow()
                                        is GoogleSignInOutcome.Error -> authError = outcome.message
                                        GoogleSignInOutcome.Cancelled -> Unit
                                    }
                                    authBusy = false
                                }
                            }
                        },
                        enabled = !authBusy,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_cloud_signin_button")
                    ) {
                        if (authBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(text = stringResource(R.string.comments_signin_button))
                    }
                } else {
                    Text(
                        text = cloudSyncState.userEmail.ifBlank { cloudSyncState.userName },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            cloudSyncState.isSyncing -> stringResource(R.string.cloud_sync_syncing)
                            cloudSyncState.errorMessage != null -> cloudSyncState.errorMessage.orEmpty()
                            else -> stringResource(
                                R.string.cloud_sync_synced_counts,
                                cloudSyncState.syncedProfilesCount,
                                cloudSyncState.syncedFavoritesCount,
                                cloudSyncState.syncedHistoryCount
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (cloudSyncState.errorMessage != null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.secondary
                        }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSyncCloudNow()
                            },
                            enabled = !cloudSyncState.isSyncing,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_cloud_sync_now")
                        ) {
                            if (cloudSyncState.isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.CloudSync,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.cloud_sync_now),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                coroutineScope.launch {
                                    GoogleAuthUiHelper.signOut(credentialManager)
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("settings_cloud_signout")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = stringResource(R.string.comments_signout_button),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Ad-free purchase card (PayPal + Google account)
                Surface(
                    color = if (isAdFreeActive) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                    } else {
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.10f)
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isAdFreeActive) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.40f)
                        }
                    ),
                    modifier = Modifier.testTag("settings_ad_free_card")
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (isAdFreeActive) {
                                        Icons.Rounded.Verified
                                    } else {
                                        Icons.Rounded.WorkspacePremium
                                    },
                                    contentDescription = null,
                                    tint = if (isAdFreeActive) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.secondary
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = stringResource(
                                        if (isAdFreeActive) R.string.ad_free_active_title else R.string.ad_free_title
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Surface(
                                color = if (isAdFreeActive) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                                } else {
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
                                },
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = if (isAdFreeActive) {
                                        stringResource(R.string.ad_free_active_badge)
                                    } else {
                                        "$${payPalState.priceUsd} USD"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isAdFreeActive) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.secondary
                                    },
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Text(
                            text = stringResource(
                                if (isAdFreeActive) R.string.ad_free_active_desc else R.string.ad_free_desc
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (isAdFreeActive && preferences.payPalOrderId.isNotBlank()) {
                            Text(
                                text = stringResource(R.string.paypal_active_order_info, preferences.payPalOrderId),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        if (!payPalState.statusMessage.isNullOrBlank()) {
                            Text(
                                text = payPalState.statusMessage.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (payPalState.isError) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.secondary
                                }
                            )
                        }

                        if (!isAdFreeActive) {
                            if (!isSignedInWithGoogle) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AccountCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.paypal_signin_required_notice),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            } else if (cloudSyncState.userEmail.isNotBlank()) {
                                Text(
                                    text = stringResource(R.string.paypal_linked_account_info, cloudSyncState.userEmail),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Button(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val launcher = adFreeCheckoutLauncher
                                    if (launcher != null) {
                                        launcher()
                                    } else {
                                        val currentUid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
                                        payPalManager?.startCheckout(activity, userId = currentUid)
                                    }
                                },
                                enabled = !payPalState.isBusy,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_ad_free_paypal_button")
                            ) {
                                if (payPalState.isBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                } else {
                                    Icon(
                                        imageVector = if (isSignedInWithGoogle) {
                                            Icons.Rounded.WorkspacePremium
                                        } else {
                                            Icons.Rounded.AccountCircle
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Text(
                                    text = stringResource(
                                        if (isSignedInWithGoogle) {
                                            R.string.paypal_pay_cta
                                        } else {
                                            R.string.paypal_signin_required_cta
                                        },
                                        payPalState.priceUsd
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (!payPalState.pendingOrderId.isNullOrBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            payPalManager?.verifyPendingOrExistingOrder(captureIfApproved = true)
                                        },
                                        enabled = !payPalState.isBusy,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("settings_ad_free_paypal_verify_button")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.paypal_verify_payment),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(
                                        onClick = { payPalManager?.reopenPendingCheckout(activity) },
                                        enabled = !payPalState.isBusy,
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text(stringResource(R.string.paypal_reopen_checkout))
                                    }
                                    TextButton(
                                        onClick = { payPalManager?.cancelPendingCheckout() },
                                        enabled = !payPalState.isBusy,
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text(stringResource(R.string.paypal_cancel_pending))
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (!isSignedInWithGoogle) {
                                        adFreeCheckoutLauncher?.invoke()
                                    } else {
                                        showPayPalOrderDialog = true
                                    }
                                },
                                enabled = !payPalState.isBusy,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_ad_free_restore_paypal_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.paypal_restore_id_cta),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (!isAdFreeActive) {
                    val adManager = LocalInterstitialAdManager.current
                    val adStatus by (adManager?.adStatus ?: remember { kotlinx.coroutines.flow.MutableStateFlow<InterstitialAdStatus>(InterstitialAdStatus.Idle) })
                        .collectAsStateWithLifecycle()
                    val cadenceInfo = remember(preferences.episodesWatchedForAds) {
                        EpisodeAdCadence.evaluate(preferences.episodesWatchedForAds)
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.testTag("settings_ads_card")
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.settings_ads_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        text = if (cadenceInfo.totalEpisodesCount == 0) {
                                            "1er ep."
                                        } else {
                                            "${cadenceInfo.episodesInCycle}/${EpisodeAdCadence.EPISODES_PER_AD}"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.settings_ads_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LinearProgressIndicator(
                                progress = {
                                    if (cadenceInfo.totalEpisodesCount == 0) {
                                        0f
                                    } else {
                                        cadenceInfo.episodesInCycle / EpisodeAdCadence.EPISODES_PER_AD.toFloat()
                                    }
                                },
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(999.dp))
                            )
                            Text(
                                text = if (cadenceInfo.totalEpisodesCount == 0) {
                                    stringResource(R.string.settings_ads_progress_first)
                                } else {
                                    stringResource(R.string.settings_ads_progress, cadenceInfo.episodesInCycle)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            val adStatusText = when (val s = adStatus) {
                                InterstitialAdStatus.Idle -> stringResource(R.string.settings_ads_status_idle)
                                InterstitialAdStatus.Loading -> stringResource(R.string.settings_ads_status_loading)
                                InterstitialAdStatus.Ready -> stringResource(R.string.settings_ads_status_ready)
                                is InterstitialAdStatus.Failed -> stringResource(R.string.settings_ads_status_failed, s.code, s.message)
                            }
                            Text(
                                text = adStatusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = when (adStatus) {
                                    is InterstitialAdStatus.Failed -> MaterialTheme.colorScheme.error
                                    InterstitialAdStatus.Ready -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            if (adStatus is InterstitialAdStatus.Failed) {
                                OutlinedButton(
                                    onClick = {
                                        adManager?.preload(preferredContext = activity ?: context, forceResetRetries = true)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_ads_reload_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_ads_reload),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun SettingsQuickTile(
    label: String,
    icon: ImageVector,
    active: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tileShape = RoundedCornerShape(14.dp)
    Surface(
        shape = tileShape,
        color = if (active) {
            accentColor.copy(alpha = 0.18f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            width = if (active) 1.3.dp else 1.dp,
            color = if (active) accentColor.copy(alpha = 0.72f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        modifier = modifier
            .heightIn(min = 66.dp)
            .clip(tileShape)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (active) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
                if (active) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = if (active) accentColor else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingsCategoryCard(
    title: String,
    summary: String,
    icon: ImageVector,
    accentColor: Color,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "settings_chevron_$testTag"
    )
    Surface(
        color = if (expanded) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f)
        },
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = if (expanded) 1.3.dp else 1.dp,
            color = if (expanded) {
                accentColor.copy(alpha = 0.62f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            }
        ),
        tonalElevation = if (expanded) 3.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 68.dp)
                    .background(
                        if (expanded) {
                            Brush.horizontalGradient(
                                listOf(
                                    accentColor.copy(alpha = 0.14f),
                                    Color.Transparent
                                )
                            )
                        } else {
                            Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                        }
                    )
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag(testTag),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Subtle anime vertical accent indicator
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(34.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (expanded) accentColor else accentColor.copy(alpha = 0.35f)
                        )
                )
                Surface(
                    shape = CutCornerShape(topStart = 10.dp, topEnd = 4.dp, bottomEnd = 10.dp, bottomStart = 4.dp),
                    color = accentColor.copy(alpha = if (expanded) 0.22f else 0.14f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = if (expanded) 0.55f else 0.25f)),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (expanded) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = if (expanded) {
                        accentColor.copy(alpha = 0.18f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    },
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = if (expanded) "Contraer $title" else "Expandir $title",
                            tint = if (expanded) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer { rotationZ = chevronRotation }
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider(color = accentColor.copy(alpha = 0.22f))
                    content()
                }
            }
        }
    }
}

@Composable
private fun ContinueWatchingCard(
    entry: WatchHistoryEntry,
    onClick: () -> Unit
) {
    val progress = if (entry.durationMs > 0L) {
        (entry.positionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0.15f
    val entryProvider = AnimeProvider.fromId(entry.providerId)
    val remainingLabel = remember(entry.positionMs, entry.durationMs) {
        if (entry.durationMs > 0L) {
            val remMin = ((entry.durationMs - entry.positionMs).coerceAtLeast(0L) / 60_000L).toInt()
            when {
                remMin <= 0 -> "Casi terminado"
                remMin == 1 -> "Queda 1 min"
                else -> "Quedan $remMin min"
            }
        } else {
            "Episodio ${entry.episodeNumber}"
        }
    }
    val cardShape = RoundedCornerShape(16.dp)

    Surface(
        modifier = Modifier
            .width(224.dp)
            .tvFocusHighlight(shape = cardShape)
            .clip(cardShape)
            .clickable(onClick = onClick)
            .testTag("continue_card_${entry.animeSlug}_${entry.episodeNumber}"),
        shape = cardShape,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 4.dp,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(122.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_cinema_backdrop_1795549224193),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (entry.coverUrl.isNotBlank()) {
                    AsyncImage(
                        model = entry.coverUrl,
                        contentDescription = stringResource(R.string.cd_poster, entry.animeTitle),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color(0x4A07090F),
                                    0.45f to Color(0x3807090F),
                                    1.0f to Color(0xCC07090F)
                                )
                            )
                        )
                )
                Surface(
                    color = Color(0xBA07090F),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.22f)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = "Ep. ${entry.episodeNumber}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                Surface(
                    color = if (entryProvider == AnimeProvider.LATANIME) {
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.92f)
                    } else {
                        Color(0xBA07090F)
                    },
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.18f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Text(
                        text = entryProvider.audioTypeLabel(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (entryProvider == AnimeProvider.LATANIME) {
                            MaterialTheme.colorScheme.onSecondary
                        } else {
                            Color.White
                        },
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                Surface(
                    color = Color(0xB807090F),
                    shape = CircleShape,
                    border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.hero_watch_now),
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(Color.White.copy(alpha = 0.22f))
                ) {
                    Box(
                        modifier = Modifier
                            .height(4.dp)
                            .fillMaxWidth(progress)
                            .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary,
                                        MaterialTheme.colorScheme.secondary
                                    )
                                )
                            )
                    )
                }
            }
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = entry.animeTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = remainingLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
