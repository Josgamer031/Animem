package com.example.downloads

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.DownloadStatus
import com.example.model.OfflineEpisodeDownload
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.downloadsDataStore by preferencesDataStore(name = "kitsune_offline_downloads")

class EpisodeDownloadStore(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val downloadsKey = stringPreferencesKey("offline_episodes_json")

    val downloadsFlow: Flow<List<OfflineEpisodeDownload>> =
        context.downloadsDataStore.data.map { prefs ->
            decodeList(prefs[downloadsKey]).sortedByDescending { it.updatedAtMillis }
        }

    suspend fun getAllSnapshot(): List<OfflineEpisodeDownload> =
        downloadsFlow.firstOrNull().orEmpty()

    suspend fun getById(id: String): OfflineEpisodeDownload? =
        getAllSnapshot().firstOrNull { it.id == id }

    suspend fun upsert(entry: OfflineEpisodeDownload) {
        context.downloadsDataStore.edit { prefs ->
            val current = decodeList(prefs[downloadsKey]).toMutableList()
            val idx = current.indexOfFirst { it.id == entry.id }
            val updated = entry.copy(updatedAtMillis = System.currentTimeMillis())
            if (idx >= 0) {
                current[idx] = updated
            } else {
                current.add(0, updated)
            }
            prefs[downloadsKey] = json.encodeToString(current)
        }
    }

    suspend fun updateProgress(
        id: String,
        status: DownloadStatus,
        progressPercent: Int? = null,
        downloadedBytes: Long? = null,
        totalBytes: Long? = null,
        errorMessage: String? = null
    ) {
        context.downloadsDataStore.edit { prefs ->
            val current = decodeList(prefs[downloadsKey]).toMutableList()
            val idx = current.indexOfFirst { it.id == id }
            if (idx >= 0) {
                val prev = current[idx]
                current[idx] = prev.copy(
                    status = status,
                    progressPercent = (progressPercent ?: prev.progressPercent).coerceIn(0, 100),
                    downloadedBytes = downloadedBytes ?: prev.downloadedBytes,
                    totalBytes = totalBytes ?: prev.totalBytes,
                    errorMessage = errorMessage,
                    updatedAtMillis = if (status == DownloadStatus.COMPLETED || status == DownloadStatus.FAILED) {
                        System.currentTimeMillis()
                    } else {
                        prev.updatedAtMillis
                    }
                )
                prefs[downloadsKey] = json.encodeToString(current)
            }
        }
    }

    suspend fun remove(id: String) {
        context.downloadsDataStore.edit { prefs ->
            val current = decodeList(prefs[downloadsKey])
                .filterNot { it.id == id }
            prefs[downloadsKey] = json.encodeToString(current)
        }
    }

    suspend fun clearAll() {
        context.downloadsDataStore.edit { prefs ->
            prefs.remove(downloadsKey)
        }
    }

    private fun decodeList(raw: String?): List<OfflineEpisodeDownload> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString<List<OfflineEpisodeDownload>>(raw)
        } catch (_: Throwable) {
            emptyList()
        }
    }
}
