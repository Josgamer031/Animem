package com.example.ui.components

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.credentials.CredentialManager
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.R
import com.example.downloads.OfflineMediaEngine
import com.example.model.AnimeProvider
import com.example.model.formatClipTimestampMs
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

private val CLIP_DURATION_OPTIONS_SEC = listOf(10, 15, 20, 30, 45, 60)

@kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateAnimeShortSheet(
    animeTitle: String,
    episodeNumber: Int,
    providerId: String,
    initialPositionMs: Long,
    episodeDurationMs: Long,
    streamUrl: String? = null,
    isHls: Boolean = false,
    headers: Map<String, String> = emptyMap(),
    okHttpClient: OkHttpClient? = null,
    coverUrl: String = "",
    offlineCacheKey: String? = null,
    onDismiss: () -> Unit,
    onPublish: suspend (
        user: FirebaseUser,
        startMs: Long,
        endMs: Long,
        caption: String,
        spoiler: Boolean
    ) -> Result<String>,
    onPublishedSuccess: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val scope = rememberCoroutineScope()

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var isSigningIn by remember { mutableStateOf(false) }

    val safeDurationMs = remember(episodeDurationMs, initialPositionMs) {
        when {
            episodeDurationMs >= 15_000L -> episodeDurationMs
            initialPositionMs > 0L -> (initialPositionMs + 120_000L).coerceAtLeast(1_440_000L)
            else -> 1_440_000L // default 24 min anime episode window when player duration unknown
        }
    }
    var durationSec by remember { mutableIntStateOf(20) }
    val clipDurationMs = durationSec * 1_000L
    val maxStartMs = (safeDurationMs - clipDurationMs).coerceAtLeast(0L)
    var startPositionMs by remember {
        mutableLongStateOf((initialPositionMs - 5_000L).coerceIn(0L, maxStartMs))
    }
    val clampedStartMs = startPositionMs.coerceIn(0L, maxStartMs)
    val endPositionMs = (clampedStartMs + clipDurationMs).coerceAtLeast(clampedStartMs + 3_000L)

    var caption by remember { mutableStateOf("") }
    var spoiler by remember { mutableStateOf(false) }
    var isPublishing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val audioLabel = if (providerId.equals("latanime", ignoreCase = true) || providerId.equals("dub", ignoreCase = true)) {
        stringResource(R.string.audio_mode_dubbed_label)
    } else {
        "AnimeGratis · Sub / Dob"
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isPublishing) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.testTag("create_short_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    modifier = Modifier.size(42.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCut,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.shorts_create_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$animeTitle · Ep. $episodeNumber · $audioLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (currentUser == null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = stringResource(R.string.shorts_create_signin_required),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (errorMessage != null) {
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Button(
                            onClick = {
                                if (!isSigningIn) {
                                    scope.launch {
                                        isSigningIn = true
                                        errorMessage = null
                                        when (val outcome = GoogleAuthUiHelper.signInInteractive(context, credentialManager)) {
                                            is GoogleSignInOutcome.Success -> {
                                                currentUser = outcome.user ?: Firebase.auth.currentUser
                                            }
                                            GoogleSignInOutcome.Cancelled -> Unit
                                            is GoogleSignInOutcome.Error -> {
                                                errorMessage = outcome.message
                                            }
                                        }
                                        isSigningIn = false
                                    }
                                }
                            },
                            enabled = !isSigningIn,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("create_short_signin_button")
                        ) {
                            if (isSigningIn) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(
                                text = stringResource(R.string.comments_signin_button),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.shorts_create_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Live clip preview box
                ShortClipPreviewPlayer(
                    streamUrl = streamUrl,
                    isHls = isHls,
                    headers = headers,
                    okHttpClient = okHttpClient,
                    coverUrl = coverUrl,
                    offlineCacheKey = offlineCacheKey,
                    animeTitle = animeTitle,
                    startMs = clampedStartMs,
                    endMs = endPositionMs,
                    durationSec = durationSec,
                    pausedForPublish = isPublishing,
                    modifier = Modifier.fillMaxWidth()
                )

                // Selected clip range pill
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.shorts_create_start_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${formatClipTimestampMs(clampedStartMs)} – ${formatClipTimestampMs(endPositionMs)} (${durationSec}s)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Slider(
                    value = if (maxStartMs > 0L) clampedStartMs.toFloat() / maxStartMs.toFloat() else 0f,
                    onValueChange = { fraction ->
                        startPositionMs = (fraction * maxStartMs).toLong().coerceIn(0L, maxStartMs)
                    },
                    enabled = !isPublishing && maxStartMs > 0L,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_short_start_slider")
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.shorts_create_duration_label),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CLIP_DURATION_OPTIONS_SEC.forEach { sec ->
                            FilterChip(
                                selected = durationSec == sec,
                                onClick = { durationSec = sec },
                                enabled = !isPublishing,
                                label = { Text("${sec}s") },
                                modifier = Modifier.testTag("create_short_duration_${sec}")
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = caption,
                    onValueChange = { if (it.length <= 400) caption = it },
                    enabled = !isPublishing,
                    label = { Text(stringResource(R.string.shorts_create_caption_label)) },
                    placeholder = { Text(stringResource(R.string.shorts_create_caption_hint)) },
                    minLines = 2,
                    maxLines = 4,
                    supportingText = { Text("${caption.length}/400") },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_short_caption_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.comments_spoiler_toggle),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Switch(
                        checked = spoiler,
                        onCheckedChange = { spoiler = it },
                        enabled = !isPublishing,
                        modifier = Modifier.testTag("create_short_spoiler_switch")
                    )
                }

                if (errorMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Button(
                    onClick = {
                        val user = currentUser ?: return@Button
                        if (!isPublishing) {
                            scope.launch {
                                isPublishing = true
                                errorMessage = null
                                val result = onPublish(
                                    user,
                                    clampedStartMs,
                                    endPositionMs,
                                    caption,
                                    spoiler
                                )
                                isPublishing = false
                                result.onSuccess {
                                    onPublishedSuccess()
                                }.onFailure { err ->
                                    errorMessage = err.message ?: "No se pudo publicar el clip."
                                }
                            }
                        }
                    },
                    enabled = !isPublishing,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("create_short_publish_button")
                ) {
                    if (isPublishing) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.shorts_create_publishing),
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.ContentCut,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.shorts_create_publish_cta),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun ShortClipPreviewPlayer(
    streamUrl: String?,
    isHls: Boolean,
    headers: Map<String, String>,
    okHttpClient: OkHttpClient?,
    coverUrl: String,
    offlineCacheKey: String?,
    animeTitle: String,
    startMs: Long,
    endMs: Long,
    durationSec: Int,
    pausedForPublish: Boolean,
    modifier: Modifier = Modifier
) {
    val cleanUrl = streamUrl?.trim().orEmpty()
    val hasDirectStream = cleanUrl.isNotBlank() && okHttpClient != null

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.Black,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = modifier
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(16.dp))
            .testTag("create_short_preview_box")
    ) {
        if (!hasDirectStream) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (coverUrl.isNotBlank()) {
                    AsyncImage(
                        model = coverUrl,
                        contentDescription = animeTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.62f))
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "VISTA PREVIA NO DISPONIBLE EN ESTE SERVIDOR",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Se guardará el fragmento ${formatClipTimestampMs(startMs)} – ${formatClipTimestampMs(endMs)} (${durationSec}s).",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }
            return@Surface
        }

        val context = LocalContext.current
        var retryTick by remember { mutableIntStateOf(0) }
        var isPlaying by remember { mutableStateOf(true) }
        var isMuted by remember { mutableStateOf(false) }
        var isBuffering by remember { mutableStateOf(true) }
        var previewError by remember { mutableStateOf<String?>(null) }
        var clipProgress by remember { mutableFloatStateOf(0f) }
        var currentPosMs by remember { mutableLongStateOf(startMs) }

        val latestStartMs by rememberUpdatedState(startMs)
        val latestEndMs by rememberUpdatedState(endMs)

        val isHlsMedia = isHls ||
            cleanUrl.contains(".m3u8", ignoreCase = true) ||
            cleanUrl.contains("master.txt", ignoreCase = true)

        val exoPlayer = remember(cleanUrl, isHlsMedia, offlineCacheKey, retryTick) {
            val safeHeaders = OfflineMediaEngine.sanitizeMediaHeaders(headers)
            OfflineMediaEngine.registerHeaders(cleanUrl, safeHeaders)
            val dataSourceFactory = OfflineMediaEngine.buildCacheReadOnlyDataSourceFactory(
                context = context,
                okHttpClient = okHttpClient!!,
                explicitHeaders = safeHeaders
            )
            val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
            val renderersFactory = DefaultRenderersFactory(context).setEnableDecoderFallback(true)
            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(4_000, 12_000, 500, 1_000)
                .build()
            val itemBuilder = MediaItem.Builder().setUri(cleanUrl)
            if (isHlsMedia) {
                itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
                if (!offlineCacheKey.isNullOrBlank()) {
                    val keys = OfflineMediaEngine.getDownloadStreamKeys(context, offlineCacheKey)
                    if (keys.isNotEmpty()) {
                        itemBuilder.setStreamKeys(keys)
                    }
                }
            } else if (!offlineCacheKey.isNullOrBlank()) {
                itemBuilder.setCustomCacheKey(offlineCacheKey)
            }
            val previewAudioAttrs = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build()
            ExoPlayer.Builder(context, renderersFactory)
                .setMediaSourceFactory(mediaSourceFactory)
                .setLoadControl(loadControl)
                .setAudioAttributes(previewAudioAttrs, true)
                .build()
                .apply {
                    setSeekParameters(SeekParameters.CLOSEST_SYNC)
                    volume = if (isMuted) 0f else 1f
                    setMediaItem(itemBuilder.build())
                    prepare()
                    seekTo(startMs)
                    playWhenReady = true
                }
        }

        DisposableEffect(exoPlayer) {
            val listener = object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    isBuffering = playbackState == Player.STATE_BUFFERING
                    if (playbackState == Player.STATE_READY) {
                        previewError = null
                    } else if (playbackState == Player.STATE_ENDED) {
                        exoPlayer.seekTo(latestStartMs)
                        exoPlayer.playWhenReady = isPlaying && !pausedForPublish
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    isBuffering = false
                    previewError = "No se pudo previsualizar el clip."
                }
            }
            exoPlayer.addListener(listener)
            onDispose {
                exoPlayer.removeListener(listener)
                exoPlayer.release()
            }
        }

        LaunchedEffect(exoPlayer, isMuted) {
            exoPlayer.volume = if (isMuted) 0f else 1f
        }

        LaunchedEffect(exoPlayer, isPlaying, pausedForPublish) {
            exoPlayer.playWhenReady = isPlaying && !pausedForPublish
        }

        // Smoothly re-seek to new clip start whenever user adjusts start slider or duration
        var initializedRange by remember(exoPlayer) { mutableStateOf(false) }
        LaunchedEffect(exoPlayer, startMs, endMs) {
            if (!initializedRange) {
                initializedRange = true
                return@LaunchedEffect
            }
            delay(220L)
            currentPosMs = startMs
            clipProgress = 0f
            exoPlayer.seekTo(startMs)
        }

        // Strict loop within [startMs, endMs]
        LaunchedEffect(exoPlayer) {
            while (true) {
                val start = latestStartMs
                val end = latestEndMs.coerceAtLeast(start + 1_000L)
                val span = (end - start).toFloat().coerceAtLeast(1f)
                val pos = exoPlayer.currentPosition
                if (pos != C.TIME_UNSET && exoPlayer.playbackState == Player.STATE_READY) {
                    if (pos >= end) {
                        exoPlayer.seekTo(start)
                        currentPosMs = start
                        clipProgress = 0f
                    } else if (pos < start - 800L) {
                        exoPlayer.seekTo(start)
                        currentPosMs = start
                        clipProgress = 0f
                    } else {
                        currentPosMs = pos.coerceIn(start, end)
                        clipProgress = ((currentPosMs - start).toFloat() / span).coerceIn(0f, 1f)
                    }
                }
                delay(120L)
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        player = exoPlayer
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) {
                        view.player = exoPlayer
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Top gradient + live preview pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                        )
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f)
                    ) {
                        Text(
                            text = "VISTA PREVIA",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.65f)
                    ) {
                        val elapsedSec = ((currentPosMs - startMs).coerceAtLeast(0L) / 1000L).coerceAtMost(durationSec.toLong())
                        Text(
                            text = "${formatClipTimestampMs(currentPosMs)} · ${elapsedSec}s/${durationSec}s",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (isBuffering && previewError == null) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier
                        .size(30.dp)
                        .align(Alignment.Center)
                )
            }

            if (previewError != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.72f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = previewError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White
                        )
                        TextButton(
                            onClick = {
                                previewError = null
                                isBuffering = true
                                retryTick++
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Reintentar vista previa", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            // Bottom gradient controls + clip progress bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                        )
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { isPlaying = !isPlaying },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("create_short_preview_play_pause")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.45f),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (isPlaying) "Pausar vista previa" else "Reproducir vista previa",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = {
                                exoPlayer.seekTo(startMs)
                                currentPosMs = startMs
                                clipProgress = 0f
                                isPlaying = true
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("create_short_preview_replay")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Replay,
                                contentDescription = "Repetir desde el inicio del clip",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = { isMuted = !isMuted },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("create_short_preview_mute")
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                            contentDescription = if (isMuted) "Activar sonido" else "Silenciar vista previa",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                LinearProgressIndicator(
                    progress = { clipProgress },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.White.copy(alpha = 0.28f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                )
            }
        }
    }
}
