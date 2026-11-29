package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.CustomAnimeCollection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.collectionsDataStore by preferencesDataStore(name = "kitsune_custom_collections")

class CustomCollectionsStore(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val collectionsKey = stringPreferencesKey("custom_anime_collections")

    val collectionsFlow: Flow<List<CustomAnimeCollection>> = context.collectionsDataStore.data.map { prefs ->
        decode(prefs[collectionsKey]).sortedByDescending { it.createdAtMillis }
    }

    suspend fun createCollection(profileId: String, rawName: String): CustomAnimeCollection? {
        val cleaned = rawName.trim()
        if (cleaned.isBlank()) return null
        var created: CustomAnimeCollection? = null
        context.collectionsDataStore.edit { prefs ->
            val current = decode(prefs[collectionsKey])
            val existing = current.firstOrNull {
                it.profileId == profileId && it.name.equals(cleaned, ignoreCase = true)
            }
            if (existing != null) {
                created = existing
                return@edit
            }
            val item = CustomAnimeCollection(
                id = UUID.randomUUID().toString(),
                name = cleaned.take(36),
                profileId = profileId,
                animeKeys = emptyList(),
                createdAtMillis = System.currentTimeMillis()
            )
            created = item
            prefs[collectionsKey] = json.encodeToString(listOf(item) + current)
        }
        return created
    }

    suspend fun deleteCollection(collectionId: String) {
        context.collectionsDataStore.edit { prefs ->
            val current = decode(prefs[collectionsKey]).filterNot { it.id == collectionId }
            prefs[collectionsKey] = json.encodeToString(current)
        }
    }

    suspend fun toggleAnimeInCollection(collectionId: String, animeKey: String): Boolean {
        val normalizedKey = animeKey.lowercase()
        var nowInCollection = false
        context.collectionsDataStore.edit { prefs ->
            val current = decode(prefs[collectionsKey])
            val updated = current.map { col ->
                if (col.id != collectionId) {
                    col
                } else if (normalizedKey in col.animeKeys) {
                    nowInCollection = false
                    col.copy(animeKeys = col.animeKeys.filterNot { it == normalizedKey })
                } else {
                    nowInCollection = true
                    col.copy(animeKeys = (listOf(normalizedKey) + col.animeKeys).distinct())
                }
            }
            prefs[collectionsKey] = json.encodeToString(updated)
        }
        return nowInCollection
    }

    suspend fun clearProfile(profileId: String) {
        context.collectionsDataStore.edit { prefs ->
            val remaining = decode(prefs[collectionsKey]).filterNot { it.profileId == profileId }
            prefs[collectionsKey] = json.encodeToString(remaining)
        }
    }

    private fun decode(raw: String?): List<CustomAnimeCollection> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString<List<CustomAnimeCollection>>(raw)
        } catch (_: Throwable) {
            emptyList()
        }
    }
}
