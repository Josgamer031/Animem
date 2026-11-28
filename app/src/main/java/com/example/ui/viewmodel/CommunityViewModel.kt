package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.community.CommunityRepository
import com.example.model.CommunityPost
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CommunityViewModel(
    private val repository: CommunityRepository = CommunityRepository()
) : ViewModel() {

    val posts: StateFlow<List<CommunityPost>> = repository.getPostsFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val currentUser: FirebaseUser?
        get() = Firebase.auth.currentUser

    fun createPost(content: String, animeSlug: String = "", animeTitle: String = "") {
        if (content.isBlank()) return
        viewModelScope.launch {
            repository.createPost(content, animeSlug, animeTitle)
        }
    }

    fun toggleLike(postId: String) {
        viewModelScope.launch {
            repository.toggleLike(postId)
        }
    }

    fun deletePost(postId: String) {
        viewModelScope.launch {
            repository.deletePost(postId)
        }
    }
}
