package com.example.tvcast

import android.app.Presentation
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.media.MediaRouter
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Display
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.R
import com.example.model.AppColorTheme
import com.example.ui.theme.KitsuneStreamTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.lang.ref.WeakReference

data class TvExternalDisplayInfo(
    val displayId: Int,
    val name: String,
    val widthPx: Int,
    val heightPx: Int
)

data class TvCastUiState(
    val availableDisplays: List<TvExternalDisplayInfo> = emptyList(),
    val activeDisplay: TvExternalDisplayInfo? = null,
    val isSharingEnabled: Boolean = true,
    val isVideoRoutedToTv: Boolean = true,
    val isPresentationShowing: Boolean = false,
    val isPlayingVideoOnTv: Boolean = false,
    val nowPlayingTitle: String = "",
    val nowPlayingEpisode: Int = 0,
    val liveVideoRouteNames: List<String> = emptyList()
)

val LocalTvCastController = staticCompositionLocalOf<TvScreenCastController?> { null }

@androidx.annotation.OptIn(UnstableApi::class)
class TvScreenCastController(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val displayManager = appContext.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
    private val mediaRouter = runCatching {
        appContext.getSystemService(Context.MEDIA_ROUTER_SERVICE) as? MediaRouter
    }.getOrNull()

    private val _uiState = MutableStateFlow(TvCastUiState())
    val uiState: StateFlow<TvCastUiState> = _uiState.asStateFlow()

    internal val activePlayerFlow = MutableStateFlow<ExoPlayer?>(null)
    internal val videoResizeModeFlow = MutableStateFlow(AspectRatioFrameLayout.RESIZE_MODE_FIT)
    internal val colorThemeFlow = MutableStateFlow(AppColorTheme.KITSUNE_RED)
    internal val amoledBlackFlow = MutableStateFlow(false)

    private var hostActivityRef: WeakReference<ComponentActivity>? = null
    private var isHostStarted = false
    private var presentation: TvScreenPresentation? = null
    private var listenersRegistered = false

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = refreshDisplaysAndSync()
        override fun onDisplayRemoved(displayId: Int) = refreshDisplaysAndSync()
        override fun onDisplayChanged(displayId: Int) = refreshDisplaysAndSync()
    }

    private val mediaRouterCallback = object : MediaRouter.SimpleCallback() {
        override fun onRouteAdded(router: MediaRouter?, info: MediaRouter.RouteInfo?) = refreshRoutes()
        override fun onRouteRemoved(router: MediaRouter?, info: MediaRouter.RouteInfo?) = refreshRoutes()
        override fun onRouteChanged(router: MediaRouter?, info: MediaRouter.RouteInfo?) = refreshRoutes()
        override fun onRouteSelected(router: MediaRouter?, type: Int, info: MediaRouter.RouteInfo?) = refreshRoutes()
        override fun onRouteUnselected(router: MediaRouter?, type: Int, info: MediaRouter.RouteInfo?) = refreshRoutes()
    }

    fun onHostStarted(activity: ComponentActivity) {
        hostActivityRef = WeakReference(activity)
        isHostStarted = true
        registerSystemListeners()
        refreshRoutes()
        refreshDisplaysAndSync()
    }

    fun onHostStopped() {
        isHostStarted = false
        dismissPresentation()
    }

    fun release() {
        isHostStarted = false
        hostActivityRef = null
        dismissPresentation()
        unregisterSystemListeners()
        activePlayerFlow.value = null
    }

    fun updateTheme(colorTheme: AppColorTheme, amoledBlack: Boolean) {
        colorThemeFlow.value = colorTheme
        amoledBlackFlow.value = amoledBlack
    }

    fun setSharingEnabled(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                isSharingEnabled = enabled,
                isVideoRoutedToTv = if (enabled) true else state.isVideoRoutedToTv
            )
        }
        syncPresentation()
    }

    fun setVideoRoutedToTv(routedToTv: Boolean) {
        _uiState.update { state ->
            state.copy(
                isVideoRoutedToTv = routedToTv,
                isPlayingVideoOnTv = routedToTv && state.isPresentationShowing && activePlayerFlow.value != null
            )
        }
    }

    fun attachVideoPlayer(
        player: ExoPlayer,
        animeTitle: String,
        episodeNumber: Int,
        resizeMode: Int
    ) {
        activePlayerFlow.value = player
        videoResizeModeFlow.value = resizeMode
        _uiState.update { state ->
            state.copy(
                nowPlayingTitle = animeTitle,
                nowPlayingEpisode = episodeNumber,
                isPlayingVideoOnTv = state.isPresentationShowing && state.isSharingEnabled && state.isVideoRoutedToTv
            )
        }
    }

    fun updateVideoResizeMode(resizeMode: Int) {
        videoResizeModeFlow.value = resizeMode
    }

    fun detachVideoPlayer(player: ExoPlayer) {
        if (activePlayerFlow.value === player) {
            activePlayerFlow.value = null
            _uiState.update { state ->
                state.copy(
                    isPlayingVideoOnTv = false,
                    nowPlayingTitle = "",
                    nowPlayingEpisode = 0
                )
            }
        }
    }

    fun refreshDisplaysAndSync() {
        val displays = queryPresentationDisplays()
        val infoList = displays.map { d ->
            val mode = runCatching { d.mode }.getOrNull()
            TvExternalDisplayInfo(
                displayId = d.displayId,
                name = d.name?.takeIf { it.isNotBlank() } ?: "Smart TV",
                widthPx = mode?.physicalWidth ?: 1920,
                heightPx = mode?.physicalHeight ?: 1080
            )
        }
        _uiState.update { state ->
            val selected = state.activeDisplay?.let { prev ->
                infoList.firstOrNull { it.displayId == prev.displayId }
            } ?: infoList.firstOrNull()
            state.copy(
                availableDisplays = infoList,
                activeDisplay = selected
            )
        }
        syncPresentation(displays)
    }

    fun openSystemCastSettings(context: Context) {
        val candidates = listOf(
            Intent(Settings.ACTION_CAST_SETTINGS),
            Intent("android.settings.WIFI_DISPLAY_SETTINGS"),
            Intent(Settings.ACTION_DISPLAY_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
                return
            } catch (_: ActivityNotFoundException) {
            } catch (_: Throwable) {
            }
        }
        Toast.makeText(
            context,
            context.getString(R.string.cast_tv_unavailable_toast),
            Toast.LENGTH_LONG
        ).show()
    }

    private fun registerSystemListeners() {
        if (listenersRegistered) return
        listenersRegistered = true
        runCatching {
            displayManager?.registerDisplayListener(displayListener, mainHandler)
        }
        runCatching {
            mediaRouter?.addCallback(
                MediaRouter.ROUTE_TYPE_LIVE_VIDEO,
                mediaRouterCallback,
                MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN
            )
        }
    }

    private fun unregisterSystemListeners() {
        if (!listenersRegistered) return
        listenersRegistered = false
        runCatching {
            displayManager?.unregisterDisplayListener(displayListener)
        }
        runCatching {
            mediaRouter?.removeCallback(mediaRouterCallback)
        }
    }

    private fun refreshRoutes() {
        val router = mediaRouter ?: return
        val routes = mutableListOf<String>()
        runCatching {
            val count = router.routeCount
            for (i in 0 until count) {
                val route = router.getRouteAt(i) ?: continue
                if ((route.supportedTypes and MediaRouter.ROUTE_TYPE_LIVE_VIDEO) != 0 &&
                    route != router.defaultRoute
                ) {
                    val label = route.name?.toString()?.trim().orEmpty()
                    if (label.isNotBlank() && label !in routes) {
                        routes.add(label)
                    }
                }
            }
        }
        _uiState.update { it.copy(liveVideoRouteNames = routes) }
    }

    private fun queryPresentationDisplays(): List<Display> {
        val dm = displayManager ?: return emptyList()
        return runCatching {
            dm.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
                .filter { it.isValid && it.displayId != Display.DEFAULT_DISPLAY }
        }.getOrDefault(emptyList())
    }

    private fun syncPresentation(cachedDisplays: List<Display>? = null) {
        mainHandler.post {
            val activity = hostActivityRef?.get()
            val state = _uiState.value
            val displays = cachedDisplays ?: queryPresentationDisplays()
            val targetDisplay = if (isHostStarted &&
                state.isSharingEnabled &&
                activity != null &&
                !activity.isFinishing &&
                !activity.isDestroyed
            ) {
                val desiredId = state.activeDisplay?.displayId
                displays.firstOrNull { it.displayId == desiredId } ?: displays.firstOrNull()
            } else {
                null
            }

            if (targetDisplay == null || activity == null) {
                dismissPresentation()
                return@post
            }

            val current = presentation
            if (current != null && current.display.displayId == targetDisplay.displayId && current.isShowing) {
                _uiState.update { cur ->
                    cur.copy(
                        isPresentationShowing = true,
                        isPlayingVideoOnTv = cur.isSharingEnabled && cur.isVideoRoutedToTv && activePlayerFlow.value != null
                    )
                }
                return@post
            }

            dismissPresentation()
            runCatching {
                val newPresentation = TvScreenPresentation(
                    hostActivity = activity,
                    display = targetDisplay,
                    controller = this
                )
                newPresentation.setOnDismissListener {
                    if (presentation === newPresentation) {
                        presentation = null
                        _uiState.update { cur ->
                            cur.copy(
                                isPresentationShowing = false,
                                isPlayingVideoOnTv = false
                            )
                        }
                    }
                }
                newPresentation.show()
                presentation = newPresentation
                _uiState.update { cur ->
                    cur.copy(
                        isPresentationShowing = true,
                        isPlayingVideoOnTv = cur.isSharingEnabled && cur.isVideoRoutedToTv && activePlayerFlow.value != null
                    )
                }
            }.onFailure {
                dismissPresentation()
            }
        }
    }

    private fun dismissPresentation() {
        val current = presentation
        presentation = null
        if (current != null) {
            runCatching {
                if (current.isShowing) {
                    current.dismiss()
                }
            }
        }
        _uiState.update { cur ->
            cur.copy(
                isPresentationShowing = false,
                isPlayingVideoOnTv = false
            )
        }
    }
}

private class TvScreenPresentation(
    private val hostActivity: ComponentActivity,
    display: Display,
    private val controller: TvScreenCastController
) : Presentation(hostActivity, display) {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window?.decorView?.let { decor ->
            decor.setViewTreeLifecycleOwner(hostActivity)
            decor.setViewTreeSavedStateRegistryOwner(hostActivity)
            decor.setViewTreeViewModelStoreOwner(hostActivity)
        }
        val composeView = ComposeView(context).apply {
            setViewTreeLifecycleOwner(hostActivity)
            setViewTreeSavedStateRegistryOwner(hostActivity)
            setViewTreeViewModelStoreOwner(hostActivity)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                val uiState by controller.uiState.collectAsStateWithLifecycle()
                val activePlayer by controller.activePlayerFlow.collectAsStateWithLifecycle()
                val resizeMode by controller.videoResizeModeFlow.collectAsStateWithLifecycle()
                val colorTheme by controller.colorThemeFlow.collectAsStateWithLifecycle()
                val amoledBlack by controller.amoledBlackFlow.collectAsStateWithLifecycle()

                KitsuneStreamTheme(
                    darkTheme = true,
                    colorTheme = colorTheme,
                    amoledBlack = amoledBlack
                ) {
                    val routedPlayer = if (uiState.isSharingEnabled && uiState.isVideoRoutedToTv) {
                        activePlayer
                    } else {
                        null
                    }
                    if (routedPlayer != null) {
                        TvPresentationVideoScreen(
                            exoPlayer = routedPlayer,
                            resizeMode = resizeMode,
                            animeTitle = uiState.nowPlayingTitle,
                            episodeNumber = uiState.nowPlayingEpisode
                        )
                    } else {
                        TvLogoStandbyScreen(
                            displayName = uiState.activeDisplay?.name ?: "Smart TV"
                        )
                    }
                }
            }
        }
        setContentView(composeView)
    }
}

@Composable
private fun TvLogoStandbyScreen(displayName: String) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070910)),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_cinema_backdrop_1795549224193),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.20f)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            primary.copy(alpha = 0.24f),
                            Color(0xE6070910),
                            Color(0xFF05070D)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .widthIn(max = 620.dp)
                .padding(36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(164.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(primary.copy(alpha = 0.25f), secondary.copy(alpha = 0.25f))
                        )
                    )
                    .border(
                        width = 3.dp,
                        brush = Brush.linearGradient(listOf(primary, secondary)),
                        shape = CircleShape
                    )
                    .padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_kitsune_emblem_1795549224171),
                    contentDescription = stringResource(R.string.app_name),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
            }

            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                textAlign = TextAlign.Center
            )

            Surface(
                color = secondary.copy(alpha = 0.16f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, secondary.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CastConnected,
                        contentDescription = null,
                        tint = secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Conectado · $displayName",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Text(
                text = stringResource(R.string.cast_tv_standby_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.78f),
                textAlign = TextAlign.Center
            )
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun TvPresentationVideoScreen(
    exoPlayer: ExoPlayer,
    resizeMode: Int,
    animeTitle: String,
    episodeNumber: Int
) {
    var showTitleBanner by remember(animeTitle, episodeNumber) { mutableStateOf(true) }
    var currentViewRef by remember { mutableStateOf<PlayerView?>(null) }

    LaunchedEffect(animeTitle, episodeNumber) {
        showTitleBanner = true
        delay(2_800L)
        showTitleBanner = false
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            currentViewRef?.let { pv ->
                if (pv.player === exoPlayer) {
                    pv.player = null
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(
                    R.layout.kitsune_exo_player_view,
                    null,
                    false
                ) as PlayerView).apply {
                    player = exoPlayer
                    useController = false
                    this.resizeMode = resizeMode
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    currentViewRef = this
                }
            },
            update = { view ->
                currentViewRef = view
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                }
                if (view.resizeMode != resizeMode) {
                    view.resizeMode = resizeMode
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        AnimatedVisibility(
            visible = showTitleBanner && animeTitle.isNotBlank(),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(28.dp)
        ) {
            Surface(
                color = Color(0xCC090B12),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
            ) {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                    Text(
                        text = animeTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (episodeNumber > 0) {
                        Text(
                            text = "Episodio $episodeNumber",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
