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
}
