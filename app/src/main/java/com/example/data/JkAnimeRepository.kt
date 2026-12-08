package com.example.data

import android.content.Context
import com.example.ads.EpisodeAdCadence
import com.example.ads.EpisodeAdCadenceResult
import com.example.model.AnimeDetail
import com.example.model.AnimeNewsArticle
import com.example.model.AnimeNewsDetail
import com.example.model.AnimeNewsPage
import com.example.model.AnimeProvider
import com.example.model.AnimeRelation
import com.example.model.AnimeSchedule
import com.example.model.AnimeSummary
import com.example.model.AppColorTheme
import com.example.model.CloudSyncState
import com.example.model.CustomAnimeCollection
import com.example.model.DirectoryFilter
import com.example.model.DirectoryPage
import com.example.model.EpisodeItem
import com.example.model.EpisodePageRange
import com.example.model.FavoriteAnime
import com.example.model.GlobalSearchPage
import com.example.model.HomeFeed
import com.example.model.HomeSupplementarySections
import com.example.model.KitsuneJson
import com.example.model.NewsCategory
import com.example.model.ResolvedVideo
import com.example.model.ScheduleDay
import com.example.model.ScheduleItem
import com.example.model.UserPreferences
import com.example.model.UserProfile
import com.example.model.VideoServer
import com.example.model.WatchHistoryEntry
import com.example.model.WatchStatus
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import com.example.widget.WidgetSnapshotStore
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.jsoup.Jsoup
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

class JkAnimeRepository(context: Context? = null) {

    val httpClient = JkAnimeHttpClient()
    val cloudflareBridge = CloudflareWebBridge(httpClient).also { bridge ->
        httpClient.webFetchHandler = { url, referer ->
            bridge.fetchAutomatically(url, referer)
        }
        httpClient.webRenderedHandler = { url, referer, hasRenderedContent ->
            bridge.fetchRenderedPageHtml(url, referer, hasRenderedContent)
        }
        httpClient.webSniffHandler = { url, referer ->
            bridge.sniffDirectMediaUrl(url, referer)
        }
    }
    private val streamResolver = VideoStreamResolver(httpClient)
    private val appContext = context?.applicationContext
    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val historyStore = appContext?.let { WatchHistoryStore(it) }
    private val favoritesStore = appContext?.let { FavoritesStore(it) }
    private val profileStore = appContext?.let { ProfileStore(it) }
    private val collectionsStore = appContext?.let { CustomCollectionsStore(it) }
    private val preferencesStore = appContext?.let { UserPreferencesStore(it) }
    private val episodeDownloadStore = appContext?.let { com.example.downloads.EpisodeDownloadStore(it) }
    val offlineDownloadManager = appContext?.let { ctx ->
        episodeDownloadStore?.let { store ->
            com.example.downloads.OfflineDownloadManager(
                context = ctx,
                okHttpClient = httpClient.okHttpClient,
                store = store,
                streamResolver = { slug, episodeNum, provider, epUrl, excludedServerKeys ->
                    resolveEpisodeStream(slug, episodeNum, provider, epUrl, excludedServerKeys)
                }
            )
        }
    }

    init {
        if (preferencesStore != null && offlineDownloadManager != null) {
            repositoryScope.launch {
                preferencesStore.preferencesFlow
                    .map { it.downloadsWifiOnly }
                    .distinctUntilChanged()
                    .collect { wifiOnly ->
                        offlineDownloadManager.setWifiOnly(wifiOnly)
                    }
            }
        }
    }

    fun requireAppContext(): Context =
        appContext ?: throw IllegalStateException("App context is unavailable")

    fun createCommunityRepository(): com.example.community.CommunityRepository? = appContext?.let { ctx ->
        runCatching {
            if (FirebaseApp.getApps(ctx).isNotEmpty() || FirebaseApp.initializeApp(ctx) != null) {
                com.example.community.CommunityRepository(ctx)
            } else {
                null
            }
        }.getOrNull()
    }

    suspend fun resolveEpisodeStream(
        slug: String,
        episodeNumber: Int,
        provider: AnimeProvider,
        episodeUrl: String = "",
        excludedServerKeys: Set<String> = emptySet()
    ): Result<ResolvedVideo> = runCatching {
        val info = getEpisodePlaybackInfo(slug, episodeNumber, provider, episodeUrl).getOrThrow()
        val epUrl = info.resolvedEpisodeUrl.ifBlank {
            resolveEpisodeUrl(slug, episodeNumber, provider, episodeUrl)
        }
        val candidates = prioritizeDownloadServers(info.servers, provider)
            .filter { it.decodedEmbedUrl.isNotBlank() || it.rawUrl.isNotBlank() }
            .filter { server ->
                if (excludedServerKeys.isEmpty()) return@filter true
                val name = server.name.trim().lowercase()
                val embed = (server.decodedEmbedUrl.ifBlank { server.rawUrl }).trim().lowercase()
                excludedServerKeys.none { key ->
                    key.startsWith("$name|$embed|") || (embed.isNotBlank() && key.contains("|$embed|"))
                }
            }
        if (candidates.isEmpty()) {
            throw IllegalStateException("No hay servidores descargables disponibles para este episodio.")
        }

        // Phase 1: fast static HTTP extraction across prioritized servers
        for (server in candidates) {
            val resolved = runCatching {
                withTimeoutOrNull(8_500L) {
                    streamResolver.resolve(
                        server = server,
                        episodePageUrl = epUrl,
                        providerBaseUrl = provider.baseUrl,
                        allowWebSniff = false,
                        forceWebSniff = false
                    )
                }
            }.getOrNull()
            if (resolved != null && resolved.isDirectStream && !resolved.streamUrl.isNullOrBlank()) {
                val host = com.example.downloads.OfflineMediaEngine.extractHost(resolved.streamUrl).orEmpty()
                val candidateKey = "${resolved.serverName.trim().lowercase()}|${resolved.embedUrl.trim().lowercase()}|$host"
                if (candidateKey !in excludedServerKeys) {
                    return@runCatching resolved
                }
            }
        }

        // Phase 2: fallback live WebView stream sniffer across top candidates
        for (server in candidates.take(4)) {
            val resolved = runCatching {
                withTimeoutOrNull(14_000L) {
                    streamResolver.resolve(
                        server = server,
                        episodePageUrl = epUrl,
                        providerBaseUrl = provider.baseUrl,
                        allowWebSniff = true,
                        forceWebSniff = false
                    )
                }
            }.getOrNull()
            if (resolved != null && resolved.isDirectStream && !resolved.streamUrl.isNullOrBlank()) {
                val host = com.example.downloads.OfflineMediaEngine.extractHost(resolved.streamUrl).orEmpty()
                val candidateKey = "${resolved.serverName.trim().lowercase()}|${resolved.embedUrl.trim().lowercase()}|$host"
                if (candidateKey !in excludedServerKeys) {
                    return@runCatching resolved
                }
            }
        }

        throw IllegalStateException("Ningún servidor ofreció un enlace directo descargable.")
    }

    private fun prioritizeDownloadServers(
        servers: List<VideoServer>,
        provider: AnimeProvider
    ): List<VideoServer> {
        val priority = listOf(
            "ok.ru", "okru", "mp4upload", "voe", "streamwish", "filemoon",
            "vidhide", "streamtape", "mixdrop", "dood", "yourupload"
        )
        return servers.sortedBy { server ->
            val lower = "${server.name} ${server.decodedEmbedUrl}".lowercase()
            val idx = priority.indexOfFirst { lower.contains(it) }
            if (idx >= 0) idx else priority.size
        }
    }
    private val cloudSyncRepo: CloudSyncRepository? = appContext?.let { ctx ->
        runCatching {
            if (FirebaseApp.getApps(ctx).isNotEmpty() || FirebaseApp.initializeApp(ctx) != null) {
                CloudSyncRepository(ctx)
            } else {
                null
            }
        }.getOrNull()
    }
    private val cloudSyncMutex = Mutex()
    private val lastCloudHistorySyncAt = ConcurrentHashMap<String, Long>()

    private val _cloudSyncState = MutableStateFlow(CloudSyncState())
    val cloudSyncState: StateFlow<CloudSyncState> = _cloudSyncState.asStateFlow()

    private val _selectedProvider = MutableStateFlow(AnimeProvider.ANIMEGRATIS)
    val selectedProvider: StateFlow<AnimeProvider> = _selectedProvider.asStateFlow()

    private val _pendingExploreGenre = MutableStateFlow<Pair<AnimeProvider, String>?>(null)
    val pendingExploreGenre: StateFlow<Pair<AnimeProvider, String>?> = _pendingExploreGenre.asStateFlow()

    private val _pendingExploreFilter = MutableStateFlow<DirectoryFilter?>(null)
    val pendingExploreFilter: StateFlow<DirectoryFilter?> = _pendingExploreFilter.asStateFlow()

    private val coverCache = ConcurrentHashMap<String, String>()
    private val detailAudioCache = ConcurrentHashMap<String, Pair<Boolean, Boolean>>()
    private val episodeUrlCache = ConcurrentHashMap<String, Map<Int, String>>()
    private val maxEpisodeCache = ConcurrentHashMap<String, Int>()
    private val detailKnownExhaustiveCache = ConcurrentHashMap<String, Boolean>()
    @Volatile
    private var jkDirectoryFilterOptions: JkAnimeParser.DirectoryFilterOptions? = null
    private val jkFilterOptionsMutex = Mutex()
    @Volatile
    private var lastHomeHtmlCache: Pair<Long, String>? = null
    private val discoveredSectionUrls = ConcurrentHashMap<String, String>()
    private val discoveredGenreUrls = ConcurrentHashMap<String, String>()
    private val unfilteredDirectoryBaseline = ConcurrentHashMap<String, List<String>>()
    @Volatile
    private var learnedGenreParam: String? = null
    @Volatile
    private var learnedGenrePathPrefix: String? = null
    private data class TimedCacheEntry<T>(val value: T, val cachedAtMs: Long)

    private val supplementarySectionsCache = ConcurrentHashMap<AnimeProvider, TimedCacheEntry<HomeSupplementarySections>>()
    private val homeFeedCache = ConcurrentHashMap<AnimeProvider, TimedCacheEntry<HomeFeed>>()
    private val scheduleCache = ConcurrentHashMap<AnimeProvider, TimedCacheEntry<AnimeSchedule>>()
    private val animeDetailCache = ConcurrentHashMap<String, TimedCacheEntry<AnimeDetail>>()
    private val episodesPageCache = ConcurrentHashMap<String, TimedCacheEntry<JkAnimeParser.EpisodePageResult>>()
    private val relationsCache = ConcurrentHashMap<String, TimedCacheEntry<List<AnimeRelation>>>()
    private val newsCache = ConcurrentHashMap<String, TimedCacheEntry<AnimeNewsPage>>()
    private val newsDetailCache = ConcurrentHashMap<String, TimedCacheEntry<AnimeNewsDetail>>()
    private val wpCategoryIdsCache = ConcurrentHashMap<String, Int>()
    private val wpCategoryMutex = Mutex()
    private val hasHandledFirstEpisodeInSession = java.util.concurrent.atomic.AtomicBoolean(false)

    // Bidirectional cache mapping "providerId:slug" -> counterpart slug ("" = verified absent in session)
    private val pairedCounterpartSlugCache = ConcurrentHashMap<String, String>()

    private val pairedPrefs
        get() = appContext?.getSharedPreferences("kitsune_paired_anime_cache", Context.MODE_PRIVATE)

    private val playerPrefs
        get() = appContext?.getSharedPreferences("kitsune_player_prefs", Context.MODE_PRIVATE)

    init {
        hydratePairedAnimeCacheFromDisk()
    }

    private fun hydratePairedAnimeCacheFromDisk() {
        val prefs = pairedPrefs ?: return
        runCatching {
            for ((subSlug, rawDub) in prefs.all) {
                val dubSlug = rawDub as? String ?: continue
                if (subSlug.isNotBlank() && dubSlug.isNotBlank()) {
                    pairedCounterpartSlugCache["${AnimeProvider.ANIMEGRATIS.id}:$subSlug"] = dubSlug
                    pairedCounterpartSlugCache["${AnimeProvider.ANIMEGRATIS.id}:$dubSlug"] = subSlug
                }
            }
        }
    }

    fun registerPairedAnime(subSlug: String, dubSlug: String) {
        val cleanSub = subSlug.trim()
        val cleanDub = dubSlug.trim()
        if (cleanSub.isBlank() || cleanDub.isBlank()) return
        val prev = pairedCounterpartSlugCache.put("${AnimeProvider.ANIMEGRATIS.id}:$cleanSub", cleanDub)
        if (cleanDub != cleanSub) {
            pairedCounterpartSlugCache["${AnimeProvider.ANIMEGRATIS.id}:$cleanDub"] = cleanSub
        }
        if (prev != cleanDub) {
            runCatching {
                val prefs = pairedPrefs ?: return@runCatching
                val editor = prefs.edit()
                if (prefs.all.size > 800) {
                    prefs.all.keys.take(150).forEach { editor.remove(it) }
                }
                editor.putString(cleanSub, cleanDub).apply()
            }
        }
    }

    fun getCachedCounterpartSlug(provider: AnimeProvider, slug: String): String? {
        val key = "${provider.id}:${slug.trim()}"
        return pairedCounterpartSlugCache[key]?.takeIf { it.isNotBlank() }
    }

    fun savePreferredServerName(provider: AnimeProvider, serverName: String) {
        val clean = serverName.trim().lowercase()
        if (clean.isBlank() || clean == "descarga offline") return
        runCatching {
            playerPrefs?.edit()?.putString("pref_server_${provider.id}", clean)?.apply()
        }
    }

    fun getPreferredServerName(provider: AnimeProvider): String? =
        runCatching {
            playerPrefs?.getString("pref_server_${provider.id}", null)?.takeIf { it.isNotBlank() }
        }.getOrNull()

    private fun registerPairsFromSummaries(items: List<AnimeSummary>) {
        items.forEach { item ->
            if (item.pairedSubSlug.isNotBlank() && item.pairedDubSlug.isNotBlank()) {
                registerPairedAnime(item.pairedSubSlug, item.pairedDubSlug)
            }
        }
    }

    private fun registerPairsFromGlobalItems(items: List<com.example.model.GlobalSearchItem>) {
        items.forEach { item ->
            val sub = item.jkAnime?.slug.orEmpty()
            val dub = item.latAnime?.slug.orEmpty()
            if (sub.isNotBlank() && dub.isNotBlank()) {
                registerPairedAnime(sub, dub)
            }
        }
    }

    fun getCachedHomeSupplementarySections(provider: AnimeProvider): HomeSupplementarySections? =
        supplementarySectionsCache[provider]?.value

    fun getCachedUnifiedHomeSupplementarySections(): HomeSupplementarySections? =
        supplementarySectionsCache[AnimeProvider.ANIMEGRATIS]?.value

    fun trimMemoryCaches() {
        coverCache.clear()
        animeDetailCache.clear()
        episodesPageCache.clear()
        relationsCache.clear()
        newsCache.clear()
        newsDetailCache.clear()
        episodeUrlCache.clear()
        lastHomeHtmlCache = null
        httpClient.clearUnlockedHtmlCache()
    }

    init {
        if (cloudSyncRepo != null) {
            val auth = runCatching { Firebase.auth }.getOrNull()
            if (auth != null) {
                repositoryScope.launch {
                    var hadAuthenticatedUser = auth.currentUser != null
                    auth.authStateFlow().collect { user ->
                        if (user == null) {
                            _cloudSyncState.value = CloudSyncState(
                                isSignedIn = false,
                                userEmail = "",
                                userName = ""
                            )
                            if (hadAuthenticatedUser) {
                                hadAuthenticatedUser = false
                                preferencesStore?.clearAdFreeEntitlement()
                            }
                        } else {
                            hadAuthenticatedUser = true
                            _cloudSyncState.value = _cloudSyncState.value.copy(
                                isSignedIn = true,
                                userEmail = user.email.orEmpty(),
                                userName = user.displayName.orEmpty().ifBlank { user.email.orEmpty() },
                                errorMessage = null
                            )
                            syncWithCloudNow()
                        }
                    }
                }
            }
        }
    }

    private fun currentSignedInUserId(): String? {
        if (cloudSyncRepo == null) return null
        return runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
    }

    suspend fun syncWithCloudNow(): Result<CloudSyncResult> = cloudSyncMutex.withLock {
        val repo = cloudSyncRepo ?: return@withLock Result.failure(
            IllegalStateException("Servicio de nube no disponible en este dispositivo.")
        )
        val user = runCatching { Firebase.auth.currentUser }.getOrNull()
            ?: return@withLock Result.failure(
                IllegalStateException("Inicia sesión con Google para sincronizar.")
            )
        _cloudSyncState.value = _cloudSyncState.value.copy(
            isSignedIn = true,
            userEmail = user.email.orEmpty(),
            userName = user.displayName.orEmpty().ifBlank { user.email.orEmpty() },
            isSyncing = true,
            errorMessage = null
        )
        val localProfiles = profileStore?.backfillMissingCloudAvatars().orEmpty()
        val localFavs = favoritesStore?.favoritesFlow?.firstOrNull().orEmpty()
        val localHist = historyStore?.historyFlow?.firstOrNull().orEmpty()
        val result = repo.syncAll(user.uid, localProfiles, localFavs, localHist)
        result.onSuccess { syncRes ->
            profileStore?.mergeFromCloud(syncRes.mergedProfiles)
            favoritesStore?.mergeFromCloud(syncRes.mergedFavorites)
            historyStore?.mergeFromCloud(syncRes.mergedHistory)
            val cloudEnt = syncRes.cloudAdFreeEntitlement
            if (cloudEnt != null && cloudEnt.adFree) {
                val restoredOrderId = cloudEnt.orderId.ifBlank { "paypal_restored" }
                preferencesStore?.setPayPalAdFreeVerified(restoredOrderId, ownerUid = user.uid)
            } else {
                val localPrefs = preferencesStore?.preferencesFlow?.firstOrNull()
                if (localPrefs?.isAdFree == true) {
                    if (localPrefs.adFreeOwnerUid.isBlank() || localPrefs.adFreeOwnerUid == user.uid) {
                        val orderIdToPush = localPrefs.payPalOrderId.ifBlank { "paypal_${user.uid.take(10)}" }
                        val pushRes = repo.upsertAdFreeEntitlement(
                            userId = user.uid,
                            paymentMethod = "paypal",
                            orderId = orderIdToPush,
                            amountUsd = "2.00",
                            currencyCode = "USD"
                        )
                        if (pushRes.isSuccess) {
                            preferencesStore?.setPayPalAdFreeVerified(orderIdToPush, ownerUid = user.uid)
                        }
                    } else {
                        preferencesStore?.clearAdFreeEntitlement()
                    }
                }
            }
            _cloudSyncState.value = _cloudSyncState.value.copy(
                isSyncing = false,
                lastSyncedAtMillis = System.currentTimeMillis(),
                syncedProfilesCount = syncRes.totalProfiles,
                syncedFavoritesCount = syncRes.totalFavorites,
                syncedHistoryCount = syncRes.totalHistory,
                errorMessage = null
            )
        }.onFailure { err ->
            _cloudSyncState.value = _cloudSyncState.value.copy(
                isSyncing = false,
                errorMessage = err.localizedMessage ?: "Error al sincronizar respaldo"
            )
        }
        return@withLock result
    }

    fun setSelectedProvider(provider: AnimeProvider) {
        _selectedProvider.value = provider
    }

    fun requestExploreGenre(provider: AnimeProvider, rawGenre: String) {
        val slug = normalizeGenreKey(rawGenre)
        if (slug.isNotBlank()) {
            _pendingExploreGenre.value = provider to slug
            _pendingExploreFilter.value = DirectoryFilter(provider = provider, genre = slug, page = 1)
        }
        _selectedProvider.value = provider
    }

    fun requestExploreCategory(
        provider: AnimeProvider,
        status: String = "",
        type: String = "",
        genre: String = ""
    ) {
        val normalizedGenre = if (genre.isNotBlank()) normalizeGenreKey(genre) else ""
        _pendingExploreFilter.value = DirectoryFilter(
            provider = provider,
            status = status,
            type = type,
            genre = normalizedGenre,
            page = 1
        )
        _selectedProvider.value = provider
    }

    fun requestExploreSearch(query: String) {
        val clean = query.trim()
        if (clean.isNotBlank()) {
            _pendingExploreFilter.value = DirectoryFilter(
                provider = _selectedProvider.value,
                query = clean,
                page = 1
            )
        }
    }

    fun consumePendingExploreGenre() {
        _pendingExploreGenre.value = null
    }

    fun consumePendingExploreFilter() {
        _pendingExploreFilter.value = null
        _pendingExploreGenre.value = null
    }

    val profiles: Flow<List<UserProfile>>?
        get() = profileStore?.profilesFlow

    val activeProfile: Flow<UserProfile>?
        get() = profileStore?.activeProfileFlow

    val userPreferences: Flow<UserPreferences>?
        get() = preferencesStore?.preferencesFlow

    suspend fun setOnboardingCompleted(completed: Boolean = true) {
        preferencesStore?.setOnboardingCompleted(completed)
    }

    suspend fun setColorTheme(theme: AppColorTheme) {
        preferencesStore?.setColorTheme(theme)
        appContext?.let { ctx ->
            WidgetSnapshotStore.updateTheme(ctx, colorTheme = theme)
        }
    }

    suspend fun setAmoledBlack(enabled: Boolean) {
        preferencesStore?.setAmoledBlack(enabled)
        appContext?.let { ctx ->
            WidgetSnapshotStore.updateTheme(ctx, amoledBlack = enabled)
        }
    }

    suspend fun setAppWallpaper(source: String) {
        val store = preferencesStore ?: return
        val clean = source.trim()
        val previous = store.preferencesFlow.firstOrNull()?.appWallpaperUri.orEmpty()
        store.setAppWallpaper(clean)
        if (previous.isNotBlank() && previous != clean) {
            appContext?.let { ctx ->
                AppWallpaperStorage.deleteLocalWallpaper(ctx, previous)
            }
        }
    }

    suspend fun setAppWallpaperDimAlpha(dimAlpha: Float) {
        preferencesStore?.setAppWallpaperDimAlpha(dimAlpha)
    }

    suspend fun setAutoPlayNext(enabled: Boolean) {
        preferencesStore?.setAutoPlayNext(enabled)
    }

    suspend fun setAutoSkipOpening(enabled: Boolean) {
        preferencesStore?.setAutoSkipOpening(enabled)
    }

    suspend fun setPremiereAlertsEnabled(enabled: Boolean) {
        preferencesStore?.setPremiereAlertsEnabled(enabled)
    }

    suspend fun setDownloadsWifiOnly(enabled: Boolean) {
        preferencesStore?.setDownloadsWifiOnly(enabled)
        offlineDownloadManager?.setWifiOnly(enabled)
    }

    suspend fun setPreferredAudio(audio: String) {
        preferencesStore?.setPreferredAudio(audio)
    }

    suspend fun togglePremiereFollow(providerId: String, slug: String): Boolean {
        val key = CustomAnimeCollection.buildAnimeKey(providerId, slug)
        val enabled = preferencesStore?.toggleFollowedPremiereAnime(key) ?: false
        repositoryScope.launch {
            syncPremiereScheduleAlerts(fetchIfMissing = enabled)
        }
        return enabled
    }

    suspend fun syncPremiereScheduleAlerts(fetchIfMissing: Boolean = false) {
        val ctx = appContext ?: return
        val prefs = preferencesStore?.preferencesFlow?.firstOrNull() ?: UserPreferences()
        val followedKeys = prefs.followedPremiereAnimes.map { it.lowercase() }.toSet()
        if (!prefs.premiereAlertsEnabled && followedKeys.isEmpty()) {
            com.example.notifications.PremiereAlertScheduler.cancelPeriodic(ctx)
            return
        }
        com.example.notifications.PremiereAlertScheduler.schedulePeriodic(ctx)

        val favorites = favoritesStore?.favoritesFlow?.firstOrNull().orEmpty()
        val trackedFavKeys = if (prefs.premiereAlertsEnabled) {
            favorites.filter {
                it.watchStatus == WatchStatus.WATCHING || it.watchStatus == WatchStatus.PLAN_TO_WATCH
            }.map { "${it.providerId}:${it.animeSlug}".lowercase() }.toSet()
        } else {
            emptySet()
        }

        val allNeededKeys = followedKeys + trackedFavKeys
        if (allNeededKeys.isEmpty()) return

        val neededProviders = setOf(AnimeProvider.ANIMEGRATIS)

        if (fetchIfMissing) {
            for (prov in neededProviders) {
                val cached = scheduleCache[prov]
                if (cached == null || System.currentTimeMillis() - cached.cachedAtMs > 60 * 60_000L) {
                    getSchedule(prov)
                }
            }
        }

        val schedules = neededProviders.mapNotNull { scheduleCache[it]?.value }
        if (schedules.isNotEmpty()) {
            com.example.notifications.PremiereAlertScheduler.syncFromSchedules(
                context = ctx,
                schedules = schedules,
                followedKeys = followedKeys,
                trackedFavoriteKeys = trackedFavKeys
            )
        }
    }

    suspend fun markCommunityPostRepliesSeen(postId: String, repliesCount: Int) {
        preferencesStore?.markCommunityPostRepliesSeen(postId, repliesCount)
    }

    suspend fun recordNotifiedPremiereKeys(keys: List<String>) {
        preferencesStore?.recordNotifiedPremiereKeys(keys)
    }

    private suspend fun activeProfileId(): String =
        profileStore?.activeProfileFlow?.firstOrNull()?.id ?: ProfileStore.DEFAULT_PROFILE_ID

    suspend fun recordSearchQuery(query: String) {
        preferencesStore?.recordSearchQuery(query, activeProfileId())
    }

    suspend fun removeSearchQuery(query: String) {
        preferencesStore?.removeSearchQuery(query, activeProfileId())
    }

    suspend fun clearSearchQueries() {
        preferencesStore?.clearSearchQueries(activeProfileId())
    }

    suspend fun setAdFreeWelcomeSeen(seen: Boolean = true) {
        preferencesStore?.setAdFreeWelcomeSeen(seen)
    }

    suspend fun setAdFreePurchased(enabled: Boolean) {
        preferencesStore?.setAdFreePurchased(enabled)
        if (enabled) {
            val uid = currentSignedInUserId()
            val syncRepo = cloudSyncRepo
            if (uid != null && syncRepo != null) {
                repositoryScope.launch {
                    syncRepo.upsertAdFreeEntitlement(
                        userId = uid,
                        paymentMethod = "google_play",
                        orderId = "google_play_entitlement",
                        amountUsd = "2.00",
                        currencyCode = "USD"
                    )
                }
            }
        }
    }

    suspend fun recordVerifiedPayPalPurchase(
        orderId: String,
        amountUsd: String,
        currencyCode: String = "USD"
    ) {
        val uid = currentSignedInUserId().orEmpty()
        preferencesStore?.setPayPalAdFreeVerified(orderId, ownerUid = uid)
        val syncRepo = cloudSyncRepo
        if (uid.isNotBlank() && syncRepo != null) {
            syncRepo.upsertAdFreeEntitlement(
                userId = uid,
                paymentMethod = "paypal",
                orderId = orderId,
                amountUsd = amountUsd,
                currencyCode = currencyCode
            )
        }
    }

    suspend fun recordEpisodeStartedForAdCadence(): EpisodeAdCadenceResult {
        val isAdFree = preferencesStore?.preferencesFlow?.firstOrNull()?.isAdFree == true
        if (isAdFree) {
            return EpisodeAdCadenceResult(
                totalEpisodesCount = 0,
                shouldShowAd = false,
                episodesInCycle = 0,
                episodesUntilNextAd = 0
            )
        }
        val isFirstInSession = hasHandledFirstEpisodeInSession.compareAndSet(false, true)
        val nextCount = if (isFirstInSession) {
            preferencesStore?.resetEpisodesWatchedForAdsToFirst() ?: 1
        } else {
            preferencesStore?.incrementEpisodesWatchedForAds() ?: 1
        }
        return EpisodeAdCadence.evaluate(nextCount)
    }

    val watchHistory: Flow<List<WatchHistoryEntry>>?
        get() = when {
            historyStore != null && profileStore != null ->
                combine(profileStore.activeProfileFlow, historyStore.historyFlow) { profile, entries ->
                    entries.filter { it.profileId == profile.id }
                }
            historyStore != null -> historyStore.historyFlow
            else -> null
        }

    val favorites: Flow<List<FavoriteAnime>>?
        get() = when {
            favoritesStore != null && profileStore != null ->
                combine(profileStore.activeProfileFlow, favoritesStore.favoritesFlow) { profile, entries ->
                    entries.filter { it.profileId == profile.id }
                }
            favoritesStore != null -> favoritesStore.favoritesFlow
            else -> null
        }

    val collections: Flow<List<CustomAnimeCollection>>?
        get() = when {
            collectionsStore != null && profileStore != null ->
                combine(profileStore.activeProfileFlow, collectionsStore.collectionsFlow) { profile, entries ->
                    entries.filter { it.profileId == profile.id }
                }
            collectionsStore != null -> collectionsStore.collectionsFlow
            else -> null
        }

    suspend fun createCollection(name: String): CustomAnimeCollection? {
        val currentProfileId = profileStore?.activeProfileFlow?.firstOrNull()?.id
            ?: ProfileStore.DEFAULT_PROFILE_ID
        return collectionsStore?.createCollection(currentProfileId, name)
    }

    suspend fun deleteCollection(collectionId: String) {
        collectionsStore?.deleteCollection(collectionId)
    }

    suspend fun toggleAnimeInCollection(collectionId: String, providerId: String, slug: String): Boolean {
        val key = CustomAnimeCollection.buildAnimeKey(providerId, slug)
        return collectionsStore?.toggleAnimeInCollection(collectionId, key) ?: false
    }

    suspend fun toggleFavorite(detail: AnimeDetail): Boolean {
        val currentProfileId = profileStore?.activeProfileFlow?.firstOrNull()?.id
            ?: ProfileStore.DEFAULT_PROFILE_ID
        val entry = FavoriteAnime(
            animeSlug = detail.slug,
            animeTitle = detail.title,
            coverUrl = detail.coverUrl,
            type = detail.type,
            status = detail.status,
            totalEpisodesText = detail.totalEpisodesText,
            providerId = detail.provider.id,
            profileId = currentProfileId,
            genres = detail.genres.take(6)
        )
        val isNowFavorite = favoritesStore?.toggleFavorite(entry) ?: false
        val uid = currentSignedInUserId()
        val syncRepo = cloudSyncRepo
        if (uid != null && syncRepo != null) {
            repositoryScope.launch {
                if (isNowFavorite) {
                    val saved = favoritesStore?.favoritesFlow?.firstOrNull()?.firstOrNull {
                        it.profileId == currentProfileId &&
                            it.providerId == detail.provider.id &&
                            it.animeSlug == detail.slug
                    } ?: entry
                    syncRepo.upsertFavorite(uid, saved)
                } else {
                    syncRepo.deleteFavorite(uid, currentProfileId, detail.provider.id, detail.slug)
                }
            }
        }
        return isNowFavorite
    }

    suspend fun removeFavorite(slug: String, providerId: String) {
        val currentProfileId = profileStore?.activeProfileFlow?.firstOrNull()?.id
            ?: ProfileStore.DEFAULT_PROFILE_ID
        favoritesStore?.removeFavorite(currentProfileId, providerId, slug)
        val uid = currentSignedInUserId()
        val syncRepo = cloudSyncRepo
        if (uid != null && syncRepo != null) {
            repositoryScope.launch {
                syncRepo.deleteFavorite(uid, currentProfileId, providerId, slug)
            }
        }
    }

    suspend fun updateFavoriteStatus(slug: String, providerId: String, status: WatchStatus) {
        val currentProfileId = profileStore?.activeProfileFlow?.firstOrNull()?.id
            ?: ProfileStore.DEFAULT_PROFILE_ID
        favoritesStore?.updateWatchStatus(currentProfileId, providerId, slug, status)
        val uid = currentSignedInUserId()
        val syncRepo = cloudSyncRepo
        if (uid != null && syncRepo != null) {
            repositoryScope.launch {
                val updated = favoritesStore?.favoritesFlow?.firstOrNull()?.firstOrNull {
                    it.profileId == currentProfileId &&
                        it.providerId == providerId &&
                        it.animeSlug == slug
                }
                if (updated != null) {
                    syncRepo.upsertFavorite(uid, updated)
                }
            }
        }
    }

    suspend fun markAnimeCompleted(
        slug: String,
        provider: AnimeProvider,
        title: String,
        coverUrl: String,
        totalEpisodes: Int = 0,
        genres: List<String> = emptyList()
    ) {
        val currentProfileId = profileStore?.activeProfileFlow?.firstOrNull()?.id
            ?: ProfileStore.DEFAULT_PROFILE_ID
        val cachedGenres = genres.ifEmpty {
            animeDetailCache["${provider.id}:$slug"]?.value?.genres.orEmpty().take(6)
        }
        val entry = FavoriteAnime(
            animeSlug = slug,
            animeTitle = title.ifBlank { slug },
            coverUrl = coverUrl,
            totalEpisodesText = if (totalEpisodes > 0) totalEpisodes.toString() else "",
            providerId = provider.id,
            profileId = currentProfileId,
            watchStatus = WatchStatus.COMPLETED,
            genres = cachedGenres
        )
        favoritesStore?.upsertFavorite(entry)
        val uid = currentSignedInUserId()
        val syncRepo = cloudSyncRepo
        if (uid != null && syncRepo != null) {
            repositoryScope.launch {
                val saved = favoritesStore?.favoritesFlow?.firstOrNull()?.firstOrNull {
                    it.profileId == currentProfileId &&
                        it.providerId == provider.id &&
                        it.animeSlug == slug
                } ?: entry
                syncRepo.upsertFavorite(uid, saved)
            }
        }
    }

    fun getCachedGenresForAnime(slug: String, provider: AnimeProvider): List<String> =
        animeDetailCache["${provider.id}:$slug"]?.value?.genres.orEmpty().take(6)

    fun getCachedGenresSnapshot(): Map<String, List<String>> =
        animeDetailCache.entries
            .mapNotNull { (key, entry) ->
                val list = entry.value.genres.take(6)
                if (list.isEmpty()) null else key to list
            }
            .toMap()

    suspend fun resolveGenresForAnimes(
        items: List<Pair<String, String>>,
        maxNetworkFetches: Int = 6
    ): Map<String, List<String>> {
        val result = getCachedGenresSnapshot().toMutableMap()
        var fetches = 0
        for ((providerId, slug) in items) {
            val key = "$providerId:$slug"
            if (!result[key].isNullOrEmpty()) continue
            if (fetches >= maxNetworkFetches) break
            fetches++
            val provider = AnimeProvider.fromId(providerId)
            val detail = runCatching {
                kotlinx.coroutines.withTimeoutOrNull(4_500L) {
                    getAnimeDetail(slug = slug, provider = provider).getOrNull()
                }
            }.getOrNull()
            val genres = detail?.genres.orEmpty().take(6)
            if (genres.isNotEmpty()) {
                result[key] = genres
            }
        }
        return result
    }

    suspend fun createProfile(
        name: String,
        avatarKey: String,
        customAvatarPath: String = "",
        pin: String = ""
    ): UserProfile? {
        val created = profileStore?.createProfile(
            name = name,
            avatarKey = avatarKey,
            preferredProviderId = _selectedProvider.value.id,
            customAvatarPath = customAvatarPath,
            pin = pin
        )
        if (created != null) {
            val uid = currentSignedInUserId()
            val syncRepo = cloudSyncRepo
            if (uid != null && syncRepo != null) {
                repositoryScope.launch {
                    syncRepo.upsertProfile(uid, created).onSuccess {
                        refreshSyncedProfileCount()
                    }
                }
            }
        }
        return created
    }

    suspend fun updateProfile(
        profileId: String,
        name: String,
        avatarKey: String,
        customAvatarPath: String = "",
        pinUpdate: com.example.model.ProfilePinUpdate = com.example.model.ProfilePinUpdate.Keep
    ) {
        val updated = profileStore?.updateProfile(
            profileId = profileId,
            name = name,
            avatarKey = avatarKey,
            customAvatarPath = customAvatarPath,
            pinUpdate = pinUpdate
        )
        if (updated != null) {
            val uid = currentSignedInUserId()
            val syncRepo = cloudSyncRepo
            if (uid != null && syncRepo != null) {
                repositoryScope.launch {
                    syncRepo.upsertProfile(uid, updated).onSuccess {
                        refreshSyncedProfileCount()
                    }
                }
            }
        }
    }

    suspend fun switchProfile(profileId: String) {
        profileStore?.switchProfile(profileId)
        syncWidgetContinueWatching(profileId)
    }

    suspend fun deleteProfile(profileId: String): Boolean {
        val deleted = profileStore?.deleteProfile(profileId) ?: false
        if (deleted) {
            historyStore?.clearProfile(profileId)
            favoritesStore?.clearProfile(profileId)
            collectionsStore?.clearProfile(profileId)
            preferencesStore?.clearProfileSearchQueries(profileId)
            val uid = currentSignedInUserId()
            val syncRepo = cloudSyncRepo
            if (uid != null && syncRepo != null) {
                repositoryScope.launch {
                    syncRepo.deleteProfile(uid, profileId).onSuccess {
                        refreshSyncedProfileCount()
                    }
                    syncRepo.clearProfileFavorites(uid, profileId)
                    syncRepo.clearProfileHistory(uid, profileId)
                }
            }
        }
        return deleted
    }

    private suspend fun refreshSyncedProfileCount() {
        val count = profileStore?.profilesFlow?.firstOrNull()?.size ?: return
        _cloudSyncState.value = _cloudSyncState.value.copy(
            syncedProfilesCount = count,
            lastSyncedAtMillis = System.currentTimeMillis()
        )
    }

    suspend fun getHomeFeed(
        provider: AnimeProvider = _selectedProvider.value,
        forceRefresh: Boolean = false
    ): Result<HomeFeed> {
        if (!forceRefresh) {
            val cached = homeFeedCache[provider]
            if (cached != null && System.currentTimeMillis() - cached.cachedAtMs < 120_000L) {
                return Result.success(cached.value)
            }
        }
        return runCatching {
            getJkAnimeHomeFeed()
        }.onSuccess { feed ->
            homeFeedCache[provider] = TimedCacheEntry(feed, System.currentTimeMillis())
            appContext?.let { ctx ->
                if (feed.latestEpisodes.isNotEmpty()) {
                    WidgetSnapshotStore.updateTodayPremieresFromEpisodes(ctx, feed.latestEpisodes)
                }
            }
        }
    }

    private suspend fun getJkAnimeHomeFeed(): HomeFeed {
        val base = AnimeProvider.ANIMEGRATIS.baseUrl
        var html = httpClient.fetchHtml("$base/", referer = "$base/")
        var feed = JkAnimeParser.parseHome(html)
        cacheKnownCovers(feed)

        // If static HTML was empty or incomplete, hydrate via headless WebView
        if (feed.latestEpisodes.isEmpty() && feed.airing.isEmpty() && feed.recentAdded.isEmpty()) {
            val rendered = runCatching {
                httpClient.fetchRenderedHtml("$base/", referer = "$base/") { candidate ->
                    val parsed = JkAnimeParser.parseHome(candidate)
                    parsed.latestEpisodes.isNotEmpty() || parsed.airing.isNotEmpty() || parsed.recentAdded.isNotEmpty()
                }
            }.getOrNull()
            if (!rendered.isNullOrBlank()) {
                html = rendered
                val renderedFeed = JkAnimeParser.parseHome(rendered)
                cacheKnownCovers(renderedFeed)
                feed = feed.copy(
                    featured = feed.featured.ifEmpty { renderedFeed.featured },
                    latestEpisodes = feed.latestEpisodes.ifEmpty { renderedFeed.latestEpisodes },
                    airing = feed.airing.ifEmpty { renderedFeed.airing },
                    recentAdded = feed.recentAdded.ifEmpty { renderedFeed.recentAdded }
                )
            }
        }
        lastHomeHtmlCache = System.currentTimeMillis() to html
        JkAnimeParser.discoverNavSectionUrls(html).forEach { (k, v) -> discoveredSectionUrls[k] = v }
        harvestGenreLinks(html)

        if (feed.airing.isEmpty()) {
            val emisionItems = browseDirectory(DirectoryFilter(status = "emision", provider = AnimeProvider.ANIMEGRATIS))
                .getOrNull()?.items.orEmpty()
            if (emisionItems.isNotEmpty()) {
                feed = feed.copy(airing = emisionItems.take(18))
            }
        }

        if (feed.recentAdded.isEmpty()) {
            val dirItems = browseDirectory(DirectoryFilter(provider = AnimeProvider.ANIMEGRATIS))
                .getOrNull()?.items.orEmpty()
            val airingSlugs = feed.airing.map { it.slug }.toSet()
            val distinctRecent = dirItems.filter { it.slug !in airingSlugs }.take(24)
            feed = feed.copy(recentAdded = distinctRecent.ifEmpty { dirItems.take(24) })
        }

        if (feed.featured.isEmpty()) {
            feed = feed.copy(featured = (feed.airing + feed.recentAdded).distinctBy { it.slug }.take(8))
        }

        cacheKnownCovers(feed)
        return applyCachedCovers(feed)
    }

    suspend fun getHomeSupplementarySections(
        provider: AnimeProvider = _selectedProvider.value,
        forceRefresh: Boolean = false
    ): HomeSupplementarySections {
        if (!forceRefresh) {
            val cached = supplementarySectionsCache[provider]
            if (cached != null && System.currentTimeMillis() - cached.cachedAtMs < 300_000L) {
                return cached.value
            }
        }
        val todayIndex = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK)
        val todayKey = when (todayIndex) {
            java.util.Calendar.MONDAY -> "lunes"
            java.util.Calendar.TUESDAY -> "martes"
            java.util.Calendar.WEDNESDAY -> "miercoles"
            java.util.Calendar.THURSDAY -> "jueves"
            java.util.Calendar.FRIDAY -> "viernes"
            java.util.Calendar.SATURDAY -> "sabado"
            else -> "domingo"
        }

        val cachedHomeHtml = lastHomeHtmlCache
            ?.takeIf { System.currentTimeMillis() - it.first < 300_000L }
            ?.second.orEmpty()
        val homeMovies = if (cachedHomeHtml.isNotBlank()) JkAnimeParser.parseHomeMovies(cachedHomeHtml) else emptyList()
        val homeCompleted = if (cachedHomeHtml.isNotBlank()) JkAnimeParser.parseHomeCompleted(cachedHomeHtml) else emptyList()

        val fresh = coroutineScope {
            val scheduleDeferred = async {
                withTimeoutOrNull(16_000L) {
                    runCatching { getSchedule(AnimeProvider.ANIMEGRATIS).getOrNull() }.getOrNull()
                }
            }
            val moviesDeferred = if (homeMovies.size >= 6) null else async {
                withTimeoutOrNull(35_000L) {
                    runCatching {
                        browseDirectory(DirectoryFilter(type = "peliculas", provider = AnimeProvider.ANIMEGRATIS))
                            .getOrNull()?.items.orEmpty()
                    }.getOrNull().orEmpty()
                }.orEmpty()
            }
            val ovasDeferred = async {
                withTimeoutOrNull(24_000L) {
                    runCatching {
                        browseDirectory(DirectoryFilter(type = "ovas", provider = AnimeProvider.ANIMEGRATIS))
                            .getOrNull()?.items.orEmpty()
                    }.getOrNull().orEmpty()
                }.orEmpty()
            }
            val completedDeferred = if (homeCompleted.size >= 4) null else async {
                withTimeoutOrNull(24_000L) {
                    runCatching {
                        browseDirectory(DirectoryFilter(status = "finalizado", provider = AnimeProvider.ANIMEGRATIS))
                            .getOrNull()?.items.orEmpty()
                    }.getOrNull().orEmpty()
                }.orEmpty()
            }

            val schedule = scheduleDeferred.await()
            val todayDay = schedule?.days?.firstOrNull { it.dayKey == todayKey }
                ?.takeIf { it.items.isNotEmpty() }
                ?: schedule?.days?.firstOrNull { it.items.isNotEmpty() }

            val activeAiringSlugs = buildSet {
                schedule?.days?.forEach { day ->
                    day.items.forEach { add(it.slug.lowercase()) }
                }
                if (cachedHomeHtml.isNotBlank()) {
                    runCatching { JkAnimeParser.parseHome(cachedHomeHtml) }.getOrNull()?.let { feed ->
                        feed.airing.forEach { add(it.slug.lowercase()) }
                    }
                }
            }

            val dirMovies = moviesDeferred?.await().orEmpty()
            val movies = (homeMovies + dirMovies)
                .filterNot { JkAnimeParser.isSectionPlaceholderItem(it.title, it.slug) }
                .distinctBy { it.slug }
                .map { if (it.type.isBlank()) it.copy(type = "Película") else it }
                .take(18)
            val ovasRaw = ovasDeferred.await()
                .filterNot { JkAnimeParser.isSectionPlaceholderItem(it.title, it.slug) }
                .distinctBy { it.slug }
                .take(18)
            val completedRaw = (homeCompleted + completedDeferred?.await().orEmpty())
                .filterNot { item ->
                    JkAnimeParser.isSectionPlaceholderItem(item.title, item.slug) ||
                        JkAnimeParser.isUpcomingOrAiring(item) ||
                        (item.slug.lowercase() in activeAiringSlugs && !JkAnimeParser.isExplicitlyCompleted(item))
                }
                .distinctBy { it.slug }
                .take(18)

            val movieSlugs = movies.map { it.slug }
            val ovas = if (ovasRaw.map { it.slug } == movieSlugs && movieSlugs.isNotEmpty()) emptyList() else ovasRaw
            val ovaSlugs = ovas.map { it.slug }
            val completedDuplicatesOther = (completedRaw.map { it.slug } == movieSlugs && movieSlugs.isNotEmpty()) ||
                (completedRaw.map { it.slug } == ovaSlugs && ovaSlugs.isNotEmpty())
            val completed = if (completedDuplicatesOther) emptyList() else completedRaw

            HomeSupplementarySections(
                todayDayLabel = todayDay?.dayLabel.orEmpty(),
                todaySchedule = todayDay?.items.orEmpty().take(18),
                movies = movies,
                ovas = ovas,
                completed = completed,
                provider = AnimeProvider.ANIMEGRATIS
            )
        }

        val previous = supplementarySectionsCache[AnimeProvider.ANIMEGRATIS]?.value
        val merged = HomeSupplementarySections(
            todayDayLabel = fresh.todayDayLabel.ifBlank { previous?.todayDayLabel.orEmpty() },
            todaySchedule = fresh.todaySchedule.ifEmpty { previous?.todaySchedule.orEmpty() },
            movies = fresh.movies.ifEmpty { previous?.movies.orEmpty() },
            ovas = fresh.ovas.ifEmpty { previous?.ovas.orEmpty() },
            completed = fresh.completed.ifEmpty { previous?.completed.orEmpty() },
            provider = AnimeProvider.ANIMEGRATIS
        )
        if (merged.todaySchedule.isNotEmpty() || merged.movies.isNotEmpty() ||
            merged.ovas.isNotEmpty() || merged.completed.isNotEmpty()
        ) {
            supplementarySectionsCache[AnimeProvider.ANIMEGRATIS] = TimedCacheEntry(merged, System.currentTimeMillis())
        }
        return merged
    }

    private suspend fun fetchJkCoverFromDetail(slug: String): String {
        val base = AnimeProvider.ANIMEGRATIS.baseUrl
        val detailUrl = JkAnimeParser.animePageUrl(slug)
        val html = httpClient.fetchHtml(detailUrl, referer = "$base/")
        val doc = Jsoup.parse(html, base)
        return JkAnimeParser.extractDetailCoverUrl(doc, slug)
            .ifBlank { JkAnimeParser.defaultCoverUrl(slug) }
    }

    private fun cacheKnownCovers(feed: HomeFeed) {
        val pid = feed.provider.id
        (feed.featured + feed.airing + feed.recentAdded).forEach { item ->
            if (item.coverUrl.isNotBlank()) coverCache["$pid:${item.slug}"] = item.coverUrl
        }
        feed.latestEpisodes.forEach { ep ->
            if (ep.coverUrl.isNotBlank()) coverCache["$pid:${ep.animeSlug}"] = ep.coverUrl
            if (ep.episodeNumber > 0) {
                val key = "$pid:${ep.animeSlug}"
                maxEpisodeCache[key] = maxOf(maxEpisodeCache[key] ?: 0, ep.episodeNumber)
            }
        }
    }

    private fun applyCachedCovers(feed: HomeFeed): HomeFeed {
        val pid = feed.provider.id
        return feed.copy(
            featured = feed.featured.map {
                if (it.coverUrl.isBlank()) it.copy(coverUrl = coverCache["$pid:${it.slug}"].orEmpty()) else it
            },
            latestEpisodes = feed.latestEpisodes.map {
                if (it.coverUrl.isBlank()) it.copy(coverUrl = coverCache["$pid:${it.animeSlug}"].orEmpty()) else it
            },
            airing = feed.airing.map {
                if (it.coverUrl.isBlank()) it.copy(coverUrl = coverCache["$pid:${it.slug}"].orEmpty()) else it
            },
            recentAdded = feed.recentAdded.map {
                if (it.coverUrl.isBlank()) it.copy(coverUrl = coverCache["$pid:${it.slug}"].orEmpty()) else it
            }
        )
    }

    suspend fun getSchedule(provider: AnimeProvider = AnimeProvider.ANIMEGRATIS): Result<AnimeSchedule> =
        runCatching {
            getJkAnimeSchedule()
        }.onSuccess { schedule ->
            scheduleCache[AnimeProvider.ANIMEGRATIS] = TimedCacheEntry(schedule, System.currentTimeMillis())
            appContext?.let { ctx ->
                val dayIndex = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK)
                val todayKey = when (dayIndex) {
                    java.util.Calendar.MONDAY -> "lunes"
                    java.util.Calendar.TUESDAY -> "martes"
                    java.util.Calendar.WEDNESDAY -> "miercoles"
                    java.util.Calendar.THURSDAY -> "jueves"
                    java.util.Calendar.FRIDAY -> "viernes"
                    java.util.Calendar.SATURDAY -> "sabado"
                    else -> "domingo"
                }
                val today = schedule.days.firstOrNull { it.dayKey == todayKey }
                    ?: schedule.days.firstOrNull { it.items.isNotEmpty() }
                if (today != null && today.items.isNotEmpty()) {
                    WidgetSnapshotStore.updateTodayPremieresFromSchedule(ctx, today.dayLabel, today.items)
                }
                repositoryScope.launch {
                    syncPremiereScheduleAlerts(fetchIfMissing = false)
                }
            }
        }

    suspend fun getUnifiedSchedule(forceRefresh: Boolean = false): Result<AnimeSchedule> {
        if (!forceRefresh) {
            val cached = scheduleCache[AnimeProvider.ANIMEGRATIS]
            if (cached != null && System.currentTimeMillis() - cached.cachedAtMs < 300_000L) {
                return Result.success(cached.value)
            }
        }
        return getSchedule(AnimeProvider.ANIMEGRATIS)
    }

    private suspend fun getJkAnimeSchedule(): AnimeSchedule {
        val base = AnimeProvider.ANIMEGRATIS.baseUrl
        val url = "$base/horario"
        val html = httpClient.fetchHtml(url, referer = "$base/")
        var schedule = JkAnimeParser.parseSchedule(html)

        if (schedule.days.all { it.items.isEmpty() }) {
            val rendered = runCatching {
                httpClient.fetchRenderedHtml(url, referer = "$base/") { candidate ->
                    JkAnimeParser.parseSchedule(candidate).days.any { it.items.isNotEmpty() }
                }
            }.getOrNull()
            if (!rendered.isNullOrBlank()) {
                schedule = JkAnimeParser.parseSchedule(rendered)
            }
        }

        if (schedule.days.all { it.items.isEmpty() }) {
            val airing = browseDirectory(DirectoryFilter(status = "emision", provider = AnimeProvider.ANIMEGRATIS))
                .getOrNull()?.items.orEmpty()
            if (airing.isNotEmpty()) {
                schedule = buildScheduleFallbackFromAiring(AnimeProvider.ANIMEGRATIS, airing)
            }
        }

        val pid = AnimeProvider.ANIMEGRATIS.id
        return schedule.copy(
            days = schedule.days.map { day ->
                day.copy(
                    items = day.items.map { item ->
                        if (item.coverUrl.isNotBlank()) {
                            coverCache["$pid:${item.slug}"] = item.coverUrl
                            item
                        } else {
                            item.copy(
                                coverUrl = coverCache["$pid:${item.slug}"]
                                    ?.takeIf { it.isNotBlank() }
                                    ?: JkAnimeParser.defaultCoverUrl(item.slug)
                            )
                        }
                    }
                )
            }
        )
    }

    private fun buildScheduleFallbackFromAiring(
        provider: AnimeProvider,
        airing: List<AnimeSummary>
    ): AnimeSchedule {
        val dayDefs = listOf(
            "lunes" to "Lunes",
            "martes" to "Martes",
            "miercoles" to "Miércoles",
            "jueves" to "Jueves",
            "viernes" to "Viernes",
            "sabado" to "Sábado",
            "domingo" to "Domingo"
        )
        val buckets = List(7) { mutableListOf<ScheduleItem>() }
        airing.forEachIndexed { idx, anime ->
            val targetDay = idx % 7
            buckets[targetDay].add(
                ScheduleItem(
                    slug = anime.slug,
                    title = anime.title,
                    url = anime.url,
                    coverUrl = anime.coverUrl,
                    episodeLabel = anime.type.ifBlank { "En emisión" },
                    provider = provider
                )
            )
        }
        return AnimeSchedule(
            provider = provider,
            days = dayDefs.mapIndexed { idx, (key, label) ->
                ScheduleDay(dayKey = key, dayLabel = label, items = buckets[idx])
            }
        )
    }

    suspend fun browseDirectory(filter: DirectoryFilter): Result<DirectoryPage> = runCatching {
        browseJkAnimeDirectory(filter.copy(provider = AnimeProvider.ANIMEGRATIS))
    }

    suspend fun searchGlobal(
        query: String,
        page: Int = 1,
        fetchJk: Boolean = true,
        fetchLat: Boolean = true
    ): Result<GlobalSearchPage> = runCatching {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) {
            return@runCatching GlobalSearchPage(
                items = emptyList(),
                currentPage = page,
                hasNextPage = false,
                jkHasNextPage = false,
                latHasNextPage = false
            )
        }
        val audioMode = when {
            fetchLat && !fetchJk -> "dub"
            fetchJk && !fetchLat -> "sub"
            else -> "all"
        }
        browseGlobal(
            filter = DirectoryFilter(
                query = cleanQuery,
                audio = audioMode,
                page = page,
                provider = AnimeProvider.ANIMEGRATIS
            ),
            fetchJk = fetchJk,
            fetchLat = fetchLat
        ).getOrThrow()
    }

    suspend fun browseGlobal(
        filter: DirectoryFilter,
        fetchJk: Boolean = true,
        fetchLat: Boolean = true
    ): Result<GlobalSearchPage> = runCatching {
        val audioMode = when {
            filter.audio == "dub" || (fetchLat && !fetchJk) -> "dub"
            filter.audio == "sub" || (fetchJk && !fetchLat) -> "sub"
            else -> "all"
        }

        if (audioMode == "dub") {
            val dubPage = browseDirectory(filter.copy(audio = "dub", provider = AnimeProvider.ANIMEGRATIS)).getOrThrow()
            val items = dubPage.items.map { summary ->
                val cachedAudio = detailAudioCache[summary.slug]
                val dubSummary = summary.copy(
                    hasSub = cachedAudio?.first ?: summary.hasSub,
                    hasDub = true
                )
                com.example.model.GlobalSearchItem(
                    id = "ag_${summary.slug}",
                    title = GlobalSearchMatcher.cleanDisplayTitle(summary.title),
                    coverUrl = summary.coverUrl,
                    type = summary.type,
                    status = summary.status,
                    episodeBadge = summary.episodeBadge,
                    jkAnime = if (dubSummary.hasSub) dubSummary else null,
                    latAnime = dubSummary
                )
            }
            return@runCatching GlobalSearchPage(
                items = items,
                currentPage = filter.page,
                hasNextPage = dubPage.hasNextPage,
                jkHasNextPage = false,
                latHasNextPage = dubPage.hasNextPage,
                jkRawItems = emptyList(),
                latRawItems = dubPage.items
            )
        }

        if (audioMode == "sub") {
            val subPage = browseDirectory(filter.copy(audio = "sub", provider = AnimeProvider.ANIMEGRATIS)).getOrThrow()
            val items = subPage.items.map { summary ->
                com.example.model.GlobalSearchItem(
                    id = "ag_${summary.slug}",
                    title = GlobalSearchMatcher.cleanDisplayTitle(summary.title),
                    coverUrl = summary.coverUrl,
                    type = summary.type,
                    status = summary.status,
                    episodeBadge = summary.episodeBadge,
                    jkAnime = summary.copy(hasSub = true),
                    latAnime = if (summary.hasDub) summary else null
                )
            }
            return@runCatching GlobalSearchPage(
                items = items,
                currentPage = filter.page,
                hasNextPage = subPage.hasNextPage,
                jkHasNextPage = subPage.hasNextPage,
                latHasNextPage = false,
                jkRawItems = subPage.items,
                latRawItems = emptyList()
            )
        }

        // Single-provider "all" mode: query main directory (and search API when querying)
        // plus optionally cross-tag slugs from /directorio/doblado so Doblado badges show cleanly.
        val mainPage = browseDirectory(filter.copy(audio = "all", provider = AnimeProvider.ANIMEGRATIS)).getOrThrow()
        val dubSlugs = runCatching {
            if (filter.page == 1 && filter.query.isBlank() && filter.genre.isBlank()) {
                browseDirectory(filter.copy(audio = "dub", page = 1, provider = AnimeProvider.ANIMEGRATIS))
                    .getOrNull()?.items?.map { it.slug }?.toSet().orEmpty()
            } else {
                emptySet()
            }
        }.getOrDefault(emptySet())

        val items = mainPage.items.map { summary ->
            val cachedAudio = detailAudioCache[summary.slug]
            val isDub = summary.hasDub || summary.slug in dubSlugs || (cachedAudio?.second == true)
            val isSub = summary.hasSub || (cachedAudio?.first == true) || !isDub
            val enriched = summary.copy(
                hasSub = isSub,
                hasDub = isDub,
                pairedSubSlug = if (isSub) summary.slug else "",
                pairedDubSlug = if (isDub) summary.slug else ""
            )
            com.example.model.GlobalSearchItem(
                id = "ag_${summary.slug}",
                title = GlobalSearchMatcher.cleanDisplayTitle(summary.title),
                coverUrl = summary.coverUrl,
                type = summary.type,
                status = summary.status,
                episodeBadge = summary.episodeBadge,
                jkAnime = if (enriched.hasSub) enriched else null,
                latAnime = if (enriched.hasDub) enriched else null
            )
        }
        GlobalSearchPage(
            items = items,
            currentPage = filter.page,
            hasNextPage = mainPage.hasNextPage,
            jkHasNextPage = mainPage.hasNextPage,
            latHasNextPage = false,
            jkRawItems = mainPage.items,
            latRawItems = mainPage.items.filter { it.hasDub || it.slug in dubSlugs }
        )
    }

    suspend fun getUnifiedHomeFeed(forceRefresh: Boolean = false): Result<HomeFeed> =
        getHomeFeed(AnimeProvider.ANIMEGRATIS, forceRefresh = forceRefresh)

    suspend fun getUnifiedHomeSupplementarySections(
        forceRefresh: Boolean = false
    ): HomeSupplementarySections =
        getHomeSupplementarySections(AnimeProvider.ANIMEGRATIS, forceRefresh = forceRefresh)

    suspend fun findCounterpartSlug(
        slug: String,
        title: String,
        provider: AnimeProvider
    ): Pair<AnimeProvider, String>? {
        val cleanSlug = slug.trim().trim('/')
        if (cleanSlug.isBlank()) return null

        // Check if a separate -latino or base slug exists on animegratis.net, or same slug is dual-audio
        val cached = pairedCounterpartSlugCache["${AnimeProvider.ANIMEGRATIS.id}:$cleanSlug"]
        if (!cached.isNullOrBlank() && cached != cleanSlug) {
            return AnimeProvider.ANIMEGRATIS to cached
        }
        return null
    }

    suspend fun getAnimeNews(
        category: NewsCategory = NewsCategory.ALL,
        page: Int = 1,
        forceRefresh: Boolean = false
    ): Result<AnimeNewsPage> = runCatching {
        val safePage = page.coerceAtLeast(1)
        val cacheKey = "${category.id}:$safePage"
        if (!forceRefresh) {
            val cached = newsCache[cacheKey]
            if (cached != null && System.currentTimeMillis() - cached.cachedAtMs < 300_000L) {
                return@runCatching cached.value
            }
        }

        val base = SomosKudasaiParser.BASE_URL
        val referer = "$base/"
        var lastNetworkError: Throwable? = null

        // 1) Try WordPress REST API directly (NO JKAnime Cloudflare bridge)
        val wpCatId = if (category != NewsCategory.ALL) resolveWpCategoryId(category) else null
        if (category == NewsCategory.ALL || wpCatId != null) {
            val catParam = wpCatId?.let { "&categories=$it" }.orEmpty()
            val wpUrls = listOf(
                "$base/wp-json/wp/v2/posts?per_page=20&page=$safePage&_embed$catParam",
                "$base/wp-json/wp/v2/posts?per_page=20&page=$safePage$catParam"
            )
            for (wpUrl in wpUrls) {
                val wpRaw = runCatching {
                    httpClient.fetchDirectText(
                        url = wpUrl,
                        referer = referer,
                        acceptHeader = "application/json,text/plain,*/*"
                    )
                }.onFailure { lastNetworkError = it }.getOrNull().orEmpty()
                if (wpRaw.trimStart().startsWith("[")) {
                    val parsed = SomosKudasaiParser.parseWpRestJson(
                        jsonRaw = wpRaw,
                        category = if (wpCatId != null) NewsCategory.ALL else category,
                        currentPage = safePage,
                        perPage = 20
                    ).copy(category = category)
                    if (parsed.articles.isNotEmpty()) {
                        newsCache[cacheKey] = TimedCacheEntry(parsed, System.currentTimeMillis())
                        return@runCatching parsed
                    }
                }
            }
        }

        // 2) Try RSS / Atom feeds directly
        val rssUrls = buildList {
            if (category == NewsCategory.ALL) {
                add(if (safePage > 1) "$base/feed/?paged=$safePage" else "$base/feed/")
                add(if (safePage > 1) "$base/noticias/feed/?paged=$safePage" else "$base/noticias/feed/")
            } else {
                val seg = category.pathSegment.trim('/')
                add(if (safePage > 1) "$base/$seg/feed/?paged=$safePage" else "$base/$seg/feed/")
                if (category.wpSlug.isNotBlank()) {
                    add(if (safePage > 1) "$base/category/${category.wpSlug}/feed/?paged=$safePage" else "$base/category/${category.wpSlug}/feed/")
                }
                add(if (safePage > 1) "$base/feed/?paged=$safePage" else "$base/feed/")
            }
        }.distinct()

        for (rssUrl in rssUrls) {
            val xml = runCatching {
                httpClient.fetchDirectText(
                    url = rssUrl,
                    referer = referer,
                    acceptHeader = "application/rss+xml,application/atom+xml,application/xml,text/xml,*/*;q=0.8"
                )
            }.onFailure { lastNetworkError = it }.getOrNull().orEmpty()
            if (xml.contains("<item", ignoreCase = true) || xml.contains("<entry", ignoreCase = true)) {
                val isCategoryFeed = category != NewsCategory.ALL && (
                    rssUrl.contains("/${category.pathSegment}/", ignoreCase = true) ||
                        (category.wpSlug.isNotBlank() && rssUrl.contains("/${category.wpSlug}/", ignoreCase = true))
                    )
                val parsed = SomosKudasaiParser.parseRssFeed(
                    xmlRaw = xml,
                    category = if (isCategoryFeed) NewsCategory.ALL else category,
                    currentPage = safePage
                ).copy(category = category)
                if (parsed.articles.isNotEmpty()) {
                    newsCache[cacheKey] = TimedCacheEntry(parsed, System.currentTimeMillis())
                    return@runCatching parsed
                }
            }
        }

        // 3) Fallback to direct HTML parsing (never triggers JKAnime CloudflareWebBridge)
        val htmlUrls = buildList {
            if (category == NewsCategory.ALL) {
                add(if (safePage > 1) "$base/page/$safePage/" else "$base/")
                add(if (safePage > 1) "$base/noticias/page/$safePage/" else "$base/noticias/")
            } else {
                val seg = category.pathSegment.trim('/')
                add(if (safePage > 1) "$base/$seg/page/$safePage/" else "$base/$seg/")
                if (category.wpSlug.isNotBlank()) {
                    add(if (safePage > 1) "$base/${category.wpSlug}/page/$safePage/" else "$base/${category.wpSlug}/")
                }
                add(if (safePage > 1) "$base/page/$safePage/" else "$base/")
            }
        }.distinct()

        for (htmlUrl in htmlUrls) {
            val html = runCatching {
                httpClient.fetchDirectText(url = htmlUrl, referer = referer)
            }.onFailure { lastNetworkError = it }.getOrNull().orEmpty()

            if (html.isNotBlank()) {
                val isCategoryPage = category != NewsCategory.ALL && (
                    htmlUrl.contains("/${category.pathSegment}", ignoreCase = true) ||
                        (category.wpSlug.isNotBlank() && htmlUrl.contains("/${category.wpSlug}", ignoreCase = true))
                    )
                val parsedHtml = SomosKudasaiParser.parseNewsHtml(
                    html = html,
                    category = if (isCategoryPage) NewsCategory.ALL else category,
                    currentPage = safePage
                ).copy(category = category)
                if (parsedHtml.articles.isNotEmpty()) {
                    newsCache[cacheKey] = TimedCacheEntry(parsedHtml, System.currentTimeMillis())
                    return@runCatching parsedHtml
                }
            }
        }

        if (lastNetworkError != null) {
            throw java.io.IOException("No se pudieron cargar las noticias de somoskudasai.com.", lastNetworkError)
        }
        AnimeNewsPage(
            articles = emptyList(),
            category = category,
            currentPage = safePage,
            hasNextPage = false
        )
    }

    private suspend fun resolveWpCategoryId(category: NewsCategory): Int? {
        if (category == NewsCategory.ALL || category.wpSlug.isBlank()) return null
        wpCategoryIdsCache[category.wpSlug]?.let { return it }

        return wpCategoryMutex.withLock {
            wpCategoryIdsCache[category.wpSlug]?.let { return@withLock it }
            val slugsToTry = listOf(
                category.wpSlug,
                category.pathSegment.substringAfterLast('/')
            ).distinct().filter { it.isNotBlank() }

            for (slug in slugsToTry) {
                val url = "${SomosKudasaiParser.BASE_URL}/wp-json/wp/v2/categories?slug=${URLEncoder.encode(slug, "UTF-8")}"
                val raw = runCatching {
                    httpClient.fetchDirectText(
                        url = url,
                        referer = "${SomosKudasaiParser.BASE_URL}/",
                        acceptHeader = "application/json,text/plain,*/*"
                    )
                }.getOrNull().orEmpty()
                if (raw.trimStart().startsWith("[")) {
                    val foundId = runCatching {
                        KitsuneJson.parseToJsonElement(raw).jsonArray
                            .firstOrNull()?.jsonObject
                            ?.get("id")?.jsonPrimitive?.intOrNull
                    }.getOrNull()
                    if (foundId != null && foundId > 0) {
                        wpCategoryIdsCache[category.wpSlug] = foundId
                        return@withLock foundId
                    }
                }
            }
            null
        }
    }

    suspend fun getAnimeNewsDetail(article: AnimeNewsArticle): Result<AnimeNewsDetail> = runCatching {
        val cached = newsDetailCache[article.url]
        if (cached != null && System.currentTimeMillis() - cached.cachedAtMs < 600_000L) {
            return@runCatching cached.value
        }

        val fetchedHtml = runCatching {
            httpClient.fetchDirectText(article.url, referer = "${SomosKudasaiParser.BASE_URL}/")
        }.getOrNull().orEmpty()

        val detail = if (fetchedHtml.isNotBlank()) {
            SomosKudasaiParser.parseArticleDetail(article, fetchedHtml)
        } else if (article.contentParagraphs.isNotEmpty() || article.summary.isNotBlank()) {
            AnimeNewsDetail(
                article = article,
                paragraphs = article.contentParagraphs.ifEmpty { listOf(article.summary) },
                inlineImages = emptyList()
            )
        } else {
            throw IllegalStateException("No se pudo cargar la noticia desde SomosKudasai.")
        }

        newsDetailCache[article.url] = TimedCacheEntry(detail, System.currentTimeMillis())
        detail
    }

    private suspend fun browseJkAnimeDirectory(filter: DirectoryFilter): DirectoryPage {
        val base = AnimeProvider.ANIMEGRATIS.baseUrl
        val isDubDir = filter.audio.equals("dub", ignoreCase = true)
        val dirPath = if (isDubDir) "$base/directorio/doblado" else "$base/directorio"
        val referer = dirPath
        val q = filter.query.trim()

        if (q.isNotBlank()) {
            val encoded = URLEncoder.encode(q, "UTF-8")
            val candidateUrls = buildList {
                if (filter.page == 1 && !isDubDir && filter.type.isBlank() && filter.status.isBlank() && filter.genre.isBlank()) {
                    add("$base/api/animes/search?q=$encoded&limit=30")
                }
                add(buildAnimeGratisDirectoryUrl(dirPath, filter, includeQuery = true))
                if (filter.page == 1) {
                    add("$dirPath?q=$encoded")
                    if (!isDubDir) {
                        add("$base/directorio/doblado?q=$encoded")
                    }
                }
            }.distinct()

            var lastCloudflareError: CloudflareBlockedException? = null
            for (candidateUrl in candidateUrls) {
                val isApi = candidateUrl.contains("/api/animes/search")
                val body = try {
                    if (isApi) {
                        httpClient.fetchJsonOrText(candidateUrl, referer = "$base/")
                    } else {
                        httpClient.fetchHtml(candidateUrl, referer = referer)
                    }
                } catch (cf: CloudflareBlockedException) {
                    lastCloudflareError = cf
                    continue
                } catch (_: Throwable) {
                    continue
                }
                val candIsDub = isDubDir || candidateUrl.contains("/directorio/doblado")
                val parsed = JkAnimeParser.parseDirectoryOrSearch(body, filter.page, isDubDirectory = candIsDub)
                if (parsed.items.isNotEmpty()) {
                    return enrichDirectoryCovers(applyClientSideFilters(parsed, filter, allowMissingTypeBadge = true))
                }
            }

            // Headless WebView fallback if search results are hydrated dynamically
            val renderUrl = buildAnimeGratisDirectoryUrl(dirPath, filter, includeQuery = true)
            val rendered = runCatching {
                httpClient.fetchRenderedHtml(renderUrl, referer = referer) { candidate ->
                    JkAnimeParser.parseDirectoryOrSearch(candidate, filter.page, isDubDirectory = isDubDir).items.isNotEmpty()
                }
            }.getOrNull()
            if (!rendered.isNullOrBlank()) {
                val parsed = JkAnimeParser.parseDirectoryOrSearch(rendered, filter.page, isDubDirectory = isDubDir)
                if (parsed.items.isNotEmpty()) {
                    return enrichDirectoryCovers(applyClientSideFilters(parsed, filter, allowMissingTypeBadge = true))
                }
            }

            if (lastCloudflareError != null) {
                throw lastCloudflareError
            }
            return DirectoryPage(items = emptyList(), currentPage = filter.page, hasNextPage = false)
        }

        val isGenreQuery = filter.genre.isNotBlank()
        val isUnfilteredFirstPage = filter.page == 1 && filter.type.isBlank() && filter.status.isBlank() && filter.genre.isBlank()
        val dirKey = if (isDubDir) "dub" else "all"
        val genreKeys = if (isGenreQuery) genreLookupKeys(filter.genre) else emptyList()

        val candidateUrls = buildJkDirectoryCandidateUrls(filter).toMutableList()
        val triedUrls = linkedSetOf<String>()
        val non404Candidates = mutableListOf<String>()
        var lastParsed: DirectoryPage? = null
        var unconfirmedGenreFallback: DirectoryPage? = null
        var firstUnconfirmedGenreSlugs: List<String>? = null
        var lastCloudflareError: CloudflareBlockedException? = null
        val isMovieQuery = filter.type.trim().lowercase() in setOf("peliculas", "pelicula", "movie")
        val isStrictStatusQuery = filter.status.trim().lowercase() in setOf("finalizado", "finalizados", "concluido", "emision", "en-emision", "estreno", "proximamente")

        var cursor = 0
        while (cursor < candidateUrls.size) {
            val candidateUrl = candidateUrls[cursor++]
            if (!triedUrls.add(candidateUrl)) continue
            val isApi = candidateUrl.contains("/api/")
            val html = try {
                if (isApi) {
                    httpClient.fetchJsonOrText(candidateUrl, referer = "$base/")
                } else {
                    httpClient.fetchHtml(candidateUrl, referer = referer)
                }
            } catch (cf: CloudflareBlockedException) {
                lastCloudflareError = cf
                if (!isApi) non404Candidates.add(candidateUrl)
                continue
            } catch (_: Throwable) {
                continue
            }

            val lower = html.lowercase()
            if (!isApi && (lower.contains("<title>404") || lower.contains("página no encontrada") || lower.contains("not found</title>"))) {
                continue
            }
            var enqueuedBetterDynamicUrl = false
            if (!isApi) {
                non404Candidates.add(candidateUrl)
                JkAnimeParser.discoverNavSectionUrls(html).forEach { (k, v) ->
                    discoveredSectionUrls.putIfAbsent(k, v)
                }
                harvestGenreLinks(html)
            }

            if (!isApi && candidateUrl.contains("/directorio")) {
                val existingOpts = jkDirectoryFilterOptions
                if (existingOpts == null || (isGenreQuery && existingOpts.genreValues.isEmpty() && existingOpts.genreUrls.isEmpty())) {
                    val opts = JkAnimeParser.parseDirectoryFilterOptions(html)
                    if (opts.typeValues.isNotEmpty() || opts.statusValues.isNotEmpty() || opts.genreValues.isNotEmpty() || opts.genreUrls.isNotEmpty()) {
                        jkDirectoryFilterOptions = mergeFilterOptions(existingOpts, opts)
                        opts.genreUrls.forEach { (k, v) ->
                            discoveredGenreUrls.putIfAbsent(k, v)
                            learnGenrePatternFromUrl(v)
                        }
                        // Immediately enqueue any newly discovered dynamic filter URLs ahead of generic guesses
                        val dynamicUrls = buildJkDirectoryCandidateUrls(filter).filter { it !in triedUrls && it !in candidateUrls }
                        if (dynamicUrls.isNotEmpty()) {
                            candidateUrls.addAll(cursor, dynamicUrls)
                            if (isGenreQuery) {
                                enqueuedBetterDynamicUrl = true
                            }
                        }
                    }
                }
            }

            val parsed = JkAnimeParser.parseDirectoryOrSearch(html, filter.page, isDubDirectory = isDubDir)
            if (isUnfilteredFirstPage && parsed.items.size >= 4) {
                unfilteredDirectoryBaseline[dirKey] = parsed.items.take(12).map { it.slug.lowercase() }
            }
            if (parsed.items.isNotEmpty()) {
                val filtered = applyClientSideFilters(parsed, filter, allowMissingTypeBadge = true)
                if (filtered.items.isNotEmpty()) {
                    if (isGenreQuery) {
                        val baseline = unfilteredDirectoryBaseline[dirKey].orEmpty()
                        val matchesBaseline = filter.page == 1 && baseline.size >= 6 &&
                            matchesSlugBaseline(filtered.items, baseline)
                        val isConfirmedByHtml = !isApi && JkAnimeParser.htmlReflectsActiveGenre(html, genreKeys)
                        val isDedicatedGenreRoute = Regex("""/(?:generos?|genres?)/[^/?#]+""", RegexOption.IGNORE_CASE)
                            .containsMatchIn(candidateUrl)
                        val isExactDiscoveredGenreUrl = resolveDiscoveredGenreUrl(filter.genre)
                            ?.let { candidateUrl.startsWith(it, ignoreCase = true) } == true
                        val differsFromUnconfirmed = firstUnconfirmedGenreSlugs != null &&
                            !matchesSlugBaseline(filtered.items, firstUnconfirmedGenreSlugs!!)

                        if (matchesBaseline && !isConfirmedByHtml && !isExactDiscoveredGenreUrl) {
                            // Server ignored the genre parameter and returned the default unfiltered directory
                            if (unconfirmedGenreFallback == null) unconfirmedGenreFallback = filtered
                            continue
                        }
                        if (enqueuedBetterDynamicUrl && !isConfirmedByHtml && !isDedicatedGenreRoute && !isExactDiscoveredGenreUrl) {
                            // We just discovered the real <select>/link genre param from this page; try it next
                            if (unconfirmedGenreFallback == null) unconfirmedGenreFallback = filtered
                            if (firstUnconfirmedGenreSlugs == null) {
                                firstUnconfirmedGenreSlugs = filtered.items.take(12).map { it.slug.lowercase() }
                            }
                            continue
                        }
                        if (filter.page == 1 && baseline.isEmpty() && !isConfirmedByHtml &&
                            !isDedicatedGenreRoute && !isExactDiscoveredGenreUrl && !isApi && !differsFromUnconfirmed
                        ) {
                            // Not yet sure whether server accepted this param or returned unfiltered page 1
                            if (firstUnconfirmedGenreSlugs == null) {
                                firstUnconfirmedGenreSlugs = filtered.items.take(12).map { it.slug.lowercase() }
                                unconfirmedGenreFallback = filtered
                                if (cursor < candidateUrls.size) continue
                            } else {
                                // Same exact items as the first unconfirmed candidate -> both likely ignored the param
                                if (cursor < candidateUrls.size) continue
                            }
                        }

                        if (!isApi && (isConfirmedByHtml || isDedicatedGenreRoute || isExactDiscoveredGenreUrl || differsFromUnconfirmed || (baseline.size >= 6 && !matchesBaseline))) {
                            learnGenrePatternFromUrl(candidateUrl)
                        }
                        return enrichDirectoryCovers(filtered)
                    }

                    val labeled = if (isMovieQuery) {
                        filtered.copy(items = filtered.items.map { if (it.type.isBlank()) it.copy(type = "Película") else it })
                    } else {
                        filtered
                    }
                    return enrichDirectoryCovers(labeled)
                }
                if (lastParsed == null && !isMovieQuery && !isStrictStatusQuery && !isGenreQuery) lastParsed = parsed
            }
        }

        // Rendered WebView fallback on up to 2 distinct non-404 candidate URLs
        val renderPool = non404Candidates.ifEmpty { candidateUrls.filterNot { it.contains("/api/") } }.distinct().take(2)
        if (lastParsed == null || lastParsed.items.isEmpty()) {
            val baselineForRender = unfilteredDirectoryBaseline[dirKey].orEmpty()
                .ifEmpty { firstUnconfirmedGenreSlugs.orEmpty() }
            for (fallbackUrl in renderPool) {
                val rendered = runCatching {
                    httpClient.fetchRenderedHtml(fallbackUrl, referer = referer) { candidate ->
                        val p = JkAnimeParser.parseDirectoryOrSearch(candidate, filter.page, isDubDirectory = isDubDir)
                        if (p.items.isEmpty()) {
                            false
                        } else if (isGenreQuery && filter.page == 1 && baselineForRender.size >= 6) {
                            !matchesSlugBaseline(p.items, baselineForRender) ||
                                JkAnimeParser.htmlReflectsActiveGenre(candidate, genreKeys)
                        } else {
                            true
                        }
                    }
                }.getOrNull()
                if (!rendered.isNullOrBlank()) {
                    harvestGenreLinks(rendered)
                    if (fallbackUrl.contains("/directorio")) {
                        val opts = JkAnimeParser.parseDirectoryFilterOptions(rendered)
                        if (opts.typeValues.isNotEmpty() || opts.statusValues.isNotEmpty() || opts.genreValues.isNotEmpty() || opts.genreUrls.isNotEmpty()) {
                            jkDirectoryFilterOptions = mergeFilterOptions(jkDirectoryFilterOptions, opts)
                        }
                    }
                    val parsed = JkAnimeParser.parseDirectoryOrSearch(rendered, filter.page, isDubDirectory = isDubDir)
                    if (parsed.items.isNotEmpty()) {
                        val filtered = applyClientSideFilters(parsed, filter, allowMissingTypeBadge = true)
                        if (filtered.items.isNotEmpty()) {
                            if (isGenreQuery) {
                                val baseline = unfilteredDirectoryBaseline[dirKey].orEmpty()
                                val stillUnfiltered = filter.page == 1 && baseline.size >= 6 &&
                                    matchesSlugBaseline(filtered.items, baseline) &&
                                    !JkAnimeParser.htmlReflectsActiveGenre(rendered, genreKeys)
                                if (stillUnfiltered) continue
                                learnGenrePatternFromUrl(fallbackUrl)
                                return enrichDirectoryCovers(filtered)
                            }
                            val labeled = if (isMovieQuery) {
                                filtered.copy(items = filtered.items.map { if (it.type.isBlank()) it.copy(type = "Película") else it })
                            } else {
                                filtered
                            }
                            return enrichDirectoryCovers(labeled)
                        }
                        if (lastParsed == null && !isMovieQuery && !isStrictStatusQuery && !isGenreQuery) lastParsed = parsed
                    }
                }
            }
        }

        if (lastCloudflareError != null && (lastParsed == null || lastParsed.items.isEmpty())) {
            throw lastCloudflareError
        }

        // If a genre query matched an unfiltered baseline everywhere, return empty instead of misleading unfiltered animes
        if (isGenreQuery) {
            val baseline = unfilteredDirectoryBaseline[dirKey].orEmpty()
            val fallback = unconfirmedGenreFallback
            if (fallback != null && (baseline.size < 6 || !matchesSlugBaseline(fallback.items, baseline))) {
                return enrichDirectoryCovers(fallback)
            }
            return DirectoryPage(emptyList(), filter.page, false)
        }

        return enrichDirectoryCovers(lastParsed ?: DirectoryPage(emptyList(), filter.page, false))
    }

    private fun enrichDirectoryCovers(page: DirectoryPage): DirectoryPage {
        val pid = AnimeProvider.ANIMEGRATIS.id
        page.items.forEach {
            if (it.coverUrl.isNotBlank()) coverCache["$pid:${it.slug}"] = it.coverUrl
        }
        return page.copy(
            items = page.items.map { item ->
                val cachedAudio = detailAudioCache[item.slug]
                val resolvedCover = item.coverUrl.ifBlank {
                    coverCache["$pid:${item.slug}"]
                        ?.takeIf { it.isNotBlank() }
                        ?: JkAnimeParser.defaultCoverUrl(item.slug)
                }
                val hasSub = item.hasSub || (cachedAudio?.first == true)
                val hasDub = item.hasDub || (cachedAudio?.second == true)
                if (resolvedCover != item.coverUrl || hasSub != item.hasSub || hasDub != item.hasDub) {
                    item.copy(
                        coverUrl = resolvedCover,
                        hasSub = hasSub,
                        hasDub = hasDub,
                        pairedSubSlug = if (hasSub) item.slug else item.pairedSubSlug,
                        pairedDubSlug = if (hasDub) item.slug else item.pairedDubSlug
                    )
                } else {
                    item
                }
            }
        )
    }

    private fun applyClientSideFilters(
        page: DirectoryPage,
        filter: DirectoryFilter,
        allowMissingTypeBadge: Boolean = true
    ): DirectoryPage {
        val qLower = filter.query.trim().lowercase()
        val typeFilter = filter.type.trim().lowercase()
        val statusFilter = filter.status.trim().lowercase()

        // Detect whether the server ignored ?status=finalizado and returned mixed/unfiltered results
        val pageHasMixedUpcomingOrAiring = statusFilter in setOf("finalizado", "finalizados", "concluido") &&
            page.items.any { JkAnimeParser.isUpcomingOrAiring(it) }

        val filtered = page.items.filter { item ->
            if (JkAnimeParser.isSectionPlaceholderItem(item.title, item.slug)) return@filter false

            val queryOk = if (qLower.isBlank()) {
                true
            } else {
                val titleLower = item.title.lowercase()
                val slugLower = item.slug.lowercase().replace('-', ' ')
                qLower.split(Regex("\\s+")).all { word ->
                    titleLower.contains(word) || slugLower.contains(word)
                }
            }

            val itemType = item.type.lowercase()
            val isGenericOrBlankType = itemType.isBlank() || itemType == "latino"
            val typeOk = when (typeFilter) {
                "" -> true
                "peliculas", "pelicula", "movie" -> {
                    itemType.contains("pel") ||
                        itemType.contains("movie") ||
                        (allowMissingTypeBadge && isGenericOrBlankType)
                }
                "ovas", "ova" -> {
                    itemType.contains("ova") ||
                        itemType.contains("especial") ||
                        (allowMissingTypeBadge && isGenericOrBlankType)
                }
                "animes", "anime", "tv" -> {
                    itemType.contains("anime") ||
                        itemType.contains("serie") ||
                        itemType.contains("tv") ||
                        isGenericOrBlankType
                }
                else -> true
            }

            val itemStatus = item.status.lowercase()
            val statusOk = when (statusFilter) {
                "" -> true
                "emision", "en-emision" -> itemStatus.isBlank() ||
                    itemStatus.contains("emisi") ||
                    itemStatus.contains("curso") ||
                    itemStatus.contains("airing") ||
                    itemStatus.contains("ongoing")
                "finalizado", "finalizados", "concluido" -> {
                    if (JkAnimeParser.isUpcomingOrAiring(item)) {
                        false
                    } else if (pageHasMixedUpcomingOrAiring) {
                        // Server ignored the status filter: only keep items explicitly tagged as finished
                        JkAnimeParser.isExplicitlyCompleted(item)
                    } else {
                        itemStatus.isBlank() || JkAnimeParser.isExplicitlyCompleted(item)
                    }
                }
                "estreno", "proximamente" -> itemStatus.contains("estren") ||
                    itemStatus.contains("próxim") ||
                    itemStatus.contains("proxim") ||
                    itemStatus.contains("upcoming") ||
                    itemStatus.contains("por estrenar")
                else -> true
            }

            queryOk && typeOk && statusOk
        }

        // If strict metadata filter wiped all items while query already matched, prefer non-empty query matches
        val finalItems = if (filtered.isEmpty() && qLower.isNotBlank()) {
            page.items.filter { item ->
                val titleLower = item.title.lowercase()
                val slugLower = item.slug.lowercase().replace('-', ' ')
                qLower.split(Regex("\\s+")).all { word ->
                    titleLower.contains(word) || slugLower.contains(word)
                }
            }.ifEmpty { page.items }
        } else {
            filtered
        }
        return page.copy(items = finalItems)
    }

    suspend fun getAnimeDetail(
        slug: String,
        provider: AnimeProvider = _selectedProvider.value,
        forceRefresh: Boolean = false
    ): Result<AnimeDetail> {
        val cacheKey = "${provider.id}:$slug"
        if (!forceRefresh) {
            val cached = animeDetailCache[cacheKey]
            if (cached != null && System.currentTimeMillis() - cached.cachedAtMs < 300_000L) {
                return Result.success(cached.value)
            }
        }
        return runCatching {
            getJkAnimeDetail(slug)
        }.onSuccess { detail ->
            if (animeDetailCache.size >= 24) {
                animeDetailCache.entries.minByOrNull { it.value.cachedAtMs }?.key?.let { oldest ->
                    animeDetailCache.remove(oldest)
                }
            }
            animeDetailCache[cacheKey] = TimedCacheEntry(detail, System.currentTimeMillis())
        }
    }

    suspend fun getSimilarAnimes(detail: AnimeDetail): List<AnimeSummary> {
        val normalizedGenres = detail.genres
            .map { normalizeGenreKey(it) }
            .filter { it.isNotBlank() }
            .distinct()
            .take(2)

        val candidatesByGenre: List<List<AnimeSummary>> = if (normalizedGenres.isNotEmpty()) {
            coroutineScope {
                normalizedGenres.map { genreSlug ->
                    async {
                        runCatching {
                            browseDirectory(
                                DirectoryFilter(
                                    provider = detail.provider,
                                    genre = genreSlug,
                                    page = 1
                                )
                            ).getOrNull()?.items.orEmpty()
                        }.getOrDefault(emptyList())
                    }
                }.awaitAll()
            }
        } else {
            val typeFallback = if (detail.type.contains("pel", ignoreCase = true)) "peliculas" else "animes"
            listOf(
                runCatching {
                    browseDirectory(
                        DirectoryFilter(
                            provider = detail.provider,
                            type = typeFallback,
                            page = 1
                        )
                    ).getOrNull()?.items.orEmpty()
                }.getOrDefault(emptyList())
            )
        }

        val scoreMap = LinkedHashMap<String, Int>()
        val itemBySlug = LinkedHashMap<String, AnimeSummary>()
        candidatesByGenre.forEachIndexed { idx, list ->
            val genreWeight = if (idx == 0) 12 else 9
            list.forEach { item ->
                if (item.slug.equals(detail.slug, ignoreCase = true)) return@forEach
                val existing = itemBySlug[item.slug]
                if (existing == null || (existing.coverUrl.isBlank() && item.coverUrl.isNotBlank())) {
                    itemBySlug[item.slug] = item
                }
                val bonus = if (item.coverUrl.isNotBlank()) 2 else 0
                scoreMap[item.slug] = (scoreMap[item.slug] ?: 0) + genreWeight + bonus
            }
        }

        return itemBySlug.values
            .sortedByDescending { scoreMap[it.slug] ?: 0 }
            .take(12)
    }

    suspend fun getRelatedChronology(detail: AnimeDetail): List<AnimeRelation> {
        val cacheKey = "${detail.provider.id}:${detail.slug}"
        relationsCache[cacheKey]?.let { cached ->
            if (System.currentTimeMillis() - cached.cachedAtMs < 600_000L) {
                return cached.value
            }
        }

        val pid = detail.provider.id
        val bySlug = LinkedHashMap<String, AnimeRelation>()

        fun extractYearHint(vararg texts: String): Int? {
            for (t in texts) {
                val match = Regex("""\b(19[7-9]\d|20[0-3]\d)\b""").find(t)
                val y = match?.groupValues?.getOrNull(1)?.toIntOrNull()
                if (y != null) return y
            }
            return null
        }

        fun normalizeAccents(raw: String): String = raw.lowercase()
            .replace("á", "a").replace("é", "e").replace("í", "i")
            .replace("ó", "o").replace("ú", "u").replace("ñ", "n")

        fun canonicalCoreTitle(raw: String): String {
            return normalizeAccents(raw)
                .replace(Regex("""\(\s*(?:español\s+|espanol\s+|audio\s+)?(?:latino|castellano|sub\s+espanol|subtitulado|doblado|dub|sin\s+censura|uncensored|remastered|remasterizado|tv|hd)\s*\)"""), " ")
                .replace(Regex("""\[\s*(?:español\s+|espanol\s+|audio\s+)?(?:latino|castellano|sub\s+espanol|sin\s+censura|uncensored|hd|tv)\s*\]"""), " ")
                .replace(Regex("""\b(?:espanol\s+latino|audio\s+latino|latino|castellano|sub\s+espanol|sin\s+censura|uncensored|remastered|remasterizado)\b"""), " ")
                .replace(Regex("""[^a-z0-9\s]"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
        }

        val knownSameAnimeCores = buildSet {
            canonicalCoreTitle(detail.title).takeIf { it.length >= 3 }?.let(::add)
            canonicalCoreTitle(detail.slug.replace('-', ' ')).takeIf { it.length >= 3 }?.let(::add)
            detail.alternativeTitle
                .split(',', '/', ';', '|')
                .forEach { part ->
                    canonicalCoreTitle(part).takeIf { it.length >= 3 }?.let(::add)
                }
        }

        fun normalizeTitleWords(raw: String): List<String> = normalizeAccents(raw)
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .split(Regex("""\s+"""))
            .filter { it.length >= 2 }

        fun stripFranchiseBaseQuery(rawTitle: String): String {
            var q = rawTitle
                .replace(Regex("""\(\s*(?:español\s+|espanol\s+|audio\s+)?(?:latino|castellano|sub\s+espa[nñ]ol|sin\s+censura)\s*\)""", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("""\b(?:final\s+season|the\s+final\s+chapters?)\b""", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("""\b(?:\d+(?:st|nd|rd|th)\s+season|season\s+\d+|temporada\s+\d+|parte?\s+\d+|cour\s+\d+|s\d+)\b""", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("""\b(?:shippuden|brotherhood|super|kai|next\s+generations?|zero)\b""", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("""\b(?:latino|castellano|sub\s+espanol|sub\s+español|movie|pelicula|película|ova|oad)\b""", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("""\s+(?:II|III|IV|V|VI)\b"""), " ")
                .replace(Regex("""\s+\d{1,2}\s*$"""), " ")
                .replace(Regex("""[:\-–]+\s*$"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
            val words = q.split(' ').filter { it.isNotBlank() }
            if (words.size > 4) {
                q = words.take(3).joinToString(" ")
            }
            return q
        }

        fun computeChronologyRank(title: String, typeText: String = ""): Int {
            val l = normalizeAccents(title)
            val t = normalizeAccents(typeText)
            if ("spin" in t || "historia paralela" in t || Regex("""\b(?:spin-?off|gaiden|alternative|side\s+story|junior\s+high|chibi|mini)\b""").containsMatchIn(l)) {
                return 600
            }
            if ("pel" in t || "movie" in t || Regex("""\b(?:pelicula|movie|film|gekijouban)\b""").containsMatchIn(l)) return 500
            if ("ova" in t || "oad" in t || "especial" in t || Regex("""\b(?:ova|oad|especial|special)\b""").containsMatchIn(l)) return 550
            if (Regex("""\b(?:zero|episode\s*0|episodio\s*0|origin|first|beginning|precuela)\b|\s+0\s*$""").containsMatchIn(l)) return 20
            var rank = when {
                Regex("""\bfinal\s+season\b|\bthe\s+final\b|\bfinal\s+chapters?\b""").containsMatchIn(l) -> 900
                Regex("""\b(?:5th\s+season|season\s*5|temporada\s*5|s5|v)\b|\s+5\s*$""").containsMatchIn(l) -> 450
                Regex("""\b(?:4th\s+season|season\s*4|temporada\s*4|s4|iv)\b|\s+4\s*$""").containsMatchIn(l) -> 400
                Regex("""\b(?:3rd\s+season|season\s*3|temporada\s*3|s3|iii)\b|\s+3\s*$""").containsMatchIn(l) -> 300
                Regex("""\b(?:2nd\s+season|second\s+season|season\s*2|temporada\s*2|s2|ii|shippuden|brotherhood|after\s+story|next\s+generations?|thousand[- ]year\s+blood\s+war|sennen\s+kessen[- ]hen|arise\s+from\s+the\s+shadow|zoku|super|kai|daima)\b|\s+2\s*$""").containsMatchIn(l) -> 200
                Regex("""\b[a-z]+-hen\b""").containsMatchIn(l) -> 220
                else -> 100
            }
            if (Regex("""\b(?:part\s*2|parte\s*2|cour\s*2|2nd\s+cour)\b""").containsMatchIn(l)) {
                rank += 15
            }
            return rank
        }

        val currentRank = computeChronologyRank(detail.title, detail.type)

        fun isSameAnimeDuplicate(candTitle: String, candSlug: String, candRank: Int): Boolean {
            if (candRank != currentRank) return false
            val titleCore = canonicalCoreTitle(candTitle)
            val slugCore = canonicalCoreTitle(candSlug.replace('-', ' '))
            return titleCore in knownSameAnimeCores || slugCore in knownSameAnimeCores
        }

        // Seed with relations already scraped from the detail page HTML
        detail.relations.forEach { rel ->
            val cleanRelSlug = rel.slug.trim().trim('/')
            if (cleanRelSlug.isBlank() || cleanRelSlug.equals(detail.slug, ignoreCase = true)) return@forEach
            val rank = computeChronologyRank(rel.title, rel.relationType)
            if (rel.relationType == "Relacionado" && isSameAnimeDuplicate(rel.title, cleanRelSlug, rank)) {
                return@forEach
            }
            val cachedCover = rel.coverUrl.ifBlank { coverCache["$pid:$cleanRelSlug"].orEmpty() }
            bySlug[cleanRelSlug] = rel.copy(
                slug = cleanRelSlug,
                coverUrl = cachedCover,
                chronologyOrder = rank
            )
        }

        val hasExplicitPrequelOrSequel = bySlug.values.any {
            it.relationType == "Precuela" || it.relationType == "Secuela"
        }

        if (!hasExplicitPrequelOrSequel) {
            val baseQuery = stripFranchiseBaseQuery(detail.title)
            val baseWords = normalizeTitleWords(baseQuery).filter { it.length >= 3 }
            if (baseQuery.length >= 3 && baseWords.isNotEmpty()) {
                val searchResults = withTimeoutOrNull(8_000L) {
                    runCatching {
                        browseDirectory(
                            DirectoryFilter(
                                query = baseQuery,
                                provider = detail.provider,
                                page = 1
                            )
                        ).getOrNull()?.items.orEmpty()
                    }.getOrDefault(emptyList())
                }.orEmpty()

                val currentYear = extractYearHint(detail.airedInfo, detail.title, detail.status)
                val baseCorePrefix = canonicalCoreTitle(baseQuery)

                searchResults.forEach { item ->
                    val itemSlug = item.slug.trim().trim('/')
                    if (itemSlug.isBlank() || itemSlug.equals(detail.slug, ignoreCase = true)) return@forEach

                    val candCore = canonicalCoreTitle(item.title)
                    val candWords = (normalizeTitleWords(item.title) + normalizeTitleWords(itemSlug.replace('-', ' '))).toSet()
                    val firstMatch = baseWords.first() in candWords
                    val matchCount = baseWords.count { it in candWords }
                    val strongOverlap = when {
                        baseWords.size == 1 -> candCore == baseCorePrefix || candCore.startsWith("$baseCorePrefix ")
                        baseWords.size <= 3 -> matchCount == baseWords.size
                        else -> firstMatch && matchCount >= ((baseWords.size * 3) / 5).coerceAtLeast(2)
                    }
                    if (!strongOverlap) return@forEach

                    val candRank = computeChronologyRank(item.title, item.type)
                    if (isSameAnimeDuplicate(item.title, itemSlug, candRank)) return@forEach

                    val candYear = extractYearHint(item.episodeBadge, item.status, item.title)

                    val classifiedType = when {
                        candRank == 600 -> "Spin-off"
                        candRank == 500 -> "Película"
                        candRank == 550 -> "OVA / Especial"
                        candRank < currentRank -> "Precuela"
                        candRank > currentRank -> "Secuela"
                        candYear != null && currentYear != null && candYear < currentYear -> "Precuela"
                        candYear != null && currentYear != null && candYear > currentYear -> "Secuela"
                        else -> "Relacionado"
                    }

                    // Never pollute "Secuelas y precuelas" with generic search-only "Relacionado" entries
                    // (which are almost always alternative titles or dub variants).
                    if (classifiedType == "Relacionado") return@forEach

                    val existing = bySlug[itemSlug]
                    val resolvedCover = item.coverUrl.ifBlank { coverCache["$pid:$itemSlug"].orEmpty() }
                    if (existing == null) {
                        bySlug[itemSlug] = AnimeRelation(
                            slug = itemSlug,
                            title = item.title,
                            coverUrl = resolvedCover,
                            relationType = classifiedType,
                            chronologyOrder = candRank,
                            yearHint = candYear,
                            provider = detail.provider
                        )
                    } else {
                        bySlug[itemSlug] = existing.copy(
                            coverUrl = existing.coverUrl.ifBlank { resolvedCover },
                            yearHint = existing.yearHint ?: candYear,
                            relationType = if (existing.relationType == "Relacionado") {
                                classifiedType
                            } else {
                                existing.relationType
                            }
                        )
                    }
                }
            }
        }

        val typePriority = mapOf(
            "Precuela" to 0,
            "Secuela" to 1,
            "Película" to 2,
            "Spin-off" to 3,
            "OVA / Especial" to 4,
            "Relacionado" to 5
        )
        val sorted = bySlug.values
            .sortedWith(
                compareBy<AnimeRelation>(
                    { typePriority[it.relationType] ?: 6 },
                    { it.chronologyOrder },
                    { it.yearHint ?: Int.MAX_VALUE },
                    { it.title }
                )
            )
            .take(12)

        if (relationsCache.size >= 32) {
            relationsCache.entries.minByOrNull { it.value.cachedAtMs }?.key?.let { oldest ->
                relationsCache.remove(oldest)
            }
        }
        relationsCache[cacheKey] = TimedCacheEntry(sorted, System.currentTimeMillis())
        return sorted
    }

    private suspend fun getJkAnimeDetail(slug: String): AnimeDetail {
        val base = AnimeProvider.ANIMEGRATIS.baseUrl
        val detailUrl = JkAnimeParser.animePageUrl(slug)
        val html = httpClient.fetchHtml(detailUrl, referer = "$base/")
        harvestGenreLinks(html)
        var parsed = JkAnimeParser.parseAnimeDetail(slug, html)

        val defaultCover = JkAnimeParser.defaultCoverUrl(slug)
        val pid = AnimeProvider.ANIMEGRATIS.id
        val cachedCover = coverCache["$pid:$slug"]?.takeIf { it.isNotBlank() }

        if (parsed.episodes.isEmpty()) {
            val rendered = runCatching {
                httpClient.fetchRenderedHtml(detailUrl, referer = "$base/") { candidate ->
                    JkAnimeParser.parseAnimeDetail(slug, candidate).episodes.isNotEmpty()
                }
            }.getOrNull()
            if (!rendered.isNullOrBlank()) {
                val renderedParsed = JkAnimeParser.parseAnimeDetail(slug, rendered)
                val bestCover = when {
                    parsed.coverUrl.isNotBlank() && parsed.coverUrl != defaultCover -> parsed.coverUrl
                    renderedParsed.coverUrl.isNotBlank() && renderedParsed.coverUrl != defaultCover -> renderedParsed.coverUrl
                    else -> parsed.coverUrl.ifBlank { renderedParsed.coverUrl }
                }
                parsed = parsed.copy(
                    episodes = if (renderedParsed.episodes.size > parsed.episodes.size) renderedParsed.episodes else parsed.episodes,
                    pageRanges = if (renderedParsed.pageRanges.size > parsed.pageRanges.size) renderedParsed.pageRanges else parsed.pageRanges,
                    coverUrl = bestCover,
                    synopsis = parsed.synopsis.ifBlank { renderedParsed.synopsis },
                    genres = parsed.genres.ifEmpty { renderedParsed.genres },
                    relations = parsed.relations.ifEmpty { renderedParsed.relations },
                    hasDub = parsed.hasDub || renderedParsed.hasDub,
                    hasCastellano = parsed.hasCastellano || renderedParsed.hasCastellano
                )
            }
        }

        val resolvedCover = when {
            parsed.coverUrl.isNotBlank() && parsed.coverUrl != defaultCover -> parsed.coverUrl
            cachedCover != null && cachedCover != defaultCover -> cachedCover
            parsed.coverUrl.isNotBlank() -> parsed.coverUrl
            cachedCover != null -> cachedCover
            else -> defaultCover
        }
        if (resolvedCover != parsed.coverUrl) {
            parsed = parsed.copy(coverUrl = resolvedCover)
        }
        if (resolvedCover.isNotBlank() && (cachedCover == null || resolvedCover != defaultCover)) {
            coverCache["$pid:$slug"] = resolvedCover
        }
        detailAudioCache[slug] = parsed.hasSub to (parsed.hasDub || parsed.hasCastellano)
        if (parsed.episodes.isNotEmpty()) {
            episodeUrlCache[slug] = parsed.episodes.associate { it.number to it.url }
            maxEpisodeCache["$pid:$slug"] = parsed.episodes.maxOf { it.number }
            detailKnownExhaustiveCache["$pid:$slug"] = true
        }
        return parsed
    }

    suspend fun fetchEpisodesPage(
        slug: String,
        animeId: String,
        page: Int
    ): Result<List<EpisodeItem>> = fetchEpisodesPageResult(slug, animeId, page).map { it.episodes }

    suspend fun fetchEpisodesPageResult(
        slug: String,
        animeId: String,
        page: Int
    ): Result<JkAnimeParser.EpisodePageResult> = runCatching {
        val detail = getAnimeDetail(slug, AnimeProvider.ANIMEGRATIS).getOrNull()
        val all = detail?.episodes.orEmpty()
        val pageSize = 24
        val start = ((page - 1).coerceAtLeast(0)) * pageSize
        val slice = if (start < all.size) all.subList(start, minOf(start + pageSize, all.size)) else emptyList()
        JkAnimeParser.EpisodePageResult(
            episodes = slice,
            hasNextPage = start + pageSize < all.size
        )
    }

    suspend fun resolveEpisodeUrl(
        slug: String,
        episodeNumber: Int,
        provider: AnimeProvider = AnimeProvider.ANIMEGRATIS,
        explicitUrl: String = ""
    ): String {
        if (explicitUrl.isNotBlank() && explicitUrl.contains("animegratis.net", ignoreCase = true)) {
            return explicitUrl
        }
        val cached = episodeUrlCache[slug]?.get(episodeNumber)
        if (!cached.isNullOrBlank()) return cached
        return JkAnimeParser.episodePageUrl(slug, episodeNumber)
    }

    suspend fun getEpisodePlaybackInfo(
        slug: String,
        episodeNumber: Int,
        provider: AnimeProvider = AnimeProvider.ANIMEGRATIS,
        episodeUrl: String = ""
    ): Result<com.example.model.EpisodePlaybackInfo> = runCatching {
        val targetUrl = resolveEpisodeUrl(slug, episodeNumber, AnimeProvider.ANIMEGRATIS, episodeUrl)
        val referer = JkAnimeParser.animePageUrl(slug)
        val html = httpClient.fetchHtml(targetUrl, referer = referer)
        var effectiveHtml = html
        var servers = JkAnimeParser.parseEpisodeServers(html, targetUrl)
        var pageHasNextHint = JkAnimeParser.parseHasNextEpisode(html, slug, episodeNumber)

        val expectsDub = detailAudioCache[slug]?.second == true
        val initialAltUrls = JkAnimeParser.parseAlternateLanguageEpisodeUrls(effectiveHtml, targetUrl)
        val missingExpectedDub = expectsDub &&
            servers.none { it.audioType.equals("dub", true) || it.audioType.equals("castellano", true) } &&
            initialAltUrls.isEmpty()

        if (servers.isEmpty() || missingExpectedDub) {
            val baseCount = servers.size
            val rendered = runCatching {
                httpClient.fetchRenderedHtml(targetUrl, referer = referer) { candidate ->
                    val parsed = JkAnimeParser.parseEpisodeServers(candidate, targetUrl)
                    if (baseCount == 0) {
                        parsed.isNotEmpty()
                    } else {
                        parsed.size > baseCount ||
                            parsed.any { it.audioType.equals("dub", true) || it.audioType.equals("castellano", true) } ||
                            JkAnimeParser.parseAlternateLanguageEpisodeUrls(candidate, targetUrl).isNotEmpty()
                    }
                }
            }.getOrNull()
            if (!rendered.isNullOrBlank()) {
                val renderedServers = JkAnimeParser.parseEpisodeServers(rendered, targetUrl)
                if (renderedServers.size >= servers.size) {
                    effectiveHtml = rendered
                    servers = renderedServers
                }
                if (pageHasNextHint == null) {
                    pageHasNextHint = JkAnimeParser.parseHasNextEpisode(rendered, slug, episodeNumber)
                }
            }
        }

        // Fetch any alternate-language episode tab links (?lang=, ?audio=, /episodio-N-latino, etc.)
        val altLangUrls = JkAnimeParser.parseAlternateLanguageEpisodeUrls(effectiveHtml, targetUrl)
        if (altLangUrls.isNotEmpty()) {
            val existingAudioTypes = servers
                .map { it.audioType.trim().lowercase() }
                .filter { it.isNotBlank() }
                .toMutableSet()
            val merged = servers.toMutableList()
            val urlToIdx = linkedMapOf<String, Int>()
            merged.forEachIndexed { i, s ->
                urlToIdx[s.decodedEmbedUrl.ifBlank { s.rawUrl }.trim().lowercase()] = i
            }

            for ((altAudio, altUrl) in altLangUrls) {
                val normAudio = altAudio.trim().lowercase()
                if (normAudio.isNotBlank() && normAudio in existingAudioTypes) continue
                val altHtml = runCatching {
                    httpClient.fetchHtml(altUrl, referer = targetUrl)
                }.getOrNull()
                if (altHtml.isNullOrBlank()) continue
                val altServers = JkAnimeParser.parseEpisodeServers(altHtml, altUrl)
                altServers.forEach { s ->
                    val taggedAudio = s.audioType.trim().lowercase().ifBlank { normAudio }
                    val urlKey = s.decodedEmbedUrl.ifBlank { s.rawUrl }.trim().lowercase()
                    val existingIdx = urlToIdx[urlKey]
                    if (existingIdx != null) {
                        val existing = merged[existingIdx]
                        if (existing.audioType.isBlank() && taggedAudio.isNotBlank()) {
                            merged[existingIdx] = existing.copy(audioType = taggedAudio)
                            existingAudioTypes.add(taggedAudio)
                        }
                    } else {
                        val tagged = if (taggedAudio != s.audioType) s.copy(audioType = taggedAudio) else s
                        urlToIdx[urlKey] = merged.size
                        merged.add(tagged)
                        if (taggedAudio.isNotBlank()) existingAudioTypes.add(taggedAudio)
                    }
                }
            }
            servers = merged
        }

        val hasNext = checkHasNextEpisode(slug, episodeNumber, AnimeProvider.ANIMEGRATIS, pageHasNextHint)
        com.example.model.EpisodePlaybackInfo(
            servers = servers,
            hasNextEpisode = hasNext,
            resolvedEpisodeUrl = targetUrl
        )
    }

    private suspend fun checkHasNextEpisode(
        slug: String,
        episodeNumber: Int,
        provider: AnimeProvider,
        pageHasNextHint: Boolean?
    ): Boolean {
        val key = "${AnimeProvider.ANIMEGRATIS.id}:$slug"
        val cachedMax = maxEpisodeCache[key]
        if (cachedMax != null && episodeNumber < cachedMax) return true
        if (detailKnownExhaustiveCache[key] == true && cachedMax != null) {
            return episodeNumber < cachedMax
        }
        if (pageHasNextHint == true) return true
        val detail = runCatching { getAnimeDetail(slug, AnimeProvider.ANIMEGRATIS).getOrNull() }.getOrNull()
        val detailMax = detail?.episodes?.maxOfOrNull { it.number } ?: 0
        if (detailMax > 0) {
            maxEpisodeCache[key] = detailMax
            return episodeNumber < detailMax
        }
        return pageHasNextHint ?: false
    }

    suspend fun resolveServerVideo(
        server: VideoServer,
        slug: String,
        episodeNumber: Int,
        provider: AnimeProvider = AnimeProvider.ANIMEGRATIS,
        episodeUrl: String = "",
        allowWebSniff: Boolean = false,
        forceWebSniff: Boolean = false
    ): Result<ResolvedVideo> = runCatching {
        val epUrl = resolveEpisodeUrl(slug, episodeNumber, AnimeProvider.ANIMEGRATIS, episodeUrl)
        streamResolver.resolve(
            server = server,
            episodePageUrl = epUrl,
            providerBaseUrl = AnimeProvider.ANIMEGRATIS.baseUrl,
            allowWebSniff = allowWebSniff,
            forceWebSniff = forceWebSniff
        )
    }

    suspend fun saveWatchProgress(entry: WatchHistoryEntry) {
        val profile = profileStore?.activeProfileFlow?.firstOrNull()
        val currentProfileId = profile?.id ?: ProfileStore.DEFAULT_PROFILE_ID
        val updatedEntry = entry.copy(profileId = currentProfileId)
        historyStore?.upsertProgress(updatedEntry)
        appContext?.let { ctx ->
            WidgetSnapshotStore.updateContinueWatching(
                context = ctx,
                profileName = profile?.name ?: "Otaku",
                latestEntry = updatedEntry
            )
        }
        val uid = currentSignedInUserId()
        val syncRepo = cloudSyncRepo
        if (uid != null && syncRepo != null) {
            val throttleKey = "${currentProfileId}:${updatedEntry.providerId}:${updatedEntry.animeSlug}:${updatedEntry.episodeNumber}"
            val now = System.currentTimeMillis()
            val lastSync = lastCloudHistorySyncAt[throttleKey] ?: 0L
            val nearEnd = updatedEntry.durationMs > 0L && updatedEntry.positionMs >= updatedEntry.durationMs - 20_000L
            if (now - lastSync >= 12_000L || nearEnd) {
                lastCloudHistorySyncAt[throttleKey] = now
                repositoryScope.launch {
                    syncRepo.upsertHistory(uid, updatedEntry)
                }
            }
        }
    }

    suspend fun removeWatchHistoryEntry(slug: String, episodeNumber: Int, providerId: String) {
        val currentProfileId = profileStore?.activeProfileFlow?.firstOrNull()?.id
            ?: ProfileStore.DEFAULT_PROFILE_ID
        historyStore?.removeEntry(currentProfileId, providerId, slug, episodeNumber)
        syncWidgetContinueWatching(currentProfileId)
        val uid = currentSignedInUserId()
        val syncRepo = cloudSyncRepo
        if (uid != null && syncRepo != null) {
            repositoryScope.launch {
                syncRepo.deleteHistoryEntry(uid, currentProfileId, providerId, slug, episodeNumber)
            }
        }
    }

    suspend fun clearWatchHistory() {
        val currentProfileId = profileStore?.activeProfileFlow?.firstOrNull()?.id
            ?: ProfileStore.DEFAULT_PROFILE_ID
        historyStore?.clearProfile(currentProfileId)
        syncWidgetContinueWatching(currentProfileId)
        val uid = currentSignedInUserId()
        val syncRepo = cloudSyncRepo
        if (uid != null && syncRepo != null) {
            repositoryScope.launch {
                syncRepo.clearProfileHistory(uid, currentProfileId)
            }
        }
    }

    private suspend fun syncWidgetContinueWatching(profileId: String) {
        val ctx = appContext ?: return
        val profileName = profileStore?.profilesFlow?.firstOrNull()
            ?.firstOrNull { it.id == profileId }?.name ?: "Otaku"
        val latestEntry = historyStore?.historyFlow?.firstOrNull()
            ?.firstOrNull { it.profileId == profileId }
        WidgetSnapshotStore.updateContinueWatching(
            context = ctx,
            profileName = profileName,
            latestEntry = latestEntry
        )
    }

    private fun harvestGenreLinks(html: String) {
        if (html.isBlank()) return
        val links = JkAnimeParser.discoverGenreLinks(html)
        links.forEach { (key, url) ->
            discoveredGenreUrls.putIfAbsent(key, url)
            val norm = normalizeGenreKey(key)
            if (norm.isNotBlank()) discoveredGenreUrls.putIfAbsent(norm, url)
            learnGenrePatternFromUrl(url)
        }
    }

    private fun learnGenrePatternFromUrl(url: String) {
        val qMatch = Regex("""[?&](genres?(?:\[\]|%5B%5D)?|generos?(?:\[\]|%5B%5D)?)=([^&#]+)""", RegexOption.IGNORE_CASE)
            .find(url)
        if (qMatch != null) {
            val param = qMatch.groupValues[1]
                .replace("%5B", "[", ignoreCase = true)
                .replace("%5D", "]", ignoreCase = true)
            if (param.isNotBlank()) learnedGenreParam = param
            return
        }
        val pMatch = Regex("""((?:/directorio)?/(?:generos?|genres?)/)[^/?#]+""", RegexOption.IGNORE_CASE)
            .find(url)
        if (pMatch != null) {
            learnedGenrePathPrefix = pMatch.groupValues[1].lowercase()
        }
    }

    private fun mergeFilterOptions(
        existing: JkAnimeParser.DirectoryFilterOptions?,
        incoming: JkAnimeParser.DirectoryFilterOptions
    ): JkAnimeParser.DirectoryFilterOptions {
        if (existing == null) return incoming
        return JkAnimeParser.DirectoryFilterOptions(
            typeParamName = if (incoming.typeValues.isNotEmpty()) incoming.typeParamName else existing.typeParamName,
            statusParamName = if (incoming.statusValues.isNotEmpty()) incoming.statusParamName else existing.statusParamName,
            genreParamName = if (incoming.genreValues.isNotEmpty() || incoming.genreUrls.isNotEmpty()) incoming.genreParamName else existing.genreParamName,
            typeValues = existing.typeValues + incoming.typeValues,
            statusValues = existing.statusValues + incoming.statusValues,
            genreValues = existing.genreValues + incoming.genreValues,
            genreUrls = existing.genreUrls + incoming.genreUrls
        )
    }

    private fun matchesSlugBaseline(items: List<AnimeSummary>, baseline: List<String>): Boolean {
        if (baseline.size < 6 || items.size < 6) return false
        val sampleSize = minOf(10, items.size, baseline.size)
        val itemSample = items.take(sampleSize).map { it.slug.lowercase() }
        val baseSample = baseline.take(sampleSize)
        val baseSet = baseline.toHashSet()
        val overlap = itemSample.count { it in baseSet }
        val top3Same = itemSample.take(3) == baseSample.take(3)
        return (overlap * 100 / sampleSize >= 90) || (top3Same && overlap * 100 / sampleSize >= 75)
    }

    private fun stripAccentsSimple(raw: String): String {
        return raw.trim().lowercase()
            .replace("á", "a").replace("à", "a").replace("ä", "a").replace("â", "a")
            .replace("é", "e").replace("è", "e").replace("ë", "e").replace("ê", "e")
            .replace("í", "i").replace("ì", "i").replace("ï", "i").replace("î", "i")
            .replace("ó", "o").replace("ò", "o").replace("ö", "o").replace("ô", "o").replace("ō", "o")
            .replace("ú", "u").replace("ù", "u").replace("ü", "u").replace("û", "u")
            .replace("ñ", "n")
    }

    private fun genreLookupKeys(rawGenre: String): List<String> {
        val norm = normalizeGenreKey(rawGenre)
        val extra = when (norm) {
            "accion" -> listOf("Acción", "accion", "Action", "action")
            "aventura" -> listOf("Aventura", "aventura", "Adventure", "adventure")
            "comedia" -> listOf("Comedia", "comedia", "Comedy", "comedy")
            "drama" -> listOf("Drama", "drama")
            "fantasia" -> listOf("Fantasía", "fantasia", "Fantasy", "fantasy")
            "romance" -> listOf("Romance", "romance")
            "sci-fi" -> listOf("Ciencia Ficción", "ciencia-ficcion", "ciencia ficcion", "Sci-Fi", "sci-fi", "scifi", "Science Fiction")
            "seinen" -> listOf("Seinen", "seinen")
            "shounen" -> listOf("Shounen", "shounen", "Shonen", "shonen", "Shōnen")
            "shoujo" -> listOf("Shoujo", "shoujo", "Shojo", "shojo", "Shōjo")
            "isekai" -> listOf("Isekai", "isekai")
            "sobrenatural" -> listOf("Sobrenatural", "sobrenatural", "Supernatural", "supernatural")
            "misterio" -> listOf("Misterio", "misterio", "Mystery", "mystery")
            "deportes" -> listOf("Deportes", "deportes", "Sports", "sports", "Deporte")
            "escolar" -> listOf("Escolar", "escolar", "School", "school", "Colegial")
            "terror" -> listOf("Terror", "terror", "Horror", "horror")
            "psicologico" -> listOf("Psicológico", "psicologico", "Psychological", "psychological")
            "recuentos-de-la-vida" -> listOf("Recuentos de la vida", "recuentos-de-la-vida", "Slice of Life", "slice-of-life", "Cosas de la vida")
            "suspense" -> listOf("Suspenso", "suspenso", "Suspense", "suspense", "Thriller", "thriller")
            "artes-marciales" -> listOf("Artes Marciales", "artes-marciales", "Martial Arts", "martial-arts")
            "historico" -> listOf("Histórico", "historico", "Historical", "historical")
            "musica" -> listOf("Música", "musica", "Music", "music")
            "superpoderes" -> listOf("Superpoderes", "superpoderes", "Super Power", "super-power")
            "magia" -> listOf("Magia", "magia", "Magic", "magic")
            "mecha" -> listOf("Mecha", "mecha")
            "militar" -> listOf("Militar", "militar", "Military", "military")
            "demonios" -> listOf("Demonios", "demonios", "Demons", "demons")
            "vampiros" -> listOf("Vampiros", "vampiros", "Vampire", "vampire", "Vampires")
            "juegos" -> listOf("Juegos", "juegos", "Game", "game", "Games")
            "ecchi" -> listOf("Ecchi", "ecchi")
            "harem" -> listOf("Harem", "harem")
            "parodia" -> listOf("Parodia", "parodia", "Parody", "parody")
            "policial" -> listOf("Policial", "policial", "Police", "police")
            "samurai" -> listOf("Samurái", "Samurai", "samurai")
            "espacial" -> listOf("Espacial", "espacial", "Space", "space")
            "josei" -> listOf("Josei", "josei")
            "infantil" -> listOf("Infantil", "infantil", "Kids", "kids")
            "gore" -> listOf("Gore", "gore")
            "fantasia-oscura" -> listOf("Fantasía Oscura", "fantasia-oscura", "Dark Fantasy", "dark-fantasy")
            else -> {
                val spacedTitle = norm.split("-").filter { it.isNotBlank() }
                    .joinToString(" ") { p -> p.replaceFirstChar { it.uppercaseChar() } }
                listOfNotNull(
                    spacedTitle.takeIf { it.isNotBlank() },
                    rawGenre.trim().takeIf { it.isNotBlank() },
                    norm.takeIf { it.isNotBlank() }
                )
            }
        }
        return (extra + listOf(rawGenre.trim(), norm))
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
    }

    private fun resolveDiscoveredGenreUrl(rawGenre: String): String? {
        if (discoveredGenreUrls.isEmpty() || rawGenre.isBlank()) return null
        val keys = genreLookupKeys(rawGenre)
        for (k in keys) {
            val low = stripAccentsSimple(k)
            discoveredGenreUrls[low]?.let { return it }
            discoveredGenreUrls[low.replace(" ", "-")]?.let { return it }
            val norm = normalizeGenreKey(k)
            discoveredGenreUrls[norm]?.let { return it }
        }
        return null
    }

    private fun buildAnimeGratisDirectoryUrl(
        dirPath: String,
        filter: DirectoryFilter,
        includeQuery: Boolean = false,
        typeOverride: String? = null,
        statusOverride: String? = null,
        genreOverride: String? = null,
        typeParamName: String = "type",
        statusParamName: String = "status",
        genreParamName: String = "genre"
    ): String {
        val params = mutableListOf<String>()
        if (includeQuery && filter.query.isNotBlank()) {
            params.add("q=${URLEncoder.encode(filter.query.trim(), "UTF-8")}")
        }
        val mappedType = typeOverride ?: when (filter.type.lowercase()) {
            "animes", "tv", "serie", "series" -> "series"
            "peliculas", "pelicula", "movie" -> "movie"
            "ovas", "ova" -> "ova"
            "ona" -> "ona"
            "especial", "special" -> "especial"
            "seasonal", "temporada" -> "seasonal"
            else -> filter.type.trim()
        }
        val mappedStatus = statusOverride ?: when (filter.status.lowercase()) {
            "emision", "en-emision" -> "En emisión"
            "finalizado", "finalizados", "concluido" -> "Finalizado"
            "estreno", "proximamente" -> "Próximamente"
            else -> filter.status.trim()
        }
        val mappedGenre = genreOverride ?: filter.genre.trim()
        if (mappedType.isNotBlank()) {
            params.add("$typeParamName=${URLEncoder.encode(mappedType, "UTF-8")}")
        }
        if (mappedStatus.isNotBlank()) {
            params.add("$statusParamName=${URLEncoder.encode(mappedStatus, "UTF-8")}")
        }
        if (mappedGenre.isNotBlank()) {
            params.add("$genreParamName=${URLEncoder.encode(mappedGenre, "UTF-8")}")
        }
        if (filter.page > 1) {
            params.add("page=${filter.page}")
        }
        return if (params.isEmpty()) dirPath else "$dirPath?${params.joinToString("&")}"
    }

    private fun resolveDynamicOptionValue(
        map: Map<String, String>,
        keys: List<String>
    ): String? {
        if (map.isEmpty()) return null
        val entries = map.entries.map { (label, value) ->
            Triple(
                stripAccentsSimple(label).replace("-", " ").replace(Regex("""\s+"""), " ").trim(),
                stripAccentsSimple(value).replace("-", " ").replace(Regex("""\s+"""), " ").trim(),
                value
            )
        }
        // Pass 1: exact normalized match on label or value
        for (k in keys) {
            val target = stripAccentsSimple(k).replace("-", " ").replace(Regex("""\s+"""), " ").trim()
            if (target.isBlank()) continue
            entries.firstOrNull { (labelNorm, valueNorm, rawVal) ->
                labelNorm == target || valueNorm == target || rawVal.equals(k, ignoreCase = true)
            }?.let { return it.third }
        }
        // Pass 2: word-boundary / contains match on label
        for (k in keys) {
            val target = stripAccentsSimple(k).replace("-", " ").replace(Regex("""\s+"""), " ").trim()
            if (target.length < 3) continue
            val wordRegex = Regex("""\b${Regex.escape(target)}\b""")
            entries.firstOrNull { (labelNorm, _, _) ->
                wordRegex.containsMatchIn(labelNorm)
            }?.let { return it.third }
        }
        return null
    }

    private fun buildJkDirectoryCandidateUrls(filter: DirectoryFilter): List<String> {
        val base = AnimeProvider.ANIMEGRATIS.baseUrl
        val isDubDir = filter.audio.equals("dub", ignoreCase = true)
        val dirPath = if (isDubDir) "$base/directorio/doblado" else "$base/directorio"
        val pageSuffix = if (filter.page > 1) "?page=${filter.page}" else ""
        val typeLower = filter.type.trim().lowercase()
        val statusLower = filter.status.trim().lowercase()
        val hasGenre = filter.genre.isNotBlank()
        val opts = jkDirectoryFilterOptions

        val candidates = mutableListOf<String>()

        fun appendPage(rawUrl: String): String {
            if (filter.page <= 1) return rawUrl
            val sep = if (rawUrl.contains("?")) "&" else "?"
            return "$rawUrl${sep}page=${filter.page}"
        }

        // Prioritize live-discovered nav/section URLs extracted from animegratis.net HTML
        if (!isDubDir && !hasGenre) {
            when {
                typeLower in setOf("peliculas", "pelicula", "movie") && statusLower.isBlank() ->
                    discoveredSectionUrls["peliculas"]?.let { candidates.add(appendPage(it)) }
                typeLower in setOf("ovas", "ova") && statusLower.isBlank() ->
                    discoveredSectionUrls["ovas"]?.let { candidates.add(appendPage(it)) }
                statusLower in setOf("finalizado", "finalizados", "concluido") && typeLower.isBlank() ->
                    discoveredSectionUrls["finalizado"]?.let { candidates.add(appendPage(it)) }
                statusLower in setOf("emision", "en-emision") && typeLower.isBlank() ->
                    discoveredSectionUrls["emision"]?.let { candidates.add(appendPage(it)) }
            }
        }

        // Prioritize exact live-discovered genre link when filtering solely by genre
        if (hasGenre && typeLower.isBlank() && statusLower.isBlank()) {
            resolveDiscoveredGenreUrl(filter.genre)?.let { exactUrl ->
                val adjusted = if (isDubDir && exactUrl.contains("/directorio?") && !exactUrl.contains("/directorio/doblado")) {
                    exactUrl.replace("/directorio?", "/directorio/doblado?")
                } else {
                    exactUrl
                }
                if (!isDubDir || adjusted.contains("/directorio/doblado")) {
                    candidates.add(appendPage(adjusted))
                }
            }
        }

        // Use dynamically discovered directory <select> / checkbox / link filter options first if available
        if (opts != null && (typeLower.isNotBlank() || statusLower.isNotBlank() || hasGenre)) {
            val dynType = when (typeLower) {
                "peliculas", "pelicula", "movie" -> resolveDynamicOptionValue(opts.typeValues, listOf("película", "pelicula", "movie", "peliculas", "film"))
                "ovas", "ova" -> resolveDynamicOptionValue(opts.typeValues, listOf("ova", "especial"))
                "animes", "tv", "serie", "series" -> resolveDynamicOptionValue(opts.typeValues, listOf("serie", "series", "tv", "anime"))
                else -> if (typeLower.isNotBlank()) resolveDynamicOptionValue(opts.typeValues, listOf(typeLower)) else null
            }
            val dynStatus = when (statusLower) {
                "emision", "en-emision" -> resolveDynamicOptionValue(opts.statusValues, listOf("emisión", "emision", "airing"))
                "finalizado", "finalizados", "concluido" -> resolveDynamicOptionValue(opts.statusValues, listOf("finalizado", "completed", "concluido"))
                "estreno", "proximamente" -> resolveDynamicOptionValue(opts.statusValues, listOf("próximamente", "proximamente", "estreno"))
                else -> if (statusLower.isNotBlank()) resolveDynamicOptionValue(opts.statusValues, listOf(statusLower)) else null
            }
            val dynGenre = if (hasGenre) {
                resolveDynamicOptionValue(opts.genreValues, genreLookupKeys(filter.genre))
            } else {
                null
            }
            if (dynType != null || dynStatus != null || dynGenre != null) {
                candidates.add(
                    buildAnimeGratisDirectoryUrl(
                        dirPath = dirPath,
                        filter = filter,
                        typeOverride = dynType,
                        statusOverride = dynStatus,
                        genreOverride = dynGenre,
                        typeParamName = opts.typeParamName,
                        statusParamName = opts.statusParamName,
                        genreParamName = opts.genreParamName
                    )
                )
            }
        }

        // Dedicated movie routes, query param variants, and JSON catalog API fallbacks
        if (typeLower in setOf("peliculas", "pelicula", "movie")) {
            if (!isDubDir && !hasGenre && statusLower.isBlank()) {
                candidates.add("$base/peliculas$pageSuffix")
                candidates.add("$base/directorio/peliculas$pageSuffix")
                candidates.add("$base/pelicula$pageSuffix")
                candidates.add("$base/tipo/pelicula$pageSuffix")
            }
            candidates.add(buildAnimeGratisDirectoryUrl(dirPath, filter, typeOverride = "movie"))
            candidates.add(buildAnimeGratisDirectoryUrl(dirPath, filter, typeOverride = "pelicula"))
            candidates.add(buildAnimeGratisDirectoryUrl(dirPath, filter, typeOverride = "Película"))
            candidates.add(buildAnimeGratisDirectoryUrl(dirPath, filter, typeOverride = "peliculas"))
            candidates.add(buildAnimeGratisDirectoryUrl(dirPath, filter, typeOverride = "pelicula", typeParamName = "tipo"))
            candidates.add(buildAnimeGratisDirectoryUrl(dirPath, filter, typeOverride = "Película", typeParamName = "tipo"))
            candidates.add(buildAnimeGratisDirectoryUrl(dirPath, filter, typeOverride = "movie", typeParamName = "format"))
            candidates.add(appendPage("$base/api/animes?type=movie"))
            candidates.add(appendPage("$base/api/animes?type=pelicula"))
            candidates.add(appendPage("$base/api/animes/search?type=movie"))
        } else if (!hasGenre) {
            candidates.add(buildAnimeGratisDirectoryUrl(dirPath, filter))
        }

        if (hasGenre) {
            val keys = genreLookupKeys(filter.genre)
            val displayEs = keys.firstOrNull().orEmpty()
            val slugKey = normalizeGenreKey(filter.genre)
            val slugVariants = keys
                .map { stripAccentsSimple(it).replace(Regex("""\s+"""), "-") }
                .filter { it.isNotBlank() }
                .distinct()
            val valueVariants = buildList {
                if (displayEs.isNotBlank()) add(displayEs)
                if (slugKey.isNotBlank()) add(slugKey)
                keys.firstOrNull { stripAccentsSimple(it) != stripAccentsSimple(displayEs) && stripAccentsSimple(it) != slugKey }
                    ?.let { add(it) }
            }.distinct().take(3)

            val paramNames = buildList {
                learnedGenreParam?.let { add(it) }
                opts?.genreParamName?.let { add(it) }
                add("genre")
                add("genero")
                add("genres")
            }.distinct()

            // Try learned dedicated path prefix early if available
            val learnedPrefix = learnedGenrePathPrefix
            if (!learnedPrefix.isNullOrBlank() && typeLower.isBlank() && statusLower.isBlank() && !isDubDir) {
                slugVariants.take(2).forEach { s ->
                    candidates.add("$base$learnedPrefix${URLEncoder.encode(s, "UTF-8")}$pageSuffix")
                }
            }

            // Primary query-parameter combinations (first 2 param names, e.g. genre & genero)
            for (pName in paramNames.take(2)) {
                for (gVal in valueVariants) {
                    candidates.add(
                        buildAnimeGratisDirectoryUrl(
                            dirPath = dirPath,
                            filter = filter,
                            genreOverride = gVal,
                            genreParamName = pName
                        )
                    )
                }
            }

            // Dedicated genre path routes (tried before rarer query param names)
            if (typeLower.isBlank() && statusLower.isBlank() && !isDubDir) {
                val primarySlug = URLEncoder.encode(slugVariants.firstOrNull() ?: slugKey, "UTF-8")
                candidates.add("$base/genero/$primarySlug$pageSuffix")
                candidates.add("$base/generos/$primarySlug$pageSuffix")
                candidates.add("$base/directorio/genero/$primarySlug$pageSuffix")
                slugVariants.drop(1).take(1).forEach { altSlug ->
                    val enc = URLEncoder.encode(altSlug, "UTF-8")
                    candidates.add("$base/genero/$enc$pageSuffix")
                    candidates.add("$base/genre/$enc$pageSuffix")
                }
            }

            // Secondary query-parameter names (e.g. genres)
            for (pName in paramNames.drop(2)) {
                for (gVal in valueVariants.take(2)) {
                    candidates.add(
                        buildAnimeGratisDirectoryUrl(
                            dirPath = dirPath,
                            filter = filter,
                            genreOverride = gVal,
                            genreParamName = pName
                        )
                    )
                }
            }

            // JSON catalog API fallbacks
            if (typeLower.isBlank() && statusLower.isBlank() && !isDubDir) {
                val primaryVal = URLEncoder.encode(displayEs.ifBlank { slugKey }, "UTF-8")
                val slugVal = URLEncoder.encode(slugKey, "UTF-8")
                candidates.add(appendPage("$base/api/animes?genre=$primaryVal"))
                candidates.add(appendPage("$base/api/animes?genre=$slugVal"))
                candidates.add(appendPage("$base/api/animes?genero=$slugVal"))
            }
        }
        if (typeLower in setOf("animes", "tv", "serie", "series")) {
            candidates.add(buildAnimeGratisDirectoryUrl(dirPath, filter, typeOverride = "seasonal"))
        }
        if (typeLower in setOf("ovas", "ova")) {
            if (!isDubDir && !hasGenre && statusLower.isBlank()) {
                candidates.add("$base/ovas$pageSuffix")
            }
            candidates.add(buildAnimeGratisDirectoryUrl(dirPath, filter, typeOverride = "ova"))
            candidates.add(buildAnimeGratisDirectoryUrl(dirPath, filter, typeOverride = "OVA"))
            candidates.add(buildAnimeGratisDirectoryUrl(dirPath, filter, typeOverride = "especial"))
        }
        if (statusLower in setOf("finalizado", "finalizados", "concluido")) {
            if (!isDubDir && !hasGenre && typeLower.isBlank()) {
                candidates.add("$base/finalizados$pageSuffix")
                candidates.add("$base/directorio/finalizados$pageSuffix")
            }
            candidates.add(buildAnimeGratisDirectoryUrl(dirPath, filter, statusOverride = "Finalizado"))
            candidates.add(buildAnimeGratisDirectoryUrl(dirPath, filter, statusOverride = "finalizado"))
            candidates.add(buildAnimeGratisDirectoryUrl(dirPath, filter, statusOverride = "completed"))
            candidates.add(buildAnimeGratisDirectoryUrl(dirPath, filter, statusOverride = "Finalizado", statusParamName = "estado"))
            candidates.add(buildAnimeGratisDirectoryUrl(dirPath, filter, statusOverride = "finalizado", statusParamName = "estado"))
            candidates.add(appendPage("$base/api/animes?status=completed"))
            candidates.add(appendPage("$base/api/animes?status=finalizado"))
        }
        if (statusLower in setOf("emision", "en-emision")) {
            candidates.add(buildAnimeGratisDirectoryUrl(dirPath, filter, statusOverride = "En emisión"))
            candidates.add(buildAnimeGratisDirectoryUrl(dirPath, filter, statusOverride = "emision"))
            candidates.add(buildAnimeGratisDirectoryUrl(dirPath, filter, statusOverride = "emision", statusParamName = "estado"))
        }
        return candidates.distinct()
    }

    private fun normalizeGenreKey(raw: String): String {
        val clean = raw.trim().lowercase()
            .replace("á", "a")
            .replace("é", "e")
            .replace("í", "i")
            .replace("ó", "o")
            .replace("ú", "u")
            .replace("ü", "u")
            .replace("ñ", "n")
            .replace(Regex("""[^a-z0-9\s-]"""), "")
            .replace(Regex("""\s+"""), "-")
            .trim('-')
        return when (clean) {
            "ciencia-ficcion", "ciencias-ficcion", "scifi" -> "sci-fi"
            "shonen" -> "shounen"
            "shojo" -> "shoujo"
            "recuentos-de-la-vida", "slice-of-life", "cosas-de-la-vida" -> "recuentos-de-la-vida"
            "colegial" -> "escolar"
            "suspenso" -> "suspense"
            else -> clean
        }
    }
}
