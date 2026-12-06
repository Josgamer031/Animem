package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.AnimeProvider
import com.example.model.AnimeShort
import com.example.model.CommunityPost
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CreatorProfileTarget(
    val userId: String,
    val authorName: String,
    val authorAvatarKey: String = "kitsune",
    val authorAvatarUrl: String = ""
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatorProfileSheet(
    creator: CreatorProfileTarget,
    allShorts: List<AnimeShort>,
    allPosts: List<CommunityPost>,
    onDismiss: () -> Unit,
    onOpenAnimeDetail: (slug: String, providerId: String) -> Unit,
    onPlayEpisode: (slug: String, episodeNumber: Int, title: String, coverUrl: String, providerId: String, episodeUrl: String) -> Unit,
    isOwnProfile: Boolean = false,
    selectedFrameOverride: CreatorFrameTier? = null,
    onSelectFrame: ((CreatorFrameTier?) -> Unit)? = null,
    customAvatarPath: String = "",
    customAvatarData: String = "",
    creatorBio: String = "",
    onOpenStudio: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptics = LocalHapticFeedback.current

    val creatorShorts = remember(creator, allShorts) {
        allShorts.filter { short ->
            if (creator.userId.isNotBlank() && short.userId.isNotBlank()) {
                short.userId == creator.userId
            } else {
                short.authorName.equals(creator.authorName, ignoreCase = true)
            }
        }
    }
    val creatorPosts = remember(creator, allPosts) {
        allPosts.filter { post ->
            if (creator.userId.isNotBlank() && post.userId.isNotBlank()) {
                post.userId == creator.userId
            } else {
                post.authorName.equals(creator.authorName, ignoreCase = true)
            }
        }
    }

    val totalLikes = remember(creatorShorts, creatorPosts) {
        creatorShorts.sumOf { it.likesCount } + creatorPosts.sumOf { it.likesCount }
    }
    val creatorProgress = remember(creatorShorts.size, creatorPosts.size, totalLikes) {
        computeCreatorProgress(
            shortsCount = creatorShorts.size,
            postsCount = creatorPosts.size,
            totalLikes = totalLikes
        )
    }
    val activeFrame = remember(creatorProgress, isOwnProfile, selectedFrameOverride) {
        if (
            isOwnProfile &&
            selectedFrameOverride != null &&
            selectedFrameOverride.isUnlockedFor(creatorProgress.totalContributions, creatorProgress.totalLikes)
        ) {
            selectedFrameOverride
        } else {
            creatorProgress.highestTier
        }
    }
    var selectedTab by remember(creator) {
        mutableIntStateOf(if (creatorShorts.isNotEmpty()) 0 else 1)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("creator_profile_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header with framed animated avatar, tier badge, name & close
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CreatorFramedAvatar(
                    avatarUrl = creator.authorAvatarUrl,
                    avatarKey = creator.authorAvatarKey.ifBlank { "kitsune" },
                    authorName = creator.authorName,
                    frame = activeFrame,
                    avatarSize = 62.dp,
                    customAvatarPath = customAvatarPath,
                    customAvatarData = customAvatarData,
                    showTierBadge = true
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    CreatorTierPill(tier = activeFrame)
                    Text(
                        text = creator.authorName.ifBlank { "Otaku" },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = creatorBio.trim().ifBlank {
                            activeFrame.title + if (isOwnProfile) " · Tu perfil" else ""
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isOwnProfile && onOpenStudio != null) {
                    IconButton(
                        onClick = onOpenStudio,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("creator_profile_open_studio")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Administrar perfil",
                            tint = activeFrame.primaryColor
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("creator_profile_close")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Cerrar perfil"
                    )
                }
            }

            // KPI summary strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CreatorKpiBox(
                    value = creatorShorts.size.toString(),
                    label = "Shorts",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                CreatorKpiBox(
                    value = creatorPosts.size.toString(),
                    label = "Posts",
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
                CreatorKpiBox(
                    value = totalLikes.toString(),
                    label = "Me gusta",
                    accent = Color(0xFFFF4D6D),
                    modifier = Modifier.weight(1f)
                )
            }

            // Subtle progress strip toward next creator frame tier
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = activeFrame.primaryColor.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, activeFrame.primaryColor.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { selectedTab = 2 }
                    .testTag("creator_frame_progress_bar")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = creatorProgress.nextGoalLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${creatorProgress.unlockedTiers.size}/${CreatorFrameTier.entries.size}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Black,
                            color = activeFrame.primaryColor
                        )
                    }
                    LinearProgressIndicator(
                        progress = { creatorProgress.progressFraction },
                        color = creatorProgress.nextTier?.primaryColor ?: activeFrame.primaryColor,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                }
            }

            // Filter tabs: Shorts | Publicaciones | Marcos
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.VideoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("Shorts (${creatorShorts.size})", fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("creator_tab_shorts")
                )
                FilterChip(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Forum,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("Posts (${creatorPosts.size})", fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("creator_tab_posts")
                )
                FilterChip(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            "Marcos (${creatorProgress.unlockedTiers.size}/${CreatorFrameTier.entries.size})",
                            fontWeight = FontWeight.Bold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = activeFrame.primaryColor,
                        selectedLabelColor = Color(0xFF0A0D14),
                        selectedLeadingIconColor = Color(0xFF0A0D14)
                    ),
                    modifier = Modifier.testTag("creator_tab_frames")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    val forward = targetState >= initialState
                    (fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                        slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { if (forward) it / 8 else -it / 8 })
                        .togetherWith(
                            fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                                slideOutHorizontally(tween(170, easing = FastOutSlowInEasing)) { if (forward) -it / 8 else it / 8 }
                        )
                },
                label = "creator_sheet_tab_transition"
            ) { currentTab ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 420.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (currentTab == 0) {
                    if (creatorShorts.isEmpty()) {
                        item {
                            Text(
                                text = "Este creador aún no tiene shorts en el feed actual.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 28.dp)
                            )
                        }
                    } else {
                        items(creatorShorts, key = { it.id }) { short ->
                            CreatorShortRow(
                                short = short,
                                onPlay = {
                                    onDismiss()
                                    onPlayEpisode(
                                        short.animeSlug,
                                        short.episodeNumber,
                                        short.animeTitle,
                                        short.coverUrl,
                                        short.providerId,
                                        short.episodeUrl
                                    )
                                },
                                onOpenDetail = {
                                    onDismiss()
                                    onOpenAnimeDetail(short.animeSlug, short.providerId)
                                }
                            )
                        }
                    }
                } else if (currentTab == 1) {
                    if (creatorPosts.isEmpty()) {
                        item {
                            Text(
                                text = "Este creador aún no tiene publicaciones en el feed actual.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 28.dp)
                            )
                        }
                    } else {
                        items(creatorPosts, key = { it.id }) { post ->
                            CreatorPostRow(
                                post = post,
                                onOpenAnime = { slug, providerId ->
                                    onDismiss()
                                    onOpenAnimeDetail(slug, providerId)
                                }
                            )
                        }
                    }
                } else {
                    if (isOwnProfile && onSelectFrame != null) {
                        item(key = "frames_auto_hint") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Elige un marco desbloqueado",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                FilterChip(
                                    selected = selectedFrameOverride == null,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectFrame(null)
                                    },
                                    label = {
                                        Text(
                                            text = "Automático",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    modifier = Modifier.testTag("creator_frame_auto_chip")
                                )
                            }
                        }
                    } else {
                        item(key = "frames_public_hint") {
                            Text(
                                text = "Los marcos se desbloquean publicando shorts, posts o recibiendo me gusta.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val rows = CreatorFrameTier.entries.chunked(2)
                    items(rows.size, key = { "frame_row_$it" }) { rowIdx ->
                        val pair = rows[rowIdx]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { tier ->
                                val unlocked = tier.isUnlockedFor(
                                    creatorProgress.totalContributions,
                                    creatorProgress.totalLikes
                                )
                                val equipped = tier == activeFrame
                                CreatorFrameGalleryCard(
                                    tier = tier,
                                    creator = creator,
                                    unlocked = unlocked,
                                    equipped = equipped,
                                    canEquip = isOwnProfile && onSelectFrame != null && unlocked,
                                    customAvatarPath = customAvatarPath,
                                    customAvatarData = customAvatarData,
                                    onClick = {
                                        if (isOwnProfile && onSelectFrame != null && unlocked) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectFrame(tier)
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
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
private fun CreatorFrameGalleryCard(
    tier: CreatorFrameTier,
    creator: CreatorProfileTarget,
    unlocked: Boolean,
    equipped: Boolean,
    canEquip: Boolean,
    customAvatarPath: String = "",
    customAvatarData: String = "",
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = when {
        equipped -> tier.primaryColor
        unlocked -> tier.primaryColor.copy(alpha = 0.38f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    }
    val containerColor = when {
        equipped -> tier.primaryColor.copy(alpha = 0.14f)
        unlocked -> MaterialTheme.colorScheme.surfaceContainer
        else -> MaterialTheme.colorScheme.surfaceContainerLowest
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(if (equipped) 1.8.dp else 1.dp, borderColor),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .then(if (canEquip) Modifier.clickable(onClick = onClick) else Modifier)
            .testTag("creator_frame_card_${tier.id}")
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Top-right status icon
            Icon(
                imageVector = when {
                    equipped -> Icons.Rounded.CheckCircle
                    unlocked -> tier.icon
                    else -> Icons.Rounded.Lock
                },
                contentDescription = when {
                    equipped -> "Marco equipado"
                    unlocked -> "Desbloqueado"
                    else -> "Bloqueado"
                },
                tint = when {
                    equipped -> tier.primaryColor
                    unlocked -> tier.primaryColor.copy(alpha = 0.7f)
                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(16.dp)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 12.dp)
                    .alpha(if (unlocked) 1f else 0.58f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CreatorFramedAvatar(
                    avatarUrl = creator.authorAvatarUrl,
                    avatarKey = creator.authorAvatarKey.ifBlank { "kitsune" },
                    authorName = creator.authorName,
                    frame = tier,
                    avatarSize = 46.dp,
                    customAvatarPath = customAvatarPath,
                    customAvatarData = customAvatarData,
                    animate = unlocked || equipped,
                    showTierBadge = false
                )
                Text(
                    text = tier.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (equipped) tier.primaryColor else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (equipped) "Equipado" else tier.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (equipped) tier.primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun CreatorKpiBox(
    value: String,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                color = accent,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CreatorShortRow(
    short: AnimeShort,
    onPlay: () -> Unit,
    onOpenDetail: () -> Unit
) {
    val clipSecs = ((short.endPositionMs - short.startPositionMs).coerceAtLeast(1_000L) / 1_000L)
    val audioTag = if (short.providerId == AnimeProvider.LATANIME.id) "Latino" else "Sub"
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpenDetail)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 58.dp, height = 80.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .clickable(onClick = onPlay),
                contentAlignment = Alignment.Center
            ) {
                if (short.coverUrl.isNotBlank()) {
                    AsyncImage(
                        model = short.coverUrl,
                        contentDescription = short.animeTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(width = 58.dp, height = 80.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Ver episodio",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = short.animeTitle.ifBlank { short.animeSlug },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Ep. ${short.episodeNumber} · ${clipSecs}s · $audioTag",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                if (short.caption.isNotBlank()) {
                    Text(
                        text = short.caption,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = Color(0xFFFF4D6D),
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = short.likesCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChatBubbleOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = short.commentsCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CreatorPostRow(
    post: CommunityPost,
    onOpenAnime: (slug: String, providerId: String) -> Unit
) {
    val dateLabel = remember(post.createdAtMillis) {
        if (post.createdAtMillis <= 0L) "Reciente"
        else runCatching {
            SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault()).format(Date(post.createdAtMillis))
        }.getOrDefault("Reciente")
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = post.topicEnum().label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = if (post.spoiler) "Contiene spoiler — ábrelo en el feed principal." else post.content,
                style = MaterialTheme.typography.bodySmall,
                color = if (post.spoiler) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            if (post.animeSlug.isNotBlank() && post.animeTitle.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onOpenAnime(post.animeSlug, post.providerId) }
                ) {
                    Text(
                        text = post.animeTitle,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(1.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = Color(0xFFFF4D6D),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = post.likesCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChatBubbleOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = post.repliesCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
