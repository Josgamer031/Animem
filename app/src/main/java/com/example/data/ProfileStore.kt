package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AnimeProvider
import com.example.model.KitsuneJson
import com.example.model.ProfilePinUpdate
import com.example.model.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import java.util.UUID

private val Context.profilesDataStore by preferencesDataStore(name = "kitsune_profiles")

class ProfileStore(private val context: Context) {

    private val profilesKey = stringPreferencesKey("user_profiles_list")
    private val activeProfileIdKey = stringPreferencesKey("active_profile_id")

    private val defaultProfile = UserProfile(
        id = DEFAULT_PROFILE_ID,
        name = "Otaku",
        avatarKey = "kitsune",
        preferredProviderId = AnimeProvider.JKANIME.id,
        createdAtMillis = 0L,
        updatedAtMillis = 0L
    )

    val profilesFlow: Flow<List<UserProfile>> = context.profilesDataStore.data.map { prefs ->
        decodeProfiles(prefs[profilesKey])
    }

    val activeProfileFlow: Flow<UserProfile> = context.profilesDataStore.data.map { prefs ->
        val list = decodeProfiles(prefs[profilesKey])
        val activeId = prefs[activeProfileIdKey]
        list.firstOrNull { it.id == activeId } ?: list.first()
    }

    suspend fun createProfile(
        name: String,
        avatarKey: String,
        preferredProviderId: String = AnimeProvider.JKANIME.id,
        customAvatarPath: String = "",
        pin: String = ""
    ): UserProfile {
        val cleanName = name.trim().take(24).ifBlank { "Perfil" }
        val newId = "p_${UUID.randomUUID().toString().take(8)}"
        val now = System.currentTimeMillis()
        val cleanCustomAvatar = customAvatarPath.trim()
        val pinHash = if (ProfilePinHelper.isValidPin(pin)) {
            ProfilePinHelper.hashPin(newId, pin)
        } else {
            ""
        }
        val newProfile = UserProfile(
            id = newId,
            name = cleanName,
            avatarKey = avatarKey.ifBlank { "kitsune" },
            preferredProviderId = preferredProviderId,
            createdAtMillis = now,
            updatedAtMillis = now,
            customAvatarPath = cleanCustomAvatar,
            pinHash = pinHash
        )
        context.profilesDataStore.edit { prefs ->
            val current = decodeProfiles(prefs[profilesKey])
            val updated = current + newProfile
            prefs[profilesKey] = KitsuneJson.encodeToString(updated)
            prefs[activeProfileIdKey] = newProfile.id
        }
        return newProfile
    }

    suspend fun updateProfile(
        profileId: String,
        name: String,
        avatarKey: String,
        customAvatarPath: String = "",
        pinUpdate: ProfilePinUpdate = ProfilePinUpdate.Keep
    ): UserProfile? {
        val cleanName = name.trim().take(24).ifBlank { "Perfil" }
        val cleanCustomAvatar = customAvatarPath.trim()
        val now = System.currentTimeMillis()
        var updatedProfile: UserProfile? = null
        var replacedAvatarToDelete: String? = null
        context.profilesDataStore.edit { prefs ->
            val current = decodeProfiles(prefs[profilesKey])
            val updated = current.map { profile ->
                if (profile.id == profileId) {
                    if (profile.customAvatarPath.isNotBlank() && profile.customAvatarPath != cleanCustomAvatar) {
                        replacedAvatarToDelete = profile.customAvatarPath
                    }
                    val nextPinHash = when (pinUpdate) {
                        ProfilePinUpdate.Keep -> profile.pinHash
                        ProfilePinUpdate.Clear -> ""
                        is ProfilePinUpdate.Set -> if (ProfilePinHelper.isValidPin(pinUpdate.pin)) {
                            ProfilePinHelper.hashPin(profile.id, pinUpdate.pin)
                        } else {
                            profile.pinHash
                        }
                    }
                    profile.copy(
                        name = cleanName,
                        avatarKey = avatarKey.ifBlank { profile.avatarKey },
                        customAvatarPath = cleanCustomAvatar,
                        pinHash = nextPinHash,
                        updatedAtMillis = now
                    ).also { updatedProfile = it }
                } else {
                    profile
                }
            }
            prefs[profilesKey] = KitsuneJson.encodeToString(updated)
        }
        replacedAvatarToDelete?.let { oldPath ->
            ProfileAvatarStorage.deleteLocalAvatar(context, oldPath)
        }
        return updatedProfile
    }

    suspend fun switchProfile(profileId: String) {
        context.profilesDataStore.edit { prefs ->
            val current = decodeProfiles(prefs[profilesKey])
            if (current.any { it.id == profileId }) {
                prefs[activeProfileIdKey] = profileId
            }
        }
    }

    suspend fun updatePreferredProvider(profileId: String, providerId: String): UserProfile? {
        val now = System.currentTimeMillis()
        var updatedProfile: UserProfile? = null
        context.profilesDataStore.edit { prefs ->
            val current = decodeProfiles(prefs[profilesKey])
            val updated = current.map {
                if (it.id == profileId) {
                    it.copy(
                        preferredProviderId = providerId,
                        updatedAtMillis = now
                    ).also { saved -> updatedProfile = saved }
                } else {
                    it
                }
            }
            prefs[profilesKey] = KitsuneJson.encodeToString(updated)
        }
        return updatedProfile
    }

    suspend fun mergeFromCloud(cloudProfiles: List<UserProfile>) {
        if (cloudProfiles.isEmpty()) return
        context.profilesDataStore.edit { prefs ->
            val current = decodeProfiles(prefs[profilesKey])
            val result = mergeProfiles(current, cloudProfiles)
                .ifEmpty { listOf(defaultProfile) }
            prefs[profilesKey] = KitsuneJson.encodeToString(result)
            val activeId = prefs[activeProfileIdKey]
            if (activeId.isNullOrBlank() || result.none { it.id == activeId }) {
                prefs[activeProfileIdKey] = result.first().id
            }
        }
    }

    suspend fun deleteProfile(profileId: String): Boolean {
        var deleted = false
        var deletedAvatarPath = ""
        context.profilesDataStore.edit { prefs ->
            val current = decodeProfiles(prefs[profilesKey])
            if (current.size <= 1) return@edit
            val target = current.firstOrNull { it.id == profileId }
            val remaining = current.filterNot { it.id == profileId }
            if (remaining.size < current.size) {
                deleted = true
                deletedAvatarPath = target?.customAvatarPath.orEmpty()
                prefs[profilesKey] = KitsuneJson.encodeToString(remaining)
                val activeId = prefs[activeProfileIdKey]
                if (activeId == profileId || remaining.none { it.id == activeId }) {
                    prefs[activeProfileIdKey] = remaining.first().id
                }
            }
        }
        if (deleted && deletedAvatarPath.isNotBlank()) {
            ProfileAvatarStorage.deleteLocalAvatar(context, deletedAvatarPath)
        }
        return deleted
    }

    private fun decodeProfiles(raw: String?): List<UserProfile> {
        if (raw.isNullOrBlank()) return listOf(defaultProfile)
        return try {
            val parsed = KitsuneJson.decodeFromString<List<UserProfile>>(raw)
            parsed.ifEmpty { listOf(defaultProfile) }
        } catch (_: Throwable) {
            listOf(defaultProfile)
        }
    }

    companion object {
        const val DEFAULT_PROFILE_ID = "default"

        fun mergeProfiles(
            localProfiles: List<UserProfile>,
            cloudProfiles: List<UserProfile>
        ): List<UserProfile> {
            val mergedMap = LinkedHashMap<String, UserProfile>()
            cloudProfiles.forEach { profile ->
                val cleanId = profile.id.trim()
                if (cleanId.isNotBlank()) {
                    mergedMap[cleanId] = profile
                }
            }
            localProfiles.forEach { local ->
                val cleanId = local.id.trim()
                if (cleanId.isNotBlank()) {
                    val existing = mergedMap[cleanId]
                    if (existing == null || local.updatedAtMillis > existing.updatedAtMillis) {
                        mergedMap[cleanId] = local
                    } else if (local.customAvatarPath.isNotBlank() && existing.avatarKey == local.avatarKey) {
                        mergedMap[cleanId] = existing.copy(customAvatarPath = local.customAvatarPath)
                    }
                }
            }
            return mergedMap.values.sortedWith(
                compareBy<UserProfile> { it.id != DEFAULT_PROFILE_ID }
                    .thenBy { it.createdAtMillis }
            )
        }
    }
}
