package com.example.notifications

import android.content.Intent
import android.net.Uri
import com.example.model.AnimeProvider
import com.example.model.LaunchDeepLink

object DeepLinkIntentHelper {
    private const val EXTRA_LINK_TYPE = "kitsune_link_type"
    private const val EXTRA_SLUG = "kitsune_slug"
    private const val EXTRA_EPISODE = "kitsune_episode"
    private const val EXTRA_TITLE = "kitsune_title"
    private const val EXTRA_COVER = "kitsune_cover"
    private const val EXTRA_PROVIDER_ID = "kitsune_provider_id"
    private const val EXTRA_EPISODE_URL = "kitsune_episode_url"
    private const val EXTRA_TAB_ID = "kitsune_tab_id"

    private const val TYPE_PLAYER = "player"
    private const val TYPE_DETAIL = "detail"
    private const val TYPE_TAB = "tab"

    const val TAB_EXPLORE = "explore"
    const val TAB_SCHEDULE = "schedule"
    const val TAB_HISTORY = "history"

    private val NON_ANIME_JK_SEGMENTS = setOf(
        "directorio", "buscar", "horario", "emision", "estrenos", "peliculas",
        "ovas", "onas", "especiales", "genero", "letra", "top", "ajax",
        "user", "login", "registro", "perfil", "terminos", "privacidad",
        "terminos-y-condiciones", "politica-de-privacidad", "dmca", "contacto"
    )

    fun buildAnimeWebUrl(slug: String, provider: AnimeProvider): String = when (provider) {
        AnimeProvider.LATANIME -> "${provider.baseUrl}/anime/$slug"
        AnimeProvider.JKANIME -> "${provider.baseUrl}/$slug/"
    }

    fun buildEpisodeWebUrl(
        slug: String,
        episodeNumber: Int,
        provider: AnimeProvider,
        explicitEpisodeUrl: String = ""
    ): String {
        if (explicitEpisodeUrl.startsWith("http")) return explicitEpisodeUrl
        return when (provider) {
            AnimeProvider.LATANIME -> "${provider.baseUrl}/ver/$slug-episodio-$episodeNumber"
            AnimeProvider.JKANIME -> "${provider.baseUrl}/$slug/$episodeNumber/"
        }
    }

    private fun providerLinkSegment(provider: AnimeProvider): String =
        if (provider == AnimeProvider.LATANIME) "dub" else "sub"

    private fun parseProviderSegment(segment: String?): AnimeProvider? =
        when (segment?.trim()?.lowercase()) {
            "dub", "latino", "doblado", "latanime" -> AnimeProvider.LATANIME
            "sub", "subtitulado", "jkanime" -> AnimeProvider.JKANIME
            else -> null
        }

    private fun cleanSlugForLink(slug: String): String =
        Uri.encode(slug.trim().trim('/'))

    fun buildAnimeAppUri(slug: String, provider: AnimeProvider): String =
        "kitsunestream://anime/${providerLinkSegment(provider)}/${cleanSlugForLink(slug)}"

    fun buildEpisodeAppUri(slug: String, episodeNumber: Int, provider: AnimeProvider): String =
        "kitsunestream://episode/${providerLinkSegment(provider)}/${cleanSlugForLink(slug)}/${episodeNumber.coerceAtLeast(1)}"

    fun buildAnimeHttpsLink(slug: String, provider: AnimeProvider): String =
        "https://kitsunestream.app/anime/${providerLinkSegment(provider)}/${cleanSlugForLink(slug)}"

    fun buildEpisodeHttpsLink(slug: String, episodeNumber: Int, provider: AnimeProvider): String =
        "https://kitsunestream.app/episode/${providerLinkSegment(provider)}/${cleanSlugForLink(slug)}/${episodeNumber.coerceAtLeast(1)}"

    fun buildAnimeShareText(
        title: String,
        slug: String,
        provider: AnimeProvider,
        hasBothAudio: Boolean = false,
        synopsisSnippet: String = ""
    ): String {
        val audioInfo = if (hasBothAudio) "Doblado y Subtitulado" else provider.audioTypeLabel()
        val httpsLink = buildAnimeHttpsLink(slug, provider)
        val appUri = buildAnimeAppUri(slug, provider)
        return buildString {
            append("Mira \"$title\" ($audioInfo) en KitsuneStream\n")
            if (synopsisSnippet.isNotBlank()) {
                append("\n$synopsisSnippet\n")
            }
            append("\nAbrir en KitsuneStream:\n$httpsLink\n$appUri")
        }
    }

    fun buildEpisodeShareText(
        title: String,
        episodeNumber: Int,
        slug: String,
        provider: AnimeProvider,
        explicitEpisodeUrl: String = ""
    ): String {
        val httpsLink = buildEpisodeHttpsLink(slug, episodeNumber, provider)
        val appUri = buildEpisodeAppUri(slug, episodeNumber, provider)
        return buildString {
            append("Mira \"$title\" — Episodio $episodeNumber (${provider.audioTypeLabel()}) en KitsuneStream\n\n")
            append("Abrir episodio:\n$httpsLink\n$appUri")
        }
    }

    fun putOpenPlayerExtras(
        intent: Intent,
        slug: String,
        episodeNumber: Int,
        animeTitle: String,
        coverUrl: String,
        providerId: String,
        episodeUrl: String = ""
    ): Intent = intent.apply {
        putExtra(EXTRA_LINK_TYPE, TYPE_PLAYER)
        putExtra(EXTRA_SLUG, slug)
        putExtra(EXTRA_EPISODE, episodeNumber)
        putExtra(EXTRA_TITLE, animeTitle)
        putExtra(EXTRA_COVER, coverUrl)
        putExtra(EXTRA_PROVIDER_ID, providerId)
        putExtra(EXTRA_EPISODE_URL, episodeUrl)
    }

    fun putOpenAnimeDetailExtras(
        intent: Intent,
        slug: String,
        providerId: String
    ): Intent = intent.apply {
        putExtra(EXTRA_LINK_TYPE, TYPE_DETAIL)
        putExtra(EXTRA_SLUG, slug)
        putExtra(EXTRA_PROVIDER_ID, providerId)
    }

    fun putOpenTabExtras(
        intent: Intent,
        tabId: String
    ): Intent = intent.apply {
        putExtra(EXTRA_LINK_TYPE, TYPE_TAB)
        putExtra(EXTRA_TAB_ID, tabId)
    }

    fun parse(intent: Intent?): LaunchDeepLink? {
        if (intent == null) return null

        val type = intent.getStringExtra(EXTRA_LINK_TYPE)
        if (type != null) {
            if (type == TYPE_TAB) {
                val tabId = intent.getStringExtra(EXTRA_TAB_ID)?.takeIf { it.isNotBlank() } ?: return null
                return LaunchDeepLink.OpenTab(tabId)
            }
            val slug = intent.getStringExtra(EXTRA_SLUG)?.takeIf { it.isNotBlank() } ?: return null
            val providerId = intent.getStringExtra(EXTRA_PROVIDER_ID)?.takeIf { it.isNotBlank() }
                ?: AnimeProvider.JKANIME.id
            return when (type) {
                TYPE_PLAYER -> {
                    val ep = intent.getIntExtra(EXTRA_EPISODE, 1).coerceAtLeast(1)
                    LaunchDeepLink.OpenPlayer(
                        slug = slug,
                        episodeNumber = ep,
                        animeTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty(),
                        coverUrl = intent.getStringExtra(EXTRA_COVER).orEmpty(),
                        providerId = providerId,
                        episodeUrl = intent.getStringExtra(EXTRA_EPISODE_URL).orEmpty()
                    )
                }
                TYPE_DETAIL -> LaunchDeepLink.OpenAnimeDetail(
                    slug = slug,
                    providerId = providerId
                )
                else -> null
            }
        }

        val dataUri = intent.data ?: return null
        return parseUri(dataUri)
    }

    fun parseUri(uri: Uri): LaunchDeepLink? {
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        val segments = uri.pathSegments.filter { it.isNotBlank() }

        if (scheme == "kitsunestream") {
            return when (host) {
                "anime" -> {
                    when {
                        segments.size >= 2 -> {
                            val explicitProvider = parseProviderSegment(segments[0])
                            val provider = explicitProvider ?: AnimeProvider.JKANIME
                            val slug = (if (explicitProvider != null) segments[1] else segments[0])
                                .trim().trim('/')
                            slug.takeIf { it.isNotBlank() }?.let {
                                LaunchDeepLink.OpenAnimeDetail(slug = it, providerId = provider.id)
                            }
                        }
                        segments.size == 1 -> {
                            val slug = segments[0].trim().trim('/')
                            slug.takeIf { it.isNotBlank() }?.let {
                                LaunchDeepLink.OpenAnimeDetail(
                                    slug = it,
                                    providerId = AnimeProvider.JKANIME.id
                                )
                            }
                        }
                        else -> null
                    }
                }
                "episode" -> {
                    when {
                        segments.size >= 3 -> {
                            val provider = parseProviderSegment(segments[0]) ?: AnimeProvider.JKANIME
                            val slug = segments[1].trim().trim('/')
                            val ep = segments[2].toIntOrNull()?.coerceAtLeast(1) ?: 1
                            slug.takeIf { it.isNotBlank() }?.let {
                                LaunchDeepLink.OpenPlayer(
                                    slug = it,
                                    episodeNumber = ep,
                                    providerId = provider.id
                                )
                            }
                        }
                        segments.size == 2 -> {
                            val slug = segments[0].trim().trim('/')
                            val ep = segments[1].toIntOrNull()?.coerceAtLeast(1) ?: 1
                            slug.takeIf { it.isNotBlank() }?.let {
                                LaunchDeepLink.OpenPlayer(
                                    slug = it,
                                    episodeNumber = ep,
                                    providerId = AnimeProvider.JKANIME.id
                                )
                            }
                        }
                        else -> null
                    }
                }
                "paypal-return" -> {
                    val token = uri.getQueryParameter("token")?.trim().orEmpty()
                    val validOrderId = token.takeIf { it.matches(Regex("""^[A-Za-z0-9_-]{8,64}$""")) }.orEmpty()
                    LaunchDeepLink.PayPalReturn(orderId = validOrderId)
                }
                "paypal-cancel" -> {
                    val token = uri.getQueryParameter("token")?.trim().orEmpty()
                    val validOrderId = token.takeIf { it.matches(Regex("""^[A-Za-z0-9_-]{8,64}$""")) }.orEmpty()
                    LaunchDeepLink.PayPalCancel(orderId = validOrderId)
                }
                else -> null
            }
        }

        if (host == "kitsunestream.app" || host == "www.kitsunestream.app") {
            return when (segments.firstOrNull()?.lowercase()) {
                "anime" -> {
                    when {
                        segments.size >= 3 -> {
                            val provider = parseProviderSegment(segments[1]) ?: return null
                            val slug = segments[2].trim().trim('/').takeIf { it.isNotBlank() } ?: return null
                            LaunchDeepLink.OpenAnimeDetail(slug = slug, providerId = provider.id)
                        }
                        segments.size == 2 -> {
                            val slug = segments[1].trim().trim('/').takeIf { it.isNotBlank() } ?: return null
                            LaunchDeepLink.OpenAnimeDetail(slug = slug, providerId = AnimeProvider.JKANIME.id)
                        }
                        else -> null
                    }
                }
                "episode" -> {
                    when {
                        segments.size >= 4 -> {
                            val provider = parseProviderSegment(segments[1]) ?: return null
                            val slug = segments[2].trim().trim('/').takeIf { it.isNotBlank() } ?: return null
                            val ep = segments[3].toIntOrNull()?.coerceAtLeast(1) ?: 1
                            LaunchDeepLink.OpenPlayer(slug = slug, episodeNumber = ep, providerId = provider.id)
                        }
                        segments.size == 3 -> {
                            val slug = segments[1].trim().trim('/').takeIf { it.isNotBlank() } ?: return null
                            val ep = segments[2].toIntOrNull()?.coerceAtLeast(1) ?: 1
                            LaunchDeepLink.OpenPlayer(slug = slug, episodeNumber = ep, providerId = AnimeProvider.JKANIME.id)
                        }
                        else -> null
                    }
                }
                else -> null
            }
        }

        if (host.contains("jkanime")) {
            val slug = segments.firstOrNull()?.takeIf {
                it.isNotBlank() && it.lowercase() !in NON_ANIME_JK_SEGMENTS && !it.contains('.')
            } ?: return null
            val epNum = segments.getOrNull(1)?.toIntOrNull()
            return if (epNum != null && epNum >= 1) {
                LaunchDeepLink.OpenPlayer(
                    slug = slug,
                    episodeNumber = epNum,
                    providerId = AnimeProvider.JKANIME.id,
                    episodeUrl = uri.toString()
                )
            } else {
                LaunchDeepLink.OpenAnimeDetail(
                    slug = slug,
                    providerId = AnimeProvider.JKANIME.id
                )
            }
        }

        if (host.contains("latanime")) {
            val first = segments.firstOrNull()?.lowercase() ?: return null
            if (first == "anime") {
                val slug = segments.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null
                return LaunchDeepLink.OpenAnimeDetail(
                    slug = slug,
                    providerId = AnimeProvider.LATANIME.id
                )
            }
            if (first == "ver") {
                val epSlug = segments.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null
                val epRegex = Regex("""-(?:episodio|capitulo|cap|ep)-(\d+)$""", RegexOption.IGNORE_CASE)
                val match = epRegex.find(epSlug)
                val epNum = match?.groupValues?.getOrNull(1)?.toIntOrNull()
                    ?: Regex("""-(\d+)$""").find(epSlug)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    ?: 1
                val animeSlug = epSlug
                    .replace(epRegex, "")
                    .replace(Regex("""-\d+$"""), "")
                    .ifBlank { epSlug }
                return LaunchDeepLink.OpenPlayer(
                    slug = animeSlug,
                    episodeNumber = epNum.coerceAtLeast(1),
                    providerId = AnimeProvider.LATANIME.id,
                    episodeUrl = uri.toString()
                )
            }
        }

        return null
    }
}
