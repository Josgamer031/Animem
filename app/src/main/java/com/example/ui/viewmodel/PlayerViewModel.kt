package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CloudflareBlockedException
import com.example.data.JkAnimeRepository
import com.example.model.AnimeProvider
import com.example.model.EpisodeItem
import com.example.model.OfflineEpisodeDownload
import com.example.model.ResolvedVideo
import com.example.model.UserPreferences
import com.example.model.VideoServer
import com.example.model.WatchHistoryEntry
import com.example.model.WatchStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ServerPlaybackSupport {
    AVAILABLE,
    CHECKING,
    NATIVE_STREAM,
    UNAVAILABLE
}

data class PlayerUiState(
    val slug: String,
    val episodeNumber: Int,
    val episodeUrl: String = "",
    val provider: AnimeProvider = AnimeProvider.ANIMEGRATIS,
    val selectedAudio: String = "all",
    val animeTitle: String,
    val coverUrl: String,
    val hasNextEpisode: Boolean = false,
    val isLoadingServers: Boolean = true,
    val isResolvingStream: Boolean = false,
    val servers: List<VideoServer> = emptyList(),
    val serverSupportMap: Map<String, ServerPlaybackSupport> = emptyMap(),
    val selectedServerUrl: String = "",
    val selectedServerIndex: Int = 0,
    val resolvedVideo: ResolvedVideo? = null,
    val resumePositionMs: Long = 0L,
    val episodes: List<EpisodeItem> = emptyList(),
    val isLoadingEpisodesList: Boolean = false,
    val errorMessage: String? = null,
    val blockedUrl: String? = null,
    val adTriggerSeq: Int = 0,
    val showCompleteAnimePrompt: Boolean = false,
    val isAnimeMarkedCompleted: Boolean = false,
    val counterpartProvider: AnimeProvider? = null,
    val counterpartSlug: String = "",
    val isSwitchingAudio: Boolean = false
) {
    val availableAudioTypes: List<String>
        get() {
            val found = servers
                .map { it.audioType.trim().lowercase() }
                .filter { it == "sub" || it == "dub" || it == "castellano" }
                .toSet()
            return listOf("sub", "dub", "castellano").filter { it in found }
        }

    fun activeAudioCode(): String {
        val activeServer = servers.firstOrNull {
            (it.decodedEmbedUrl.ifBlank { "${it.name}_${it.rawUrl}" }) == selectedServerUrl
        } ?: servers.getOrNull(selectedServerIndex)
        val srvAudio = activeServer?.audioType?.trim()?.lowercase().orEmpty()
        if (srvAudio == "sub" || srvAudio == "dub" || srvAudio == "castellano") return srvAudio
        val sel = selectedAudio.trim().lowercase()
        if (sel == "sub" || sel == "dub" || sel == "castellano") return sel
        return availableAudioTypes.firstOrNull() ?: "all"
    }

    fun activeAudioLabel(): String = when (activeAudioCode()) {
        "dub" -> if ("castellano" in availableAudioTypes) "Latino" else "Doblado"
        "castellano" -> "Castellano"
        "sub" -> "Subtitulado"
        else -> "Sub / Dob"
    }

    fun nextAudioLabel(): String {
        val types = availableAudioTypes
        if (types.size < 2) return ""
        val currentIdx = types.indexOf(activeAudioCode())
        val next = types[(currentIdx + 1).mod(types.size)]
        return when (next) {
            "dub" -> if ("castellano" in types) "Latino" else "Doblado"
            "castellano" -> "Castellano"
            "sub" -> "Subtitulado"
            else -> next
        }
    }
}

class PlayerViewModel(
    private val repository: JkAnimeRepository,
    initialSlug: String,
    initialEpisodeNumber: Int,
    initialTitle: String,
    initialCoverUrl: String,
    initialProvider: AnimeProvider = AnimeProvider.ANIMEGRATIS,
    initialEpisodeUrl: String = "",
    initialAudio: String = ""
) : ViewModel() {

    private var usedFallbackSlugTitle: Boolean = initialTitle.isBlank()

    private val _uiState = MutableStateFlow(
        PlayerUiState(
            slug = initialSlug,
            episodeNumber = initialEpisodeNumber,
            episodeUrl = initialEpisodeUrl,
            provider = initialProvider,
            selectedAudio = initialAudio.trim().lowercase()
                .takeIf { it == "sub" || it == "dub" || it == "castellano" } ?: "all",
            animeTitle = initialTitle.ifBlank {
                initialSlug.replace('-', ' ').replaceFirstChar { it.uppercase() }
            },
            coverUrl = initialCoverUrl
        )
    )
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var dismissedCompletePromptForSlug: String? = null

    val userPreferences: StateFlow<UserPreferences> =
        (repository.userPreferences ?: MutableStateFlow(UserPreferences()))
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                UserPreferences()
            )

    val currentDownload: StateFlow<OfflineEpisodeDownload?> = combine(
        uiState,
        repository.offlineDownloadManager?.downloadsFlow ?: flowOf(emptyList())
    ) { state, downloads ->
        val id = OfflineEpisodeDownload.buildId(state.provider.id, state.slug, state.episodeNumber)
        downloads.firstOrNull { it.id == id }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        null
    )

    fun downloadCurrentEpisode() {
        val state = _uiState.value
        repository.offlineDownloadManager?.enqueueDownload(
            animeSlug = state.slug,
            animeTitle = state.animeTitle,
            coverUrl = state.coverUrl,
            episodeNumber = state.episodeNumber,
            episodeUrl = state.episodeUrl,
            provider = state.provider
        )
    }

    fun retryCurrentDownload() {
        val id = currentDownload.value?.id ?: return
        repository.offlineDownloadManager?.retryDownload(id)
    }

    fun removeCurrentDownload() {
        val id = currentDownload.value?.id ?: return
        repository.offlineDownloadManager?.removeDownload(id)
    }

    private var loadJob: Job? = null
    private var resolveJob: Job? = null
    private var episodeListJob: Job? = null
    private var episodesLoadedForSlug: String? = null
    private var allCandidateServers: List<VideoServer> = emptyList()
    private val resolvedCache = mutableMapOf<String, ResolvedVideo>()
    private val sniffAttemptedServers = mutableSetOf<String>()
    private val failedServers = mutableSetOf<String>()
    private var lastCountedAdEpisodeKey: String? = null
    @Volatile
    private var activeEpisodeEnteredAtMs: Long = System.currentTimeMillis()

    init {
        loadEpisode(initialEpisodeNumber, initialEpisodeUrl)
        loadEpisodesListIfNeeded()
        loadCounterpartAudio()
    }

    private fun loadCounterpartAudio() {
        val state = _uiState.value
        viewModelScope.launch {
            val pair = runCatching {
                repository.findCounterpartSlug(state.slug, state.animeTitle, state.provider)
            }.getOrNull()
            val altProvider = pair?.first
            val altSlug = pair?.second
            if (altProvider != null && !altSlug.isNullOrBlank()) {
                _uiState.update { current ->
                    if (current.slug == state.slug && current.provider == state.provider) {
                        current.copy(
                            counterpartProvider = altProvider,
                            counterpartSlug = altSlug
                        )
                    } else {
                        current
                    }
                }
            }
        }
    }

    fun switchAudioLanguage(
        currentPositionMs: Long,
        onUnavailable: () -> Unit = {}
    ) {
        val state = _uiState.value
        val altProvider = state.counterpartProvider ?: return
        val altSlug = state.counterpartSlug.takeIf { it.isNotBlank() } ?: return
        if (state.isSwitchingAudio) return

        val epNum = state.episodeNumber
        val oldProvider = state.provider
        val oldSlug = state.slug
        val resumeMs = currentPositionMs.coerceAtLeast(0L)

        _uiState.update { it.copy(isSwitchingAudio = true) }
        viewModelScope.launch {
            val altDetail = repository.getAnimeDetail(altSlug, altProvider).getOrNull()
            val matchedUrl = altDetail?.episodes?.firstOrNull { it.number == epNum }?.url.orEmpty()
            val targetEpUrl = matchedUrl.ifBlank {
                "${AnimeProvider.ANIMEGRATIS.baseUrl}/anime/$altSlug/episodio-$epNum"
            }
            if (targetEpUrl.isBlank()) {
                _uiState.update { it.copy(isSwitchingAudio = false) }
                onUnavailable()
                return@launch
            }
            episodesLoadedForSlug = null
            _uiState.update {
                it.copy(
                    slug = altSlug,
                    provider = altProvider,
                    episodeUrl = targetEpUrl,
                    counterpartProvider = oldProvider,
                    counterpartSlug = oldSlug,
                    resumePositionMs = resumeMs,
                    episodes = emptyList(),
                    isSwitchingAudio = false
                )
            }
            loadEpisode(epNum, targetEpUrl, overrideResumeMs = resumeMs)
            loadEpisodesListIfNeeded()
        }
    }

    private fun serverKey(server: VideoServer): String =
        server.decodedEmbedUrl.ifBlank { "${server.name}_${server.rawUrl}" }

    fun loadEpisodesListIfNeeded() {
        val slug = _uiState.value.slug
        val provider = _uiState.value.provider
        val key = "${provider.id}:$slug"
        if (episodesLoadedForSlug == key && _uiState.value.episodes.isNotEmpty()) return
        episodesLoadedForSlug = key
        episodeListJob?.cancel()
        episodeListJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingEpisodesList = true) }
            repository.getAnimeDetail(slug, provider).onSuccess { detail ->
                val map = LinkedHashMap<Int, EpisodeItem>()
                detail.episodes.forEach { map[it.number] = it }

                fun publishEpisodes() {
                    val sorted = map.values.sortedBy { it.number }
                    val resolvedTitle = if ((usedFallbackSlugTitle || _uiState.value.animeTitle.isBlank()) && detail.title.isNotBlank()) {
                        usedFallbackSlugTitle = false
                        detail.title
                    } else {
                        _uiState.value.animeTitle
                    }
                    _uiState.update { state ->
                        val knownNext = sorted.any { it.number > state.episodeNumber }
                        state.copy(
                            animeTitle = resolvedTitle.ifBlank { state.animeTitle },
                            coverUrl = state.coverUrl.ifBlank { detail.coverUrl },
                            episodes = sorted,
                            hasNextEpisode = state.hasNextEpisode || knownNext
                        )
                    }
                }

                publishEpisodes()

                if (detail.animeId.isNotBlank() && detail.pageRanges.size > 1) {
                    val knownMaxPage = detail.pageRanges.maxOfOrNull { it.page } ?: 1
                    if (knownMaxPage > 1) {
                        val pages = (2..knownMaxPage.coerceAtMost(25)).toList()
                        for (page in pages) {
                            val res = repository.fetchEpisodesPageResult(slug, detail.animeId, page)
                                .getOrNull() ?: break
                            if (res.episodes.isEmpty()) continue
                            res.episodes.forEach { map[it.number] = it }
                            publishEpisodes()
                        }
                    } else if (detail.episodes.size >= 12) {
                        var page = 2
                        while (page <= 25) {
                            val res = repository.fetchEpisodesPageResult(slug, detail.animeId, page)
                                .getOrNull() ?: break
                            val newOnes = res.episodes.filter { !map.containsKey(it.number) }
                            if (newOnes.isEmpty()) break
                            res.episodes.forEach { map[it.number] = it }
                            publishEpisodes()
                            if (res.episodes.size < 12) break
                            page++
                        }
                    }
                }
            }
            _uiState.update { it.copy(isLoadingEpisodesList = false) }
        }
    }

    fun loadEpisode(
        episodeNumber: Int,
        explicitEpisodeUrl: String = "",
        overrideResumeMs: Long? = null
    ) {
        if (episodeNumber < 1) return
        val enteredAt = System.currentTimeMillis()
        activeEpisodeEnteredAtMs = enteredAt
        loadJob?.cancel()
        resolveJob?.cancel()
        allCandidateServers = emptyList()
        resolvedCache.clear()
        sniffAttemptedServers.clear()
        failedServers.clear()
        loadJob = viewModelScope.launch {
            val slug = _uiState.value.slug
            val provider = _uiState.value.provider
            val episodeAdKey = "${provider.id}:$slug:$episodeNumber"
            if (episodeAdKey != lastCountedAdEpisodeKey) {
                val cadence = repository.recordEpisodeStartedForAdCadence()
                lastCountedAdEpisodeKey = episodeAdKey
                if (cadence.shouldShowAd) {
                    _uiState.update { it.copy(adTriggerSeq = it.adTriggerSeq + 1) }
                }
            }
            val resolvedEpUrl = repository.resolveEpisodeUrl(slug, episodeNumber, provider, explicitEpisodeUrl)

            val savedEntry = repository.watchHistory?.firstOrNull()
                ?.firstOrNull {
                    it.animeSlug == slug &&
                        it.episodeNumber == episodeNumber &&
                        it.providerId == provider.id
                }

            val knownHasNext = _uiState.value.episodes.any { it.number > episodeNumber }

            // Record the selected episode in watch history immediately so episode switches inside ExoPlayer always persist
            val initialTitle = _uiState.value.animeTitle.ifBlank { savedEntry?.animeTitle.orEmpty() }
            val initialCover = _uiState.value.coverUrl.ifBlank { savedEntry?.coverUrl.orEmpty() }
            val cachedGenres = repository.getCachedGenresForAnime(slug, provider)
            val effectiveResumeMs = overrideResumeMs ?: savedEntry?.positionMs ?: 0L
            repository.saveWatchProgress(
                WatchHistoryEntry(
                    animeSlug = slug,
                    animeTitle = initialTitle,
                    coverUrl = initialCover,
                    episodeNumber = episodeNumber,
                    positionMs = effectiveResumeMs,
                    durationMs = savedEntry?.durationMs ?: 0L,
                    updatedAtMillis = enteredAt,
                    providerId = provider.id,
                    episodeUrl = resolvedEpUrl.ifBlank { savedEntry?.episodeUrl.orEmpty() },
                    genres = cachedGenres.ifEmpty { savedEntry?.genres.orEmpty() }
                )
            )

            // Play from cached SimpleCache offline download immediately if completed
            val offlineDownload = repository.offlineDownloadManager
                ?.getPlayableOfflineDownload(slug, episodeNumber, provider.id)
            if (offlineDownload != null) {
                val offlineKey = offlineDownload.streamUrl
                val offlineServer = VideoServer(
                    name = "Descarga Offline",
                    rawUrl = offlineDownload.streamUrl,
                    decodedEmbedUrl = offlineDownload.streamUrl,
                    isInternalJkPlayer = true
                )
                val offlineResolved = ResolvedVideo(
                    serverName = "Descarga Offline",
                    streamUrl = offlineDownload.streamUrl,
                    embedUrl = offlineDownload.episodeUrl.ifBlank { offlineDownload.streamUrl },
                    isDirectStream = true,
                    headers = offlineDownload.headers,
                    usedWebSniff = false,
                    isHls = offlineDownload.isHls,
                    offlineCacheKey = offlineDownload.id
                )
                allCandidateServers = listOf(offlineServer)
                resolvedCache[offlineKey] = offlineResolved
                _uiState.update {
                    it.copy(
                        episodeNumber = episodeNumber,
                        episodeUrl = offlineDownload.episodeUrl.ifBlank { resolvedEpUrl },
                        animeTitle = it.animeTitle.ifBlank { offlineDownload.animeTitle },
                        coverUrl = it.coverUrl.ifBlank { offlineDownload.coverUrl },
                        hasNextEpisode = knownHasNext,
                        isLoadingServers = false,
                        isResolvingStream = false,
                        servers = listOf(offlineServer),
                        serverSupportMap = mapOf(offlineKey to ServerPlaybackSupport.NATIVE_STREAM),
                        selectedServerUrl = offlineKey,
                        selectedServerIndex = 0,
                        resolvedVideo = offlineResolved,
                        resumePositionMs = effectiveResumeMs,
                        errorMessage = null,
                        blockedUrl = null
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    episodeNumber = episodeNumber,
                    episodeUrl = resolvedEpUrl,
                    hasNextEpisode = knownHasNext,
                    isLoadingServers = true,
                    isResolvingStream = false,
                    servers = emptyList(),
                    serverSupportMap = emptyMap(),
                    selectedServerUrl = "",
                    selectedServerIndex = 0,
                    resolvedVideo = null,
                    resumePositionMs = effectiveResumeMs,
                    errorMessage = null,
                    blockedUrl = null
                )
            }

            repository.getEpisodePlaybackInfo(slug, episodeNumber, provider, resolvedEpUrl)
                .onSuccess { info ->
                    val servers = info.servers
                    val hasNextFromEpisodes = _uiState.value.episodes.any { it.number > episodeNumber }
                    val hasNext = (info.hasNextEpisode ?: false) || hasNextFromEpisodes
                    if (servers.isEmpty()) {
                        _uiState.update {
                            it.copy(
                                episodeUrl = info.resolvedEpisodeUrl.ifBlank { it.episodeUrl },
                                hasNextEpisode = hasNext,
                                isLoadingServers = false,
                                errorMessage = "No se encontraron servidores disponibles para el episodio $episodeNumber."
                            )
                        }
                    } else {
                        val prepared = prepareServersForProvider(servers, provider)
                        allCandidateServers = prepared
                        val firstKey = serverKey(prepared.first())
                        val initialSupport = prepared.associate { server ->
                            val k = serverKey(server)
                            k to if (k == firstKey) ServerPlaybackSupport.CHECKING else ServerPlaybackSupport.AVAILABLE
                        }
                        val firstAudio = prepared.first().audioType.trim().lowercase()
                        _uiState.update {
                            val hasRequestedAudio = it.selectedAudio == "all" ||
                                prepared.any { s -> s.audioType.equals(it.selectedAudio, ignoreCase = true) }
                            val effectiveAudio = when {
                                hasRequestedAudio -> it.selectedAudio
                                firstAudio in setOf("sub", "dub", "castellano") -> firstAudio
                                else -> "all"
                            }
                            it.copy(
                                episodeUrl = info.resolvedEpisodeUrl.ifBlank { it.episodeUrl },
                                hasNextEpisode = hasNext,
                                isLoadingServers = false,
                                selectedAudio = effectiveAudio,
                                servers = prepared,
                                serverSupportMap = initialSupport,
                                selectedServerUrl = firstKey,
                                selectedServerIndex = 0
                            )
                        }
                        resolveServerByKey(key = firstKey)
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingServers = false,
                            errorMessage = mapFriendlyError(err),
                            blockedUrl = (err as? CloudflareBlockedException)?.targetUrl
                        )
                    }
                }
        }
    }

    fun skipToNextEpisodeIfAvailable() {
        val state = _uiState.value
        val nextEpisode = state.episodes.firstOrNull { it.number > state.episodeNumber }
        if (nextEpisode != null || state.hasNextEpisode) {
            val nextNum = nextEpisode?.number ?: (state.episodeNumber + 1)
            val nextUrl = nextEpisode?.url.orEmpty()
            loadEpisode(nextNum, nextUrl)
        }
    }

    fun skipToPreviousEpisodeIfAvailable() {
        val state = _uiState.value
        val prevEpisode = state.episodes.lastOrNull { it.number < state.episodeNumber }
        if (prevEpisode != null) {
            loadEpisode(prevEpisode.number, prevEpisode.url)
        } else if (state.episodeNumber > 1) {
            val prevNum = state.episodeNumber - 1
            val prevUrl = state.episodes.firstOrNull { it.number == prevNum }?.url.orEmpty()
            loadEpisode(prevNum, prevUrl)
        }
    }

    private fun updateServerSupport(
        episodeNumber: Int,
        key: String,
        support: ServerPlaybackSupport
    ) {
        _uiState.update { state ->
            if (state.episodeNumber != episodeNumber) return@update state
            val updatedMap = state.serverSupportMap + (key to support)
            // Keep only non-UNAVAILABLE servers visible while preserving selected audio sort order
            val filteredServers = prepareServersForProvider(
                allCandidateServers.filter {
                    updatedMap[serverKey(it)] != ServerPlaybackSupport.UNAVAILABLE
                },
                state.provider,
                state.selectedAudio
            )
            val newSelectedIdx = filteredServers
                .indexOfFirst { serverKey(it) == state.selectedServerUrl }
                .coerceAtLeast(0)
            state.copy(
                servers = filteredServers,
                serverSupportMap = updatedMap,
                selectedServerIndex = if (filteredServers.isEmpty()) 0 else newSelectedIdx
            )
        }
    }

    fun selectServer(index: Int) {
        val state = _uiState.value
        val server = state.servers.getOrNull(index) ?: return
        val key = serverKey(server)
        val serverAudio = server.audioType.trim().lowercase()
        val syncedAudio = if (serverAudio in setOf("sub", "dub", "castellano") &&
            state.selectedAudio != "all" &&
            !state.selectedAudio.equals(serverAudio, ignoreCase = true)
        ) {
            serverAudio
        } else {
            state.selectedAudio
        }
        repository.savePreferredServerName(state.provider, server.name)
        _uiState.update {
            it.copy(
                selectedAudio = syncedAudio,
                selectedServerUrl = key,
                selectedServerIndex = index,
                errorMessage = null
            )
        }
        resolveServerByKey(key)
    }

    fun onNativePlaybackFailed(errorDetail: String = "") {
        val current = _uiState.value
        val activeServer = current.servers.getOrNull(current.selectedServerIndex)
            ?: current.servers.firstOrNull { serverKey(it) == current.selectedServerUrl }
        val key = activeServer?.let(::serverKey) ?: current.selectedServerUrl

        val isOfflineOrDnsError = errorDetail.contains("UnknownHostException", ignoreCase = true) ||
            errorDetail.contains("no network", ignoreCase = true) ||
            errorDetail.contains("Unable to resolve host", ignoreCase = true)

        if (isOfflineOrDnsError && errorDetail.contains("no network", ignoreCase = true)) {
            _uiState.update { state ->
                state.copy(
                    errorMessage = "Sin conexión a internet en el dispositivo. Activa la red y reintenta."
                )
            }
            return
        }

        // 1. Retry this server with live stream sniffer if not yet sniffed
        if (key.isNotBlank() && key !in sniffAttemptedServers && current.resolvedVideo?.usedWebSniff != true) {
            sniffAttemptedServers.add(key)
            resolvedCache.remove(key)
            resolveServerByKey(key, forceWebSniff = true)
            return
        }

        if (key.isNotBlank()) {
            failedServers.add(key)
            updateServerSupport(current.episodeNumber, key, ServerPlaybackSupport.UNAVAILABLE)
        }

        val updatedState = _uiState.value
        val activeLang = updatedState.activeAudioCode()
        val sameLangNext = if (activeLang == "sub" || activeLang == "dub" || activeLang == "castellano") {
            updatedState.servers.firstOrNull {
                serverKey(it) !in failedServers && it.audioType.equals(activeLang, ignoreCase = true)
            }
        } else {
            null
        }
        val nextServer = sameLangNext
            ?: updatedState.servers.firstOrNull { serverKey(it) !in failedServers }
        if (nextServer != null) {
            val nextIdx = updatedState.servers.indexOf(nextServer)
            selectServer(nextIdx)
        } else {
            _uiState.update { state ->
                state.copy(
                    isResolvingStream = false,
                    resolvedVideo = null,
                    errorMessage = if (isOfflineOrDnsError) {
                        "Sin conexión a internet o el servidor de video no responde. Verifica tu red y reintenta."
                    } else {
                        "Ningún servidor nativo pudo reproducir el episodio. Verifica tu conexión y reintenta."
                    }
                )
            }
        }
    }

    private fun resolveServerByKey(
        key: String,
        forceWebSniff: Boolean = false
    ) {
        val state = _uiState.value
        val server = allCandidateServers.firstOrNull { serverKey(it) == key }
            ?: state.servers.firstOrNull { serverKey(it) == key }
            ?: return

        if (!forceWebSniff) {
            resolvedCache[key]?.let { cached ->
                if (cached.isDirectStream && !cached.streamUrl.isNullOrBlank()) {
                    _uiState.update {
                        val idx = it.servers.indexOfFirst { s -> serverKey(s) == key }.coerceAtLeast(0)
                        it.copy(
                            isResolvingStream = false,
                            resolvedVideo = cached,
                            selectedServerUrl = key,
                            selectedServerIndex = idx,
                            serverSupportMap = it.serverSupportMap + (key to ServerPlaybackSupport.NATIVE_STREAM),
                            errorMessage = null
                        )
                    }
                    return
                }
            }
        }

        resolveJob?.cancel()
        resolveJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isResolvingStream = true,
                    resolvedVideo = null,
                    serverSupportMap = it.serverSupportMap + (key to ServerPlaybackSupport.CHECKING),
                    errorMessage = null
                )
            }
            if (forceWebSniff) {
                sniffAttemptedServers.add(key)
            }

            val resolved = repository.resolveServerVideo(
                server = server,
                slug = state.slug,
                episodeNumber = state.episodeNumber,
                provider = state.provider,
                episodeUrl = state.episodeUrl,
                allowWebSniff = true,
                forceWebSniff = forceWebSniff
            ).getOrNull()

            val hasDirect = resolved != null && resolved.isDirectStream && !resolved.streamUrl.isNullOrBlank()
            if (hasDirect && resolved != null) {
                resolvedCache[key] = resolved
                _uiState.update {
                    val idx = it.servers.indexOfFirst { s -> serverKey(s) == key }.coerceAtLeast(0)
                    it.copy(
                        isResolvingStream = false,
                        resolvedVideo = resolved,
                        selectedServerUrl = key,
                        selectedServerIndex = idx,
                        serverSupportMap = it.serverSupportMap + (key to ServerPlaybackSupport.NATIVE_STREAM),
                        errorMessage = null
                    )
                }
            } else {
                // Strictly native playback: mark unavailable & auto-advance to another server if possible
                failedServers.add(key)
                updateServerSupport(state.episodeNumber, key, ServerPlaybackSupport.UNAVAILABLE)
                val latest = _uiState.value
                val activeLang = latest.activeAudioCode()
                val sameLangNext = if (activeLang == "sub" || activeLang == "dub" || activeLang == "castellano") {
                    latest.servers.firstOrNull {
                        serverKey(it) !in failedServers && it.audioType.equals(activeLang, ignoreCase = true)
                    }
                } else {
                    null
                }
                val nextServer = sameLangNext
                    ?: latest.servers.firstOrNull { serverKey(it) !in failedServers }
                if (nextServer != null) {
                    val nextKey = serverKey(nextServer)
                    val nextIdx = latest.servers.indexOf(nextServer)
                    val nextAudio = nextServer.audioType.trim().lowercase()
                    val syncedAudio = if (sameLangNext == null &&
                        nextAudio in setOf("sub", "dub", "castellano") &&
                        latest.selectedAudio != "all"
                    ) {
                        nextAudio
                    } else {
                        latest.selectedAudio
                    }
                    _uiState.update {
                        it.copy(
                            selectedAudio = syncedAudio,
                            selectedServerUrl = nextKey,
                            selectedServerIndex = nextIdx
                        )
                    }
                    resolveServerByKey(nextKey)
                } else {
                    _uiState.update {
                        it.copy(
                            isResolvingStream = false,
                            resolvedVideo = null,
                            errorMessage = "No se encontró un stream nativo compatible para este episodio."
                        )
                    }
                }
            }
        }
    }

    fun saveWatchProgress(
        episodeNumber: Int,
        positionMs: Long,
        durationMs: Long,
        episodeUrl: String = ""
    ) {
        val state = _uiState.value
        val isCurrentEpisode = state.episodeNumber == episodeNumber
        val safeUpdatedAt = if (isCurrentEpisode) {
            System.currentTimeMillis()
        } else {
            // Preserve ordering so late dispose saves for the outgoing episode don't jump ahead of the newly opened episode
            minOf(System.currentTimeMillis(), activeEpisodeEnteredAtMs - 1L).coerceAtLeast(0L)
        }
        val finalEpisodeUrl = episodeUrl.ifBlank {
            if (isCurrentEpisode) state.episodeUrl else ""
        }
        val cachedGenres = repository.getCachedGenresForAnime(state.slug, state.provider)
        viewModelScope.launch {
            repository.saveWatchProgress(
                WatchHistoryEntry(
                    animeSlug = state.slug,
                    animeTitle = state.animeTitle,
                    coverUrl = state.coverUrl,
                    episodeNumber = episodeNumber,
                    positionMs = positionMs.coerceAtLeast(0L),
                    durationMs = durationMs.coerceAtLeast(0L),
                    updatedAtMillis = safeUpdatedAt,
                    providerId = state.provider.id,
                    episodeUrl = finalEpisodeUrl,
                    genres = cachedGenres
                )
            )
            // Detect finishing (>= 88%) the final available episode to offer marking anime as Completed
            if (isCurrentEpisode &&
                durationMs >= 60_000L &&
                positionMs.toFloat() / durationMs.toFloat() >= 0.88f &&
                !state.hasNextEpisode &&
                state.episodes.isNotEmpty() &&
                !state.showCompleteAnimePrompt &&
                !state.isAnimeMarkedCompleted &&
                dismissedCompletePromptForSlug != "${state.provider.id}:${state.slug}"
            ) {
                val highestEp = state.episodes.maxOfOrNull { it.number } ?: episodeNumber
                if (episodeNumber >= highestEp) {
                    val alreadyCompleted = repository.favorites?.firstOrNull()?.any { fav ->
                        fav.providerId == state.provider.id &&
                            fav.animeSlug == state.slug &&
                            fav.watchStatus == WatchStatus.COMPLETED
                    } == true
                    if (alreadyCompleted) {
                        _uiState.update { it.copy(isAnimeMarkedCompleted = true) }
                    } else {
                        _uiState.update { it.copy(showCompleteAnimePrompt = true) }
                    }
                }
            }
        }
    }

    fun confirmMarkAnimeCompleted() {
        val state = _uiState.value
        dismissedCompletePromptForSlug = "${state.provider.id}:${state.slug}"
        _uiState.update { it.copy(showCompleteAnimePrompt = false, isAnimeMarkedCompleted = true) }
        viewModelScope.launch {
            repository.markAnimeCompleted(
                slug = state.slug,
                provider = state.provider,
                title = state.animeTitle,
                coverUrl = state.coverUrl,
                totalEpisodes = state.episodes.size,
                genres = repository.getCachedGenresForAnime(state.slug, state.provider)
            )
        }
    }

    fun dismissCompleteAnimePrompt() {
        val state = _uiState.value
        dismissedCompletePromptForSlug = "${state.provider.id}:${state.slug}"
        _uiState.update { it.copy(showCompleteAnimePrompt = false) }
    }

    private fun mapFriendlyError(err: Throwable): String {
        val msg = err.localizedMessage.orEmpty()
        return if (msg.contains("UnknownHostException", ignoreCase = true) ||
            msg.contains("no network", ignoreCase = true) ||
            msg.contains("Unable to resolve host", ignoreCase = true)
        ) {
            "Sin conexión a internet. Verifica tu red e intenta de nuevo."
        } else {
            msg.ifBlank { "Error al extraer servidores del episodio" }
        }
    }

    fun setSelectedAudio(
        audio: String,
        persistPreference: Boolean = false,
        resumePosMs: Long? = null
    ) {
        val normalized = audio.trim().lowercase()
            .takeIf { it == "sub" || it == "dub" || it == "castellano" || it == "all" }
            ?: "all"
        val currentState = _uiState.value
        if (normalized != "all") {
            val matchingAll = allCandidateServers.filter { it.audioType.equals(normalized, ignoreCase = true) }
            if (matchingAll.isEmpty()) {
                return
            }
            // If all servers in the explicitly chosen language previously failed, allow retrying them
            val matchingActive = currentState.servers.filter { it.audioType.equals(normalized, ignoreCase = true) }
            if (matchingActive.isEmpty()) {
                matchingAll.forEach { s ->
                    val k = serverKey(s)
                    failedServers.remove(k)
                    sniffAttemptedServers.remove(k)
                }
                _uiState.update { st ->
                    val resetMap = st.serverSupportMap.toMutableMap()
                    matchingAll.forEach { resetMap[serverKey(it)] = ServerPlaybackSupport.AVAILABLE }
                    st.copy(serverSupportMap = resetMap)
                }
            }
        }

        allCandidateServers = prepareServersForProvider(allCandidateServers, currentState.provider, normalized)
        _uiState.update { state ->
            val visiblePool = allCandidateServers.filter {
                state.serverSupportMap[serverKey(it)] != ServerPlaybackSupport.UNAVAILABLE
            }.ifEmpty { allCandidateServers }
            val resorted = prepareServersForProvider(visiblePool, state.provider, normalized)
            val newSelectedIdx = resorted.indexOfFirst { serverKey(it) == state.selectedServerUrl }
                .takeIf { it >= 0 } ?: 0
            state.copy(
                selectedAudio = normalized,
                servers = resorted,
                selectedServerIndex = newSelectedIdx,
                resumePositionMs = if (resumePosMs != null && resumePosMs > 0L) resumePosMs else state.resumePositionMs
            )
        }
        if (persistPreference && (normalized == "sub" || normalized == "dub")) {
            viewModelScope.launch {
                repository.setPreferredAudio(normalized)
            }
        }
        val state = _uiState.value
        val firstMatch = state.servers.firstOrNull { server ->
            normalized == "all" || server.audioType.equals(normalized, ignoreCase = true)
        }
        if (firstMatch != null) {
            val idx = state.servers.indexOf(firstMatch).coerceAtLeast(0)
            if (serverKey(firstMatch) != state.selectedServerUrl || state.resolvedVideo == null) {
                selectServer(idx)
            } else if (idx != state.selectedServerIndex) {
                _uiState.update { it.copy(selectedServerIndex = idx) }
            }
        }
    }

    fun switchToNextAudio(
        currentPositionMs: Long = 0L,
        onUnavailable: () -> Unit = {}
    ) {
        val state = _uiState.value
        val available = state.availableAudioTypes
        if (available.size < 2) {
            onUnavailable()
            return
        }
        val currentIdx = available.indexOf(state.activeAudioCode())
        val next = available[(currentIdx + 1).mod(available.size)]
        setSelectedAudio(
            audio = next,
            persistPreference = (next == "sub" || next == "dub"),
            resumePosMs = currentPositionMs.takeIf { it > 0L }
        )
    }

    private fun prepareServersForProvider(
        servers: List<VideoServer>,
        provider: AnimeProvider,
        audioOverride: String? = null
    ): List<VideoServer> {
        val priority = listOf(
            "streamwish",
            "vidhide",
            "filemoon",
            "voe",
            "ok.ru",
            "okru",
            "mp4upload",
            "mixdrop",
            "dood",
            "streamtape",
            "yourupload",
            "mega"
        )
        val activeAudio = (audioOverride ?: _uiState.value.selectedAudio).let { current ->
            if (current == "sub" || current == "dub" || current == "castellano") {
                current
            } else {
                val pref = userPreferences.value.preferredAudio.lowercase()
                if (pref == "sub" || pref == "dub") pref else "all"
            }
        }
        val preferred = repository.getPreferredServerName(provider)
        return servers.sortedWith(
            compareBy<VideoServer> { server ->
                when (activeAudio) {
                    "dub" -> when (server.audioType.lowercase()) {
                        "dub" -> 0
                        "" -> 1
                        "castellano" -> 2
                        else -> 3
                    }
                    "castellano" -> when (server.audioType.lowercase()) {
                        "castellano" -> 0
                        "" -> 1
                        "dub" -> 2
                        else -> 3
                    }
                    "sub" -> when (server.audioType.lowercase()) {
                        "sub" -> 0
                        "" -> 1
                        else -> 2
                    }
                    else -> 0
                }
            }.thenBy { server ->
                val lower = "${server.name} ${server.decodedEmbedUrl}".lowercase()
                if (preferred != null && (server.name.trim().lowercase() == preferred || lower.contains(preferred))) {
                    -1
                } else {
                    val idx = priority.indexOfFirst { lower.contains(it) }
                    if (idx >= 0) idx else priority.size
                }
            }
        )
    }

    suspend fun publishShort(
        user: com.google.firebase.auth.FirebaseUser,
        startPositionMs: Long,
        endPositionMs: Long,
        caption: String,
        spoiler: Boolean
    ): Result<String> {
        val communityRepo = repository.createCommunityRepository()
            ?: return Result.failure(IllegalStateException("Servicio de comunidad no disponible."))
        val state = _uiState.value
        val activeProfile = runCatching {
            repository.activeProfile?.firstOrNull()
        }.getOrNull()
        val avatarKey = activeProfile?.avatarKey.orEmpty().ifBlank { "kitsune" }
        val detail = runCatching {
            repository.getAnimeDetail(state.slug, state.provider).getOrNull()
        }.getOrNull()
        return communityRepo.createShort(
            user = user,
            authorAvatarKey = avatarKey,
            animeSlug = state.slug,
            animeTitle = detail?.title?.takeIf { it.isNotBlank() } ?: state.animeTitle,
            coverUrl = detail?.coverUrl?.takeIf { it.isNotBlank() } ?: state.coverUrl,
            providerId = state.provider.id,
            episodeNumber = state.episodeNumber,
            episodeUrl = state.episodeUrl,
            startPositionMs = startPositionMs,
            endPositionMs = endPositionMs,
            caption = caption,
            synopsis = detail?.synopsis.orEmpty(),
            genres = detail?.genres.orEmpty().take(5),
            seasonLabel = detail?.airedInfo.orEmpty().ifBlank { detail?.status.orEmpty() },
            spoiler = spoiler,
            authorNameOverride = activeProfile?.name.orEmpty()
        )
    }
}
