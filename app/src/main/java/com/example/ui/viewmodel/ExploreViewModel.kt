package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CloudflareBlockedException
import com.example.data.GlobalSearchMatcher
import com.example.data.JkAnimeRepository
import com.example.model.AnimeProvider
import com.example.model.AnimeSummary
import com.example.model.DirectoryFilter
import com.example.model.GlobalAudioFilter
import com.example.model.GlobalSearchItem
import com.example.model.UserPreferences
import com.example.model.UserProfile
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExploreUiState(
    val filter: DirectoryFilter = DirectoryFilter(),
    val items: List<AnimeSummary> = emptyList(),
    val isGlobalSearch: Boolean = false,
    val globalItems: List<GlobalSearchItem> = emptyList(),
    val audioFilter: GlobalAudioFilter = GlobalAudioFilter.ALL,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasNextPage: Boolean = false,
    val jkHasNextPage: Boolean = false,
    val latHasNextPage: Boolean = false,
    val errorMessage: String? = null,
    val blockedUrl: String? = null
) {
    val visibleGlobalItems: List<GlobalSearchItem>
        get() = when (audioFilter) {
            GlobalAudioFilter.ALL -> globalItems
            GlobalAudioFilter.DUBBED -> globalItems.filter { it.hasDub }
            GlobalAudioFilter.SUBBED -> globalItems.filter { it.hasSub }
        }
}

class ExploreViewModel(private val repository: JkAnimeRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ExploreUiState(
            filter = DirectoryFilter(provider = repository.selectedProvider.value),
            isLoading = true
        )
    )
    val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()

    val recentSearches: StateFlow<List<String>> =
        combine(
            repository.activeProfile ?: MutableStateFlow(UserProfile("default", "Otaku", "kitsune")),
            repository.userPreferences ?: MutableStateFlow(UserPreferences())
        ) { profile, prefs ->
            prefs.recentSearchesForProfile(profile.id)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val scrollPositionsByKey = mutableMapOf<String, Pair<Int, Int>>()
    private val _scrollToTopSeq = MutableStateFlow(0)
    val scrollToTopSeq: StateFlow<Int> = _scrollToTopSeq.asStateFlow()
    private var lastConsumedScrollToTopSeq = 0

    private val accumulatedGlobalJk = mutableListOf<AnimeSummary>()
    private val accumulatedGlobalLat = mutableListOf<AnimeSummary>()

    private var fetchJob: Job? = null
    private var lastObservedProvider: AnimeProvider? = null

    fun getScrollPosition(key: String): Pair<Int, Int> =
        scrollPositionsByKey[key] ?: (0 to 0)

    fun saveScrollPosition(key: String, index: Int, offset: Int) {
        scrollPositionsByKey[key] = index to offset
    }

    fun hasPendingScrollToTop(seq: Int): Boolean = seq > lastConsumedScrollToTopSeq

    fun markScrollToTopConsumed(seq: Int) {
        if (seq > lastConsumedScrollToTopSeq) {
            lastConsumedScrollToTopSeq = seq
        }
    }

    init {
        val initialPending = repository.pendingExploreFilter.value
        if (initialPending != null) {
            lastObservedProvider = initialPending.provider
        }
        viewModelScope.launch {
            repository.selectedProvider
                .collect { provider ->
                    val pending = repository.pendingExploreFilter.value
                    if (pending != null && pending.provider == provider) {
                        lastObservedProvider = provider
                        return@collect
                    }
                    if (lastObservedProvider == provider) {
                        return@collect
                    }
                    lastObservedProvider = provider
                    val activeQuery = _uiState.value.filter.query.trim()
                    if (activeQuery.isNotBlank() || _uiState.value.isGlobalSearch) {
                        _uiState.update {
                            it.copy(filter = it.filter.copy(provider = provider))
                        }
                        return@collect
                    }
                    _uiState.update {
                        it.copy(
                            filter = DirectoryFilter(provider = provider),
                            items = emptyList(),
                            isGlobalSearch = false,
                            globalItems = emptyList(),
                            hasNextPage = false,
                            jkHasNextPage = false,
                            latHasNextPage = false,
                            errorMessage = null,
                            blockedUrl = null
                        )
                    }
                    searchOrFilter(resetPage = true)
                }
        }
        viewModelScope.launch {
            repository.pendingExploreFilter.collect { pending ->
                if (pending != null) {
                    val hasPendingQuery = pending.query.trim().isNotBlank()
                    lastObservedProvider = pending.provider
                    accumulatedGlobalJk.clear()
                    accumulatedGlobalLat.clear()
                    _uiState.update {
                        it.copy(
                            filter = pending.copy(page = 1),
                            items = emptyList(),
                            isGlobalSearch = hasPendingQuery,
                            globalItems = emptyList(),
                            audioFilter = GlobalAudioFilter.ALL,
                            hasNextPage = false,
                            jkHasNextPage = false,
                            latHasNextPage = false,
                            errorMessage = null,
                            blockedUrl = null
                        )
                    }
                    repository.consumePendingExploreFilter()
                    searchOrFilter(resetPage = true)
                }
            }
        }
    }

    fun selectProvider(provider: AnimeProvider) {
        if (repository.selectedProvider.value == provider) return
        repository.setSelectedProvider(provider)
    }

    fun updateQuery(newQuery: String) {
        _uiState.update { it.copy(filter = it.filter.copy(query = newQuery)) }
    }

    fun setGlobalAudioFilter(audioFilter: GlobalAudioFilter) {
        if (_uiState.value.audioFilter == audioFilter) return
        _uiState.update { it.copy(audioFilter = audioFilter) }
        scrollPositionsByKey[GLOBAL_SCROLL_KEY] = 0 to 0
        _scrollToTopSeq.update { it + 1 }
    }

    fun submitSearch() {
        val q = _uiState.value.filter.query.trim()
        if (q.isNotBlank()) {
            viewModelScope.launch {
                repository.recordSearchQuery(q)
            }
        }
        searchOrFilter(resetPage = true)
    }

    fun applyRecentSearch(query: String) {
        _uiState.update {
            it.copy(
                filter = it.filter.copy(
                    query = query,
                    page = 1
                ),
                audioFilter = GlobalAudioFilter.ALL
            )
        }
        submitSearch()
    }

    fun removeRecentSearch(query: String) {
        viewModelScope.launch {
            repository.removeSearchQuery(query)
        }
    }

    fun clearRecentSearches() {
        viewModelScope.launch {
            repository.clearSearchQueries()
        }
    }

    fun selectStatus(status: String) {
        val next = if (_uiState.value.filter.status == status) "" else status
        _uiState.update {
            val isJk = it.filter.provider == AnimeProvider.JKANIME
            it.copy(
                filter = it.filter.copy(
                    status = next,
                    type = if (isJk && next.isNotBlank()) "" else it.filter.type,
                    genre = if (isJk && next.isNotBlank()) "" else it.filter.genre,
                    query = ""
                ),
                isGlobalSearch = false,
                globalItems = emptyList()
            )
        }
        searchOrFilter(resetPage = true)
    }

    fun selectType(type: String) {
        val next = if (_uiState.value.filter.type == type) "" else type
        _uiState.update {
            val isJk = it.filter.provider == AnimeProvider.JKANIME
            it.copy(
                filter = it.filter.copy(
                    type = next,
                    status = if (isJk && next.isNotBlank()) "" else it.filter.status,
                    genre = if (isJk && next.isNotBlank()) "" else it.filter.genre,
                    query = ""
                ),
                isGlobalSearch = false,
                globalItems = emptyList()
            )
        }
        searchOrFilter(resetPage = true)
    }

    fun selectGenre(genre: String) {
        val next = if (_uiState.value.filter.genre == genre) "" else genre
        _uiState.update {
            val isJk = it.filter.provider == AnimeProvider.JKANIME
            it.copy(
                filter = it.filter.copy(
                    genre = next,
                    query = "",
                    status = if (isJk && next.isNotBlank()) "" else it.filter.status,
                    type = if (isJk && next.isNotBlank()) "" else it.filter.type
                ),
                isGlobalSearch = false,
                globalItems = emptyList()
            )
        }
        searchOrFilter(resetPage = true)
    }

    fun clearAllFilters() {
        val currentProvider = _uiState.value.filter.provider
        accumulatedGlobalJk.clear()
        accumulatedGlobalLat.clear()
        _uiState.update {
            it.copy(
                filter = DirectoryFilter(provider = currentProvider),
                isGlobalSearch = false,
                globalItems = emptyList(),
                audioFilter = GlobalAudioFilter.ALL
            )
        }
        searchOrFilter(resetPage = true)
    }

    fun loadNextPage() {
        val current = _uiState.value
        if (current.isLoading || current.isLoadingMore || !current.hasNextPage) return
        _uiState.update { it.copy(filter = it.filter.copy(page = it.filter.page + 1)) }
        searchOrFilter(resetPage = false)
    }

    fun searchOrFilter(resetPage: Boolean = true) {
        fetchJob?.cancel()
        val targetFilter = if (resetPage) {
            _uiState.value.filter.copy(page = 1)
        } else {
            _uiState.value.filter
        }
        val cleanQuery = targetFilter.query.trim()
        val useGlobalSearch = cleanQuery.isNotBlank()

        if (resetPage) {
            val scrollKey = if (useGlobalSearch) GLOBAL_SCROLL_KEY else targetFilter.provider.id
            scrollPositionsByKey[scrollKey] = 0 to 0
            _scrollToTopSeq.update { it + 1 }
            if (useGlobalSearch) {
                accumulatedGlobalJk.clear()
                accumulatedGlobalLat.clear()
            }
        }

        fetchJob = viewModelScope.launch {
            _uiState.update {
                if (resetPage) {
                    it.copy(
                        filter = targetFilter,
                        isGlobalSearch = useGlobalSearch,
                        audioFilter = if (useGlobalSearch) it.audioFilter else GlobalAudioFilter.ALL,
                        isLoading = true,
                        errorMessage = null,
                        blockedUrl = null
                    )
                } else {
                    it.copy(
                        isGlobalSearch = useGlobalSearch,
                        isLoadingMore = true,
                        errorMessage = null,
                        blockedUrl = null
                    )
                }
            }

            if (useGlobalSearch) {
                val fetchJk = if (resetPage) true else _uiState.value.jkHasNextPage
                val fetchLat = if (resetPage) true else _uiState.value.latHasNextPage
                repository.searchGlobal(
                    query = cleanQuery,
                    page = targetFilter.page,
                    fetchJk = fetchJk,
                    fetchLat = fetchLat
                ).onSuccess { page ->
                    if (resetPage) {
                        accumulatedGlobalJk.clear()
                        accumulatedGlobalLat.clear()
                    }
                    val existingJkSlugs = accumulatedGlobalJk.map { it.slug }.toHashSet()
                    page.jkRawItems.forEach { item ->
                        if (existingJkSlugs.add(item.slug)) accumulatedGlobalJk.add(item)
                    }
                    val existingLatSlugs = accumulatedGlobalLat.map { it.slug }.toHashSet()
                    page.latRawItems.forEach { item ->
                        if (existingLatSlugs.add(item.slug)) accumulatedGlobalLat.add(item)
                    }
                    val merged = GlobalSearchMatcher.mergeResults(
                        query = cleanQuery,
                        jkItems = accumulatedGlobalJk.toList(),
                        latItems = accumulatedGlobalLat.toList()
                    )
                    _uiState.update { state ->
                        state.copy(
                            isGlobalSearch = true,
                            globalItems = merged,
                            items = emptyList(),
                            isLoading = false,
                            isLoadingMore = false,
                            hasNextPage = page.hasNextPage,
                            jkHasNextPage = page.jkHasNextPage,
                            latHasNextPage = page.latHasNextPage,
                            errorMessage = null,
                            blockedUrl = null
                        )
                    }
                }.onFailure { err ->
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            isLoadingMore = false,
                            errorMessage = err.localizedMessage ?: "Error en la búsqueda global",
                            blockedUrl = (err as? CloudflareBlockedException)?.targetUrl
                        )
                    }
                }
            } else {
                repository.browseDirectory(targetFilter)
                    .onSuccess { page ->
                        _uiState.update { state ->
                            val merged = if (resetPage) {
                                page.items
                            } else {
                                (state.items + page.items).distinctBy { it.slug }
                            }
                            state.copy(
                                isGlobalSearch = false,
                                globalItems = emptyList(),
                                items = merged,
                                isLoading = false,
                                isLoadingMore = false,
                                hasNextPage = page.hasNextPage,
                                jkHasNextPage = false,
                                latHasNextPage = false,
                                errorMessage = null,
                                blockedUrl = null
                            )
                        }
                    }
                    .onFailure { err ->
                        _uiState.update { state ->
                            state.copy(
                                isLoading = false,
                                isLoadingMore = false,
                                errorMessage = err.localizedMessage ?: "Error al explorar el directorio",
                                blockedUrl = (err as? CloudflareBlockedException)?.targetUrl
                            )
                        }
                    }
            }
        }
    }

    companion object {
        const val GLOBAL_SCROLL_KEY = "GLOBAL_SEARCH"
    }
}
