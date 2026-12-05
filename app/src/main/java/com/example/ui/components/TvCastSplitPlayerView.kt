package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.EpisodeItem
import com.example.model.formatClipTimestampMs
import com.example.tvcast.IndependentCastMode
import com.example.tvcast.TvCastUiState

/**
 * Vertical split remote-control experience when casting an episode independently to
 * Chromecast, DLNA Smart TV, or the built-in TV Web Receiver.
 * - Top section: full episode remote controls (progress slider, live time, -10s / Play-Pause / +10s,
 *   Prev/Next episode, Mute, Servers, Watch on phone, Disconnect).
 * - Bottom section: scrollable episode selector grid to switch episodes directly on the TV.
 * Adapts smoothly to wide/tablet screens using BoxWithConstraints.
 */
@Composable
fun TvCastSplitPlayerView(
    animeTitle: String,
    episodeNumber: Int,
    coverUrl: String,
    episodes: List<EpisodeItem>,
    isLoadingEpisodes: Boolean,
    isResolvingStream: Boolean,
    hasPrevEpisode: Boolean,
    hasNextEpisode: Boolean,
    tvCastState: TvCastUiState,
    onBack: () -> Unit,
    onOpenCastSheet: () -> Unit,
    onOpenServers: () -> Unit,
    onPrevEpisode: () -> Unit,
    onNextEpisode: () -> Unit,
    onSelectEpisode: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleMute: () -> Unit,
    onWatchOnPhone: () -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val protocolBadge = when (tvCastState.mode) {
        IndependentCastMode.CHROMECAST -> stringResource(R.string.cast_tv_badge_chromecast)
        IndependentCastMode.DLNA -> stringResource(R.string.cast_tv_badge_dlna)
        IndependentCastMode.WEB_RECEIVER -> "Web TV"
        IndependentCastMode.NONE -> "TV"
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("tv_cast_split_player_view")
    ) {
        val isWideScreen = maxWidth >= 780.dp

        if (isWideScreen) {
            Row(modifier = Modifier.fillMaxSize()) {
                CastRemoteControlsPane(
                    animeTitle = animeTitle,
                    episodeNumber = episodeNumber,
                    coverUrl = coverUrl,
                    protocolBadge = protocolBadge,
                    isResolvingStream = isResolvingStream,
                    hasPrevEpisode = hasPrevEpisode,
                    hasNextEpisode = hasNextEpisode,
                    tvCastState = tvCastState,
                    onBack = onBack,
                    onOpenCastSheet = onOpenCastSheet,
                    onOpenServers = onOpenServers,
                    onPrevEpisode = onPrevEpisode,
                    onNextEpisode = onNextEpisode,
                    onTogglePlayPause = onTogglePlayPause,
                    onSeekBy = onSeekBy,
                    onSeekTo = onSeekTo,
                    onToggleMute = onToggleMute,
                    onWatchOnPhone = onWatchOnPhone,
                    onDisconnect = onDisconnect,
                    modifier = Modifier
                        .weight(0.52f)
                        .fillMaxHeight()
                )
                CastEpisodesSelectorPane(
                    episodes = episodes,
                    currentEpisodeNumber = episodeNumber,
                    isLoadingEpisodes = isLoadingEpisodes,
                    columns = 3,
                    onSelectEpisode = onSelectEpisode,
                    modifier = Modifier
                        .weight(0.48f)
                        .fillMaxHeight()
                )
            }
        } else {
            val gridColumns = when {
                maxWidth >= 520.dp -> 4
                maxWidth >= 360.dp -> 3
                else -> 2
            }
            Column(modifier = Modifier.fillMaxSize()) {
                // Top half: episode remote controls
                CastRemoteControlsPane(
                    animeTitle = animeTitle,
                    episodeNumber = episodeNumber,
                    coverUrl = coverUrl,
                    protocolBadge = protocolBadge,
                    isResolvingStream = isResolvingStream,
                    hasPrevEpisode = hasPrevEpisode,
                    hasNextEpisode = hasNextEpisode,
                    tvCastState = tvCastState,
                    onBack = onBack,
                    onOpenCastSheet = onOpenCastSheet,
                    onOpenServers = onOpenServers,
                    onPrevEpisode = onPrevEpisode,
                    onNextEpisode = onNextEpisode,
                    onTogglePlayPause = onTogglePlayPause,
                    onSeekBy = onSeekBy,
                    onSeekTo = onSeekTo,
                    onToggleMute = onToggleMute,
                    onWatchOnPhone = onWatchOnPhone,
                    onDisconnect = onDisconnect,
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                    thickness = 1.dp
                )

                // Bottom half: scrollable episode list
                CastEpisodesSelectorPane(
                    episodes = episodes,
                    currentEpisodeNumber = episodeNumber,
                    isLoadingEpisodes = isLoadingEpisodes,
                    columns = gridColumns,
                    onSelectEpisode = onSelectEpisode,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }
    }
}

@Composable
private fun CastRemoteControlsPane(
    animeTitle: String,
    episodeNumber: Int,
    coverUrl: String,
    protocolBadge: String,
    isResolvingStream: Boolean,
    hasPrevEpisode: Boolean,
    hasNextEpisode: Boolean,
    tvCastState: TvCastUiState,
    onBack: () -> Unit,
    onOpenCastSheet: () -> Unit,
    onOpenServers: () -> Unit,
    onPrevEpisode: () -> Unit,
    onNextEpisode: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleMute: () -> Unit,
    onWatchOnPhone: () -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    var draggingFraction by remember { mutableStateOf<Float?>(null) }
    val durationMs = tvCastState.remoteDurationMs.coerceAtLeast(0L)
    val positionMs = tvCastState.remotePositionMs.coerceAtLeast(0L)
    val sliderFraction = draggingFraction ?: if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val displayedPosMs = if (draggingFraction != null && durationMs > 0L) {
        (draggingFraction!! * durationMs).toLong()
    } else {
        positionMs
    }

    val animeButtonShape = CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp, topEnd = 4.dp, bottomStart = 4.dp)

    Box(modifier = modifier) {
        if (coverUrl.isNotBlank()) {
            AsyncImage(
                model = coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.background.copy(alpha = 0.80f),
                            MaterialTheme.colorScheme.background.copy(alpha = 0.90f),
                            MaterialTheme.colorScheme.background.copy(alpha = 0.98f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top bar: Back | TV Status pill | Cast Sheet & Servers
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = animeButtonShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("cast_split_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Surface(
                    onClick = onOpenCastSheet,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .testTag("cast_split_target_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CastConnected,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "${tvCastState.connectedTargetName.ifBlank { "Smart TV" }} · $protocolBadge",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = animeButtonShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    IconButton(
                        onClick = onOpenServers,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("cast_split_servers_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Dns,
                            contentDescription = "Servidores",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Cover + Title + Episode Info
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .width(68.dp)
                        .aspectRatio(0.72f)
                ) {
                    AsyncImage(
                        model = coverUrl,
                        contentDescription = animeTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = animeTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = "Episodio $episodeNumber",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        if (isResolvingStream || tvCastState.isSendingMedia) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Enviando…",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.cast_tv_controls_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!tvCastState.statusError.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = tvCastState.statusError,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // Live Progress Slider & Time
            Column(modifier = Modifier.fillMaxWidth()) {
                Slider(
                    value = sliderFraction,
                    onValueChange = { fraction ->
                        if (durationMs > 0L) {
                            draggingFraction = fraction.coerceIn(0f, 1f)
                        }
                    },
                    onValueChangeFinished = {
                        val finalFrac = draggingFraction
                        draggingFraction = null
                        if (finalFrac != null && durationMs > 0L) {
                            onSeekTo((finalFrac * durationMs).toLong())
                        }
                    },
                    enabled = durationMs > 0L,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cast_split_progress_slider")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatClipTimestampMs(displayedPosMs),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (durationMs > 0L) formatClipTimestampMs(durationMs) else "--:--",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Transport buttons row (large 48dp+ touch targets matching app design)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onPrevEpisode,
                    enabled = hasPrevEpisode,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(animeButtonShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (hasPrevEpisode) 0.85f else 0.35f))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, animeButtonShape)
                        .testTag("cast_split_prev_ep")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = stringResource(R.string.player_prev_episode),
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (hasPrevEpisode) 1f else 0.4f)
                    )
                }

                IconButton(
                    onClick = { onSeekBy(-10_000L) },
                    modifier = Modifier
                        .size(50.dp)
                        .clip(animeButtonShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, animeButtonShape)
                        .testTag("cast_split_replay_10")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Replay10,
                        contentDescription = "Retroceder 10 segundos",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.35f)),
                    shadowElevation = 6.dp,
                    modifier = Modifier.size(64.dp)
                ) {
                    IconButton(
                        onClick = onTogglePlayPause,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("cast_split_play_pause")
                    ) {
                        Icon(
                            imageVector = if (tvCastState.isRemotePlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.cd_play_pause),
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                IconButton(
                    onClick = { onSeekBy(10_000L) },
                    modifier = Modifier
                        .size(50.dp)
                        .clip(animeButtonShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, animeButtonShape)
                        .testTag("cast_split_forward_10")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Forward10,
                        contentDescription = "Adelantar 10 segundos",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                IconButton(
                    onClick = onNextEpisode,
                    enabled = hasNextEpisode,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(animeButtonShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (hasNextEpisode) 0.85f else 0.35f))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, animeButtonShape)
                        .testTag("cast_split_next_ep")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = stringResource(R.string.player_next_episode),
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (hasNextEpisode) 1f else 0.4f)
                    )
                }
            }

            // Quick utility row: Mute | Watch on phone | Disconnect
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onToggleMute,
                    shape = animeButtonShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("cast_split_mute_button")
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
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }

                OutlinedButton(
                    onClick = onWatchOnPhone,
                    shape = animeButtonShape,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("cast_split_watch_on_phone")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhoneAndroid,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.cast_tv_watch_on_phone),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onDisconnect,
                    shape = animeButtonShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("cast_split_disconnect_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cast_tv_disconnect),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CastEpisodesSelectorPane(
    episodes: List<EpisodeItem>,
    currentEpisodeNumber: Int,
    isLoadingEpisodes: Boolean,
    columns: Int,
    onSelectEpisode: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.cast_tv_episodes_header),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (episodes.isNotEmpty()) {
                Text(
                    text = "${episodes.size} eps",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        when {
            isLoadingEpisodes && episodes.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
            episodes.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Episodio $currentEpisodeNumber en reproducción",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            else -> {
                val sortedEpisodes = remember(episodes) { episodes.sortedBy { it.number } }
                val cardShape = CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp, topEnd = 4.dp, bottomStart = 4.dp)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("cast_split_episodes_grid")
                ) {
                    items(sortedEpisodes, key = { it.number }) { ep ->
                        val isCurrent = ep.number == currentEpisodeNumber
                        Surface(
                            shape = cardShape,
                            color = if (isCurrent) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            },
                            border = BorderStroke(
                                width = if (isCurrent) 1.5.dp else 1.dp,
                                color = if (isCurrent) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clip(cardShape)
                                .clickable { onSelectEpisode(ep.number) }
                                .testTag("cast_split_episode_${ep.number}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "Ep. ${ep.number}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isCurrent) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1
                                )
                                if (isCurrent) {
                                    Text(
                                        text = stringResource(R.string.cast_tv_playing_now_chip),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.secondary,
                                        maxLines = 1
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
