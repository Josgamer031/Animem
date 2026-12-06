package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.JkAnimeRepository
import com.example.model.CloudSyncState
import com.example.model.CustomAnimeCollection
import com.example.model.FavoriteAnime
import com.example.model.OfflineEpisodeDownload
import com.example.model.OfflineStorageStats
import com.example.model.ProfileWatchStats
import com.example.model.UserPreferences
import com.example.model.UserProfile
import com.example.model.WatchHistoryEntry
import com.example.model.WatchStatus
import com.example.model.WrappedPeriod
import com.example.model.computeProfileWatchStats
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(private val repository: JkAnimeRepository) : ViewModel() {

    val cloudSyncState: StateFlow<CloudSyncState> = repository.cloudSyncState

    val activeProfile: StateFlow<UserProfile> =
        (repository.activeProfile ?: MutableStateFlow(UserProfile("default", "Otaku", "kitsune")))
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                UserProfile("default", "Otaku", "kitsune")
            )

    val historyEntries: StateFlow<List<WatchHistoryEntry>> =
        (repository.watchHistory ?: MutableStateFlow(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favorites: StateFlow<List<FavoriteAnime>> =
        (repository.favorites ?: MutableStateFlow(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val collections: StateFlow<List<CustomAnimeCollection>> =
        (repository.collections ?: flowOf(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _selectedTab = MutableStateFlow(0)
    val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()

    private val scrollPositionsByTab = mutableMapOf<Int, Pair<Int, Int>>()

    private val _selectedStatusFilter = MutableStateFlow<WatchStatus?>(null)
    val selectedStatusFilter: StateFlow<WatchStatus?> = _selectedStatusFilter.asStateFlow()

    private val _selectedCollectionId = MutableStateFlow<String?>(null)
    val selectedCollectionId: StateFlow<String?> = _selectedCollectionId.asStateFlow()

    val filteredFavorites: StateFlow<List<FavoriteAnime>> =
        combine(favorites, _selectedStatusFilter, collections, _selectedCollectionId) { list, filter, cols, colId ->
            val byStatus = if (filter == null) list else list.filter { it.watchStatus == filter }
            val activeCollection = colId?.let { id -> cols.firstOrNull { it.id == id } }
            if (activeCollection == null) {
                byStatus
            } else {
                val allowedKeys = activeCollection.animeKeys.toSet()
                byStatus.filter { fav ->
                    CustomAnimeCollection.buildAnimeKey(fav.providerId, fav.animeSlug) in allowedKeys
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _selectedStatsPeriod = MutableStateFlow(WrappedPeriod.ALL_TIME)
    val selectedStatsPeriod: StateFlow<WrappedPeriod> = _selectedStatsPeriod.asStateFlow()

    private val _resolvedGenresByKey = MutableStateFlow<Map<String, List<String>>>(
        repository.getCachedGenresSnapshot()
    )
    private var genreResolutionRequested = false

    val profileStats: StateFlow<ProfileWatchStats> =
        combine(
            historyEntries,
            favorites,
            _selectedStatsPeriod,
            _resolvedGenresByKey
        ) { history, favs, period, genresMap ->
            computeProfileWatchStats(
                history = history,
                favorites = favs,
                period = period,
                extraGenresByKey = genresMap
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileWatchStats())

    fun setStatsPeriod(period: WrappedPeriod) {
        _selectedStatsPeriod.value = period
    }

    fun ensureGenresResolvedForStats() {
        val snapshot = repository.getCachedGenresSnapshot()
        if (snapshot.isNotEmpty()) {
            _resolvedGenresByKey.value = _resolvedGenresByKey.value + snapshot
        }
        if (genreResolutionRequested) return
        val topMissing = historyEntries.value
            .groupBy { "${it.providerId}:${it.animeSlug}" }
            .values
            .sortedByDescending { it.size }
            .mapNotNull { group ->
                val first = group.first()
                val key = "${first.providerId}:${first.animeSlug}"
                val hasGenres = group.any { it.genres.isNotEmpty() } ||
                    !_resolvedGenresByKey.value[key].isNullOrEmpty()
                if (hasGenres) null else (first.providerId to first.animeSlug)
            }
            .take(6)
        if (topMissing.isEmpty()) return
        genreResolutionRequested = true
        viewModelScope.launch {
            val resolved = repository.resolveGenresForAnimes(topMissing, maxNetworkFetches = 6)
            if (resolved.isNotEmpty()) {
                _resolvedGenresByKey.value = _resolvedGenresByKey.value + resolved
            }
        }
    }

    val downloadsWifiOnly: StateFlow<Boolean> =
        (repository.userPreferences ?: flowOf(UserPreferences()))
            .map { it.downloadsWifiOnly }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val offlineDownloads: StateFlow<List<OfflineEpisodeDownload>> =
        (repository.offlineDownloadManager?.downloadsFlow ?: flowOf(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val storageStats: StateFlow<OfflineStorageStats> =
        offlineDownloads
            .mapLatest {
                repository.offlineDownloadManager?.getStorageStats() ?: OfflineStorageStats()
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OfflineStorageStats())

    fun selectTab(tab: Int) {
        _selectedTab.value = tab.coerceIn(0, 3)
    }

    fun getTabScrollPosition(tab: Int): Pair<Int, Int> =
        scrollPositionsByTab[tab] ?: (0 to 0)

    fun saveTabScrollPosition(tab: Int, index: Int, offset: Int) {
        scrollPositionsByTab[tab] = index to offset
    }

    fun setStatusFilter(status: WatchStatus?) {
        scrollPositionsByTab[1] = 0 to 0
        _selectedStatusFilter.value = status
    }

    fun selectCollectionFilter(collectionId: String?) {
        scrollPositionsByTab[1] = 0 to 0
        _selectedCollectionId.value = if (_selectedCollectionId.value == collectionId) null else collectionId
    }

    fun createCollection(name: String, assignAnimeKey: Pair<String, String>? = null) {
        viewModelScope.launch {
            val created = repository.createCollection(name) ?: return@launch
            if (assignAnimeKey != null) {
                repository.toggleAnimeInCollection(created.id, assignAnimeKey.first, assignAnimeKey.second)
            }
        }
    }

    fun deleteCollection(collectionId: String) {
        if (_selectedCollectionId.value == collectionId) {
            scrollPositionsByTab[1] = 0 to 0
            _selectedCollectionId.value = null
        }
        viewModelScope.launch {
            repository.deleteCollection(collectionId)
        }
    }

    fun toggleAnimeInCollection(collectionId: String, providerId: String, slug: String) {
        viewModelScope.launch {
            repository.toggleAnimeInCollection(collectionId, providerId, slug)
        }
    }

    fun setDownloadsWifiOnly(enabled: Boolean) {
        viewModelScope.launch {
            repository.setDownloadsWifiOnly(enabled)
        }
    }

    fun updateFavoriteStatus(slug: String, providerId: String, status: WatchStatus) {
        viewModelScope.launch {
            repository.updateFavoriteStatus(slug, providerId, status)
        }
    }

    fun removeEntry(slug: String, episodeNumber: Int, providerId: String) {
        viewModelScope.launch {
            repository.removeWatchHistoryEntry(slug, episodeNumber, providerId)
        }
    }

    fun clearAll() {
        viewModelScope.launch {
            repository.clearWatchHistory()
        }
    }

    fun removeFavorite(slug: String, providerId: String) {
        viewModelScope.launch {
            repository.removeFavorite(slug, providerId)
        }
    }

    fun removeDownload(id: String) {
        repository.offlineDownloadManager?.removeDownload(id)
    }

    fun retryDownload(id: String) {
        repository.offlineDownloadManager?.retryDownload(id)
    }

    fun clearFailedDownloads() {
        repository.offlineDownloadManager?.clearFailedDownloads()
    }

    fun clearAllDownloads() {
        repository.offlineDownloadManager?.clearAllDownloads()
    }

    fun syncCloudNow() {
        viewModelScope.launch {
            repository.syncWithCloudNow()
        }
    }
}
