package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.JkAnimeRepository
import com.example.model.AnimeNewsArticle
import com.example.model.AnimeNewsDetail
import com.example.model.NewsCategory
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface NewsUiState {
    data object Loading : NewsUiState
    data class Success(
        val articles: List<AnimeNewsArticle>,
        val category: NewsCategory,
        val hasNextPage: Boolean = false,
        val isLoadingMore: Boolean = false
    ) : NewsUiState

    data class Error(
        val message: String,
        val blockedUrl: String? = null
    ) : NewsUiState
}

data class NewsArticleReaderState(
    val selectedArticle: AnimeNewsArticle? = null,
    val detail: AnimeNewsDetail? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

class NewsViewModel(private val repository: JkAnimeRepository) : ViewModel() {

    private val _uiState = MutableStateFlow<NewsUiState>(NewsUiState.Loading)
    val uiState: StateFlow<NewsUiState> = _uiState.asStateFlow()

    private val _selectedCategory = MutableStateFlow(NewsCategory.ALL)
    val selectedCategory: StateFlow<NewsCategory> = _selectedCategory.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _readerState = MutableStateFlow(NewsArticleReaderState())
    val readerState: StateFlow<NewsArticleReaderState> = _readerState.asStateFlow()

    private val _scrollToTopSeq = MutableStateFlow(0)
    val scrollToTopSeq: StateFlow<Int> = _scrollToTopSeq.asStateFlow()

    private var currentPage = 1
    private var loadJob: Job? = null
    private var detailJob: Job? = null

    init {
        loadNews(isRefresh = false)
    }

    fun selectCategory(category: NewsCategory) {
        if (_selectedCategory.value == category) return
        _selectedCategory.value = category
        _scrollToTopSeq.update { it + 1 }
        loadNews(isRefresh = false)
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun loadNews(isRefresh: Boolean = false) {
        loadJob?.cancel()
        val category = _selectedCategory.value
        currentPage = 1
        loadJob = viewModelScope.launch {
            if (isRefresh) {
                _isRefreshing.value = true
            } else if (_uiState.value !is NewsUiState.Success) {
                _uiState.value = NewsUiState.Loading
            }

            repository.getAnimeNews(category = category, page = 1, forceRefresh = isRefresh)
                .onSuccess { page ->
                    _uiState.value = NewsUiState.Success(
                        articles = page.articles,
                        category = category,
                        hasNextPage = page.hasNextPage,
                        isLoadingMore = false
                    )
                    _isRefreshing.value = false
                }
                .onFailure { err ->
                    _isRefreshing.value = false
                    if (_uiState.value !is NewsUiState.Success || !isRefresh) {
                        _uiState.value = NewsUiState.Error(
                            message = err.localizedMessage ?: "No se pudieron cargar las noticias de SomosKudasai",
                            blockedUrl = null
                        )
                    }
                }
        }
    }

    fun loadMore() {
        val current = _uiState.value as? NewsUiState.Success ?: return
        if (current.isLoadingMore || !current.hasNextPage) return
        val nextPage = currentPage + 1
        val category = _selectedCategory.value
        _uiState.value = current.copy(isLoadingMore = true)

        viewModelScope.launch {
            repository.getAnimeNews(category = category, page = nextPage, forceRefresh = false)
                .onSuccess { page ->
                    currentPage = nextPage
                    val latest = _uiState.value as? NewsUiState.Success ?: return@onSuccess
                    val merged = (latest.articles + page.articles).distinctBy { it.url }
                    _uiState.value = latest.copy(
                        articles = merged,
                        hasNextPage = page.hasNextPage,
                        isLoadingMore = false
                    )
                }
                .onFailure {
                    val latest = _uiState.value as? NewsUiState.Success ?: return@onFailure
                    _uiState.value = latest.copy(isLoadingMore = false)
                }
        }
    }

    fun openArticle(article: AnimeNewsArticle) {
        detailJob?.cancel()
        _readerState.value = NewsArticleReaderState(
            selectedArticle = article,
            detail = if (article.contentParagraphs.isNotEmpty()) {
                AnimeNewsDetail(article = article, paragraphs = article.contentParagraphs)
            } else null,
            isLoading = true,
            errorMessage = null
        )

        detailJob = viewModelScope.launch {
            repository.getAnimeNewsDetail(article)
                .onSuccess { detail ->
                    _readerState.value = NewsArticleReaderState(
                        selectedArticle = detail.article,
                        detail = detail,
                        isLoading = false,
                        errorMessage = null
                    )
                }
                .onFailure { err ->
                    _readerState.update { state ->
                        if (state.detail != null) {
                            state.copy(isLoading = false)
                        } else {
                            state.copy(
                                isLoading = false,
                                errorMessage = err.localizedMessage ?: "No se pudo cargar el artículo completo"
                            )
                        }
                    }
                }
        }
    }

    fun closeArticle() {
        detailJob?.cancel()
        _readerState.value = NewsArticleReaderState()
    }

    fun searchAnimeFromArticle(query: String) {
        repository.requestExploreSearch(query)
    }
}
