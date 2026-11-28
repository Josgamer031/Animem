package com.example.community

import com.example.model.CommunityPost
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class CommunityRepository {
    private val firestore = Firebase.firestore
    private val postsCollection = firestore.collection("kitsune_community_posts")

    fun getPostsFlow(): Flow<List<CommunityPost>> = callbackFlow {
        val subscription = postsCollection
            .orderBy("createdAtMillis", Query.Direction.DESCENDING)
            .limit(100)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    runCatching {
                        CommunityPost(
                            id = doc.id,
                            userId = doc.getString("userId").orEmpty(),
                            userName = doc.getString("userName").orEmpty().ifBlank { "Otaku" },
                            userEmail = doc.getString("userEmail").orEmpty(),
                            userAvatarKey = doc.getString("userAvatarKey").orEmpty().ifBlank { "kitsune" },
                            content = doc.getString("content").orEmpty(),
                            animeSlug = doc.getString("animeSlug").orEmpty(),
                            animeTitle = doc.getString("animeTitle").orEmpty(),
                            likesCount = (doc.getLong("likesCount") ?: 0L).toInt(),
                            likedUserIds = (doc.get("likedUserIds") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList(),
                            createdAtMillis = doc.getLong("createdAtMillis") ?: System.currentTimeMillis()
                        )
                    }.getOrNull()
                }.orEmpty()
                trySend(list)
            }
        awaitClose { subscription.remove() }
    }

    suspend fun createPost(
        content: String,
        animeSlug: String = "",
        animeTitle: String = ""
    ): Result<Unit> = runCatching {
        val user = Firebase.auth.currentUser
        val userId = user?.uid ?: "anon_${System.currentTimeMillis()}"
        val userName = user?.displayName ?: user?.email?.substringBefore("@") ?: "Otaku Fans"
        val userEmail = user?.email.orEmpty()
        val userAvatarKey = "kitsune"

        val docRef = postsCollection.document()
        val post = CommunityPost(
            id = docRef.id,
            userId = userId,
            userName = userName,
            userEmail = userEmail,
            userAvatarKey = userAvatarKey,
            content = content.trim(),
            animeSlug = animeSlug.trim(),
            animeTitle = animeTitle.trim(),
            likesCount = 0,
            likedUserIds = emptyList(),
            createdAtMillis = System.currentTimeMillis()
        )
        docRef.set(post).await()
    }

    suspend fun toggleLike(postId: String): Result<Unit> = runCatching {
        val user = Firebase.auth.currentUser
        val userId = user?.uid ?: return@runCatching
        val docRef = postsCollection.document(postId)
        firestore.runTransaction { transaction ->
            val snapshot = transaction.get(docRef)
            if (!snapshot.exists()) return@runTransaction
            val likedUserIds = (snapshot.get("likedUserIds") as? List<*>)?.mapNotNull { it?.toString() } ?: mutableListOf()
            val currentLikes = (snapshot.getLong("likesCount") ?: 0L).toInt()

            val newLikedUsers = likedUserIds.toMutableList()
            val newLikes: Int
            if (userId in newLikedUsers) {
                newLikedUsers.remove(userId)
                newLikes = (currentLikes - 1).coerceAtLeast(0)
            } else {
                newLikedUsers.add(userId)
                newLikes = currentLikes + 1
            }
            transaction.update(docRef, mapOf(
                "likedUserIds" to newLikedUsers,
                "likesCount" to newLikes
            ))
        }.await()
    }

    suspend fun deletePost(postId: String): Result<Unit> = runCatching {
        postsCollection.document(postId).delete().await()
    }
}
