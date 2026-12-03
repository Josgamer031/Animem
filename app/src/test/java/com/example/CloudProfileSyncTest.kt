package com.example

import com.example.data.CloudProfileDoc
import com.example.data.ProfileStore
import com.example.model.AnimeProvider
import com.example.model.KitsuneJson
import com.example.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CloudProfileSyncTest {

    @Test
    fun `legacy UserProfile json without updatedAtMillis decodes cleanly`() {
        val legacyJson = """[{"id":"default","name":"Otaku","avatarKey":"kitsune","preferredProviderId":"jkanime","createdAtMillis":1700000000000}]"""
        val decoded = KitsuneJson.decodeFromString<List<UserProfile>>(legacyJson)
        assertEquals(1, decoded.size)
        assertEquals("default", decoded.first().id)
        assertEquals(1700000000000L, decoded.first().createdAtMillis)
        assertEquals(1700000000000L, decoded.first().updatedAtMillis)
    }

    @Test
    fun `CloudProfileDoc converts valid doc and normalizes unknown provider`() {
        val valid = CloudProfileDoc(
            id = "p_12345678",
            userId = "uid_1",
            profileId = "p_12345678",
            name = "  Sakura  ",
            avatarKey = "mage",
            preferredProviderId = "latanime",
            createdAtMillis = 1000L,
            updatedAtMillis = 2000L
        ).toDomain()
        assertNotNull(valid)
        assertEquals("p_12345678", valid!!.id)
        assertEquals("Sakura", valid.name)
        assertEquals("mage", valid.avatarKey)
        assertEquals(AnimeProvider.LATANIME.id, valid.preferredProviderId)
        assertEquals(1000L, valid.createdAtMillis)
        assertEquals(2000L, valid.updatedAtMillis)

        val fallbackProvider = CloudProfileDoc(
            id = "default",
            userId = "uid_1",
            profileId = "default",
            name = "Otaku",
            avatarKey = "",
            preferredProviderId = "unknown",
            createdAtMillis = 500L,
            updatedAtMillis = 100L
        ).toDomain()
        assertNotNull(fallbackProvider)
        assertEquals(AnimeProvider.JKANIME.id, fallbackProvider!!.preferredProviderId)
        assertEquals("kitsune", fallbackProvider.avatarKey)
        assertEquals(500L, fallbackProvider.updatedAtMillis)

        val blankName = CloudProfileDoc(id = "p_1", profileId = "p_1", name = "   ").toDomain()
        assertNull(blankName)
    }

    @Test
    fun `mergeProfiles keeps newer edits across cloud and local and puts default first`() {
        val localDefaultUntouched = UserProfile(
            id = ProfileStore.DEFAULT_PROFILE_ID,
            name = "Otaku",
            avatarKey = "kitsune",
            createdAtMillis = 0L,
            updatedAtMillis = 0L
        )
        val cloudDefaultCustomized = UserProfile(
            id = ProfileStore.DEFAULT_PROFILE_ID,
            name = "KitsunePro",
            avatarKey = "samurai",
            createdAtMillis = 1000L,
            updatedAtMillis = 5000L
        )
        val localNewCustom = UserProfile(
            id = "p_local1",
            name = "Kenji",
            avatarKey = "shinobi",
            createdAtMillis = 6000L,
            updatedAtMillis = 6000L
        )
        val cloudCustomOlder = UserProfile(
            id = "p_shared1",
            name = "Neko Old",
            avatarKey = "neko",
            createdAtMillis = 2000L,
            updatedAtMillis = 2500L
        )
        val localCustomNewer = UserProfile(
            id = "p_shared1",
            name = "Neko New",
            avatarKey = "mecha",
            createdAtMillis = 2000L,
            updatedAtMillis = 7000L
        )

        val merged = ProfileStore.mergeProfiles(
            localProfiles = listOf(localDefaultUntouched, localNewCustom, localCustomNewer),
            cloudProfiles = listOf(cloudDefaultCustomized, cloudCustomOlder)
        )

        assertEquals(3, merged.size)
        assertEquals("default", merged[0].id)
        assertEquals("KitsunePro", merged[0].name)
        assertEquals("p_shared1", merged[1].id)
        assertEquals("Neko New", merged[1].name)
        assertEquals("mecha", merged[1].avatarKey)
        assertEquals("p_local1", merged[2].id)
    }

    @Test
    fun `ProfilePinHelper hashes and verifies 4-digit PINs safely`() {
        val hash = com.example.data.ProfilePinHelper.hashPin("p_1234", "2580")
        assertEquals(64, hash.length)
        org.junit.Assert.assertTrue(com.example.data.ProfilePinHelper.isValidPinHash(hash))
        org.junit.Assert.assertFalse(com.example.data.ProfilePinHelper.isValidPin("123"))
        org.junit.Assert.assertFalse(com.example.data.ProfilePinHelper.isValidPin("12ab"))

        val profile = UserProfile(
            id = "p_1234",
            name = "Kenji",
            avatarKey = "shinobi",
            pinHash = hash
        )
        org.junit.Assert.assertTrue(profile.hasPin)
        org.junit.Assert.assertTrue(com.example.data.ProfilePinHelper.verifyPin(profile, "2580"))
        org.junit.Assert.assertFalse(com.example.data.ProfilePinHelper.verifyPin(profile, "0000"))

        val samePinOtherProfile = UserProfile(
            id = "p_9999",
            name = "Sakura",
            avatarKey = "mage",
            pinHash = com.example.data.ProfilePinHelper.hashPin("p_9999", "2580")
        )
        org.junit.Assert.assertNotEquals(profile.pinHash, samePinOtherProfile.pinHash)
    }

    @Test
    fun `CloudProfileDoc validates pinHash and mergeProfiles preserves local customAvatarPath`() {
        val validHash = com.example.data.ProfilePinHelper.hashPin("p_abc", "4321")
        val withValidPin = CloudProfileDoc(
            id = "p_abc",
            userId = "u_1",
            profileId = "p_abc",
            name = "Aoi",
            avatarKey = "neko",
            pinHash = validHash,
            createdAtMillis = 100L,
            updatedAtMillis = 5000L
        ).toDomain()
        assertNotNull(withValidPin)
        assertEquals(validHash, withValidPin!!.pinHash)

        val withCorruptPin = CloudProfileDoc(
            id = "p_abc",
            userId = "u_1",
            profileId = "p_abc",
            name = "Aoi",
            avatarKey = "neko",
            pinHash = "not-a-sha256-hash",
            createdAtMillis = 100L,
            updatedAtMillis = 5000L
        ).toDomain()
        assertNotNull(withCorruptPin)
        assertEquals("", withCorruptPin!!.pinHash)

        val local = UserProfile(
            id = "p_abc",
            name = "Aoi",
            avatarKey = "neko",
            customAvatarPath = "/data/user/0/app/files/profile_avatars/p_abc_1.jpg",
            createdAtMillis = 100L,
            updatedAtMillis = 2000L
        )
        val merged = ProfileStore.mergeProfiles(
            localProfiles = listOf(local),
            cloudProfiles = listOf(withValidPin)
        )
        assertEquals(1, merged.size)
        assertEquals(validHash, merged[0].pinHash)
        assertEquals(local.customAvatarPath, merged[0].customAvatarPath)
    }

    @Test
    fun `CloudProfileDoc validates customAvatarData and mergeProfiles keeps or refreshes avatars`() {
        val sampleBase64 = "AQIDBAUGBwg="
        val validCloud = CloudProfileDoc(
            id = "p_img1",
            userId = "u_1",
            profileId = "p_img1",
            name = "Mikasa",
            avatarKey = "kitsune",
            customAvatarData = sampleBase64,
            createdAtMillis = 100L,
            updatedAtMillis = 5000L
        ).toDomain()
        assertNotNull(validCloud)
        assertEquals(sampleBase64, validCloud!!.customAvatarData)
        org.junit.Assert.assertTrue(validCloud.hasCustomAvatar)

        val invalidCloud = CloudProfileDoc(
            id = "p_img1",
            userId = "u_1",
            profileId = "p_img1",
            name = "Mikasa",
            avatarKey = "kitsune",
            customAvatarData = "invalid spaces !@#",
            createdAtMillis = 100L,
            updatedAtMillis = 5000L
        ).toDomain()
        assertNotNull(invalidCloud)
        assertEquals("", invalidCloud!!.customAvatarData)

        val olderLocalWithOldPhoto = UserProfile(
            id = "p_img1",
            name = "Mikasa",
            avatarKey = "kitsune",
            customAvatarPath = "/local/old.jpg",
            customAvatarData = "OLD_BASE64",
            createdAtMillis = 100L,
            updatedAtMillis = 2000L
        )
        val mergedNewCloudPhoto = ProfileStore.mergeProfiles(
            localProfiles = listOf(olderLocalWithOldPhoto),
            cloudProfiles = listOf(validCloud)
        )
        assertEquals(sampleBase64, mergedNewCloudPhoto[0].customAvatarData)
        assertEquals("", mergedNewCloudPhoto[0].customAvatarPath)
    }
}
