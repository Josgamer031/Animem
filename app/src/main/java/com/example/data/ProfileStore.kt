package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AnimeProvider
import com.example.model.KitsuneJson
import com.example.model.ProfilePinUpdate
import com.example.model.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.io.File
import java.util.UUID

private val Context.profilesDataStore by preferencesDataStore(name = "kitsune_profiles")

class ProfileStore(private val context: Context) {

    private val profilesKey = stringPreferencesKey("user_profiles_list")
    private val activeProfileIdKey = stringPreferencesKey("active_profile_id")

    private val defaultProfile = UserProfile(
        id = DEFAULT_PROFILE_ID,
        name = "Otaku",
        avatarKey = "kitsune",
        preferredProviderId = AnimeProvider.ANIMEGRATIS.id,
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
        preferredProviderId: String = AnimeProvider.ANIMEGRATIS.id,
        customAvatarPath: String = "",
        pin: String = ""
    ): UserProfile {
        val cleanName = name.trim().take(24).ifBlank { "Perfil" }
        val newId = "p_${UUID.randomUUID().toString().take(8)}"
        val now = System.currentTimeMillis()
        val cleanCustomAvatar = customAvatarPath.trim()
        val encodedAvatarData = if (cleanCustomAvatar.isNotBlank()) {
            withContext(Dispatchers.IO) {
                ProfileAvatarStorage.encodeExistingAvatarToCloudData(cleanCustomAvatar)
            }
        } else {
            ""
        }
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
            pinHash = pinHash,
            customAvatarData = encodedAvatarData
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
        val existingProfile = profilesFlow.firstOrNull()?.firstOrNull { it.id == profileId }
        val encodedAvatarData = when {
            cleanCustomAvatar.isBlank() -> ""
            existingProfile != null &&
                existingProfile.customAvatarPath == cleanCustomAvatar &&
                existingProfile.customAvatarData.isNotBlank() -> existingProfile.customAvatarData
            else -> withContext(Dispatchers.IO) {
                ProfileAvatarStorage.encodeExistingAvatarToCloudData(cleanCustomAvatar)
            }
        }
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
                        customAvatarData = encodedAvatarData,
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

    suspend fun backfillMissingCloudAvatars(): List<UserProfile> {
        val current = profilesFlow.firstOrNull().orEmpty()
        if (current.none { it.customAvatarPath.isNotBlank() && it.customAvatarData.isBlank() }) {
            return current
        }
        val encodedById = withContext(Dispatchers.IO) {
            buildMap {
                current.forEach { profile ->
                    if (profile.customAvatarPath.isNotBlank() && profile.customAvatarData.isBlank()) {
                        val encoded = ProfileAvatarStorage.encodeExistingAvatarToCloudData(profile.customAvatarPath)
                        if (encoded.isNotBlank()) {
                            put(profile.id, encoded)
                        }
                    }
                }
            }
        }
        if (encodedById.isEmpty()) return current
        var result: List<UserProfile> = current
        context.profilesDataStore.edit { prefs ->
            val latest = decodeProfiles(prefs[profilesKey])
            val updated = latest.map { profile ->
                val encoded = encodedById[profile.id]
                if (!encoded.isNullOrBlank() && profile.customAvatarData.isBlank()) {
                    profile.copy(customAvatarData = encoded)
                } else {
                    profile
                }
            }
            prefs[profilesKey] = KitsuneJson.encodeToString(updated)
            result = updated
        }
        return result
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
        val restoredFiles = withContext(Dispatchers.IO) {
            buildMap {
                cloudProfiles.forEach { profile ->
                    if (profile.customAvatarData.isNotBlank()) {
                        val path = ProfileAvatarStorage.materializeCloudAvatar(
                            context = context,
                            profileId = profile.id,
                            cloudData = profile.customAvatarData
                        )
                        if (path.isNotBlank()) {
                            put(profile.id, path)
                        }
                    }
                }
            }
        }
        context.profilesDataStore.edit { prefs ->
            val current = decodeProfiles(prefs[profilesKey])
            val result = mergeProfiles(current, cloudProfiles)
                .map { profile ->
                    if (profile.customAvatarData.isNotBlank()) {
                        val existingFile = profile.customAvatarPath.takeIf { it.isNotBlank() }?.let(::File)
                        val restoredPath = restoredFiles[profile.id]
                        if ((existingFile == null || !existingFile.exists() || !existingFile.isFile) &&
                            !restoredPath.isNullOrBlank()
                        ) {
                            profile.copy(customAvatarPath = restoredPath)
                        } else {
                            profile
                        }
                    } else {
                        profile
                    }
                }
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
                    } else if (
                        local.customAvatarPath.isNotBlank() &&
                        existing.avatarKey == local.avatarKey &&
                        (existing.customAvatarData.isBlank() || existing.customAvatarData == local.customAvatarData)
                    ) {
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
