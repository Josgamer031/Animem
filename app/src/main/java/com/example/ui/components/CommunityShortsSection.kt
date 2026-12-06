package com.example.ui.components

import android.os.Build
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.downloads.OfflineMediaEngine
import com.example.model.AnimeShort
import com.example.model.AnimeShortComment
import com.example.model.ResolvedVideo
import com.example.model.ShortsFilter
import com.example.model.formatClipTimestampMs
import com.example.tvcast.LocalTvCastController
import com.example.tvcast.TvCastUiState
import com.example.ui.viewmodel.ClipStreamState
import com.example.ui.viewmodel.ShortsFeedState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.OkHttpClient

@Composable
fun CommunityShortsSection(
    shortsState: ShortsFeedState,
    selectedFilter: ShortsFilter,
    currentUserId: String?,
    resolvedClipStreams: Map<String, ClipStreamState>,
    commentsByShort: Map<String, List<AnimeShortComment>>,
    loadingCommentsShortIds: Set<String>,
    submittingShortCommentId: String?,
    okHttpClient: OkHttpClient?,
    onSelectFilter: (ShortsFilter) -> Unit,
    onRetryShorts: () -> Unit,
    onResolveStream: (AnimeShort, Boolean) -> Unit,
    onToggleLike: (String) -> Unit,
    onToggleSave: (String) -> Unit,
    onDeleteShort: (String) -> Unit,
    onOpenComments: (String) -> Unit,
    onSendComment: (shortId: String, text: String, spoiler: Boolean, onSuccess: () -> Unit) -> Unit,
    onDeleteComment: (shortId: String, commentId: String) -> Unit,
    onOpenAnimeDetail: (slug: String, providerId: String) -> Unit,
    onPlayEpisode: (slug: String, episodeNumber: Int, title: String, coverUrl: String, providerId: String, episodeUrl: String) -> Unit,
    onOpenCreator: (CreatorProfileTarget) -> Unit = {},
    creatorFrames: Map<String, CreatorFrameTier> = emptyMap(),
    activeProfile: com.example.model.UserProfile? = null,
    creatorProfiles: Map<String, com.example.community.PublicCreatorProfile> = emptyMap(),
    modifier: Modifier = Modifier
) {
    var activeCommentsShort by remember { mutableStateOf<AnimeShort?>(null) }
    var showTvCastSheet by remember { mutableStateOf(false) }
    var isMuted by rememberSaveable { mutableStateOf(false) }
    val tvCastController = LocalTvCastController.current
    val tvCastState by (tvCastController?.uiState ?: remember { MutableStateFlow(TvCastUiState()) })
        .collectAsStateWithLifecycle()
    val isCastingShortsToTv = tvCastState.isPresentationShowing &&
        tvCastState.isSharingEnabled &&
        tvCastState.isVideoRoutedToTv

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("community_shorts_section")
    ) {
        // Filter pills: Para ti | Guardados | Mis clips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item {
                FilterChip(
                    selected = selectedFilter == ShortsFilter.ALL,
                    onClick = { onSelectFilter(ShortsFilter.ALL) },
                    label = { Text(stringResource(R.string.shorts_filter_all)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("shorts_filter_all")
                )
            }
            if (!currentUserId.isNullOrBlank()) {
                item {
                    FilterChip(
                        selected = selectedFilter == ShortsFilter.SAVED,
                        onClick = { onSelectFilter(ShortsFilter.SAVED) },
                        label = { Text(stringResource(R.string.shorts_filter_saved)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("shorts_filter_saved")
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == ShortsFilter.MINE,
                        onClick = { onSelectFilter(ShortsFilter.MINE) },
                        label = { Text(stringResource(R.string.shorts_filter_mine)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("shorts_filter_mine")
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            when (shortsState) {
                ShortsFeedState.Loading -> {
                    CircularProgressIndicator()
                }
                ShortsFeedState.Unavailable,
                ShortsFeedState.SignedOut -> {
                    EmptyStateView(
                        title = stringResource(R.string.shorts_empty_title),
                        subtitle = stringResource(R.string.shorts_create_signin_required)
                    )
                }
                is ShortsFeedState.Error -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Text(
                            text = shortsState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                        Button(onClick = onRetryShorts) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.retry))
                        }
                    }
                }
                is ShortsFeedState.Ready -> {
                    val shorts = shortsState.shorts
                    if (shorts.isEmpty()) {
                        val emptySubtitle = when (selectedFilter) {
                            ShortsFilter.ALL -> stringResource(R.string.shorts_empty_subtitle)
                            ShortsFilter.SAVED -> stringResource(R.string.shorts_empty_saved_subtitle)
                            ShortsFilter.MINE -> stringResource(R.string.shorts_empty_mine_subtitle)
                        }
                        EmptyStateView(
                            title = stringResource(R.string.shorts_empty_title),
                            subtitle = emptySubtitle
                        )
                    } else {
                        val pagerState = rememberPagerState(pageCount = { shorts.size })

                        LaunchedEffect(pagerState.currentPage, shorts.size) {
                            val current = shorts.getOrNull(pagerState.currentPage)
                            if (current != null) {
                                onResolveStream(current, false)
                            }
                            val next = shorts.getOrNull(pagerState.currentPage + 1)
                            if (next != null) {
                                onResolveStream(next, false)
                            }
                        }

                        // When connected to Chromecast / DLNA / TV Web Receiver, send ONLY the active clip
                        val activeShort = shorts.getOrNull(pagerState.currentPage)
                        val activeResolved = (activeShort?.let { resolvedClipStreams[it.streamCacheKey] } as? ClipStreamState.Ready)?.video
                        LaunchedEffect(
                            isCastingShortsToTv,
                            activeShort?.id,
                            activeResolved?.streamUrl,
                            activeResolved?.isHls
                        ) {
                            val s = activeShort
                            val url = activeResolved?.streamUrl
                            if (isCastingShortsToTv && tvCastController != null && s != null && !url.isNullOrBlank()) {
                                val isHls = activeResolved.isHls ||
                                    url.contains(".m3u8", ignoreCase = true) ||
                                    url.contains("master.txt", ignoreCase = true)
                                val safeHeaders = OfflineMediaEngine.sanitizeMediaHeaders(activeResolved.headers)
                                tvCastController.castShortClip(
                                    shortId = s.id,
                                    streamUrl = url,
                                    isHls = isHls,
                                    headers = safeHeaders,
                                    animeTitle = s.animeTitle,
                                    episodeNumber = s.episodeNumber,
                                    coverUrl = s.coverUrl,
                                    clipStartMs = s.startPositionMs,
                                    clipEndMs = s.endPositionMs
                                )
                            }
                        }

                        VerticalPager(
                            state = pagerState,
                            key = { index -> shorts.getOrNull(index)?.id ?: index },
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("shorts_vertical_pager")
                        ) { page ->
                            val short = shorts[page]
                            val isActive = pagerState.currentPage == page && activeCommentsShort == null
                            val streamState = resolvedClipStreams[short.streamCacheKey]
                            ShortFeedCard(
                                short = short,
                                pageIndex = page + 1,
                                totalPages = shorts.size,
                                isActivePage = isActive,
                                isMuted = isMuted,
                                isCastingToTv = isCastingShortsToTv,
                                tvCastState = tvCastState,
                                currentUserId = currentUserId,
                                streamState = streamState,
                                okHttpClient = okHttpClient,
                                onToggleMute = { isMuted = !isMuted },
                                onRetryStream = { onResolveStream(short, true) },
                                onOpenCastSheet = {
                                    if (tvCastController != null && !tvCastState.isVideoRoutedToTv && tvCastState.isPresentationShowing) {
                                        tvCastController.setVideoRoutedToTv(true)
                                    } else {
                                        showTvCastSheet = true
                                    }
                                },
                                onRemoteTogglePlayPause = { tvCastController?.toggleRemotePlayPause() },
                                onRemoteRestartClip = { tvCastController?.restartRemoteClip() },
                                onRemoteToggleMute = { tvCastController?.toggleRemoteMute() },
                                onWatchOnPhone = { tvCastController?.setVideoRoutedToTv(false) },
                                onDisconnectTv = { tvCastController?.disconnectAll() },
                                onToggleLike = { onToggleLike(short.id) },
                                onToggleSave = { onToggleSave(short.id) },
                                onOpenComments = {
                                    onOpenComments(short.id)
                                    activeCommentsShort = short
                                },
                                onDelete = { onDeleteShort(short.id) },
                                onOpenAnimeDetail = {
                                    onOpenAnimeDetail(short.animeSlug, short.providerId)
                                },
                                onPlayEpisode = {
                                    onPlayEpisode(
                                        short.animeSlug,
                                        short.episodeNumber,
                                        short.animeTitle,
                                        short.coverUrl,
                                        short.providerId,
                                        short.episodeUrl
                                    )
                                },
                                onOpenCreator = {
                                    onOpenCreator(
                                        CreatorProfileTarget(
                                            userId = short.userId,
                                            authorName = short.authorName,
                                            authorAvatarKey = short.authorAvatarKey,
                                            authorAvatarUrl = short.authorAvatarUrl
                                        )
                                    )
                                },
                                creatorFrame = creatorFrames[resolveCreatorKey(short.userId, short.authorName)]
                                    ?: CreatorFrameTier.STARTER,
                                activeProfile = activeProfile,
                                publicCreator = creatorProfiles[short.userId]
                            )
                        }
                    }
                }
            }
        }
    }

    if (showTvCastSheet) {
        TvCastBottomSheet(onDismiss = { showTvCastSheet = false })
    }

    activeCommentsShort?.let { target ->
        val latestShort = (shortsState as? ShortsFeedState.Ready)
            ?.shorts
            ?.firstOrNull { it.id == target.id }
            ?: target
        val comments = commentsByShort[latestShort.id].orEmpty()
        val isLoading = latestShort.id in loadingCommentsShortIds
        val isSubmitting = submittingShortCommentId == latestShort.id
        ShortCommentsBottomSheet(
            short = latestShort,
            comments = comments,
            isLoading = isLoading,
            isSubmitting = isSubmitting,
            currentUserId = currentUserId,
            onDismiss = { activeCommentsShort = null },
            onSendComment = { text, spoiler, clear ->
                onSendComment(latestShort.id, text, spoiler, clear)
            },
            onDeleteComment = { commentId ->
                onDeleteComment(latestShort.id, commentId)
            }
        )
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShortFeedCard(
    short: AnimeShort,
    pageIndex: Int,
    totalPages: Int,
    isActivePage: Boolean,
    isMuted: Boolean,
    isCastingToTv: Boolean,
    tvCastState: TvCastUiState,
    currentUserId: String?,
    streamState: ClipStreamState?,
    okHttpClient: OkHttpClient?,
    onToggleMute: () -> Unit,
    onRetryStream: () -> Unit,
    onOpenCastSheet: () -> Unit,
    onRemoteTogglePlayPause: () -> Unit,
    onRemoteRestartClip: () -> Unit,
    onRemoteToggleMute: () -> Unit,
    onWatchOnPhone: () -> Unit,
    onDisconnectTv: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleSave: () -> Unit,
    onOpenComments: () -> Unit,
    onDelete: () -> Unit,
    onOpenAnimeDetail: () -> Unit,
    onPlayEpisode: () -> Unit,
    onOpenCreator: () -> Unit = {},
    creatorFrame: CreatorFrameTier = CreatorFrameTier.STARTER,
    activeProfile: com.example.model.UserProfile? = null,
    publicCreator: com.example.community.PublicCreatorProfile? = null
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val haptics = LocalHapticFeedback.current
    var synopsisExpanded by remember(short.id) { mutableStateOf(false) }
    var spoilerRevealed by remember(short.id) { mutableStateOf(false) }
    val liked = short.isLikedBy(currentUserId)
    val saved = short.isSavedBy(currentUserId)
    val isOwner = !currentUserId.isNullOrBlank() && short.userId == currentUserId
    val clipDurationSec = ((short.endPositionMs - short.startPositionMs).coerceAtLeast(1_000L) / 1_000L)
    val ctaShape = CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp, topEnd = 4.dp, bottomStart = 4.dp)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF05070C))
            .testTag("short_card_${short.id}")
    ) {
        val isWide = maxWidth >= 720.dp

        // Subtle ambient anime cover backdrop
        if (short.coverUrl.isNotBlank()) {
            AsyncImage(
                model = short.coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.18f)
                    .let { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) it.blur(26.dp) else it }
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xD805070C),
                            Color(0xE8070B14),
                            Color(0xF805070C)
                        )
                    )
                )
        )

        val mediaOrCompanionSlot: @Composable (Modifier) -> Unit = { slotModifier ->
            if (isCastingToTv) {
                ShortTvCastingCompanionBox(
                    short = short,
                    tvCastState = tvCastState,
                    onTogglePlayPause = onRemoteTogglePlayPause,
                    onRestartClip = onRemoteRestartClip,
                    onToggleMute = onRemoteToggleMute,
                    onWatchOnPhone = onWatchOnPhone,
                    onDisconnect = onDisconnectTv,
                    onOpenCastSheet = onOpenCastSheet,
                    modifier = slotModifier
                )
            } else {
                Box(modifier = slotModifier) {
                    ShortClipVideoBox(
                        short = short,
                        isActivePage = isActivePage,
                        isMuted = isMuted,
                        streamState = streamState,
                        okHttpClient = okHttpClient,
                        onToggleMute = onToggleMute,
                        onRetryStream = onRetryStream,
                        onPlayEpisode = onPlayEpisode,
                        modifier = Modifier.fillMaxSize()
                    )
                    // Sleek clip range & page badge
                    Surface(
                        color = Color(0xB8060A14),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "${formatClipTimestampMs(short.startPositionMs)} – ${formatClipTimestampMs(short.endPositionMs)} · ${clipDurationSec}s",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    if (totalPages > 1) {
                        Surface(
                            color = Color(0xA6060A14),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(horizontal = 10.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = "$pageIndex / $totalPages",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            if (!isWide) {
                mediaOrCompanionSlot(
                    Modifier
                        .fillMaxWidth()
                        .let { if (isCastingToTv) it else it.aspectRatio(16f / 9f) }
                )
            }

            // Bottom metadata column + Right vertical action rail (or side-by-side on tablets)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 12.dp),
                verticalAlignment = Alignment.Top
            ) {
                if (isWide) {
                    mediaOrCompanionSlot(
                        Modifier
                            .weight(1.1f)
                            .fillMaxHeight()
                            .padding(end = 16.dp)
                            .clip(RoundedCornerShape(18.dp))
                    )
                }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = short.animeTitle,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 22.sp,
                        lineHeight = 26.sp
                    ),
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                val subtitleParts = buildList {
                    add("Episodio ${short.episodeNumber}")
                    add(short.audioLabel())
                    if (short.seasonLabel.isNotBlank()) add(short.seasonLabel)
                }
                Text(
                    text = subtitleParts.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                // Sparkle credit "✦ Clip de Author" (tappable to open creator profile)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenCreator)
                        .padding(vertical = 2.dp, horizontal = 2.dp)
                        .testTag("short_creator_credit_${short.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = Color.White.copy(alpha = 0.78f))) {
                                append("Clip de ")
                            }
                            withStyle(
                                SpanStyle(
                                    color = primaryColor,
                                    fontWeight = FontWeight.Bold
                                )
                            ) {
                                append(
                                    when {
                                        isOwner && !activeProfile?.name.isNullOrBlank() -> activeProfile!!.name
                                        !publicCreator?.displayName.isNullOrBlank() -> publicCreator!!.displayName
                                        else -> short.authorName
                                    }
                                )
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Genre pills matching screenshot
                if (short.genres.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        short.genres.take(4).forEach { genre ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0xFF141821),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
                            ) {
                                Text(
                                    text = genre,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White.copy(alpha = 0.9f),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Optional author caption with spoiler blur
                if (short.caption.isNotBlank()) {
                    val hideSpoiler = short.spoiler && !spoilerRevealed
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White.copy(alpha = 0.06f),
                        border = BorderStroke(
                            1.dp,
                            if (hideSpoiler) primaryColor.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.1f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = short.spoiler) { spoilerRevealed = !spoilerRevealed }
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                            Text(
                                text = "“${short.caption}”",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.9f),
                                modifier = if (hideSpoiler) {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        Modifier.blur(8.dp)
                                    } else {
                                        Modifier.alpha(0.06f)
                                    }
                                } else {
                                    Modifier
                                }
                            )
                            if (hideSpoiler) {
                                Text(
                                    text = stringResource(R.string.community_spoiler_warning),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = primaryColor,
                                    modifier = Modifier.align(Alignment.Center)
                                )
                            }
                        }
                    }
                }

                // Expandable synopsis matching screenshot
                if (short.synopsis.isNotBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = short.synopsis,
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = if (synopsisExpanded) 14 else 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (short.synopsis.length > 110) {
                            Text(
                                text = stringResource(
                                    if (synopsisExpanded) R.string.shorts_see_less else R.string.shorts_see_more
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = primaryColor,
                                modifier = Modifier
                                    .clickable { synopsisExpanded = !synopsisExpanded }
                                    .padding(vertical = 2.dp)
                            )
                        }
                    }
                }

                // Vertical cover thumbnail matching concept screenshot
                if (short.coverUrl.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    AsyncImage(
                        model = short.coverUrl,
                        contentDescription = stringResource(R.string.cd_poster, short.animeTitle),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .width(106.dp)
                            .height(150.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
                            .clickable(onClick = onOpenAnimeDetail)
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Bottom CTA pills: "Ver ficha y capítulos >" + "Ver ep. X"
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = ctaShape,
                        color = primaryColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.60f)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(ctaShape)
                            .clickable(onClick = onOpenAnimeDetail)
                            .testTag("short_open_detail_${short.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.shorts_view_detail_cta),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = primaryColor
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = primaryColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Surface(
                        shape = ctaShape,
                        color = primaryColor,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(ctaShape)
                            .clickable(onClick = onPlayEpisode)
                            .testTag("short_watch_ep_${short.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.shorts_watch_episode_cta, short.episodeNumber),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }

            // Right vertical action rail (Avatar, Like, Comment, Save, optional author Delete)
            Column(
                modifier = Modifier
                    .width(64.dp)
                    .padding(top = 54.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Author avatar with creator frame (tappable to open creator profile)
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenCreator)
                        .testTag("short_creator_avatar_${short.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    val cardContext = LocalContext.current
                    val useOwnProfile = isOwner && activeProfile != null
                    val resolvedCustomPath = if (useOwnProfile) {
                        activeProfile!!.customAvatarPath
                    } else {
                        remember(short.userId) {
                            CreatorFramePrefs.getCachedAvatarPath(cardContext, short.userId)
                        }
                    }
                    val resolvedCustomData = when {
                        useOwnProfile && activeProfile!!.customAvatarData.isNotBlank() -> activeProfile.customAvatarData
                        !publicCreator?.customAvatarData.isNullOrBlank() -> publicCreator!!.customAvatarData
                        else -> ""
                    }
                    val displayAvatarKey = when {
                        useOwnProfile -> activeProfile!!.avatarKey.ifBlank { short.authorAvatarKey }
                        !publicCreator?.avatarKey.isNullOrBlank() -> publicCreator!!.avatarKey
                        else -> short.authorAvatarKey
                    }
                    val displayAuthorName = when {
                        useOwnProfile && activeProfile!!.name.isNotBlank() -> activeProfile.name
                        !publicCreator?.displayName.isNullOrBlank() -> publicCreator!!.displayName
                        else -> short.authorName
                    }
                    val hasAnyProfileOverride = useOwnProfile ||
                        resolvedCustomPath.isNotBlank() ||
                        resolvedCustomData.isNotBlank() ||
                        publicCreator != null
                    CreatorFramedAvatar(
                        avatarUrl = if (hasAnyProfileOverride) "" else short.authorAvatarUrl,
                        avatarKey = displayAvatarKey,
                        authorName = "Perfil de $displayAuthorName",
                        frame = creatorFrame,
                        avatarSize = 40.dp,
                        customAvatarPath = resolvedCustomPath,
                        customAvatarData = resolvedCustomData,
                        animate = isActivePage
                    )
                }

                ShortRailActionButton(
                    icon = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    label = short.likesCount.toString(),
                    contentDescription = stringResource(R.string.shorts_action_like),
                    tint = if (liked) Color(0xFFFF4D6D) else Color.White,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleLike()
                    },
                    testTag = "short_like_button_${short.id}"
                )

                ShortRailActionButton(
                    icon = Icons.Rounded.ChatBubbleOutline,
                    label = short.commentsCount.toString(),
                    contentDescription = stringResource(R.string.shorts_action_comment),
                    tint = Color.White,
                    onClick = onOpenComments,
                    testTag = "short_comment_button_${short.id}"
                )

                ShortRailActionButton(
                    icon = if (saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    label = short.savesCount.toString(),
                    contentDescription = stringResource(
                        if (saved) R.string.shorts_action_saved else R.string.shorts_action_save
                    ),
                    tint = if (saved) primaryColor else Color.White,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleSave()
                    },
                    testTag = "short_save_button_${short.id}"
                )

                ShortRailActionButton(
                    icon = if (isCastingToTv) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                    label = "TV",
                    contentDescription = stringResource(R.string.cast_tv_short_cast_cd),
                    tint = if (isCastingToTv) secondaryColor else Color.White,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenCastSheet()
                    },
                    testTag = "short_cast_tv_button_${short.id}"
                )

                if (isOwner) {
                    ShortRailActionButton(
                        icon = Icons.Rounded.DeleteOutline,
                        label = "",
                        contentDescription = stringResource(R.string.shorts_action_delete),
                        tint = Color.White.copy(alpha = 0.72f),
                        onClick = onDelete,
                        testTag = "short_delete_button_${short.id}"
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun ShortTvCastingCompanionBox(
    short: AnimeShort,
    tvCastState: TvCastUiState,
    onTogglePlayPause: () -> Unit,
    onRestartClip: () -> Unit,
    onToggleMute: () -> Unit,
    onWatchOnPhone: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenCastSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipLen = (short.endPositionMs - short.startPositionMs).coerceAtLeast(1_000L)
    val relPos = (tvCastState.remotePositionMs - short.startPositionMs).coerceIn(0L, clipLen)
    val progress = (relPos.toFloat() / clipLen.toFloat()).coerceIn(0f, 1f)
    val btnShape = CutCornerShape(topStart = 10.dp, bottomEnd = 10.dp, topEnd = 4.dp, bottomStart = 4.dp)

    Surface(
        color = Color(0xE60B101D),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
        modifier = modifier.testTag("short_tv_companion_box_${short.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.CastConnected,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onOpenCastSheet)
                ) {
                    Text(
                        text = stringResource(
                            R.string.cast_tv_short_playing_badge,
                            tvCastState.connectedTargetName.ifBlank { "Smart TV" }
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.cast_tv_short_tv_only_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                if (tvCastState.isSendingMedia) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { progress },
                color = MaterialTheme.colorScheme.primary,
                trackColor = Color.White.copy(alpha = 0.16f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onRestartClip,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(btnShape)
                            .background(Color.White.copy(alpha = 0.10f))
                            .testTag("short_tv_restart_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay,
                            contentDescription = stringResource(R.string.cast_tv_short_restart_clip),
                            tint = Color.White
                        )
                    }
                    IconButton(
                        onClick = onTogglePlayPause,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(btnShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .testTag("short_tv_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (tvCastState.isRemotePlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.cd_play_pause),
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                    IconButton(
                        onClick = onToggleMute,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(btnShape)
                            .background(Color.White.copy(alpha = 0.10f))
                            .testTag("short_tv_mute_button")
                    ) {
                        Icon(
                            imageVector = if (tvCastState.isRemoteMuted) {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            },
                            contentDescription = stringResource(R.string.cast_tv_remote_mute),
                            tint = if (tvCastState.isRemoteMuted) MaterialTheme.colorScheme.error else Color.White
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(
                        onClick = onWatchOnPhone,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(btnShape)
                            .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.20f))
                            .testTag("short_tv_watch_on_phone")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhoneAndroid,
                            contentDescription = stringResource(R.string.cast_tv_watch_on_phone),
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                    IconButton(
                        onClick = onDisconnect,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(btnShape)
                            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.20f))
                            .testTag("short_tv_disconnect")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cast_tv_disconnect),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortRailActionButton(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(29.dp)
        )
        if (label.isNotEmpty()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.92f)
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun ShortClipVideoBox(
    short: AnimeShort,
    isActivePage: Boolean,
    isMuted: Boolean,
    streamState: ClipStreamState?,
    okHttpClient: OkHttpClient?,
    onToggleMute: () -> Unit,
    onRetryStream: () -> Unit,
    onPlayEpisode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val resolvedVideo = (streamState as? ClipStreamState.Ready)?.video

    var userPaused by remember(short.id) { mutableStateOf(false) }
    var playbackFailed by remember(short.id, resolvedVideo?.streamUrl) { mutableStateOf(false) }
    var clipProgress by remember(short.id) { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .background(Color.Black)
            .testTag("short_video_box_${short.id}"),
        contentAlignment = Alignment.Center
    ) {
        val streamUrl = resolvedVideo?.streamUrl?.takeIf { it.isNotBlank() }
        if (resolvedVideo != null && streamUrl != null && okHttpClient != null && !playbackFailed) {
            val exoPlayer = remember(short.id, streamUrl) {
                val dataSourceFactory = OkHttpDataSource.Factory(okHttpClient).apply {
                    if (resolvedVideo.headers.isNotEmpty()) {
                        setDefaultRequestProperties(resolvedVideo.headers)
                    }
                }
                ExoPlayer.Builder(context)
                    .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                    .build()
                    .apply {
                        val itemBuilder = MediaItem.Builder().setUri(streamUrl)
                        if (resolvedVideo.isHls) {
                            itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
                        }
                        setMediaItem(itemBuilder.build())
                        repeatMode = Player.REPEAT_MODE_OFF
                        prepare()
                        seekTo(short.startPositionMs)
                    }
            }

            DisposableEffect(exoPlayer) {
                val listener = object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        playbackFailed = true
                    }
                }
                exoPlayer.addListener(listener)
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                        exoPlayer.playWhenReady = false
                    } else if (event == Lifecycle.Event.ON_RESUME && isActivePage && !userPaused) {
                        exoPlayer.playWhenReady = true
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                    exoPlayer.removeListener(listener)
                    exoPlayer.release()
                }
            }

            LaunchedEffect(exoPlayer, isActivePage, userPaused) {
                exoPlayer.playWhenReady = isActivePage && !userPaused
                if (!isActivePage) {
                    exoPlayer.pause()
                }
            }

            LaunchedEffect(exoPlayer, isMuted) {
                exoPlayer.volume = if (isMuted) 0f else 1f
            }

            // Keep playback looping smoothly inside [startPositionMs, endPositionMs]
            LaunchedEffect(exoPlayer, isActivePage, short.startPositionMs, short.endPositionMs) {
                val clipLen = short.durationMs.toFloat()
                while (true) {
                    if (isActivePage) {
                        val pos = exoPlayer.currentPosition
                        if (pos >= short.endPositionMs || pos < short.startPositionMs - 1_500L) {
                            exoPlayer.seekTo(short.startPositionMs)
                            clipProgress = 0f
                        } else {
                            clipProgress = ((pos - short.startPositionMs) / clipLen).coerceIn(0f, 1f)
                        }
                    }
                    delay(200L)
                }
            }

            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) {
                        view.player = exoPlayer
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { userPaused = !userPaused }
            )

            if (userPaused) {
                Surface(
                    shape = CircleShape,
                    color = Color(0x99000000),
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Pause,
                            contentDescription = stringResource(R.string.cd_play_pause),
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }

            // Top-right mute/unmute circular button matching screenshot
            Surface(
                shape = CircleShape,
                color = Color(0x8A000000),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleMute)
                    .testTag("short_mute_button_${short.id}")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isMuted) {
                            Icons.AutoMirrored.Rounded.VolumeOff
                        } else {
                            Icons.AutoMirrored.Rounded.VolumeUp
                        },
                        contentDescription = stringResource(R.string.shorts_mute_cd),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Thin clip progress bar at bottom edge
            LinearProgressIndicator(
                progress = { clipProgress },
                color = primaryColor,
                trackColor = Color.White.copy(alpha = 0.22f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp)
            )
        } else {
            // Cover fallback while loading or when direct stream needs player/verification
            if (short.coverUrl.isNotBlank()) {
                AsyncImage(
                    model = short.coverUrl,
                    contentDescription = short.animeTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(0.55f)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0x66000000), Color(0xAA000000))
                        )
                    )
            )

            if (streamState is ClipStreamState.Loading || (streamState == null && !playbackFailed)) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        color = primaryColor,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = stringResource(R.string.shorts_loading_stream),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 20.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                playbackFailed = false
                                onRetryStream()
                            },
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.shorts_play_clip_cta),
                                color = Color.White
                            )
                        }
                        Button(onClick = onPlayEpisode) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.shorts_watch_episode_cta, short.episodeNumber))
                        }
                    }
                    Text(
                        text = stringResource(R.string.shorts_stream_unavailable, short.episodeNumber),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Subtle clip timestamp pill top-left
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color(0x99000000),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Text(
                text = "${formatClipTimestampMs(short.startPositionMs)} – ${formatClipTimestampMs(short.endPositionMs)}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShortCommentsBottomSheet(
    short: AnimeShort,
    comments: List<AnimeShortComment>,
    isLoading: Boolean,
    isSubmitting: Boolean,
    currentUserId: String?,
    onDismiss: () -> Unit,
    onSendComment: (text: String, spoiler: Boolean, onSuccess: () -> Unit) -> Unit,
    onDeleteComment: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var inputText by rememberSaveable(short.id) { mutableStateOf("") }
    var isSpoiler by rememberSaveable(short.id) { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.testTag("short_comments_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 320.dp, max = 560.dp)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Text(
                text = stringResource(R.string.shorts_comments_title, maxOf(short.commentsCount, comments.size)),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            HorizontalDivider()

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when {
                    isLoading && comments.isEmpty() -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }
                    comments.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.shorts_comments_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp)
                        )
                    }
                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(comments, key = { it.id }) { comment ->
                                ShortCommentItem(
                                    comment = comment,
                                    canDelete = !currentUserId.isNullOrBlank() && comment.userId == currentUserId,
                                    onDelete = { onDeleteComment(comment.id) }
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider()
            Spacer(modifier = Modifier.height(8.dp))

            if (currentUserId.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                ) {
                    Text(
                        text = "Inicia sesión con Google para comentar, dar me gusta o guardar clips.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    )
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                ) {
                    IconButton(
                        onClick = { isSpoiler = !isSpoiler },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("short_comment_spoiler_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = stringResource(R.string.community_spoiler_toggle),
                            tint = if (isSpoiler) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { if (it.length <= 500) inputText = it },
                        placeholder = { Text(stringResource(R.string.shorts_comments_placeholder)) },
                        singleLine = false,
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("short_comment_input")
                    )
                    IconButton(
                        onClick = {
                            val trimmed = inputText.trim()
                            if (trimmed.isNotEmpty() && !isSubmitting) {
                                onSendComment(trimmed, isSpoiler) {
                                    inputText = ""
                                    isSpoiler = false
                                }
                            }
                        },
                        enabled = inputText.trim().isNotEmpty() && !isSubmitting,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("short_comment_send_button")
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Send,
                                contentDescription = stringResource(R.string.comments_send),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortCommentItem(
    comment: AnimeShortComment,
    canDelete: Boolean,
    onDelete: () -> Unit
) {
    var revealed by remember(comment.id) { mutableStateOf(false) }
    val hide = comment.spoiler && !revealed

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        if (comment.authorAvatarUrl.isNotBlank()) {
            AsyncImage(
                model = comment.authorAvatarUrl,
                contentDescription = comment.authorName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
            )
        } else {
            ProfileAvatarImage(
                avatarKey = comment.authorAvatarKey,
                customAvatarPath = "",
                contentDescription = comment.authorName,
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = comment.authorName,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = comment.spoiler) { revealed = !revealed }
            ) {
                Text(
                    text = comment.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = if (hide) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Modifier.blur(8.dp)
                        } else {
                            Modifier.alpha(0.06f)
                        }
                    } else {
                        Modifier
                    }
                )
                if (hide) {
                    Text(
                        text = stringResource(R.string.community_spoiler_warning),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        if (canDelete) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.comments_delete_confirm),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
