package com.example.ui.screens

import androidx.compose.material.icons.rounded.Share

import android.widget.Toast
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Translate

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.view.KeyEvent as AndroidKeyEvent
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.runtime.Stable
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.lifecycle.compose.currentStateAsState
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlin.math.roundToInt
import coil.compose.AsyncImage
import com.example.R
import com.example.ads.InterstitialAdStatus
import com.example.ads.LocalInterstitialAdManager
import com.example.data.JkAnimeHttpClient
import com.example.downloads.OfflineMediaEngine
import com.example.model.AnimeProvider
import com.example.model.DownloadStatus
import com.example.model.EpisodeItem
import com.example.player.EpisodeMediaSessionManager
import com.example.tvcast.LocalTvCastController
import com.example.tvcast.TvCastUiState
import com.example.ui.components.EpisodeCommentsSheet
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LocalPipController
import com.example.ui.components.TvCastBottomSheet
import com.example.ui.components.TvCastSplitPlayerView
import com.example.ui.components.tvFocusHighlight
import com.example.ui.viewmodel.PlayerViewModel
import com.example.ui.viewmodel.ServerPlaybackSupport
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.Locale

@Composable
fun PlayerScreen(
    viewModel: PlayerViewModel,
    okHttpClient: OkHttpClient,
    onBack: () -> Unit,
    onUnlockCloudflare: (targetUrl: String, onUnlocked: () -> Unit) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val userPreferences by viewModel.userPreferences.collectAsStateWithLifecycle()
    val currentDownload by viewModel.currentDownload.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    val activity = remember(context) { context.findActivity() }
    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.downloadCurrentEpisode()
    }
    val requestDownloadCurrent: () -> Unit = {
        when (currentDownload?.status) {
            DownloadStatus.COMPLETED,
            DownloadStatus.DOWNLOADING,
            DownloadStatus.QUEUED,
            DownloadStatus.RESOLVING -> viewModel.removeCurrentDownload()
            DownloadStatus.FAILED,
            DownloadStatus.PAUSED -> viewModel.retryCurrentDownload()
            null -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    viewModel.downloadCurrentEpisode()
                }
            }
        }
    }
    val pipController = LocalPipController.current
    val tvCastController = LocalTvCastController.current
    val tvCastState by (tvCastController?.uiState ?: remember { MutableStateFlow(TvCastUiState()) })
        .collectAsStateWithLifecycle()
    val adManager = LocalInterstitialAdManager.current
    val isInPipMode by (pipController?.isInPictureInPictureMode ?: remember { MutableStateFlow(false) })
        .collectAsStateWithLifecycle()
    var isFullscreen by remember { mutableStateOf(true) }
    var showEpisodesSheet by remember { mutableStateOf(false) }
    var showServersSheet by remember { mutableStateOf(false) }
    var showAudioPickerDialog by remember { mutableStateOf(false) }
    var pendingAudioSwitchPosMs by remember { mutableLongStateOf(0L) }
    var showCommentsSheet by remember { mutableStateOf(false) }
    var showCreateShortSheet by remember { mutableStateOf(false) }
    var shortInitialPosMs by remember { mutableLongStateOf(0L) }
    var shortEpisodeDurationMs by remember { mutableLongStateOf(0L) }
    var showTvCastSheet by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateAsState()
    val isAdReady by (adManager?.isAdReady ?: remember { MutableStateFlow(false) })
        .collectAsStateWithLifecycle()
    val isAdShowing by (adManager?.isAdShowing ?: remember { MutableStateFlow(false) })
        .collectAsStateWithLifecycle()
    val adStatus by (adManager?.adStatus ?: remember { MutableStateFlow<InterstitialAdStatus>(InterstitialAdStatus.Idle) })
        .collectAsStateWithLifecycle()
    var pendingAdSeq by rememberSaveable { mutableIntStateOf(0) }
    var consumedAdSeq by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(state.adTriggerSeq) {
        if (state.adTriggerSeq > pendingAdSeq) {
            pendingAdSeq = state.adTriggerSeq
            adManager?.preload(preferredContext = activity, forceResetRetries = true)
        }
    }

    LaunchedEffect(pendingAdSeq, consumedAdSeq, isAdReady, adStatus, isInPipMode, lifecycleState, activity) {
        if (pendingAdSeq > consumedAdSeq &&
            !isInPipMode &&
            lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
        ) {
            val shown = adManager?.showIfReadyOrFallback(activity) ?: false
            if (shown) {
                consumedAdSeq = pendingAdSeq
            } else if (adManager != null) {
                // Wait up to 4.5s for Unity Ads to finish loading, then show fallback without canceling background load
                delay(4_500L)
                if (pendingAdSeq > consumedAdSeq && !isInPipMode) {
                    val displayed = if (adManager.isAdReady.value) {
                        adManager.showIfReady(activity) || adManager.showFallbackNow(keepPendingLoad = true)
                    } else {
                        adManager.showFallbackNow(keepPendingLoad = true)
                    }
                    if (displayed) {
                        consumedAdSeq = pendingAdSeq
                    }
                }
            }
        }
    }

    if (showCommentsSheet && !isInPipMode) {
        EpisodeCommentsSheet(
            providerId = state.provider.id,
            slug = state.slug,
            animeTitle = state.animeTitle,
            episodeNumber = state.episodeNumber,
            onDismiss = { showCommentsSheet = false }
        )
    }

    if (showCreateShortSheet && !isInPipMode) {
        val toastContext = LocalContext.current
        val successMsg = stringResource(R.string.shorts_create_success)
        val currentResolved = state.resolvedVideo
        com.example.ui.components.CreateAnimeShortSheet(
            animeTitle = state.animeTitle,
            episodeNumber = state.episodeNumber,
            providerId = state.provider.id,
            initialPositionMs = shortInitialPosMs,
            episodeDurationMs = shortEpisodeDurationMs,
            streamUrl = currentResolved?.streamUrl,
            isHls = currentResolved?.isHls == true,
            headers = currentResolved?.headers.orEmpty(),
            okHttpClient = okHttpClient,
            coverUrl = state.coverUrl,
            offlineCacheKey = currentResolved?.offlineCacheKey,
            onDismiss = { showCreateShortSheet = false },
            onPublish = { user, startMs, endMs, caption, spoiler ->
                viewModel.publishShort(
                    user = user,
                    startPositionMs = startMs,
                    endPositionMs = endMs,
                    caption = caption,
                    spoiler = spoiler
                )
            },
            onPublishedSuccess = {
                showCreateShortSheet = false
                android.widget.Toast.makeText(
                    toastContext,
                    successMsg,
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    if (showTvCastSheet && !isInPipMode) {
        TvCastBottomSheet(
            onDismiss = { showTvCastSheet = false }
        )
    }

    if (state.showCompleteAnimePrompt && !isInPipMode) {
        val toastContext = LocalContext.current
        AlertDialog(
            onDismissRequest = viewModel::dismissCompleteAnimePrompt,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(
                    text = "¡Terminaste el último episodio!",
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Text(
                    text = "¿Quieres marcar \"${state.animeTitle}\" como Completado en tu lista y estadísticas?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.confirmMarkAnimeCompleted()
                        android.widget.Toast.makeText(
                            toastContext,
                            "\"${state.animeTitle}\" marcado como Completado.",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.testTag("player_mark_completed_confirm")
                ) {
                    Text("Marcar completado", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissCompleteAnimePrompt,
                    modifier = Modifier.testTag("player_mark_completed_dismiss")
                ) {
                    Text("Ahora no")
                }
            }
        )
    }

    if (showEpisodesSheet && !isInPipMode) {
        PlayerEpisodesBottomSheet(
            animeTitle = state.animeTitle,
            currentEpisodeNumber = state.episodeNumber,
            episodes = state.episodes,
            isLoading = state.isLoadingEpisodesList,
            onSelectEpisode = { ep ->
                showEpisodesSheet = false
                if (ep.number != state.episodeNumber) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.loadEpisode(ep.number, ep.url)
                }
            },
            onDismiss = { showEpisodesSheet = false }
        )
    }

    if (showServersSheet && !isInPipMode) {
        PlayerServersBottomSheet(
            servers = state.servers,
            availableAudioTypes = state.availableAudioTypes,
            selectedAudio = state.selectedAudio,
            selectedServerUrl = state.selectedServerUrl,
            selectedServerIndex = state.selectedServerIndex,
            serverSupportMap = state.serverSupportMap,
            onSelectAudio = { code ->
                val posMs = shortInitialPosMs.takeIf { it > 0L } ?: state.resumePositionMs
                viewModel.setSelectedAudio(
                    audio = code,
                    persistPreference = (code == "sub" || code == "dub"),
                    resumePosMs = posMs.takeIf { it > 0L }
                )
            },
            onSelectServer = { idx ->
                showServersSheet = false
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                viewModel.selectServer(idx)
            },
            onDismiss = { showServersSheet = false }
        )
    }

    if (showAudioPickerDialog && !isInPipMode && state.availableAudioTypes.isNotEmpty()) {
        PlayerAudioPickerDialog(
            availableAudioTypes = state.availableAudioTypes,
            activeAudioCode = state.activeAudioCode(),
            servers = state.servers,
            onSelectAudio = { chosenCode ->
                showAudioPickerDialog = false
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val posMs = pendingAudioSwitchPosMs.takeIf { it > 0L }
                    ?: shortInitialPosMs.takeIf { it > 0L }
                    ?: state.resumePositionMs
                viewModel.setSelectedAudio(
                    audio = chosenCode,
                    persistPreference = (chosenCode == "sub" || chosenCode == "dub"),
                    resumePosMs = posMs.takeIf { it > 0L }
                )
            },
            onDismiss = { showAudioPickerDialog = false }
        )
    }

    // Handle orientation & immersive system bars on fullscreen toggle
    DisposableEffect(isFullscreen, isInPipMode) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (isInPipMode) {
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        } else if (isFullscreen) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            controller?.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Re-hide system bars cleanly after returning from fullscreen AdActivity
    LaunchedEffect(isFullscreen, isInPipMode, isAdShowing) {
        if (isFullscreen && !isInPipMode && !isAdShowing) {
            val window = activity?.window ?: return@LaunchedEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    val isCastingEpisodeToTv = tvCastState.isPresentationShowing &&
        tvCastState.isSharingEnabled &&
        tvCastState.isVideoRoutedToTv &&
        !isInPipMode

    // Automatically return to vertical orientation when casting so the split view
    // (controls on top, episode selector on bottom) is immediately ergonomic.
    LaunchedEffect(isCastingEpisodeToTv) {
        if (isCastingEpisodeToTv && isFullscreen) {
            isFullscreen = false
        }
    }

    // Keep TvScreenCastController updated whenever an episode resolves (including while in split TV cast view)
    LaunchedEffect(
        tvCastController,
        state.resolvedVideo?.streamUrl,
        state.resolvedVideo?.isHls,
        state.resolvedVideo?.headers,
        state.animeTitle,
        state.episodeNumber,
        state.coverUrl,
        isCastingEpisodeToTv
    ) {
        val resolved = state.resolvedVideo
        val url = resolved?.streamUrl
        if (tvCastController != null && !url.isNullOrBlank()) {
            val isHlsStream = resolved.isHls ||
                url.contains(".m3u8", ignoreCase = true) ||
                url.contains("master.txt", ignoreCase = true)
            val safeHeaders = OfflineMediaEngine.sanitizeMediaHeaders(resolved.headers)
            tvCastController.updateActiveMediaSource(
                streamUrl = url,
                isHls = isHlsStream,
                headers = safeHeaders,
                animeTitle = state.animeTitle,
                episodeNumber = state.episodeNumber,
                coverUrl = state.coverUrl,
                startPositionMs = state.resumePositionMs.coerceAtLeast(0L)
            )
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        if (isCastingEpisodeToTv) {
            val hasPrevEp = state.episodeNumber > 1 ||
                state.episodes.any { it.number < state.episodeNumber }
            TvCastSplitPlayerView(
                animeTitle = state.animeTitle,
                episodeNumber = state.episodeNumber,
                coverUrl = state.coverUrl,
                episodes = state.episodes,
                isLoadingEpisodes = state.isLoadingEpisodesList,
                isResolvingStream = state.isLoadingServers || state.isResolvingStream,
                hasPrevEpisode = hasPrevEp,
                hasNextEpisode = state.hasNextEpisode,
                tvCastState = tvCastState,
                onBack = onBack,
                onOpenCastSheet = { showTvCastSheet = true },
                onOpenServers = { showServersSheet = true },
                onPrevEpisode = viewModel::skipToPreviousEpisodeIfAvailable,
                onNextEpisode = viewModel::skipToNextEpisodeIfAvailable,
                onSelectEpisode = { epNum ->
                    val epUrl = state.episodes.firstOrNull { it.number == epNum }?.url.orEmpty()
                    viewModel.loadEpisode(epNum, epUrl)
                },
                onTogglePlayPause = { tvCastController?.toggleRemotePlayPause() },
                onSeekBy = { delta -> tvCastController?.seekRemoteBy(delta) },
                onSeekTo = { target -> tvCastController?.seekRemoteTo(target) },
                onToggleMute = { tvCastController?.toggleRemoteMute() },
                onWatchOnPhone = { tvCastController?.setVideoRoutedToTv(false) },
                onDisconnect = { tvCastController?.disconnectAll() },
                modifier = Modifier.padding(innerPadding)
            )
        } else {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .let { if (!isFullscreen && !isInPipMode) it.statusBarsPadding().navigationBarsPadding() else it }
        ) {
        val adaptiveTheaterMaxHeight = if (!isFullscreen && !isInPipMode && maxWidth > maxHeight) {
            (maxHeight * 0.62f).coerceAtLeast(180.dp)
        } else {
            maxHeight
        }
        Column(modifier = Modifier.fillMaxSize()) {
            // Video Theater Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .let {
                        if (isFullscreen || isInPipMode) it.fillMaxSize()
                        else it.heightIn(max = adaptiveTheaterMaxHeight).aspectRatio(16f / 9f)
                    }
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                val resolved = state.resolvedVideo
                when {
                    state.isLoadingServers || state.isResolvingStream -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (state.isLoadingServers) {
                                    "Extrayendo servidores nativos…"
                                } else {
                                    "Resolviendo stream directo…"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White
                            )
                        }
                    }

                    state.errorMessage != null -> {
                        ErrorStateView(
                            message = state.errorMessage.orEmpty(),
                            onRetry = { viewModel.loadEpisode(state.episodeNumber) },
                            onUnlockCloudflare = state.blockedUrl?.let { blocked ->
                                {
                                    onUnlockCloudflare(blocked) {
                                        viewModel.loadEpisode(state.episodeNumber)
                                    }
                                }
                            }
                        )
                    }

                    resolved != null && !resolved.streamUrl.isNullOrBlank() -> {
                        val hasPrevEp = state.episodeNumber > 1 ||
                            state.episodes.any { it.number < state.episodeNumber }
                        val nextEpNumber = state.episodes
                            .firstOrNull { it.number > state.episodeNumber }?.number
                            ?: (state.episodeNumber + 1)
                        NativeExoPlayerBox(
                            streamUrl = resolved.streamUrl,
                            isHls = resolved.isHls,
                            headers = resolved.headers,
                            offlineCacheKey = resolved.offlineCacheKey,
                            okHttpClient = okHttpClient,
                            slug = state.slug,
                            animeTitle = state.animeTitle,
                            coverUrl = state.coverUrl,
                            provider = state.provider,
                            episodeNumber = state.episodeNumber,
                            episodeUrl = state.episodeUrl,
                            resumePositionMs = state.resumePositionMs,
                            isFullscreen = isFullscreen,
                            isInPipMode = isInPipMode,
                            hasPrevEpisode = hasPrevEp,
                            hasNextEpisode = state.hasNextEpisode,
                            nextEpisodeNumber = nextEpNumber,
                            autoPlayNext = userPreferences.autoPlayNext,
                            autoSkipOpening = userPreferences.autoSkipOpening,
                            hasEpisodesList = state.episodes.isNotEmpty() || state.isLoadingEpisodesList,
                            hasServers = state.servers.isNotEmpty(),
                            canSwitchAudio = state.availableAudioTypes.size > 1,
                            currentAudioLabel = state.activeAudioLabel(),
                            nextAudioLabel = state.nextAudioLabel(),
                            isSwitchingAudio = state.isSwitchingAudio,
                            onSwitchAudio = { posMs ->
                                if (state.availableAudioTypes.size > 1) {
                                    pendingAudioSwitchPosMs = posMs
                                    showAudioPickerDialog = true
                                } else {
                                    Toast.makeText(
                                        context,
                                        "No hay otro idioma disponible para el episodio ${state.episodeNumber}.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            onOpenEpisodes = { showEpisodesSheet = true },
                            onOpenServers = { showServersSheet = true },
                            onOpenComments = { showCommentsSheet = true },
                            onOpenCreateShort = { posMs, durMs ->
                                shortInitialPosMs = posMs
                                shortEpisodeDurationMs = durMs
                                showCreateShortSheet = true
                            },
                            onOpenTvCast = { showTvCastSheet = true },
                            onToggleFullscreen = { isFullscreen = !isFullscreen },
                            onBack = onBack,
                            onPrevEpisode = viewModel::skipToPreviousEpisodeIfAvailable,
                            onNextEpisode = viewModel::skipToNextEpisodeIfAvailable,
                            onPlaybackError = viewModel::onNativePlaybackFailed,
                            onSaveProgress = { ep, posMs, durMs, url ->
                                shortInitialPosMs = posMs
                                if (durMs > 0L) shortEpisodeDurationMs = durMs
                                tvCastController?.updateLocalPositionHint(posMs, durMs)
                                viewModel.saveWatchProgress(ep, posMs, durMs, url)
                            }
                        )
                    }
                }

                // Top bar overlay in fullscreen while loading or on error so user can always go back or switch servers
                if ((isFullscreen && !isInPipMode) &&
                    (state.isLoadingServers || state.isResolvingStream || state.errorMessage != null)
                ) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .displayCutoutPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("player_fullscreen_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back),
                                    tint = Color.White
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = state.animeTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Episodio ${state.episodeNumber}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        if (state.servers.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { showServersSheet = true },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = Color(0x990A0E18),
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("player_fullscreen_servers_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Dns,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Servidores",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }

            // Below-player details, episode switcher, and native server list (hidden in fullscreen & PiP)
            if (!isFullscreen && !isInPipMode) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Title & Episode Bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.animeTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Episodio ${state.episodeNumber}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                val hasMultipleAudios = state.availableAudioTypes.size > 1
                                val canSwitchAudio = hasMultipleAudios && !state.isSwitchingAudio
                                val currentAudioLabel = state.activeAudioLabel()
                                val altLabel = state.nextAudioLabel()
                                Surface(
                                    onClick = {
                                        if (canSwitchAudio) {
                                            pendingAudioSwitchPosMs = shortInitialPosMs.takeIf { it > 0L } ?: state.resumePositionMs
                                            showAudioPickerDialog = true
                                        }
                                    },
                                    enabled = hasMultipleAudios,
                                    color = if (hasMultipleAudios) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("player_switch_audio_button")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = currentAudioLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (hasMultipleAudios) {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                        if (state.isSwitchingAudio) {
                                            CircularProgressIndicator(
                                                strokeWidth = 1.8.dp,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        } else if (hasMultipleAudios) {
                                            Icon(
                                                imageVector = Icons.Rounded.SwapHoriz,
                                                contentDescription = "Cambiar a $altLabel",
                                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        IconButton(
                            onClick = {
                                val shareText = com.example.notifications.DeepLinkIntentHelper.buildEpisodeShareText(
                                    title = state.animeTitle,
                                    episodeNumber = state.episodeNumber,
                                    slug = state.slug,
                                    provider = state.provider,
                                    explicitEpisodeUrl = state.episodeUrl
                                )
                                val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(android.content.Intent.EXTRA_SUBJECT, state.animeTitle)
                                    putExtra(android.content.Intent.EXTRA_TEXT, shareText)
                                }
                                runCatching {
                                    context.startActivity(
                                        android.content.Intent.createChooser(sendIntent, "Compartir episodio")
                                    )
                                }
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("player_share_button")
                        ) {
                            Icon(
                                imageVector = androidx.compose.material.icons.Icons.Rounded.Share,
                                contentDescription = "Compartir episodio",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { requestDownloadCurrent() },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_download_button")
                        ) {
                            when (currentDownload?.status) {
                                DownloadStatus.RESOLVING,
                                DownloadStatus.QUEUED,
                                DownloadStatus.DOWNLOADING -> {
                                    CircularProgressIndicator(
                                        progress = {
                                            if (currentDownload?.status == DownloadStatus.DOWNLOADING) {
                                                ((currentDownload?.progressPercent ?: 0) / 100f).coerceIn(0.05f, 0.99f)
                                            } else 0.25f
                                        },
                                        strokeWidth = 2.5.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                DownloadStatus.COMPLETED -> {
                                    Icon(
                                        imageVector = Icons.Rounded.DownloadDone,
                                        contentDescription = stringResource(R.string.downloads_action_delete),
                                        tint = Color(0xFF22C55E)
                                    )
                                }
                                DownloadStatus.FAILED -> {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = stringResource(R.string.downloads_action_retry),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                                else -> {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = stringResource(R.string.downloads_action_download)
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = { showCreateShortSheet = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_create_short_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCut,
                                contentDescription = stringResource(R.string.player_create_short_cd)
                            )
                        }
                        IconButton(
                            onClick = { showCommentsSheet = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_comments_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Forum,
                                contentDescription = stringResource(R.string.comments_title)
                            )
                        }
                        IconButton(
                            onClick = { showTvCastSheet = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_cast_tv_button")
                        ) {
                            Icon(
                                imageVector = if (tvCastState.isPresentationShowing) {
                                    Icons.Rounded.CastConnected
                                } else {
                                    Icons.Rounded.Cast
                                },
                                contentDescription = stringResource(R.string.cast_tv_cd),
                                tint = if (tvCastState.isPresentationShowing) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onBackground
                                }
                            )
                        }
                    }

                    // Prev / Episodes / Next Episode Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val hasPrevPortrait = state.episodeNumber > 1 ||
                            state.episodes.any { it.number < state.episodeNumber }
                        OutlinedButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.skipToPreviousEpisodeIfAvailable()
                            },
                            enabled = hasPrevPortrait,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("player_prev_episode")
                        ) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.player_prev_episode),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (state.episodes.isNotEmpty() || state.isLoadingEpisodesList) {
                            OutlinedButton(
                                onClick = { showEpisodesSheet = true },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("player_episodes_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (state.episodes.isNotEmpty()) {
                                        "Eps (${state.episodes.size})"
                                    } else {
                                        stringResource(R.string.episodes_title)
                                    },
                                    maxLines = 1
                                )
                            }
                        }

                        if (state.hasNextEpisode) {
                            OutlinedButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.skipToNextEpisodeIfAvailable()
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("player_next_episode")
                            ) {
                                Text(
                                    text = stringResource(R.string.player_next_episode),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(Icons.Rounded.SkipNext, contentDescription = null)
                            }
                        }
                    }

                    // Active Native Playback Banner
                    val activeServer = state.servers.getOrNull(state.selectedServerIndex)
                    val resolvedVideo = state.resolvedVideo
                    if (activeServer != null && resolvedVideo != null && !resolvedVideo.streamUrl.isNullOrBlank()) {
                        Surface(
                            color = Color(0x2622C55E),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0x444ADE80)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("active_playback_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SmartDisplay,
                                    contentDescription = null,
                                    tint = Color(0xFF4ADE80),
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    val castingNow = tvCastState.isPresentationShowing &&
                                        tvCastState.isSharingEnabled &&
                                        tvCastState.isVideoRoutedToTv
                                    Text(
                                        text = "${activeServer.name} · Nativo",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (castingNow) {
                                            stringResource(
                                                R.string.cast_tv_connected_playing,
                                                tvCastState.activeDisplay?.name ?: "TV"
                                            ) + " · " + stringResource(R.string.cast_tv_controls_hint)
                                        } else {
                                            "Reproducción nativa en ExoPlayer · Doble toque para adelantar o retroceder 10s"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (tvCastState.isPresentationShowing && tvCastState.isSharingEnabled && tvCastController != null) {
                                    OutlinedButton(
                                        onClick = {
                                            tvCastController.setVideoRoutedToTv(!tvCastState.isVideoRoutedToTv)
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .heightIn(min = 42.dp)
                                            .testTag("player_banner_cast_route_toggle")
                                    ) {
                                        Icon(
                                            imageVector = if (tvCastState.isVideoRoutedToTv) {
                                                Icons.Rounded.PhoneAndroid
                                            } else {
                                                Icons.Rounded.Tv
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (tvCastState.isVideoRoutedToTv) {
                                                stringResource(R.string.cast_tv_watch_on_phone)
                                            } else {
                                                stringResource(R.string.cast_tv_send_to_tv)
                                            },
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Native Server Selector
                    if (state.servers.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.servers_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "Solo servidores nativos",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (state.availableAudioTypes.size > 1) {
                                val hasBothDubs = "dub" in state.availableAudioTypes && "castellano" in state.availableAudioTypes
                                val audioOptions = buildList {
                                    add("all" to "Todos")
                                    state.availableAudioTypes.forEach { code ->
                                        val label = when (code) {
                                            "sub" -> "Subtitulado"
                                            "dub" -> if (hasBothDubs) "Latino" else "Doblado"
                                            "castellano" -> "Castellano"
                                            else -> code
                                        }
                                        add(code to label)
                                    }
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(end = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    itemsIndexed(audioOptions) { _, (code, label) ->
                                        val isAudioSelected = state.selectedAudio.equals(code, ignoreCase = true)
                                        FilterChip(
                                            selected = isAudioSelected,
                                            onClick = {
                                                val posMs = shortInitialPosMs.takeIf { it > 0L } ?: state.resumePositionMs
                                                viewModel.setSelectedAudio(
                                                    audio = code,
                                                    persistPreference = (code == "sub" || code == "dub"),
                                                    resumePosMs = posMs.takeIf { it > 0L }
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = label,
                                                    fontWeight = if (isAudioSelected) FontWeight.Bold else FontWeight.Medium
                                                )
                                            },
                                            modifier = Modifier.testTag("player_audio_chip_$code")
                                        )
                                    }
                                }
                            }
                            val indexedServers = remember(state.servers, state.selectedAudio) {
                                val all = state.servers.mapIndexed { i, s -> i to s }
                                val sel = state.selectedAudio.trim().lowercase()
                                if (sel == "sub" || sel == "dub" || sel == "castellano") {
                                    all.filter { (_, s) -> s.audioType.equals(sel, ignoreCase = true) }
                                        .ifEmpty { all }
                                } else {
                                    all
                                }
                            }
                            LazyRow(
                                contentPadding = PaddingValues(end = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                itemsIndexed(indexedServers) { _, (idx, server) ->
                                    val key = server.decodedEmbedUrl.ifBlank { "${server.name}_${server.rawUrl}" }
                                    val selected = key == state.selectedServerUrl || idx == state.selectedServerIndex
                                    val support = state.serverSupportMap[key] ?: ServerPlaybackSupport.AVAILABLE
                                    val audioShortTag = when (server.audioType.trim().lowercase()) {
                                        "dub" -> "LAT"
                                        "castellano" -> "ESP"
                                        "sub" -> "SUB"
                                        else -> ""
                                    }
                                    val tagText = when (support) {
                                        ServerPlaybackSupport.AVAILABLE -> "Disponible"
                                        ServerPlaybackSupport.CHECKING -> "Verificando"
                                        ServerPlaybackSupport.NATIVE_STREAM -> "Nativo"
                                        ServerPlaybackSupport.UNAVAILABLE -> "No disp."
                                    }
                                    val badgeColor = when (support) {
                                        ServerPlaybackSupport.AVAILABLE -> MaterialTheme.colorScheme.secondary
                                        ServerPlaybackSupport.CHECKING -> MaterialTheme.colorScheme.onSurfaceVariant
                                        ServerPlaybackSupport.NATIVE_STREAM -> Color(0xFF22C55E)
                                        ServerPlaybackSupport.UNAVAILABLE -> MaterialTheme.colorScheme.error
                                    }
                                    FilterChip(
                                        selected = selected,
                                        onClick = { viewModel.selectServer(idx) },
                                        leadingIcon = {
                                            when (support) {
                                                ServerPlaybackSupport.CHECKING -> {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(14.dp),
                                                        strokeWidth = 2.dp,
                                                        color = if (selected) Color.White else MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                                ServerPlaybackSupport.AVAILABLE,
                                                ServerPlaybackSupport.NATIVE_STREAM,
                                                ServerPlaybackSupport.UNAVAILABLE -> {
                                                    Icon(
                                                        imageVector = Icons.Rounded.SmartDisplay,
                                                        contentDescription = tagText,
                                                        tint = when {
                                                            selected -> Color.White
                                                            support == ServerPlaybackSupport.NATIVE_STREAM -> Color(0xFF4ADE80)
                                                            else -> MaterialTheme.colorScheme.secondary
                                                        },
                                                        modifier = Modifier.size(17.dp)
                                                    )
                                                }
                                            }
                                        },
                                        label = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = server.name,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                )
                                                if (audioShortTag.isNotEmpty()) {
                                                    Surface(
                                                        color = if (selected) {
                                                            Color.White.copy(alpha = 0.28f)
                                                        } else {
                                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                                        },
                                                        shape = RoundedCornerShape(6.dp)
                                                    ) {
                                                        Text(
                                                            text = audioShortTag,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (selected) Color.White else MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                Surface(
                                                    color = if (selected) {
                                                        Color.White.copy(alpha = 0.22f)
                                                    } else {
                                                        badgeColor.copy(alpha = 0.18f)
                                                    },
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text(
                                                        text = tagText,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (selected) Color.White else badgeColor,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = Color.White
                                        ),
                                        modifier = Modifier.testTag("server_chip_$idx")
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
}

private enum class PlayerSwipeMode {
    BRIGHTNESS,
    VOLUME
}

private data class PlayerSwipeHud(
    val mode: PlayerSwipeMode,
    val fraction: Float
)

private data class VideoQualityOption(
    val label: String,
    val height: Int,
    val bitrate: Int,
    val groupIndex: Int,
    val trackIndex: Int
)

@Stable
private class PlaybackClockState {
    var positionMs by mutableLongStateOf(0L)
    var bufferedMs by mutableLongStateOf(0L)
    var durationMs by mutableLongStateOf(0L)
}

@OptIn(UnstableApi::class)
@Composable
private fun NativeExoPlayerBox(
    streamUrl: String,
    isHls: Boolean,
    headers: Map<String, String>,
    offlineCacheKey: String? = null,
    okHttpClient: OkHttpClient,
    slug: String,
    animeTitle: String,
    coverUrl: String,
    provider: AnimeProvider,
    episodeNumber: Int,
    episodeUrl: String,
    resumePositionMs: Long,
    isFullscreen: Boolean,
    isInPipMode: Boolean,
    hasPrevEpisode: Boolean,
    hasNextEpisode: Boolean,
    nextEpisodeNumber: Int,
    autoPlayNext: Boolean,
    autoSkipOpening: Boolean,
    hasEpisodesList: Boolean,
    hasServers: Boolean,
    canSwitchAudio: Boolean = false,
    currentAudioLabel: String = "",
    nextAudioLabel: String = "",
    isSwitchingAudio: Boolean = false,
    onSwitchAudio: (currentPositionMs: Long) -> Unit = {},
    onOpenEpisodes: () -> Unit,
    onOpenServers: () -> Unit,
    onOpenComments: () -> Unit,
    onOpenCreateShort: (currentPosMs: Long, durationMs: Long) -> Unit = { _, _ -> },
    onOpenTvCast: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onBack: () -> Unit,
    onPrevEpisode: () -> Unit,
    onNextEpisode: () -> Unit,
    onPlaybackError: (String) -> Unit,
    onSaveProgress: (Int, Long, Long, String) -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val focusRequester = remember { FocusRequester() }
    val pipController = LocalPipController.current
    val tvCastController = LocalTvCastController.current
    val tvCastState by (tvCastController?.uiState ?: remember { MutableStateFlow(TvCastUiState()) })
        .collectAsStateWithLifecycle()
    val isCastingVideoToTv = tvCastState.isPresentationShowing &&
        tvCastState.isSharingEnabled &&
        tvCastState.isVideoRoutedToTv
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateAsState()
    val currentOnPrev by rememberUpdatedState(onPrevEpisode)
    val currentOnNext by rememberUpdatedState(onNextEpisode)
    val currentOnSaveProgress by rememberUpdatedState(onSaveProgress)
    val currentAutoSkipOpening by rememberUpdatedState(autoSkipOpening)
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    val adManager = LocalInterstitialAdManager.current
    val isAdShowing by (adManager?.isAdShowing ?: remember { MutableStateFlow(false) })
        .collectAsStateWithLifecycle()

    val isHlsMedia = isHls ||
        streamUrl.contains(".m3u8", ignoreCase = true) ||
        streamUrl.contains("master.txt", ignoreCase = true)

    val exoPlayer = remember(episodeNumber, streamUrl, isHlsMedia, offlineCacheKey) {
        val safeHeaders = OfflineMediaEngine.sanitizeMediaHeaders(headers)
        OfflineMediaEngine.registerHeaders(streamUrl, safeHeaders)
        val cacheDataSourceFactory = OfflineMediaEngine.buildCacheReadOnlyDataSourceFactory(
            context = context,
            okHttpClient = okHttpClient,
            explicitHeaders = safeHeaders
        )
        val mediaSourceFactory = DefaultMediaSourceFactory(cacheDataSourceFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(4))
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                8_000,  // minBufferMs
                22_000, // maxBufferMs
                600,    // bufferForPlaybackMs (faster initial start)
                1_200   // bufferForPlaybackAfterRebufferMs
            )
            .setBackBuffer(5_000, false)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        val mediaItemBuilder = MediaItem.Builder().setUri(streamUrl)
        if (isHlsMedia) {
            mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
            if (!offlineCacheKey.isNullOrBlank()) {
                val cachedKeys = OfflineMediaEngine.getDownloadStreamKeys(context, offlineCacheKey)
                if (cachedKeys.isNotEmpty()) {
                    mediaItemBuilder.setStreamKeys(cachedKeys)
                }
            }
        } else if (!offlineCacheKey.isNullOrBlank()) {
            mediaItemBuilder.setCustomCacheKey(offlineCacheKey)
        }
        val blockedByAd = adManager?.isAdShowing?.value == true
        ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build().apply {
                setSeekParameters(SeekParameters.CLOSEST_SYNC)
                setMediaItem(mediaItemBuilder.build())
                prepare()
                if (resumePositionMs > 3_000L) {
                    seekTo(resumePositionMs)
                }
                playWhenReady = !blockedByAd
            }
    }

    val boundEpisodeNumber = remember(exoPlayer) { episodeNumber }
    val boundEpisodeUrl = remember(exoPlayer) { episodeUrl }
    val clockState = remember(exoPlayer) { PlaybackClockState() }
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var isEnded by remember(exoPlayer) { mutableStateOf(false) }
    var showRemainingTime by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var isControlsLocked by remember { mutableStateOf(false) }
    var lockedHintVisible by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var isHoldSpeedBoosted by remember { mutableStateOf(false) }
    var speedMenuExpanded by remember { mutableStateOf(false) }
    var qualityMenuExpanded by remember { mutableStateOf(false) }
    var videoQualityOptions by remember(exoPlayer) { mutableStateOf<List<VideoQualityOption>>(emptyList()) }
    var activeVideoHeight by remember(exoPlayer) { mutableIntStateOf(0) }
    var selectedQualityHeight by remember(exoPlayer) { mutableStateOf<Int?>(null) }
    var retriedTransient by remember(exoPlayer) { mutableStateOf(false) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var resizeFeedbackLabel by remember { mutableStateOf<String?>(null) }
    var resizeFeedbackSeq by remember { mutableIntStateOf(0) }
    var doubleTapFeedback by remember { mutableStateOf<String?>(null) }
    var doubleTapSeq by remember { mutableIntStateOf(0) }
    var scrubTargetFraction by remember { mutableStateOf<Float?>(null) }
    val scrubInteractionSource = remember { MutableInteractionSource() }
    val isScrubDragged by scrubInteractionSource.collectIsDraggedAsState()
    val isScrubbing = isScrubDragged || scrubTargetFraction != null
    var nextCountdownSec by remember(exoPlayer) { mutableIntStateOf(5) }
    var autoNextCancelled by remember(exoPlayer) { mutableStateOf(false) }
    val endNextFocusRequester = remember { FocusRequester() }
    val showEndNextCard = isEnded && hasNextEpisode && !autoNextCancelled && !isInPipMode
    var autoSkippedOpening by remember(exoPlayer) { mutableStateOf(false) }
    var autoSkipBadgeVisible by remember(exoPlayer) { mutableStateOf(false) }
    var swipeBrightness by remember {
        val initial = context.findActivity()?.window?.attributes?.screenBrightness
            ?.takeIf { it in 0.05f..1f } ?: 0.55f
        mutableFloatStateOf(initial)
    }
    var modifiedBrightness by remember { mutableStateOf(false) }
    var swipeVolumeFraction by remember {
        val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
        val curVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: maxVol / 2
        mutableFloatStateOf((curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f))
    }
    var activeSwipeHud by remember { mutableStateOf<PlayerSwipeHud?>(null) }
    var swipeHudSeq by remember { mutableIntStateOf(0) }

    fun performSkipOpEd() {
        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val total = exoPlayer.duration.coerceAtLeast(0L)
        val isEndingWindow = total > 180_000L && pos >= total - 120_000L
        if (isEndingWindow && hasNextEpisode && pos + 85_000L >= total - 6_000L) {
            onNextEpisode()
            return
        }
        val target = pos + 85_000L
        val clamped = if (total > 1_500L) target.coerceAtMost(total - 1_500L) else target
        exoPlayer.seekTo(clamped)
        clockState.positionMs = clamped
    }

    fun applyVideoQuality(option: VideoQualityOption?) {
        val builder = exoPlayer.trackSelectionParameters.buildUpon()
        if (option == null) {
            builder.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            selectedQualityHeight = null
        } else {
            val videoGroups = exoPlayer.currentTracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
            val targetGroup = videoGroups.getOrNull(option.groupIndex)
            if (targetGroup != null && option.trackIndex in 0 until targetGroup.length) {
                builder.setOverrideForType(
                    TrackSelectionOverride(targetGroup.mediaTrackGroup, option.trackIndex)
                )
                selectedQualityHeight = option.height
            }
        }
        exoPlayer.trackSelectionParameters = builder.build()
        qualityMenuExpanded = false
    }

    DisposableEffect(exoPlayer) {
        var savedReadyForPlayer = false
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                isEnded = playbackState == Player.STATE_ENDED
                if (playbackState == Player.STATE_READY) {
                    val readyDur = exoPlayer.duration.coerceAtLeast(0L)
                    clockState.durationMs = readyDur
                    clockState.bufferedMs = exoPlayer.bufferedPosition.coerceAtLeast(0L)
                    if (!savedReadyForPlayer && readyDur > 0L) {
                        savedReadyForPlayer = true
                        currentOnSaveProgress(
                            boundEpisodeNumber,
                            exoPlayer.currentPosition.coerceAtLeast(0L),
                            readyDur,
                            boundEpisodeUrl
                        )
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val videoGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
                val bestByHeight = linkedMapOf<Int, VideoQualityOption>()
                var selectedHeight = 0
                videoGroups.forEachIndexed { groupIdx, group ->
                    for (trackIdx in 0 until group.length) {
                        if (!group.isTrackSupported(trackIdx)) continue
                        val fmt = group.getTrackFormat(trackIdx)
                        val height = fmt.height
                        if (group.isTrackSelected(trackIdx) && height > 0) {
                            selectedHeight = height
                        }
                        if (height > 0) {
                            val bitrate = fmt.bitrate.coerceAtLeast(0)
                            val label = when {
                                height >= 2160 -> "${height}p (4K)"
                                height >= 1080 -> "${height}p (FHD)"
                                height >= 720 -> "${height}p (HD)"
                                else -> "${height}p"
                            }
                            val existing = bestByHeight[height]
                            if (existing == null || bitrate > existing.bitrate) {
                                bestByHeight[height] = VideoQualityOption(
                                    label = label,
                                    height = height,
                                    bitrate = bitrate,
                                    groupIndex = groupIdx,
                                    trackIndex = trackIdx
                                )
                            }
                        }
                    }
                }
                videoQualityOptions = bestByHeight.values.sortedByDescending { it.height }
                if (selectedHeight > 0) {
                    activeVideoHeight = selectedHeight
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    exoPlayer.seekToDefaultPosition()
                    exoPlayer.prepare()
                    exoPlayer.play()
                    return
                }
                val causes = generateSequence<Throwable>(error) { it.cause }.toList()
                val httpCode = causes
                    .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
                    .firstOrNull()?.responseCode
                val hasUnknownHost = causes.any { it is java.net.UnknownHostException }
                val isTransientHttp = httpCode != null && httpCode in listOf(502, 503, 504)
                val isTransientNetwork = !hasUnknownHost && (
                    isTransientHttp ||
                        error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                        error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                        error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED
                    )
                if (isTransientNetwork && !retriedTransient) {
                    retriedTransient = true
                    exoPlayer.prepare()
                    exoPlayer.play()
                    return
                }
                val causeChain = causes.joinToString(" | ") {
                    "${it.javaClass.simpleName}: ${it.message.orEmpty()}"
                }
                val detail = "${error.errorCodeName} ${httpCode ?: ""} $causeChain"
                onPlaybackError(detail)
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            currentOnSaveProgress(
                boundEpisodeNumber,
                exoPlayer.currentPosition.coerceAtLeast(0L),
                exoPlayer.duration.coerceAtLeast(0L),
                boundEpisodeUrl
            )
            exoPlayer.removeListener(listener)
            exoPlayer.release()
            if (modifiedBrightness) {
                context.findActivity()?.window?.let { window ->
                    val lp = window.attributes
                    lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                    window.attributes = lp
                }
            }
        }
    }

    var wasAdShowing by remember(exoPlayer) { mutableStateOf(isAdShowing) }
    val keepScreenAwake = (isPlaying || isBuffering) && !isEnded && !isAdShowing

    DisposableEffect(context, keepScreenAwake) {
        val window = context.findActivity()?.window
        if (keepScreenAwake) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(isAdShowing, exoPlayer, lifecycleState) {
        if (isAdShowing) {
            wasAdShowing = true
            exoPlayer.playWhenReady = false
            if (exoPlayer.isPlaying) {
                exoPlayer.pause()
            }
        } else if (wasAdShowing && lifecycleState.isAtLeast(Lifecycle.State.STARTED)) {
            wasAdShowing = false
            exoPlayer.playWhenReady = true
            exoPlayer.play()
        }
    }

    // Picture-in-Picture eligibility & background lifecycle pause
    LaunchedEffect(pipController, isPlaying, isAdShowing) {
        pipController?.setPlayerPipEligibility(
            canEnter = !isAdShowing,
            isPlaying = isPlaying && !isAdShowing
        )
    }

    DisposableEffect(pipController) {
        onDispose {
            pipController?.setPlayerPipEligibility(canEnter = false, isPlaying = false)
        }
    }

    DisposableEffect(lifecycleOwner, exoPlayer, pipController) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                val nowInPip = pipController?.isInPictureInPictureMode?.value == true
                if (!nowInPip) {
                    exoPlayer.playWhenReady = false
                    if (exoPlayer.isPlaying) {
                        exoPlayer.pause()
                    }
                }
                currentOnSaveProgress(
                    boundEpisodeNumber,
                    exoPlayer.currentPosition.coerceAtLeast(0L),
                    exoPlayer.duration.coerceAtLeast(0L),
                    boundEpisodeUrl
                )
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Media3 MediaSession + system notification playback controls
    val mediaSessionManager = remember(exoPlayer, slug, provider) {
        EpisodeMediaSessionManager(
            context = context,
            exoPlayer = exoPlayer,
            slug = slug,
            provider = provider,
            onPrevEpisode = { currentOnPrev() },
            onNextEpisode = { currentOnNext() }
        )
    }

    DisposableEffect(mediaSessionManager) {
        onDispose {
            mediaSessionManager.release()
        }
    }

    LaunchedEffect(
        mediaSessionManager,
        animeTitle,
        episodeNumber,
        coverUrl,
        hasPrevEpisode,
        hasNextEpisode,
        isPlaying
    ) {
        mediaSessionManager.updateState(
            title = animeTitle,
            episode = episodeNumber,
            cover = coverUrl,
            hasPrev = hasPrevEpisode,
            hasNext = hasNextEpisode,
            isPlaying = isPlaying
        )
    }

    val currentIsCastingToTv by rememberUpdatedState(isCastingVideoToTv)
    // Periodic UI position, buffered fraction & watch history sync (isolated in clockState)
    LaunchedEffect(exoPlayer) {
        var tick = 0
        var lastSavedPosMs = -1L
        while (true) {
            val dur = exoPlayer.duration.coerceAtLeast(0L)
            if (currentIsCastingToTv) {
                if (dur > 0L) {
                    tvCastController?.updateLocalPositionHint(
                        positionMs = tvCastState.remotePositionMs,
                        durationMs = dur
                    )
                }
                delay(1_000L)
                continue
            }
            val playing = exoPlayer.isPlaying
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            if (dur > 0L) {
                tvCastController?.updateLocalPositionHint(pos, dur)
            }
            if (playing || clockState.durationMs <= 0L || kotlin.math.abs(clockState.positionMs - pos) >= 250L) {
                clockState.positionMs = pos
                clockState.bufferedMs = exoPlayer.bufferedPosition.coerceAtLeast(0L)
                clockState.durationMs = dur
            }

            if (playing) {
                if (currentAutoSkipOpening &&
                    !autoSkippedOpening &&
                    dur > 120_000L &&
                    pos in 5_000L..88_000L
                ) {
                    autoSkippedOpening = true
                    performSkipOpEd()
                    autoSkipBadgeVisible = true
                }

                tick++
                if (tick % 10 == 0 && dur > 0L && (lastSavedPosMs < 0L || kotlin.math.abs(pos - lastSavedPosMs) >= 3_000L)) {
                    lastSavedPosMs = pos
                    currentOnSaveProgress(boundEpisodeNumber, pos, dur, boundEpisodeUrl)
                }
                delay(500L)
            } else {
                delay(1_000L)
            }
        }
    }

    LaunchedEffect(autoSkipBadgeVisible) {
        if (autoSkipBadgeVisible) {
            delay(2_200L)
            autoSkipBadgeVisible = false
        }
    }

    LaunchedEffect(tvCastController, streamUrl, isHlsMedia, headers, animeTitle, episodeNumber, coverUrl) {
        val safeHeaders = OfflineMediaEngine.sanitizeMediaHeaders(headers)
        val startPos = exoPlayer.currentPosition.coerceAtLeast(resumePositionMs).coerceAtLeast(0L)
        val durHint = exoPlayer.duration.coerceAtLeast(0L)
        tvCastController?.updateActiveMediaSource(
            streamUrl = streamUrl,
            isHls = isHlsMedia,
            headers = safeHeaders,
            animeTitle = animeTitle,
            episodeNumber = episodeNumber,
            coverUrl = coverUrl,
            startPositionMs = startPos,
            durationHintMs = durHint
        )
    }

    var wasCastingVideoToTv by remember(exoPlayer) { mutableStateOf(false) }
    LaunchedEffect(isCastingVideoToTv, exoPlayer) {
        if (isCastingVideoToTv) {
            if (exoPlayer.playWhenReady || exoPlayer.isPlaying) {
                exoPlayer.playWhenReady = false
                exoPlayer.pause()
            }
            wasCastingVideoToTv = true
        } else if (wasCastingVideoToTv) {
            wasCastingVideoToTv = false
            val handbackPos = tvCastState.remotePositionMs
            if (handbackPos > 0L) {
                exoPlayer.seekTo(handbackPos)
                clockState.positionMs = handbackPos
            }
            exoPlayer.playWhenReady = true
        }
    }

    LaunchedEffect(isCastingVideoToTv, tvCastState.remotePositionMs, tvCastState.remoteDurationMs, isScrubbing) {
        if (isCastingVideoToTv && !isScrubbing) {
            if (tvCastState.remoteDurationMs > 0L) {
                clockState.durationMs = tvCastState.remoteDurationMs
            }
            if (tvCastState.remotePositionMs >= 0L) {
                clockState.positionMs = tvCastState.remotePositionMs
            }
        }
    }

    DisposableEffect(tvCastController, exoPlayer, isCastingVideoToTv, animeTitle, episodeNumber) {
        if (isCastingVideoToTv) {
            tvCastController?.attachVideoPlayer(
                player = exoPlayer,
                animeTitle = animeTitle,
                episodeNumber = episodeNumber,
                resizeMode = resizeMode
            )
        }
        onDispose {
            tvCastController?.detachVideoPlayer(exoPlayer)
        }
    }

    LaunchedEffect(isCastingVideoToTv, isControlsLocked) {
        if (isCastingVideoToTv && !isControlsLocked) {
            controlsVisible = true
        }
    }

    // Auto-hide ExoPlayer controls (and Skip Opening/Ending inside it) after 3.5s
    // When casting to TV, keep phone controls permanently visible so user can press any button.
    LaunchedEffect(controlsVisible, isPlaying, isControlsLocked, isScrubbing, speedMenuExpanded, qualityMenuExpanded, isCastingVideoToTv) {
        if (isControlsLocked) {
            controlsVisible = false
        } else if (!isCastingVideoToTv && controlsVisible && isPlaying && !isScrubbing && !speedMenuExpanded && !qualityMenuExpanded) {
            delay(3_500L)
            controlsVisible = false
        }
    }

    // Auto-hide lock chip hint
    LaunchedEffect(lockedHintVisible, isControlsLocked) {
        if (isControlsLocked && lockedHintVisible) {
            delay(2_500L)
            lockedHintVisible = false
        }
    }

    // Auto-clear double-tap feedback badge
    LaunchedEffect(doubleTapFeedback, doubleTapSeq) {
        if (doubleTapFeedback != null) {
            delay(760L)
            doubleTapFeedback = null
        }
    }

    // Auto-clear swipe brightness/volume HUD
    LaunchedEffect(activeSwipeHud, swipeHudSeq) {
        if (activeSwipeHud != null) {
            delay(950L)
            activeSwipeHud = null
        }
    }

    // Auto-clear resize mode label pill
    LaunchedEffect(resizeFeedbackLabel, resizeFeedbackSeq) {
        if (resizeFeedbackLabel != null) {
            delay(1_300L)
            resizeFeedbackLabel = null
        }
    }

    // Auto-next episode countdown when video ends (paused while an ad is showing)
    LaunchedEffect(isEnded, hasNextEpisode, autoPlayNext, autoNextCancelled, isAdShowing) {
        if (isEnded && hasNextEpisode && autoPlayNext && !autoNextCancelled && !isAdShowing) {
            for (sec in 5 downTo 1) {
                nextCountdownSec = sec
                delay(1_000L)
            }
            onNextEpisode()
        }
    }

    BackHandler(enabled = isControlsLocked && !isInPipMode) {
        lockedHintVisible = true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val code = keyEvent.nativeKeyEvent.keyCode
                if (isControlsLocked) return@onPreviewKeyEvent false

                when (code) {
                    AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    AndroidKeyEvent.KEYCODE_SPACE -> {
                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        controlsVisible = true
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_PLAY -> {
                        exoPlayer.play()
                        controlsVisible = true
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        exoPlayer.pause()
                        controlsVisible = true
                        true
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_CENTER,
                    AndroidKeyEvent.KEYCODE_ENTER -> {
                        if (!controlsVisible && !showEndNextCard) {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            controlsVisible = true
                            true
                        } else {
                            false
                        }
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_REWIND -> {
                        val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                        exoPlayer.seekTo(target)
                        clockState.positionMs = target
                        doubleTapFeedback = "-10s"
                        doubleTapSeq++
                        true
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (!controlsVisible && !showEndNextCard) {
                            val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                            exoPlayer.seekTo(target)
                            clockState.positionMs = target
                            doubleTapFeedback = "-10s"
                            doubleTapSeq++
                            true
                        } else {
                            false
                        }
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                        val dur = exoPlayer.duration.coerceAtLeast(0L)
                        val rawTarget = exoPlayer.currentPosition + 10_000L
                        val target = if (dur > 0L) rawTarget.coerceAtMost(dur) else rawTarget
                        exoPlayer.seekTo(target)
                        clockState.positionMs = target
                        doubleTapFeedback = "+10s"
                        doubleTapSeq++
                        true
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (!controlsVisible && !showEndNextCard) {
                            val dur = exoPlayer.duration.coerceAtLeast(0L)
                            val rawTarget = exoPlayer.currentPosition + 10_000L
                            val target = if (dur > 0L) rawTarget.coerceAtMost(dur) else rawTarget
                            exoPlayer.seekTo(target)
                            clockState.positionMs = target
                            doubleTapFeedback = "+10s"
                            doubleTapSeq++
                            true
                        } else {
                            false
                        }
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_UP -> {
                        if (!controlsVisible) {
                            if (hasEpisodesList) onOpenEpisodes() else controlsVisible = true
                            true
                        } else {
                            false
                        }
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (!controlsVisible) {
                            controlsVisible = true
                            true
                        } else {
                            false
                        }
                    }
                    AndroidKeyEvent.KEYCODE_PROG_RED,
                    AndroidKeyEvent.KEYCODE_S -> {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        performSkipOpEd()
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_NEXT,
                    AndroidKeyEvent.KEYCODE_CHANNEL_UP -> {
                        if (hasNextEpisode) {
                            onNextEpisode()
                            true
                        } else {
                            false
                        }
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_PREVIOUS,
                    AndroidKeyEvent.KEYCODE_CHANNEL_DOWN -> {
                        if (hasPrevEpisode) {
                            onPrevEpisode()
                            true
                        } else {
                            false
                        }
                    }
                    AndroidKeyEvent.KEYCODE_F,
                    AndroidKeyEvent.KEYCODE_PROG_BLUE -> {
                        onToggleFullscreen()
                        true
                    }
                    else -> false
                }
            }
            .pointerInput(exoPlayer, isControlsLocked, isInPipMode) {
                detectTapGestures(
                    onPress = {
                        try {
                            tryAwaitRelease()
                        } finally {
                            if (isHoldSpeedBoosted) {
                                isHoldSpeedBoosted = false
                                exoPlayer.setPlaybackSpeed(playbackSpeed)
                            }
                        }
                    },
                    onTap = {
                        if (isControlsLocked) {
                            lockedHintVisible = !lockedHintVisible
                        } else if (isCastingVideoToTv) {
                            controlsVisible = true
                        } else {
                            controlsVisible = !controlsVisible
                        }
                    },
                    onDoubleTap = { offset ->
                        if (isControlsLocked) return@detectTapGestures
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val dur = exoPlayer.duration.coerceAtLeast(0L)
                        val isLeftHalf = offset.x < size.width / 2f
                        if (isLeftHalf) {
                            val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                            exoPlayer.seekTo(target)
                            clockState.positionMs = target
                            doubleTapFeedback = "-10s"
                        } else {
                            val rawTarget = exoPlayer.currentPosition + 10_000L
                            val target = if (dur > 0L) rawTarget.coerceAtMost(dur) else rawTarget
                            exoPlayer.seekTo(target)
                            clockState.positionMs = target
                            doubleTapFeedback = "+10s"
                        }
                        doubleTapSeq++
                    },
                    onLongPress = {
                        if (!isControlsLocked && !isInPipMode) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            isHoldSpeedBoosted = true
                            exoPlayer.setPlaybackSpeed(2.0f)
                        }
                    }
                )
            }
            .pointerInput(exoPlayer, isControlsLocked, isInPipMode, controlsVisible) {
                var gestureMode: PlayerSwipeMode? = null
                detectVerticalDragGestures(
                    onDragStart = { startOffset ->
                        if (isControlsLocked || isInPipMode) {
                            gestureMode = null
                            return@detectVerticalDragGestures
                        }
                        val startYFraction = if (size.height > 0) startOffset.y / size.height.toFloat() else 0.5f
                        if (controlsVisible && startYFraction > 0.78f) {
                            gestureMode = null
                            return@detectVerticalDragGestures
                        }
                        gestureMode = if (startOffset.x < size.width / 2f) {
                            PlayerSwipeMode.BRIGHTNESS
                        } else {
                            PlayerSwipeMode.VOLUME
                        }
                        if (gestureMode == PlayerSwipeMode.VOLUME && audioManager != null) {
                            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                            swipeVolumeFraction = (curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
                        }
                    },
                    onVerticalDrag = { change, dragAmount ->
                        val mode = gestureMode ?: return@detectVerticalDragGestures
                        change.consume()
                        val heightPx = size.height.coerceAtLeast(1).toFloat()
                        val delta = -dragAmount / (heightPx * 0.65f)
                        when (mode) {
                            PlayerSwipeMode.BRIGHTNESS -> {
                                val next = (swipeBrightness + delta).coerceIn(0.05f, 1f)
                                swipeBrightness = next
                                modifiedBrightness = true
                                context.findActivity()?.window?.let { window ->
                                    val lp = window.attributes
                                    lp.screenBrightness = next
                                    window.attributes = lp
                                }
                                activeSwipeHud = PlayerSwipeHud(
                                    mode = PlayerSwipeMode.BRIGHTNESS,
                                    fraction = next
                                )
                                swipeHudSeq++
                            }
                            PlayerSwipeMode.VOLUME -> {
                                val am = audioManager ?: return@detectVerticalDragGestures
                                val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                val next = (swipeVolumeFraction + delta).coerceIn(0f, 1f)
                                swipeVolumeFraction = next
                                val targetStep = (next * maxVol).roundToInt().coerceIn(0, maxVol)
                                if (am.getStreamVolume(AudioManager.STREAM_MUSIC) != targetStep) {
                                    am.setStreamVolume(AudioManager.STREAM_MUSIC, targetStep, 0)
                                }
                                activeSwipeHud = PlayerSwipeHud(
                                    mode = PlayerSwipeMode.VOLUME,
                                    fraction = next
                                )
                                swipeHudSeq++
                            }
                        }
                    },
                    onDragEnd = { gestureMode = null },
                    onDragCancel = { gestureMode = null }
                )
            }
    ) {
        AndroidView(
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(
                    R.layout.kitsune_exo_player_view,
                    null,
                    false
                ) as PlayerView).apply {
                    player = if (isCastingVideoToTv) null else exoPlayer
                    useController = false
                    keepScreenOn = keepScreenAwake
                    this.resizeMode = resizeMode
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { view ->
                val desiredPlayer = if (isCastingVideoToTv) null else exoPlayer
                if (view.player !== desiredPlayer) {
                    view.player = desiredPlayer
                }
                if (view.keepScreenOn != keepScreenAwake) {
                    view.keepScreenOn = keepScreenAwake
                }
                if (view.resizeMode != resizeMode) {
                    view.resizeMode = resizeMode
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isCastingVideoToTv) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF070A12)),
                contentAlignment = Alignment.Center
            ) {
                if (coverUrl.isNotBlank()) {
                    AsyncImage(
                        model = coverUrl,
                        contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xC805070E))
                )
            }
        }

        if ((isBuffering && !isCastingVideoToTv) || (isCastingVideoToTv && tvCastState.isSendingMedia)) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Double-tap seek feedback with expanding ripple wave
        val rippleScale = remember { Animatable(0.45f) }
        val rippleAlpha = remember { Animatable(0f) }
        LaunchedEffect(doubleTapSeq, doubleTapFeedback) {
            if (doubleTapFeedback != null && doubleTapSeq > 0) {
                rippleScale.snapTo(0.42f)
                rippleAlpha.snapTo(0.65f)
                launch {
                    rippleScale.animateTo(
                        targetValue = 1.55f,
                        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
                    )
                }
                rippleAlpha.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
                )
            }
        }

        AnimatedVisibility(
            visible = doubleTapFeedback != null && !isInPipMode,
            enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.82f),
            exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.92f),
            modifier = Modifier.fillMaxSize()
        ) {
            val isRewind = doubleTapFeedback == "-10s"
            val primaryColor = MaterialTheme.colorScheme.primary
            Box(modifier = Modifier.fillMaxSize()) {
                // Soft side radial/horizontal aura
                Box(
                    modifier = Modifier
                        .align(if (isRewind) Alignment.CenterStart else Alignment.CenterEnd)
                        .fillMaxSize(0.45f)
                        .background(
                            Brush.horizontalGradient(
                                colors = if (isRewind) {
                                    listOf(primaryColor.copy(alpha = 0.22f), Color.Transparent)
                                } else {
                                    listOf(Color.Transparent, primaryColor.copy(alpha = 0.22f))
                                }
                            )
                        )
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(if (isRewind) Alignment.CenterStart else Alignment.CenterEnd)
                        .padding(horizontal = 42.dp)
                        .size(118.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val baseRadius = size.minDimension * 0.42f
                        drawCircle(
                            color = primaryColor.copy(alpha = rippleAlpha.value * 0.32f),
                            radius = baseRadius * rippleScale.value
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = rippleAlpha.value * 0.65f),
                            radius = baseRadius * rippleScale.value,
                            style = Stroke(width = 2.5.dp.toPx())
                        )
                    }
                    Surface(
                        color = Color(0xD80A0D16),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.85f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (isRewind) {
                                    Icons.Rounded.Replay10
                                } else {
                                    Icons.Rounded.Forward10
                                },
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = doubleTapFeedback.orEmpty(),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        // Hold-to-2x speed pill
        AnimatedVisibility(
            visible = isHoldSpeedBoosted && !isInPipMode,
            enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.9f),
            exit = fadeOut(tween(120)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 16.dp)
        ) {
            Surface(
                color = Color(0xDC0C101C),
                shape = CircleShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FastForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.player_hold_speed_boost),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }

        // Brightness / Volume vertical swipe HUD
        AnimatedVisibility(
            visible = activeSwipeHud != null && !isInPipMode,
            enter = fadeIn(tween(100)) + scaleIn(initialScale = 0.92f),
            exit = fadeOut(tween(160)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 56.dp)
        ) {
            val hud = activeSwipeHud
            if (hud != null) {
                val pct = (hud.fraction * 100f).roundToInt().coerceIn(0, 100)
                val hudIcon = when (hud.mode) {
                    PlayerSwipeMode.BRIGHTNESS -> when {
                        pct >= 70 -> Icons.Rounded.BrightnessHigh
                        pct >= 30 -> Icons.Rounded.BrightnessMedium
                        else -> Icons.Rounded.BrightnessLow
                    }
                    PlayerSwipeMode.VOLUME -> when {
                        pct == 0 -> Icons.AutoMirrored.Rounded.VolumeOff
                        pct < 45 -> Icons.AutoMirrored.Rounded.VolumeDown
                        else -> Icons.AutoMirrored.Rounded.VolumeUp
                    }
                }
                val hudLabel = if (hud.mode == PlayerSwipeMode.BRIGHTNESS) {
                    stringResource(R.string.player_brightness_label)
                } else {
                    stringResource(R.string.player_volume_label)
                }
                Surface(
                    color = Color(0xDF0D111C),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f))
                ) {
                    Column(
                        modifier = Modifier
                            .width(172.dp)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = hudIcon,
                                    contentDescription = hudLabel,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = hudLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                            }
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        LinearProgressIndicator(
                            progress = { hud.fraction.coerceIn(0f, 1f) },
                            color = MaterialTheme.colorScheme.secondary,
                            trackColor = Color.White.copy(alpha = 0.22f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape)
                        )
                    }
                }
            }
        }

        // Resize mode feedback badge
        AnimatedVisibility(
            visible = resizeFeedbackLabel != null && !isInPipMode,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(160)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 16.dp)
        ) {
            Surface(
                color = Color(0xD8121622),
                shape = CircleShape,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))
            ) {
                Text(
                    text = resizeFeedbackLabel.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        // Auto-skip opening feedback badge
        AnimatedVisibility(
            visible = autoSkipBadgeVisible && !isInPipMode,
            enter = fadeIn() + scaleIn(initialScale = 0.9f),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 16.dp)
        ) {
            Surface(
                color = Color(0xD8121622),
                shape = CircleShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FastForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Opening omitido (+85s)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }

        // Lock controls unlock chip
        AnimatedVisibility(
            visible = isControlsLocked && lockedHintVisible && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 14.dp)
        ) {
            Surface(
                color = Color(0xDC121622),
                shape = CircleShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f)),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        isControlsLocked = false
                        lockedHintVisible = false
                        controlsVisible = true
                    }
                    .testTag("exo_unlock_chip")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.player_controls_locked),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            }
        }

        // Floating "Siguiente episodio" pill during ending window before playback ends (isolated clock reader)
        FloatingNextEpisodeOverlay(
            clockState = clockState,
            isEnded = isEnded,
            hasNextEpisode = hasNextEpisode,
            isInPipMode = isInPipMode,
            isControlsLocked = isControlsLocked,
            controlsVisible = controlsVisible,
            nextEpisodeNumber = nextEpisodeNumber,
            onNextEpisode = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onNextEpisode()
            },
            modifier = Modifier.align(Alignment.BottomEnd)
        )

        // End of episode banner (auto-next countdown OR manual choice)
        AnimatedVisibility(
            visible = showEndNextCard,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            Surface(
                color = Color(0xEA0C101B),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.72f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (autoPlayNext) {
                            "Siguiente episodio ($nextEpisodeNumber) en ${nextCountdownSec}s"
                        } else {
                            "Episodio finalizado · Siguiente: Ep. $nextEpisodeNumber"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (autoPlayNext) {
                            TextButton(
                                onClick = { autoNextCancelled = true },
                                modifier = Modifier
                                    .tvFocusHighlight(shape = RoundedCornerShape(10.dp), focusedScale = 1.05f)
                                    .testTag("exo_end_cancel_button")
                            ) {
                                Text("Cancelar", color = Color.White.copy(alpha = 0.8f))
                            }
                        } else {
                            TextButton(
                                onClick = {
                                    exoPlayer.seekTo(0L)
                                    exoPlayer.play()
                                },
                                modifier = Modifier
                                    .tvFocusHighlight(shape = RoundedCornerShape(10.dp), focusedScale = 1.05f)
                                    .testTag("exo_end_replay_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Replay,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Repetir", color = Color.White)
                            }
                        }
                        Button(
                            onClick = onNextEpisode,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier
                                .focusRequester(endNextFocusRequester)
                                .tvFocusHighlight(shape = RoundedCornerShape(10.dp), focusedScale = 1.06f)
                                .testTag("exo_end_next_episode_button")
                        ) {
                            Text(if (autoPlayNext) "Reproducir ahora" else "Siguiente")
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = controlsVisible && !isControlsLocked && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color(0xD805070E),
                            0.28f to Color(0x3605070E),
                            0.68f to Color(0x3605070E),
                            1.0f to Color(0xE205070E)
                        )
                    )
                    .let { if (isFullscreen) it.displayCutoutPadding() else it }
                    .padding(12.dp)
            ) {
                // Top Bar inside ExoPlayer controls (clean frosted glass minimalism)
                val glassPillColor = Color(0xA8090C14)
                val glassPillBorder = Color.White.copy(alpha = 0.18f)
                val exoAnimeShape = RoundedCornerShape(14.dp)
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = if (isFullscreen) Modifier.weight(1f) else Modifier
                    ) {
                        Surface(
                            color = glassPillColor,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, glassPillBorder),
                            modifier = Modifier.size(48.dp)
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.testTag("exo_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back),
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        if (isFullscreen) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            ) {
                                Text(
                                    text = animeTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Episodio $episodeNumber · ${currentAudioLabel.ifBlank { provider.audioTypeLabel() }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Surface(
                                color = glassPillColor,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, glassPillBorder)
                            ) {
                                Text(
                                    text = "Ep. $episodeNumber",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        modifier = Modifier
                            .let { if (isFullscreen) it else it.weight(1f) }
                            .horizontalScroll(rememberScrollState())
                    ) {
                        // In-player Doblado / Subtitulado / Castellano language switch button
                        if (canSwitchAudio) {
                            val altLabel = nextAudioLabel.ifBlank { "otro idioma" }
                            Surface(
                                color = Color(0xD4101422),
                                shape = CircleShape,
                                border = BorderStroke(
                                    1.2.dp,
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.85f)
                                ),
                                modifier = Modifier
                                    .heightIn(min = 38.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = !isSwitchingAudio) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val exactPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                                        onSwitchAudio(exactPosMs)
                                    }
                                    .testTag("exo_switch_audio_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = currentAudioLabel.ifBlank { provider.audioTypeLabel() },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    if (isSwitchingAudio) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.SwapHoriz,
                                            contentDescription = "Cambiar a $altLabel",
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Cast to TV button
                        Surface(
                            color = if (tvCastState.isPresentationShowing) {
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.28f)
                            } else {
                                glassPillColor
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (tvCastState.isPresentationShowing) {
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.8f)
                                } else {
                                    glassPillBorder
                                }
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    if (!isCastingVideoToTv) controlsVisible = false
                                    onOpenTvCast()
                                }
                                .testTag("exo_cast_tv_button")
                        ) {
                            Icon(
                                imageVector = if (tvCastState.isPresentationShowing) {
                                    Icons.Rounded.CastConnected
                                } else {
                                    Icons.Rounded.Cast
                                },
                                contentDescription = stringResource(R.string.cast_tv_cd),
                                tint = if (tvCastState.isPresentationShowing) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    Color.White
                                },
                                modifier = Modifier
                                    .padding(horizontal = 11.dp, vertical = 10.dp)
                                    .size(20.dp)
                            )
                        }

                        if (hasServers) {
                            Surface(
                                color = glassPillColor,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, glassPillBorder),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        if (!isCastingVideoToTv) controlsVisible = false
                                        onOpenServers()
                                    }
                                    .testTag("exo_servers_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Dns,
                                    contentDescription = stringResource(R.string.servers_title),
                                    tint = Color.White,
                                    modifier = Modifier
                                        .padding(horizontal = 11.dp, vertical = 10.dp)
                                        .size(20.dp)
                                )
                            }
                        }

                        if (hasEpisodesList) {
                            Surface(
                                color = glassPillColor,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, glassPillBorder),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        if (!isCastingVideoToTv) controlsVisible = false
                                        onOpenEpisodes()
                                    }
                                    .testTag("exo_episodes_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                    contentDescription = stringResource(R.string.player_episodes_sheet_title),
                                    tint = Color.White,
                                    modifier = Modifier
                                        .padding(horizontal = 11.dp, vertical = 10.dp)
                                        .size(20.dp)
                                )
                            }
                        }

                        // Clip / Short creator button
                        Surface(
                            color = glassPillColor,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, glassPillBorder),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val curPos = exoPlayer.currentPosition.coerceAtLeast(0L)
                                    val curDur = exoPlayer.duration.takeIf { it > 0L } ?: 0L
                                    exoPlayer.playWhenReady = false
                                    if (!isCastingVideoToTv) controlsVisible = false
                                    onOpenCreateShort(curPos, curDur)
                                }
                                .testTag("exo_create_short_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCut,
                                contentDescription = stringResource(R.string.player_create_short_cd),
                                tint = Color.White,
                                modifier = Modifier
                                    .padding(horizontal = 11.dp, vertical = 10.dp)
                                    .size(20.dp)
                            )
                        }

                        // Episode comments button
                        Surface(
                            color = glassPillColor,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, glassPillBorder),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    if (!isCastingVideoToTv) controlsVisible = false
                                    onOpenComments()
                                }
                                .testTag("exo_comments_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Forum,
                                contentDescription = stringResource(R.string.comments_title),
                                tint = Color.White,
                                modifier = Modifier
                                    .padding(horizontal = 11.dp, vertical = 10.dp)
                                    .size(20.dp)
                            )
                        }

                        // Picture-in-Picture button
                        if (pipController?.isPipSupported == true && !isCastingVideoToTv) {
                            Surface(
                                color = glassPillColor,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, glassPillBorder),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        controlsVisible = false
                                        pipController.enterPictureInPicture()
                                    }
                                    .testTag("exo_pip_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PictureInPictureAlt,
                                    contentDescription = stringResource(R.string.player_pip),
                                    tint = Color.White,
                                    modifier = Modifier
                                        .padding(horizontal = 11.dp, vertical = 10.dp)
                                        .size(20.dp)
                                )
                            }
                        }

                        // Lock controls button
                        Surface(
                            color = glassPillColor,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, glassPillBorder),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    isControlsLocked = true
                                    controlsVisible = false
                                    lockedHintVisible = true
                                }
                                .testTag("exo_lock_toggle")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LockOpen,
                                contentDescription = "Bloquear controles",
                                tint = Color.White,
                                modifier = Modifier
                                    .padding(horizontal = 11.dp, vertical = 10.dp)
                                    .size(20.dp)
                            )
                        }

                        // Video Resize / Aspect Mode Cycle
                        val fitMsg = stringResource(R.string.player_resize_fit)
                        val zoomMsg = stringResource(R.string.player_resize_zoom)
                        val fillMsg = stringResource(R.string.player_resize_fill)
                        Surface(
                            color = glassPillColor,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, glassPillBorder),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    resizeMode = when (resizeMode) {
                                        AspectRatioFrameLayout.RESIZE_MODE_FIT -> {
                                            resizeFeedbackLabel = zoomMsg
                                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                        }
                                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> {
                                            resizeFeedbackLabel = fillMsg
                                            AspectRatioFrameLayout.RESIZE_MODE_FILL
                                        }
                                        else -> {
                                            resizeFeedbackLabel = fitMsg
                                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                                        }
                                    }
                                    resizeFeedbackSeq++
                                }
                                .testTag("exo_resize_mode")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AspectRatio,
                                contentDescription = "Cambiar proporción de pantalla",
                                tint = Color.White,
                                modifier = Modifier
                                    .padding(horizontal = 11.dp, vertical = 10.dp)
                                    .size(20.dp)
                            )
                        }

                        // Video Resolution / Quality selector
                        Box {
                            val qualityBadgeText = when {
                                selectedQualityHeight != null -> "${selectedQualityHeight}p"
                                activeVideoHeight > 0 -> "${stringResource(R.string.player_quality_auto)} · ${activeVideoHeight}p"
                                else -> stringResource(R.string.player_quality_auto)
                            }
                            Surface(
                                color = glassPillColor,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, glassPillBorder),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { qualityMenuExpanded = true }
                                    .testTag("exo_quality_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.HighQuality,
                                        contentDescription = stringResource(R.string.player_quality_title),
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = qualityBadgeText,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = qualityMenuExpanded,
                                onDismissRequest = { qualityMenuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (activeVideoHeight > 0) {
                                                "Automático (${activeVideoHeight}p)"
                                            } else {
                                                "Automático (Adaptativo)"
                                            },
                                            fontWeight = if (selectedQualityHeight == null) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    trailingIcon = if (selectedQualityHeight == null) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    onClick = { applyVideoQuality(null) }
                                )
                                videoQualityOptions.forEach { option ->
                                    val selected = selectedQualityHeight == option.height
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = option.label,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        trailingIcon = if (selected) {
                                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                        } else null,
                                        onClick = { applyVideoQuality(option) }
                                    )
                                }
                            }
                        }

                        Box {
                            Surface(
                                color = glassPillColor,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, glassPillBorder),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { speedMenuExpanded = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Speed,
                                        contentDescription = "Velocidad",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "${playbackSpeed}x",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = speedMenuExpanded,
                                onDismissRequest = { speedMenuExpanded = false }
                            ) {
                                listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "${speed}x",
                                                fontWeight = if (playbackSpeed == speed) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        trailingIcon = if (playbackSpeed == speed) {
                                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                        } else null,
                                        onClick = {
                                            playbackSpeed = speed
                                            exoPlayer.setPlaybackSpeed(speed)
                                            speedMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Center Transport Controls (frosted rings + luminous Play/Pause halo)
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(if (isFullscreen) 22.dp else 24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isFullscreen && hasPrevEpisode) {
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onPrevEpisode()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(exoAnimeShape)
                                .background(glassPillColor)
                                .border(1.dp, glassPillBorder, exoAnimeShape)
                                .testTag("exo_prev_episode")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = stringResource(R.string.player_prev_episode),
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            if (isCastingVideoToTv) {
                                tvCastController?.seekRemoteBy(-10_000L)
                            } else {
                                exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                            }
                        },
                        modifier = Modifier
                            .size(50.dp)
                            .clip(exoAnimeShape)
                            .background(glassPillColor)
                            .border(1.dp, glassPillBorder, exoAnimeShape)
                            .testTag("exo_replay_10")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay10,
                            contentDescription = "Retroceder 10 segundos",
                            tint = Color.White,
                            modifier = Modifier.size(27.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CutCornerShape(topStart = 20.dp, bottomEnd = 20.dp, topEnd = 8.dp, bottomStart = 8.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.24f))
                            .border(
                                1.5.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                                CutCornerShape(topStart = 20.dp, bottomEnd = 20.dp, topEnd = 8.dp, bottomStart = 8.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        val effectivePlaying = if (isCastingVideoToTv) tvCastState.isRemotePlaying else isPlaying
                        val playShape = CutCornerShape(topStart = 16.dp, bottomEnd = 16.dp, topEnd = 6.dp, bottomStart = 6.dp)
                        IconButton(
                            onClick = {
                                if (isCastingVideoToTv) {
                                    tvCastController?.toggleRemotePlayPause()
                                } else if (exoPlayer.isPlaying) {
                                    exoPlayer.pause()
                                } else {
                                    exoPlayer.play()
                                }
                            },
                            modifier = Modifier
                                .size(58.dp)
                                .clip(playShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .border(1.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.35f), playShape)
                                .testTag("exo_play_pause")
                        ) {
                            Icon(
                                imageVector = if (effectivePlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.cd_play_pause),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            if (isCastingVideoToTv) {
                                tvCastController?.seekRemoteBy(10_000L)
                            } else {
                                val dur = exoPlayer.duration.coerceAtLeast(0L)
                                val target = exoPlayer.currentPosition + 10_000L
                                val clamped = if (dur > 0L) target.coerceAtMost(dur) else target
                                exoPlayer.seekTo(clamped)
                                clockState.positionMs = clamped
                            }
                        },
                        modifier = Modifier
                            .size(50.dp)
                            .clip(exoAnimeShape)
                            .background(glassPillColor)
                            .border(1.dp, glassPillBorder, exoAnimeShape)
                            .testTag("exo_forward_10")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Forward10,
                            contentDescription = "Adelantar 10 segundos",
                            tint = Color.White,
                            modifier = Modifier.size(27.dp)
                        )
                    }

                    if (isFullscreen && hasNextEpisode) {
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onNextEpisode()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(exoAnimeShape)
                                .background(glassPillColor)
                                .border(1.dp, glassPillBorder, exoAnimeShape)
                                .testTag("exo_next_episode")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = stringResource(R.string.player_next_episode),
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }

                // Bottom Scrub Bar, TV Cast indicator & Fullscreen
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (isCastingVideoToTv) {
                        Surface(
                            color = Color(0xD8090D16),
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f)
                            ),
                            modifier = Modifier.testTag("exo_casting_tv_status_pill")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CastConnected,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.cast_tv_connected_playing,
                                            tvCastState.activeDisplay?.name ?: "TV"
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    IconButton(
                                        onClick = { tvCastController?.toggleRemoteMute() },
                                        modifier = Modifier
                                            .size(32.dp)
                                            .testTag("exo_tv_mute_button")
                                    ) {
                                        Icon(
                                            imageVector = if (tvCastState.isRemoteMuted) {
                                                Icons.AutoMirrored.Rounded.VolumeOff
                                            } else {
                                                Icons.AutoMirrored.Rounded.VolumeUp
                                            },
                                            contentDescription = stringResource(R.string.cast_tv_remote_mute),
                                            tint = if (tvCastState.isRemoteMuted) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                Color.White
                                            },
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Surface(
                                        onClick = { tvCastController?.setVideoRoutedToTv(false) },
                                        color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f),
                                        shape = CircleShape,
                                        modifier = Modifier.testTag("exo_watch_on_phone_button")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.cast_tv_watch_on_phone),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                    Surface(
                                        onClick = { tvCastController?.disconnectAll() },
                                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.20f),
                                        shape = CircleShape,
                                        modifier = Modifier.testTag("exo_tv_disconnect_button")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.cast_tv_disconnect),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.cast_tv_controls_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else if (tvCastState.isPresentationShowing && tvCastState.isSharingEnabled && tvCastController != null) {
                        Surface(
                            onClick = { tvCastController.setVideoRoutedToTv(true) },
                            color = Color(0xCC090D16),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)),
                            modifier = Modifier.testTag("exo_send_to_tv_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tv,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = stringResource(R.string.cast_tv_send_to_tv),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SkipOpEdTopPill(
                            clockState = clockState,
                            onPerformSkip = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                performSkipOpEd()
                            }
                        )
                    }

                    PlaybackScrubSection(
                        clockState = clockState,
                        exoPlayer = exoPlayer,
                        onRemoteSeek = if (isCastingVideoToTv) {
                            { targetMs -> tvCastController?.seekRemoteTo(targetMs) }
                        } else {
                            null
                        },
                        isFullscreen = isFullscreen,
                        isScrubbing = isScrubbing,
                        scrubTargetFraction = scrubTargetFraction,
                        onScrubTargetFractionChange = { scrubTargetFraction = it },
                        scrubInteractionSource = scrubInteractionSource,
                        showRemainingTime = showRemainingTime,
                        onToggleRemainingTime = { showRemainingTime = !showRemainingTime },
                        onToggleFullscreen = onToggleFullscreen,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingNextEpisodeOverlay(
    clockState: PlaybackClockState,
    isEnded: Boolean,
    hasNextEpisode: Boolean,
    isInPipMode: Boolean,
    isControlsLocked: Boolean,
    controlsVisible: Boolean,
    nextEpisodeNumber: Int,
    onNextEpisode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dur = clockState.durationMs
    val pos = clockState.positionMs
    val showFloatingNextEpisode = !isEnded &&
        hasNextEpisode &&
        !isInPipMode &&
        !isControlsLocked &&
        dur > 150_000L &&
        pos >= dur - 105_000L
    val floatingNextBottomPad by animateDpAsState(
        targetValue = if (controlsVisible) 136.dp else 18.dp,
        animationSpec = tween(220),
        label = "floating_next_bottom_pad"
    )
    AnimatedVisibility(
        visible = showFloatingNextEpisode,
        enter = slideInHorizontally(tween(260)) { it / 2 } + fadeIn(tween(220)),
        exit = slideOutHorizontally(tween(200)) { it / 2 } + fadeOut(tween(180)),
        modifier = modifier.padding(end = 16.dp, bottom = floatingNextBottomPad)
    ) {
        Surface(
            onClick = onNextEpisode,
            shape = CircleShape,
            color = Color(0xEB0A0E1A),
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
            tonalElevation = 10.dp,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .tvFocusHighlight(shape = CircleShape, focusedScale = 1.06f)
                .testTag("exo_floating_next_episode")
        ) {
            Row(
                modifier = Modifier.padding(start = 8.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.player_floating_next_ep, nextEpisodeNumber),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun SkipOpEdTopPill(
    clockState: PlaybackClockState,
    onPerformSkip: () -> Unit
) {
    val dur = clockState.durationMs
    val pos = clockState.positionMs
    val inEndingRange = dur > 180_000L && pos >= dur - 120_000L

    Surface(
        color = Color(0xD4101422),
        shape = CircleShape,
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.9f)),
        modifier = Modifier
            .heightIn(min = 38.dp)
            .clip(CircleShape)
            .clickable(onClick = onPerformSkip)
            .testTag("exo_skip_op_ed_button")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.FastForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (inEndingRange) {
                    stringResource(R.string.player_skip_ending)
                } else {
                    stringResource(R.string.player_skip_opening)
                },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

@Composable
private fun PlaybackScrubSection(
    clockState: PlaybackClockState,
    exoPlayer: ExoPlayer,
    onRemoteSeek: ((Long) -> Unit)? = null,
    isFullscreen: Boolean,
    isScrubbing: Boolean,
    scrubTargetFraction: Float?,
    onScrubTargetFractionChange: (Float?) -> Unit,
    scrubInteractionSource: MutableInteractionSource,
    showRemainingTime: Boolean,
    onToggleRemainingTime: () -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentPos = clockState.positionMs
    val bufferedPos = clockState.bufferedMs
    val duration = clockState.durationMs

    val displayFraction = scrubTargetFraction ?: if (duration > 0L) {
        (currentPos.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val displayedTimeMs = if (duration > 0L && scrubTargetFraction != null) {
        (scrubTargetFraction * duration).toLong()
    } else {
        currentPos
    }
    val trackHeight by animateDpAsState(
        targetValue = if (isScrubbing) 7.dp else 3.5.dp,
        animationSpec = tween(160),
        label = "scrub_track_height"
    )
    val thumbSize by animateDpAsState(
        targetValue = if (isScrubbing) 18.dp else 11.dp,
        animationSpec = tween(160),
        label = "scrub_thumb_size"
    )
    val trackGlowAlpha by animateFloatAsState(
        targetValue = if (isScrubbing) 0.45f else 0f,
        animationSpec = tween(160),
        label = "scrub_glow_alpha"
    )

    Column(modifier = modifier) {
        AnimatedVisibility(
            visible = isScrubbing && duration > 0L,
            enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.92f),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(bottom = 4.dp)
        ) {
            Surface(
                color = Color(0xEA0B0F1A),
                shape = CircleShape,
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
                )
            ) {
                Text(
                    text = "${formatDuration(displayedTimeMs)} / ${formatDuration(duration)}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                )
            }
        }

        Surface(
            color = Color(0xBA090C14),
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(
                width = 0.9.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.22f),
                        Color.White.copy(alpha = 0.06f)
                    )
                )
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatDuration(displayedTimeMs),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isScrubbing) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isScrubbing) MaterialTheme.colorScheme.primary else Color.White
                )
                BoxWithConstraints(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .padding(horizontal = 10.dp)
                ) {
                    val totalWidth = maxWidth
                    val bufferedFraction = if (duration > 0L) {
                        (bufferedPos.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    val endingStartFraction = if (duration > 150_000L) {
                        ((duration - 105_000L).toFloat() / duration.toFloat()).coerceIn(0.6f, 0.98f)
                    } else {
                        1f
                    }
                    if (trackGlowAlpha > 0.01f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(displayFraction.coerceIn(0f, 1f))
                                .height(trackHeight + 6.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = trackGlowAlpha))
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(trackHeight)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = if (isScrubbing) 0.32f else 0.20f))
                    )
                    if (endingStartFraction < 0.99f) {
                        Box(
                            modifier = Modifier
                                .offset(x = totalWidth * endingStartFraction)
                                .width(totalWidth * (1f - endingStartFraction))
                                .height(trackHeight)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.38f))
                        )
                    }
                    if (bufferedFraction > 0.005f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(bufferedFraction)
                                .height(trackHeight)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.42f))
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(displayFraction.coerceIn(0f, 1f))
                            .height(trackHeight)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    val thumbOffsetX = ((totalWidth - thumbSize) * displayFraction.coerceIn(0f, 1f))
                        .coerceAtLeast(0.dp)
                    Box(
                        modifier = Modifier
                            .offset(x = thumbOffsetX)
                            .size(thumbSize)
                            .clip(CircleShape)
                            .background(Color.White)
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Slider(
                        value = displayFraction,
                        onValueChange = { fraction ->
                            if (duration > 0L) {
                                onScrubTargetFractionChange(fraction.coerceIn(0f, 1f))
                                val target = (fraction * duration).toLong()
                                clockState.positionMs = target
                                if (onRemoteSeek == null) {
                                    exoPlayer.seekTo(target)
                                }
                            }
                        },
                        onValueChangeFinished = {
                            if (onRemoteSeek != null && duration > 0L) {
                                val finalFraction = scrubTargetFraction
                                if (finalFraction != null) {
                                    onRemoteSeek((finalFraction * duration).toLong())
                                }
                            }
                            onScrubTargetFractionChange(null)
                        },
                        interactionSource = scrubInteractionSource,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.Transparent,
                            activeTrackColor = Color.Transparent,
                            inactiveTrackColor = Color.Transparent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                val rightDurationLabel = if (showRemainingTime && duration > 0L) {
                    "-${formatDuration((duration - displayedTimeMs).coerceAtLeast(0L))}"
                } else {
                    formatDuration(duration)
                }
                Text(
                    text = rightDurationLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onToggleRemainingTime)
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                        .testTag("exo_duration_toggle")
                )
                Spacer(modifier = Modifier.width(4.dp))
                IconButton(
                    onClick = onToggleFullscreen,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("exo_fullscreen_toggle")
                ) {
                    Icon(
                        imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                        contentDescription = stringResource(R.string.cd_fullscreen),
                        tint = Color.White
                    )
                }
            }
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerEpisodesBottomSheet(
    animeTitle: String,
    currentEpisodeNumber: Int,
    episodes: List<EpisodeItem>,
    isLoading: Boolean,
    onSelectEpisode: (EpisodeItem) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.player_episodes_sheet_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = animeTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (episodes.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    } else {
                        Text(
                            text = stringResource(R.string.detail_episodes_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(episodes, key = { it.number }) { ep ->
                        val isCurrent = ep.number == currentEpisodeNumber
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isCurrent) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            },
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isCurrent) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectEpisode(ep) }
                                .testTag("sheet_episode_${ep.number}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Episodio ${ep.number}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (isCurrent) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                    if (ep.label.isNotBlank() && !ep.label.equals("Episodio ${ep.number}", true)) {
                                        Text(
                                            text = ep.label,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (isCurrent) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primary,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "Actual",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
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

@Composable
private fun PlayerAudioPickerDialog(
    availableAudioTypes: List<String>,
    activeAudioCode: String,
    servers: List<com.example.model.VideoServer>,
    onSelectAudio: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val hasBothDubs = "dub" in availableAudioTypes && "castellano" in availableAudioTypes

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(24.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Cambiar idioma",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Elige el audio disponible para este episodio",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                availableAudioTypes.forEach { code ->
                    val isSelected = code.equals(activeAudioCode, ignoreCase = true)
                    val count = servers.count { it.audioType.equals(code, ignoreCase = true) }
                    val (title, subtitle, icon, accent) = when (code) {
                        "dub" -> Quadruple(
                            if (hasBothDubs) "Español Latino" else "Doblado (Latino)",
                            if (count > 0) "Audio latino · $count serv." else "Audio Español Latino",
                            Icons.Rounded.Translate,
                            MaterialTheme.colorScheme.secondary
                        )
                        "castellano" -> Quadruple(
                            "Castellano",
                            if (count > 0) "Audio España · $count serv." else "Audio Español de España",
                            Icons.Rounded.Translate,
                            Color(0xFFFFB74D)
                        )
                        else -> Quadruple(
                            "Subtitulado",
                            if (count > 0) "Japonés sub español · $count serv." else "Japonés con subtítulos",
                            Icons.Rounded.Subtitles,
                            MaterialTheme.colorScheme.primary
                        )
                    }
                    Surface(
                        onClick = { onSelectAudio(code) },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) accent.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) accent else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("player_audio_picker_$code")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = accent.copy(alpha = if (isSelected) 0.28f else 0.16f),
                                shape = CircleShape,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Seleccionado",
                                    tint = accent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        }
    )
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerServersBottomSheet(
    servers: List<com.example.model.VideoServer>,
    availableAudioTypes: List<String>,
    selectedAudio: String,
    selectedServerUrl: String,
    selectedServerIndex: Int,
    serverSupportMap: Map<String, ServerPlaybackSupport>,
    onSelectAudio: (String) -> Unit,
    onSelectServer: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val hasBothDubs = "dub" in availableAudioTypes && "castellano" in availableAudioTypes
    val indexedServers = remember(servers, selectedAudio) {
        val all = servers.mapIndexed { i, s -> i to s }
        val sel = selectedAudio.trim().lowercase()
        if (sel == "sub" || sel == "dub" || sel == "castellano") {
            all.filter { (_, s) -> s.audioType.equals(sel, ignoreCase = true) }.ifEmpty { all }
        } else {
            all
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.servers_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Solo servidores nativos",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (availableAudioTypes.size > 1) {
                val audioOptions = buildList {
                    add("all" to "Todos")
                    availableAudioTypes.forEach { code ->
                        val label = when (code) {
                            "sub" -> "Subtitulado"
                            "dub" -> if (hasBothDubs) "Latino" else "Doblado"
                            "castellano" -> "Castellano"
                            else -> code
                        }
                        add(code to label)
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(audioOptions) { _, (code, label) ->
                        val isAudioSelected = selectedAudio.equals(code, ignoreCase = true)
                        FilterChip(
                            selected = isAudioSelected,
                            onClick = { onSelectAudio(code) },
                            label = {
                                Text(
                                    text = label,
                                    fontWeight = if (isAudioSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            modifier = Modifier.testTag("sheet_audio_chip_$code")
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(indexedServers) { _, (idx, server) ->
                    val key = server.decodedEmbedUrl.ifBlank { "${server.name}_${server.rawUrl}" }
                    val selected = key == selectedServerUrl || idx == selectedServerIndex
                    val support = serverSupportMap[key] ?: ServerPlaybackSupport.AVAILABLE
                    val audioShortTag = when (server.audioType.trim().lowercase()) {
                        "dub" -> "LAT"
                        "castellano" -> "ESP"
                        "sub" -> "SUB"
                        else -> ""
                    }
                    val tagText = when (support) {
                        ServerPlaybackSupport.AVAILABLE -> "Disponible"
                        ServerPlaybackSupport.CHECKING -> "Verificando"
                        ServerPlaybackSupport.NATIVE_STREAM -> "Nativo"
                        ServerPlaybackSupport.UNAVAILABLE -> "No disp."
                    }
                    val badgeColor = when (support) {
                        ServerPlaybackSupport.AVAILABLE -> MaterialTheme.colorScheme.secondary
                        ServerPlaybackSupport.CHECKING -> MaterialTheme.colorScheme.onSurfaceVariant
                        ServerPlaybackSupport.NATIVE_STREAM -> Color(0xFF22C55E)
                        ServerPlaybackSupport.UNAVAILABLE -> MaterialTheme.colorScheme.error
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectServer(idx) }
                            .testTag("sheet_server_$idx")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                when (support) {
                                    ServerPlaybackSupport.CHECKING -> {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    ServerPlaybackSupport.AVAILABLE,
                                    ServerPlaybackSupport.NATIVE_STREAM,
                                    ServerPlaybackSupport.UNAVAILABLE -> {
                                        Icon(
                                            imageVector = Icons.Rounded.SmartDisplay,
                                            contentDescription = null,
                                            tint = when {
                                                selected -> MaterialTheme.colorScheme.primary
                                                support == ServerPlaybackSupport.NATIVE_STREAM -> Color(0xFF4ADE80)
                                                else -> MaterialTheme.colorScheme.secondary
                                            },
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = server.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (audioShortTag.isNotEmpty()) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = audioShortTag,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Surface(
                                color = badgeColor.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = tagText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val totalSeconds = ms / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
