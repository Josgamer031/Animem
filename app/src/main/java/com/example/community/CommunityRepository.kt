package com.example.community

import android.content.Context
import com.example.R
import com.example.data.OperationType
import com.example.data.handleFirestoreError
import com.example.model.AnimeProvider
import com.example.model.CommunityPost
import com.example.model.CommunityReply
import com.example.model.CommunityTopic
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CommunityRepository(context: Context) {

    private val db: FirebaseFirestore =
        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))

    private fun postsCollection() =
        db.collection("community").document("global").collection("posts")

    private fun repliesCollection(postId: String) =
        postsCollection().document(postId).collection("replies")

    fun observePosts(): Flow<List<CommunityPost>> =
        postsCollection()
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(100)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(
                        CommunityPost::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
            }

    fun observeReplies(postId: String): Flow<List<CommunityReply>> =
        repliesCollection(postId)
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limit(100)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(
                        CommunityReply::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
            }

    suspend fun createPost(
        user: FirebaseUser,
        authorAvatarKey: String,
        topic: CommunityTopic,
        content: String,
        spoiler: Boolean = false,
        animeSlug: String = "",
        animeTitle: String = "",
        providerId: String = AnimeProvider.JKANIME.id
    ): Result<Unit> {
        val cleanContent = content.trim()
        if (cleanContent.isEmpty() || cleanContent.length > 800) {
            return Result.failure(
                IllegalArgumentException("La publicación debe tener entre 1 y 800 caracteres.")
            )
        }
        val path = "community/global/posts"
        return try {
            val authorName = user.displayName?.trim()?.takeIf { it.isNotBlank() }?.take(60)
                ?: "Otaku"
            val avatarKey = authorAvatarKey.trim().ifBlank { "kitsune" }.take(32)
            val avatarUrl = user.photoUrl?.toString()?.trim()?.takeIf { it.isNotBlank() }?.take(400)
            val cleanTitle = animeTitle.trim().take(200)
            val cleanSlug = animeSlug.trim().take(160)
            val cleanProvider = AnimeProvider.fromId(providerId).id

            val payload = hashMapOf<String, Any>(
                "userId" to user.uid,
                "authorName" to authorName,
                "authorAvatarKey" to avatarKey,
                "topic" to topic.id,
                "content" to cleanContent,
                "spoiler" to spoiler,
                "likesCount" to 0,
                "likedUserIds" to emptyList<String>(),
                "repliesCount" to 0,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (avatarUrl != null) {
                payload["authorAvatarUrl"] = avatarUrl
            }
            if (cleanTitle.isNotEmpty()) {
                payload["animeTitle"] = cleanTitle
            }
            if (cleanSlug.isNotEmpty()) {
                payload["animeSlug"] = cleanSlug
                payload["providerId"] = cleanProvider
            }

            postsCollection().document().set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.CREATE, path)))
        }
    }

    suspend fun toggleLike(postId: String, userId: String): Result<Unit> {
        val cleanPostId = postId.trim()
        if (cleanPostId.isEmpty() || userId.isBlank()) {
            return Result.failure(IllegalArgumentException("Inicia sesión con Google para dar me gusta."))
        }
        val path = "community/global/posts/$cleanPostId"
        return try {
            val docRef = postsCollection().document(cleanPostId)
            db.runTransaction { transaction ->
                val snapshot = transaction.get(docRef)
                if (!snapshot.exists()) {
                    throw IllegalStateException("La publicación ya no existe.")
                }
                val currentLiked = (snapshot.get("likedUserIds") as? List<*>)
                    ?.mapNotNull { it?.toString() }
                    ?.distinct()
                    .orEmpty()
                val updatedLiked = currentLiked.toMutableList()
                if (userId in updatedLiked) {
                    updatedLiked.remove(userId)
                } else {
                    if (updatedLiked.size >= 200) {
                        throw IllegalStateException("Esta publicación alcanzó el máximo de reacciones.")
                    }
                    updatedLiked.add(userId)
                }
                transaction.update(
                    docRef,
                    mapOf(
                        "likedUserIds" to updatedLiked,
                        "likesCount" to updatedLiked.size,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path)))
        }
    }

    suspend fun createReply(
        postId: String,
        user: FirebaseUser,
        authorAvatarKey: String,
        text: String,
        spoiler: Boolean = false
    ): Result<Unit> {
        val cleanPostId = postId.trim()
        val cleanText = text.trim()
        if (cleanPostId.isEmpty() || cleanText.isEmpty() || cleanText.length > 500) {
            return Result.failure(
                IllegalArgumentException("La respuesta debe tener entre 1 y 500 caracteres.")
            )
        }
        val path = "community/global/posts/$cleanPostId/replies"
        return try {
            val postRef = postsCollection().document(cleanPostId)
            val replyRef = repliesCollection(cleanPostId).document()
            val authorName = user.displayName?.trim()?.takeIf { it.isNotBlank() }?.take(60)
                ?: "Otaku"
            val avatarKey = authorAvatarKey.trim().ifBlank { "kitsune" }.take(32)
            val avatarUrl = user.photoUrl?.toString()?.trim()?.takeIf { it.isNotBlank() }?.take(400)

            val replyPayload = hashMapOf<String, Any>(
                "userId" to user.uid,
                "authorName" to authorName,
                "authorAvatarKey" to avatarKey,
                "postId" to cleanPostId,
                "text" to cleanText,
                "spoiler" to spoiler,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (avatarUrl != null) {
                replyPayload["authorAvatarUrl"] = avatarUrl
            }

            val batch = db.batch()
            batch.set(replyRef, replyPayload)
            batch.update(
                postRef,
                mapOf(
                    "repliesCount" to FieldValue.increment(1),
                    "lastReplyId" to replyRef.id,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.CREATE, path)))
        }
    }

    suspend fun deletePost(postId: String): Result<Unit> {
        val cleanPostId = postId.trim()
        if (cleanPostId.isEmpty()) return Result.success(Unit)
        val path = "community/global/posts/$cleanPostId"
        return try {
            postsCollection().document(cleanPostId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.DELETE, path)))
        }
    }

    suspend fun deleteReply(postId: String, replyId: String): Result<Unit> {
        val cleanPostId = postId.trim()
        val cleanReplyId = replyId.trim()
        if (cleanPostId.isEmpty() || cleanReplyId.isEmpty()) return Result.success(Unit)
        val path = "community/global/posts/$cleanPostId/replies/$cleanReplyId"
        return try {
            repliesCollection(cleanPostId).document(cleanReplyId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.DELETE, path)))
        }
    }
}
