package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.FavoriteAnime
import com.example.model.KitsuneJson
import com.example.model.WatchStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString

private val Context.favoritesDataStore by preferencesDataStore(name = "kitsune_favorites")

class FavoritesStore(private val context: Context) {

    private val favoritesKey = stringPreferencesKey("favorite_animes")

    val favoritesFlow: Flow<List<FavoriteAnime>> = context.favoritesDataStore.data.map { prefs ->
        decode(prefs[favoritesKey]).sortedByDescending { it.addedAtMillis }
    }

    suspend fun toggleFavorite(entry: FavoriteAnime): Boolean {
        var isNowFavorite = false
        context.favoritesDataStore.edit { prefs ->
            val current = decode(prefs[favoritesKey])
            val exists = current.any {
                it.profileId == entry.profileId &&
                    it.providerId == entry.providerId &&
                    it.animeSlug == entry.animeSlug
            }
            val updated = if (exists) {
                isNowFavorite = false
                current.filterNot {
                    it.profileId == entry.profileId &&
                        it.providerId == entry.providerId &&
                        it.animeSlug == entry.animeSlug
                }
            } else {
                isNowFavorite = true
                listOf(entry.copy(addedAtMillis = System.currentTimeMillis())) + current
            }
            prefs[favoritesKey] = KitsuneJson.encodeToString(updated)
        }
        return isNowFavorite
    }

    suspend fun updateWatchStatus(
        profileId: String,
        providerId: String,
        animeSlug: String,
        status: WatchStatus
    ) {
        context.favoritesDataStore.edit { prefs ->
            val current = decode(prefs[favoritesKey])
            val updated = current.map { item ->
                if (item.profileId == profileId &&
                    item.providerId == providerId &&
                    item.animeSlug == animeSlug
                ) {
                    item.copy(watchStatus = status)
                } else {
                    item
                }
            }
            prefs[favoritesKey] = KitsuneJson.encodeToString(updated)
        }
    }

    suspend fun upsertFavorite(entry: FavoriteAnime) {
        context.favoritesDataStore.edit { prefs ->
            val current = decode(prefs[favoritesKey])
            val exists = current.any {
                it.profileId == entry.profileId &&
                    it.providerId == entry.providerId &&
                    it.animeSlug == entry.animeSlug
            }
            val updated = if (exists) {
                current.map { item ->
                    if (item.profileId == entry.profileId &&
                        item.providerId == entry.providerId &&
                        item.animeSlug == entry.animeSlug
                    ) {
                        item.copy(
                            animeTitle = entry.animeTitle.ifBlank { item.animeTitle },
                            coverUrl = entry.coverUrl.ifBlank { item.coverUrl },
                            totalEpisodesText = entry.totalEpisodesText.ifBlank { item.totalEpisodesText },
                            watchStatus = entry.watchStatus,
                            genres = entry.genres.ifEmpty { item.genres }
                        )
                    } else {
                        item
                    }
                }
            } else {
                listOf(entry.copy(addedAtMillis = System.currentTimeMillis())) + current
            }
            prefs[favoritesKey] = KitsuneJson.encodeToString(updated)
        }
    }

    suspend fun removeFavorite(profileId: String, providerId: String, animeSlug: String) {
        context.favoritesDataStore.edit { prefs ->
            val current = decode(prefs[favoritesKey])
            val updated = current.filterNot {
                it.profileId == profileId &&
                    it.providerId == providerId &&
                    it.animeSlug == animeSlug
            }
            prefs[favoritesKey] = KitsuneJson.encodeToString(updated)
        }
    }

    suspend fun mergeFromCloud(cloudEntries: List<FavoriteAnime>) {
        if (cloudEntries.isEmpty()) return
        context.favoritesDataStore.edit { prefs ->
            val current = decode(prefs[favoritesKey])
            val mergedMap = LinkedHashMap<String, FavoriteAnime>()
            (current + cloudEntries).forEach { item ->
                val key = "${item.profileId}|${item.providerId}|${item.animeSlug}"
                val prev = mergedMap[key]
                if (prev == null || item.addedAtMillis >= prev.addedAtMillis) {
                    mergedMap[key] = item
                }
            }
            prefs[favoritesKey] = KitsuneJson.encodeToString(
                mergedMap.values.sortedByDescending { it.addedAtMillis }
            )
        }
    }

    suspend fun clearProfile(profileId: String) {
        context.favoritesDataStore.edit { prefs ->
            val current = decode(prefs[favoritesKey])
            val remaining = current.filterNot { it.profileId == profileId }
            prefs[favoritesKey] = KitsuneJson.encodeToString(remaining)
        }
    }

    private fun decode(raw: String?): List<FavoriteAnime> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            KitsuneJson.decodeFromString<List<FavoriteAnime>>(raw)
        } catch (_: Throwable) {
            emptyList()
        }
    }
}
