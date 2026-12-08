package com.example.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AnimeProvider
import com.example.model.CommunityPost
import com.example.model.CommunityReply
import com.example.model.CommunityTopic
import com.example.model.UserProfile
import com.example.ui.components.CommunityShortsSection
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GoogleAuthUiHelper
import com.example.ui.components.GoogleSignInOutcome
import com.example.ui.components.LocalAppWallpaperConfig
import com.example.ui.components.StaggeredReveal
import com.example.ui.viewmodel.CommunityAnimeSuggestion
import com.example.ui.viewmodel.CommunityFeedState
import com.example.ui.viewmodel.CommunityViewModel
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class CommunityTabMode {
    POSTS,
    SHORTS,
    NEWS,
    STUDIO
}

@Composable
fun CommunityScreen(
    viewModel: CommunityViewModel,
    onOpenAnimeDetail: (slug: String, providerId: String) -> Unit,
    onPlayEpisode: (slug: String, episodeNumber: Int, title: String, coverUrl: String, providerId: String, episodeUrl: String) -> Unit = { slug, _, _, _, providerId, _ ->
        onOpenAnimeDetail(slug, providerId)
    },
    newsViewModel: com.example.ui.viewmodel.NewsViewModel? = null,
    onSearchAnimeInCatalog: (query: String) -> Unit = {},
    onUnlockCloudflare: (targetUrl: String, onUnlocked: () -> Unit) -> Unit = { _, _ -> },
    initialTab: String = "",
    okHttpClient: OkHttpClient? = null,
    modifier: Modifier = Modifier
) {
    val feedState by viewModel.feedState.collectAsStateWithLifecycle()
    val shortsState by viewModel.shortsState.collectAsStateWithLifecycle()
    var activeCreator by remember { mutableStateOf<com.example.ui.components.CreatorProfileTarget?>(null) }
    val shortsFilter by viewModel.shortsFilter.collectAsStateWithLifecycle()
    val commentsByShort by viewModel.commentsByShort.collectAsStateWithLifecycle()
    val loadingCommentsShortIds by viewModel.loadingCommentsShortIds.collectAsStateWithLifecycle()
    val submittingShortCommentId by viewModel.submittingShortCommentId.collectAsStateWithLifecycle()
    val resolvedClipStreams by viewModel.resolvedClipStreams.collectAsStateWithLifecycle()
    var activeTab by rememberSaveable {
        mutableStateOf(
            when (initialTab.trim().lowercase()) {
                "news", "noticias" -> CommunityTabMode.NEWS
                "shorts" -> CommunityTabMode.SHORTS
                "studio", "perfil" -> CommunityTabMode.STUDIO
                else -> CommunityTabMode.POSTS
            }
        )
    }
    LaunchedEffect(initialTab) {
        when (initialTab.trim().lowercase()) {
            "news", "noticias" -> activeTab = CommunityTabMode.NEWS
            "shorts" -> activeTab = CommunityTabMode.SHORTS
            "studio", "perfil" -> activeTab = CommunityTabMode.STUDIO
        }
    }
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val selectedTopic by viewModel.selectedTopic.collectAsStateWithLifecycle()
    val onlyActivityFilter by viewModel.onlyActivityFilter.collectAsStateWithLifecycle()
    val selectedWatchingAnimeKey by viewModel.selectedWatchingAnimeKey.collectAsStateWithLifecycle()
    val unreadActivityPostIds by viewModel.unreadActivityPostIds.collectAsStateWithLifecycle()
    val mentionedPostIds by viewModel.mentionedPostIds.collectAsStateWithLifecycle()
    val watchingAnimes by viewModel.watchingAnimeFilters.collectAsStateWithLifecycle()
    val animeSuggestions by viewModel.animeSuggestions.collectAsStateWithLifecycle()
    val isSubmittingPost by viewModel.isSubmittingPost.collectAsStateWithLifecycle()
    val submittingReplyPostId by viewModel.submittingReplyPostId.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    val expandedPostIds by viewModel.expandedPostIds.collectAsStateWithLifecycle()
    val repliesByPost by viewModel.repliesByPost.collectAsStateWithLifecycle()
    val loadingRepliesPostIds by viewModel.loadingRepliesPostIds.collectAsStateWithLifecycle()

    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val creatorProfiles by viewModel.creatorProfiles.collectAsStateWithLifecycle()
    var ownSelectedFrame by remember(currentUser?.uid) {
        mutableStateOf(
            com.example.ui.components.CreatorFramePrefs.getSelectedFrame(context, currentUser?.uid)
        )
    }
    LaunchedEffect(
        currentUser?.uid,
        activeProfile.name,
        activeProfile.avatarKey,
        activeProfile.customAvatarPath,
        activeProfile.customAvatarData,
        ownSelectedFrame
    ) {
        val uid = currentUser?.uid
        if (!uid.isNullOrBlank()) {
            com.example.ui.components.CreatorFramePrefs.setCachedAvatarPath(
                context = context,
                userId = uid,
                path = activeProfile.customAvatarPath
            )
            val savedBio = com.example.ui.components.CreatorFramePrefs.getCreatorBio(context, uid)
            viewModel.syncPublicCreatorProfile(
                bio = savedBio,
                frameId = ownSelectedFrame?.id.orEmpty()
            )
        }
    }
    val allShortsList = (shortsState as? com.example.ui.viewmodel.ShortsFeedState.Ready)?.shorts.orEmpty()
    val allPostsList = (feedState as? CommunityFeedState.Ready)?.posts.orEmpty()
    val publicFrameOverrides = remember(creatorProfiles) {
        creatorProfiles.mapValues { (_, profile) -> profile.frameId }
    }
    val creatorFrameMap = remember(allShortsList, allPostsList, currentUser?.uid, ownSelectedFrame, publicFrameOverrides) {
        com.example.ui.components.computeCreatorFrameMap(
            allShorts = allShortsList,
            allPosts = allPostsList,
            ownUserId = currentUser?.uid,
            ownSelectedFrame = ownSelectedFrame,
            publicFrameOverrides = publicFrameOverrides
        )
    }

    var composerExpanded by rememberSaveable { mutableStateOf(true) }
    var composerTopic by remember { mutableStateOf(CommunityTopic.RECOMMENDATION) }
    var newPostContent by rememberSaveable { mutableStateOf("") }
    var composerSpoiler by rememberSaveable { mutableStateOf(false) }
    var customAnimeTitle by rememberSaveable { mutableStateOf("") }
    var selectedSuggestion by remember { mutableStateOf<CommunityAnimeSuggestion?>(null) }

    var isSigningIn by remember { mutableStateOf(false) }
    var signInError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(actionMessage) {
        if (actionMessage != null) {
            delay(3_200L)
            viewModel.clearActionMessage()
        }
    }

    val wallpaperEnabled = LocalAppWallpaperConfig.current.isEnabled

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (wallpaperEnabled) Color.Transparent else MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        // Atmospheric Community Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            if (wallpaperEnabled) Color.Transparent else MaterialTheme.colorScheme.background
                        )
                    )
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Forum,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.community_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.community_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (currentUser != null && activeTab == CommunityTabMode.POSTS) {
                    TextButton(
                        onClick = { composerExpanded = !composerExpanded },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("community_toggle_composer")
                    ) {
                        Text(
                            text = if (composerExpanded) "Ocultar" else "Publicar",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Segmented mode switcher: Publicaciones | Shorts | Mi perfil
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val tabs = listOf(
                        Triple(CommunityTabMode.POSTS, "Foro", "community_tab_posts"),
                        Triple(CommunityTabMode.SHORTS, stringResource(R.string.community_tab_shorts), "community_tab_shorts"),
                        Triple(CommunityTabMode.NEWS, stringResource(R.string.nav_news), "community_tab_news"),
                        Triple(CommunityTabMode.STUDIO, "Perfil", "community_tab_studio")
                    )
                    tabs.forEach { (mode, label, tag) ->
                        val selected = activeTab == mode
                        val bgColor by animateColorAsState(
                            targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                            label = "comm_tab_bg_${mode.name}"
                        )
                        val txtColor by animateColorAsState(
                            targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            animationSpec = tween(200, easing = FastOutSlowInEasing),
                            label = "comm_tab_txt_${mode.name}"
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = bgColor,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    activeTab = mode
                                }
                                .testTag(tag)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp, horizontal = 3.dp)) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = txtColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = activeTab == CommunityTabMode.POSTS,
                enter = expandVertically(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(180, easing = FastOutSlowInEasing)) + fadeOut(tween(150))
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item {
                        FilterChip(
                            selected = selectedTopic == null && !onlyActivityFilter && selectedWatchingAnimeKey == null,
                            onClick = { viewModel.clearAllFilters() },
                            label = { Text("Todo") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("community_filter_all")
                        )
                    }
                    if (currentUser != null) {
                        item {
                            val unreadCount = unreadActivityPostIds.size
                            FilterChip(
                                selected = onlyActivityFilter,
                                onClick = { viewModel.toggleOnlyActivityFilter() },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.NotificationsActive,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        if (unreadCount > 0) {
                                            "${stringResource(R.string.community_filter_activity)} ($unreadCount)"
                                        } else {
                                            stringResource(R.string.community_filter_activity)
                                        }
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondary,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier.testTag("community_filter_activity")
                            )
                        }
                    }
                    items(CommunityTopic.entries) { topic ->
                        val selected = selectedTopic == topic && !onlyActivityFilter
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.selectTopic(if (selected) null else topic) },
                            label = { Text(topic.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = topicAccentColor(topic),
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("community_filter_${topic.id.lowercase()}")
                        )
                    }
                }

                if (watchingAnimes.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(end = 2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = stringResource(R.string.community_watching_filter_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        items(watchingAnimes, key = { "${it.providerId}:${it.slug}" }) { anime ->
                            val filterAnimeKey = "${anime.providerId.lowercase()}:${anime.slug.lowercase()}"
                            val isSelected = selectedWatchingAnimeKey == filterAnimeKey && !onlyActivityFilter
                            FilterChip(
                                selected = isSelected,
                                onClick = { viewModel.selectWatchingAnimeFilter(filterAnimeKey) },
                                leadingIcon = {
                                    if (anime.coverUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = anime.coverUrl,
                                            contentDescription = anime.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clip(CircleShape)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.LocalOffer,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        text = anime.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 150.dp)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.testTag("community_filter_watching_${anime.slug}")
                            )
                        }
                    }
                }
                }
            }
        }

        // Action toast/feedback banner
        AnimatedVisibility(
            visible = actionMessage != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            actionMessage?.let { (isError, msg) ->
                Surface(
                    color = if (isError) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = viewModel::clearActionMessage,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cerrar aviso",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.TopCenter
        ) {
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    val forward = targetState.ordinal >= initialState.ordinal
                    (fadeIn(tween(210, easing = FastOutSlowInEasing)) +
                        slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { if (forward) it / 10 else -it / 10 })
                        .togetherWith(
                            fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                                slideOutHorizontally(tween(170, easing = FastOutSlowInEasing)) { if (forward) -it / 10 else it / 10 }
                        )
                },
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize(),
                label = "community_tab_body_transition"
            ) { currentTabMode ->
            when (currentTabMode) {
            CommunityTabMode.STUDIO -> {
                com.example.ui.components.CreatorStudioSection(
                    currentUser = currentUser,
                    activeProfile = activeProfile,
                    allShorts = allShortsList,
                    allPosts = allPostsList,
                    selectedFrameOverride = ownSelectedFrame,
                    isSigningIn = isSigningIn,
                    signInError = signInError,
                    onSignInClick = {
                        if (isSigningIn) return@CreatorStudioSection
                        isSigningIn = true
                        signInError = null
                        scope.launch {
                            when (val res = GoogleAuthUiHelper.signInInteractive(context, credentialManager)) {
                                is GoogleSignInOutcome.Success -> isSigningIn = false
                                is GoogleSignInOutcome.Cancelled -> isSigningIn = false
                                is GoogleSignInOutcome.Error -> {
                                    isSigningIn = false
                                    signInError = res.message
                                }
                            }
                        }
                    },
                    onSelectFrame = { newFrame ->
                        ownSelectedFrame = newFrame
                        com.example.ui.components.CreatorFramePrefs.setSelectedFrame(
                            context = context,
                            userId = currentUser?.uid,
                            frame = newFrame
                        )
                        val bio = com.example.ui.components.CreatorFramePrefs.getCreatorBio(context, currentUser?.uid)
                        viewModel.syncPublicCreatorProfile(
                            bio = bio,
                            frameId = newFrame?.id.orEmpty(),
                            force = true
                        )
                    },
                    onSaveIdentity = { name, avatarKey, customAvatarPath, bio ->
                        viewModel.updateCreatorIdentity(
                            name = name,
                            avatarKey = avatarKey,
                            customAvatarPath = customAvatarPath,
                            bio = bio,
                            frameId = ownSelectedFrame?.id.orEmpty()
                        )
                    },
                    onUpdatePost = { postId, topic, content, spoiler, onDone ->
                        viewModel.updatePost(postId, topic, content, spoiler, onDone)
                    },
                    onDeletePost = viewModel::deletePost,
                    onUpdateShort = { shortId, caption, spoiler, onDone ->
                        viewModel.updateShort(shortId, caption, spoiler, onDone)
                    },
                    onDeleteShort = viewModel::deleteShort,
                    onOpenAnimeDetail = onOpenAnimeDetail,
                    onPlayEpisode = onPlayEpisode,
                    modifier = Modifier.fillMaxSize()
                )
            }
            CommunityTabMode.SHORTS -> {
                CommunityShortsSection(
                    shortsState = shortsState,
                    selectedFilter = shortsFilter,
                    currentUserId = currentUser?.uid,
                    resolvedClipStreams = resolvedClipStreams,
                    commentsByShort = commentsByShort,
                    loadingCommentsShortIds = loadingCommentsShortIds,
                    submittingShortCommentId = submittingShortCommentId,
                    okHttpClient = okHttpClient,
                    onSelectFilter = viewModel::setShortsFilter,
                    onRetryShorts = viewModel::retryShorts,
                    onResolveStream = viewModel::resolveShortClipStream,
                    onToggleLike = viewModel::toggleShortLike,
                    onToggleSave = viewModel::toggleShortSave,
                    onDeleteShort = viewModel::deleteShort,
                    onOpenComments = viewModel::openShortComments,
                    onSendComment = viewModel::sendShortComment,
                    onDeleteComment = viewModel::deleteShortComment,
                    onOpenAnimeDetail = onOpenAnimeDetail,
                    onPlayEpisode = onPlayEpisode,
                    onOpenCreator = { activeCreator = it },
                    creatorFrames = creatorFrameMap,
                    activeProfile = activeProfile,
                    creatorProfiles = creatorProfiles,
                    modifier = Modifier.fillMaxSize()
                )
            }
            CommunityTabMode.NEWS -> {
                if (newsViewModel != null) {
                    NewsScreen(
                        viewModel = newsViewModel,
                        onSearchAnimeInCatalog = onSearchAnimeInCatalog,
                        onUnlockCloudflare = onUnlockCloudflare,
                        embeddedInCommunity = true,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            CommunityTabMode.POSTS -> when (val state = feedState) {
                CommunityFeedState.SignedOut -> {
                    CommunitySignedOutView(
                        isSigningIn = isSigningIn,
                        errorMessage = signInError,
                        onSignInClick = {
                            if (isSigningIn) return@CommunitySignedOutView
                            isSigningIn = true
                            signInError = null
                            scope.launch {
                                when (val res = GoogleAuthUiHelper.signInInteractive(context, credentialManager)) {
                                    is GoogleSignInOutcome.Success -> {
                                        isSigningIn = false
                                    }
                                    is GoogleSignInOutcome.Cancelled -> {
                                        isSigningIn = false
                                    }
                                    is GoogleSignInOutcome.Error -> {
                                        isSigningIn = false
                                        signInError = res.message
                                    }
                                }
                            }
                        },
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxSize()
                    )
                }

                CommunityFeedState.Unavailable -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyStateView(
                            title = "Comunidad no disponible",
                            subtitle = "Conéctate a la red para acceder a la comunidad de KitsuneStream."
                        )
                    }
                }

                CommunityFeedState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Text(
                                text = "Cargando publicaciones…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                is CommunityFeedState.Error -> {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 560.dp)
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = viewModel::retryFeed,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.retry))
                            }
                        }
                    }
                }

                is CommunityFeedState.Ready -> {
                    val posts = state.posts
                    val filterKey = "${selectedTopic?.id.orEmpty()}:$onlyActivityFilter:${selectedWatchingAnimeKey.orEmpty()}"
                    val savedScroll = remember(filterKey) { viewModel.getFeedScrollPosition() }
                    val feedListState = remember(filterKey) {
                        LazyListState(savedScroll.first, savedScroll.second)
                    }
                    val tabReselect = com.example.ui.components.LocalTabReselectEvent.current
                    LaunchedEffect(tabReselect, feedListState) {
                        if (tabReselect.first == "nav_community" && tabReselect.second > 0) {
                            feedListState.animateScrollToItem(0)
                        }
                    }
                    LaunchedEffect(feedListState, filterKey) {
                        snapshotFlow {
                            feedListState.firstVisibleItemIndex to feedListState.firstVisibleItemScrollOffset
                        }.collect { (idx, off) ->
                            viewModel.saveFeedScrollPosition(idx, off)
                        }
                    }
                    LazyColumn(
                        state = feedListState,
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (currentUser == null) {
                            item(key = "community_guest_banner") {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("community_guest_readonly_banner")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Modo lectura (invitado)",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = signInError ?: "Inicia sesión con Google para publicar, dar me gusta o responder.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (signInError != null) {
                                                    MaterialTheme.colorScheme.error
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                        Button(
                                            onClick = {
                                                if (isSigningIn) return@Button
                                                isSigningIn = true
                                                signInError = null
                                                scope.launch {
                                                    when (val res = GoogleAuthUiHelper.signInInteractive(context, credentialManager)) {
                                                        is GoogleSignInOutcome.Success -> isSigningIn = false
                                                        is GoogleSignInOutcome.Cancelled -> isSigningIn = false
                                                        is GoogleSignInOutcome.Error -> {
                                                            isSigningIn = false
                                                            signInError = res.message
                                                        }
                                                    }
                                                }
                                            },
                                            enabled = !isSigningIn,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("community_guest_signin_button")
                                        ) {
                                            if (isSigningIn) {
                                                CircularProgressIndicator(
                                                    strokeWidth = 2.dp,
                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            } else {
                                                Text("Entrar", fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (composerExpanded && currentUser != null) {
                            item(key = "community_composer") {
                                CommunityPostComposerCard(
                                    currentUser = currentUser,
                                    activeProfile = activeProfile,
                                    selectedTopic = composerTopic,
                                    onSelectTopic = { composerTopic = it },
                                    content = newPostContent,
                                    onContentChange = { if (it.length <= 800) newPostContent = it },
                                    isSpoiler = composerSpoiler,
                                    onToggleSpoiler = { composerSpoiler = !composerSpoiler },
                                    suggestions = animeSuggestions,
                                    selectedSuggestion = selectedSuggestion,
                                    onSelectSuggestion = { sugg ->
                                        selectedSuggestion = if (selectedSuggestion == sugg) null else sugg
                                        if (sugg != null) customAnimeTitle = ""
                                    },
                                    customAnimeTitle = customAnimeTitle,
                                    onCustomAnimeTitleChange = {
                                        customAnimeTitle = it
                                        if (it.isNotBlank()) selectedSuggestion = null
                                    },
                                    isSubmitting = isSubmittingPost,
                                    onSubmit = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val finalSlug = selectedSuggestion?.slug.orEmpty()
                                        val finalTitle = selectedSuggestion?.title
                                            ?: customAnimeTitle.trim()
                                        val finalProvider = selectedSuggestion?.providerId
                                            ?: AnimeProvider.ANIMEGRATIS.id
                                        viewModel.createPost(
                                            topic = composerTopic,
                                            content = newPostContent,
                                            spoiler = composerSpoiler,
                                            animeSlug = finalSlug,
                                            animeTitle = finalTitle,
                                            providerId = finalProvider,
                                            onSuccess = {
                                                newPostContent = ""
                                                composerSpoiler = false
                                                customAnimeTitle = ""
                                                selectedSuggestion = null
                                            }
                                        )
                                    }
                                )
                            }
                        }

                        if (posts.isEmpty()) {
                            item(key = "community_empty") {
                                val activeWatchingTitle = selectedWatchingAnimeKey?.let { key ->
                                    watchingAnimes.firstOrNull {
                                        "${it.providerId.lowercase()}:${it.slug.lowercase()}" == key
                                    }?.title
                                }
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(28.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(34.dp)
                                        )
                                        Text(
                                            text = when {
                                                !activeWatchingTitle.isNullOrBlank() ->
                                                    stringResource(R.string.community_empty_watching_filter, activeWatchingTitle)
                                                selectedTopic != null ->
                                                    "No hay publicaciones en ${selectedTopic?.label.orEmpty()} todavía."
                                                else -> stringResource(R.string.community_empty)
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                        if (selectedTopic != null || selectedWatchingAnimeKey != null || onlyActivityFilter) {
                                            TextButton(
                                                onClick = { viewModel.clearAllFilters() },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text("Ver todas las publicaciones", fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            itemsIndexed(posts, key = { _, post -> post.id }) { index, post ->
                                val isExpanded = post.id in expandedPostIds
                                val replies = repliesByPost[post.id].orEmpty()
                                val isLoadingReplies = post.id in loadingRepliesPostIds
                                StaggeredReveal(index = index, maxStaggerItems = 6) {
                                    CommunityPostCard(
                                        post = post,
                                        currentUserId = currentUser?.uid.orEmpty(),
                                        hasUnreadActivity = post.id in unreadActivityPostIds,
                                        isMentioned = post.id in mentionedPostIds,
                                        isRepliesExpanded = isExpanded,
                                        replies = replies,
                                        isLoadingReplies = isLoadingReplies,
                                        isSubmittingReply = submittingReplyPostId == post.id,
                                        onToggleLike = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            viewModel.toggleLike(post.id)
                                        },
                                        onDeletePost = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            viewModel.deletePost(post.id)
                                        },
                                        onToggleReplies = { viewModel.toggleRepliesExpanded(post.id) },
                                        onSendReply = { text, isSpoiler, clearInput ->
                                            viewModel.sendReply(
                                                postId = post.id,
                                                text = text,
                                                spoiler = isSpoiler,
                                                onSuccess = clearInput
                                            )
                                        },
                                        onDeleteReply = { replyId ->
                                            viewModel.deleteReply(post.id, replyId)
                                        },
                                        onOpenAnime = { slug, providerId ->
                                            onOpenAnimeDetail(slug, providerId)
                                        },
                                        onOpenCreator = {
                                            activeCreator = com.example.ui.components.CreatorProfileTarget(
                                                userId = post.userId,
                                                authorName = post.authorName,
                                                authorAvatarKey = post.authorAvatarKey,
                                                authorAvatarUrl = post.authorAvatarUrl
                                            )
                                        },
                                        creatorFrame = creatorFrameMap[
                                            com.example.ui.components.resolveCreatorKey(post.userId, post.authorName)
                                        ] ?: com.example.ui.components.CreatorFrameTier.STARTER,
                                        activeProfile = activeProfile,
                                        publicCreator = creatorProfiles[post.userId],
                                        modifier = Modifier.animateItem()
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

    activeCreator?.let { target ->
        val isOwnCreatorProfile = !currentUser?.uid.isNullOrBlank() && target.userId == currentUser?.uid
        val publicProfile = creatorProfiles[target.userId]
        val sheetCustomPath = if (isOwnCreatorProfile) {
            activeProfile.customAvatarPath
        } else {
            remember(target.userId) {
                com.example.ui.components.CreatorFramePrefs.getCachedAvatarPath(context, target.userId)
            }
        }
        val sheetCustomData = when {
            isOwnCreatorProfile && activeProfile.customAvatarData.isNotBlank() -> activeProfile.customAvatarData
            !publicProfile?.customAvatarData.isNullOrBlank() -> publicProfile!!.customAvatarData
            else -> ""
        }
        val sheetFrameOverride = if (isOwnCreatorProfile) {
            ownSelectedFrame
        } else {
            com.example.ui.components.CreatorFrameTier.fromId(publicProfile?.frameId)
        }
        val displayTarget = when {
            isOwnCreatorProfile -> target.copy(
                authorName = activeProfile.name.ifBlank { target.authorName },
                authorAvatarKey = activeProfile.avatarKey.ifBlank { target.authorAvatarKey },
                authorAvatarUrl = ""
            )
            publicProfile != null -> target.copy(
                authorName = publicProfile.displayName.ifBlank { target.authorName },
                authorAvatarKey = publicProfile.avatarKey.ifBlank { target.authorAvatarKey },
                authorAvatarUrl = ""
            )
            sheetCustomPath.isNotBlank() -> target.copy(authorAvatarUrl = "")
            else -> target
        }
        val sheetBio = if (isOwnCreatorProfile) {
            com.example.ui.components.CreatorFramePrefs.getCreatorBio(
                context,
                currentUser?.uid?.ifBlank { activeProfile.id }
            ).ifBlank { publicProfile?.bio.orEmpty() }
        } else {
            publicProfile?.bio.orEmpty()
        }
        com.example.ui.components.CreatorProfileSheet(
            creator = displayTarget,
            allShorts = allShortsList,
            allPosts = allPostsList,
            onDismiss = { activeCreator = null },
            onOpenAnimeDetail = { slug, providerId ->
                activeCreator = null
                onOpenAnimeDetail(slug, providerId)
            },
            onPlayEpisode = { slug, ep, title, coverUrl, providerId, epUrl ->
                activeCreator = null
                onPlayEpisode(slug, ep, title, coverUrl, providerId, epUrl)
            },
            isOwnProfile = isOwnCreatorProfile,
            selectedFrameOverride = sheetFrameOverride,
            onSelectFrame = if (isOwnCreatorProfile) {
                { newFrame ->
                    ownSelectedFrame = newFrame
                    com.example.ui.components.CreatorFramePrefs.setSelectedFrame(
                        context = context,
                        userId = currentUser?.uid,
                        frame = newFrame
                    )
                    viewModel.syncPublicCreatorProfile(
                        bio = sheetBio,
                        frameId = newFrame?.id.orEmpty(),
                        force = true
                    )
                }
            } else null,
            customAvatarPath = sheetCustomPath,
            customAvatarData = sheetCustomData,
            creatorBio = sheetBio,
            onOpenStudio = if (isOwnCreatorProfile) {
                {
                    activeCreator = null
                    activeTab = CommunityTabMode.STUDIO
                }
            } else null
        )
    }
}

@Composable
private fun CommunitySignedOutView(
    isSigningIn: Boolean,
    errorMessage: String?,
    onSignInClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Forum,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.community_signin_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = stringResource(R.string.community_signin_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage,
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
                        .testTag("community_google_signin_button")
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
                        text = stringResource(R.string.comments_signin_button),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun CommunityPostComposerCard(
    currentUser: FirebaseUser?,
    activeProfile: UserProfile,
    selectedTopic: CommunityTopic,
    onSelectTopic: (CommunityTopic) -> Unit,
    content: String,
    onContentChange: (String) -> Unit,
    isSpoiler: Boolean,
    onToggleSpoiler: () -> Unit,
    suggestions: List<CommunityAnimeSuggestion>,
    selectedSuggestion: CommunityAnimeSuggestion?,
    onSelectSuggestion: (CommunityAnimeSuggestion?) -> Unit,
    customAnimeTitle: String,
    onCustomAnimeTitleChange: (String) -> Unit,
    isSubmitting: Boolean,
    onSubmit: () -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val authorDisplay = currentUser?.displayName?.takeIf { it.isNotBlank() } ?: activeProfile.name

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AuthorAvatar(
                    avatarUrl = "",
                    avatarKey = activeProfile.avatarKey,
                    customAvatarPath = activeProfile.customAvatarPath,
                    customAvatarData = activeProfile.customAvatarData,
                    authorName = authorDisplay,
                    sizeDp = 38
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = authorDisplay,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.community_connected_google),
                        style = MaterialTheme.typography.labelSmall,
                        color = primaryColor
                    )
                }
                Text(
                    text = "${content.length}/800",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(CommunityTopic.entries) { topic ->
                    val chosen = topic == selectedTopic
                    FilterChip(
                        selected = chosen,
                        onClick = { onSelectTopic(topic) },
                        label = {
                            Text(
                                text = topic.label,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = topicAccentColor(topic).copy(alpha = 0.2f),
                            selectedLabelColor = topicAccentColor(topic)
                        )
                    )
                }
            }

            OutlinedTextField(
                value = content,
                onValueChange = onContentChange,
                placeholder = { Text(stringResource(R.string.community_post_placeholder)) },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = primaryColor,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 96.dp)
                    .testTag("community_post_input")
            )

            if (suggestions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.community_quick_tag_label),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(suggestions, key = { "${it.providerId}:${it.slug}" }) { sugg ->
                            val isChosen = selectedSuggestion == sugg
                            FilterChip(
                                selected = isChosen,
                                onClick = { onSelectSuggestion(sugg) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.LocalOffer,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = sugg.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 170.dp)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f),
                                    selectedLabelColor = MaterialTheme.colorScheme.secondary
                                )
                            )
                        }
                    }
                }
            }

            if (selectedSuggestion == null) {
                OutlinedTextField(
                    value = customAnimeTitle,
                    onValueChange = { if (it.length <= 200) onCustomAnimeTitleChange(it) },
                    placeholder = { Text(stringResource(R.string.community_anime_tag_placeholder)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.LocalOffer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("community_anime_tag_input")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = isSpoiler,
                    onClick = onToggleSpoiler,
                    leadingIcon = {
                        Icon(
                            imageVector = if (isSpoiler) Icons.Rounded.VisibilityOff else Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.community_spoiler_toggle),
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f),
                        selectedLabelColor = MaterialTheme.colorScheme.tertiary,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.tertiary
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("community_composer_spoiler_toggle")
                )

                Button(
                    onClick = onSubmit,
                    enabled = content.isNotBlank() && !isSubmitting,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("community_submit_post")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Send,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.community_post_btn),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun CommunityPostCard(
    post: CommunityPost,
    currentUserId: String,
    hasUnreadActivity: Boolean,
    isMentioned: Boolean,
    isRepliesExpanded: Boolean,
    replies: List<CommunityReply>,
    isLoadingReplies: Boolean,
    isSubmittingReply: Boolean,
    onToggleLike: () -> Unit,
    onDeletePost: () -> Unit,
    onToggleReplies: () -> Unit,
    onSendReply: (String, Boolean, () -> Unit) -> Unit,
    onDeleteReply: (String) -> Unit,
    onOpenAnime: (slug: String, providerId: String) -> Unit,
    onOpenCreator: () -> Unit = {},
    creatorFrame: com.example.ui.components.CreatorFrameTier = com.example.ui.components.CreatorFrameTier.STARTER,
    activeProfile: UserProfile? = null,
    publicCreator: com.example.community.PublicCreatorProfile? = null,
    modifier: Modifier = Modifier
) {
    val isLiked = currentUserId.isNotBlank() && currentUserId in post.likedUserIds
    val isAuthor = currentUserId.isNotBlank() && currentUserId == post.userId
    val topic = post.topicEnum()
    val topicColor = topicAccentColor(topic)
    var replyDraft by remember(post.id) { mutableStateOf("") }
    var replySpoiler by remember(post.id) { mutableStateOf(false) }

    val dateFormatted = remember(post.createdAtMillis) {
        if (post.createdAtMillis <= 0L) {
            "Ahora"
        } else {
            runCatching {
                SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault()).format(Date(post.createdAtMillis))
            }.getOrDefault("Reciente")
        }
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
        ),
        border = BorderStroke(
            width = 0.8.dp,
            color = if (hasUnreadActivity || isMentioned) {
                topicColor.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.36f)
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("community_post_${post.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenCreator)
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val postContext = LocalContext.current
                    val useOwnProfile = isAuthor && activeProfile != null
                    val resolvedCustomPath = if (useOwnProfile) {
                        activeProfile!!.customAvatarPath
                    } else {
                        remember(post.userId) {
                            com.example.ui.components.CreatorFramePrefs.getCachedAvatarPath(postContext, post.userId)
                        }
                    }
                    val resolvedCustomData = when {
                        useOwnProfile && activeProfile!!.customAvatarData.isNotBlank() -> activeProfile.customAvatarData
                        !publicCreator?.customAvatarData.isNullOrBlank() -> publicCreator!!.customAvatarData
                        else -> ""
                    }
                    val displayAvatarKey = when {
                        useOwnProfile -> activeProfile!!.avatarKey.ifBlank { post.authorAvatarKey }
                        !publicCreator?.avatarKey.isNullOrBlank() -> publicCreator!!.avatarKey
                        else -> post.authorAvatarKey
                    }
                    val displayAuthorName = when {
                        useOwnProfile && activeProfile!!.name.isNotBlank() -> activeProfile.name
                        !publicCreator?.displayName.isNullOrBlank() -> publicCreator!!.displayName
                        else -> post.authorName.ifBlank { "Otaku" }
                    }
                    val hasAnyProfileOverride = useOwnProfile ||
                        resolvedCustomPath.isNotBlank() ||
                        resolvedCustomData.isNotBlank() ||
                        publicCreator != null
                    com.example.ui.components.CreatorFramedAvatar(
                        avatarUrl = if (hasAnyProfileOverride) "" else post.authorAvatarUrl,
                        avatarKey = displayAvatarKey,
                        authorName = displayAuthorName,
                        frame = creatorFrame,
                        avatarSize = 38.dp,
                        customAvatarPath = resolvedCustomPath,
                        customAvatarData = resolvedCustomData
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = displayAuthorName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (creatorFrame != com.example.ui.components.CreatorFrameTier.STARTER) {
                                com.example.ui.components.CreatorTierPill(
                                    tier = creatorFrame,
                                    compact = true
                                )
                            }
                            Surface(
                                color = topicColor.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = topic.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = topicColor,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            if (post.spoiler || hasInlineSpoilerTag(post.content)) {
                                Surface(
                                    color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.community_spoiler_toggle),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            if (hasUnreadActivity || isMentioned) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (isMentioned) R.string.community_badge_mentioned
                                            else R.string.community_badge_new_replies
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = dateFormatted,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (isAuthor) {
                    IconButton(
                        onClick = onDeletePost,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("community_delete_post_${post.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Eliminar publicación",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            SpoilerProtectedText(
                rawText = post.content,
                isSpoiler = post.spoiler,
                textStyle = MaterialTheme.typography.bodyMedium,
                revealTag = "community_spoiler_reveal_${post.id}"
            )

            if (post.animeTitle.isNotBlank()) {
                val clickableAnime = post.animeSlug.isNotBlank()
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .then(
                            if (clickableAnime) {
                                Modifier.clickable {
                                    onOpenAnime(post.animeSlug, post.providerId.ifBlank { AnimeProvider.ANIMEGRATIS.id })
                                }
                            } else {
                                Modifier
                            }
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalOffer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = post.animeTitle,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (clickableAnime) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "Ver anime",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isLiked) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onToggleLike)
                        .testTag("community_like_${post.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Me gusta",
                            tint = if (isLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = "${post.likesCount}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isRepliesExpanded) {
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isRepliesExpanded) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onToggleReplies)
                        .testTag("community_replies_toggle_${post.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChatBubbleOutline,
                            contentDescription = "Respuestas",
                            tint = if (isRepliesExpanded) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${post.repliesCount}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isRepliesExpanded) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Icon(
                            imageVector = if (isRepliesExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = if (isRepliesExpanded) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = isRepliesExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    if (isLoadingReplies && replies.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        }
                    } else if (replies.isEmpty()) {
                        Text(
                            text = "Aún no hay respuestas. ¡Abre la conversación!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        replies.forEach { reply ->
                            CommunityReplyRow(
                                reply = reply,
                                isAuthor = currentUserId.isNotBlank() && currentUserId == reply.userId,
                                onMentionAuthor = { handle ->
                                    val prefix = "@${handle.trim()} "
                                    if (!replyDraft.contains(prefix, ignoreCase = true)) {
                                        val next = if (replyDraft.isBlank()) prefix else "${replyDraft.trimEnd()} $prefix"
                                        replyDraft = next.take(500)
                                    }
                                },
                                onDelete = { onDeleteReply(reply.id) }
                            )
                        }
                    }

                    if (currentUserId.isBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Inicia sesión con Google para responder a esta publicación.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = replyDraft,
                                onValueChange = { if (it.length <= 500) replyDraft = it },
                                placeholder = { Text(stringResource(R.string.community_reply_placeholder)) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { replySpoiler = !replySpoiler },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (replySpoiler) {
                                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                        }
                                    )
                                    .testTag("community_reply_spoiler_toggle_${post.id}")
                            ) {
                                Icon(
                                    imageVector = if (replySpoiler) Icons.Rounded.VisibilityOff else Icons.Rounded.WarningAmber,
                                    contentDescription = stringResource(R.string.community_spoiler_toggle),
                                    tint = if (replySpoiler) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (replyDraft.isNotBlank()) {
                                        onSendReply(replyDraft, replySpoiler) {
                                            replyDraft = ""
                                            replySpoiler = false
                                        }
                                    }
                                },
                                enabled = replyDraft.isNotBlank() && !isSubmittingReply,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (replyDraft.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                                    )
                            ) {
                                if (isSubmittingReply) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Send,
                                        contentDescription = "Enviar respuesta",
                                        tint = if (replyDraft.isNotBlank()) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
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
private fun CommunityReplyRow(
    reply: CommunityReply,
    isAuthor: Boolean,
    onMentionAuthor: (String) -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AuthorAvatar(
                avatarUrl = reply.authorAvatarUrl,
                avatarKey = reply.authorAvatarKey,
                authorName = reply.authorName,
                sizeDp = 28
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = reply.authorName.ifBlank { "Otaku" },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (reply.spoiler || hasInlineSpoilerTag(reply.text)) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.community_spoiler_toggle),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (!isAuthor && reply.authorName.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onMentionAuthor(reply.authorName) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AlternateEmail,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = stringResource(R.string.community_reply_author_action),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }
                SpoilerProtectedText(
                    rawText = reply.text,
                    isSpoiler = reply.spoiler,
                    textStyle = MaterialTheme.typography.bodySmall,
                    revealTag = "community_spoiler_reveal_reply_${reply.id}"
                )
            }
            if (isAuthor) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Eliminar respuesta",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

private val INLINE_SPOILER_MARKER_REGEX = Regex("(?i)\\[/?spoiler\\]")

private fun hasInlineSpoilerTag(text: String): Boolean =
    text.contains("[spoiler]", ignoreCase = true) && text.contains("[/spoiler]", ignoreCase = true)

@Composable
private fun SpoilerProtectedText(
    rawText: String,
    isSpoiler: Boolean,
    textStyle: androidx.compose.ui.text.TextStyle,
    revealTag: String,
    modifier: Modifier = Modifier
) {
    val hasSpoiler = isSpoiler || hasInlineSpoilerTag(rawText)
    val displaySource = remember(rawText, hasSpoiler) {
        if (hasSpoiler) rawText.replace(INLINE_SPOILER_MARKER_REGEX, "").trim().ifBlank { rawText } else rawText
    }
    val mentionColor = MaterialTheme.colorScheme.secondary
    val formattedText = remember(displaySource, mentionColor) {
        buildMentionAnnotatedString(displaySource, mentionColor)
    }

    if (!hasSpoiler) {
        Text(
            text = formattedText,
            style = textStyle,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = modifier
        )
        return
    }

    var revealed by rememberSaveable(rawText, isSpoiler) { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            val blurModifier = if (!revealed) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Modifier.blur(12.dp)
                } else {
                    Modifier.alpha(0.08f)
                }
            } else {
                Modifier
            }
            Text(
                text = formattedText,
                style = textStyle,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(blurModifier)
                    .padding(vertical = if (revealed) 0.dp else 10.dp, horizontal = if (revealed) 0.dp else 8.dp)
            )
            if (!revealed) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .matchParentSize()
                        .heightIn(min = 52.dp)
                        .clickable { revealed = true }
                        .testTag(revealTag)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.community_spoiler_warning),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
        if (revealed) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { revealed = false }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Visibility,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = stringResource(R.string.community_spoiler_hide),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private val MENTION_REGEX = Regex("(?<!\\w)@[A-Za-zÀ-ÿ0-9_.-]{2,32}")

private fun buildMentionAnnotatedString(text: String, accentColor: Color): AnnotatedString {
    if (!text.contains('@')) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        MENTION_REGEX.findAll(text).forEach { match ->
            addStyle(
                style = SpanStyle(
                    color = accentColor,
                    fontWeight = FontWeight.Bold
                ),
                start = match.range.first,
                end = match.range.last + 1
            )
        }
    }
}

@Composable
private fun AuthorAvatar(
    avatarUrl: String,
    avatarKey: String,
    authorName: String,
    sizeDp: Int,
    customAvatarPath: String = "",
    customAvatarData: String = ""
) {
    val hasCustomLocal = customAvatarPath.isNotBlank() || customAvatarData.isNotBlank()
    if (hasCustomLocal) {
        com.example.ui.components.ProfileAvatarImage(
            avatarKey = avatarKey.ifBlank { "kitsune" },
            customAvatarPath = customAvatarPath,
            customAvatarData = customAvatarData,
            contentDescription = authorName,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
        )
    } else if (avatarUrl.isNotBlank()) {
        AsyncImage(
            model = avatarUrl,
            contentDescription = authorName,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
        )
    } else {
        com.example.ui.components.ProfileAvatarImage(
            avatarKey = avatarKey.ifBlank { "kitsune" },
            customAvatarPath = "",
            customAvatarData = "",
            contentDescription = authorName,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
        )
    }
}

@Composable
private fun topicAccentColor(topic: CommunityTopic): Color = when (topic) {
    CommunityTopic.GENERAL -> MaterialTheme.colorScheme.primary
    CommunityTopic.RECOMMENDATION -> Color(0xFF10B981)
    CommunityTopic.DEBATE -> Color(0xFFF59E0B)
    CommunityTopic.REVIEW -> Color(0xFF8B5CF6)
    CommunityTopic.QUESTION -> Color(0xFF06B6D4)
}
