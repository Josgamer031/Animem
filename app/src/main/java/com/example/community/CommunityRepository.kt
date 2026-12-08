package com.example.community

import android.content.Context
import com.example.R
import com.example.data.OperationType
import com.example.data.handleFirestoreError
import com.example.model.AnimeProvider
import com.example.model.AnimeShort
import com.example.model.AnimeShortComment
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

import com.example.data.ProfileAvatarStorage
import com.google.firebase.firestore.IgnoreExtraProperties

@IgnoreExtraProperties
data class PublicCreatorProfile(
    val userId: String = "",
    val displayName: String = "",
    val avatarKey: String = "kitsune",
    val customAvatarData: String = "",
    val bio: String = "",
    val frameId: String = ""
)

class CommunityRepository(context: Context) {

    private val db: FirebaseFirestore =
        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))

    private fun postsCollection() =
        db.collection("community").document("global").collection("posts")

    private fun repliesCollection(postId: String) =
        postsCollection().document(postId).collection("replies")

    private fun creatorsCollection() =
        db.collection("community").document("global").collection("creators")

    fun observeCreatorProfiles(): Flow<Map<String, PublicCreatorProfile>> =
        creatorsCollection()
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(120)
            .snapshots()
            .map { snapshot ->
                val map = HashMap<String, PublicCreatorProfile>(snapshot.documents.size)
                for (doc in snapshot.documents) {
                    val uid = doc.getString("userId")?.trim()?.takeIf { it.isNotBlank() } ?: doc.id
                    val rawAvatar = doc.getString("customAvatarData")?.trim().orEmpty()
                    val safeAvatar = if (ProfileAvatarStorage.isValidCloudAvatarData(rawAvatar)) rawAvatar else ""
                    map[uid] = PublicCreatorProfile(
                        userId = uid,
                        displayName = doc.getString("displayName")?.trim().orEmpty(),
                        avatarKey = doc.getString("avatarKey")?.trim().orEmpty().ifBlank { "kitsune" },
                        customAvatarData = safeAvatar,
                        bio = doc.getString("bio")?.trim().orEmpty(),
                        frameId = doc.getString("frameId")?.trim().orEmpty()
                    )
                }
                map
            }

    suspend fun upsertPublicCreatorProfile(
        user: FirebaseUser,
        displayName: String,
        avatarKey: String,
        customAvatarData: String,
        bio: String,
        frameId: String
    ): Result<Unit> {
        val uid = user.uid.trim()
        if (uid.isEmpty()) return Result.failure(IllegalStateException("Usuario no autenticado."))
        val cleanName = displayName.trim()
            .ifBlank { user.displayName?.trim().orEmpty() }
            .ifBlank { "Otaku" }
            .take(60)
        val cleanAvatarKey = avatarKey.trim().ifBlank { "kitsune" }.take(32)
        val cleanAvatarData = customAvatarData.trim().let {
            if (ProfileAvatarStorage.isValidCloudAvatarData(it)) it else ""
        }
        val cleanBio = bio.trim().take(160)
        val cleanFrameId = frameId.trim().take(32)
        val path = "community/global/creators/$uid"
        return try {
            val payload = hashMapOf<String, Any>(
                "userId" to uid,
                "displayName" to cleanName,
                "avatarKey" to cleanAvatarKey,
                "customAvatarData" to cleanAvatarData,
                "bio" to cleanBio,
                "frameId" to cleanFrameId,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            creatorsCollection().document(uid).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path)))
        }
    }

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
        providerId: String = AnimeProvider.ANIMEGRATIS.id,
        authorNameOverride: String = ""
    ): Result<Unit> {
        val cleanContent = content.trim()
        if (cleanContent.isEmpty() || cleanContent.length > 800) {
            return Result.failure(
                IllegalArgumentException("La publicación debe tener entre 1 y 800 caracteres.")
            )
        }
        val path = "community/global/posts"
        return try {
            val authorName = authorNameOverride.trim().takeIf { it.isNotBlank() }?.take(60)
                ?: user.displayName?.trim()?.takeIf { it.isNotBlank() }?.take(60)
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
        spoiler: Boolean = false,
        authorNameOverride: String = ""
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
            val authorName = authorNameOverride.trim().takeIf { it.isNotBlank() }?.take(60)
                ?: user.displayName?.trim()?.takeIf { it.isNotBlank() }?.take(60)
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

    suspend fun updatePost(
        postId: String,
        topic: CommunityTopic,
        content: String,
        spoiler: Boolean
    ): Result<Unit> {
        val cleanPostId = postId.trim()
        val cleanContent = content.trim()
        if (cleanPostId.isEmpty()) {
            return Result.failure(IllegalArgumentException("Publicación no válida."))
        }
        if (cleanContent.isEmpty() || cleanContent.length > 800) {
            return Result.failure(
                IllegalArgumentException("La publicación debe tener entre 1 y 800 caracteres.")
            )
        }
        val path = "community/global/posts/$cleanPostId"
        return try {
            postsCollection().document(cleanPostId).update(
                mapOf(
                    "topic" to topic.id,
                    "content" to cleanContent,
                    "spoiler" to spoiler,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path)))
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

    // region Shorts (Anime Episode Clips)

    private fun shortsCollection() =
        db.collection("community").document("global").collection("shorts")

    private fun shortCommentsCollection(shortId: String) =
        shortsCollection().document(shortId).collection("comments")

    fun observeShorts(): Flow<List<AnimeShort>> =
        shortsCollection()
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(80)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(
                        AnimeShort::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
            }

    fun observeShortComments(shortId: String): Flow<List<AnimeShortComment>> =
        shortCommentsCollection(shortId)
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limit(100)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(
                        AnimeShortComment::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
            }

    suspend fun createShort(
        user: FirebaseUser,
        authorAvatarKey: String,
        animeSlug: String,
        animeTitle: String,
        coverUrl: String,
        providerId: String,
        episodeNumber: Int,
        episodeUrl: String,
        startPositionMs: Long,
        endPositionMs: Long,
        caption: String,
        synopsis: String = "",
        genres: List<String> = emptyList(),
        seasonLabel: String = "",
        spoiler: Boolean = false,
        authorNameOverride: String = ""
    ): Result<String> {
        val cleanSlug = animeSlug.trim().take(160)
        val cleanTitle = animeTitle.trim().take(200)
        if (cleanSlug.isEmpty() || cleanTitle.isEmpty()) {
            return Result.failure(IllegalArgumentException("Datos del anime incompletos para crear el clip."))
        }
        val cleanEpisode = episodeNumber.coerceIn(1, 5000)
        val cleanStart = startPositionMs.coerceIn(0L, 14_400_000L)
        val cleanEnd = endPositionMs.coerceIn(cleanStart + 3_000L, cleanStart + 60_000L)
        val cleanCaption = caption.trim().take(400)
        val cleanProvider = AnimeProvider.fromId(providerId).id
        val path = "community/global/shorts"
        return try {
            val authorName = authorNameOverride.trim().takeIf { it.isNotBlank() }?.take(60)
                ?: user.displayName?.trim()?.takeIf { it.isNotBlank() }?.take(60)
                ?: "Otaku"
            val avatarKey = authorAvatarKey.trim().ifBlank { "kitsune" }.take(32)
            val avatarUrl = user.photoUrl?.toString()?.trim()?.takeIf { it.isNotBlank() }?.take(400)
            val cleanCover = coverUrl.trim().take(400)
            val cleanEpisodeUrl = episodeUrl.trim().take(400)
            val cleanSynopsis = synopsis.trim().take(600)
            val cleanSeason = seasonLabel.trim().take(60)
            val cleanGenres = genres
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(5)

            val payload = hashMapOf<String, Any>(
                "userId" to user.uid,
                "authorName" to authorName,
                "authorAvatarKey" to avatarKey,
                "animeSlug" to cleanSlug,
                "animeTitle" to cleanTitle,
                "providerId" to cleanProvider,
                "episodeNumber" to cleanEpisode,
                "startPositionMs" to cleanStart,
                "endPositionMs" to cleanEnd,
                "caption" to cleanCaption,
                "spoiler" to spoiler,
                "likesCount" to 0,
                "likedUserIds" to emptyList<String>(),
                "savesCount" to 0,
                "savedUserIds" to emptyList<String>(),
                "commentsCount" to 0,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (avatarUrl != null) payload["authorAvatarUrl"] = avatarUrl
            if (cleanCover.isNotEmpty()) payload["coverUrl"] = cleanCover
            if (cleanEpisodeUrl.isNotEmpty()) payload["episodeUrl"] = cleanEpisodeUrl
            if (cleanSynopsis.isNotEmpty()) payload["synopsis"] = cleanSynopsis
            if (cleanGenres.isNotEmpty()) payload["genres"] = cleanGenres
            if (cleanSeason.isNotEmpty()) payload["seasonLabel"] = cleanSeason

            val docRef = shortsCollection().document()
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.CREATE, path)))
        }
    }

    suspend fun toggleShortLike(shortId: String, userId: String): Result<Unit> {
        val cleanId = shortId.trim()
        if (cleanId.isEmpty() || userId.isBlank()) {
            return Result.failure(IllegalArgumentException("Inicia sesión con Google para dar me gusta."))
        }
        val path = "community/global/shorts/$cleanId"
        return try {
            val docRef = shortsCollection().document(cleanId)
            db.runTransaction { transaction ->
                val snapshot = transaction.get(docRef)
                if (!snapshot.exists()) {
                    throw IllegalStateException("El clip ya no existe.")
                }
                val current = (snapshot.get("likedUserIds") as? List<*>)
                    ?.mapNotNull { it?.toString() }
                    ?.distinct()
                    .orEmpty()
                val updated = current.toMutableList()
                if (userId in updated) {
                    updated.remove(userId)
                } else {
                    if (updated.size >= 200) {
                        throw IllegalStateException("Este clip alcanzó el máximo de me gusta.")
                    }
                    updated.add(userId)
                }
                transaction.update(
                    docRef,
                    mapOf(
                        "likedUserIds" to updated,
                        "likesCount" to updated.size,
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

    suspend fun toggleShortSave(shortId: String, userId: String): Result<Unit> {
        val cleanId = shortId.trim()
        if (cleanId.isEmpty() || userId.isBlank()) {
            return Result.failure(IllegalArgumentException("Inicia sesión con Google para guardar clips."))
        }
        val path = "community/global/shorts/$cleanId"
        return try {
            val docRef = shortsCollection().document(cleanId)
            db.runTransaction { transaction ->
                val snapshot = transaction.get(docRef)
                if (!snapshot.exists()) {
                    throw IllegalStateException("El clip ya no existe.")
                }
                val current = (snapshot.get("savedUserIds") as? List<*>)
                    ?.mapNotNull { it?.toString() }
                    ?.distinct()
                    .orEmpty()
                val updated = current.toMutableList()
                if (userId in updated) {
                    updated.remove(userId)
                } else {
                    if (updated.size >= 200) {
                        throw IllegalStateException("Este clip alcanzó el máximo de guardados.")
                    }
                    updated.add(userId)
                }
                transaction.update(
                    docRef,
                    mapOf(
                        "savedUserIds" to updated,
                        "savesCount" to updated.size,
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

    suspend fun createShortComment(
        shortId: String,
        user: FirebaseUser,
        authorAvatarKey: String,
        text: String,
        spoiler: Boolean = false,
        authorNameOverride: String = ""
    ): Result<Unit> {
        val cleanShortId = shortId.trim()
        val cleanText = text.trim()
        if (cleanShortId.isEmpty() || cleanText.isEmpty() || cleanText.length > 500) {
            return Result.failure(
                IllegalArgumentException("El comentario debe tener entre 1 y 500 caracteres.")
            )
        }
        val path = "community/global/shorts/$cleanShortId/comments"
        return try {
            val shortRef = shortsCollection().document(cleanShortId)
            val commentRef = shortCommentsCollection(cleanShortId).document()
            val authorName = authorNameOverride.trim().takeIf { it.isNotBlank() }?.take(60)
                ?: user.displayName?.trim()?.takeIf { it.isNotBlank() }?.take(60)
                ?: "Otaku"
            val avatarKey = authorAvatarKey.trim().ifBlank { "kitsune" }.take(32)
            val avatarUrl = user.photoUrl?.toString()?.trim()?.takeIf { it.isNotBlank() }?.take(400)

            val payload = hashMapOf<String, Any>(
                "userId" to user.uid,
                "authorName" to authorName,
                "authorAvatarKey" to avatarKey,
                "shortId" to cleanShortId,
                "text" to cleanText,
                "spoiler" to spoiler,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (avatarUrl != null) payload["authorAvatarUrl"] = avatarUrl

            val batch = db.batch()
            batch.set(commentRef, payload)
            batch.update(
                shortRef,
                mapOf(
                    "commentsCount" to FieldValue.increment(1),
                    "lastCommentId" to commentRef.id,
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

    suspend fun updateShort(
        shortId: String,
        caption: String,
        spoiler: Boolean
    ): Result<Unit> {
        val cleanId = shortId.trim()
        if (cleanId.isEmpty()) {
            return Result.failure(IllegalArgumentException("Short no válido."))
        }
        val cleanCaption = caption.trim().take(400)
        val path = "community/global/shorts/$cleanId"
        return try {
            shortsCollection().document(cleanId).update(
                mapOf(
                    "caption" to cleanCaption,
                    "spoiler" to spoiler,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path)))
        }
    }

    suspend fun deleteShort(shortId: String): Result<Unit> {
        val cleanId = shortId.trim()
        if (cleanId.isEmpty()) return Result.success(Unit)
        val path = "community/global/shorts/$cleanId"
        return try {
            shortsCollection().document(cleanId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.DELETE, path)))
        }
    }

    suspend fun deleteShortComment(shortId: String, commentId: String): Result<Unit> {
        val cleanShortId = shortId.trim()
        val cleanCommentId = commentId.trim()
        if (cleanShortId.isEmpty() || cleanCommentId.isEmpty()) return Result.success(Unit)
        val path = "community/global/shorts/$cleanShortId/comments/$cleanCommentId"
        return try {
            shortCommentsCollection(cleanShortId).document(cleanCommentId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.DELETE, path)))
        }
    }

    // endregion
}
