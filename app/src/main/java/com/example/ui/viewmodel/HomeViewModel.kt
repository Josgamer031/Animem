package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CloudflareBlockedException
import com.example.data.JkAnimeRepository
import com.example.model.AnimeProvider
import com.example.model.AnimeSummary
import com.example.model.AppColorTheme
import com.example.model.CloudSyncState
import com.example.model.FavoriteAnime
import com.example.model.HomeFeed
import com.example.model.HomeSupplementarySections
import com.example.model.UserPreferences
import com.example.model.UserProfile
import com.example.model.WatchHistoryEntry
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Success(val feed: HomeFeed) : HomeUiState
    data class Error(val message: String, val blockedUrl: String? = null) : HomeUiState
}

class HomeViewModel(private val repository: JkAnimeRepository) : ViewModel() {

    private val _uiState = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _supplementarySections = MutableStateFlow(HomeSupplementarySections())
    val supplementarySections: StateFlow<HomeSupplementarySections> = _supplementarySections.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    val selectedProvider: StateFlow<AnimeProvider> = repository.selectedProvider
    val cloudSyncState: StateFlow<CloudSyncState> = repository.cloudSyncState

    val userPreferences: StateFlow<UserPreferences> =
        (repository.userPreferences ?: MutableStateFlow(UserPreferences()))
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                UserPreferences()
            )

    val profiles: StateFlow<List<UserProfile>> =
        (repository.profiles ?: MutableStateFlow(listOf(UserProfile("default", "Otaku", "kitsune"))))
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                listOf(UserProfile("default", "Otaku", "kitsune"))
            )

    val activeProfile: StateFlow<UserProfile> =
        (repository.activeProfile ?: MutableStateFlow(UserProfile("default", "Otaku", "kitsune")))
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                UserProfile("default", "Otaku", "kitsune")
            )

    // Independent per profile (via repository.watchHistory) AND independent per provider
    val continueWatching: StateFlow<List<WatchHistoryEntry>> =
        combine(
            repository.selectedProvider,
            repository.watchHistory ?: MutableStateFlow(emptyList())
        ) { provider, entries ->
            entries.filter { it.providerId == provider.id }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favorites: StateFlow<List<FavoriteAnime>> =
        combine(
            repository.selectedProvider,
            repository.favorites ?: MutableStateFlow(emptyList())
        ) { provider, entries ->
            entries.filter { it.providerId == provider.id }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val scrollPositionsByProvider = mutableMapOf<AnimeProvider, Pair<Int, Int>>()
    private var loadJob: Job? = null
    private var supplementaryJob: Job? = null

    fun getScrollPosition(provider: AnimeProvider): Pair<Int, Int> =
        scrollPositionsByProvider[provider] ?: (0 to 0)

    fun saveScrollPosition(provider: AnimeProvider, index: Int, offset: Int) {
        scrollPositionsByProvider[provider] = index to offset
    }

    init {
        viewModelScope.launch {
            repository.selectedProvider
                .collect { provider ->
                    loadHome(isRefresh = false, provider = provider)
                }
        }
    }

    fun selectProvider(provider: AnimeProvider) {
        if (repository.selectedProvider.value == provider) return
        _uiState.value = HomeUiState.Loading
        _supplementarySections.value = repository.getCachedHomeSupplementarySections(provider)
            ?: HomeSupplementarySections(provider = provider)
        repository.setSelectedProvider(provider)
    }

    fun openGenreInExplore(genreSlug: String) {
        repository.requestExploreGenre(repository.selectedProvider.value, genreSlug)
    }

    fun openCategoryInExplore(status: String = "", type: String = "") {
        repository.requestExploreCategory(
            provider = repository.selectedProvider.value,
            status = status,
            type = type
        )
    }

    fun setAutoPlayNext(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoPlayNext(enabled)
        }
    }

    fun setAutoSkipOpening(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoSkipOpening(enabled)
        }
    }

    fun setPremiereAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setPremiereAlertsEnabled(enabled)
        }
    }

    fun setDownloadsWifiOnly(enabled: Boolean) {
        viewModelScope.launch {
            repository.setDownloadsWifiOnly(enabled)
        }
    }

    fun setColorTheme(theme: AppColorTheme) {
        viewModelScope.launch {
            repository.setColorTheme(theme)
        }
    }

    fun setAmoledBlack(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAmoledBlack(enabled)
        }
    }

    fun setAppWallpaper(source: String) {
        viewModelScope.launch {
            repository.setAppWallpaper(source)
        }
    }

    fun setAppWallpaperDimAlpha(dimAlpha: Float) {
        viewModelScope.launch {
            repository.setAppWallpaperDimAlpha(dimAlpha)
        }
    }

    fun syncCloudNow() {
        viewModelScope.launch {
            repository.syncWithCloudNow()
        }
    }

    fun pickRandomAnime(): AnimeSummary? {
        val feed = (_uiState.value as? HomeUiState.Success)?.feed ?: return null
        val supp = _supplementarySections.value.takeIf { it.provider == feed.provider }
        val pool = (
            feed.featured +
                feed.airing +
                feed.recentAdded +
                supp?.movies.orEmpty() +
                supp?.ovas.orEmpty() +
                supp?.completed.orEmpty()
            ).distinctBy { it.slug }
        if (pool.isNotEmpty()) return pool.random()
        val ep = feed.latestEpisodes.randomOrNull() ?: return null
        return AnimeSummary(
            slug = ep.animeSlug,
            title = ep.animeTitle,
            url = "${ep.provider.baseUrl}/${ep.animeSlug}/",
            coverUrl = ep.coverUrl,
            provider = ep.provider
        )
    }

    fun createProfile(
        name: String,
        avatarKey: String,
        customAvatarPath: String = "",
        pin: String = ""
    ) {
        viewModelScope.launch {
            repository.createProfile(name, avatarKey, customAvatarPath, pin)
        }
    }

    fun updateProfile(
        profileId: String,
        name: String,
        avatarKey: String,
        customAvatarPath: String = "",
        pinUpdate: com.example.model.ProfilePinUpdate = com.example.model.ProfilePinUpdate.Keep
    ) {
        viewModelScope.launch {
            repository.updateProfile(profileId, name, avatarKey, customAvatarPath, pinUpdate)
        }
    }

    fun switchProfile(profileId: String) {
        viewModelScope.launch {
            repository.switchProfile(profileId)
        }
    }

    fun deleteProfile(profileId: String) {
        viewModelScope.launch {
            repository.deleteProfile(profileId)
        }
    }

    fun loadHome(
        isRefresh: Boolean = true,
        provider: AnimeProvider = repository.selectedProvider.value
    ) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (isRefresh) {
                _isRefreshing.value = true
            } else if (_uiState.value !is HomeUiState.Success ||
                (_uiState.value as? HomeUiState.Success)?.feed?.provider != provider
            ) {
                _uiState.value = HomeUiState.Loading
            }

            repository.getHomeFeed(provider, forceRefresh = isRefresh)
                .onSuccess { feed ->
                    if (feed.latestEpisodes.isEmpty() && feed.featured.isEmpty() && feed.recentAdded.isEmpty()) {
                        _uiState.value = HomeUiState.Error(
                            "No se encontraron elementos en ${provider.displayName}. Intenta actualizar."
                        )
                    } else {
                        _uiState.value = HomeUiState.Success(feed)
                        loadSupplementarySections(provider, forceRefresh = isRefresh)
                    }
                }
                .onFailure { error ->
                    val currentSuccess = _uiState.value as? HomeUiState.Success
                    if (currentSuccess == null || currentSuccess.feed.provider != provider) {
                        val blocked = (error as? CloudflareBlockedException)?.targetUrl
                            ?: "${provider.baseUrl}/".takeIf {
                                error.message?.contains("Cloudflare", ignoreCase = true) == true
                            }
                        _uiState.value = HomeUiState.Error(
                            message = error.localizedMessage ?: "Error de conexión con ${provider.displayName}",
                            blockedUrl = blocked
                        )
                    }
                }
            _isRefreshing.value = false
        }
    }

    private fun loadSupplementarySections(
        provider: AnimeProvider,
        forceRefresh: Boolean = false
    ) {
        repository.getCachedHomeSupplementarySections(provider)?.let { cached ->
            val current = _supplementarySections.value
            val cachedHasContent = cached.movies.isNotEmpty() || cached.ovas.isNotEmpty() ||
                cached.completed.isNotEmpty() || cached.todaySchedule.isNotEmpty()
            if (current.provider != provider ||
                ((current.movies.isEmpty() || current.completed.isEmpty()) && cachedHasContent)
            ) {
                _supplementarySections.value = cached
            }
        }
        supplementaryJob?.cancel()
        supplementaryJob = viewModelScope.launch {
            val sections = repository.getHomeSupplementarySections(provider, forceRefresh = forceRefresh)
            if (repository.selectedProvider.value == provider) {
                _supplementarySections.value = sections
            }
        }
    }
}
