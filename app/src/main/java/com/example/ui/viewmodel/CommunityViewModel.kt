package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.community.CommunityRepository
import com.example.data.JkAnimeRepository
import com.example.data.OperationType
import com.example.data.authStateFlow
import com.example.data.handleFirestoreError
import com.example.model.AnimeProvider
import com.example.model.AnimeShort
import com.example.model.AnimeShortComment
import com.example.model.CommunityPost
import com.example.model.CommunityReply
import com.example.model.CommunityTopic
import com.example.model.ResolvedVideo
import com.example.model.ShortsFilter
import com.example.model.UserProfile
import com.example.model.WatchStatus
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CommunityAnimeSuggestion(
    val slug: String,
    val title: String,
    val providerId: String,
    val coverUrl: String = ""
)

sealed interface CommunityFeedState {
    data object SignedOut : CommunityFeedState
    data object Unavailable : CommunityFeedState
    data object Loading : CommunityFeedState
    data class Error(val message: String) : CommunityFeedState
    data class Ready(val posts: List<CommunityPost>) : CommunityFeedState
}

sealed interface ShortsFeedState {
    data object SignedOut : ShortsFeedState
    data object Unavailable : ShortsFeedState
    data object Loading : ShortsFeedState
    data class Error(val message: String) : ShortsFeedState
    data class Ready(val shorts: List<AnimeShort>) : ShortsFeedState
}

sealed interface ClipStreamState {
    data object Loading : ClipStreamState
    data class Ready(val video: ResolvedVideo) : ClipStreamState
    data class Unavailable(val reason: String) : ClipStreamState
}

@OptIn(ExperimentalCoroutinesApi::class)
class CommunityViewModel(
    private val appRepository: JkAnimeRepository
) : ViewModel() {

    private val communityRepository: CommunityRepository? = appRepository.createCommunityRepository()

    private val isFirebaseAvailable: Boolean = runCatching {
        communityRepository != null && FirebaseApp.getApps(appRepository.requireAppContext()).isNotEmpty()
    }.getOrDefault(false)

    private val authUserFlow: Flow<FirebaseUser?> = if (isFirebaseAvailable) {
        Firebase.auth.authStateFlow()
    } else {
        flowOf(null)
    }

    val currentUser: StateFlow<FirebaseUser?> = authUserFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = if (isFirebaseAvailable) runCatching { Firebase.auth.currentUser }.getOrNull() else null
    )

    val activeProfile: StateFlow<UserProfile> =
        (appRepository.activeProfile ?: flowOf(UserProfile("default", "Otaku", "kitsune")))
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = UserProfile("default", "Otaku", "kitsune")
            )

    val creatorProfiles: StateFlow<Map<String, com.example.community.PublicCreatorProfile>> =
        if (!isFirebaseAvailable || communityRepository == null) {
            MutableStateFlow(emptyMap())
        } else {
            communityRepository.observeCreatorProfiles()
                .catch { err ->
                    if (err is kotlinx.coroutines.CancellationException) throw err
                    emit(emptyMap())
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(5_000L),
                    initialValue = emptyMap()
                )
        }

    private var lastSyncedCreatorSignature: String = ""

    private val _selectedTopic = MutableStateFlow<CommunityTopic?>(null)
    val selectedTopic: StateFlow<CommunityTopic?> = _selectedTopic.asStateFlow()

    private val _onlyActivityFilter = MutableStateFlow(false)
    val onlyActivityFilter: StateFlow<Boolean> = _onlyActivityFilter.asStateFlow()

    private val _selectedWatchingAnimeKey = MutableStateFlow<String?>(null)
    val selectedWatchingAnimeKey: StateFlow<String?> = _selectedWatchingAnimeKey.asStateFlow()

    private val _retryTick = MutableStateFlow(0)

    private val _isSubmittingPost = MutableStateFlow(false)
    val isSubmittingPost: StateFlow<Boolean> = _isSubmittingPost.asStateFlow()

    private val _submittingReplyPostId = MutableStateFlow<String?>(null)
    val submittingReplyPostId: StateFlow<String?> = _submittingReplyPostId.asStateFlow()

    private val _actionMessage = MutableStateFlow<Pair<Boolean, String>?>(null)
    val actionMessage: StateFlow<Pair<Boolean, String>?> = _actionMessage.asStateFlow()

    private val _expandedPostIds = MutableStateFlow<Set<String>>(emptySet())
    val expandedPostIds: StateFlow<Set<String>> = _expandedPostIds.asStateFlow()

    private val _repliesByPost = MutableStateFlow<Map<String, List<CommunityReply>>>(emptyMap())
    val repliesByPost: StateFlow<Map<String, List<CommunityReply>>> = _repliesByPost.asStateFlow()

    private val _loadingRepliesPostIds = MutableStateFlow<Set<String>>(emptySet())
    val loadingRepliesPostIds: StateFlow<Set<String>> = _loadingRepliesPostIds.asStateFlow()

    private val _latestAllPosts = MutableStateFlow<List<CommunityPost>>(emptyList())

    private val seenRepliesMap: StateFlow<Map<String, Int>> =
        (appRepository.userPreferences ?: flowOf(com.example.model.UserPreferences()))
            .map { it.seenCommunityPostReplies }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyMap())

    private val replyListenerJobs = mutableMapOf<String, Job>()
    private var feedScrollPosition: Pair<Int, Int> = 0 to 0

    fun getFeedScrollPosition(): Pair<Int, Int> = feedScrollPosition

    fun saveFeedScrollPosition(index: Int, offset: Int) {
        feedScrollPosition = index to offset
    }

    val watchingAnimeFilters: StateFlow<List<CommunityAnimeSuggestion>> = combine(
        appRepository.favorites ?: flowOf(emptyList()),
        appRepository.watchHistory ?: flowOf(emptyList())
    ) { favs, history ->
        val seen = LinkedHashMap<String, CommunityAnimeSuggestion>()
        val excludedKeys = favs
            .filter { it.watchStatus == WatchStatus.COMPLETED || it.watchStatus == WatchStatus.DROPPED }
            .map { "${it.providerId.lowercase()}:${it.animeSlug.lowercase()}" }
            .toSet()

        favs.filter { it.watchStatus == WatchStatus.WATCHING }
            .sortedByDescending { it.addedAtMillis }
            .forEach { fav ->
                val key = "${fav.providerId.lowercase()}:${fav.animeSlug.lowercase()}"
                if (fav.animeSlug.isNotBlank() && fav.animeTitle.isNotBlank() && !seen.containsKey(key)) {
                    seen[key] = CommunityAnimeSuggestion(
                        slug = fav.animeSlug,
                        title = fav.animeTitle,
                        providerId = fav.providerId,
                        coverUrl = fav.coverUrl
                    )
                }
            }

        history.sortedByDescending { it.updatedAtMillis }
            .forEach { entry ->
                val key = "${entry.providerId.lowercase()}:${entry.animeSlug.lowercase()}"
                if (entry.animeSlug.isNotBlank() &&
                    entry.animeTitle.isNotBlank() &&
                    key !in excludedKeys &&
                    !seen.containsKey(key)
                ) {
                    seen[key] = CommunityAnimeSuggestion(
                        slug = entry.animeSlug,
                        title = entry.animeTitle,
                        providerId = entry.providerId,
                        coverUrl = entry.coverUrl
                    )
                }
            }
        seen.values.take(12)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val animeSuggestions: StateFlow<List<CommunityAnimeSuggestion>> = combine(
        appRepository.favorites ?: flowOf(emptyList()),
        appRepository.watchHistory ?: flowOf(emptyList())
    ) { favs, history ->
        val seen = LinkedHashMap<String, CommunityAnimeSuggestion>()
        favs.forEach { fav ->
            val key = "${fav.providerId}:${fav.animeSlug}"
            if (fav.animeSlug.isNotBlank() && fav.animeTitle.isNotBlank() && !seen.containsKey(key)) {
                seen[key] = CommunityAnimeSuggestion(
                    slug = fav.animeSlug,
                    title = fav.animeTitle,
                    providerId = fav.providerId,
                    coverUrl = fav.coverUrl
                )
            }
        }
        history.forEach { entry ->
            val key = "${entry.providerId}:${entry.animeSlug}"
            if (entry.animeSlug.isNotBlank() && entry.animeTitle.isNotBlank() && !seen.containsKey(key)) {
                seen[key] = CommunityAnimeSuggestion(
                    slug = entry.animeSlug,
                    title = entry.animeTitle,
                    providerId = entry.providerId,
                    coverUrl = entry.coverUrl
                )
            }
        }
        seen.values.take(15)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val unreadActivityPostIds: StateFlow<Set<String>> = combine(
        _latestAllPosts,
        currentUser,
        activeProfile,
        seenRepliesMap
    ) { posts, user, profile, seenMap ->
        val uid = user?.uid.orEmpty()
        if (uid.isBlank()) return@combine emptySet()
        val aliases = buildMentionAliases(user, profile)
        posts.mapNotNull { post ->
            val isMine = post.userId == uid
            val mentionsMe = containsUserMention(post.content, aliases)
            val seenCount = seenMap[post.id] ?: 0
            val hasNewReplies = isMine && post.repliesCount > seenCount
            val hasUnreadMention = mentionsMe && post.id !in seenMap
            if (hasNewReplies || hasUnreadMention) post.id else null
        }.toSet()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptySet())

    val mentionedPostIds: StateFlow<Set<String>> = combine(
        _latestAllPosts,
        currentUser,
        activeProfile
    ) { posts, user, profile ->
        if (user == null) return@combine emptySet()
        val aliases = buildMentionAliases(user, profile)
        posts.filter { containsUserMention(it.content, aliases) }.map { it.id }.toSet()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptySet())

    val feedState: StateFlow<CommunityFeedState> = combine(
        combine(currentUser, _selectedTopic, _onlyActivityFilter, _selectedWatchingAnimeKey) { user, topic, onlyActivity, watchingKey ->
            listOf(user, topic, onlyActivity, watchingKey)
        },
        combine(activeProfile, watchingAnimeFilters, _retryTick) { profile, watchingList, tick ->
            Triple(profile, watchingList, tick)
        }
    ) { left, right ->
        @Suppress("UNCHECKED_CAST")
        FeedQuery(
            user = left[0] as FirebaseUser?,
            topic = left[1] as CommunityTopic?,
            onlyActivity = left[2] as Boolean,
            watchingAnimeKey = left[3] as String?,
            profile = right.first,
            watchingAnimes = right.second,
            tick = right.third
        )
    }.flatMapLatest { (user, topic, onlyActivity, watchingKey, profile, watchingAnimes, _) ->
        val repo = communityRepository
        when {
            !isFirebaseAvailable || repo == null -> flowOf<CommunityFeedState>(CommunityFeedState.Unavailable)
            else -> flow<CommunityFeedState> {
                emit(CommunityFeedState.Loading)
                repo.observePosts()
                    .map { allPosts ->
                        _latestAllPosts.value = allPosts
                        val aliases = if (user != null) buildMentionAliases(user, profile) else emptyList()
                        val selectedWatchingTitle = watchingKey?.let { key ->
                            watchingAnimes.firstOrNull {
                                "${it.providerId.lowercase()}:${it.slug.lowercase()}" == key
                            }?.title
                        }
                        val filtered = allPosts.filter { post ->
                            val matchesTopic = topic == null || post.topicEnum() == topic
                            val matchesActivity = !onlyActivity || (
                                user != null && (
                                    post.userId == user.uid ||
                                        containsUserMention(post.content, aliases)
                                    )
                                )
                            val postAnimeKey = if (post.animeSlug.isNotBlank()) {
                                "${post.providerId.ifBlank { AnimeProvider.ANIMEGRATIS.id }.lowercase()}:${post.animeSlug.lowercase()}"
                            } else {
                                ""
                            }
                            val matchesWatching = watchingKey == null ||
                                (postAnimeKey.isNotEmpty() && postAnimeKey == watchingKey) ||
                                (selectedWatchingTitle != null && (
                                    (post.animeTitle.isNotBlank() && (
                                        post.animeTitle.contains(selectedWatchingTitle, ignoreCase = true) ||
                                            selectedWatchingTitle.contains(post.animeTitle, ignoreCase = true)
                                        )) ||
                                        (selectedWatchingTitle.length >= 4 && post.content.contains(selectedWatchingTitle, ignoreCase = true))
                                    ))
                            matchesTopic && matchesActivity && matchesWatching
                        }
                        CommunityFeedState.Ready(filtered) as CommunityFeedState
                    }
                    .catch { err ->
                        if (err is CancellationException) throw err
                        val friendly = if (err is Exception) {
                            handleFirestoreError(err, OperationType.LIST, "community/global/posts")
                        } else {
                            "No se pudieron cargar las publicaciones."
                        }
                        emit(CommunityFeedState.Error(friendly))
                    }
                    .collect { state -> emit(state) }
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = CommunityFeedState.Loading
    )

    private data class FeedQuery(
        val user: FirebaseUser?,
        val topic: CommunityTopic?,
        val onlyActivity: Boolean,
        val watchingAnimeKey: String?,
        val profile: UserProfile,
        val watchingAnimes: List<CommunityAnimeSuggestion>,
        val tick: Int
    )

    private fun buildMentionAliases(user: FirebaseUser?, profile: UserProfile): List<String> =
        listOfNotNull(
            user?.displayName?.trim(),
            profile.name.trim()
        )
            .filter { it.length >= 2 }
            .distinct()

    private fun containsUserMention(text: String, aliases: List<String>): Boolean {
        if (text.isBlank() || aliases.isEmpty() || !text.contains('@')) return false
        return aliases.any { alias ->
            text.contains("@$alias", ignoreCase = true)
        }
    }

    private fun containsInlineSpoilerTag(text: String): Boolean =
        text.contains("[spoiler]", ignoreCase = true) && text.contains("[/spoiler]", ignoreCase = true)

    fun selectTopic(topic: CommunityTopic?) {
        feedScrollPosition = 0 to 0
        _onlyActivityFilter.value = false
        _selectedTopic.value = topic
    }

    fun selectWatchingAnimeFilter(key: String?) {
        feedScrollPosition = 0 to 0
        _onlyActivityFilter.value = false
        _selectedWatchingAnimeKey.value = if (_selectedWatchingAnimeKey.value == key) null else key
    }

    fun clearAllFilters() {
        feedScrollPosition = 0 to 0
        _onlyActivityFilter.value = false
        _selectedTopic.value = null
        _selectedWatchingAnimeKey.value = null
    }

    fun toggleOnlyActivityFilter() {
        feedScrollPosition = 0 to 0
        val next = !_onlyActivityFilter.value
        _onlyActivityFilter.value = next
        if (next) {
            _selectedTopic.value = null
            _selectedWatchingAnimeKey.value = null
        }
    }

    fun retryFeed() {
        _retryTick.update { it + 1 }
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun createPost(
        topic: CommunityTopic,
        content: String,
        spoiler: Boolean = false,
        animeSlug: String = "",
        animeTitle: String = "",
        providerId: String = AnimeProvider.ANIMEGRATIS.id,
        onSuccess: () -> Unit = {}
    ) {
        val repo = communityRepository ?: return
        val user = currentUser.value
        if (user == null) {
            _actionMessage.value = true to "Inicia sesión con Google para publicar en la comunidad."
            return
        }
        val cleanContent = content.trim()
        if (cleanContent.isEmpty()) return

        viewModelScope.launch {
            _isSubmittingPost.value = true
            val result = repo.createPost(
                user = user,
                authorAvatarKey = activeProfile.value.avatarKey,
                topic = topic,
                content = cleanContent,
                spoiler = spoiler || containsInlineSpoilerTag(cleanContent),
                animeSlug = animeSlug,
                animeTitle = animeTitle,
                providerId = providerId,
                authorNameOverride = activeProfile.value.name
            )
            _isSubmittingPost.value = false
            result.onSuccess {
                _actionMessage.value = false to "Publicación compartida con la comunidad."
                onSuccess()
            }.onFailure { err ->
                _actionMessage.value = true to (err.message ?: "No se pudo publicar el mensaje.")
            }
        }
    }

    fun toggleLike(postId: String) {
        val repo = communityRepository ?: return
        val user = currentUser.value
        if (user == null) {
            _actionMessage.value = true to "Inicia sesión con Google para reaccionar."
            return
        }
        viewModelScope.launch {
            repo.toggleLike(postId, user.uid).onFailure { err ->
                _actionMessage.value = true to (err.message ?: "No se pudo actualizar tu reacción.")
            }
        }
    }

    fun deletePost(postId: String) {
        val repo = communityRepository ?: return
        viewModelScope.launch {
            repo.deletePost(postId).onSuccess {
                _expandedPostIds.update { it - postId }
                replyListenerJobs.remove(postId)?.cancel()
                _repliesByPost.update { it - postId }
                _actionMessage.value = false to "Publicación eliminada."
            }.onFailure { err ->
                _actionMessage.value = true to (err.message ?: "No se pudo eliminar la publicación.")
            }
        }
    }

    fun toggleRepliesExpanded(postId: String) {
        val currentlyExpanded = postId in _expandedPostIds.value
        if (currentlyExpanded) {
            _expandedPostIds.update { it - postId }
            replyListenerJobs.remove(postId)?.cancel()
            _loadingRepliesPostIds.update { it - postId }
        } else {
            _expandedPostIds.update { it + postId }
            markPostSeen(postId)
            startObservingReplies(postId)
        }
    }

    private fun markPostSeen(postId: String) {
        val post = _latestAllPosts.value.firstOrNull { it.id == postId }
        val count = maxOf(post?.repliesCount ?: 0, _repliesByPost.value[postId]?.size ?: 0)
        viewModelScope.launch {
            appRepository.markCommunityPostRepliesSeen(postId, count)
        }
    }

    private fun startObservingReplies(postId: String) {
        val repo = communityRepository ?: return
        if (replyListenerJobs[postId]?.isActive == true) return
        _loadingRepliesPostIds.update { it + postId }
        val job = viewModelScope.launch {
            repo.observeReplies(postId)
                .catch { err ->
                    if (err is CancellationException) throw err
                    _loadingRepliesPostIds.update { it - postId }
                    if (err is Exception) {
                        _actionMessage.value = true to handleFirestoreError(
                            err,
                            OperationType.LIST,
                            "community/global/posts/$postId/replies"
                        )
                    }
                }
                .collect { replies ->
                    _loadingRepliesPostIds.update { it - postId }
                    _repliesByPost.update { it + (postId to replies) }
                    if (postId in _expandedPostIds.value) {
                        appRepository.markCommunityPostRepliesSeen(postId, replies.size)
                    }
                }
        }
        replyListenerJobs[postId] = job
    }

    fun sendReply(
        postId: String,
        text: String,
        spoiler: Boolean = false,
        onSuccess: () -> Unit = {}
    ) {
        val repo = communityRepository ?: return
        val user = currentUser.value
        if (user == null) {
            _actionMessage.value = true to "Inicia sesión con Google para responder."
            return
        }
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return

        viewModelScope.launch {
            _submittingReplyPostId.value = postId
            val result = repo.createReply(
                postId = postId,
                user = user,
                authorAvatarKey = activeProfile.value.avatarKey,
                text = cleanText,
                spoiler = spoiler || containsInlineSpoilerTag(cleanText),
                authorNameOverride = activeProfile.value.name
            )
            _submittingReplyPostId.value = null
            result.onSuccess {
                if (postId !in _expandedPostIds.value) {
                    _expandedPostIds.update { it + postId }
                }
                startObservingReplies(postId)
                onSuccess()
            }.onFailure { err ->
                _actionMessage.value = true to (err.message ?: "No se pudo enviar la respuesta.")
            }
        }
    }

    fun deleteReply(postId: String, replyId: String) {
        val repo = communityRepository ?: return
        viewModelScope.launch {
            repo.deleteReply(postId, replyId).onFailure { err ->
                _actionMessage.value = true to (err.message ?: "No se pudo eliminar la respuesta.")
            }
        }
    }

    // region Shorts (Anime Episode Clips)

    private val _shortsFilter = MutableStateFlow(ShortsFilter.ALL)
    val shortsFilter: StateFlow<ShortsFilter> = _shortsFilter.asStateFlow()

    private val _shortsRetryTick = MutableStateFlow(0)

    private val _commentsByShort = MutableStateFlow<Map<String, List<AnimeShortComment>>>(emptyMap())
    val commentsByShort: StateFlow<Map<String, List<AnimeShortComment>>> = _commentsByShort.asStateFlow()

    private val _loadingCommentsShortIds = MutableStateFlow<Set<String>>(emptySet())
    val loadingCommentsShortIds: StateFlow<Set<String>> = _loadingCommentsShortIds.asStateFlow()

    private val _submittingShortCommentId = MutableStateFlow<String?>(null)
    val submittingShortCommentId: StateFlow<String?> = _submittingShortCommentId.asStateFlow()

    private val _resolvedClipStreams = MutableStateFlow<Map<String, ClipStreamState>>(emptyMap())
    val resolvedClipStreams: StateFlow<Map<String, ClipStreamState>> = _resolvedClipStreams.asStateFlow()

    private val shortCommentJobs = mutableMapOf<String, Job>()
    private val clipResolveJobs = mutableMapOf<String, Job>()

    val shortsState: StateFlow<ShortsFeedState> = combine(
        currentUser,
        _shortsFilter,
        _shortsRetryTick
    ) { user, filter, tick -> Triple(user, filter, tick) }
        .flatMapLatest { (user, filter, _) ->
            val repo = communityRepository
            when {
                !isFirebaseAvailable || repo == null -> flowOf<ShortsFeedState>(ShortsFeedState.Unavailable)
                else -> flow<ShortsFeedState> {
                    emit(ShortsFeedState.Loading)
                    repo.observeShorts()
                        .map { allShorts ->
                            val uid = user?.uid
                            val filtered = when (filter) {
                                ShortsFilter.ALL -> allShorts
                                ShortsFilter.SAVED -> if (uid != null) allShorts.filter { it.isSavedBy(uid) } else emptyList()
                                ShortsFilter.MINE -> if (uid != null) allShorts.filter { it.userId == uid } else emptyList()
                            }
                            ShortsFeedState.Ready(filtered) as ShortsFeedState
                        }
                        .catch { err ->
                            if (err is CancellationException) throw err
                            val friendly = if (err is Exception) {
                                handleFirestoreError(err, OperationType.LIST, "community/global/shorts")
                            } else {
                                "No se pudieron cargar los Shorts."
                            }
                            emit(ShortsFeedState.Error(friendly))
                        }
                        .collect { emit(it) }
                }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = ShortsFeedState.Loading
        )

    fun setShortsFilter(filter: ShortsFilter) {
        _shortsFilter.value = filter
    }

    fun retryShorts() {
        _shortsRetryTick.update { it + 1 }
    }

    fun toggleShortLike(shortId: String) {
        val repo = communityRepository ?: return
        val user = currentUser.value
        if (user == null) {
            _actionMessage.value = true to "Inicia sesión con Google para dar me gusta."
            return
        }
        viewModelScope.launch {
            repo.toggleShortLike(shortId, user.uid).onFailure { err ->
                _actionMessage.value = true to (err.message ?: "No se pudo actualizar tu me gusta.")
            }
        }
    }

    fun toggleShortSave(shortId: String) {
        val repo = communityRepository ?: return
        val user = currentUser.value
        if (user == null) {
            _actionMessage.value = true to "Inicia sesión con Google para guardar clips."
            return
        }
        viewModelScope.launch {
            repo.toggleShortSave(shortId, user.uid).onFailure { err ->
                _actionMessage.value = true to (err.message ?: "No se pudo guardar el clip.")
            }
        }
    }

    fun deleteShort(shortId: String) {
        val repo = communityRepository ?: return
        viewModelScope.launch {
            repo.deleteShort(shortId).onSuccess {
                shortCommentJobs.remove(shortId)?.cancel()
                _commentsByShort.update { it - shortId }
                _actionMessage.value = false to "Clip eliminado."
            }.onFailure { err ->
                _actionMessage.value = true to (err.message ?: "No se pudo eliminar el clip.")
            }
        }
    }

    fun openShortComments(shortId: String) {
        val repo = communityRepository ?: return
        if (shortCommentJobs[shortId]?.isActive == true) return
        _loadingCommentsShortIds.update { it + shortId }
        val job = viewModelScope.launch {
            repo.observeShortComments(shortId)
                .catch { err ->
                    if (err is CancellationException) throw err
                    _loadingCommentsShortIds.update { it - shortId }
                }
                .collect { comments ->
                    _loadingCommentsShortIds.update { it - shortId }
                    _commentsByShort.update { it + (shortId to comments) }
                }
        }
        shortCommentJobs[shortId] = job
    }

    fun sendShortComment(
        shortId: String,
        text: String,
        spoiler: Boolean = false,
        onSuccess: () -> Unit = {}
    ) {
        val repo = communityRepository ?: return
        val user = currentUser.value
        if (user == null) {
            _actionMessage.value = true to "Inicia sesión con Google para comentar."
            return
        }
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return
        viewModelScope.launch {
            _submittingShortCommentId.value = shortId
            val result = repo.createShortComment(
                shortId = shortId,
                user = user,
                authorAvatarKey = activeProfile.value.avatarKey,
                text = cleanText,
                spoiler = spoiler || containsInlineSpoilerTag(cleanText),
                authorNameOverride = activeProfile.value.name
            )
            _submittingShortCommentId.value = null
            result.onSuccess {
                openShortComments(shortId)
                onSuccess()
            }.onFailure { err ->
                _actionMessage.value = true to (err.message ?: "No se pudo publicar el comentario.")
            }
        }
    }

    fun deleteShortComment(shortId: String, commentId: String) {
        val repo = communityRepository ?: return
        viewModelScope.launch {
            repo.deleteShortComment(shortId, commentId).onFailure { err ->
                _actionMessage.value = true to (err.message ?: "No se pudo eliminar el comentario.")
            }
        }
    }

    fun updatePost(
        postId: String,
        topic: CommunityTopic,
        content: String,
        spoiler: Boolean,
        onSuccess: () -> Unit = {}
    ) {
        val repo = communityRepository ?: return
        val cleanContent = content.trim()
        if (cleanContent.isEmpty()) return
        viewModelScope.launch {
            repo.updatePost(
                postId = postId,
                topic = topic,
                content = cleanContent,
                spoiler = spoiler || containsInlineSpoilerTag(cleanContent)
            ).onSuccess {
                _actionMessage.value = false to "Publicación actualizada."
                onSuccess()
            }.onFailure { err ->
                _actionMessage.value = true to (err.message ?: "No se pudo actualizar la publicación.")
            }
        }
    }

    fun updateShort(
        shortId: String,
        caption: String,
        spoiler: Boolean,
        onSuccess: () -> Unit = {}
    ) {
        val repo = communityRepository ?: return
        viewModelScope.launch {
            repo.updateShort(
                shortId = shortId,
                caption = caption.trim(),
                spoiler = spoiler || containsInlineSpoilerTag(caption)
            ).onSuccess {
                _actionMessage.value = false to "Short actualizado."
                onSuccess()
            }.onFailure { err ->
                _actionMessage.value = true to (err.message ?: "No se pudo actualizar el short.")
            }
        }
    }

    fun syncPublicCreatorProfile(
        bio: String = "",
        frameId: String = "",
        force: Boolean = false
    ) {
        val repo = communityRepository ?: return
        val user = currentUser.value ?: return
        val profile = activeProfile.value
        val displayName = profile.name.trim()
            .ifBlank { user.displayName?.trim().orEmpty() }
            .ifBlank { "Otaku" }
        val avatarKey = profile.avatarKey.ifBlank { "kitsune" }
        val signature = "${user.uid}|$displayName|$avatarKey|${profile.customAvatarPath}|${profile.customAvatarData.length}|${bio.trim()}|${frameId.trim()}"
        if (!force && signature == lastSyncedCreatorSignature) return

        viewModelScope.launch {
            val encodedAvatar = when {
                profile.customAvatarData.isNotBlank() &&
                    com.example.data.ProfileAvatarStorage.isValidCloudAvatarData(profile.customAvatarData) ->
                    profile.customAvatarData
                profile.customAvatarPath.isNotBlank() ->
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        com.example.data.ProfileAvatarStorage.encodeExistingAvatarToCloudData(profile.customAvatarPath)
                    }
                else -> ""
            }
            val existing = creatorProfiles.value[user.uid]
            if (!force && existing != null &&
                existing.displayName == displayName &&
                existing.avatarKey == avatarKey &&
                existing.customAvatarData == encodedAvatar &&
                existing.bio == bio.trim() &&
                existing.frameId == frameId.trim()
            ) {
                lastSyncedCreatorSignature = signature
                return@launch
            }
            repo.upsertPublicCreatorProfile(
                user = user,
                displayName = displayName,
                avatarKey = avatarKey,
                customAvatarData = encodedAvatar,
                bio = bio,
                frameId = frameId
            ).onSuccess {
                lastSyncedCreatorSignature = signature
            }
        }
    }

    fun updateCreatorIdentity(
        name: String,
        avatarKey: String,
        customAvatarPath: String,
        bio: String = "",
        frameId: String = "",
        onSuccess: () -> Unit = {}
    ) {
        val cleanName = name.trim().take(40)
        if (cleanName.isEmpty()) {
            _actionMessage.value = true to "Escribe un nombre de creador válido."
            return
        }
        val profile = activeProfile.value
        val cleanAvatarKey = avatarKey.ifBlank { "kitsune" }
        viewModelScope.launch {
            appRepository.updateProfile(
                profileId = profile.id,
                name = cleanName,
                avatarKey = cleanAvatarKey,
                customAvatarPath = customAvatarPath
            )
            val user = currentUser.value
            val repo = communityRepository
            if (user != null && repo != null) {
                val encodedAvatar = when {
                    customAvatarPath.isBlank() -> ""
                    customAvatarPath == profile.customAvatarPath &&
                        profile.customAvatarData.isNotBlank() &&
                        com.example.data.ProfileAvatarStorage.isValidCloudAvatarData(profile.customAvatarData) ->
                        profile.customAvatarData
                    else -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        com.example.data.ProfileAvatarStorage.encodeExistingAvatarToCloudData(customAvatarPath)
                    }
                }
                repo.upsertPublicCreatorProfile(
                    user = user,
                    displayName = cleanName,
                    avatarKey = cleanAvatarKey,
                    customAvatarData = encodedAvatar,
                    bio = bio,
                    frameId = frameId
                ).onSuccess {
                    lastSyncedCreatorSignature =
                        "${user.uid}|$cleanName|$cleanAvatarKey|$customAvatarPath|${encodedAvatar.length}|${bio.trim()}|${frameId.trim()}"
                }
            }
            _actionMessage.value = false to "Perfil de creador guardado y publicado."
            onSuccess()
        }
    }

    fun resolveShortClipStream(short: AnimeShort, forceRetry: Boolean = false) {
        val key = short.streamCacheKey
        val existing = _resolvedClipStreams.value[key]
        if (!forceRetry && (existing is ClipStreamState.Ready || existing is ClipStreamState.Loading)) {
            return
        }
        if (!forceRetry && clipResolveJobs[key]?.isActive == true) return
        clipResolveJobs[key]?.cancel()
        _resolvedClipStreams.update { it + (key to ClipStreamState.Loading) }
        clipResolveJobs[key] = viewModelScope.launch {
            val provider = short.providerEnum()
            val playbackResult = appRepository.getEpisodePlaybackInfo(
                slug = short.animeSlug,
                episodeNumber = short.episodeNumber,
                provider = provider,
                episodeUrl = short.episodeUrl
            )
            val info = playbackResult.getOrNull()
            if (info == null || info.servers.isEmpty()) {
                _resolvedClipStreams.update {
                    it + (key to ClipStreamState.Unavailable("Abre el episodio en el reproductor."))
                }
                return@launch
            }
            val priority = listOf("desu", "um2.php", "um.php", "streamwish", "ok.ru", "filemoon", "voe", "mp4upload")
            val ordered = info.servers.sortedBy { s ->
                val lower = "${s.name} ${s.decodedEmbedUrl}".lowercase()
                val idx = priority.indexOfFirst { lower.contains(it) }
                if (idx >= 0) idx else priority.size
            }
            var resolved: ResolvedVideo? = null
            for (server in ordered.take(4)) {
                val res = appRepository.resolveServerVideo(
                    server = server,
                    slug = short.animeSlug,
                    episodeNumber = short.episodeNumber,
                    provider = provider,
                    episodeUrl = info.resolvedEpisodeUrl.ifBlank { short.episodeUrl },
                    allowWebSniff = false
                ).getOrNull()
                if (res != null && !res.streamUrl.isNullOrBlank()) {
                    resolved = res
                    break
                }
            }
            if (resolved != null) {
                _resolvedClipStreams.update { it + (key to ClipStreamState.Ready(resolved)) }
            } else {
                _resolvedClipStreams.update {
                    it + (key to ClipStreamState.Unavailable("Abre el episodio en el reproductor."))
                }
            }
        }
    }

    // endregion

    override fun onCleared() {
        replyListenerJobs.values.forEach { it.cancel() }
        replyListenerJobs.clear()
        shortCommentJobs.values.forEach { it.cancel() }
        shortCommentJobs.clear()
        clipResolveJobs.values.forEach { it.cancel() }
        clipResolveJobs.clear()
        super.onCleared()
    }
}
