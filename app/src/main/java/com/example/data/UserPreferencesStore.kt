package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppColorTheme
import com.example.model.KitsuneJson
import com.example.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString

private val Context.userPrefsDataStore by preferencesDataStore(name = "kitsune_user_prefs")

class UserPreferencesStore(private val context: Context) {

    private val autoPlayNextKey = booleanPreferencesKey("auto_play_next")
    private val autoSkipOpeningKey = booleanPreferencesKey("auto_skip_opening")
    private val recentSearchesKey = stringPreferencesKey("recent_searches")
    private val hasCompletedOnboardingKey = booleanPreferencesKey("has_completed_onboarding")
    private val premiereAlertsEnabledKey = booleanPreferencesKey("premiere_alerts_enabled")
    private val notifiedPremiereKeysKey = stringPreferencesKey("notified_premiere_keys")
    private val colorThemeKey = stringPreferencesKey("color_theme")
    private val amoledBlackKey = booleanPreferencesKey("amoled_black")
    private val episodesWatchedForAdsKey = intPreferencesKey("episodes_watched_for_ads")
    private val adCadenceV2MigratedKey = booleanPreferencesKey("ad_cadence_v2_migrated")
    private val isAdFreeKey = booleanPreferencesKey("is_ad_free_purchased")
    private val payPalOrderIdKey = stringPreferencesKey("paypal_order_id")
    private val adFreeOwnerUidKey = stringPreferencesKey("ad_free_owner_uid")
    private val downloadsWifiOnlyKey = booleanPreferencesKey("downloads_wifi_only")
    private val followedPremiereAnimesKey = stringPreferencesKey("followed_premiere_animes")
    private val seenCommunityPostRepliesKey = stringPreferencesKey("seen_community_post_replies")
    private val hasSeenAdFreeWelcomeKey = booleanPreferencesKey("has_seen_ad_free_welcome")
    private val recentSearchesByProfileKey = stringPreferencesKey("recent_searches_by_profile")
    private val appWallpaperUriKey = stringPreferencesKey("app_wallpaper_uri")
    private val appWallpaperDimAlphaKey = floatPreferencesKey("app_wallpaper_dim_alpha")
    private val preferredAudioKey = stringPreferencesKey("preferred_audio")

    val preferencesFlow: Flow<UserPreferences> = context.userPrefsDataStore.data.map { prefs ->
        val rawTheme = prefs[colorThemeKey]
        val parsedTheme = AppColorTheme.entries.firstOrNull { it.name == rawTheme } ?: AppColorTheme.KITSUNE_RED
        UserPreferences(
            autoPlayNext = prefs[autoPlayNextKey] ?: true,
            autoSkipOpening = prefs[autoSkipOpeningKey] ?: false,
            recentSearches = decodeStringList(prefs[recentSearchesKey]),
            hasCompletedOnboarding = prefs[hasCompletedOnboardingKey] ?: false,
            premiereAlertsEnabled = prefs[premiereAlertsEnabledKey] ?: false,
            notifiedPremiereKeys = decodeStringList(prefs[notifiedPremiereKeysKey]),
            colorTheme = parsedTheme,
            amoledBlack = prefs[amoledBlackKey] ?: false,
            episodesWatchedForAds = prefs[episodesWatchedForAdsKey] ?: 0,
            isAdFree = prefs[isAdFreeKey] ?: false,
            payPalOrderId = prefs[payPalOrderIdKey].orEmpty(),
            adFreeOwnerUid = prefs[adFreeOwnerUidKey].orEmpty(),
            downloadsWifiOnly = prefs[downloadsWifiOnlyKey] ?: false,
            hasSeenAdFreeWelcome = prefs[hasSeenAdFreeWelcomeKey] ?: false,
            followedPremiereAnimes = decodeStringList(prefs[followedPremiereAnimesKey]),
            seenCommunityPostReplies = decodeStringIntMap(prefs[seenCommunityPostRepliesKey]),
            recentSearchesByProfile = decodeStringListMap(prefs[recentSearchesByProfileKey]),
            appWallpaperUri = prefs[appWallpaperUriKey].orEmpty(),
            appWallpaperDimAlpha = (prefs[appWallpaperDimAlphaKey] ?: 0.62f).coerceIn(0.20f, 0.90f),
            preferredAudio = prefs[preferredAudioKey]?.takeIf { it in setOf("ask", "sub", "dub") } ?: "ask"
        )
    }

    suspend fun setPreferredAudio(audio: String) {
        val normalized = when (audio.trim().lowercase()) {
            "sub", "subtitulado" -> "sub"
            "dub", "doblado", "latino" -> "dub"
            else -> "ask"
        }
        context.userPrefsDataStore.edit { prefs ->
            prefs[preferredAudioKey] = normalized
        }
    }

    suspend fun setDownloadsWifiOnly(enabled: Boolean) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[downloadsWifiOnlyKey] = enabled
        }
    }

    suspend fun toggleFollowedPremiereAnime(animeKey: String): Boolean {
        var nowFollowed = false
        context.userPrefsDataStore.edit { prefs ->
            val normalized = animeKey.lowercase()
            val current = decodeStringList(prefs[followedPremiereAnimesKey])
            val updated = if (normalized in current) {
                nowFollowed = false
                current.filterNot { it == normalized }
            } else {
                nowFollowed = true
                (listOf(normalized) + current).distinct().take(150)
            }
            prefs[followedPremiereAnimesKey] = KitsuneJson.encodeToString(updated)
        }
        return nowFollowed
    }

    suspend fun markCommunityPostRepliesSeen(postId: String, repliesCount: Int) {
        if (postId.isBlank()) return
        context.userPrefsDataStore.edit { prefs ->
            val current = decodeStringIntMap(prefs[seenCommunityPostRepliesKey]).toMutableMap()
            val prev = current[postId] ?: -1
            if (repliesCount > prev || prev < 0) {
                current[postId] = repliesCount.coerceAtLeast(0)
                val trimmed = if (current.size > 200) {
                    current.entries.toList().takeLast(200).associate { it.toPair() }
                } else {
                    current
                }
                prefs[seenCommunityPostRepliesKey] = KitsuneJson.encodeToString(trimmed)
            }
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean = true) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[hasCompletedOnboardingKey] = completed
        }
    }

    suspend fun setColorTheme(theme: AppColorTheme) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[colorThemeKey] = theme.name
        }
    }

    suspend fun setAmoledBlack(enabled: Boolean) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[amoledBlackKey] = enabled
        }
    }

    suspend fun setAppWallpaper(source: String) {
        val clean = source.trim()
        context.userPrefsDataStore.edit { prefs ->
            if (clean.isBlank()) {
                prefs.remove(appWallpaperUriKey)
            } else {
                prefs[appWallpaperUriKey] = clean
            }
        }
    }

    suspend fun setAppWallpaperDimAlpha(dimAlpha: Float) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[appWallpaperDimAlphaKey] = dimAlpha.coerceIn(0.20f, 0.90f)
        }
    }

    suspend fun setAdFreePurchased(enabled: Boolean) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[isAdFreeKey] = enabled
        }
    }

    suspend fun setAdFreeWelcomeSeen(seen: Boolean = true) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[hasSeenAdFreeWelcomeKey] = seen
        }
    }

    suspend fun setPayPalAdFreeVerified(orderId: String, ownerUid: String = "") {
        val cleanId = orderId.trim()
        val cleanUid = ownerUid.trim()
        context.userPrefsDataStore.edit { prefs ->
            prefs[isAdFreeKey] = true
            if (cleanId.isNotBlank()) {
                prefs[payPalOrderIdKey] = cleanId
            }
            if (cleanUid.isNotBlank()) {
                prefs[adFreeOwnerUidKey] = cleanUid
            }
        }
    }

    suspend fun clearAdFreeEntitlement() {
        context.userPrefsDataStore.edit { prefs ->
            prefs[isAdFreeKey] = false
            prefs.remove(payPalOrderIdKey)
            prefs.remove(adFreeOwnerUidKey)
        }
    }

    suspend fun resetEpisodesWatchedForAdsToFirst(): Int {
        context.userPrefsDataStore.edit { prefs ->
            prefs[adCadenceV2MigratedKey] = true
            prefs[episodesWatchedForAdsKey] = 1
        }
        return 1
    }

    suspend fun incrementEpisodesWatchedForAds(): Int {
        var newCount = 0
        context.userPrefsDataStore.edit { prefs ->
            val migrated = prefs[adCadenceV2MigratedKey] ?: false
            if (!migrated) {
                prefs[adCadenceV2MigratedKey] = true
                newCount = 1
            } else {
                newCount = (prefs[episodesWatchedForAdsKey] ?: 0) + 1
            }
            prefs[episodesWatchedForAdsKey] = newCount
        }
        return newCount
    }

    suspend fun setPremiereAlertsEnabled(enabled: Boolean) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[premiereAlertsEnabledKey] = enabled
        }
    }

    suspend fun recordNotifiedPremiereKeys(newKeys: List<String>) {
        if (newKeys.isEmpty()) return
        context.userPrefsDataStore.edit { prefs ->
            val current = decodeStringList(prefs[notifiedPremiereKeysKey])
            val merged = (newKeys + current).distinct().take(100)
            prefs[notifiedPremiereKeysKey] = KitsuneJson.encodeToString(merged)
        }
    }

    suspend fun setAutoPlayNext(enabled: Boolean) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[autoPlayNextKey] = enabled
        }
    }

    suspend fun setAutoSkipOpening(enabled: Boolean) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[autoSkipOpeningKey] = enabled
        }
    }

    suspend fun recordSearchQuery(
        rawQuery: String,
        profileId: String = ProfileStore.DEFAULT_PROFILE_ID
    ) {
        val cleaned = rawQuery.trim()
        if (cleaned.length < 2) return
        val cleanProfileId = profileId.trim().ifBlank { ProfileStore.DEFAULT_PROFILE_ID }
        context.userPrefsDataStore.edit { prefs ->
            val currentMap = decodeStringListMap(prefs[recentSearchesByProfileKey]).toMutableMap()
            val current = currentMap[cleanProfileId]
                ?: if (cleanProfileId == ProfileStore.DEFAULT_PROFILE_ID) {
                    decodeStringList(prefs[recentSearchesKey])
                } else {
                    emptyList()
                }
            val updated = (listOf(cleaned) + current.filterNot {
                it.equals(cleaned, ignoreCase = true)
            }).take(8)
            currentMap[cleanProfileId] = updated
            prefs[recentSearchesByProfileKey] = KitsuneJson.encodeToString(currentMap)
            if (cleanProfileId == ProfileStore.DEFAULT_PROFILE_ID) {
                prefs[recentSearchesKey] = KitsuneJson.encodeToString(updated)
            }
        }
    }

    suspend fun removeSearchQuery(
        query: String,
        profileId: String = ProfileStore.DEFAULT_PROFILE_ID
    ) {
        val cleanProfileId = profileId.trim().ifBlank { ProfileStore.DEFAULT_PROFILE_ID }
        context.userPrefsDataStore.edit { prefs ->
            val currentMap = decodeStringListMap(prefs[recentSearchesByProfileKey]).toMutableMap()
            val current = currentMap[cleanProfileId]
                ?: if (cleanProfileId == ProfileStore.DEFAULT_PROFILE_ID) {
                    decodeStringList(prefs[recentSearchesKey])
                } else {
                    emptyList()
                }
            val updated = current.filterNot { it.equals(query, ignoreCase = true) }
            currentMap[cleanProfileId] = updated
            prefs[recentSearchesByProfileKey] = KitsuneJson.encodeToString(currentMap)
            if (cleanProfileId == ProfileStore.DEFAULT_PROFILE_ID) {
                if (updated.isEmpty()) prefs.remove(recentSearchesKey)
                else prefs[recentSearchesKey] = KitsuneJson.encodeToString(updated)
            }
        }
    }

    suspend fun clearSearchQueries(
        profileId: String = ProfileStore.DEFAULT_PROFILE_ID
    ) {
        val cleanProfileId = profileId.trim().ifBlank { ProfileStore.DEFAULT_PROFILE_ID }
        context.userPrefsDataStore.edit { prefs ->
            val currentMap = decodeStringListMap(prefs[recentSearchesByProfileKey]).toMutableMap()
            currentMap.remove(cleanProfileId)
            prefs[recentSearchesByProfileKey] = KitsuneJson.encodeToString(currentMap)
            if (cleanProfileId == ProfileStore.DEFAULT_PROFILE_ID) {
                prefs.remove(recentSearchesKey)
            }
        }
    }

    suspend fun clearProfileSearchQueries(profileId: String) {
        clearSearchQueries(profileId)
    }

    private fun decodeStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            KitsuneJson.decodeFromString<List<String>>(raw)
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun decodeStringListMap(raw: String?): Map<String, List<String>> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            KitsuneJson.decodeFromString<Map<String, List<String>>>(raw)
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    private fun decodeStringIntMap(raw: String?): Map<String, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            KitsuneJson.decodeFromString<Map<String, Int>>(raw)
        } catch (_: Throwable) {
            emptyMap()
        }
    }
}
