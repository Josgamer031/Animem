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
        val priority = if (provider == AnimeProvider.JKANIME) {
            listOf("desu", "ok.ru", "okru", "mp4upload", "voe", "streamwish", "filemoon", "vidhide", "streamtape", "mixdrop", "dood")
        } else {
            // LatAnime: prefer hosts that serve clean progressive MP4 / standard HLS before multi-CDN obfuscated hosts
            listOf("ok.ru", "okru", "mp4upload", "voe", "streamtape", "filemoon", "streamwish", "vidhide", "mixdrop", "dood")
        }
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

    private val _selectedProvider = MutableStateFlow(AnimeProvider.JKANIME)
    val selectedProvider: StateFlow<AnimeProvider> = _selectedProvider.asStateFlow()

    private val _pendingExploreGenre = MutableStateFlow<Pair<AnimeProvider, String>?>(null)
    val pendingExploreGenre: StateFlow<Pair<AnimeProvider, String>?> = _pendingExploreGenre.asStateFlow()

    private val _pendingExploreFilter = MutableStateFlow<DirectoryFilter?>(null)
    val pendingExploreFilter: StateFlow<DirectoryFilter?> = _pendingExploreFilter.asStateFlow()

    private val coverCache = ConcurrentHashMap<String, String>()
    private val latanimeEpisodeUrlCache = ConcurrentHashMap<String, Map<Int, String>>()
    private val maxEpisodeCache = ConcurrentHashMap<String, Int>()
    private val detailKnownExhaustiveCache = ConcurrentHashMap<String, Boolean>()
    @Volatile
    private var jkDirectoryFilterOptions: JkAnimeParser.DirectoryFilterOptions? = null
    private val jkFilterOptionsMutex = Mutex()
    @Volatile
    private var latDirectoryFilterOptions: LatanimeParser.DirectoryFilterOptions? = null
    private val latFilterOptionsMutex = Mutex()
    private val latanimeEmisionSlugsMutex = Mutex()
    @Volatile
    private var cachedLatanimeEmisionSlugs: Pair<Long, Set<String>>? = null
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
                    pairedCounterpartSlugCache["${AnimeProvider.JKANIME.id}:$subSlug"] = dubSlug
                    pairedCounterpartSlugCache["${AnimeProvider.LATANIME.id}:$dubSlug"] = subSlug
                }
            }
        }
    }

    fun registerPairedAnime(subSlug: String, dubSlug: String) {
        val cleanSub = subSlug.trim()
        val cleanDub = dubSlug.trim()
        if (cleanSub.isBlank() || cleanDub.isBlank()) return
        val prev = pairedCounterpartSlugCache.put("${AnimeProvider.JKANIME.id}:$cleanSub", cleanDub)
        pairedCounterpartSlugCache["${AnimeProvider.LATANIME.id}:$cleanDub"] = cleanSub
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

    fun getCachedUnifiedHomeSupplementarySections(): HomeSupplementarySections? {
        val jk = supplementarySectionsCache[AnimeProvider.JKANIME]?.value
        val lat = supplementarySectionsCache[AnimeProvider.LATANIME]?.value
        if (jk == null && lat == null) return null
        return mergeSupplementarySections(jk, lat)
    }

    fun trimMemoryCaches() {
        coverCache.clear()
        animeDetailCache.clear()
        episodesPageCache.clear()
        relationsCache.clear()
        newsCache.clear()
        newsDetailCache.clear()
        latanimeEpisodeUrlCache.clear()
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

        val neededProviders = buildSet {
            if (allNeededKeys.any { it.startsWith("${AnimeProvider.JKANIME.id}:") }) add(AnimeProvider.JKANIME)
            if (allNeededKeys.any { it.startsWith("${AnimeProvider.LATANIME.id}:") }) add(AnimeProvider.LATANIME)
        }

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
            when (provider) {
                AnimeProvider.LATANIME -> getLatanimeHomeFeed()
                AnimeProvider.JKANIME -> getJkAnimeHomeFeed()
            }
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
        val base = httpClient.baseUrl
        val html = httpClient.fetchHtml("$base/")
        var feed = JkAnimeParser.parseHome(html)
        cacheKnownCovers(feed)

        // If airing or recentAdded didn't render in static HTML, hydrate Home via WebView
        if (feed.airing.isEmpty() || feed.recentAdded.isEmpty()) {
            val rendered = runCatching {
                httpClient.fetchRenderedHtml("$base/", referer = "$base/") { candidate ->
                    val parsed = JkAnimeParser.parseHome(candidate)
                    parsed.airing.isNotEmpty() || parsed.recentAdded.isNotEmpty()
                }
            }.getOrNull()
            if (!rendered.isNullOrBlank()) {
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

        val airingSlugs = feed.airing.map { it.slug }.toSet()
        val recentSlugs = feed.recentAdded.map { it.slug }.toSet()
        val overlapsHeavily = airingSlugs.isNotEmpty() && recentSlugs.isNotEmpty() &&
            airingSlugs.intersect(recentSlugs).size >= (airingSlugs.size / 2).coerceAtLeast(1)

        if (feed.airing.isEmpty() || overlapsHeavily) {
            var emisionItems = browseDirectory(DirectoryFilter(status = "emision", provider = AnimeProvider.JKANIME))
                .getOrNull()?.items.orEmpty()

            // Secondary fallback for airing: schedule (/horario/) items
            if (emisionItems.isEmpty()) {
                emisionItems = runCatching {
                    val schedHtml = httpClient.fetchHtml("$base/horario/", referer = "$base/")
                    JkAnimeParser.parseSchedule(schedHtml).days.flatMap { day ->
                        day.items.map { item ->
                            com.example.model.AnimeSummary(
                                slug = item.slug,
                                title = item.title,
                                url = item.url,
                                coverUrl = item.coverUrl,
                                type = "En emisión",
                                status = "En emisión",
                                episodeBadge = item.releaseTime,
                                provider = AnimeProvider.JKANIME
                            )
                        }
                    }.distinctBy { it.slug }
                }.getOrNull().orEmpty()
            }

            if (emisionItems.isNotEmpty()) {
                val newAiring = emisionItems.take(18)
                val newAiringSlugs = newAiring.map { it.slug }.toSet()
                val distinctRecent = feed.recentAdded.filter { it.slug !in newAiringSlugs }
                feed = feed.copy(
                    airing = newAiring,
                    recentAdded = if (distinctRecent.isNotEmpty()) distinctRecent else feed.recentAdded
                )
            }
        }

        // Last-resort airing derivation from today's latest episodes (currently releasing episodes = airing)
        if (feed.airing.isEmpty() && feed.latestEpisodes.isNotEmpty()) {
            val fromEpisodes = feed.latestEpisodes
                .distinctBy { it.animeSlug }
                .take(16)
                .map { ep ->
                    com.example.model.AnimeSummary(
                        slug = ep.animeSlug,
                        title = ep.animeTitle,
                        url = "$base/${ep.animeSlug}/",
                        coverUrl = ep.coverUrl,
                        type = "En emisión",
                        status = "En emisión",
                        episodeBadge = ep.episodeLabel,
                        provider = AnimeProvider.JKANIME
                    )
                }
            feed = feed.copy(airing = fromEpisodes)
        }

        var directoryItemsCache: List<com.example.model.AnimeSummary>? = null
        suspend fun loadDirItems(): List<com.example.model.AnimeSummary> {
            return directoryItemsCache ?: (browseDirectory(DirectoryFilter(provider = AnimeProvider.JKANIME))
                .getOrNull()?.items.orEmpty().also { dir ->
                    directoryItemsCache = dir
                    dir.forEach { if (it.coverUrl.isNotBlank()) coverCache["${AnimeProvider.JKANIME.id}:${it.slug}"] = it.coverUrl }
                })
        }

        if (feed.recentAdded.isEmpty()) {
            val currentAiringSlugs = feed.airing.map { it.slug }.toSet()
            val newestUrls = listOf(
                "$base/estrenos/",
                "$base/directorio/?orden=fecha",
                "$base/directorio/?orden=recientes",
                "$base/directorio/?estado=estreno"
            )
            var newestItems = emptyList<com.example.model.AnimeSummary>()
            for (url in newestUrls) {
                val respHtml = runCatching { httpClient.fetchHtml(url, referer = "$base/") }.getOrNull()
                    ?: continue
                val parsed = JkAnimeParser.parseDirectoryOrSearch(respHtml, 1).items
                if (parsed.isNotEmpty()) {
                    newestItems = parsed
                    break
                }
            }
            if (newestItems.isEmpty() && feed.latestEpisodes.isNotEmpty()) {
                newestItems = feed.latestEpisodes
                    .distinctBy { it.animeSlug }
                    .map { ep ->
                        com.example.model.AnimeSummary(
                            slug = ep.animeSlug,
                            title = ep.animeTitle,
                            url = "$base/${ep.animeSlug}/",
                            coverUrl = ep.coverUrl,
                            type = ep.typeLabel.ifBlank { "Reciente" },
                            episodeBadge = ep.episodeLabel,
                            provider = AnimeProvider.JKANIME
                        )
                    }
            }
            if (newestItems.isEmpty()) {
                newestItems = loadDirItems()
            }
            newestItems.forEach {
                if (it.coverUrl.isNotBlank()) coverCache["${AnimeProvider.JKANIME.id}:${it.slug}"] = it.coverUrl
            }
            val distinctRecent = newestItems.filter { it.slug !in currentAiringSlugs }.take(24)
            val chosenRecent = distinctRecent.ifEmpty { newestItems.take(24) }
            if (chosenRecent.isNotEmpty()) {
                feed = feed.copy(recentAdded = chosenRecent)
            }
        }

        // Enrich any missing covers in recentAdded / airing / latestEpisodes from directory & detail pages
        val hasMissingCovers = feed.recentAdded.any { it.coverUrl.isBlank() } ||
            feed.airing.any { it.coverUrl.isBlank() } ||
            feed.latestEpisodes.any { it.coverUrl.isBlank() }

        if (hasMissingCovers) {
            loadDirItems()
            feed = applyCachedCovers(feed)

            val stillMissingSlugs = (feed.recentAdded + feed.airing)
                .filter { it.coverUrl.isBlank() }
                .map { it.slug }
                .distinct()
                .take(12)

            if (stillMissingSlugs.isNotEmpty()) {
                withTimeoutOrNull(4_500L) {
                    coroutineScope {
                        stillMissingSlugs.map { slug ->
                            async {
                                val cover = runCatching { fetchJkCoverFromDetail(slug) }.getOrNull().orEmpty()
                                if (cover.isNotBlank()) {
                                    coverCache["${AnimeProvider.JKANIME.id}:$slug"] = cover
                                }
                            }
                        }.awaitAll()
                    }
                }
                feed = applyCachedCovers(feed)
            }
        }

        return feed
    }

    private suspend fun getLatanimeHomeFeed(): HomeFeed {
        val base = AnimeProvider.LATANIME.baseUrl
        val html = httpClient.fetchHtml("$base/", referer = "$base/")
        var feed = LatanimeParser.parseHome(html)
        cacheKnownCovers(feed)

        if (feed.airing.isEmpty()) {
            val airingPage = browseDirectory(DirectoryFilter(status = "emision", provider = AnimeProvider.LATANIME))
                .getOrNull()?.items.orEmpty()
            if (airingPage.isNotEmpty()) {
                val airingSlugs = airingPage.map { it.slug }.toSet()
                val distinctRecent = feed.recentAdded.filter { it.slug !in airingSlugs }
                feed = feed.copy(
                    airing = airingPage.take(18),
                    recentAdded = if (distinctRecent.isNotEmpty()) distinctRecent else feed.recentAdded
                )
            }
        }

        if (feed.recentAdded.isEmpty()) {
            val dirPage = browseDirectory(DirectoryFilter(provider = AnimeProvider.LATANIME))
                .getOrNull()?.items.orEmpty()
            val airingSlugs = feed.airing.map { it.slug }.toSet()
            val distinctRecent = dirPage.filter { it.slug !in airingSlugs }.take(24)
            if (distinctRecent.isNotEmpty()) {
                feed = feed.copy(recentAdded = distinctRecent)
            }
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

        // Pre-warm directory metadata once before launching parallel section fetches
        when (provider) {
            AnimeProvider.JKANIME -> withTimeoutOrNull(8_000L) { ensureJkDirectoryFilterOptions() }
            AnimeProvider.LATANIME -> withTimeoutOrNull(8_000L) {
                ensureLatDirectoryFilterOptions()
                getLatanimeEmisionSlugs()
            }
        }

        val fresh = coroutineScope {
            val scheduleDeferred = async {
                withTimeoutOrNull(16_000L) {
                    runCatching { getSchedule(provider).getOrNull() }.getOrNull()
                }
            }
            val moviesDeferred = async {
                withTimeoutOrNull(28_000L) {
                    runCatching {
                        browseDirectory(DirectoryFilter(type = "peliculas", provider = provider))
                            .getOrNull()?.items.orEmpty()
                    }.getOrNull().orEmpty()
                }.orEmpty()
            }
            val ovasDeferred = async {
                withTimeoutOrNull(28_000L) {
                    runCatching {
                        browseDirectory(DirectoryFilter(type = "ovas", provider = provider))
                            .getOrNull()?.items.orEmpty()
                    }.getOrNull().orEmpty()
                }.orEmpty()
            }
            val completedDeferred = if (provider == AnimeProvider.JKANIME) {
                null
            } else {
                async {
                    withTimeoutOrNull(28_000L) {
                        runCatching {
                            browseDirectory(DirectoryFilter(status = "finalizado", provider = provider))
                                .getOrNull()?.items.orEmpty()
                        }.getOrNull().orEmpty()
                    }.orEmpty()
                }
            }

            val schedule = scheduleDeferred.await()
            val todayDay = schedule?.days?.firstOrNull { it.dayKey == todayKey }
                ?.takeIf { it.items.isNotEmpty() }
                ?: schedule?.days?.firstOrNull { it.items.isNotEmpty() }

            val movies = moviesDeferred.await().distinctBy { it.slug }.take(18)
            val ovasRaw = ovasDeferred.await().distinctBy { it.slug }.take(18)
            val completedRaw = completedDeferred?.await().orEmpty().distinctBy { it.slug }.take(18)

            // Guard against accidental identical catalog fallback across sections
            val movieSlugs = movies.map { it.slug }
            val ovas = if (ovasRaw.map { it.slug } == movieSlugs && movieSlugs.isNotEmpty()) {
                emptyList()
            } else {
                ovasRaw
            }
            val ovaSlugs = ovas.map { it.slug }
            val completedDuplicatesOther = (completedRaw.map { it.slug } == movieSlugs && movieSlugs.isNotEmpty()) ||
                (completedRaw.map { it.slug } == ovaSlugs && ovaSlugs.isNotEmpty())
            val completed = if (provider == AnimeProvider.JKANIME || completedDuplicatesOther) {
                emptyList()
            } else {
                completedRaw
            }

            HomeSupplementarySections(
                todayDayLabel = todayDay?.dayLabel.orEmpty(),
                todaySchedule = todayDay?.items.orEmpty().take(18),
                movies = movies,
                ovas = ovas,
                completed = completed,
                provider = provider
            )
        }

        val previous = supplementarySectionsCache[provider]?.value
        val merged = HomeSupplementarySections(
            todayDayLabel = fresh.todayDayLabel.ifBlank { previous?.todayDayLabel.orEmpty() },
            todaySchedule = fresh.todaySchedule.ifEmpty { previous?.todaySchedule.orEmpty() },
            movies = fresh.movies.ifEmpty { previous?.movies.orEmpty() },
            ovas = fresh.ovas.ifEmpty { previous?.ovas.orEmpty() },
            completed = fresh.completed.ifEmpty { previous?.completed.orEmpty() },
            provider = provider
        )
        if (merged.todaySchedule.isNotEmpty() || merged.movies.isNotEmpty() ||
            merged.ovas.isNotEmpty() || merged.completed.isNotEmpty()
        ) {
            supplementarySectionsCache[provider] = TimedCacheEntry(merged, System.currentTimeMillis())
        }
        return merged
    }

    private suspend fun fetchJkCoverFromDetail(slug: String): String {
        val detailUrl = "${httpClient.baseUrl}/$slug/"
        val html = httpClient.fetchHtml(detailUrl, referer = "${httpClient.baseUrl}/")
        val doc = Jsoup.parse(html, httpClient.baseUrl)
        return doc.selectFirst("div.anime__details__pic, div.anime_pic")
            ?.let { JkAnimeParser.extractImageUrl(it) }
            ?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("meta[property=og:image]")?.attr("content")?.let(JkAnimeParser::normalizeUrl)
                .orEmpty()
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

    suspend fun getSchedule(provider: AnimeProvider = _selectedProvider.value): Result<AnimeSchedule> =
        runCatching {
            when (provider) {
                AnimeProvider.LATANIME -> getLatanimeSchedule()
                AnimeProvider.JKANIME -> getJkAnimeSchedule()
            }
        }.onSuccess { schedule ->
            scheduleCache[provider] = TimedCacheEntry(schedule, System.currentTimeMillis())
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

    suspend fun getUnifiedSchedule(forceRefresh: Boolean = false): Result<AnimeSchedule> = runCatching {
        coroutineScope {
            val jkDeferred = async {
                val cached = scheduleCache[AnimeProvider.JKANIME]
                if (!forceRefresh && cached != null && System.currentTimeMillis() - cached.cachedAtMs < 300_000L) {
                    Result.success(cached.value)
                } else {
                    getSchedule(AnimeProvider.JKANIME)
                }
            }
            val latDeferred = async {
                val cached = scheduleCache[AnimeProvider.LATANIME]
                if (!forceRefresh && cached != null && System.currentTimeMillis() - cached.cachedAtMs < 300_000L) {
                    Result.success(cached.value)
                } else {
                    getSchedule(AnimeProvider.LATANIME)
                }
            }

            val jkRes = jkDeferred.await()
            val latRes = latDeferred.await()
            val jkSched = jkRes.getOrNull()
            val latSched = latRes.getOrNull()

            if (jkSched == null && latSched == null) {
                val jkErr = jkRes.exceptionOrNull()
                val latErr = latRes.exceptionOrNull()
                throw (jkErr as? CloudflareBlockedException)
                    ?: (latErr as? CloudflareBlockedException)
                    ?: jkErr
                    ?: latErr
                    ?: IllegalStateException("No se pudo cargar el calendario")
            }

            val orderedDayKeys = listOf(
                "lunes" to "Lunes",
                "martes" to "Martes",
                "miercoles" to "Miércoles",
                "jueves" to "Jueves",
                "viernes" to "Viernes",
                "sabado" to "Sábado",
                "domingo" to "Domingo"
            )
            val jkByDay = jkSched?.days?.associateBy { it.dayKey.lowercase() }.orEmpty()
            val latByDay = latSched?.days?.associateBy { it.dayKey.lowercase() }.orEmpty()

            val mergedDays = orderedDayKeys.map { (key, fallbackLabel) ->
                val jkDay = jkByDay[key]
                val latDay = latByDay[key]
                val dayLabel = jkDay?.dayLabel?.takeIf { it.isNotBlank() }
                    ?: latDay?.dayLabel?.takeIf { it.isNotBlank() }
                    ?: fallbackLabel
                ScheduleDay(
                    dayKey = key,
                    dayLabel = dayLabel,
                    items = mergeScheduleItems(jkDay?.items.orEmpty(), latDay?.items.orEmpty())
                )
            }

            AnimeSchedule(
                provider = AnimeProvider.JKANIME,
                days = mergedDays
            )
        }
    }

    private fun mergeScheduleItems(
        jkItems: List<ScheduleItem>,
        latItems: List<ScheduleItem>
    ): List<ScheduleItem> {
        val validLat = latItems.filter { item ->
            val text = "${item.slug} ${item.title} ${item.episodeLabel}".lowercase()
            !text.contains("castellano") && !text.contains("subtitulado")
        }
        data class Entry(
            var jk: ScheduleItem? = null,
            var lat: ScheduleItem? = null
        )
        val entries = mutableListOf<Entry>()
        val titleIdx = hashMapOf<String, Entry>()
        val slugIdx = hashMapOf<String, Entry>()

        fun addItem(item: ScheduleItem) {
            val tKey = GlobalSearchMatcher.normalizeTitleKey(item.title)
            val sKey = GlobalSearchMatcher.normalizeSlugKey(item.slug)
            val matched = (tKey.takeIf { it.isNotBlank() }?.let { titleIdx[it] })
                ?: (sKey.takeIf { it.isNotBlank() }?.let { slugIdx[it] })
            if (matched != null) {
                if (item.provider == AnimeProvider.JKANIME && matched.jk == null) {
                    matched.jk = item
                } else if (item.provider == AnimeProvider.LATANIME && matched.lat == null) {
                    matched.lat = item
                }
                if (tKey.isNotBlank()) titleIdx.putIfAbsent(tKey, matched)
                if (sKey.isNotBlank()) slugIdx.putIfAbsent(sKey, matched)
                return
            }
            val created = Entry(
                jk = if (item.provider == AnimeProvider.JKANIME) item else null,
                lat = if (item.provider == AnimeProvider.LATANIME) item else null
            )
            entries.add(created)
            if (tKey.isNotBlank()) titleIdx[tKey] = created
            if (sKey.isNotBlank()) slugIdx[sKey] = created
        }

        val maxSize = maxOf(jkItems.size, validLat.size)
        for (i in 0 until maxSize) {
            if (i < jkItems.size) addItem(jkItems[i])
            if (i < validLat.size) addItem(validLat[i])
        }

        return entries.map { entry ->
            val jk = entry.jk
            val lat = entry.lat
            if (jk != null && lat != null) {
                registerPairedAnime(subSlug = jk.slug, dubSlug = lat.slug)
            }
            val primary = jk ?: lat!!
            val cachedAlt = getCachedCounterpartSlug(primary.provider, primary.slug)
            val hasSub = jk != null || (primary.provider == AnimeProvider.LATANIME && !cachedAlt.isNullOrBlank())
            val hasDub = lat != null || (primary.provider == AnimeProvider.JKANIME && !cachedAlt.isNullOrBlank())
            primary.copy(
                title = GlobalSearchMatcher.cleanDisplayTitle(primary.title),
                coverUrl = jk?.coverUrl?.takeIf { it.isNotBlank() } ?: lat?.coverUrl.orEmpty(),
                releaseTime = jk?.releaseTime?.takeIf { it.isNotBlank() } ?: lat?.releaseTime.orEmpty(),
                episodeLabel = jk?.episodeLabel?.takeIf { it.isNotBlank() } ?: lat?.episodeLabel.orEmpty(),
                hasSub = hasSub,
                hasDub = hasDub
            )
        }
    }

    private suspend fun getJkAnimeSchedule(): AnimeSchedule {
        val base = httpClient.baseUrl
        val url = "$base/horario/"
        val html = httpClient.fetchHtml(url, referer = "$base/")
        var schedule = JkAnimeParser.parseSchedule(html)

        if (schedule.days.all { it.items.isEmpty() }) {
            val rendered = httpClient.fetchRenderedHtml(url, referer = "$base/") { candidate ->
                JkAnimeParser.parseSchedule(candidate).days.any { it.items.isNotEmpty() }
            }
            if (!rendered.isNullOrBlank()) {
                schedule = JkAnimeParser.parseSchedule(rendered)
            }
        }

        // Fallback: if /horario/ still didn't yield sections, populate with airing directory items on today
        if (schedule.days.all { it.items.isEmpty() }) {
            val airing = browseDirectory(DirectoryFilter(status = "emision", provider = AnimeProvider.JKANIME))
                .getOrNull()?.items.orEmpty()
            if (airing.isNotEmpty()) {
                schedule = buildScheduleFallbackFromAiring(AnimeProvider.JKANIME, airing)
            }
        }

        val pid = AnimeProvider.JKANIME.id
        return schedule.copy(
            days = schedule.days.map { day ->
                day.copy(
                    items = day.items.map { item ->
                        if (item.coverUrl.isNotBlank()) {
                            coverCache["$pid:${item.slug}"] = item.coverUrl
                            item
                        } else {
                            item.copy(coverUrl = coverCache["$pid:${item.slug}"].orEmpty())
                        }
                    }
                )
            }
        )
    }

    private suspend fun getLatanimeSchedule(): AnimeSchedule {
        val base = AnimeProvider.LATANIME.baseUrl
        val candidates = listOf("$base/calendario", "$base/horario")
        var schedule: AnimeSchedule? = null

        for (candidate in candidates) {
            val html = runCatching { httpClient.fetchHtml(candidate, referer = "$base/") }.getOrNull()
                ?: continue
            var parsed = LatanimeParser.parseSchedule(html)
            if (parsed.days.all { it.items.isEmpty() }) {
                val rendered = runCatching {
                    httpClient.fetchRenderedHtml(candidate, referer = "$base/") { body ->
                        LatanimeParser.parseSchedule(body).days.any { it.items.isNotEmpty() }
                    }
                }.getOrNull()
                if (!rendered.isNullOrBlank()) {
                    parsed = LatanimeParser.parseSchedule(rendered)
                }
            }
            if (parsed.days.any { it.items.isNotEmpty() }) {
                schedule = parsed
                break
            }
        }

        if (schedule == null || schedule.days.all { it.items.isEmpty() }) {
            val emision = browseDirectory(DirectoryFilter(status = "emision", provider = AnimeProvider.LATANIME))
                .getOrNull()?.items.orEmpty()
            schedule = if (emision.isNotEmpty()) {
                buildScheduleFallbackFromAiring(AnimeProvider.LATANIME, emision)
            } else {
                LatanimeParser.parseSchedule("")
            }
        }

        val pid = AnimeProvider.LATANIME.id
        return schedule.copy(
            days = schedule.days.map { day ->
                day.copy(
                    items = day.items.map { item ->
                        if (item.coverUrl.isNotBlank()) {
                            coverCache["$pid:${item.slug}"] = item.coverUrl
                            item
                        } else {
                            item.copy(coverUrl = coverCache["$pid:${item.slug}"].orEmpty())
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
        when (filter.provider) {
            AnimeProvider.LATANIME -> browseLatanimeDirectory(filter)
            AnimeProvider.JKANIME -> browseJkAnimeDirectory(
                if (filter.genre.isNotBlank() || filter.query.isNotBlank()) {
                    filter.copy(status = "", type = "")
                } else {
                    filter
                }
            )
        }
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

        coroutineScope {
            val jkDeferred = if (fetchJk) {
                async {
                    browseDirectory(
                        DirectoryFilter(
                            query = cleanQuery,
                            page = page,
                            provider = AnimeProvider.JKANIME
                        )
                    )
                }
            } else null

            val latDeferred = if (fetchLat) {
                async {
                    browseDirectory(
                        DirectoryFilter(
                            query = cleanQuery,
                            page = page,
                            provider = AnimeProvider.LATANIME
                        )
                    )
                }
            } else null

            val jkRes = jkDeferred?.await()
            val latRes = latDeferred?.await()

            val jkOk = jkRes?.isSuccess == true
            val latOk = latRes?.isSuccess == true
            if (!jkOk && !latOk) {
                val jkErr = jkRes?.exceptionOrNull()
                val latErr = latRes?.exceptionOrNull()
                throw (jkErr as? CloudflareBlockedException)
                    ?: (latErr as? CloudflareBlockedException)
                    ?: jkErr
                    ?: latErr
                    ?: IllegalStateException("No se pudo realizar la búsqueda global")
            }

            val jkPage = jkRes?.getOrNull()
            val latPage = latRes?.getOrNull()
            val jkRaw = jkPage?.items.orEmpty()
            val latRaw = latPage?.items.orEmpty()
            val merged = GlobalSearchMatcher.mergeResults(
                query = cleanQuery,
                jkItems = jkRaw,
                latItems = latRaw
            )
            registerPairsFromGlobalItems(merged)
            val jkNext = jkPage?.hasNextPage == true
            val latNext = latPage?.hasNextPage == true

            GlobalSearchPage(
                items = merged,
                currentPage = page,
                hasNextPage = jkNext || latNext,
                jkHasNextPage = jkNext,
                latHasNextPage = latNext,
                jkRawItems = jkRaw,
                latRawItems = latRaw
            )
        }
    }

    suspend fun browseGlobal(
        filter: DirectoryFilter,
        fetchJk: Boolean = true,
        fetchLat: Boolean = true
    ): Result<GlobalSearchPage> = runCatching {
        coroutineScope {
            val jkDeferred = if (fetchJk) {
                async {
                    browseDirectory(filter.copy(provider = AnimeProvider.JKANIME))
                }
            } else null

            val latDeferred = if (fetchLat) {
                async {
                    browseDirectory(filter.copy(provider = AnimeProvider.LATANIME))
                }
            } else null

            val jkRes = jkDeferred?.await()
            val latRes = latDeferred?.await()

            val jkOk = jkRes?.isSuccess == true
            val latOk = latRes?.isSuccess == true
            if (!jkOk && !latOk) {
                val jkErr = jkRes?.exceptionOrNull()
                val latErr = latRes?.exceptionOrNull()
                throw (jkErr as? CloudflareBlockedException)
                    ?: (latErr as? CloudflareBlockedException)
                    ?: jkErr
                    ?: latErr
                    ?: IllegalStateException("No se pudo cargar el catálogo")
            }

            val jkPage = jkRes?.getOrNull()
            val latPage = latRes?.getOrNull()
            val jkRaw = jkPage?.items.orEmpty()
            val latRaw = latPage?.items.orEmpty()
            val merged = GlobalSearchMatcher.mergeResults(
                query = filter.query.trim(),
                jkItems = jkRaw,
                latItems = latRaw
            )
            registerPairsFromGlobalItems(merged)
            val jkNext = jkPage?.hasNextPage == true
            val latNext = latPage?.hasNextPage == true

            GlobalSearchPage(
                items = merged,
                currentPage = filter.page,
                hasNextPage = jkNext || latNext,
                jkHasNextPage = jkNext,
                latHasNextPage = latNext,
                jkRawItems = jkRaw,
                latRawItems = latRaw
            )
        }
    }

    suspend fun getUnifiedHomeFeed(forceRefresh: Boolean = false): Result<HomeFeed> = runCatching {
        coroutineScope {
            val jkDeferred = async { getHomeFeed(AnimeProvider.JKANIME, forceRefresh = forceRefresh) }
            val latDeferred = async { getHomeFeed(AnimeProvider.LATANIME, forceRefresh = forceRefresh) }

            val jkRes = jkDeferred.await()
            val latRes = latDeferred.await()

            val jkFeed = jkRes.getOrNull()
            val latFeed = latRes.getOrNull()

            if (jkFeed == null && latFeed == null) {
                val jkErr = jkRes.exceptionOrNull()
                val latErr = latRes.exceptionOrNull()
                throw (jkErr as? CloudflareBlockedException)
                    ?: (latErr as? CloudflareBlockedException)
                    ?: jkErr
                    ?: latErr
                    ?: IllegalStateException("Error de conexión al cargar inicio")
            }

            // Build cross-section lookup from both feeds so an anime featured on one and airing on another gets both badges
            val allJk = (jkFeed?.featured.orEmpty() + jkFeed?.airing.orEmpty() + jkFeed?.recentAdded.orEmpty())
            val allLat = (latFeed?.featured.orEmpty() + latFeed?.airing.orEmpty() + latFeed?.recentAdded.orEmpty())
            val globalPairs = GlobalSearchMatcher.mergeSummaries(allJk, allLat)
            registerPairsFromSummaries(globalPairs)

            fun enrichWithKnownPairs(list: List<AnimeSummary>): List<AnimeSummary> {
                return list.map { item ->
                    val cachedAlt = getCachedCounterpartSlug(item.provider, item.slug)
                    when {
                        item.hasBothAudio -> item
                        item.provider == AnimeProvider.JKANIME && !cachedAlt.isNullOrBlank() ->
                            item.copy(hasSub = true, hasDub = true, pairedSubSlug = item.slug, pairedDubSlug = cachedAlt)
                        item.provider == AnimeProvider.LATANIME && !cachedAlt.isNullOrBlank() ->
                            item.copy(hasSub = true, hasDub = true, pairedSubSlug = cachedAlt, pairedDubSlug = item.slug)
                        else -> item
                    }
                }
            }

            val mergedFeatured = enrichWithKnownPairs(
                GlobalSearchMatcher.mergeSummaries(jkFeed?.featured.orEmpty(), latFeed?.featured.orEmpty())
            )
            val mergedAiring = enrichWithKnownPairs(
                GlobalSearchMatcher.mergeSummaries(jkFeed?.airing.orEmpty(), latFeed?.airing.orEmpty())
            )
            val mergedRecent = enrichWithKnownPairs(
                GlobalSearchMatcher.mergeSummaries(jkFeed?.recentAdded.orEmpty(), latFeed?.recentAdded.orEmpty())
            )

            // Interleave latest episodes from both providers (each episode represents its own sub/dub release)
            val jkEps = jkFeed?.latestEpisodes.orEmpty()
            val latEps = latFeed?.latestEpisodes.orEmpty().filter { ep ->
                val text = "${ep.animeSlug} ${ep.animeTitle} ${ep.typeLabel}".lowercase()
                !text.contains("castellano") && !text.contains("subtitulado")
            }
            val interleavedEpisodes = mutableListOf<com.example.model.LatestEpisode>()
            val seenEpKeys = hashSetOf<String>()
            val maxEps = maxOf(jkEps.size, latEps.size)
            for (i in 0 until maxEps) {
                if (i < jkEps.size) {
                    val e = jkEps[i]
                    if (seenEpKeys.add("${e.provider.id}:${e.animeSlug}:${e.episodeNumber}")) {
                        interleavedEpisodes.add(
                            e.copy(animeTitle = GlobalSearchMatcher.cleanDisplayTitle(e.animeTitle))
                        )
                    }
                }
                if (i < latEps.size) {
                    val e = latEps[i]
                    if (seenEpKeys.add("${e.provider.id}:${e.animeSlug}:${e.episodeNumber}")) {
                        interleavedEpisodes.add(
                            e.copy(animeTitle = GlobalSearchMatcher.cleanDisplayTitle(e.animeTitle))
                        )
                    }
                }
            }

            HomeFeed(
                featured = mergedFeatured,
                latestEpisodes = interleavedEpisodes,
                airing = mergedAiring,
                recentAdded = mergedRecent,
                provider = AnimeProvider.JKANIME
            )
        }
    }

    suspend fun getUnifiedHomeSupplementarySections(
        forceRefresh: Boolean = false
    ): HomeSupplementarySections = coroutineScope {
        val jkDeferred = async {
            runCatching { getHomeSupplementarySections(AnimeProvider.JKANIME, forceRefresh = forceRefresh) }.getOrNull()
        }
        val latDeferred = async {
            runCatching { getHomeSupplementarySections(AnimeProvider.LATANIME, forceRefresh = forceRefresh) }.getOrNull()
        }
        mergeSupplementarySections(jkDeferred.await(), latDeferred.await())
    }

    private fun mergeSupplementarySections(
        jk: HomeSupplementarySections?,
        lat: HomeSupplementarySections?
    ): HomeSupplementarySections {
        val mergedMovies = GlobalSearchMatcher.mergeSummaries(jk?.movies.orEmpty(), lat?.movies.orEmpty())
        val mergedOvas = GlobalSearchMatcher.mergeSummaries(jk?.ovas.orEmpty(), lat?.ovas.orEmpty())
        val mergedCompleted = GlobalSearchMatcher.mergeSummaries(jk?.completed.orEmpty(), lat?.completed.orEmpty())
        registerPairsFromSummaries(mergedMovies)
        registerPairsFromSummaries(mergedOvas)
        registerPairsFromSummaries(mergedCompleted)

        val todaySchedule = mergeScheduleItems(jk?.todaySchedule.orEmpty(), lat?.todaySchedule.orEmpty())

        return HomeSupplementarySections(
            todayDayLabel = jk?.todayDayLabel?.takeIf { it.isNotBlank() } ?: lat?.todayDayLabel.orEmpty(),
            todaySchedule = todaySchedule,
            movies = mergedMovies,
            ovas = mergedOvas,
            completed = mergedCompleted,
            provider = AnimeProvider.JKANIME
        )
    }

    suspend fun findCounterpartSlug(
        slug: String,
        title: String,
        provider: AnimeProvider
    ): Pair<AnimeProvider, String>? {
        val otherProvider = if (provider == AnimeProvider.JKANIME) {
            AnimeProvider.LATANIME
        } else {
            AnimeProvider.JKANIME
        }
        val cacheKey = "${provider.id}:${slug.trim()}"
        val cached = pairedCounterpartSlugCache[cacheKey]
        if (cached != null) {
            return if (cached.isNotBlank()) otherProvider to cached else null
        }

        val cleanTitle = GlobalSearchMatcher.cleanDisplayTitle(title)
        if (cleanTitle.isBlank()) return null

        val queriesToTry = buildList {
            add(cleanTitle)
            addAll(GlobalSearchMatcher.aliasSearchQueries(cleanTitle))
        }.distinct()

        var matched: AnimeSummary? = null
        var hadSuccessfulQuery = false
        for (query in queriesToTry) {
            val result = runCatching {
                browseDirectory(
                    DirectoryFilter(
                        query = query,
                        page = 1,
                        provider = otherProvider
                    )
                )
            }.getOrNull()
            if (result?.isSuccess == true) {
                hadSuccessfulQuery = true
            }
            val searchResults = result?.getOrNull()?.items.orEmpty()

            val candidates = if (otherProvider == AnimeProvider.LATANIME) {
                searchResults
                    .filter { GlobalSearchMatcher.isAcceptableLatanimeDub(it) }
                    .sortedByDescending { GlobalSearchMatcher.latinoMatchPriority(it) }
            } else {
                searchResults
            }

            matched = candidates.firstOrNull { candidate ->
                GlobalSearchMatcher.areLikelySameAnime(
                    titleA = cleanTitle,
                    slugA = slug,
                    titleB = candidate.title,
                    slugB = candidate.slug
                )
            }
            if (matched != null) break
        }

        return if (matched != null) {
            if (provider == AnimeProvider.JKANIME) {
                registerPairedAnime(subSlug = slug, dubSlug = matched.slug)
            } else {
                registerPairedAnime(subSlug = matched.slug, dubSlug = slug)
            }
            otherProvider to matched.slug
        } else {
            // Only cache negative hits when at least one remote query actually succeeded
            if (hadSuccessfulQuery) {
                pairedCounterpartSlugCache[cacheKey] = ""
            }
            null
        }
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
        val base = httpClient.baseUrl
        val referer = "$base/directorio/"
        val q = filter.query.trim()

        if (q.isNotBlank()) {
            val plusEncoded = URLEncoder.encode(q, "UTF-8")
            val spaceEncoded = plusEncoded.replace("+", "%20")
            val underscoreEncoded = URLEncoder.encode(q.replace(Regex("\\s+"), "_"), "UTF-8")
            val slugLower = q.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

            val candidateUrls = buildList {
                if (filter.page == 1) {
                    add("$base/buscar/$spaceEncoded/")
                    if (underscoreEncoded != spaceEncoded) add("$base/buscar/$underscoreEncoded/")
                    add("$base/buscar/$spaceEncoded/1/")
                    add("$base/directorio/?q=$plusEncoded")
                    add("$base/buscar/?q=$plusEncoded")
                    add("$base/ajax/buscar?q=$plusEncoded")
                    add("$base/ajax/search?q=$plusEncoded")
                    if (slugLower.isNotBlank()) add("$base/buscar/$slugLower/")
                } else {
                    add("$base/buscar/$spaceEncoded/${filter.page}/")
                    add("$base/buscar/$spaceEncoded/?p=${filter.page}")
                    add("$base/buscar/$underscoreEncoded/${filter.page}/")
                    add("$base/directorio/?q=$plusEncoded&p=${filter.page}")
                }
            }.distinct()

            var lastCloudflareError: CloudflareBlockedException? = null
            for (candidateUrl in candidateUrls) {
                val html = try {
                    if (candidateUrl.contains("/ajax/")) {
                        httpClient.fetchJsonOrText(candidateUrl, referer = "$base/")
                    } else {
                        httpClient.fetchHtml(candidateUrl, referer = "$base/")
                    }
                } catch (cf: CloudflareBlockedException) {
                    lastCloudflareError = cf
                    continue
                } catch (_: Throwable) {
                    continue
                }
                val parsed = JkAnimeParser.parseDirectoryOrSearch(html, filter.page)
                if (parsed.items.isNotEmpty()) {
                    return enrichDirectoryCovers(applyClientSideFilters(parsed, filter))
                }
            }

            // Try JS-rendered fallback for dynamic Vue/jQuery search results
            val renderCandidates = listOf(
                "$base/buscar/$spaceEncoded/",
                "$base/directorio/?q=$plusEncoded"
            )
            for (renderUrl in renderCandidates) {
                val rendered = runCatching {
                    httpClient.fetchRenderedHtml(renderUrl, referer = "$base/") { candidate ->
                        JkAnimeParser.parseDirectoryOrSearch(candidate, filter.page).items.isNotEmpty()
                    }
                }.getOrNull()
                if (!rendered.isNullOrBlank()) {
                    val renderedParsed = JkAnimeParser.parseDirectoryOrSearch(rendered, filter.page)
                    if (renderedParsed.items.isNotEmpty()) {
                        return enrichDirectoryCovers(applyClientSideFilters(renderedParsed, filter))
                    }
                }
            }

            if (lastCloudflareError != null) {
                throw lastCloudflareError
            }
            return DirectoryPage(items = emptyList(), currentPage = filter.page, hasNextPage = false)
        }

        // Directory filters (status / type / genre) with live option discovery + two-pass rendered fallback
        if (filter.status.isNotBlank() || filter.type.isNotBlank() || filter.genre.isNotBlank()) {
            ensureJkDirectoryFilterOptions()
        }

        val candidateUrls = buildJkDirectoryCandidateUrls(filter)
        var lastParsed: DirectoryPage? = null
        var lastCloudflareError: CloudflareBlockedException? = null
        val dynamicRenderCandidates = mutableListOf<String>()

        fun isErrorOr404Html(html: String): Boolean {
            val lower = html.lowercase()
            return lower.contains("<title>404") ||
                lower.contains("error 404") ||
                lower.contains("página no encontrada") ||
                lower.contains("pagina no encontrada")
        }

        var vueShellHits = 0

        // Pass 1: Fast HTTP/embedded JSON across candidates (skip 404s, collect valid dynamic shells)
        for (candidateUrl in candidateUrls) {
            val html = try {
                httpClient.fetchHtml(candidateUrl, referer = referer)
            } catch (cf: CloudflareBlockedException) {
                lastCloudflareError = cf
                continue
            } catch (_: Throwable) {
                continue
            }

            if (jkDirectoryFilterOptions == null && candidateUrl.contains("/directorio")) {
                val opts = JkAnimeParser.parseDirectoryFilterOptions(html)
                if (opts.statusOptions.isNotEmpty() || opts.typeOptions.isNotEmpty() ||
                    opts.genreOptions.isNotEmpty() || opts.genreLinks.isNotEmpty()
                ) {
                    jkDirectoryFilterOptions = opts
                }
            }

            if (isErrorOr404Html(html)) continue

            val parsed = JkAnimeParser.parseDirectoryOrSearch(html, filter.page)
            if (parsed.items.isNotEmpty()) {
                val filtered = applyClientSideFilters(parsed, filter, allowMissingTypeBadge = true)
                if (filtered.items.isNotEmpty()) {
                    return enrichDirectoryCovers(filtered)
                }
                if (lastParsed == null && filter.type.isBlank() && filter.status.isBlank()) {
                    lastParsed = parsed
                }
            } else {
                val htmlLower = html.lowercase()
                val explicitEmpty = htmlLower.contains("no se encontraron") ||
                    htmlLower.contains("no hay animes")
                val looksDynamicShell = htmlLower.contains("id=\"app\"") ||
                    htmlLower.contains("axios") ||
                    htmlLower.contains("vue") ||
                    candidateUrl.contains("/directorio") ||
                    html.length < 4000
                if (!explicitEmpty && looksDynamicShell) {
                    dynamicRenderCandidates.add(candidateUrl)
                    if (candidateUrl.contains("/directorio/?")) {
                        vueShellHits++
                        if (vueShellHits >= 2) break
                    }
                }
            }
        }

        // Pass 2: Headless WebView render ONLY on valid non-404 candidates (prefer /directorio/?...)
        val prioritizedRenderCandidates = dynamicRenderCandidates
            .sortedBy { if (it.contains("/directorio/?")) 0 else 1 }
            .distinct()
            .take(2)
        for (renderUrl in prioritizedRenderCandidates) {
            val rendered = runCatching {
                httpClient.fetchRenderedHtml(renderUrl, referer = referer) { candidate ->
                    JkAnimeParser.parseDirectoryOrSearch(candidate, filter.page).items.isNotEmpty()
                }
            }.getOrNull()
            if (!rendered.isNullOrBlank()) {
                if ((jkDirectoryFilterOptions == null || jkDirectoryFilterOptions?.statusOptions.isNullOrEmpty()) &&
                    renderUrl.contains("/directorio")
                ) {
                    val opts = JkAnimeParser.parseDirectoryFilterOptions(rendered)
                    if (opts.statusOptions.isNotEmpty() || opts.typeOptions.isNotEmpty() ||
                        opts.genreOptions.isNotEmpty() || opts.genreLinks.isNotEmpty()
                    ) {
                        jkDirectoryFilterOptions = opts
                    }
                }
                val renderedParsed = JkAnimeParser.parseDirectoryOrSearch(rendered, filter.page)
                if (renderedParsed.items.isNotEmpty()) {
                    val filtered = applyClientSideFilters(renderedParsed, filter, allowMissingTypeBadge = true)
                    if (filtered.items.isNotEmpty()) {
                        return enrichDirectoryCovers(filtered)
                    }
                    if (lastParsed == null && filter.type.isBlank() && filter.status.isBlank()) {
                        lastParsed = renderedParsed
                    }
                }
            }
        }

        // Fallbacks when specific combined/single JKAnime endpoints return empty
        if (lastParsed == null || lastParsed.items.isEmpty()) {
            if (filter.status == "emision" && filter.type.isBlank() && filter.genre.isBlank()) {
                val homeAiring = runCatching { getJkAnimeHomeFeed() }.getOrNull()?.airing.orEmpty()
                if (homeAiring.isNotEmpty()) {
                    return enrichDirectoryCovers(
                        DirectoryPage(items = homeAiring, currentPage = filter.page, hasNextPage = false)
                    )
                }
            }
            if (filter.status == "finalizado" && filter.type.isBlank() && filter.genre.isBlank()) {
                val derivedCompleted = deriveJkCompletedDirectoryFallback(page = filter.page)
                if (derivedCompleted != null && derivedCompleted.items.isNotEmpty()) {
                    return enrichDirectoryCovers(derivedCompleted)
                }
            }
            if ((filter.status.isNotBlank() || filter.type.isNotBlank()) && filter.genre.isNotBlank()) {
                // Retry primary genre route alone and filter client-side
                val genreOnly = buildJkDirectoryCandidateUrls(
                    filter.copy(status = "", type = "")
                ).firstOrNull()
                if (!genreOnly.isNullOrBlank()) {
                    val gHtml = runCatching { httpClient.fetchHtml(genreOnly, referer = referer) }.getOrNull()
                    if (!gHtml.isNullOrBlank()) {
                        val gParsed = JkAnimeParser.parseDirectoryOrSearch(gHtml, filter.page)
                        val gFiltered = applyClientSideFilters(gParsed, filter, allowMissingTypeBadge = false)
                        if (gFiltered.items.isNotEmpty()) return enrichDirectoryCovers(gFiltered)
                        if (gParsed.items.isNotEmpty() && filter.type.isBlank()) return enrichDirectoryCovers(gParsed)
                    }
                }
            }
        }

        if (lastCloudflareError != null && (lastParsed == null || lastParsed.items.isEmpty())) {
            throw lastCloudflareError
        }

        return enrichDirectoryCovers(lastParsed ?: DirectoryPage(emptyList(), filter.page, false))
    }

    private suspend fun deriveJkCompletedDirectoryFallback(
        page: Int,
        excludeSlugs: Set<String> = emptySet()
    ): DirectoryPage? {
        val base = httpClient.baseUrl
        val referer = "$base/directorio/"
        val airingOnlySlugs = LinkedHashSet<String>()
        withTimeoutOrNull(5_000L) {
            runCatching { getJkAnimeHomeFeed() }.getOrNull()?.let { home ->
                home.airing.forEach { airingOnlySlugs.add(it.slug) }
                home.latestEpisodes.forEach { airingOnlySlugs.add(it.animeSlug) }
            }
            runCatching {
                val schedHtml = httpClient.fetchHtml("$base/horario/", referer = "$base/")
                JkAnimeParser.parseSchedule(schedHtml).days.forEach { day ->
                    day.items.forEach { airingOnlySlugs.add(it.slug) }
                }
            }
        }
        val strictExcludeSlugs = LinkedHashSet<String>(airingOnlySlugs).apply {
            addAll(excludeSlugs)
        }

        val discoveredGenreUrl = jkDirectoryFilterOptions?.genreLinks?.values?.firstOrNull()
        val fastStaticUrls = buildList {
            if (page == 1) {
                add("$base/top/")
                if (!discoveredGenreUrl.isNullOrBlank()) add(discoveredGenreUrl)
                add("$base/genero/accion/")
                add("$base/genero/aventura/")
                add("$base/directorio/?p=2")
                add("$base/directorio/")
            } else {
                add("$base/top/$page/")
                add("$base/genero/accion/$page/")
                add("$base/directorio/?p=$page")
                add("$base/directorio/$page/")
            }
        }.distinct()

        fun filterCompletedCandidates(
            items: List<com.example.model.AnimeSummary>,
            excluded: Set<String>
        ): List<com.example.model.AnimeSummary> {
            val baseFiltered = items.filter { item ->
                val statusLower = item.status.lowercase()
                val typeLower = item.type.lowercase()
                val explicitlyAiring = statusLower.contains("emisi") ||
                    statusLower.contains("curso") ||
                    statusLower.contains("estren") ||
                    statusLower.contains("proxim") ||
                    statusLower.contains("próxim")
                val isMovieOrOva = typeLower.contains("pel") ||
                    typeLower.contains("movie") ||
                    typeLower.contains("ova") ||
                    typeLower.contains("especial")
                item.slug !in excluded && !explicitlyAiring && !isMovieOrOva
            }
            val explicitCompleted = baseFiltered.filter { item ->
                val s = item.status.lowercase()
                s.contains("finaliz") || s.contains("concl") || s.contains("termin") || s.contains("complet")
            }
            val chosen = if (explicitCompleted.size >= 6) explicitCompleted else baseFiltered
            return chosen.map { item ->
                if (item.status.isBlank()) item.copy(status = "Finalizado") else item
            }
        }

        fun is404(html: String): Boolean {
            val lower = html.lowercase()
            return lower.contains("<title>404") ||
                lower.contains("error 404") ||
                lower.contains("página no encontrada") ||
                lower.contains("pagina no encontrada")
        }

        val renderQueue = mutableListOf<String>()
        for (url in fastStaticUrls) {
            val html = runCatching { httpClient.fetchHtml(url, referer = referer) }.getOrNull()
                ?: continue
            if (is404(html)) continue
            val parsed = JkAnimeParser.parseDirectoryOrSearch(html, page)
            if (parsed.items.isNotEmpty()) {
                val strict = filterCompletedCandidates(parsed.items, strictExcludeSlugs)
                if (strict.isNotEmpty()) return parsed.copy(items = strict)
                val relaxed = filterCompletedCandidates(parsed.items, airingOnlySlugs)
                if (relaxed.isNotEmpty()) return parsed.copy(items = relaxed)
            } else {
                renderQueue.add(url)
            }
        }

        for (url in renderQueue.take(2)) {
            val rendered = runCatching {
                httpClient.fetchRenderedHtml(url, referer = referer) { candidate ->
                    JkAnimeParser.parseDirectoryOrSearch(candidate, page).items.isNotEmpty()
                }
            }.getOrNull()
            if (!rendered.isNullOrBlank() && !is404(rendered)) {
                val parsed = JkAnimeParser.parseDirectoryOrSearch(rendered, page)
                if (parsed.items.isNotEmpty()) {
                    val strict = filterCompletedCandidates(parsed.items, strictExcludeSlugs)
                    if (strict.isNotEmpty()) return parsed.copy(items = strict)
                    val relaxed = filterCompletedCandidates(parsed.items, airingOnlySlugs)
                    if (relaxed.isNotEmpty()) return parsed.copy(items = relaxed)
                }
            }
        }
        return null
    }

    private suspend fun ensureJkDirectoryFilterOptions(): JkAnimeParser.DirectoryFilterOptions? {
        jkDirectoryFilterOptions?.let { return it }
        return jkFilterOptionsMutex.withLock {
            jkDirectoryFilterOptions?.let { return@withLock it }
            val base = httpClient.baseUrl
            val dirHtml = runCatching { httpClient.fetchHtml("$base/directorio/", referer = "$base/") }
                .getOrNull()
            if (!dirHtml.isNullOrBlank()) {
                val opts = JkAnimeParser.parseDirectoryFilterOptions(dirHtml)
                if (opts.statusOptions.isNotEmpty() || opts.typeOptions.isNotEmpty() ||
                    opts.genreOptions.isNotEmpty() || opts.genreLinks.isNotEmpty()
                ) {
                    jkDirectoryFilterOptions = opts
                }
            }
            jkDirectoryFilterOptions
        }
    }

    private suspend fun ensureLatDirectoryFilterOptions(): LatanimeParser.DirectoryFilterOptions? {
        latDirectoryFilterOptions?.let { return it }
        return latFilterOptionsMutex.withLock {
            latDirectoryFilterOptions?.let { return@withLock it }
            val base = AnimeProvider.LATANIME.baseUrl
            val dirHtml = runCatching { httpClient.fetchHtml("$base/animes", referer = "$base/") }
                .getOrNull()
            if (!dirHtml.isNullOrBlank()) {
                val opts = LatanimeParser.parseDirectoryFilterOptions(dirHtml)
                if (opts.categoryOptions.isNotEmpty() || opts.genreOptions.isNotEmpty()) {
                    latDirectoryFilterOptions = opts
                }
            }
            latDirectoryFilterOptions
        }
    }

    private suspend fun getLatanimeEmisionSlugs(): Set<String> {
        val now = System.currentTimeMillis()
        cachedLatanimeEmisionSlugs?.let { (ts, slugs) ->
            if (now - ts < 300_000L && slugs.isNotEmpty()) return slugs
        }
        return latanimeEmisionSlugsMutex.withLock {
            val current = cachedLatanimeEmisionSlugs
            if (current != null && System.currentTimeMillis() - current.first < 300_000L && current.second.isNotEmpty()) {
                return@withLock current.second
            }
            val base = AnimeProvider.LATANIME.baseUrl
            val collected = linkedSetOf<String>()
            for (p in 1..2) {
                val html = runCatching { httpClient.fetchHtml("$base/emision?p=$p", referer = "$base/") }
                    .getOrNull().orEmpty()
                if (html.isNotBlank()) {
                    LatanimeParser.parseDirectoryOrSearch(html, p).items.forEach { collected.add(it.slug) }
                }
            }
            if (collected.isNotEmpty()) {
                cachedLatanimeEmisionSlugs = System.currentTimeMillis() to collected
            }
            collected
        }
    }

    private fun enrichDirectoryCovers(page: DirectoryPage): DirectoryPage {
        val pid = AnimeProvider.JKANIME.id
        page.items.forEach {
            if (it.coverUrl.isNotBlank()) coverCache["$pid:${it.slug}"] = it.coverUrl
        }
        return page.copy(
            items = page.items.map { item ->
                if (item.coverUrl.isBlank()) {
                    item.copy(coverUrl = coverCache["$pid:${item.slug}"].orEmpty())
                } else {
                    item
                }
            }
        )
    }

    private suspend fun browseLatanimeDirectory(filter: DirectoryFilter): DirectoryPage {
        val base = AnimeProvider.LATANIME.baseUrl
        val referer = "$base/animes"
        if (filter.query.isBlank() && (filter.type.isNotBlank() || filter.genre.isNotBlank() || filter.status.isNotBlank())) {
            ensureLatDirectoryFilterOptions()
        }

        val candidates = buildLatanimeDirectoryCandidateUrls(filter)
        val wantsCompleted = filter.query.isBlank() && filter.status.equals("finalizado", ignoreCase = true)
        val wantsAiring = filter.query.isBlank() && filter.status.equals("emision", ignoreCase = true)
        val airingSlugs = if (wantsCompleted || (wantsAiring && (filter.type.isNotBlank() || filter.genre.isNotBlank()))) {
            getLatanimeEmisionSlugs()
        } else {
            emptySet()
        }

        var lastParsed: DirectoryPage? = null

        for (candidateUrl in candidates) {
            val html = runCatching { httpClient.fetchHtml(candidateUrl, referer = referer) }.getOrNull()
                ?: continue
            var parsed = LatanimeParser.parseDirectoryOrSearch(html, filter.page)

            if (parsed.items.isEmpty()) {
                val rendered = runCatching {
                    httpClient.fetchRenderedHtml(candidateUrl, referer = referer) { candidate ->
                        LatanimeParser.parseDirectoryOrSearch(candidate, filter.page).items.isNotEmpty()
                    }
                }.getOrNull()
                if (!rendered.isNullOrBlank()) {
                    parsed = LatanimeParser.parseDirectoryOrSearch(rendered, filter.page)
                }
            }

            if (parsed.items.isNotEmpty()) {
                // Exclude currently airing series when browsing Finalizados on Latanime
                val statusAdjusted = when {
                    wantsCompleted -> {
                        val completedItems = parsed.items
                            .filter { item ->
                                val notAiring = item.slug !in airingSlugs
                                val typeOk = if (filter.type.isBlank()) {
                                    val t = item.type.lowercase()
                                    !t.contains("pel") && !t.contains("ova") && !t.contains("corto")
                                } else true
                                notAiring && typeOk
                            }
                            .map { if (it.status.isBlank()) it.copy(status = "Finalizado") else it }
                        parsed.copy(items = completedItems)
                    }
                    wantsAiring && airingSlugs.isNotEmpty() && !candidateUrl.contains("/emision") -> {
                        val airingItems = parsed.items
                            .filter { it.slug in airingSlugs }
                            .map { if (it.status.isBlank()) it.copy(status = "En emisión") else it }
                        parsed.copy(items = airingItems)
                    }
                    else -> parsed
                }

                val filtered = applyClientSideFilters(
                    page = statusAdjusted,
                    filter = filter,
                    allowMissingTypeBadge = candidateUrl.contains("categoria=")
                )
                if (filtered.items.isNotEmpty()) {
                    return filtered
                }
                if (filter.type.isBlank() && !wantsCompleted) {
                    lastParsed = statusAdjusted
                }
            }
        }

        // If query returned empty on dedicated /buscar, try filtering home/emision/animes page 1 as last resort
        if (filter.query.isNotBlank() && filter.page == 1 && (lastParsed == null || lastParsed.items.isEmpty())) {
            val fallbackHtml = runCatching { httpClient.fetchHtml("$base/animes?p=1", referer = "$base/") }.getOrNull()
            if (!fallbackHtml.isNullOrBlank()) {
                val parsed = LatanimeParser.parseDirectoryOrSearch(fallbackHtml, 1)
                val matched = applyClientSideFilters(parsed, filter, allowMissingTypeBadge = false)
                if (matched.items.isNotEmpty()) return matched
            }
        }

        return lastParsed ?: DirectoryPage(emptyList(), filter.page, false)
    }

    private fun applyClientSideFilters(
        page: DirectoryPage,
        filter: DirectoryFilter,
        allowMissingTypeBadge: Boolean = true
    ): DirectoryPage {
        val qLower = filter.query.trim().lowercase()
        val typeFilter = filter.type.trim().lowercase()
        val statusFilter = filter.status.trim().lowercase()

        val filtered = page.items.filter { item ->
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
                "emision" -> itemStatus.isBlank() || itemStatus.contains("emisi") || itemStatus.contains("curso")
                "finalizado" -> itemStatus.isBlank() ||
                    itemStatus.contains("finaliz") ||
                    itemStatus.contains("concl") ||
                    itemStatus.contains("termin") ||
                    itemStatus.contains("complet")
                "estreno" -> itemStatus.isBlank() || itemStatus.contains("estren") || itemStatus.contains("próxim") || itemStatus.contains("proxim")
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
            when (provider) {
                AnimeProvider.LATANIME -> getLatanimeDetail(slug)
                AnimeProvider.JKANIME -> getJkAnimeDetail(slug)
            }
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

    private suspend fun getLatanimeDetail(slug: String): AnimeDetail {
        val base = AnimeProvider.LATANIME.baseUrl
        val detailUrl = "$base/anime/$slug"
        val html = httpClient.fetchHtml(detailUrl, referer = "$base/")
        val parsed = LatanimeParser.parseAnimeDetail(slug, html)
        if (parsed.coverUrl.isNotBlank()) {
            coverCache["${AnimeProvider.LATANIME.id}:$slug"] = parsed.coverUrl
        }
        if (parsed.episodes.isNotEmpty()) {
            latanimeEpisodeUrlCache[slug] = parsed.episodes.associate { it.number to it.url }
            maxEpisodeCache["${AnimeProvider.LATANIME.id}:$slug"] = parsed.episodes.maxOf { it.number }
            detailKnownExhaustiveCache["${AnimeProvider.LATANIME.id}:$slug"] = true
        }
        return parsed
    }

    private suspend fun getJkAnimeDetail(slug: String): AnimeDetail {
        val detailUrl = "${httpClient.baseUrl}/$slug/"
        val html = httpClient.fetchHtml(detailUrl)
        var parsed = JkAnimeParser.parseAnimeDetail(slug, html)

        if (parsed.animeId.isBlank() || (parsed.episodes.size <= 2 && parsed.pageRanges.isEmpty())) {
            val rendered = httpClient.fetchRenderedHtml(detailUrl, referer = "${httpClient.baseUrl}/") { candidate ->
                val check = JkAnimeParser.parseAnimeDetail(slug, candidate)
                check.animeId.isNotBlank() || check.episodes.size > 2 || check.pageRanges.isNotEmpty()
            }
            if (!rendered.isNullOrBlank()) {
                val renderedParsed = JkAnimeParser.parseAnimeDetail(slug, rendered)
                parsed = parsed.copy(
                    animeId = parsed.animeId.ifBlank { renderedParsed.animeId },
                    episodes = if (renderedParsed.episodes.size > parsed.episodes.size) renderedParsed.episodes else parsed.episodes,
                    pageRanges = if (renderedParsed.pageRanges.size > parsed.pageRanges.size) renderedParsed.pageRanges else parsed.pageRanges,
                    coverUrl = parsed.coverUrl.ifBlank { renderedParsed.coverUrl },
                    synopsis = if (parsed.synopsis == "Sin sinopsis disponible." && renderedParsed.synopsis.isNotBlank()) renderedParsed.synopsis else parsed.synopsis
                )
            }
        }

        if (parsed.coverUrl.isNotBlank()) {
            coverCache["${AnimeProvider.JKANIME.id}:$slug"] = parsed.coverUrl
        }

        val sortedRanges = parsed.pageRanges.sortedBy { it.page }
        if (sortedRanges != parsed.pageRanges) {
            parsed = parsed.copy(pageRanges = sortedRanges)
        }

        val firstPageNum = parsed.pageRanges.firstOrNull()?.page ?: 1
        val ajaxPage1 = if (parsed.animeId.isNotBlank()) {
            fetchEpisodesPageResult(slug, parsed.animeId, 1).getOrNull()
        } else {
            null
        }
        val ajaxFirstRange = if (parsed.animeId.isNotBlank() && firstPageNum > 1) {
            fetchEpisodesPageResult(slug, parsed.animeId, firstPageNum).getOrNull()
        } else {
            null
        }

        val mergedEpisodesMap = LinkedHashMap<Int, EpisodeItem>()
        parsed.episodes.forEach { mergedEpisodesMap[it.number] = it }
        ajaxPage1?.episodes?.forEach { ep ->
            val existing = mergedEpisodesMap[ep.number]
            mergedEpisodesMap[ep.number] = if (existing == null || ep.thumbnailUrl.isNotBlank()) ep else existing
        }
        ajaxFirstRange?.episodes?.forEach { ep ->
            val existing = mergedEpisodesMap[ep.number]
            mergedEpisodesMap[ep.number] = if (existing == null || ep.thumbnailUrl.isNotBlank()) ep else existing
        }

        val jkKeyInitial = "${AnimeProvider.JKANIME.id}:$slug"
        val initialMaxEp = maxOf(
            mergedEpisodesMap.keys.maxOrNull() ?: 0,
            maxEpisodeCache[jkKeyInitial] ?: 0
        )
        val initialMinEp = mergedEpisodesMap.keys.minOrNull() ?: 0
        val looksIncompleteAfterStatic = mergedEpisodesMap.isEmpty() ||
            (initialMaxEp > 2 && mergedEpisodesMap.size <= 3) ||
            (initialMinEp > 1 && !mergedEpisodesMap.containsKey(1))

        // Critical fallback: if static parse + AJAX returned 0 or only the latest episode shortcut, force rendered WebView pass
        if (looksIncompleteAfterStatic) {
            val lateRendered = runCatching {
                httpClient.fetchRenderedHtml(detailUrl, referer = "${httpClient.baseUrl}/") { candidate ->
                    val check = JkAnimeParser.parseAnimeDetail(slug, candidate)
                    check.episodes.size > mergedEpisodesMap.size ||
                        check.pageRanges.isNotEmpty() ||
                        (check.animeId.isNotBlank() && check.animeId != parsed.animeId)
                }
            }.getOrNull()
            if (!lateRendered.isNullOrBlank()) {
                val lateParsed = JkAnimeParser.parseAnimeDetail(slug, lateRendered)
                if (parsed.animeId.isBlank() && lateParsed.animeId.isNotBlank()) {
                    parsed = parsed.copy(animeId = lateParsed.animeId)
                    fetchEpisodesPageResult(slug, lateParsed.animeId, 1).getOrNull()
                        ?.episodes?.forEach { ep -> mergedEpisodesMap[ep.number] = ep }
                }
                lateParsed.episodes.forEach { ep ->
                    val existing = mergedEpisodesMap[ep.number]
                    mergedEpisodesMap[ep.number] = if (existing == null || ep.thumbnailUrl.isNotBlank()) ep else existing
                }
                if (parsed.pageRanges.isEmpty() && lateParsed.pageRanges.isNotEmpty()) {
                    parsed = parsed.copy(pageRanges = lateParsed.pageRanges.sortedBy { it.page })
                }
                if (parsed.totalEpisodesText.isBlank() && lateParsed.totalEpisodesText.isNotBlank()) {
                    parsed = parsed.copy(totalEpisodesText = lateParsed.totalEpisodesText)
                }
            }
        }

        val maxFromRanges = parsed.pageRanges.maxOfOrNull { it.page } ?: 1
        val maxFromAjax = ajaxPage1?.lastPage
            ?: ajaxPage1?.total?.let { if (it in 1..2000) ((it - 1) / 12) + 1 else 1 }
            ?: 1
        val totalCountFromText = parsed.totalEpisodesText.filter { it.isDigit() }.toIntOrNull()
            ?.takeIf { it in 1..2000 }
        val maxFromText = if (totalCountFromText != null && ajaxPage1 == null) {
            ((totalCountFromText - 1) / 12) + 1
        } else {
            1
        }
        val maxDirectEp = maxOf(
            mergedEpisodesMap.keys.maxOrNull() ?: 0,
            maxEpisodeCache[jkKeyInitial] ?: 0
        )
        val maxFromDirectEp = if (maxDirectEp in 1..2000) ((maxDirectEp - 1) / 12) + 1 else 1
        val estimatedPages = maxOf(maxFromRanges, maxFromAjax, maxFromText, maxFromDirectEp)

        val minEpAfterRender = mergedEpisodesMap.keys.minOrNull() ?: 0
        val stillMissingEpisodes = mergedEpisodesMap.isEmpty() ||
            (maxDirectEp > 1 && mergedEpisodesMap.size < minOf(maxDirectEp, 12) && !mergedEpisodesMap.containsKey(1)) ||
            (minEpAfterRender > 1 && !mergedEpisodesMap.containsKey(1))

        if (stillMissingEpisodes) {
            val targetCount = when {
                maxDirectEp in 1..2000 -> maxDirectEp
                totalCountFromText != null && !parsed.status.contains("estreno", ignoreCase = true) -> totalCountFromText
                else -> 0
            }
            if (targetCount in 1..2000) {
                for (num in 1..targetCount) {
                    mergedEpisodesMap.putIfAbsent(
                        num,
                        EpisodeItem(
                            number = num,
                            label = "Episodio $num",
                            url = "${httpClient.baseUrl}/$slug/$num/"
                        )
                    )
                }
            } else if (mergedEpisodesMap.isEmpty() &&
                !parsed.status.contains("estreno", ignoreCase = true) &&
                !parsed.status.contains("proxim", ignoreCase = true)
            ) {
                // Probe Episode 1 directly so ongoing series without numeric count still expose playable episodes
                val ep1Url = "${httpClient.baseUrl}/$slug/1/"
                val ep1Html = runCatching { httpClient.fetchHtml(ep1Url, referer = detailUrl) }.getOrNull()
                if (!ep1Html.isNullOrBlank()) {
                    val hasEp1Servers = JkAnimeParser.parseEpisodeServers(ep1Html, ep1Url).isNotEmpty()
                    val ep1HasNext = JkAnimeParser.parseHasNextEpisode(ep1Html, slug, 1)
                    if (hasEp1Servers || ep1HasNext != null) {
                        mergedEpisodesMap[1] = EpisodeItem(
                            number = 1,
                            label = "Episodio 1",
                            url = ep1Url
                        )
                    }
                }
            }
        }

        val sortedEpisodes = mergedEpisodesMap.values.sortedBy { it.number }

        val existingRangeByPage = parsed.pageRanges.associateBy { it.page }
        val finalRanges = if (estimatedPages > 1) {
            (1..estimatedPages).map { p ->
                existingRangeByPage[p] ?: EpisodePageRange(
                    page = p,
                    label = "${(p - 1) * 12 + 1} - ${p * 12}"
                )
            }
        } else {
            parsed.pageRanges
        }

        val resultDetail = parsed.copy(episodes = sortedEpisodes, pageRanges = finalRanges)
        val jkKey = "${AnimeProvider.JKANIME.id}:$slug"
        val knownMax = sortedEpisodes.maxOfOrNull { it.number } ?: 0
        if (knownMax > 0) {
            maxEpisodeCache[jkKey] = maxOf(maxEpisodeCache[jkKey] ?: 0, knownMax)
        }
        if (finalRanges.size <= 1 && knownMax > 0) {
            detailKnownExhaustiveCache[jkKey] = true
        }
        return resultDetail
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
    ): Result<JkAnimeParser.EpisodePageResult> {
        if (animeId.isBlank()) return Result.success(JkAnimeParser.EpisodePageResult(emptyList()))
        val pageCacheKey = "$slug:$animeId:$page"
        episodesPageCache[pageCacheKey]?.let { cached ->
            if (System.currentTimeMillis() - cached.cachedAtMs < 300_000L) {
                return Result.success(cached.value)
            }
        }
        return runCatching {
            val base = httpClient.baseUrl
            val referer = "$base/$slug/"
            val ajaxCandidates = listOf(
                "$base/ajax/pagination_episodes/$animeId/$page/",
                "$base/ajax/pagination_episodes/$animeId/$page",
                "$base/ajax/episodes/$animeId/$page/"
            )
            var bestResult = JkAnimeParser.EpisodePageResult(emptyList())
            var lastCf: CloudflareBlockedException? = null
            for (ajaxUrl in ajaxCandidates) {
                val body = try {
                    httpClient.fetchJsonOrText(ajaxUrl, referer = referer)
                } catch (cf: CloudflareBlockedException) {
                    lastCf = cf
                    continue
                } catch (_: Throwable) {
                    continue
                }
                val res = JkAnimeParser.parseEpisodesPageResult(slug, body)
                if (res.episodes.isNotEmpty() || res.lastPage != null || res.total != null) {
                    bestResult = res
                    break
                }
            }
            if (bestResult.episodes.isEmpty() && lastCf != null) {
                throw lastCf
            }
            val jkKey = "${AnimeProvider.JKANIME.id}:$slug"
            val pageMax = bestResult.episodes.maxOfOrNull { it.number } ?: 0
            if (pageMax > 0) {
                maxEpisodeCache[jkKey] = maxOf(maxEpisodeCache[jkKey] ?: 0, pageMax)
            }
            if (bestResult.lastPage != null && page >= bestResult.lastPage) {
                detailKnownExhaustiveCache[jkKey] = true
            }
            if (bestResult.episodes.isNotEmpty()) {
                if (episodesPageCache.size >= 60) {
                    episodesPageCache.entries.minByOrNull { it.value.cachedAtMs }?.key?.let { oldest ->
                        episodesPageCache.remove(oldest)
                    }
                }
                episodesPageCache[pageCacheKey] = TimedCacheEntry(bestResult, System.currentTimeMillis())
            }
            bestResult
        }
    }

    suspend fun resolveEpisodeUrl(
        slug: String,
        episodeNumber: Int,
        provider: AnimeProvider,
        explicitUrl: String = ""
    ): String {
        if (explicitUrl.isNotBlank()) return explicitUrl
        if (provider == AnimeProvider.JKANIME) {
            return "${httpClient.baseUrl}/$slug/$episodeNumber/"
        }
        val cached = latanimeEpisodeUrlCache[slug]?.get(episodeNumber)
        if (!cached.isNullOrBlank()) return cached
        val detail = runCatching { getLatanimeDetail(slug) }.getOrNull()
        val found = detail?.episodes?.firstOrNull { it.number == episodeNumber }?.url
        return found ?: "${AnimeProvider.LATANIME.baseUrl}/ver/$slug-episodio-$episodeNumber"
    }

    suspend fun getEpisodePlaybackInfo(
        slug: String,
        episodeNumber: Int,
        provider: AnimeProvider = AnimeProvider.JKANIME,
        episodeUrl: String = ""
    ): Result<com.example.model.EpisodePlaybackInfo> = runCatching {
        val targetUrl = resolveEpisodeUrl(slug, episodeNumber, provider, episodeUrl)
        val referer = when (provider) {
            AnimeProvider.LATANIME -> "${AnimeProvider.LATANIME.baseUrl}/anime/$slug"
            AnimeProvider.JKANIME -> "${httpClient.baseUrl}/$slug/"
        }
        val html = httpClient.fetchHtml(targetUrl, referer = referer)
        val servers = when (provider) {
            AnimeProvider.LATANIME -> LatanimeParser.parseEpisodeServers(html, targetUrl)
            AnimeProvider.JKANIME -> JkAnimeParser.parseEpisodeServers(html, targetUrl)
        }
        val pageHasNextHint = when (provider) {
            AnimeProvider.LATANIME -> LatanimeParser.parseHasNextEpisode(html, targetUrl, episodeNumber)
            AnimeProvider.JKANIME -> JkAnimeParser.parseHasNextEpisode(html, slug, episodeNumber)
        }
        val hasNext = checkHasNextEpisode(slug, episodeNumber, provider, pageHasNextHint)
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
        val key = "${provider.id}:$slug"
        val cachedMax = maxEpisodeCache[key]
        if (cachedMax != null && episodeNumber < cachedMax) {
            return true
        }
        if (detailKnownExhaustiveCache[key] == true && cachedMax != null) {
            return episodeNumber < cachedMax
        }
        if (pageHasNextHint == false) {
            maxEpisodeCache[key] = maxOf(maxEpisodeCache[key] ?: 0, episodeNumber)
            return false
        }

        // Fetch detail (and last AJAX page on JKAnime if needed) to verify exact maximum episode
        val detail = runCatching { getAnimeDetail(slug, provider).getOrNull() }.getOrNull()
        if (detail != null) {
            val detailMax = detail.episodes.maxOfOrNull { it.number } ?: 0
            if (episodeNumber < detailMax) return true

            if (provider == AnimeProvider.JKANIME && detail.animeId.isNotBlank() && detail.pageRanges.size > 1) {
                val lastPage = detail.pageRanges.maxOf { it.page }
                val lastRes = fetchEpisodesPageResult(slug, detail.animeId, lastPage).getOrNull()
                val actualMax = lastRes?.episodes?.maxOfOrNull { it.number } ?: detailMax
                if (actualMax > 0) {
                    maxEpisodeCache[key] = actualMax
                    detailKnownExhaustiveCache[key] = true
                    return episodeNumber < actualMax
                }
            }

            if (detailMax > 0) {
                maxEpisodeCache[key] = detailMax
                return episodeNumber < detailMax
            }
        }

        return pageHasNextHint ?: false
    }

    suspend fun resolveServerVideo(
        server: VideoServer,
        slug: String,
        episodeNumber: Int,
        provider: AnimeProvider = AnimeProvider.JKANIME,
        episodeUrl: String = "",
        allowWebSniff: Boolean = false,
        forceWebSniff: Boolean = false
    ): Result<ResolvedVideo> = runCatching {
        val epUrl = resolveEpisodeUrl(slug, episodeNumber, provider, episodeUrl)
        streamResolver.resolve(
            server = server,
            episodePageUrl = epUrl,
            providerBaseUrl = provider.baseUrl,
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

    private fun buildJkDirectoryCandidateUrls(filter: DirectoryFilter): List<String> {
        val base = httpClient.baseUrl
        val page = filter.page
        val opts = jkDirectoryFilterOptions

        val genreAliases = when (filter.genre.lowercase()) {
            "sci-fi" -> listOf("ciencia-ficcion", "sci-fi")
            "shounen" -> listOf("shounen", "shonen")
            "recuentos-de-la-vida" -> listOf("recuentos-de-la-vida", "slice-of-life")
            else -> listOf(filter.genre).filter { it.isNotBlank() }
        }

        val discoveredGenreValue = genreAliases.firstNotNullOfOrNull { alias ->
            val normAlias = alias.replace("-", " ")
            opts?.genreOptions?.entries?.firstOrNull { (k, _) ->
                k == normAlias || k.replace(" ", "-") == alias
            }?.value
        }

        val discoveredGenreLink = genreAliases.firstNotNullOfOrNull { alias ->
            val normAlias = alias.replace("-", " ")
            opts?.genreLinks?.entries?.firstOrNull { (k, _) ->
                k == normAlias || k.replace(" ", "-") == alias
            }?.value
        }

        val jkTypeCandidates = when (filter.type.lowercase()) {
            "animes", "tv" -> listOfNotNull(
                opts?.typeOptions?.get("animes"),
                "animes",
                "tv",
                "Anime"
            ).distinct()
            "peliculas", "pelicula", "movie" -> listOfNotNull(
                opts?.typeOptions?.get("peliculas"),
                "peliculas",
                "pelicula",
                "Pelicula",
                "Películas",
                "movie"
            ).distinct()
            "ovas", "ova" -> listOfNotNull(
                opts?.typeOptions?.get("ovas"),
                "ovas",
                "ova",
                "OVA",
                "especial"
            ).distinct()
            else -> listOf(filter.type).filter { it.isNotBlank() }
        }

        val jkStatusCandidates = when (filter.status.lowercase()) {
            "emision" -> listOfNotNull(
                opts?.statusOptions?.get("emision"),
                "emision",
                "en-emision",
                "1"
            ).distinct()
            "finalizado" -> listOfNotNull(
                opts?.statusOptions?.get("finalizado"),
                "finalizado",
                "concluido",
                "terminado",
                "2"
            ).distinct()
            "estreno" -> listOfNotNull(
                opts?.statusOptions?.get("estreno"),
                "estreno",
                "0"
            ).distinct()
            else -> listOf(filter.status).filter { it.isNotBlank() }
        }

        val candidates = mutableListOf<String>()

        // Dedicated path routes when filtering by a single genre
        if (filter.genre.isNotBlank() && filter.type.isBlank() && filter.status.isBlank()) {
            if (!discoveredGenreLink.isNullOrBlank()) {
                val baseLink = discoveredGenreLink.trimEnd('/')
                candidates.add(if (page > 1) "$baseLink/$page/" else "$baseLink/")
            }
            genreAliases.forEach { alias ->
                val g = URLEncoder.encode(alias, "UTF-8")
                candidates.add(if (page > 1) "$base/genero/$g/$page/" else "$base/genero/$g/")
            }
        }
        if (filter.status == "estreno" && filter.genre.isBlank() && filter.type.isBlank()) {
            candidates.add(if (page > 1) "$base/estrenos/$page/" else "$base/estrenos/")
        }

        // Canonical /directorio/?... query params FIRST (most reliable on JKAnime Vue/Laravel directory)
        fun buildQueryUrl(statusVal: String, typeVal: String, genreVal: String, pageKey: String): String {
            val params = mutableListOf<String>()
            if (page > 1) params.add("$pageKey=$page")
            if (statusVal.isNotBlank()) params.add("estado=${URLEncoder.encode(statusVal, "UTF-8")}")
            if (typeVal.isNotBlank()) params.add("tipo=${URLEncoder.encode(typeVal, "UTF-8")}")
            if (genreVal.isNotBlank()) params.add("genero=${URLEncoder.encode(genreVal, "UTF-8")}")
            return if (params.isEmpty()) "$base/directorio/" else "$base/directorio/?${params.joinToString("&")}"
        }

        val primaryStatus = jkStatusCandidates.firstOrNull().orEmpty()
        val primaryType = jkTypeCandidates.firstOrNull().orEmpty()
        val genreQueryVals = (listOfNotNull(discoveredGenreValue) + genreAliases).distinct()
        val primaryGenre = genreQueryVals.firstOrNull().orEmpty()

        candidates.add(buildQueryUrl(primaryStatus, primaryType, primaryGenre, "p"))
        jkTypeCandidates.drop(1).forEach { altType ->
            candidates.add(buildQueryUrl(primaryStatus, altType, primaryGenre, "p"))
        }
        jkStatusCandidates.drop(1).forEach { altStatus ->
            candidates.add(buildQueryUrl(altStatus, primaryType, primaryGenre, "p"))
        }
        genreQueryVals.drop(1).forEach { altGenre ->
            candidates.add(buildQueryUrl(primaryStatus, primaryType, altGenre, "p"))
        }
        if (page > 1) {
            candidates.add(buildQueryUrl(primaryStatus, primaryType, primaryGenre, "page"))
        }

        // Secondary path-based fallbacks AFTER /directorio/?...
        if (filter.type == "animes" && filter.genre.isBlank() && filter.status.isBlank()) {
            candidates.add(if (page > 1) "$base/directorio/animes/$page/" else "$base/directorio/animes/")
        }
        if (filter.type == "peliculas" && filter.genre.isBlank() && filter.status.isBlank()) {
            candidates.add(if (page > 1) "$base/directorio/peliculas/$page/" else "$base/directorio/peliculas/")
            candidates.add(if (page > 1) "$base/peliculas/$page/" else "$base/peliculas/")
        }
        if (filter.type == "ovas" && filter.genre.isBlank() && filter.status.isBlank()) {
            candidates.add(if (page > 1) "$base/directorio/ovas/$page/" else "$base/directorio/ovas/")
            candidates.add(if (page > 1) "$base/ovas/$page/" else "$base/ovas/")
        }
        if (filter.status == "emision" && filter.genre.isBlank() && filter.type.isBlank()) {
            candidates.add(if (page > 1) "$base/emision/$page/" else "$base/emision/")
            candidates.add("$base/directorio/emision/")
            candidates.add("$base/horario/")
        }
        if (filter.status == "finalizado" && filter.genre.isBlank() && filter.type.isBlank()) {
            candidates.add(if (page > 1) "$base/directorio/finalizado/$page/" else "$base/directorio/finalizado/")
            candidates.add(if (page > 1) "$base/directorio/finalizados/$page/" else "$base/directorio/finalizados/")
            candidates.add(if (page > 1) "$base/finalizados/$page/" else "$base/finalizados/")
            candidates.add(if (page > 1) "$base/concluidos/$page/" else "$base/concluidos/")
        }
        if (filter.status.isBlank() && filter.type.isBlank() && filter.genre.isBlank() && page > 1) {
            candidates.add("$base/directorio/$page/")
        }

        return candidates.distinct()
    }

    private fun buildLatanimeDirectoryCandidateUrls(filter: DirectoryFilter): List<String> {
        val base = AnimeProvider.LATANIME.baseUrl
        val q = filter.query.trim()
        val page = filter.page
        val opts = latDirectoryFilterOptions

        if (q.isNotBlank()) {
            val encoded = URLEncoder.encode(q, "UTF-8")
            val plusAlt = encoded.replace("+", "%20")
            return listOf(
                "$base/buscar?q=$encoded&p=$page",
                "$base/buscar?q=$plusAlt",
                "$base/animes?q=$encoded&p=$page"
            ).distinct()
        }

        val candidates = mutableListOf<String>()

        if (filter.status == "emision" && filter.type.isBlank() && filter.genre.isBlank()) {
            candidates.add("$base/emision?p=$page")
        }

        val latGenreSlug = when (filter.genre.lowercase()) {
            "sci-fi", "ciencia-ficcion" -> "ciencia-ficcion"
            "shounen", "shonen" -> "shonen"
            "recuentos-de-la-vida", "slice-of-life", "recuerdos-de-la-vida" -> "recuerdos-de-la-vida"
            "escolar", "escolares" -> "escolares"
            else -> filter.genre.lowercase()
        }

        if (latGenreSlug.isNotBlank() && filter.status.isBlank() && filter.type.isBlank()) {
            val g = URLEncoder.encode(latGenreSlug, "UTF-8")
            candidates.add("$base/animes?genero=$g&p=$page")
            candidates.add("$base/genero/$g?p=$page")
        }

        // Latanime uses ?categoria= (discovered via <select name="categoria"> on /animes), NOT ?tipo=
        val latCategories = when (filter.type.lowercase()) {
            "animes", "tv" -> listOfNotNull(
                opts?.categoryOptions?.get("animes"),
                "anime"
            ).distinct()
            "peliculas", "pelicula", "movie" -> listOfNotNull(
                opts?.categoryOptions?.get("peliculas"),
                "Película",
                "pelicula",
                "Película Latino",
                "pelicula-1080p"
            ).distinct()
            "ovas", "ova" -> listOfNotNull(
                opts?.categoryOptions?.get("ovas"),
                "ova",
                opts?.categoryOptions?.get("especial"),
                "especial",
                "ova-latino"
            ).distinct()
            else -> {
                if (filter.status.equals("finalizado", ignoreCase = true)) {
                    listOfNotNull(opts?.categoryOptions?.get("animes"), "anime").distinct()
                } else {
                    listOf("")
                }
            }
        }

        fun buildAnimesUrl(categoryVal: String): String {
            val params = mutableListOf("p=$page")
            if (latGenreSlug.isNotBlank()) params.add("genero=${URLEncoder.encode(latGenreSlug, "UTF-8")}")
            if (categoryVal.isNotBlank()) params.add("categoria=${URLEncoder.encode(categoryVal, "UTF-8")}")
            return "$base/animes?${params.joinToString("&")}"
        }

        latCategories.forEach { cat ->
            candidates.add(buildAnimesUrl(cat))
        }

        if (candidates.isEmpty()) {
            candidates.add("$base/animes?p=$page")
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
