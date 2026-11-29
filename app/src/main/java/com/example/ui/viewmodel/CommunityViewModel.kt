package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.community.CommunityRepository
import com.example.data.JkAnimeRepository
import com.example.data.OperationType
import com.example.data.authStateFlow
import com.example.data.handleFirestoreError
import com.example.model.AnimeProvider
import com.example.model.CommunityPost
import com.example.model.CommunityReply
import com.example.model.CommunityTopic
import com.example.model.UserProfile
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

    private val _selectedTopic = MutableStateFlow<CommunityTopic?>(null)
    val selectedTopic: StateFlow<CommunityTopic?> = _selectedTopic.asStateFlow()

    private val _onlyActivityFilter = MutableStateFlow(false)
    val onlyActivityFilter: StateFlow<Boolean> = _onlyActivityFilter.asStateFlow()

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
        currentUser,
        _selectedTopic,
        _onlyActivityFilter,
        activeProfile,
        _retryTick
    ) { user, topic, onlyActivity, profile, tick ->
        FeedQuery(user, topic, onlyActivity, profile, tick)
    }.flatMapLatest { (user, topic, onlyActivity, profile, _) ->
        val repo = communityRepository
        when {
            !isFirebaseAvailable || repo == null -> flowOf(CommunityFeedState.Unavailable)
            user == null -> flowOf(CommunityFeedState.SignedOut)
            else -> flow {
                emit(CommunityFeedState.Loading)
                repo.observePosts()
                    .map { allPosts ->
                        _latestAllPosts.value = allPosts
                        val aliases = buildMentionAliases(user, profile)
                        val filtered = allPosts.filter { post ->
                            val matchesTopic = topic == null || post.topicEnum() == topic
                            val matchesActivity = !onlyActivity ||
                                post.userId == user.uid ||
                                containsUserMention(post.content, aliases)
                            matchesTopic && matchesActivity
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
        val profile: UserProfile,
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

    fun selectTopic(topic: CommunityTopic?) {
        _onlyActivityFilter.value = false
        _selectedTopic.value = topic
    }

    fun toggleOnlyActivityFilter() {
        val next = !_onlyActivityFilter.value
        _onlyActivityFilter.value = next
        if (next) _selectedTopic.value = null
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
        animeSlug: String = "",
        animeTitle: String = "",
        providerId: String = AnimeProvider.JKANIME.id,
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
                animeSlug = animeSlug,
                animeTitle = animeTitle,
                providerId = providerId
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
        if (currentUser.value == null) return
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
                text = cleanText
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

    override fun onCleared() {
        replyListenerJobs.values.forEach { it.cancel() }
        replyListenerJobs.clear()
        super.onCleared()
    }
}
