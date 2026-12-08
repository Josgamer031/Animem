package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AnimeProvider
import com.example.model.CloudSyncState
import com.example.model.CustomAnimeCollection
import com.example.model.DownloadStatus
import com.example.model.FavoriteAnime
import com.example.model.OfflineEpisodeDownload
import android.widget.Toast
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Share
import com.example.model.OfflineStorageStats
import com.example.model.ProfileWatchStats
import com.example.model.UserProfile
import com.example.model.WrappedPeriod
import com.example.ui.components.KitsuneWrappedDialog
import com.example.ui.components.WrappedPosterExporter
import com.example.ui.components.WrappedShareOutcome
import com.example.ui.components.WrappedThemePalette
import com.example.model.WatchHistoryEntry
import com.example.model.WatchStatus
import com.example.model.formatWatchDuration
import com.example.ui.components.AnimePosterCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GoogleAuthUiHelper
import com.example.ui.components.GoogleSignInOutcome
import com.example.ui.components.LocalAppWallpaperConfig
import com.example.ui.components.SlidingPillTabBar
import com.example.ui.components.SlidingTabItem
import com.example.ui.components.StaggeredReveal
import com.example.ui.components.posterSharedKey
import com.example.ui.components.tvFocusHighlight
import com.example.ui.viewmodel.HistoryViewModel
import kotlinx.coroutines.launch

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    onPlayEpisode: (slug: String, episode: Int, title: String, coverUrl: String, providerId: String, episodeUrl: String) -> Unit,
    onOpenAnime: (slug: String, providerId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val entries by viewModel.historyEntries.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val filteredFavorites by viewModel.filteredFavorites.collectAsStateWithLifecycle()
    val collections by viewModel.collections.collectAsStateWithLifecycle()
    val selectedStatusFilter by viewModel.selectedStatusFilter.collectAsStateWithLifecycle()
    val selectedCollectionId by viewModel.selectedCollectionId.collectAsStateWithLifecycle()
    val profileStats by viewModel.profileStats.collectAsStateWithLifecycle()
    val selectedStatsPeriod by viewModel.selectedStatsPeriod.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val cloudSyncState by viewModel.cloudSyncState.collectAsStateWithLifecycle()
    val downloads by viewModel.offlineDownloads.collectAsStateWithLifecycle()
    val downloadsWifiOnly by viewModel.downloadsWifiOnly.collectAsStateWithLifecycle()
    val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle() // 0 = Historial, 1 = Mi Lista, 2 = Descargas, 3 = Estadísticas
    val haptics = LocalHapticFeedback.current
    var showCreateCollectionDialog by rememberSaveable { mutableStateOf(false) }
    var newCollectionName by rememberSaveable { mutableStateOf("") }
    var collectionTargetFavorite by remember { mutableStateOf<FavoriteAnime?>(null) }

    if (showCreateCollectionDialog) {
        AlertDialog(
            onDismissRequest = {
                showCreateCollectionDialog = false
                newCollectionName = ""
            },
            title = { Text(stringResource(R.string.collections_create_new), fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newCollectionName,
                    onValueChange = { if (it.length <= 36) newCollectionName = it },
                    placeholder = { Text(stringResource(R.string.collections_name_placeholder)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.createCollection(newCollectionName)
                        showCreateCollectionDialog = false
                        newCollectionName = ""
                    },
                    enabled = newCollectionName.isNotBlank()
                ) {
                    Text(stringResource(R.string.collections_save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showCreateCollectionDialog = false
                        newCollectionName = ""
                    }
                ) {
                    Text(stringResource(R.string.comments_cancel))
                }
            }
        )
    }

    collectionTargetFavorite?.let { targetFav ->
        val favKey = CustomAnimeCollection.buildAnimeKey(targetFav.providerId, targetFav.animeSlug)
        AlertDialog(
            onDismissRequest = { collectionTargetFavorite = null },
            title = {
                Text(
                    text = "${stringResource(R.string.collections_title)} · ${targetFav.animeTitle}",
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (collections.isEmpty()) {
                        Text(
                            text = stringResource(R.string.collections_empty_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        collections.forEach { col ->
                            val isMember = favKey in col.animeKeys
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        viewModel.toggleAnimeInCollection(col.id, targetFav.providerId, targetFav.animeSlug)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isMember,
                                    onCheckedChange = {
                                        viewModel.toggleAnimeInCollection(col.id, targetFav.providerId, targetFav.animeSlug)
                                    }
                                )
                                Text(
                                    text = "${col.name} (${col.animeKeys.size})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    TextButton(
                        onClick = {
                            collectionTargetFavorite = null
                            showCreateCollectionDialog = true
                        }
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.collections_create_new))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { collectionTargetFavorite = null }) {
                    Text(stringResource(R.string.launch_done))
                }
            }
        )
    }

    val wallpaperEnabled = LocalAppWallpaperConfig.current.isEnabled

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (wallpaperEnabled) Color.Transparent else MaterialTheme.colorScheme.background)
    ) {
        // Atmospheric Header + 4 Segmented Pill Tabs
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            if (wallpaperEnabled) Color.Transparent else MaterialTheme.colorScheme.background
                        )
                    )
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    com.example.ui.components.ProfileAvatarImage(
                        avatarKey = activeProfile.avatarKey,
                        customAvatarPath = activeProfile.customAvatarPath,
                        customAvatarData = activeProfile.customAvatarData,
                        contentDescription = activeProfile.name,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                    )
                    Column {
                        Text(
                            text = when (selectedTab) {
                                0 -> stringResource(R.string.nav_history)
                                1 -> stringResource(R.string.my_list_title)
                                2 -> stringResource(R.string.downloads_tab_label)
                                else -> stringResource(R.string.library_tab_stats)
                            },
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val countSummary = when (selectedTab) {
                            0 -> "${entries.size} episodios"
                            1 -> "${favorites.size} en lista"
                            2 -> "${downloads.count { it.status == DownloadStatus.COMPLETED }} listos · ${downloads.size} total"
                            else -> "${profileStats.totalEpisodesWatched} vistos"
                        }
                        Text(
                            text = "Perfil: ${activeProfile.name} · $countSummary",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                when {
                    selectedTab == 0 && entries.isNotEmpty() -> {
                        TextButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.clearAll()
                            },
                            modifier = Modifier.testTag("history_clear_all")
                        ) {
                            Text(
                                text = stringResource(R.string.clear_history),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    selectedTab == 2 && downloads.isNotEmpty() -> {
                        TextButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.clearAllDownloads()
                            },
                            modifier = Modifier.testTag("downloads_clear_all")
                        ) {
                            Text(
                                text = stringResource(R.string.downloads_clear_all),
                                color = Color(0xFF10B981)
                            )
                        }
                    }
                }
            }

            SlidingPillTabBar(
                tabs = listOf(
                    SlidingTabItem(
                        label = stringResource(R.string.nav_history),
                        icon = Icons.Rounded.History,
                        accentColor = MaterialTheme.colorScheme.primary,
                        selectedContentColor = Color.White,
                        testTag = "library_tab_history"
                    ),
                    SlidingTabItem(
                        label = stringResource(R.string.my_list_title),
                        icon = Icons.Rounded.Favorite,
                        accentColor = MaterialTheme.colorScheme.secondary,
                        selectedContentColor = MaterialTheme.colorScheme.onSecondary,
                        testTag = "library_tab_mylist"
                    ),
                    SlidingTabItem(
                        label = stringResource(R.string.downloads_tab_label),
                        icon = Icons.Rounded.DownloadDone,
                        accentColor = Color(0xFF10B981),
                        selectedContentColor = Color.White,
                        testTag = "library_tab_downloads"
                    ),
                    SlidingTabItem(
                        label = stringResource(R.string.library_tab_stats),
                        icon = Icons.Rounded.BarChart,
                        accentColor = MaterialTheme.colorScheme.primary,
                        selectedContentColor = Color.White,
                        testTag = "library_tab_stats"
                    )
                ),
                selectedIndex = selectedTab,
                onSelectTab = viewModel::selectTab
            )

            CloudSyncCompactBanner(
                cloudSyncState = cloudSyncState,
                onSyncNow = viewModel::syncCloudNow
            )
        }

        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                val forward = targetState > initialState
                (slideInHorizontally(tween(240)) { if (forward) it / 8 else -it / 8 } + fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(tween(180)) { if (forward) -it / 10 else it / 10 } + fadeOut(tween(180)))
            },
            label = "library_tab_content",
            modifier = Modifier.fillMaxSize()
        ) { tab ->
            when (tab) {
                0 -> {
                    if (entries.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            EmptyStateView(
                                title = stringResource(R.string.empty_history_title),
                                subtitle = stringResource(R.string.empty_history_subtitle)
                            )
                        }
                    } else {
                        var historyAudioFilter by rememberSaveable { mutableStateOf("all") }
                        val filteredEntries = remember(entries, historyAudioFilter) {
                            when (historyAudioFilter) {
                                "dub" -> entries.filter { it.providerId == "latanime" || it.animeSlug.contains("latino", ignoreCase = true) || it.animeTitle.contains("latino", ignoreCase = true) || it.animeTitle.contains("doblado", ignoreCase = true) }
                                "sub" -> entries.filterNot { it.providerId == "latanime" || it.animeSlug.contains("latino", ignoreCase = true) || it.animeTitle.contains("latino", ignoreCase = true) || it.animeTitle.contains("doblado", ignoreCase = true) }
                                else -> entries
                            }
                        }
                        Column(modifier = Modifier.fillMaxSize()) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val options = listOf(
                                    "all" to "Todos",
                                    "dub" to "Doblado",
                                    "sub" to "Subtitulado"
                                )
                                items(options, key = { it.first }) { (key, label) ->
                                    val count = when (key) {
                                        "dub" -> entries.count { it.providerId == "latanime" || it.animeSlug.contains("latino", ignoreCase = true) || it.animeTitle.contains("latino", ignoreCase = true) || it.animeTitle.contains("doblado", ignoreCase = true) }
                                        "sub" -> entries.count { !(it.providerId == "latanime" || it.animeSlug.contains("latino", ignoreCase = true) || it.animeTitle.contains("latino", ignoreCase = true) || it.animeTitle.contains("doblado", ignoreCase = true)) }
                                        else -> entries.size
                                    }
                                    FilterChip(
                                        selected = historyAudioFilter == key,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            historyAudioFilter = key
                                        },
                                        label = { Text("$label ($count)") },
                                        modifier = Modifier.testTag("history_audio_filter_$key")
                                    )
                                }
                            }
                            if (filteredEntries.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    EmptyStateView(
                                        title = "Sin episodios aquí",
                                        subtitle = "No hay episodios en ${if (historyAudioFilter == "dub") "doblado" else "subtitulado"} en tu historial."
                                    )
                                }
                            } else {
                                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                    val isWideHistory = maxWidth >= 700.dp
                                    val horizontalPadding = if (maxWidth >= 600.dp) 24.dp else 16.dp
                                    val savedScroll = remember { viewModel.getTabScrollPosition(0) }
                                    if (isWideHistory) {
                                        val historyGridState = remember {
                                            LazyGridState(savedScroll.first, savedScroll.second)
                                        }
                                        LaunchedEffect(historyGridState) {
                                            snapshotFlow {
                                                historyGridState.firstVisibleItemIndex to historyGridState.firstVisibleItemScrollOffset
                                            }.collect { (idx, off) ->
                                                viewModel.saveTabScrollPosition(0, idx, off)
                                            }
                                        }
                                        LazyVerticalGrid(
                                            state = historyGridState,
                                            columns = GridCells.Fixed(2),
                                            contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 12.dp),
                                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(14.dp),
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            itemsIndexed(
                                                items = filteredEntries,
                                                key = { _, it -> "${it.profileId}_${it.providerId}_${it.animeSlug}_${it.episodeNumber}" }
                                            ) { index, entry ->
                                        StaggeredReveal(index = index, maxStaggerItems = 8) {
                                            HistoryEntryCard(
                                                entry = entry,
                                                onPlay = {
                                                    onPlayEpisode(
                                                        entry.animeSlug,
                                                        entry.episodeNumber,
                                                        entry.animeTitle,
                                                        entry.coverUrl,
                                                        entry.providerId,
                                                        entry.episodeUrl
                                                    )
                                                },
                                                onOpenDetail = { onOpenAnime(entry.animeSlug, entry.providerId) },
                                                onDelete = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    viewModel.removeEntry(entry.animeSlug, entry.episodeNumber, entry.providerId)
                                                },
                                                modifier = Modifier.animateItem()
                                            )
                                        }
                                    }
                                }
                            } else {
                                val historyListState = remember {
                                    LazyListState(savedScroll.first, savedScroll.second)
                                }
                                val tabReselect = com.example.ui.components.LocalTabReselectEvent.current
                                LaunchedEffect(tabReselect, historyListState) {
                                    if (tabReselect.first == "nav_history" && tabReselect.second > 0) {
                                        historyListState.animateScrollToItem(0)
                                    }
                                }
                                LaunchedEffect(historyListState) {
                                    snapshotFlow {
                                        historyListState.firstVisibleItemIndex to historyListState.firstVisibleItemScrollOffset
                                    }.collect { (idx, off) ->
                                        viewModel.saveTabScrollPosition(0, idx, off)
                                    }
                                }
                                        LazyColumn(
                                            state = historyListState,
                                            contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp),
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            itemsIndexed(
                                                items = filteredEntries,
                                                key = { _, it -> "${it.profileId}_${it.providerId}_${it.animeSlug}_${it.episodeNumber}" }
                                            ) { index, entry ->
                                        StaggeredReveal(index = index, maxStaggerItems = 7) {
                                            HistoryEntryCard(
                                                entry = entry,
                                                onPlay = {
                                                    onPlayEpisode(
                                                        entry.animeSlug,
                                                        entry.episodeNumber,
                                                        entry.animeTitle,
                                                        entry.coverUrl,
                                                        entry.providerId,
                                                        entry.episodeUrl
                                                    )
                                                },
                                                onOpenDetail = { onOpenAnime(entry.animeSlug, entry.providerId) },
                                                onDelete = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    viewModel.removeEntry(entry.animeSlug, entry.episodeNumber, entry.providerId)
                                                },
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

                1 -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // WatchStatus Filter Bar
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item {
                                val selected = selectedStatusFilter == null
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.setStatusFilter(null) },
                                    label = { Text("Todos (${favorites.size})") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = Color.White
                                    ),
                                    modifier = Modifier.testTag("mylist_filter_all")
                                )
                            }
                            items(WatchStatus.entries) { status ->
                                val count = favorites.count { it.watchStatus == status }
                                val selected = selectedStatusFilter == status
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.setStatusFilter(status) },
                                    label = { Text("${status.label} ($count)") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = watchStatusColor(status),
                                        selectedLabelColor = Color.White
                                    ),
                                    modifier = Modifier.testTag("mylist_filter_${status.name.lowercase()}")
                                )
                            }
                        }

                        // Custom Collections Row
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item {
                                FilterChip(
                                    selected = false,
                                    onClick = { showCreateCollectionDialog = true },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(stringResource(R.string.collections_create_new)) },
                                    modifier = Modifier.testTag("mylist_create_collection")
                                )
                            }
                            items(collections, key = { it.id }) { col ->
                                val isSelected = selectedCollectionId == col.id
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { viewModel.selectCollectionFilter(col.id) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Bookmarks,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    },
                                    label = { Text("${col.name} (${col.animeKeys.size})") },
                                    trailingIcon = if (isSelected) {
                                        {
                                            IconButton(
                                                onClick = { viewModel.deleteCollection(col.id) },
                                                modifier = Modifier.size(20.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Eliminar colección",
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    } else null,
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onSecondary,
                                        selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondary,
                                        selectedTrailingIconColor = MaterialTheme.colorScheme.onSecondary
                                    ),
                                    modifier = Modifier.testTag("mylist_collection_${col.id}")
                                )
                            }
                        }

                        if (filteredFavorites.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                EmptyStateView(
                                    title = stringResource(R.string.empty_favorites_title),
                                    subtitle = if (favorites.isEmpty()) {
                                        stringResource(R.string.empty_favorites_subtitle)
                                    } else {
                                        "No hay animes con los filtros seleccionados."
                                    }
                                )
                            }
                        } else {
                            val myListFilterKey = "${selectedStatusFilter?.name.orEmpty()}:${selectedCollectionId.orEmpty()}"
                            val savedScroll = remember(myListFilterKey) { viewModel.getTabScrollPosition(1) }
                            val favoritesGridState = remember(myListFilterKey) {
                                LazyGridState(savedScroll.first, savedScroll.second)
                            }
                            LaunchedEffect(favoritesGridState, myListFilterKey) {
                                snapshotFlow {
                                    favoritesGridState.firstVisibleItemIndex to favoritesGridState.firstVisibleItemScrollOffset
                                }.collect { (idx, off) ->
                                    viewModel.saveTabScrollPosition(1, idx, off)
                                }
                            }
                            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                val isWide = maxWidth >= 600.dp
                                val tileMinSize = when {
                                    maxWidth >= 900.dp -> 172.dp
                                    isWide -> 156.dp
                                    else -> 142.dp
                                }
                                val horizontalPadding = if (isWide) 24.dp else 16.dp
                                val spacing = if (isWide) 16.dp else 12.dp
                                val vSpacing = if (isWide) 16.dp else 14.dp

                                LazyVerticalGrid(
                                    state = favoritesGridState,
                                    columns = GridCells.Adaptive(tileMinSize),
                                    contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(spacing),
                                    verticalArrangement = Arrangement.spacedBy(vSpacing),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    itemsIndexed(
                                        items = filteredFavorites,
                                        key = { _, it -> "${it.profileId}_${it.providerId}_${it.animeSlug}" }
                                    ) { index, fav ->
                                        StaggeredReveal(index = index, maxStaggerItems = 8) {
                                            FavoriteGridItem(
                                                favorite = fav,
                                                onClick = { onOpenAnime(fav.animeSlug, fav.providerId) },
                                                onChangeStatus = { newStatus ->
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    viewModel.updateFavoriteStatus(fav.animeSlug, fav.providerId, newStatus)
                                                },
                                                onManageCollections = {
                                                    collectionTargetFavorite = fav
                                                },
                                                onRemove = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    viewModel.removeFavorite(fav.animeSlug, fav.providerId)
                                                },
                                                modifier = Modifier.animateItem()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    DownloadsTab(
                        downloads = downloads,
                        wifiOnly = downloadsWifiOnly,
                        storageStats = storageStats,
                        initialScroll = remember { viewModel.getTabScrollPosition(2) },
                        onSaveScroll = { idx, off -> viewModel.saveTabScrollPosition(2, idx, off) },
                        onToggleWifiOnly = { enabled ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.setDownloadsWifiOnly(enabled)
                        },
                        onClearFailed = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.clearFailedDownloads()
                        },
                        onPlayEpisode = { item ->
                            onPlayEpisode(
                                item.animeSlug,
                                item.episodeNumber,
                                item.animeTitle,
                                item.coverUrl,
                                item.providerId,
                                item.episodeUrl
                            )
                        },
                        onOpenDetail = { item ->
                            onOpenAnime(item.animeSlug, item.providerId)
                        },
                        onRetry = { item ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.retryDownload(item.id)
                        },
                        onRemove = { item ->
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.removeDownload(item.id)
                        }
                    )
                }

                else -> {
                    LaunchedEffect(profileStats.uniqueAnimesWatched, selectedStatsPeriod) {
                        viewModel.ensureGenresResolvedForStats()
                    }
                    ProfileStatsTab(
                        profile = activeProfile,
                        stats = profileStats,
                        selectedPeriod = selectedStatsPeriod,
                        onSelectPeriod = viewModel::setStatsPeriod,
                        initialScroll = remember { viewModel.getTabScrollPosition(3) },
                        onSaveScroll = { idx, off -> viewModel.saveTabScrollPosition(3, idx, off) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CloudSyncCompactBanner(
    cloudSyncState: CloudSyncState,
    onSyncNow: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    Surface(
        color = if (cloudSyncState.isSignedIn) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.09f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            1.dp,
            if (cloudSyncState.isSignedIn) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_cloud_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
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
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (cloudSyncState.isSignedIn) {
                            cloudSyncState.userEmail.ifBlank { cloudSyncState.userName }
                        } else {
                            stringResource(R.string.cloud_sync_disconnected)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (cloudSyncState.isSignedIn) {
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
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (!authError.isNullOrBlank()) {
                        Text(
                            text = authError.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (cloudSyncState.isSignedIn) {
                TextButton(
                    onClick = onSyncNow,
                    enabled = !cloudSyncState.isSyncing,
                    modifier = Modifier.testTag("history_cloud_sync_button")
                ) {
                    if (cloudSyncState.isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.cloud_sync_now),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                TextButton(
                    onClick = {
                        if (!isSigningIn) {
                            isSigningIn = true
                            authError = null
                            scope.launch {
                                when (val outcome = GoogleAuthUiHelper.signInInteractive(context, credentialManager)) {
                                    is GoogleSignInOutcome.Success -> onSyncNow()
                                    is GoogleSignInOutcome.Error -> authError = outcome.message
                                    GoogleSignInOutcome.Cancelled -> Unit
                                }
                                isSigningIn = false
                            }
                        }
                    },
                    enabled = !isSigningIn,
                    modifier = Modifier.testTag("history_cloud_signin_button")
                ) {
                    if (isSigningIn) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            text = "Conectar",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileStatsTab(
    profile: UserProfile,
    stats: ProfileWatchStats,
    selectedPeriod: WrappedPeriod = WrappedPeriod.ALL_TIME,
    onSelectPeriod: (WrappedPeriod) -> Unit = {},
    initialScroll: Pair<Int, Int> = 0 to 0,
    onSaveScroll: (Int, Int) -> Unit = { _, _ -> }
) {
    val profileName = profile.name
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var showWrappedDialog by remember { mutableStateOf(false) }
    var isSharingWrapped by remember { mutableStateOf(false) }
    var isSavingWrapped by remember { mutableStateOf(false) }

    if (showWrappedDialog) {
        KitsuneWrappedDialog(
            profile = profile,
            stats = stats,
            selectedPeriod = selectedPeriod,
            onSelectPeriod = onSelectPeriod,
            onDismiss = { showWrappedDialog = false }
        )
    }

    val statsListState = remember {
        LazyListState(initialScroll.first, initialScroll.second)
    }
    LaunchedEffect(statsListState) {
        snapshotFlow {
            statsListState.firstVisibleItemIndex to statsListState.firstVisibleItemScrollOffset
        }.collect { (idx, off) ->
            onSaveScroll(idx, off)
        }
    }
    LazyColumn(
        state = statsListState,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("stats_tab_content")
    ) {
        // Period filter row: Últimos 7 días | Este mes | Todo
        item(key = "stats_period_filter") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(WrappedPeriod.entries, key = { it.id }) { period ->
                    FilterChip(
                        selected = period == selectedPeriod,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectPeriod(period)
                        },
                        label = {
                            Text(
                                text = period.label,
                                fontWeight = if (period == selectedPeriod) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("stats_period_${period.id}")
                    )
                }
            }
        }

        // Kitsune Wrapped — On-demand shareable anime recap banner
        item(key = "stats_wrapped_hero") {
            val cardShape = CutCornerShape(topStart = 20.dp, topEnd = 8.dp, bottomEnd = 20.dp, bottomStart = 8.dp)
            Surface(
                shape = cardShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(
                    width = 1.4.dp,
                    brush = Brush.horizontalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.65f),
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.85f)
                        )
                    )
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("stats_wrapped_card")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                                    MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f),
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f)
                                )
                            )
                        )
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp, topEnd = 3.dp, bottomStart = 3.dp),
                                color = MaterialTheme.colorScheme.primary
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "KITSUNE WRAPPED",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Black,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                            if (stats.longestStreakDays > 0) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.LocalFireDepartment,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "Racha ${stats.longestStreakDays}d",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stats.otakuRankTitle,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stats.topAnime?.let { top ->
                                    "Anime #1: ${top.animeTitle} (${top.episodesWatched} eps) · ${stats.otakuRankSubtitle}"
                                } ?: stats.otakuRankSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        val shareWrappedAction: () -> Unit = {
                            if (!isSharingWrapped) {
                                scope.launch {
                                    isSharingWrapped = true
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val res = WrappedPosterExporter.shareWrappedPoster(
                                        context = context,
                                        profile = profile,
                                        stats = stats,
                                        palette = WrappedThemePalette.KITSUNE
                                    )
                                    isSharingWrapped = false
                                    res.onSuccess { outcome ->
                                        if (outcome == WrappedShareOutcome.SAVED_TO_GALLERY) {
                                            Toast.makeText(
                                                context,
                                                "Póster guardado en Galería (Pictures/KitsuneStream).",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }
                                    res.onFailure {
                                        Toast.makeText(
                                            context,
                                            "No se pudo generar la imagen para compartir.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }
                        }

                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val stackButtons = maxWidth < 310.dp
                            if (stackButtons) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            showWrappedDialog = true
                                        },
                                        shape = CutCornerShape(topStart = 12.dp, topEnd = 5.dp, bottomEnd = 12.dp, bottomStart = 5.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("stats_open_wrapped_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Ver mi Wrapped",
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = shareWrappedAction,
                                        enabled = !isSharingWrapped,
                                        shape = CutCornerShape(topStart = 12.dp, topEnd = 5.dp, bottomEnd = 12.dp, bottomStart = 5.dp),
                                        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("stats_share_wrapped_button")
                                    ) {
                                        if (isSharingWrapped) {
                                            CircularProgressIndicator(
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.Share,
                                                contentDescription = "Compartir estadísticas",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Compartir",
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            showWrappedDialog = true
                                        },
                                        shape = CutCornerShape(topStart = 12.dp, topEnd = 5.dp, bottomEnd = 12.dp, bottomStart = 5.dp),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("stats_open_wrapped_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Ver mi Wrapped",
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            if (!isSavingWrapped && !isSharingWrapped) {
                                                scope.launch {
                                                    isSavingWrapped = true
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    val res = WrappedPosterExporter.saveWrappedPosterToGallery(
                                                        context = context,
                                                        profile = profile,
                                                        stats = stats,
                                                        palette = WrappedThemePalette.KITSUNE
                                                    )
                                                    isSavingWrapped = false
                                                    res.onSuccess {
                                                        Toast.makeText(
                                                            context,
                                                            "Póster guardado en Galería (Pictures/KitsuneStream).",
                                                            Toast.LENGTH_LONG
                                                        ).show()
                                                    }
                                                    res.onFailure {
                                                        Toast.makeText(
                                                            context,
                                                            "No se pudo guardar el póster.",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                }
                                            }
                                        },
                                        enabled = !isSavingWrapped && !isSharingWrapped,
                                        shape = CutCornerShape(topStart = 12.dp, topEnd = 5.dp, bottomEnd = 12.dp, bottomStart = 5.dp),
                                        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("stats_save_wrapped_button")
                                    ) {
                                        if (isSavingWrapped) {
                                            CircularProgressIndicator(
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.Download,
                                                contentDescription = "Guardar Wrapped en galería",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    OutlinedButton(
                                        onClick = shareWrappedAction,
                                        enabled = !isSharingWrapped && !isSavingWrapped,
                                        shape = CutCornerShape(topStart = 12.dp, topEnd = 5.dp, bottomEnd = 12.dp, bottomStart = 5.dp),
                                        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("stats_share_wrapped_button")
                                    ) {
                                        if (isSharingWrapped) {
                                            CircularProgressIndicator(
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.Share,
                                                contentDescription = "Compartir estadísticas",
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

        if (stats.topGenres.isNotEmpty()) {
            item(key = "stats_top_genres_card") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Géneros favoritos (${selectedPeriod.shortLabel})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val maxGenreEps = (stats.topGenres.maxOfOrNull { it.episodesCount } ?: 1).coerceAtLeast(1)
                        stats.topGenres.take(4).forEachIndexed { idx, genre ->
                            val barColor = when (idx) {
                                0 -> MaterialTheme.colorScheme.primary
                                1 -> MaterialTheme.colorScheme.secondary
                                2 -> MaterialTheme.colorScheme.tertiary
                                else -> MaterialTheme.colorScheme.outline
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${idx + 1}. ${genre.name}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${genre.percent}% · ${genre.episodesCount} eps",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (genre.episodesCount.toFloat() / maxGenreEps.toFloat()).coerceIn(0.08f, 1f) },
                                    color = barColor,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatKpiCard(
                    value = stats.totalEpisodesWatched.toString(),
                    label = stringResource(R.string.stats_episodes_watched),
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                StatKpiCard(
                    value = stats.uniqueAnimesWatched.toString(),
                    label = stringResource(R.string.stats_animes_watched),
                    accentColor = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatKpiCard(
                    value = formatWatchDuration(stats.totalWatchTimeMs),
                    label = stringResource(R.string.stats_watch_time),
                    accentColor = Color(0xFF4ADE80),
                    modifier = Modifier.weight(1f)
                )
                StatKpiCard(
                    value = stats.totalInList.toString(),
                    label = stringResource(R.string.stats_in_my_list),
                    accentColor = Color(0xFFA855F7),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.stats_status_breakdown),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val total = stats.totalInList.coerceAtLeast(1)
                    val breakdown = listOf(
                        Triple(WatchStatus.WATCHING, stats.watchingCount, watchStatusColor(WatchStatus.WATCHING)),
                        Triple(WatchStatus.PLAN_TO_WATCH, stats.planToWatchCount, watchStatusColor(WatchStatus.PLAN_TO_WATCH)),
                        Triple(WatchStatus.COMPLETED, stats.completedCount, watchStatusColor(WatchStatus.COMPLETED)),
                        Triple(WatchStatus.DROPPED, stats.droppedCount, watchStatusColor(WatchStatus.DROPPED))
                    )
                    breakdown.forEach { (status, count, barColor) ->
                        val fraction = (count.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = status.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "$count",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = barColor
                                )
                            }
                            LinearProgressIndicator(
                                progress = { if (stats.totalInList == 0) 0f else fraction },
                                color = barColor,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Preferencia de audio · $profileName",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val totalEps = (stats.jkanimeEpisodesCount + stats.latanimeEpisodesCount).coerceAtLeast(1)
                    val jkFrac = stats.jkanimeEpisodesCount.toFloat() / totalEps.toFloat()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Subtitulado: ${stats.jkanimeEpisodesCount} eps",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Doblado: ${stats.latanimeEpisodesCount} eps",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    LinearProgressIndicator(
                        progress = {
                            if (stats.jkanimeEpisodesCount + stats.latanimeEpisodesCount == 0) 0.5f else jkFrac
                        },
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                    )
                }
            }
        }
    }
}

@Composable
private fun StatKpiCard(
    value: String,
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FavoriteGridItem(
    favorite: FavoriteAnime,
    onClick: () -> Unit,
    onChangeStatus: (WatchStatus) -> Unit,
    onManageCollections: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val provider = AnimeProvider.fromId(favorite.providerId)
    var statusMenuExpanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        AnimePosterCard(
            title = favorite.animeTitle,
            coverUrl = favorite.coverUrl,
            badge = provider.audioTypeLabel(),
            subtitle = favorite.watchStatus.label,
            sharedElementKey = posterSharedKey(favorite.providerId, favorite.animeSlug),
            onClick = onClick,
            testTag = "favorite_card_${favorite.animeSlug}"
        )

        // Status pill top-start with dropdown switcher
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(6.dp)
        ) {
            Surface(
                color = watchStatusColor(favorite.watchStatus).copy(alpha = 0.92f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { statusMenuExpanded = true }
                    .testTag("favorite_status_pill_${favorite.animeSlug}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = favorite.watchStatus.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Cambiar estado",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            DropdownMenu(
                expanded = statusMenuExpanded,
                onDismissRequest = { statusMenuExpanded = false }
            ) {
                WatchStatus.entries.forEach { status ->
                    DropdownMenuItem(
                        text = { Text(status.label) },
                        leadingIcon = if (status == favorite.watchStatus) {
                            { Icon(Icons.Rounded.Check, contentDescription = null) }
                        } else null,
                        onClick = {
                            statusMenuExpanded = false
                            onChangeStatus(status)
                        }
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.collections_title)) },
                    leadingIcon = { Icon(Icons.Rounded.Bookmarks, contentDescription = null) },
                    onClick = {
                        statusMenuExpanded = false
                        onManageCollections()
                    }
                )
            }
        }

        Surface(
            color = Color(0xBD0B0D14),
            shape = CircleShape,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(36.dp)
        ) {
            IconButton(
                onClick = onRemove,
                modifier = Modifier.testTag("favorite_remove_${favorite.animeSlug}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.BookmarkRemove,
                    contentDescription = "Quitar de Mi Lista",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private fun watchStatusColor(status: WatchStatus): Color = when (status) {
    WatchStatus.WATCHING -> Color(0xFFFF4D6D)
    WatchStatus.PLAN_TO_WATCH -> Color(0xFF0EA5E9)
    WatchStatus.COMPLETED -> Color(0xFF22C55E)
    WatchStatus.DROPPED -> Color(0xFF94A3B8)
}

@Composable
private fun HistoryEntryCard(
    entry: WatchHistoryEntry,
    onPlay: () -> Unit,
    onOpenDetail: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = if (entry.durationMs > 0L) {
        (entry.positionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .tvFocusHighlight(shape = MaterialTheme.shapes.medium)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onPlay)
            .testTag("history_item_${entry.animeSlug}_${entry.episodeNumber}")
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(64.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenDetail)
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
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.animeTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                val entryProvider = AnimeProvider.fromId(entry.providerId)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Episodio ${entry.episodeNumber}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = entryProvider.audioTypeLabel(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (progress > 0f) {
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                    )
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            IconButton(
                onClick = onPlay,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.hero_watch_now),
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Eliminar del historial",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DownloadsTab(
    downloads: List<OfflineEpisodeDownload>,
    wifiOnly: Boolean,
    storageStats: OfflineStorageStats,
    initialScroll: Pair<Int, Int> = 0 to 0,
    onSaveScroll: (Int, Int) -> Unit = { _, _ -> },
    onToggleWifiOnly: (Boolean) -> Unit,
    onClearFailed: () -> Unit,
    onPlayEpisode: (OfflineEpisodeDownload) -> Unit,
    onOpenDetail: (OfflineEpisodeDownload) -> Unit,
    onRetry: (OfflineEpisodeDownload) -> Unit,
    onRemove: (OfflineEpisodeDownload) -> Unit
) {
    val downloadsListState = remember {
        LazyListState(initialScroll.first, initialScroll.second)
    }
    LaunchedEffect(downloadsListState) {
        snapshotFlow {
            downloadsListState.firstVisibleItemIndex to downloadsListState.firstVisibleItemScrollOffset
        }.collect { (idx, off) ->
            onSaveScroll(idx, off)
        }
    }
    val completedCount = remember(downloads) {
        downloads.count { it.status == DownloadStatus.COMPLETED }
    }
    val failedOrPausedCount = remember(downloads) {
        downloads.count { it.status == DownloadStatus.FAILED || it.status == DownloadStatus.PAUSED }
    }
    var downloadsAudioFilter by rememberSaveable { mutableStateOf("all") }
    val filteredDownloads = remember(downloads, downloadsAudioFilter) {
        when (downloadsAudioFilter) {
            "dub" -> downloads.filter { it.providerId == "latanime" || it.animeSlug.contains("latino", ignoreCase = true) || it.animeTitle.contains("latino", ignoreCase = true) || it.animeTitle.contains("doblado", ignoreCase = true) }
            "sub" -> downloads.filterNot { it.providerId == "latanime" || it.animeSlug.contains("latino", ignoreCase = true) || it.animeTitle.contains("latino", ignoreCase = true) || it.animeTitle.contains("doblado", ignoreCase = true) }
            else -> downloads
        }
    }
    val totalCachedBytes = remember(downloads, storageStats.cachedBytes) {
        val reported = downloads.sumOf {
            maxOf(it.downloadedBytes, if (it.status == DownloadStatus.COMPLETED) it.totalBytes else 0L)
        }
        maxOf(reported, storageStats.cachedBytes)
    }

    LazyColumn(
        state = downloadsListState,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("downloads_tab_list")
    ) {
        item {
            Surface(
                color = Color(0xFF10B981).copy(alpha = 0.11f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.32f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
                                imageVector = Icons.Rounded.OfflinePin,
                                contentDescription = null,
                                tint = Color(0xFF10B981),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "$completedCount de ${downloads.size} listos sin conexión",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (totalCachedBytes > 0L) {
                            Text(
                                text = formatDownloadBytes(totalCachedBytes),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF10B981)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        FilterChip(
                            selected = wifiOnly,
                            onClick = { onToggleWifiOnly(!wifiOnly) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (wifiOnly) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(stringResource(R.string.downloads_wifi_only_chip)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF10B981),
                                selectedLabelColor = Color.White,
                                selectedLeadingIconColor = Color.White
                            ),
                            modifier = Modifier.testTag("downloads_wifi_only_chip")
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (storageStats.freeDeviceBytes > 0L) {
                                Text(
                                    text = stringResource(
                                        R.string.downloads_free_space,
                                        formatDownloadBytes(storageStats.freeDeviceBytes)
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (failedOrPausedCount > 0) {
                                TextButton(
                                    onClick = onClearFailed,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("downloads_clear_failed")
                                ) {
                                    Text(
                                        text = stringResource(R.string.downloads_clear_failed),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (downloads.isNotEmpty()) {
            item(key = "downloads_audio_filter_row") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val options = listOf(
                        "all" to "Todos",
                        "dub" to "Doblado",
                        "sub" to "Subtitulado"
                    )
                    items(options, key = { it.first }) { (key, label) ->
                        val count = when (key) {
                            "dub" -> downloads.count { it.providerId == "latanime" || it.animeSlug.contains("latino", ignoreCase = true) || it.animeTitle.contains("latino", ignoreCase = true) || it.animeTitle.contains("doblado", ignoreCase = true) }
                            "sub" -> downloads.count { !(it.providerId == "latanime" || it.animeSlug.contains("latino", ignoreCase = true) || it.animeTitle.contains("latino", ignoreCase = true) || it.animeTitle.contains("doblado", ignoreCase = true)) }
                            else -> downloads.size
                        }
                        FilterChip(
                            selected = downloadsAudioFilter == key,
                            onClick = { downloadsAudioFilter = key },
                            label = { Text("$label ($count)") },
                            modifier = Modifier.testTag("downloads_audio_filter_$key")
                        )
                    }
                }
            }
        }

        if (downloads.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillParentMaxHeight(0.75f)
                        .fillMaxWidth()
                        .testTag("downloads_empty_view"),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateView(
                        title = stringResource(R.string.downloads_empty_title),
                        subtitle = stringResource(R.string.downloads_empty_subtitle)
                    )
                }
            }
        } else if (filteredDownloads.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillParentMaxHeight(0.55f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateView(
                        title = "Sin descargas aquí",
                        subtitle = "No tienes descargas en ${if (downloadsAudioFilter == "dub") "doblado" else "subtitulado"}."
                    )
                }
            }
        } else {
            itemsIndexed(
                items = filteredDownloads,
                key = { _, it -> it.id }
            ) { index, item ->
                StaggeredReveal(index = index, maxStaggerItems = 7) {
                    DownloadEpisodeCard(
                        download = item,
                        onPlay = { onPlayEpisode(item) },
                        onOpenDetail = { onOpenDetail(item) },
                        onRetry = { onRetry(item) },
                        onRemove = { onRemove(item) },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadEpisodeCard(
    download: OfflineEpisodeDownload,
    onPlay: () -> Unit,
    onOpenDetail: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isCompleted = download.status == DownloadStatus.COMPLETED
    val isActive = download.status == DownloadStatus.DOWNLOADING ||
        download.status == DownloadStatus.QUEUED ||
        download.status == DownloadStatus.RESOLVING
    val isFailed = download.status == DownloadStatus.FAILED
    val emerald = Color(0xFF10B981)
    val provider = AnimeProvider.fromId(download.providerId)

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        border = if (isCompleted) {
            BorderStroke(1.dp, emerald.copy(alpha = 0.35f))
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        },
        modifier = modifier
            .fillMaxWidth()
            .tvFocusHighlight(shape = MaterialTheme.shapes.medium)
            .clip(MaterialTheme.shapes.medium)
            .clickable {
                if (isCompleted) onPlay() else onOpenDetail()
            }
            .testTag("download_item_${download.animeSlug}_${download.episodeNumber}")
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(64.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenDetail)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_cinema_backdrop_1795549224193),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (download.coverUrl.isNotBlank()) {
                    AsyncImage(
                        model = download.coverUrl,
                        contentDescription = stringResource(R.string.cd_poster, download.animeTitle),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = download.animeTitle.ifBlank { download.animeSlug },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Episodio ${download.episodeNumber}",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isCompleted) emerald else MaterialTheme.colorScheme.primary
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = provider.audioTypeLabel(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                when (download.status) {
                    DownloadStatus.COMPLETED -> {
                        val sizeText = formatDownloadBytes(
                            download.downloadedBytes.coerceAtLeast(download.totalBytes)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OfflinePin,
                                contentDescription = null,
                                tint = emerald,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (download.downloadedBytes > 0L || download.totalBytes > 0L) {
                                    "${stringResource(R.string.downloads_ready_offline)} · $sizeText"
                                } else {
                                    stringResource(R.string.downloads_ready_offline)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = emerald,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    DownloadStatus.DOWNLOADING -> {
                        val progress = (download.progressPercent / 100f).coerceIn(0f, 1f)
                        val bytesLabel = if (download.downloadedBytes > 0L) {
                            " · ${formatDownloadBytes(download.downloadedBytes)}"
                        } else {
                            ""
                        }
                        Text(
                            text = "Descargando ${download.progressPercent}%$bytesLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        LinearProgressIndicator(
                            progress = { progress },
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                        )
                    }

                    DownloadStatus.RESOLVING -> {
                        Text(
                            text = stringResource(R.string.downloads_resolving),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LinearProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                        )
                    }

                    DownloadStatus.QUEUED -> {
                        Text(
                            text = stringResource(R.string.downloads_queued),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LinearProgressIndicator(
                            color = MaterialTheme.colorScheme.secondary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                        )
                    }

                    DownloadStatus.FAILED -> {
                        Text(
                            text = download.errorMessage?.takeIf { it.isNotBlank() }
                                ?: stringResource(R.string.downloads_failed),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    DownloadStatus.PAUSED -> {
                        Text(
                            text = "Pausado · ${download.progressPercent}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            if (isCompleted) {
                IconButton(
                    onClick = onPlay,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("download_play_${download.animeSlug}_${download.episodeNumber}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.hero_watch_now),
                        tint = emerald
                    )
                }
            } else if (isFailed || download.status == DownloadStatus.PAUSED) {
                IconButton(
                    onClick = onRetry,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("download_retry_${download.animeSlug}_${download.episodeNumber}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.downloads_action_retry),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            IconButton(
                onClick = onRemove,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("download_delete_${download.animeSlug}_${download.episodeNumber}")
            ) {
                Icon(
                    imageVector = if (isActive) Icons.Rounded.Close else Icons.Rounded.DeleteOutline,
                    contentDescription = if (isActive) {
                        stringResource(R.string.downloads_action_cancel)
                    } else {
                        stringResource(R.string.downloads_action_delete)
                    },
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun formatDownloadBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(java.util.Locale.US, "%.2f GB", mb / 1024.0)
    } else if (mb >= 1.0) {
        String.format(java.util.Locale.US, "%.1f MB", mb)
    } else {
        "${(bytes / 1024L).coerceAtLeast(1L)} KB"
    }
}
