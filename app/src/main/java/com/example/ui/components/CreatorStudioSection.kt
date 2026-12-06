package com.example.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.ProfileAvatarStorage
import com.example.model.AnimeProvider
import com.example.model.AnimeShort
import com.example.model.CommunityPost
import com.example.model.CommunityTopic
import com.example.model.UserProfile
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class StudioSubTab(val label: String) {
    IDENTITY("Identidad"),
    CONTENT("Contenido"),
    FRAMES("Marcos")
}

private enum class ContentFilter(val label: String) {
    ALL("Todo"),
    SHORTS("Shorts"),
    POSTS("Posts")
}

@Composable
fun CreatorStudioSection(
    currentUser: FirebaseUser?,
    activeProfile: UserProfile,
    allShorts: List<AnimeShort>,
    allPosts: List<CommunityPost>,
    selectedFrameOverride: CreatorFrameTier?,
    isSigningIn: Boolean,
    signInError: String? = null,
    onSignInClick: () -> Unit,
    onSelectFrame: (CreatorFrameTier?) -> Unit,
    onSaveIdentity: (name: String, avatarKey: String, customAvatarPath: String, bio: String) -> Unit,
    onUpdatePost: (postId: String, topic: CommunityTopic, content: String, spoiler: Boolean, onSuccess: () -> Unit) -> Unit,
    onDeletePost: (String) -> Unit,
    onUpdateShort: (shortId: String, caption: String, spoiler: Boolean, onSuccess: () -> Unit) -> Unit,
    onDeleteShort: (String) -> Unit,
    onOpenAnimeDetail: (slug: String, providerId: String) -> Unit,
    onPlayEpisode: (slug: String, episodeNumber: Int, title: String, coverUrl: String, providerId: String, episodeUrl: String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (currentUser == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(
                    width = 1.2.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.28f)
                        )
                    )
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .testTag("studio_guest_signin_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier.size(68.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    Text(
                        text = "Inicia sesión para ver tu perfil",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = "Conecta tu cuenta de Google para personalizar tu nombre y logo de creador, equipar marcos animados y administrar tus shorts y publicaciones.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    if (!signInError.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = signInError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Button(
                        onClick = onSignInClick,
                        enabled = !isSigningIn,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("studio_guest_signin_button")
                    ) {
                        if (isSigningIn) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Login,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = "Iniciar sesión con Google",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
        return
    }

    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val uid = currentUser.uid
    val ownShorts = remember(uid, allShorts) {
        if (uid.isBlank()) emptyList() else allShorts.filter { it.userId == uid }
    }
    val ownPosts = remember(uid, allPosts) {
        if (uid.isBlank()) emptyList() else allPosts.filter { it.userId == uid }
    }
    val totalLikes = remember(ownShorts, ownPosts) {
        ownShorts.sumOf { it.likesCount } + ownPosts.sumOf { it.likesCount }
    }
    val totalSaves = remember(ownShorts) {
        ownShorts.sumOf { it.savesCount }
    }

    val creatorProgress = remember(ownShorts.size, ownPosts.size, totalLikes) {
        computeCreatorProgress(
            shortsCount = ownShorts.size,
            postsCount = ownPosts.size,
            totalLikes = totalLikes
        )
    }
    val activeFrame = remember(creatorProgress, selectedFrameOverride) {
        if (
            selectedFrameOverride != null &&
            selectedFrameOverride.isUnlockedFor(creatorProgress.totalContributions, creatorProgress.totalLikes)
        ) {
            selectedFrameOverride
        } else {
            creatorProgress.highestTier
        }
    }

    // Editable identity drafts (synced when activeProfile changes)
    var draftName by remember(activeProfile.id, activeProfile.name) {
        mutableStateOf(
            activeProfile.name.ifBlank { currentUser?.displayName.orEmpty().ifBlank { "Otaku" } }
        )
    }
    var draftAvatarKey by remember(activeProfile.id, activeProfile.avatarKey) {
        mutableStateOf(activeProfile.avatarKey.ifBlank { "kitsune" })
    }
    var draftCustomAvatarPath by remember(activeProfile.id, activeProfile.customAvatarPath) {
        mutableStateOf(activeProfile.customAvatarPath)
    }
    val savedBioKey = uid.ifBlank { activeProfile.id }
    var savedBio by remember(savedBioKey) {
        mutableStateOf(CreatorFramePrefs.getCreatorBio(context, savedBioKey))
    }
    var draftBio by remember(savedBioKey, savedBio) {
        mutableStateOf(savedBio)
    }
    var isImportingLogo by remember { mutableStateOf(false) }

    val hasIdentityChanges = draftName.trim() != activeProfile.name.trim() ||
        draftAvatarKey != activeProfile.avatarKey.ifBlank { "kitsune" } ||
        draftCustomAvatarPath != activeProfile.customAvatarPath ||
        draftBio.trim() != savedBio.trim()

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isImportingLogo = true
            val imported = ProfileAvatarStorage.importFromUri(
                context = context,
                uri = uri,
                profileHint = activeProfile.id
            )
            isImportingLogo = false
            if (imported != null) {
                if (draftCustomAvatarPath.isNotBlank() &&
                    draftCustomAvatarPath != activeProfile.customAvatarPath
                ) {
                    ProfileAvatarStorage.deleteLocalAvatar(context, draftCustomAvatarPath)
                }
                draftCustomAvatarPath = imported
            } else {
                Toast.makeText(context, "No se pudo importar la imagen.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    var subTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val activeSubTab = StudioSubTab.entries.getOrElse(subTabIndex) { StudioSubTab.IDENTITY }
    var contentFilter by remember { mutableStateOf(ContentFilter.ALL) }

    // Edit & Delete dialogs state
    var editingPost by remember { mutableStateOf<CommunityPost?>(null) }
    var deletingPost by remember { mutableStateOf<CommunityPost?>(null) }
    var editingShort by remember { mutableStateOf<AnimeShort?>(null) }
    var deletingShort by remember { mutableStateOf<AnimeShort?>(null) }

    val previewAvatarUrl = if (draftCustomAvatarPath.isBlank() && activeProfile.customAvatarData.isBlank()) {
        currentUser?.photoUrl?.toString().orEmpty()
    } else ""

    val heroPrimaryAnim by animateColorAsState(
        targetValue = activeFrame.primaryColor,
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "studio_hero_primary"
    )
    val heroSecondaryAnim by animateColorAsState(
        targetValue = activeFrame.secondaryColor,
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "studio_hero_secondary"
    )
    val animatedProgress by animateFloatAsState(
        targetValue = creatorProgress.progressFraction,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
        label = "studio_frame_progress"
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp)
            .testTag("creator_studio_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Hero Creator Banner Card
        item(key = "studio_hero") {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(
                    width = 1.2.dp,
                    brush = Brush.linearGradient(
                        listOf(heroPrimaryAnim.copy(alpha = 0.65f), heroSecondaryAnim.copy(alpha = 0.35f))
                    )
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    heroPrimaryAnim.copy(alpha = 0.18f),
                                    heroSecondaryAnim.copy(alpha = 0.08f),
                                    Color.Transparent
                                )
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Box(contentAlignment = Alignment.BottomEnd) {
                                CreatorFramedAvatar(
                                    avatarUrl = previewAvatarUrl,
                                    avatarKey = draftAvatarKey,
                                    authorName = draftName.ifBlank { "Creador" },
                                    frame = activeFrame,
                                    avatarSize = 74.dp,
                                    customAvatarPath = draftCustomAvatarPath,
                                    customAvatarData = if (draftCustomAvatarPath == activeProfile.customAvatarPath) {
                                        activeProfile.customAvatarData
                                    } else "",
                                    showTierBadge = true
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                CreatorTierPill(tier = activeFrame)
                                Text(
                                    text = draftName.trim().ifBlank { "Creador Otaku" },
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = draftBio.trim().ifBlank {
                                        "Estudio de creador · ${activeFrame.title}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // 4 KPI pills
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StudioKpiPill("Shorts", ownShorts.size.toString(), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                            StudioKpiPill("Posts", ownPosts.size.toString(), MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
                            StudioKpiPill("Me gusta", totalLikes.toString(), Color(0xFFFF4D6D), Modifier.weight(1f))
                            StudioKpiPill("Guardados", totalSaves.toString(), Color(0xFFF59E0B), Modifier.weight(1f))
                        }

                        // Progress toward next frame
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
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
                                    color = heroPrimaryAnim
                                )
                            }
                            LinearProgressIndicator(
                                progress = { animatedProgress },
                                color = creatorProgress.nextTier?.primaryColor ?: heroPrimaryAnim,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                strokeCap = StrokeCap.Round,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(999.dp))
                            )
                        }
                    }
                }
            }
        }

        // 2. Sub-tab switcher: Identidad | Contenido | Marcos
        item(key = "studio_subtabs") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudioSubTab.entries.forEachIndexed { index, tab ->
                    val selected = subTabIndex == index
                    val icon = when (tab) {
                        StudioSubTab.IDENTITY -> Icons.Rounded.Person
                        StudioSubTab.CONTENT -> Icons.Rounded.VideoLibrary
                        StudioSubTab.FRAMES -> Icons.Rounded.AutoAwesome
                    }
                    val countSuffix = when (tab) {
                        StudioSubTab.IDENTITY -> ""
                        StudioSubTab.CONTENT -> " (${ownShorts.size + ownPosts.size})"
                        StudioSubTab.FRAMES -> " (${creatorProgress.unlockedTiers.size}/${CreatorFrameTier.entries.size})"
                    }
                    FilterChip(
                        selected = selected,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            subTabIndex = index
                        },
                        leadingIcon = {
                            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = {
                            Text("${tab.label}$countSuffix", fontWeight = FontWeight.Bold)
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (tab == StudioSubTab.FRAMES) heroPrimaryAnim else MaterialTheme.colorScheme.primary,
                            selectedLabelColor = if (tab == StudioSubTab.FRAMES) Color(0xFF0A0D14) else MaterialTheme.colorScheme.onPrimary,
                            selectedLeadingIconColor = if (tab == StudioSubTab.FRAMES) Color(0xFF0A0D14) else MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("studio_tab_${tab.name.lowercase()}")
                    )
                }
            }
        }

        // 3. Smooth AnimatedContent body
        item(key = "studio_body") {
            AnimatedContent(
                targetState = activeSubTab,
                transitionSpec = {
                    val forward = targetState.ordinal >= initialState.ordinal
                    val slideIn = slideInHorizontally(
                        animationSpec = tween(240, easing = FastOutSlowInEasing)
                    ) { if (forward) it / 8 else -it / 8 }
                    val slideOut = slideOutHorizontally(
                        animationSpec = tween(180, easing = FastOutSlowInEasing)
                    ) { if (forward) -it / 8 else it / 8 }
                    (fadeIn(tween(220)) + slideIn) togetherWith (fadeOut(tween(160)) + slideOut)
                },
                label = "studio_subtab_transition"
            ) { tab ->
                when (tab) {
                    StudioSubTab.IDENTITY -> {
                        StudioIdentityPanel(
                            draftName = draftName,
                            onNameChange = { draftName = it.take(40) },
                            draftBio = draftBio,
                            onBioChange = { draftBio = it.take(140) },
                            draftAvatarKey = draftAvatarKey,
                            draftCustomAvatarPath = draftCustomAvatarPath,
                            isImportingLogo = isImportingLogo,
                            hasChanges = hasIdentityChanges,
                            accentColor = heroPrimaryAnim,
                            onPickCustomLogo = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onClearCustomLogo = {
                                draftCustomAvatarPath = ""
                            },
                            onSelectPreset = { key ->
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                draftAvatarKey = key
                                draftCustomAvatarPath = ""
                            },
                            onSave = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                val cleanBio = draftBio.trim().take(140)
                                CreatorFramePrefs.setCreatorBio(context, savedBioKey, cleanBio)
                                savedBio = cleanBio
                                onSaveIdentity(
                                    draftName.trim(),
                                    draftAvatarKey,
                                    draftCustomAvatarPath,
                                    cleanBio
                                )
                            }
                        )
                    }

                    StudioSubTab.CONTENT -> {
                        StudioContentManagerPanel(
                            currentUser = currentUser,
                            isSigningIn = isSigningIn,
                            onSignInClick = onSignInClick,
                            ownShorts = ownShorts,
                            ownPosts = ownPosts,
                            filter = contentFilter,
                            onSelectFilter = { contentFilter = it },
                            onPlayShort = { short ->
                                onPlayEpisode(
                                    short.animeSlug,
                                    short.episodeNumber,
                                    short.animeTitle,
                                    short.coverUrl,
                                    short.providerId,
                                    short.episodeUrl
                                )
                            },
                            onOpenAnime = onOpenAnimeDetail,
                            onEditShort = { editingShort = it },
                            onDeleteShort = { deletingShort = it },
                            onEditPost = { editingPost = it },
                            onDeletePost = { deletingPost = it }
                        )
                    }

                    StudioSubTab.FRAMES -> {
                        StudioFramesGalleryPanel(
                            previewAvatarUrl = previewAvatarUrl,
                            avatarKey = draftAvatarKey,
                            customAvatarPath = draftCustomAvatarPath,
                            customAvatarData = if (draftCustomAvatarPath == activeProfile.customAvatarPath) {
                                activeProfile.customAvatarData
                            } else "",
                            authorName = draftName.ifBlank { "Creador" },
                            progress = creatorProgress,
                            activeFrame = activeFrame,
                            selectedOverride = selectedFrameOverride,
                            onSelectFrame = { tier ->
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectFrame(tier)
                            }
                        )
                    }
                }
            }
        }
    }

    // Edit Post Dialog
    editingPost?.let { post ->
        var editText by remember(post.id) { mutableStateOf(post.content) }
        var editTopic by remember(post.id) { mutableStateOf(post.topicEnum()) }
        var editSpoiler by remember(post.id) { mutableStateOf(post.spoiler) }
        AlertDialog(
            onDismissRequest = { editingPost = null },
            title = { Text("Editar publicación", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CommunityTopic.entries.forEach { topic ->
                            FilterChip(
                                selected = editTopic == topic,
                                onClick = { editTopic = topic },
                                label = { Text(topic.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = editText,
                        onValueChange = { editText = it.take(800) },
                        label = { Text("Mensaje") },
                        minLines = 3,
                        maxLines = 6,
                        supportingText = { Text("${editText.length}/800") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Contiene spoilers", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = editSpoiler, onCheckedChange = { editSpoiler = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdatePost(post.id, editTopic, editText, editSpoiler) {
                            editingPost = null
                        }
                    },
                    enabled = editText.isNotBlank()
                ) {
                    Text("Guardar", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingPost = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Delete Post Confirmation
    deletingPost?.let { post ->
        AlertDialog(
            onDismissRequest = { deletingPost = null },
            title = { Text("¿Eliminar publicación?", fontWeight = FontWeight.ExtraBold) },
            text = { Text("Esta acción eliminará tu publicación de la comunidad de forma permanente.") },
            confirmButton = {
                Button(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onDeletePost(post.id)
                        deletingPost = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Eliminar", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingPost = null }) { Text("Cancelar") }
            }
        )
    }

    // Edit Short Dialog
    editingShort?.let { short ->
        var editCaption by remember(short.id) { mutableStateOf(short.caption) }
        var editSpoiler by remember(short.id) { mutableStateOf(short.spoiler) }
        AlertDialog(
            onDismissRequest = { editingShort = null },
            title = { Text("Editar short", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${short.animeTitle} · Ep. ${short.episodeNumber}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = editCaption,
                        onValueChange = { editCaption = it.take(400) },
                        label = { Text("Descripción del clip") },
                        minLines = 2,
                        maxLines = 5,
                        supportingText = { Text("${editCaption.length}/400") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Contiene spoilers", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = editSpoiler, onCheckedChange = { editSpoiler = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateShort(short.id, editCaption, editSpoiler) {
                            editingShort = null
                        }
                    }
                ) {
                    Text("Guardar", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingShort = null }) { Text("Cancelar") }
            }
        )
    }

    // Delete Short Confirmation
    deletingShort?.let { short ->
        AlertDialog(
            onDismissRequest = { deletingShort = null },
            title = { Text("¿Eliminar short?", fontWeight = FontWeight.ExtraBold) },
            text = { Text("El clip de ${short.animeTitle} (Ep. ${short.episodeNumber}) se eliminará del feed.") },
            confirmButton = {
                Button(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onDeleteShort(short.id)
                        deletingShort = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Eliminar", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingShort = null }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun StudioKpiPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
                color = accent,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StudioIdentityPanel(
    draftName: String,
    onNameChange: (String) -> Unit,
    draftBio: String,
    onBioChange: (String) -> Unit,
    draftAvatarKey: String,
    draftCustomAvatarPath: String,
    isImportingLogo: Boolean,
    hasChanges: Boolean,
    accentColor: Color,
    onPickCustomLogo: () -> Unit,
    onClearCustomLogo: () -> Unit,
    onSelectPreset: (String) -> Unit,
    onSave: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Nombre y descripción",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = draftName,
                onValueChange = onNameChange,
                label = { Text("Nombre de creador") },
                singleLine = true,
                supportingText = { Text("${draftName.trim().length}/40 · Se usará en tus nuevos shorts y posts") },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("studio_creator_name_input")
            )

            OutlinedTextField(
                value = draftBio,
                onValueChange = onBioChange,
                label = { Text("Bio o lema (opcional)") },
                minLines = 2,
                maxLines = 3,
                placeholder = { Text("Ej. Clips épicos de shōnen y reseñas sin spoilers") },
                supportingText = { Text("${draftBio.trim().length}/140") },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("studio_creator_bio_input")
            )

            Text(
                text = "Logo del creador",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onPickCustomLogo,
                    enabled = !isImportingLogo,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("studio_pick_logo_button")
                ) {
                    if (isImportingLogo) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    } else {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (draftCustomAvatarPath.isNotBlank()) "Cambiar imagen" else "Subir logo",
                        fontWeight = FontWeight.Bold
                    )
                }

                if (draftCustomAvatarPath.isNotBlank()) {
                    OutlinedButton(
                        onClick = onClearCustomLogo,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("studio_clear_logo_button")
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = "Usar avatar", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Quitar", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Text(
                text = "O elige un avatar anime",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(PROFILE_AVATAR_CHOICES, key = { it.key }) { choice ->
                    val selected = draftCustomAvatarPath.isBlank() && draftAvatarKey == choice.key
                    val scale by animateFloatAsState(
                        targetValue = if (selected) 1.06f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        label = "preset_scale_${choice.key}"
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectPreset(choice.key) }
                            .padding(6.dp)
                            .testTag("studio_avatar_preset_${choice.key}")
                    ) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                            ProfileAvatarImage(
                                avatarKey = choice.key,
                                customAvatarPath = "",
                                contentDescription = choice.label,
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant,
                                        shape = CircleShape
                                    )
                            )
                            if (selected) {
                                Surface(
                                    shape = CircleShape,
                                    color = accentColor,
                                    modifier = Modifier.size(18.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = Color(0xFF0A0D14),
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            text = choice.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Button(
                onClick = onSave,
                enabled = draftName.trim().isNotEmpty() && hasChanges,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("studio_save_identity_button")
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (hasChanges) "Guardar cambios" else "Perfil actualizado",
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

@Composable
private fun StudioContentManagerPanel(
    currentUser: FirebaseUser?,
    isSigningIn: Boolean,
    onSignInClick: () -> Unit,
    ownShorts: List<AnimeShort>,
    ownPosts: List<CommunityPost>,
    filter: ContentFilter,
    onSelectFilter: (ContentFilter) -> Unit,
    onPlayShort: (AnimeShort) -> Unit,
    onOpenAnime: (String, String) -> Unit,
    onEditShort: (AnimeShort) -> Unit,
    onDeleteShort: (AnimeShort) -> Unit,
    onEditPost: (CommunityPost) -> Unit,
    onDeletePost: (CommunityPost) -> Unit
) {
    if (currentUser == null) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.VideoLibrary,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                )
                Text(
                    text = "Inicia sesión para administrar tus subidas",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Conecta tu cuenta de Google para editar o eliminar tus shorts y publicaciones, y desbloquear marcos de creador.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = onSignInClick,
                    enabled = !isSigningIn,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    if (isSigningIn) {
                        CircularProgressIndicator(strokeWidth = 2.dp, color = Color.White, modifier = Modifier.size(16.dp))
                    } else {
                        Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Continuar con Google", fontWeight = FontWeight.Bold)
                }
            }
        }
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ContentFilter.entries.forEach { item ->
                FilterChip(
                    selected = filter == item,
                    onClick = { onSelectFilter(item) },
                    label = { Text(item.label, fontWeight = FontWeight.Bold) }
                )
            }
        }

        val showShorts = filter == ContentFilter.ALL || filter == ContentFilter.SHORTS
        val showPosts = filter == ContentFilter.ALL || filter == ContentFilter.POSTS
        val hasAny = (showShorts && ownShorts.isNotEmpty()) || (showPosts && ownPosts.isNotEmpty())

        if (!hasAny) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (filter == ContentFilter.POSTS) Icons.Rounded.Forum else Icons.Rounded.VideoLibrary,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = "Aún no tienes contenido aquí",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Comparte una publicación en Comunidad o recorta un Short desde cualquier episodio para desbloquear nuevos marcos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
            return
        }

        if (showShorts && ownShorts.isNotEmpty()) {
            Text(
                text = "Tus Shorts (${ownShorts.size})",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ownShorts.forEach { short ->
                StudioManagedShortCard(
                    short = short,
                    onPlay = { onPlayShort(short) },
                    onEdit = { onEditShort(short) },
                    onDelete = { onDeleteShort(short) }
                )
            }
        }

        if (showPosts && ownPosts.isNotEmpty()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Tus Publicaciones (${ownPosts.size})",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ownPosts.forEach { post ->
                StudioManagedPostCard(
                    post = post,
                    onOpenAnime = { onOpenAnime(post.animeSlug, post.providerId) },
                    onEdit = { onEditPost(post) },
                    onDelete = { onDeletePost(post) }
                )
            }
        }
    }
}

@Composable
private fun StudioManagedShortCard(
    short: AnimeShort,
    onPlay: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val durSec = ((short.endPositionMs - short.startPositionMs).coerceAtLeast(1_000L) / 1_000L)
    val providerLabel = AnimeProvider.fromId(short.providerId).displayName
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("studio_short_${short.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 62.dp, height = 84.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .clickable(onClick = onPlay),
                contentAlignment = Alignment.Center
            ) {
                if (short.coverUrl.isNotBlank()) {
                    AsyncImage(
                        model = short.coverUrl,
                        contentDescription = short.animeTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.62f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir", tint = Color.White, modifier = Modifier.size(18.dp))
                }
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
                        text = short.animeTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (short.spoiler) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = "Spoiler",
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Text(
                    text = "Ep. ${short.episodeNumber} · ${durSec}s · $providerLabel",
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Rounded.Favorite, contentDescription = null, tint = Color(0xFFFF4D6D), modifier = Modifier.size(13.dp))
                        Text(short.likesCount.toString(), style = MaterialTheme.typography.labelSmall)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(13.dp))
                        Text(short.commentsCount.toString(), style = MaterialTheme.typography.labelSmall)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(13.dp))
                        Text(short.savesCount.toString(), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("studio_edit_short_${short.id}")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Editar short", modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("studio_delete_short_${short.id}")
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "Eliminar short",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioManagedPostCard(
    post: CommunityPost,
    onOpenAnime: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val topic = post.topicEnum()
    val dateLabel = remember(post.createdAtMillis) {
        if (post.createdAtMillis <= 0L) "Reciente"
        else runCatching {
            SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault()).format(Date(post.createdAtMillis))
        }.getOrDefault("Reciente")
    }
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("studio_post_${post.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = topic.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    if (post.spoiler) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFFF59E0B).copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = "Spoiler",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFF59E0B),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("studio_edit_post_${post.id}")
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Editar publicación", modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("studio_delete_post_${post.id}")
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Eliminar publicación",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Text(
                text = post.content,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Rounded.Favorite, contentDescription = null, tint = Color(0xFFFF4D6D), modifier = Modifier.size(13.dp))
                        Text(post.likesCount.toString(), style = MaterialTheme.typography.labelSmall)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(13.dp))
                        Text(post.repliesCount.toString(), style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (post.animeTitle.isNotBlank() && post.animeSlug.isNotBlank()) {
                    Text(
                        text = post.animeTitle,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onOpenAnime)
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioFramesGalleryPanel(
    previewAvatarUrl: String,
    avatarKey: String,
    customAvatarPath: String,
    customAvatarData: String,
    authorName: String,
    progress: CreatorProgress,
    activeFrame: CreatorFrameTier,
    selectedOverride: CreatorFrameTier?,
    onSelectFrame: (CreatorFrameTier?) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Colección de marcos",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Toca cualquier marco desbloqueado para equiparlo",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilterChip(
                selected = selectedOverride == null,
                onClick = { onSelectFrame(null) },
                label = { Text("Auto", fontWeight = FontWeight.Bold) },
                modifier = Modifier.testTag("studio_frame_auto_chip")
            )
        }

        val rows = CreatorFrameTier.entries.chunked(2)
        rows.forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { tier ->
                    val unlocked = tier.isUnlockedFor(progress.totalContributions, progress.totalLikes)
                    val equipped = tier == activeFrame
                    val interaction = remember { MutableInteractionSource() }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = when {
                            equipped -> tier.primaryColor.copy(alpha = 0.14f)
                            unlocked -> MaterialTheme.colorScheme.surface
                            else -> MaterialTheme.colorScheme.surfaceContainerLowest
                        },
                        border = BorderStroke(
                            width = if (equipped) 2.dp else 1.dp,
                            color = when {
                                equipped -> tier.primaryColor
                                unlocked -> tier.primaryColor.copy(alpha = 0.42f)
                                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .springPressScale(interaction)
                            .clip(RoundedCornerShape(20.dp))
                            .then(
                                if (unlocked) {
                                    Modifier.clickable(
                                        interactionSource = interaction,
                                        indication = null,
                                        onClick = { onSelectFrame(tier) }
                                    )
                                } else Modifier
                            )
                            .testTag("studio_frame_card_${tier.id}")
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            // Rarity pill top-left
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = tier.primaryColor.copy(alpha = if (unlocked) 0.18f else 0.08f),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(9.dp)
                            ) {
                                Text(
                                    text = tier.rarityLabel.uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, letterSpacing = 0.4.sp),
                                    fontWeight = FontWeight.Black,
                                    color = if (unlocked) tier.primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                )
                            }

                            // Status icon top-right
                            Icon(
                                imageVector = when {
                                    equipped -> Icons.Rounded.CheckCircle
                                    unlocked -> tier.icon
                                    else -> Icons.Rounded.Lock
                                },
                                contentDescription = null,
                                tint = when {
                                    equipped -> tier.primaryColor
                                    unlocked -> tier.primaryColor.copy(alpha = 0.72f)
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(9.dp)
                                    .size(16.dp)
                            )

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 10.dp, top = 28.dp, bottom = 12.dp)
                                    .alpha(if (unlocked) 1f else 0.62f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CreatorFramedAvatar(
                                    avatarUrl = previewAvatarUrl,
                                    avatarKey = avatarKey,
                                    authorName = authorName,
                                    frame = tier,
                                    avatarSize = 50.dp,
                                    customAvatarPath = customAvatarPath,
                                    customAvatarData = customAvatarData,
                                    animate = unlocked || equipped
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
                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}
