package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CloudflareBlockedException
import com.example.data.JkAnimeRepository
import com.example.model.AnimeDetail
import com.example.model.AnimeProvider
import com.example.model.AnimeSummary
import com.example.model.CustomAnimeCollection
import com.example.model.EpisodeItem
import com.example.model.EpisodePageRange
import com.example.model.OfflineEpisodeDownload
import com.example.model.WatchHistoryEntry
import com.example.model.WatchStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface AnimeDetailUiState {
    data object Loading : AnimeDetailUiState
    data class Success(
        val detail: AnimeDetail,
        val displayedEpisodes: List<EpisodeItem>,
        val selectedPage: Int,
        val isLoadingEpisodes: Boolean = false,
        val isLoadingMoreEpisodes: Boolean = false,
        val sortDescending: Boolean = false,
        val similarAnimes: List<AnimeSummary> = emptyList(),
        val isLoadingSimilar: Boolean = false,
        val isLoadingRelations: Boolean = false
    ) : AnimeDetailUiState
    data class Error(val message: String, val blockedUrl: String? = null) : AnimeDetailUiState
}

class AnimeDetailViewModel(
    private val repository: JkAnimeRepository,
    private val slug: String,
    private val provider: AnimeProvider = AnimeProvider.JKANIME
) : ViewModel() {

    private val _uiState = MutableStateFlow<AnimeDetailUiState>(AnimeDetailUiState.Loading)
    val uiState: StateFlow<AnimeDetailUiState> = _uiState.asStateFlow()

    val watchedEpisodes: StateFlow<Map<Int, WatchHistoryEntry>> =
        (repository.watchHistory ?: MutableStateFlow(emptyList()))
            .map { list ->
                list.filter { it.animeSlug == slug && it.providerId == provider.id }
                    .associateBy { it.episodeNumber }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val isFavorite: StateFlow<Boolean> =
        (repository.favorites ?: MutableStateFlow(emptyList()))
            .map { list ->
                list.any { it.animeSlug == slug && it.providerId == provider.id }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val favoriteStatus: StateFlow<WatchStatus?> =
        (repository.favorites ?: MutableStateFlow(emptyList()))
            .map { list ->
                list.firstOrNull { it.animeSlug == slug && it.providerId == provider.id }?.watchStatus
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val downloadsMap: StateFlow<Map<Int, OfflineEpisodeDownload>> =
        (repository.offlineDownloadManager?.downloadsFlow ?: flowOf(emptyList()))
            .map { list ->
                list.filter {
                    it.animeSlug.equals(slug, ignoreCase = true) &&
                        it.providerId.equals(provider.id, ignoreCase = true)
                }.associateBy { it.episodeNumber }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val animeCollectionKey: String = CustomAnimeCollection.buildAnimeKey(provider.id, slug)

    val isPremiereFollowed: StateFlow<Boolean> =
        (repository.userPreferences ?: flowOf(com.example.model.UserPreferences()))
            .map { prefs -> animeCollectionKey in prefs.followedPremiereAnimes }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val collections: StateFlow<List<CustomAnimeCollection>> =
        (repository.collections ?: flowOf(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _episodeQuery = MutableStateFlow("")
    val episodeQuery: StateFlow<String> = _episodeQuery.asStateFlow()

    private val cachedPages = mutableMapOf<Int, List<EpisodeItem>>()
    private val allEpisodesMap = LinkedHashMap<Int, EpisodeItem>()
    private var backgroundPagesJob: Job? = null
    private var similarAnimesJob: Job? = null
    private var relationsJob: Job? = null

    init {
        loadDetail()
    }

    fun updateEpisodeQuery(query: String) {
        _episodeQuery.value = query.filter { it.isDigit() }
    }

    fun toggleFavorite() {
        val current = _uiState.value as? AnimeDetailUiState.Success ?: return
        viewModelScope.launch {
            repository.toggleFavorite(current.detail)
        }
    }

    fun updateWatchStatus(status: WatchStatus) {
        val current = _uiState.value as? AnimeDetailUiState.Success ?: return
        viewModelScope.launch {
            if (!isFavorite.value) {
                repository.toggleFavorite(current.detail)
            }
            repository.updateFavoriteStatus(slug, provider.id, status)
        }
    }

    fun onGenreSelected(genre: String) {
        repository.requestExploreGenre(provider, genre)
    }

    fun loadDetail() {
        backgroundPagesJob?.cancel()
        similarAnimesJob?.cancel()
        relationsJob?.cancel()
        cachedPages.clear()
        allEpisodesMap.clear()
        viewModelScope.launch {
            _uiState.value = AnimeDetailUiState.Loading
            repository.getAnimeDetail(slug, provider)
                .onSuccess { detail ->
                    detail.episodes.forEach { ep ->
                        allEpisodesMap[ep.number] = ep
                    }
                    if (detail.episodes.isNotEmpty()) {
                        detail.episodes.groupBy { ((it.number - 1).coerceAtLeast(0) / 12) + 1 }
                            .forEach { (p, list) -> cachedPages[p] = list.sortedBy { it.number } }
                    }
                    val allSorted = allEpisodesMap.values.sortedBy { it.number }
                    val showAllByDefault = detail.pageRanges.size <= 25
                    val initialSelectedPage = if (showAllByDefault) 0 else (detail.pageRanges.firstOrNull()?.page ?: 1)
                    val initialDisplayed = if (initialSelectedPage == 0) {
                        allSorted
                    } else {
                        cachedPages[initialSelectedPage] ?: allSorted
                    }

                    _uiState.value = AnimeDetailUiState.Success(
                        detail = detail,
                        displayedEpisodes = initialDisplayed,
                        selectedPage = initialSelectedPage,
                        isLoadingSimilar = true,
                        isLoadingRelations = true
                    )

                    if (detail.animeId.isNotBlank()) {
                        startBackgroundEpisodePaging(detail)
                    }
                    loadRelatedChronology(detail)
                    loadSimilarAnimes(detail)
                }
                .onFailure { err ->
                    _uiState.value = AnimeDetailUiState.Error(
                        message = err.localizedMessage ?: "No se pudieron obtener los detalles del anime",
                        blockedUrl = (err as? CloudflareBlockedException)?.targetUrl
                    )
                }
        }
    }

    private fun loadRelatedChronology(detail: AnimeDetail) {
        relationsJob?.cancel()
        relationsJob = viewModelScope.launch {
            val relations = runCatching { repository.getRelatedChronology(detail) }
                .getOrDefault(detail.relations)
            _uiState.update { state ->
                (state as? AnimeDetailUiState.Success)?.copy(
                    detail = state.detail.copy(relations = relations),
                    isLoadingRelations = false
                ) ?: state
            }
        }
    }

    private fun loadSimilarAnimes(detail: AnimeDetail) {
        similarAnimesJob?.cancel()
        similarAnimesJob = viewModelScope.launch {
            val similar = runCatching { repository.getSimilarAnimes(detail) }
                .getOrDefault(emptyList())
            _uiState.update { state ->
                (state as? AnimeDetailUiState.Success)?.copy(
                    similarAnimes = similar,
                    isLoadingSimilar = false
                ) ?: state
            }
        }
    }

    private fun startBackgroundEpisodePaging(detail: AnimeDetail) {
        val knownMaxPage = detail.pageRanges.maxOfOrNull { it.page } ?: 1
        val needsProbe = knownMaxPage == 1 && detail.episodes.size >= 12
        if (knownMaxPage <= 1 && !needsProbe) return

        backgroundPagesJob = viewModelScope.launch {
            _uiState.update { state ->
                (state as? AnimeDetailUiState.Success)?.copy(isLoadingMoreEpisodes = true) ?: state
            }

            var pendingBatchCount = 0
            var lastKnownMax: Int? = knownMaxPage
            var lastMergedPage = 1

            if (knownMaxPage > 1) {
                val autoPages = if (knownMaxPage <= 25) {
                    (1..knownMaxPage).toList()
                } else {
                    listOf(1, 2, knownMaxPage)
                }
                for (page in autoPages) {
                    val cachedPage = cachedPages[page]
                    val alreadyHasThumbnails = cachedPage != null &&
                        cachedPage.size == 12 &&
                        cachedPage.any { it.thumbnailUrl.isNotBlank() }
                    if (alreadyHasThumbnails) continue
                    val res = repository.fetchEpisodesPageResult(slug, detail.animeId, page).getOrNull() ?: continue
                    if (res.episodes.isEmpty()) continue
                    lastMergedPage = page
                    lastKnownMax = res.lastPage ?: lastKnownMax
                    pendingBatchCount++
                    val shouldEmit = pendingBatchCount >= 4
                    mergeFetchedPage(page, res.episodes, knownMaxPage = res.lastPage, emitUiUpdate = shouldEmit)
                    if (shouldEmit) pendingBatchCount = 0
                }
            } else {
                // Unknown last_page: probe 2, 3, ... until an empty/short/duplicate page is reached
                var page = 2
                while (page <= 25) {
                    val res = repository.fetchEpisodesPageResult(slug, detail.animeId, page).getOrNull() ?: break
                    val newOnes = res.episodes.filter { !allEpisodesMap.containsKey(it.number) }
                    if (newOnes.isEmpty()) break
                    lastMergedPage = page
                    lastKnownMax = res.lastPage ?: lastKnownMax
                    pendingBatchCount++
                    val shouldEmit = pendingBatchCount >= 4 || res.episodes.size < 12
                    mergeFetchedPage(page, res.episodes, knownMaxPage = res.lastPage, emitUiUpdate = shouldEmit)
                    if (shouldEmit) pendingBatchCount = 0
                    if (res.episodes.size < 12) break
                    page++
                }
            }

            if (pendingBatchCount > 0) {
                emitMergedEpisodesState(lastMergedPage, lastKnownMax, isLoadingMore = false)
            } else {
                _uiState.update { state ->
                    (state as? AnimeDetailUiState.Success)?.copy(isLoadingMoreEpisodes = false) ?: state
                }
            }
        }
    }

    private fun mergeFetchedPage(
        page: Int,
        episodes: List<EpisodeItem>,
        knownMaxPage: Int? = null,
        emitUiUpdate: Boolean = true
    ) {
        val sortedPage = episodes.sortedBy { it.number }
        cachedPages[page] = sortedPage
        episodes.forEach { ep ->
            val prev = allEpisodesMap[ep.number]
            allEpisodesMap[ep.number] = if (prev == null || ep.thumbnailUrl.isNotBlank()) ep else prev
        }
        if (emitUiUpdate) {
            emitMergedEpisodesState(page, knownMaxPage, isLoadingMore = null)
        }
    }

    private fun emitMergedEpisodesState(
        page: Int,
        knownMaxPage: Int?,
        isLoadingMore: Boolean?
    ) {
        val pageEpisodes = cachedPages[page].orEmpty()
        val allSorted = allEpisodesMap.values.sortedBy { it.number }
        _uiState.update { state ->
            val current = state as? AnimeDetailUiState.Success ?: return@update state
            val updatedRanges = ensureRangeExists(
                current.detail.pageRanges,
                maxOf(page, knownMaxPage ?: page),
                page,
                pageEpisodes
            )
            val updatedDetail = current.detail.copy(
                episodes = allSorted,
                pageRanges = updatedRanges
            )
            val rawList = if (current.selectedPage == 0) {
                allSorted
            } else {
                cachedPages[current.selectedPage] ?: current.displayedEpisodes
            }
            val sortedDisplayed = if (current.sortDescending) {
                rawList.sortedByDescending { it.number }
            } else {
                rawList.sortedBy { it.number }
            }
            current.copy(
                detail = updatedDetail,
                displayedEpisodes = sortedDisplayed,
                isLoadingMoreEpisodes = isLoadingMore ?: current.isLoadingMoreEpisodes
            )
        }
    }

    private fun ensureRangeExists(
        existing: List<EpisodePageRange>,
        totalPages: Int,
        page: Int,
        pageEpisodes: List<EpisodeItem>
    ): List<EpisodePageRange> {
        val map = existing.associateBy { it.page }.toMutableMap()
        if (pageEpisodes.isNotEmpty() && !map.containsKey(page)) {
            map[page] = EpisodePageRange(
                page = page,
                label = "${pageEpisodes.first().number} - ${pageEpisodes.last().number}"
            )
        }
        for (p in 1..totalPages) {
            if (!map.containsKey(p)) {
                map[p] = EpisodePageRange(
                    page = p,
                    label = "${(p - 1) * 12 + 1} - ${p * 12}"
                )
            }
        }
        return map.values.sortedBy { it.page }
    }

    fun selectEpisodePage(page: Int) {
        val current = _uiState.value as? AnimeDetailUiState.Success ?: return
        if (page == 0) {
            val all = allEpisodesMap.values.let { list ->
                if (current.sortDescending) list.sortedByDescending { it.number } else list.sortedBy { it.number }
            }
            _uiState.value = current.copy(displayedEpisodes = all, selectedPage = 0, isLoadingEpisodes = false)
            return
        }
        if (current.selectedPage == page && cachedPages.containsKey(page)) return

        val cached = cachedPages[page]
        if (cached != null) {
            _uiState.update {
                val sorted = if (current.sortDescending) cached.sortedByDescending { e -> e.number } else cached.sortedBy { e -> e.number }
                current.copy(displayedEpisodes = sorted, selectedPage = page, isLoadingEpisodes = false)
            }
            return
        }

        viewModelScope.launch {
            _uiState.value = current.copy(selectedPage = page, isLoadingEpisodes = true)
            repository.fetchEpisodesPageResult(slug, current.detail.animeId, page)
                .onSuccess { res ->
                    cachedPages[page] = res.episodes
                    res.episodes.forEach { ep ->
                        val prev = allEpisodesMap[ep.number]
                        allEpisodesMap[ep.number] = if (prev == null || ep.thumbnailUrl.isNotBlank()) ep else prev
                    }
                    val latest = _uiState.value as? AnimeDetailUiState.Success ?: return@onSuccess
                    val sorted = if (latest.sortDescending) res.episodes.sortedByDescending { it.number } else res.episodes.sortedBy { it.number }
                    _uiState.value = latest.copy(
                        displayedEpisodes = sorted,
                        selectedPage = page,
                        isLoadingEpisodes = false
                    )
                }
                .onFailure {
                    val latest = _uiState.value as? AnimeDetailUiState.Success ?: return@onFailure
                    _uiState.value = latest.copy(isLoadingEpisodes = false)
                }
        }
    }

    fun toggleSortOrder() {
        val current = _uiState.value as? AnimeDetailUiState.Success ?: return
        val nextDesc = !current.sortDescending
        val sorted = if (nextDesc) {
            current.displayedEpisodes.sortedByDescending { it.number }
        } else {
            current.displayedEpisodes.sortedBy { it.number }
        }
        _uiState.value = current.copy(displayedEpisodes = sorted, sortDescending = nextDesc)
    }

    fun downloadEpisode(episodeNumber: Int, episodeUrl: String) {
        val current = _uiState.value as? AnimeDetailUiState.Success ?: return
        repository.offlineDownloadManager?.enqueueDownload(
            animeSlug = current.detail.slug,
            animeTitle = current.detail.title,
            coverUrl = current.detail.coverUrl,
            episodeNumber = episodeNumber,
            episodeUrl = episodeUrl,
            provider = provider
        )
    }

    fun downloadEpisodeBatch(episodes: List<EpisodeItem>) {
        val current = _uiState.value as? AnimeDetailUiState.Success ?: return
        val existingCompleted = downloadsMap.value
            .filterValues { it.status == com.example.model.DownloadStatus.COMPLETED }
            .keys
        val pending = episodes.filter { it.number !in existingCompleted }
        if (pending.isEmpty()) return
        repository.offlineDownloadManager?.enqueueBatchDownloads(
            animeSlug = current.detail.slug,
            animeTitle = current.detail.title,
            coverUrl = current.detail.coverUrl,
            episodes = pending,
            provider = provider
        )
    }

    fun togglePremiereFollow() {
        viewModelScope.launch {
            repository.togglePremiereFollow(provider.id, slug)
        }
    }

    fun createCollectionAndAssign(name: String) {
        viewModelScope.launch {
            val created = repository.createCollection(name) ?: return@launch
            if (animeCollectionKey !in created.animeKeys) {
                repository.toggleAnimeInCollection(created.id, provider.id, slug)
            }
        }
    }

    fun toggleCollectionMembership(collectionId: String) {
        viewModelScope.launch {
            repository.toggleAnimeInCollection(collectionId, provider.id, slug)
        }
    }

    fun retryDownload(downloadId: String) {
        repository.offlineDownloadManager?.retryDownload(downloadId)
    }

    fun removeDownload(downloadId: String) {
        repository.offlineDownloadManager?.removeDownload(downloadId)
    }
}
