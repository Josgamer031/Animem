package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AnimeProvider
import com.example.model.GlobalAudioFilter
import com.example.model.GlobalSearchItem
import androidx.compose.foundation.shape.CutCornerShape
import com.example.ui.components.AnimeAudioModeSwitcher
import com.example.ui.components.AnimeJpEyebrow
import com.example.ui.components.AnimePosterCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.ExploreLoadingSkeleton
import com.example.ui.components.LocalAppWallpaperConfig
import com.example.ui.components.ProviderMenuButton
import com.example.ui.components.StaggeredReveal
import com.example.ui.components.animeAtmosphericHeader
import com.example.ui.components.kitsuneSharedPoster
import com.example.ui.components.posterSharedKey
import com.example.ui.components.tvFocusHighlight
import com.example.ui.viewmodel.ExploreViewModel

private val STATUS_OPTIONS = listOf(
    "emision" to "En emisión",
    "finalizado" to "Finalizado",
    "estreno" to "Por estrenar"
)

private val TYPE_OPTIONS = listOf(
    "animes" to "Anime",
    "peliculas" to "Película",
    "ovas" to "OVA"
)

private val GENRE_OPTIONS = listOf(
    "accion" to "Acción",
    "aventura" to "Aventura",
    "comedia" to "Comedia",
    "drama" to "Drama",
    "fantasia" to "Fantasía",
    "romance" to "Romance",
    "sci-fi" to "Ciencia Ficción",
    "seinen" to "Seinen",
    "shounen" to "Shounen",
    "isekai" to "Isekai",
    "sobrenatural" to "Sobrenatural",
    "misterio" to "Misterio",
    "deportes" to "Deportes",
    "escolar" to "Escolar"
)

@Composable
fun ExploreScreen(
    viewModel: ExploreViewModel,
    onOpenAnime: (slug: String, providerId: String) -> Unit,
    onUnlockCloudflare: (targetUrl: String, onUnlocked: () -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val scrollToTopSeq by viewModel.scrollToTopSeq.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    val haptics = LocalHapticFeedback.current
    var filtersExpanded by rememberSaveable { mutableStateOf(true) }
    var pendingAudioChoiceItem by remember { mutableStateOf<GlobalSearchItem?>(null) }

    LaunchedEffect(state.isGlobalSearch) {
        if (state.isGlobalSearch) {
            filtersExpanded = false
        }
    }

    pendingAudioChoiceItem?.let { picked ->
        AudioVersionPickerDialog(
            item = picked,
            onPickDubbed = {
                val target = picked.latAnime
                pendingAudioChoiceItem = null
                if (target != null) {
                    onOpenAnime(target.slug, AnimeProvider.LATANIME.id)
                }
            },
            onPickSubbed = {
                val target = picked.jkAnime
                pendingAudioChoiceItem = null
                if (target != null) {
                    onOpenAnime(target.slug, AnimeProvider.JKANIME.id)
                }
            },
            onDismiss = { pendingAudioChoiceItem = null }
        )
    }

    val activeFilterCount = listOf(
        state.filter.status,
        state.filter.type,
        state.filter.genre
    ).count { it.isNotBlank() }

    val hasActiveFilters = activeFilterCount > 0 || state.filter.query.isNotBlank()
    val visibleGlobalItems = state.visibleGlobalItems
    val currentListSize = if (state.isGlobalSearch) visibleGlobalItems.size else state.items.size
    val currentContentKey = if (state.isGlobalSearch) {
        ExploreViewModel.GLOBAL_SCROLL_KEY
    } else {
        state.filter.provider.id
    }

    val wallpaperEnabled = LocalAppWallpaperConfig.current.isEnabled

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(if (wallpaperEnabled) Color.Transparent else MaterialTheme.colorScheme.background)
    ) {
        val isWide = maxWidth >= 600.dp
        val isCompactLandscape = isWide && maxHeight < 520.dp
        val horizontalPadding = if (isWide) 24.dp else 16.dp
        val gridMinSize = when {
            maxWidth >= 900.dp -> 168.dp
            isWide -> 152.dp
            else -> 136.dp
        }
        val gridSpacing = if (isWide) 16.dp else 12.dp
        val gridVerticalSpacing = if (isWide) 16.dp else 14.dp

        Column(modifier = Modifier.fillMaxSize()) {
            // Anime Atmospheric Search Header
            val isDubbedProvider = state.filter.provider == AnimeProvider.LATANIME
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animeAtmosphericHeader(
                        primaryAccent = if (isDubbedProvider && !state.isGlobalSearch) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        secondaryAccent = if (isDubbedProvider && !state.isGlobalSearch) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.secondary
                        },
                        baseColor = if (wallpaperEnabled) Color.Transparent else MaterialTheme.colorScheme.background
                    )
                    .padding(
                        horizontal = horizontalPadding,
                        vertical = if (isCompactLandscape) 8.dp else 12.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) 8.dp else 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (!isCompactLandscape) {
                            AnimeJpEyebrow(
                                jpText = "探索 · CATÁLOGO",
                                accentColor = if (isDubbedProvider && !state.isGlobalSearch) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                        Text(
                            text = stringResource(R.string.nav_explore),
                            style = if (isCompactLandscape) {
                                MaterialTheme.typography.titleLarge
                            } else {
                                MaterialTheme.typography.headlineMedium
                            },
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        if (!isCompactLandscape) {
                            Text(
                                text = when {
                                    state.isGlobalSearch -> stringResource(R.string.explore_global_badge)
                                    isDubbedProvider -> stringResource(R.string.explore_catalog_dubbed)
                                    else -> stringResource(R.string.explore_catalog_subbed)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = when {
                                    state.isGlobalSearch -> MaterialTheme.colorScheme.primary
                                    isDubbedProvider -> MaterialTheme.colorScheme.secondary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isWide && !state.isGlobalSearch) {
                            AnimeAudioModeSwitcher(
                                selectedProvider = state.filter.provider,
                                onSelectProvider = viewModel::selectProvider,
                                tagPrefix = "explore_provider",
                                modifier = Modifier.width(240.dp)
                            )
                        }

                        Surface(
                            onClick = { filtersExpanded = !filtersExpanded },
                            shape = CutCornerShape(topStart = 10.dp, topEnd = 4.dp, bottomEnd = 10.dp, bottomStart = 4.dp),
                            color = if (activeFilterCount > 0) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                            } else {
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (activeFilterCount > 0) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline
                                }
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("explore_toggle_filters")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = "Filtros",
                                    tint = if (activeFilterCount > 0) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (activeFilterCount > 0) "Filtros ($activeFilterCount)" else "Filtros",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (activeFilterCount > 0) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                Icon(
                                    imageVector = if (filtersExpanded) {
                                        Icons.Rounded.KeyboardArrowUp
                                    } else {
                                        Icons.Rounded.KeyboardArrowDown
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        ProviderMenuButton(
                            selectedProvider = state.filter.provider,
                            onSelectProvider = viewModel::selectProvider,
                            testTag = "explore_provider_menu_button"
                        )
                    }
                }

                if (!isWide && !state.isGlobalSearch) {
                    AnimeAudioModeSwitcher(
                        selectedProvider = state.filter.provider,
                        onSelectProvider = viewModel::selectProvider,
                        tagPrefix = "explore_provider"
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = state.filter.query,
                        onValueChange = viewModel::updateQuery,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.explore_global_search_placeholder),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        trailingIcon = {
                            if (state.filter.query.isNotBlank()) {
                                IconButton(
                                    onClick = {
                                        viewModel.updateQuery("")
                                        viewModel.submitSearch()
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Clear,
                                        contentDescription = "Limpiar búsqueda"
                                    )
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                focusManager.clearFocus()
                                viewModel.submitSearch()
                            }
                        ),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .onPreviewKeyEvent { keyEvent ->
                                if (keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.DirectionDown) {
                                    focusManager.moveFocus(FocusDirection.Down)
                                    true
                                } else {
                                    false
                                }
                            }
                            .testTag("explore_search_input")
                    )

                    Button(
                        onClick = {
                            focusManager.clearFocus()
                            viewModel.submitSearch()
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("explore_search_button")
                    ) {
                        Text(
                            text = stringResource(R.string.cd_search),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Global search Doblado / Subtitulado buttons (tap active button again to show both)
                AnimatedVisibility(
                    visible = state.isGlobalSearch,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    val dubCount = state.globalItems.count { it.hasDub }
                    val subCount = state.globalItems.count { it.hasSub }
                    val chipShape = CutCornerShape(topStart = 10.dp, topEnd = 4.dp, bottomEnd = 10.dp, bottomStart = 4.dp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val dubSelected = state.audioFilter == GlobalAudioFilter.DUBBED
                        Surface(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.setGlobalAudioFilter(
                                    if (dubSelected) GlobalAudioFilter.ALL else GlobalAudioFilter.DUBBED
                                )
                            },
                            shape = chipShape,
                            color = if (dubSelected) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                            },
                            border = BorderStroke(
                                width = if (dubSelected) 1.5.dp else 1.dp,
                                color = if (dubSelected) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("explore_audio_filter_dubbed")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Translate,
                                    contentDescription = null,
                                    tint = if (dubSelected) {
                                        MaterialTheme.colorScheme.onSecondary
                                    } else {
                                        MaterialTheme.colorScheme.secondary
                                    },
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (!state.isLoading) {
                                        "${stringResource(R.string.audio_badge_dubbed)} ($dubCount)"
                                    } else {
                                        stringResource(R.string.audio_badge_dubbed)
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (dubSelected) FontWeight.ExtraBold else FontWeight.Bold,
                                    color = if (dubSelected) {
                                        MaterialTheme.colorScheme.onSecondary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        val subSelected = state.audioFilter == GlobalAudioFilter.SUBBED
                        Surface(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.setGlobalAudioFilter(
                                    if (subSelected) GlobalAudioFilter.ALL else GlobalAudioFilter.SUBBED
                                )
                            },
                            shape = chipShape,
                            color = if (subSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                            },
                            border = BorderStroke(
                                width = if (subSelected) 1.5.dp else 1.dp,
                                color = if (subSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("explore_audio_filter_subbed")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Subtitles,
                                    contentDescription = null,
                                    tint = if (subSelected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (!state.isLoading) {
                                        "${stringResource(R.string.audio_badge_subbed)} ($subCount)"
                                    } else {
                                        stringResource(R.string.audio_badge_subbed)
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (subSelected) FontWeight.ExtraBold else FontWeight.Bold,
                                    color = if (subSelected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Recent Search History Chips
                AnimatedVisibility(
                    visible = recentSearches.isNotEmpty() && state.filter.query.isBlank(),
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.explore_recent_searches),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = viewModel::clearRecentSearches,
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    text = "Limpiar",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(recentSearches, key = { it }) { term ->
                                InputChip(
                                    selected = false,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        focusManager.clearFocus()
                                        viewModel.applyRecentSearch(term)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.History,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = { viewModel.removeRecentSearch(term) },
                                            modifier = Modifier.size(20.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Quitar búsqueda",
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = term,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = InputChipDefaults.inputChipColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    modifier = Modifier.testTag("recent_search_chip_$term")
                                )
                            }
                        }
                    }
                }
            }

            // Structured Filter Panel
            AnimatedVisibility(
                visible = filtersExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPadding)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ESTADO Y FORMATO",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (hasActiveFilters) {
                                TextButton(
                                    onClick = viewModel::clearAllFilters,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("explore_clear_filters")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Clear,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.clear_filters),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }

                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(STATUS_OPTIONS) { (key, label) ->
                                val selected = state.filter.status == key
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.selectStatus(key) },
                                    label = {
                                        Text(
                                            text = label,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier.testTag("filter_status_$key")
                                )
                            }
                            items(TYPE_OPTIONS) { (key, label) ->
                                val selected = state.filter.type == key
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.selectType(key) },
                                    label = {
                                        Text(
                                            text = label,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                                    ),
                                    modifier = Modifier.testTag("filter_type_$key")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "GÉNEROS",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        val activeGenreSlug = state.filter.genre.trim()
                        val customGenreOption = remember(activeGenreSlug) {
                            if (activeGenreSlug.isNotBlank() && GENRE_OPTIONS.none { it.first == activeGenreSlug }) {
                                val formatted = activeGenreSlug
                                    .split("-")
                                    .filter { it.isNotBlank() }
                                    .joinToString(" ") { part ->
                                        part.replaceFirstChar { ch -> ch.uppercaseChar() }
                                    }
                                activeGenreSlug to formatted
                            } else {
                                null
                            }
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (customGenreOption != null) {
                                item(key = "custom_genre_${customGenreOption.first}") {
                                    FilterChip(
                                        selected = true,
                                        onClick = { viewModel.selectGenre(customGenreOption.first) },
                                        label = {
                                            Text(
                                                text = customGenreOption.second,
                                                fontWeight = FontWeight.Bold
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f),
                                            selectedLabelColor = MaterialTheme.colorScheme.tertiary
                                        ),
                                        modifier = Modifier.testTag("filter_genre_${customGenreOption.first}")
                                    )
                                }
                            }
                            items(GENRE_OPTIONS) { (key, label) ->
                                val selected = state.filter.genre == key
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.selectGenre(key) },
                                    label = {
                                        Text(
                                            text = label,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f),
                                        selectedLabelColor = MaterialTheme.colorScheme.tertiary
                                    ),
                                    modifier = Modifier.testTag("filter_genre_$key")
                                )
                            }
                        }
                    }
                }
            }

            // Results Summary Bar
            if (!state.isLoading && currentListSize > 0) {
                val activeSummary = if (state.isGlobalSearch) {
                    if (state.audioFilter == GlobalAudioFilter.ALL) {
                        "JKAnime + Latanime"
                    } else {
                        state.audioFilter.label
                    }
                } else {
                    buildList {
                        STATUS_OPTIONS.firstOrNull { it.first == state.filter.status }?.second?.let(::add)
                        TYPE_OPTIONS.firstOrNull { it.first == state.filter.type }?.second?.let(::add)
                        if (state.filter.genre.isNotBlank()) {
                            val label = GENRE_OPTIONS.firstOrNull { it.first == state.filter.genre }?.second
                                ?: state.filter.genre.split("-").filter { it.isNotBlank() }
                                    .joinToString(" ") { p -> p.replaceFirstChar { it.uppercaseChar() } }
                            add(label)
                        }
                    }.joinToString(" · ")
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = horizontalPadding, end = horizontalPadding, top = 10.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (state.isGlobalSearch) {
                            "$currentListSize resultados globales"
                        } else {
                            "$currentListSize títulos encontrados"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (activeSummary.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = activeSummary,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(6.dp))
            }

            // Results Grid / States with animated transition
            AnimatedContent(
                targetState = currentContentKey,
                transitionSpec = {
                    val forward = targetState >= initialState
                    (slideInHorizontally(tween(240)) { if (forward) it / 8 else -it / 8 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(180)) { if (forward) -it / 10 else it / 10 } + fadeOut(tween(180)))
                },
                label = "explore_provider_transition",
                modifier = Modifier.fillMaxSize()
            ) { contentKey ->
                val savedScroll = remember(contentKey) { viewModel.getScrollPosition(contentKey) }
                val gridState = remember(contentKey) {
                    LazyGridState(
                        firstVisibleItemIndex = savedScroll.first,
                        firstVisibleItemScrollOffset = savedScroll.second
                    )
                }
                val isKeyActive = contentKey == currentContentKey
                val canSaveScroll = isKeyActive && !state.isLoading && currentListSize > 0

                LaunchedEffect(scrollToTopSeq, state.isLoading, isKeyActive) {
                    if (isKeyActive && viewModel.hasPendingScrollToTop(scrollToTopSeq)) {
                        gridState.scrollToItem(0, 0)
                        if (!state.isLoading) {
                            viewModel.markScrollToTopConsumed(scrollToTopSeq)
                        }
                    }
                }

                LaunchedEffect(gridState, contentKey, canSaveScroll) {
                    if (!canSaveScroll) return@LaunchedEffect
                    snapshotFlow {
                        gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
                    }.collect { (idx, off) ->
                        if (!viewModel.hasPendingScrollToTop(scrollToTopSeq)) {
                            viewModel.saveScrollPosition(contentKey, idx, off)
                        }
                    }
                }

                when {
                    state.isLoading && currentListSize == 0 -> {
                        ExploreLoadingSkeleton()
                    }
                    state.errorMessage != null && currentListSize == 0 -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            ErrorStateView(
                                message = state.errorMessage.orEmpty(),
                                onRetry = { viewModel.searchOrFilter(resetPage = true) },
                                onUnlockCloudflare = state.blockedUrl?.let { blocked ->
                                    {
                                        onUnlockCloudflare(blocked) {
                                            viewModel.searchOrFilter(resetPage = true)
                                        }
                                    }
                                }
                            )
                        }
                    }
                    currentListSize == 0 -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                EmptyStateView(
                                    title = stringResource(R.string.empty_search_title),
                                    subtitle = stringResource(R.string.empty_search_subtitle)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (hasActiveFilters) {
                                        OutlinedButton(
                                            onClick = viewModel::clearAllFilters,
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text(text = stringResource(R.string.clear_filters))
                                        }
                                    }
                                    Button(
                                        onClick = { viewModel.searchOrFilter(resetPage = true) },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("explore_empty_retry_button")
                                    ) {
                                        Text(text = stringResource(R.string.retry))
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Adaptive(gridMinSize),
                            contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(gridSpacing),
                            verticalArrangement = Arrangement.spacedBy(gridVerticalSpacing),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (state.isGlobalSearch) {
                                itemsIndexed(
                                    items = visibleGlobalItems,
                                    key = { _, item -> "global_${item.id}" }
                                ) { index, item ->
                                    StaggeredReveal(index = index, maxStaggerItems = 8) {
                                        GlobalSearchAnimeCard(
                                            item = item,
                                            onClick = {
                                                when {
                                                    item.hasBoth -> pendingAudioChoiceItem = item
                                                    item.latAnime != null -> onOpenAnime(
                                                        item.latAnime.slug,
                                                        AnimeProvider.LATANIME.id
                                                    )
                                                    item.jkAnime != null -> onOpenAnime(
                                                        item.jkAnime.slug,
                                                        AnimeProvider.JKANIME.id
                                                    )
                                                }
                                            },
                                            modifier = Modifier.animateItem(),
                                            testTag = "global_card_${item.primarySummary.slug}"
                                        )
                                    }
                                }
                            } else {
                                itemsIndexed(
                                    items = state.items,
                                    key = { _, anime -> "${anime.provider.id}_${anime.slug}" }
                                ) { index, anime ->
                                    StaggeredReveal(index = index, maxStaggerItems = 8) {
                                        AnimePosterCard(
                                            title = anime.title,
                                            coverUrl = anime.coverUrl,
                                            badge = anime.type.ifBlank { anime.status.ifBlank { anime.provider.badgeText } },
                                            subtitle = anime.episodeBadge.ifBlank { anime.status.ifBlank { anime.provider.shortLabel } },
                                            sharedElementKey = posterSharedKey(anime.provider.id, anime.slug),
                                            onClick = { onOpenAnime(anime.slug, anime.provider.id) },
                                            modifier = Modifier.animateItem(),
                                            testTag = "explore_card_${anime.slug}"
                                        )
                                    }
                                }
                            }

                            if (state.hasNextPage) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (state.isLoadingMore) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(32.dp),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        } else {
                                            OutlinedButton(
                                                onClick = { viewModel.loadNextPage() },
                                                modifier = Modifier
                                                    .height(48.dp)
                                                    .testTag("explore_load_more")
                                            ) {
                                                Text(text = stringResource(R.string.load_more))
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
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalSharedTransitionApi::class)
@Composable
private fun GlobalSearchAnimeCard(
    item: GlobalSearchItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    val primary = item.primarySummary
    val sharedKey = posterSharedKey(primary.provider.id, primary.slug)
    val badgeText = item.type.ifBlank { item.status }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .tvFocusHighlight(shape = MaterialTheme.shapes.medium)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .let { if (testTag.isNotEmpty()) it.testTag(testTag) else it }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.70f)
                .kitsuneSharedPoster(sharedKey)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
        ) {
            AsyncImage(
                model = item.coverUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xD90A0C12))
                        )
                    )
            )
            if (badgeText.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            if (item.episodeBadge.isNotBlank()) {
                Text(
                    text = item.episodeBadge,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(7.dp))

        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(6.dp))

        // Availability Badges explicitly shown below the card title
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (item.hasDub) {
                Surface(
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.testTag("badge_dub_${item.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = stringResource(R.string.audio_badge_dubbed),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1
                        )
                    }
                }
            }
            if (item.hasSub) {
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.testTag("badge_sub_${item.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Subtitles,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = stringResource(R.string.audio_badge_subbed),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioVersionPickerDialog(
    item: GlobalSearchItem,
    onPickDubbed: () -> Unit,
    onPickSubbed: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (item.coverUrl.isNotBlank()) {
                    AsyncImage(
                        model = item.coverUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 48.dp, height = 66.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.audio_picker_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.audio_picker_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    onClick = onPickDubbed,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .testTag("audio_picker_dub")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondary,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Translate,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondary
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.audio_picker_dubbed_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.audio_picker_dubbed_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                Surface(
                    onClick = onPickSubbed,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .testTag("audio_picker_sub")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Subtitles,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.audio_picker_subbed_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.audio_picker_subbed_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("audio_picker_cancel")
            ) {
                Text(text = stringResource(R.string.comments_cancel))
            }
        }
    )
}
