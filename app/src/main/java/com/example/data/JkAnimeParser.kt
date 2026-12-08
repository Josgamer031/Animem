package com.example.data

import com.example.model.AnimeDetail
import com.example.model.AnimeProvider
import com.example.model.AnimeRelation
import com.example.model.AnimeSchedule
import com.example.model.AnimeSummary
import com.example.model.DirectoryPage
import com.example.model.EpisodeItem
import com.example.model.EpisodePageRange
import com.example.model.HomeFeed
import com.example.model.LatestEpisode
import com.example.model.ScheduleDay
import com.example.model.ScheduleItem
import com.example.model.VideoServer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.net.URI
import java.net.URLDecoder
import java.util.Base64

object JkAnimeParser {

    const val BASE_URL = "https://animegratis.net"
    private const val CDN_URL = "https://cdn.animegratis.net"

    private val lenientJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val NON_ANIME_SLUGS = setOf(
        "directorio", "buscar", "horario", "top", "top-animes", "ultimos-animes",
        "genero", "generos", "letra", "estrenos", "pelicula", "peliculas",
        "peliculas-de-anime", "peliculas-anime", "anime-peliculas", "ver-peliculas",
        "movie", "movies", "ovas", "onas", "especiales", "anime", "animes",
        "emision", "en-emision", "finalizado", "finalizados", "proximamente",
        "proximos-estrenos", "calendario", "noticias", "favoritos", "mi-lista",
        "login", "registro", "perfil", "historia", "terminos", "terminos-y-condiciones",
        "privacidad", "politica-de-privacidad", "dmca", "contacto", "user", "ajax",
        "cdn-cgi", "temporada", "temporadas", "studio", "studios", "tag", "tags", "api",
        "idioma", "idiomas", "latino", "castellano", "doblado", "subtitulado",
        "relacionados", "cronologia", "descargas", "foro", "comunidad", "ayuda", "faq",
        "manga", "mangas", "manhwa", "manhua", "comics", "leer"
    )

    private val GENERIC_ACTION_LABELS = setOf(
        "ver", "ver detalles", "ver detalle", "detalles", "detalle",
        "ver anime", "ver más", "ver mas", "ver todo", "inicio", "directorio",
        "ver capítulo", "ver capitulo", "ver episodio", "ver ahora", "leer más", "leer mas",
        "siguiente", "anterior", "explorar",
        "sub", "lat", "latino", "doblado", "dob", "dub", "castellano", "esp", "sub español",
        "sub espanol", "subtitulado", "japonés", "japones", "audio latino", "hd", "fhd",
        "1080p", "720p", "nuevo", "nueva", "estreno", "hoy", "ayer", "en emisión", "en emision",
        "finalizado", "finalizada", "finalizados", "finalizados actualizados",
        "animes finalizados", "animes en emisión", "animes en emision",
        "próximamente", "proximamente", "próximos estrenos", "proximos estrenos",
        "películas de anime", "peliculas de anime", "películas anime", "peliculas anime",
        "películas", "peliculas", "ver películas", "ver peliculas",
        "últimas películas", "ultimas peliculas", "ovas y especiales",
        "serie", "series", "tv", "anime", "película", "pelicula",
        "movie", "movies", "ova", "ona", "especial", "special", "sin censura"
    )

    fun isSectionPlaceholderItem(title: String, slug: String): Boolean {
        val normTitle = title.trim().lowercase()
            .replace("á", "a").replace("é", "e").replace("í", "i")
            .replace("ó", "o").replace("ú", "u")
            .replace(Regex("""\s+"""), " ")
        val normSlug = slug.trim().lowercase().trim('/')
        if (normSlug in NON_ANIME_SLUGS) return true
        if (normTitle.isBlank()) return true
        if (normTitle in setOf(
                "peliculas de anime", "peliculas anime", "peliculas", "pelicula",
                "ver peliculas", "ultimas peliculas", "cine anime", "movies", "anime movies",
                "animes finalizados", "finalizados", "finalizados actualizados",
                "animes en emision", "en emision", "proximamente", "proximos estrenos",
                "estrenos", "ovas", "ovas y especiales", "directorio", "directorio de anime",
                "ultimos animes", "ultimos episodios", "animes doblados", "animes populares",
                "manga", "mangas", "leer manga", "ver todo", "ver mas"
            )
        ) return true
        if (Regex("""^(?:ver\s+)?peliculas(?:\s+de)?\s+anime(?:\s+online|\s+gratis)?$""").matches(normTitle)) return true
        return false
    }

    fun isUpcomingOrAiring(item: AnimeSummary): Boolean {
        val status = item.status.trim().lowercase()
        val type = item.type.trim().lowercase()
        val ep = item.episodeBadge.trim().lowercase()
        val combined = "$status $type"
        val isUpcoming = combined.contains("próxim") ||
            combined.contains("proxim") ||
            combined.contains("por estrenar") ||
            combined.contains("sin emitir") ||
            combined.contains("not yet aired") ||
            combined.contains("upcoming") ||
            combined.contains("próximo estreno") ||
            combined.contains("proximo estreno") ||
            status == "estreno" ||
            status == "tba" ||
            ep == "0 eps" ||
            ep == "0 ep"
        val isAiring = combined.contains("emisi") ||
            combined.contains("en curso") ||
            combined.contains("airing") ||
            combined.contains("ongoing")
        return isUpcoming || isAiring
    }

    fun isExplicitlyCompleted(item: AnimeSummary): Boolean {
        val status = item.status.trim().lowercase()
        if (status.isBlank()) return false
        if (isUpcomingOrAiring(item)) return false
        return status.contains("finaliz") ||
            status.contains("concl") ||
            status.contains("termin") ||
            status.contains("complet") ||
            status.contains("finished")
    }

    private val DECORATIVE_IMAGE_HINTS = listOf(
        ".svg", "flag", "bandera", "/flags/", "favicon", "apple-touch",
        "logo", "spinner", "loading", "placeholder", "no-image", "default-avatar",
        "avatar", "1x1", "pixel.gif", "blank.gif", "badge", "/icons/", "mx.png",
        "mx.webp", "es.png", "es.webp", "jp.png", "jp.webp", "us.png", "lat.png"
    )

    private val STREAM_HOST_HINTS = listOf(
        "streamwish", "swish", "wishembed", "wishfast", "sfastwish", "flaswish", "obeywish",
        "filemoon", "fmoon", "moonplayer", "byse",
        "vidhide", "dhtpre", "peytonepre", "callistanise", "movearnpre", "smoothpre",
        "mp4upload", "ok.ru", "okru", "voe", "streamtape", "mixdrop", "dood", "ds2play",
        "yourupload", "mega.nz", "netu", "hqq", "waaw", "uqload", "vidoza", "filelions",
        "lulustream", "luluvdo", "rumble", "sendvid", "sibnet", "vk.com", "vkvideo",
        "burstcloud", "pixeldrain", "embed", "player", "reproductor", "stream"
    )

    private val IGNORED_IFRAME_HINTS = listOf(
        "disqus", "facebook", "twitter", "x.com", "instagram", "tiktok", "discord",
        "google.com/recaptcha", "recaptcha", "hcaptcha", "challenges.cloudflare",
        "turnstile", "doubleclick", "googlesyndication", "googletagmanager",
        "analytics", "adsterra", "popads", "exoclick", "juicyads", "a-ads", "about:blank"
    )

    fun defaultCoverUrl(slug: String): String =
        if (slug.isBlank()) "" else "$CDN_URL/anime/${slug.trim().trim('/')}/images/cover.webp"

    fun defaultEpisodeThumbUrl(slug: String, episodeNumber: Int): String =
        if (slug.isBlank() || episodeNumber <= 0) "" else "$CDN_URL/anime/${slug.trim().trim('/')}/episodes/$episodeNumber/thumb.webp"

    fun animePageUrl(slug: String): String =
        "$BASE_URL/anime/${slug.trim().trim('/')}"

    fun episodePageUrl(slug: String, episodeNumber: Int): String =
        "$BASE_URL/anime/${slug.trim().trim('/')}/episodio-$episodeNumber"

    private fun isGenericActionLabel(raw: String): Boolean {
        val clean = raw.trim().lowercase().replace(Regex("""\s+"""), " ")
        if (clean.length <= 1 || clean in GENERIC_ACTION_LABELS) return true
        // Reject relative time chips like "Hace 2 horas", "Hace 15 min", "2h", "3d"
        if (Regex("""^(?:hace\s+\d+.*|\d+\s*(?:min|mins|h|hr|hrs|hora|horas|d|dia|días|sem|mes))$""").matches(clean)) {
            return true
        }
        // Reject pure rating/year/count badges like "8.5", "2025", "12 eps"
        if (Regex("""^(?:\d+(?:\.\d+)?|\d+\s*eps?|\d+\s*caps?)$""").matches(clean)) {
            return true
        }
        return false
    }

    private fun selectFirstByPriority(root: Element, vararg selectors: String): Element? {
        for (selector in selectors) {
            val found = root.selectFirst(selector)
            if (found != null) return found
        }
        return null
    }

    private fun extractBestTitle(anchor: Element, container: Element, slug: String): String {
        val titleSelectors = arrayOf(
            "h3 a", "h3", "h4 a", "h4", "h2 a", "h2", "h5",
            ".anime-title", ".episode-anime-title", ".card-title", ".title",
            "[data-title]", "[data-anime-title]",
            "p.font-bold", "p.font-semibold", "p.line-clamp-1", "p.line-clamp-2",
            "div.font-bold", "div.font-semibold"
        )
        for (scope in listOf(anchor, container)) {
            for (sel in titleSelectors) {
                val candidates = scope.select(sel)
                for (el in candidates) {
                    val dataTitle = el.attr("data-title").ifBlank { el.attr("data-anime-title") }.trim()
                    val text = (dataTitle.ifBlank { el.text() }).trim()
                        .replace(Regex("""\s*[-–·|]\s*(?:Ep(?:isodio)?|Cap(?:[ií]tulo)?)\.?\s*\d+.*$""", RegexOption.IGNORE_CASE), "")
                        .trim()
                    if (text.isNotBlank() && !isEpisodeOnlyLabel(text) && !isGenericActionLabel(text)) {
                        return text
                    }
                }
            }
        }
        val attrCandidates = listOf(
            anchor.attr("data-title"),
            anchor.attr("data-anime"),
            anchor.attr("title"),
            anchor.attr("aria-label"),
            container.attr("data-title"),
            anchor.select("img").firstNotNullOfOrNull { img ->
                img.attr("alt").trim().takeIf { it.length >= 2 && !isDecorativeImageUrl(img.attr("src")) }
            }.orEmpty()
        )
        for (raw in attrCandidates) {
            val cleaned = raw.trim()
                .replace(Regex("""^Ver\s+""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\s*[-–·|]?\s*(?:Ep(?:isodio)?|Cap(?:[ií]tulo)?)\.?\s*\d+.*$""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\s*(?:portada|cover|poster|miniatura|thumb(?:nail)?|sub\s+espa[nñ]ol|latino|doblado)$""", RegexOption.IGNORE_CASE), "")
                .trim()
            if (cleaned.isNotBlank() && !isEpisodeOnlyLabel(cleaned) && !isGenericActionLabel(cleaned)) {
                return cleaned
            }
        }
        return formatSlugTitle(slug)
    }

    private fun formatSlugTitle(slug: String): String =
        slug.split('-', '_')
            .filter { it.isNotBlank() }
            .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }
            .ifBlank { slug }

    fun cleanTitleSuffix(raw: String): String = raw
        .trim()
        .replace(Regex("""^(?:portada(?:\s+de)?|cover(?:\s+of)?|p[oó]ster(?:\s+de)?|imagen(?:\s+de)?|miniatura(?:\s+de)?)\s*[:\-–—]?\s*""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s*[:\-–—]?\s*(?:cover|portada|p[oó]ster)$""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s*[\|\-–—]\s*(?:AnimeGratis(?:\.net)?|Ver\s+Anime\s+Online.*|Sub\s+Español.*)$""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""^Ver\s+""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s+Online\s+Gratis.*$""", RegexOption.IGNORE_CASE), "")
        .trim()

    fun normalizeUrl(raw: String, baseUrl: String = BASE_URL): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank() || trimmed.startsWith("javascript:", true) || trimmed.startsWith("data:", true) || trimmed == "#") {
            return ""
        }
        return when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") -> "${baseUrl.trimEnd('/')}$trimmed"
            else -> "${baseUrl.trimEnd('/')}/$trimmed"
        }
    }

    fun extractSlugFromAnimeUrl(rawUrl: String): String? {
        val normalized = normalizeUrl(rawUrl)
        if (normalized.isBlank()) return null
        val clean = normalized.substringBefore("?").substringBefore("#").trimEnd('/')
        if (clean.contains("/episodio-", ignoreCase = true)) return null
        val animeMatch = Regex("""https?://[^/]+/anime/([^/]+)$""", RegexOption.IGNORE_CASE).find(clean)
        if (animeMatch != null) {
            val slug = animeMatch.groupValues[1].trim()
            if (slug.isNotBlank() && slug.lowercase() !in NON_ANIME_SLUGS) {
                return slug
            }
        }
        return null
    }

    private fun extractEpisodeFromUrl(rawUrl: String): Pair<String, Int>? {
        val normalized = normalizeUrl(rawUrl)
        if (normalized.isBlank()) return null
        val clean = normalized.substringBefore("?").substringBefore("#").trimEnd('/')
        // Primary animegratis.net pattern: /anime/{slug}/episodio-{num}
        val match = Regex("""https?://[^/]+/anime/([^/]+)/episodio-(\d+)(?:\.\d+)?$""", RegexOption.IGNORE_CASE)
            .find(clean)
        if (match != null) {
            val slug = match.groupValues[1].trim()
            val num = match.groupValues[2].toIntOrNull()
            if (slug.isNotBlank() && slug.lowercase() !in NON_ANIME_SLUGS && num != null) {
                return slug to num
            }
        }
        // Secondary fallback: /anime/{slug}/{num}
        val altMatch = Regex("""https?://[^/]+/anime/([^/]+)/(\d+)$""", RegexOption.IGNORE_CASE)
            .find(clean)
        if (altMatch != null) {
            val slug = altMatch.groupValues[1].trim()
            val num = altMatch.groupValues[2].toIntOrNull()
            if (slug.isNotBlank() && slug.lowercase() !in NON_ANIME_SLUGS && num != null) {
                return slug to num
            }
        }
        return null
    }

    private fun detectAudioFlags(text: String, isDubContext: Boolean = false): Pair<Boolean, Boolean> {
        val lower = text.lowercase()
        val mentionsDub = isDubContext ||
            lower.contains("latino") ||
            lower.contains("doblado") ||
            lower.contains("doblaje") ||
            lower.contains("audio español") ||
            lower.contains("audio espanol") ||
            lower.contains("castellano") ||
            lower.contains("méxico") ||
            lower.contains("mexico") ||
            lower.contains("españa") ||
            lower.contains("espana") ||
            lower.contains("flag-mx") ||
            lower.contains("flag-es") ||
            lower.contains("flag-lat") ||
            lower.contains("/flags/mx") ||
            lower.contains("/flags/es") ||
            lower.contains("🇲🇽") ||
            lower.contains("🇪🇸") ||
            Regex("""(?:^|[/_\-\s])(?:mx|es|esp|lat)\.(?:png|webp|svg|jpg)""").containsMatchIn(lower) ||
            Regex("""\bdob\b|\bdub\b|\blat\b|\besp\b""").containsMatchIn(lower)
        val mentionsSub = lower.contains("subtitulado") ||
            lower.contains("sub español") ||
            lower.contains("sub espanol") ||
            lower.contains("japonés") ||
            lower.contains("japones") ||
            lower.contains("vose") ||
            lower.contains("flag-jp") ||
            lower.contains("/flags/jp") ||
            lower.contains("🇯🇵") ||
            Regex("""\bsub\b""").containsMatchIn(lower)
        val isDubOnly = lower.contains("solo doblado") || lower.contains("solo latino") || lower.contains("solo castellano")
        val hasDub = mentionsDub
        val hasSub = mentionsSub || !isDubOnly
        return hasSub to hasDub
    }

    private fun detectAudioType(text: String): String {
        if (text.isBlank()) return ""
        val lower = text.lowercase().replace('_', ' ').replace('-', ' ')
        return when {
            lower.contains("castellano") || lower.contains("es es") ||
                lower.contains("españa") || lower.contains("espana") ||
                Regex("""\besp\b""").containsMatchIn(lower) -> "castellano"
            lower.contains("latino") || lower.contains("doblado") || lower.contains("doblaje") ||
                lower.contains("es la") || lower.contains("esla") ||
                lower.contains("audio español") || lower.contains("audio espanol") ||
                lower.contains("méxico") || lower.contains("mexico") ||
                Regex("""\bdob\b|\bdub\b|\blat\b|\bmx\b""").containsMatchIn(lower) -> "dub"
            lower.contains("subtitulado") || lower.contains("sub español") || lower.contains("sub espanol") ||
                lower.contains("subtítulos") || lower.contains("subtitulos") ||
                lower.contains("vose") || lower.contains("japon") || lower.contains("japón") ||
                Regex("""\bsub\b|\bsubs\b|\bsubbed\b|\bjp\b|\bja\b|\bjpn\b""").containsMatchIn(lower) -> "sub"
            else -> ""
        }
    }

    private fun detectAudioTypeInPriorityOrder(vararg hints: String): String {
        for (hint in hints) {
            if (hint.isBlank()) continue
            val detected = detectAudioType(hint)
            if (detected.isNotBlank()) return detected
        }
        return ""
    }

    private fun detectClosestPrecedingAudioType(preceding: String): String {
        if (preceding.isBlank()) return ""
        val normalized = preceding.lowercase().replace('_', ' ').replace('-', ' ')
        val tokenRegex = Regex(
            """(?:castellano|es\s+es|españa|espana|\besp\b|latino|doblado|doblaje|es\s+la|esla|audio\s+espa[nñ]ol|\bdob\b|\bdub\b|\bdubbed\b|\blat\b|subtitulado|sub\s+espa[nñ]ol|vose|jap[oó]n|\bsub\b|\bsubs\b|\bsubbed\b|\bjp\b|\bja\b)"""
        )
        val lastMatch = tokenRegex.findAll(normalized).lastOrNull()?.value ?: return ""
        return detectAudioType(lastMatch)
    }

    // -------------------------------------------------------------------------
    // HOME
    // -------------------------------------------------------------------------

    fun parseHome(html: String): HomeFeed {
        if (html.isBlank()) return HomeFeed(provider = AnimeProvider.ANIMEGRATIS)
        val doc = Jsoup.parse(html, BASE_URL)

        // 1. Latest Episodes: prioritize the actual "Últimos / Nuevos Episodios" section before generic links
        val latestEpisodes = mutableListOf<LatestEpisode>()
        val latestSectionHeading = doc.select("h1, h2, h3, h4").firstOrNull { h ->
            val t = h.text().trim().lowercase()
            t.contains("últimos episodios") || t.contains("ultimos episodios") ||
                t.contains("nuevos episodios") || t.contains("episodios recientes") ||
                t.contains("últimos capítulos") || t.contains("ultimos capitulos") ||
                t.contains("capítulos recientes") || t.contains("capitulos recientes") ||
                t.contains("episodios de hoy") || t.contains("actualizaciones recientes")
        }
        val latestSectionContainer = latestSectionHeading?.let { findHeadingSectionContainer(it, expectEpisodes = true) }

        val candidateAnchorLists = buildList<List<Element>> {
            if (latestSectionContainer != null) {
                val directEp = latestSectionContainer.select("a[href*='/episodio-']")
                if (directEp.isNotEmpty()) add(directEp)
                val cardEp = latestSectionContainer.select("a[data-home-episode-card]")
                if (cardEp.isNotEmpty()) add(cardEp)
            }
            val emisionCards = doc.select("#emisionGrid a[data-home-episode-card]")
            if (emisionCards.isNotEmpty()) add(emisionCards)
            val dataCards = doc.select("a[data-home-episode-card]")
            if (dataCards.isNotEmpty()) add(dataCards)
            val emisionLinks = doc.select("#emisionGrid a[href*='/episodio-']")
            if (emisionLinks.isNotEmpty()) add(emisionLinks)
            val latestGrid = doc.select("#latestEpisodes a[href*='/episodio-'], #ultimos-episodios a[href*='/episodio-'], #episodesGrid a[href*='/episodio-']")
            if (latestGrid.isNotEmpty()) add(latestGrid)
            val mainEpLinks = (doc.selectFirst("main") ?: doc).select("a[href*='/anime/'][href*='/episodio-']")
            if (mainEpLinks.isNotEmpty()) add(mainEpLinks)
        }

        for (nodes in candidateAnchorLists) {
            nodes.forEach { anchor ->
                if (anchor.closest("nav, header, footer, [hidden]") != null) return@forEach
                val href = normalizeUrl(anchor.attr("href"))
                val (slug, epNum) = extractEpisodeFromUrl(href) ?: return@forEach
                if (latestEpisodes.any { it.animeSlug == slug && it.episodeNumber == epNum }) return@forEach

                val container = anchor.closest("article, div.episode-card, div.anime-card, li[data-card], li") ?: anchor
                val title = extractBestTitle(anchor, container, slug)

                val epLabel = container.select("span, .ep, .episode-badge, .card-badge, [class*='badge']")
                    .map { it.text().trim() }
                    .firstOrNull { t ->
                        t.length in 2..18 && Regex("""^(?:ep(?:isodio)?|cap(?:[ií]tulo)?)\.?\s*\d+(?:\.\d+)?$""", RegexOption.IGNORE_CASE).matches(t)
                    }
                    ?: "Ep $epNum"

                val cover = extractImageUrl(anchor, preferCover = false)
                    .ifBlank { extractImageUrl(container, preferCover = false) }
                    .ifBlank { defaultEpisodeThumbUrl(slug, epNum) }

                val badgeText = container.select("span, .badge, .card-badge").joinToString(" ") { it.text() }
                val imgAlts = container.select("img").joinToString(" ") { "${it.attr("src")} ${it.attr("alt")}" }
                val (hasSub, hasDub) = detectAudioFlags(
                    "$badgeText $imgAlts ${anchor.attr("data-audio")} ${anchor.attr("data-lang")} ${container.attr("data-audio")} ${container.attr("data-lang")} $slug"
                )
                val typeLabel = when {
                    hasDub && hasSub -> "Sub · Lat"
                    hasDub -> "Latino"
                    else -> "Sub"
                }

                latestEpisodes.add(
                    LatestEpisode(
                        animeSlug = slug,
                        animeTitle = cleanTitleSuffix(title),
                        episodeNumber = epNum,
                        episodeLabel = epLabel,
                        episodeUrl = episodePageUrl(slug, epNum),
                        coverUrl = cover,
                        typeLabel = typeLabel,
                        provider = AnimeProvider.ANIMEGRATIS,
                        hasSub = hasSub,
                        hasDub = hasDub
                    )
                )
            }
            if (latestEpisodes.size >= 6) break
        }

        // 2. Named sections from animegratis.net home
        val popular = parseSectionByIdOrHeading(
            doc = doc,
            ids = listOf("popular", "populares", "hero"),
            headingKeywords = listOf("populares", "popular", "destacados", "tendencias", "top")
        )
        val airing = parseSectionByIdOrHeading(
            doc = doc,
            ids = listOf("en-emision", "emision"),
            headingKeywords = listOf("en emisión", "en emision")
        )
        val recentAdded = parseSectionByIdOrHeading(
            doc = doc,
            ids = listOf("recientes", "nuevo", "ultimos"),
            headingKeywords = listOf("anime nuevo añadido", "nuevo añadido", "recién añadido", "últimos animes", "ultimos animes", "animes recientes")
        )
        val completed = parseSectionByIdOrHeading(
            doc = doc,
            ids = listOf("finalizados"),
            headingKeywords = listOf("finalizados actualizados", "finalizados")
        )

        // General fallback anime cards if specific sections didn't match
        val allCards = if (airing.isEmpty() && recentAdded.isEmpty() && popular.isEmpty()) {
            parseAnimeCardsFromContainer(doc)
        } else {
            emptyList()
        }

        val resolvedAiring = airing.ifEmpty {
            latestEpisodes.map { ep ->
                AnimeSummary(
                    slug = ep.animeSlug,
                    title = ep.animeTitle,
                    url = animePageUrl(ep.animeSlug),
                    coverUrl = ep.coverUrl,
                    type = "Anime",
                    status = "En emisión",
                    episodeBadge = ep.episodeLabel,
                    provider = AnimeProvider.ANIMEGRATIS,
                    hasSub = ep.hasSub,
                    hasDub = ep.hasDub,
                    pairedSubSlug = ep.animeSlug,
                    pairedDubSlug = if (ep.hasDub) ep.animeSlug else ""
                )
            }.distinctBy { it.slug }.take(18)
        }.ifEmpty { allCards.take(18) }

        val resolvedRecent = recentAdded
            .ifEmpty { completed }
            .ifEmpty { allCards.drop(6).ifEmpty { allCards } }
            .take(24)

        val featured = deduplicateDistinctAnimes(
            candidates = popular + resolvedAiring + resolvedRecent,
            maxItems = 8
        )

        return HomeFeed(
            featured = featured,
            latestEpisodes = latestEpisodes,
            airing = resolvedAiring,
            recentAdded = resolvedRecent,
            provider = AnimeProvider.ANIMEGRATIS
        )
    }

    /**
     * Discovers live section navigation URLs (peliculas, ovas, finalizado, emision, doblado)
     * directly from the site's actual <nav>/<header>/<main>/<footer> links.
     */
    fun discoverNavSectionUrls(html: String): Map<String, String> {
        if (html.isBlank()) return emptyMap()
        val doc = Jsoup.parse(html, BASE_URL)
        val out = linkedMapOf<String, String>()
        doc.select("a[href]").forEach { a ->
            val rawHref = a.attr("href").trim()
            if (rawHref.isBlank() || rawHref.startsWith("#") || rawHref.startsWith("javascript:")) return@forEach
            val url = normalizeUrl(rawHref)
            val lowerUrl = url.lowercase()
            val label = "${a.text()} ${a.attr("title")} ${a.attr("aria-label")}".trim().lowercase()

            if (!lowerUrl.contains("animegratis.net")) return@forEach
            if (lowerUrl.contains("/anime/") || lowerUrl.contains("/episodio-")) return@forEach
            if ("peliculas" !in out && (
                    label.contains("película") || label.contains("pelicula") || label == "movies" ||
                        lowerUrl.contains("pelicula") || Regex("""[?&](?:type|tipo|format|formato|category)=movie\b""").containsMatchIn(lowerUrl)
                )
            ) {
                out["peliculas"] = url
            }
            if ("ovas" !in out && (
                    label == "ova" || label == "ovas" || label.contains("ovas") ||
                        Regex("""/ovas?(?:$|[/?])|[?&](?:type|tipo)=ova\b""").containsMatchIn(lowerUrl)
                )
            ) {
                out["ovas"] = url
            }
            if ("finalizado" !in out && (
                    label == "finalizados" || label == "finalizado" ||
                        Regex("""/finalizados?(?:$|[/?])|[?&](?:status|estado)=finalizado""").containsMatchIn(lowerUrl)
                )
            ) {
                out["finalizado"] = url
            }
            if ("emision" !in out && (
                    label == "en emisión" || label == "en emision" || label == "emisión" || label == "emision" ||
                        Regex("""/emision(?:$|[/?])|[?&](?:status|estado)=(?:en[%20+\s])?emisi""").containsMatchIn(lowerUrl)
                )
            ) {
                out["emision"] = url
            }
            if ("doblado" !in out && (
                    label.contains("doblado") || label == "latino" || lowerUrl.contains("/doblado")
                )
            ) {
                out["doblado"] = url
            }
        }
        return out
    }

    fun parseHomeMovies(html: String): List<AnimeSummary> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parse(html, BASE_URL)
        val fromSection = parseSectionByIdOrHeading(
            doc = doc,
            ids = listOf("movies", "peliculas", "moviesGrid", "peliculasGrid", "movies-section", "peliculas-section", "films"),
            headingKeywords = listOf("películas", "peliculas", "movies", "largometrajes", "película", "cine anime")
        ).filterNot { isSectionPlaceholderItem(it.title, it.slug) }
        if (fromSection.isNotEmpty()) {
            return fromSection.map { if (it.type.isBlank()) it.copy(type = "Película") else it }
        }
        // Check sections containing a "Ver más" link pointing to peliculas/movie
        val movieMoreLink = doc.select("main a[href*='pelicula'], main a[href*='movie'], section a[href*='pelicula'], section a[href*='movie']")
            .firstOrNull { !it.attr("href").contains("/anime/", true) }
        if (movieMoreLink != null) {
            val container = findHeadingSectionContainer(movieMoreLink)
            val fromLinkSection = parseAnimeCardsFromContainer(container)
                .filterNot { isSectionPlaceholderItem(it.title, it.slug) }
            if (fromLinkSection.isNotEmpty()) {
                return fromLinkSection.map { if (it.type.isBlank()) it.copy(type = "Película") else it }
            }
        }
        // Fallback: any anime card on home explicitly tagged as Película / Movie
        return parseAnimeCardsFromContainer(doc.selectFirst("main") ?: doc)
            .filter { item ->
                val t = item.type.lowercase()
                !isSectionPlaceholderItem(item.title, item.slug) && (t.contains("pel") || t.contains("movie"))
            }
    }

    fun parseHomeCompleted(html: String): List<AnimeSummary> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parse(html, BASE_URL)
        return parseSectionByIdOrHeading(
            doc = doc,
            ids = listOf("finalizados", "completed", "finalizadosGrid"),
            headingKeywords = listOf("finalizados actualizados", "finalizados")
        ).filterNot { isSectionPlaceholderItem(it.title, it.slug) || isUpcomingOrAiring(it) }
    }

    private fun parseSectionByIdOrHeading(
        doc: Document,
        ids: List<String>,
        headingKeywords: List<String>
    ): List<AnimeSummary> {
        for (id in ids) {
            val section = doc.getElementById(id)
                ?: doc.selectFirst("section[id^='$id'], div[id^='$id'], h2[id^='$id'], h3[id^='$id']")
            if (section != null) {
                val container = if (section.tagName() in setOf("h1", "h2", "h3", "h4")) {
                    findHeadingSectionContainer(section)
                } else {
                    section
                }
                val parsed = parseAnimeCardsFromContainer(container)
                if (parsed.isNotEmpty()) return parsed
            }
        }

        val headings = doc.select("h2, h3, h4")
        for (heading in headings) {
            if (heading.closest("nav, footer") != null) continue
            val text = heading.text().trim().lowercase()
            if (headingKeywords.any { kw -> text.contains(kw) }) {
                val container = findHeadingSectionContainer(heading)
                val parsed = parseAnimeCardsFromContainer(container)
                if (parsed.isNotEmpty()) return parsed
            }
        }
        return emptyList()
    }

    private fun findHeadingSectionContainer(
        heading: Element,
        expectEpisodes: Boolean = false
    ): Element {
        val linkSelector = if (expectEpisodes) "a[href*='/episodio-']" else "a[href*='/anime/']:not([href*='/episodio-'])"
        val section = heading.closest("section")
        if (section != null && section.select(linkSelector).size >= 2) return section

        var current: Element? = heading.parent()
        var depth = 0
        while (current != null && depth < 4) {
            val tag = current.tagName().lowercase()
            if (tag == "main" || tag == "body" || tag == "html") break
            if (current.select(linkSelector).size >= 2) return current
            val nextSib = current.nextElementSibling()
            if (nextSib != null && nextSib.select(linkSelector).size >= 2) return nextSib
            current = current.parent()
            depth++
        }
        return section ?: heading.parent() ?: heading
    }

    private fun parseAnimeCardsFromContainer(
        container: Element,
        isDubDirectory: Boolean = false
    ): List<AnimeSummary> {
        val result = mutableListOf<AnimeSummary>()
        val seen = linkedSetOf<String>()

        val explicitCards = container.select("div.anime-card, article.anime-card, article[data-card], li[data-card], article")
        explicitCards.forEach { card ->
            // Skip wrapper section <article> containers that hold multiple distinct anime cards/links
            if (card.tagName().equals("article", ignoreCase = true) && !card.hasClass("anime-card")) {
                if (card.selectFirst("div.anime-card, article.anime-card, article") != null) return@forEach
                val distinctSlugs = card.select("a[href*='/anime/']:not([href*='/episodio-'])")
                    .mapNotNull { extractSlugFromAnimeUrl(normalizeUrl(it.attr("href"))) }
                    .distinct()
                if (distinctSlugs.size > 1) return@forEach
            }
            val summary = parseAnimeSummaryElement(card, isDubDirectory) ?: return@forEach
            if (seen.add(summary.slug)) {
                result.add(summary)
            }
        }
        if (result.isNotEmpty()) return result

        // Fallback: direct /anime/{slug} links (never climb into a shared multi-anime wrapper!)
        container.select("a[href*='/anime/']").forEach { link ->
            val href = normalizeUrl(link.attr("href"))
            if (href.contains("/episodio-", true)) return@forEach
            val slug = extractSlugFromAnimeUrl(href) ?: return@forEach
            if (!seen.add(slug)) return@forEach
            val candidateAncestor = link.closest("div.anime-card, article, li")
            val card = if (candidateAncestor != null) {
                val ancestorSlugs = candidateAncestor.select("a[href*='/anime/']:not([href*='/episodio-'])")
                    .mapNotNull { extractSlugFromAnimeUrl(normalizeUrl(it.attr("href"))) }
                    .distinct()
                if (ancestorSlugs.size <= 1) candidateAncestor else link
            } else {
                link
            }
            val summary = parseAnimeSummaryElement(card, isDubDirectory, forcedSlug = slug)
            if (summary != null) {
                result.add(summary)
            }
        }
        return result
    }

    fun canonicalAnimeBaseSlug(slug: String): String {
        return slug.trim().lowercase().trim('/')
            .replace(
                Regex("""-(?:latino|castellano|espanol|esp|doblado|dub|sub-espanol|subtitulado|sub|audio-latino)$"""),
                ""
            )
    }

    fun canonicalAnimeTitleKey(title: String): String {
        return title.trim().lowercase()
            .replace("á", "a").replace("é", "e").replace("í", "i")
            .replace("ó", "o").replace("ú", "u").replace("ü", "u").replace("ñ", "n")
            .replace(
                Regex("""\b(?:latino|castellano|espanol|doblado|subtitulado|sub\s+espanol|audio\s+latino)\b"""),
                ""
            )
            .replace(Regex("""[^a-z0-9]"""), "")
    }

    fun deduplicateDistinctAnimes(
        candidates: List<AnimeSummary>,
        maxItems: Int = Int.MAX_VALUE
    ): List<AnimeSummary> {
        val out = mutableListOf<AnimeSummary>()
        val seenSlugs = linkedSetOf<String>()
        val seenTitles = linkedSetOf<String>()
        val seenCovers = linkedSetOf<String>()
        for (item in candidates) {
            if (isSectionPlaceholderItem(item.title, item.slug)) continue
            val baseSlug = canonicalAnimeBaseSlug(item.slug)
            val titleKey = canonicalAnimeTitleKey(item.title)
            val coverKey = item.coverUrl.trim().lowercase().substringBefore("?")
            if (baseSlug.isNotBlank() && baseSlug in seenSlugs) continue
            if (titleKey.length >= 3 && titleKey in seenTitles) continue
            if (coverKey.isNotBlank() && !isDecorativeImageUrl(coverKey) && coverKey in seenCovers) continue
            if (baseSlug.isNotBlank()) seenSlugs.add(baseSlug)
            if (titleKey.length >= 3) seenTitles.add(titleKey)
            if (coverKey.isNotBlank() && !isDecorativeImageUrl(coverKey)) seenCovers.add(coverKey)
            out.add(item)
            if (out.size >= maxItems) break
        }
        return out
    }

    private fun isEpisodeOnlyLabel(text: String): Boolean {
        val clean = text.trim()
        return Regex("""^(?:ep(?:isodio)?|cap(?:[ií]tulo)?)\.?\s*\d+(?:\.\d+)?$""", RegexOption.IGNORE_CASE)
            .matches(clean)
    }

    // -------------------------------------------------------------------------
    // DIRECTORY & SEARCH
    // -------------------------------------------------------------------------

    fun parseDirectoryOrSearch(
        html: String,
        currentPage: Int,
        isDubDirectory: Boolean = false
    ): DirectoryPage {
        val trimmed = html.trim()
        if (trimmed.isBlank()) {
            return DirectoryPage(emptyList(), currentPage, hasNextPage = false)
        }

        // Handle raw JSON from /api/animes/search?q=...&limit=30
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            val jsonItems = parseSearchApiJson(trimmed, isDubDirectory)
            return DirectoryPage(
                items = jsonItems,
                currentPage = currentPage,
                hasNextPage = false
            )
        }

        val doc = Jsoup.parse(trimmed, BASE_URL)
        val items = mutableListOf<AnimeSummary>()
        val seen = linkedSetOf<String>()

        val primaryCards = doc.select("div.anime-card, article.anime-card, [data-anime-card]")
        primaryCards.forEach { card ->
            val summary = parseAnimeSummaryElement(card, isDubDirectory) ?: return@forEach
            if (seen.add(summary.slug)) items.add(summary)
        }

        if (items.isEmpty()) {
            val mainArea = doc.selectFirst("main, #directoryGrid, #animeGrid, .grid") ?: doc
            parseAnimeCardsFromContainer(mainArea, isDubDirectory).forEach { summary ->
                if (seen.add(summary.slug)) items.add(summary)
            }
        }

        val hasNextPage = detectHasNextPage(doc, currentPage, items.size)
        return DirectoryPage(
            items = items,
            currentPage = currentPage,
            hasNextPage = hasNextPage
        )
    }

    fun parseSearchApiJson(
        jsonBody: String,
        isDubDirectory: Boolean = false
    ): List<AnimeSummary> {
        val root = runCatching { lenientJson.parseToJsonElement(jsonBody.trim()) }.getOrNull()
            ?: return emptyList()
        val array: JsonArray = when (root) {
            is JsonArray -> root
            is JsonObject -> {
                root["animes"] as? JsonArray
                    ?: root["results"] as? JsonArray
                    ?: root["data"] as? JsonArray
                    ?: root["items"] as? JsonArray
                    ?: return emptyList()
            }
            else -> return emptyList()
        }

        val results = mutableListOf<AnimeSummary>()
        val seen = linkedSetOf<String>()
        for (el in array) {
            val obj = el as? JsonObject ?: continue
            val rawSlug = obj.str("slug")
                .ifBlank { obj.str("url").let { extractSlugFromAnimeUrl(it).orEmpty() } }
                .trim().trim('/')
            if (rawSlug.isBlank() || rawSlug.lowercase() in NON_ANIME_SLUGS) continue
            if (!seen.add(rawSlug)) continue

            val title = obj.str("title", "name", "nombre", "titulo")
                .ifBlank { formatSlugTitle(rawSlug) }
            val cover = normalizeUrl(
                obj.str("cover", "coverUrl", "cover_url", "image", "imageUrl", "poster", "thumbnail")
            ).ifBlank { defaultCoverUrl(rawSlug) }
            val type = obj.str("type", "tipo")
            val status = obj.str("status", "estado")
            val synopsis = obj.str("synopsis", "sinopsis", "description", "descripcion")
            val epCount = obj["episodes_count"]?.jsonPrimitive?.intOrNull
                ?: obj["episodesCount"]?.jsonPrimitive?.intOrNull
                ?: obj["total_episodes"]?.jsonPrimitive?.intOrNull
                ?: obj["episodes"]?.jsonPrimitive?.intOrNull
            val epBadge = if (epCount != null && epCount > 0) "$epCount eps" else ""

            val dubBool = obj.bool("has_dub", "hasDub", "doblado", "is_dubbed", "latino", "has_latino", "castellano", "has_castellano")
            val subBool = obj.bool("has_sub", "hasSub", "subtitulado")
            val langRaw = obj["languages"]?.toString().orEmpty() + " " + obj.str("audio", "language", "idioma")
            val (flagSub, flagDub) = detectAudioFlags("$title $rawSlug $type $langRaw", isDubDirectory)
            val hasDub = dubBool ?: flagDub
            val hasSub = subBool ?: flagSub

            results.add(
                AnimeSummary(
                    slug = rawSlug,
                    title = cleanTitleSuffix(title),
                    url = animePageUrl(rawSlug),
                    coverUrl = cover,
                    type = type,
                    status = status,
                    episodeBadge = epBadge,
                    synopsisSnippet = synopsis,
                    provider = AnimeProvider.ANIMEGRATIS,
                    hasSub = hasSub,
                    hasDub = hasDub,
                    pairedSubSlug = if (hasSub) rawSlug else "",
                    pairedDubSlug = if (hasDub) rawSlug else ""
                )
            )
        }
        return results
    }

    private fun detectHasNextPage(doc: Document, currentPage: Int, itemCount: Int): Boolean {
        if (itemCount == 0) return false
        val pageLinks = doc.select("#topPagination a[data-page], #bottomPagination a[data-page], nav a[data-page], a[data-page]")
        if (pageLinks.isNotEmpty()) {
            val maxPage = pageLinks.mapNotNull { it.attr("data-page").trim().toIntOrNull() }.maxOrNull()
            if (maxPage != null && maxPage > currentPage) return true
        }
        if (doc.selectFirst("a[rel='next'], link[rel='next']") != null) return true
        val hrefPageNumbers = doc.select("a[href*='page=']").mapNotNull { a ->
            Regex("""[?&]page=(\d+)""").find(a.attr("href"))?.groupValues?.get(1)?.toIntOrNull()
        }
        if (hrefPageNumbers.any { it > currentPage }) return true
        val nextTextLink = doc.select("a, button").firstOrNull { el ->
            val t = el.text().trim().lowercase()
            (t == "siguiente" || t == "next" || t == "›" || t == "»") &&
                !el.hasAttr("disabled") && !el.hasClass("disabled") &&
                el.attr("aria-disabled") != "true"
        }
        return nextTextLink != null
    }

    data class DirectoryFilterOptions(
        val typeParamName: String = "type",
        val statusParamName: String = "status",
        val genreParamName: String = "genre",
        val typeValues: Map<String, String> = emptyMap(),
        val statusValues: Map<String, String> = emptyMap(),
        val genreValues: Map<String, String> = emptyMap(),
        val genreUrls: Map<String, String> = emptyMap()
    )

    private fun stripAccentsLower(raw: String): String {
        return raw.trim().lowercase()
            .replace("á", "a").replace("à", "a").replace("ä", "a").replace("â", "a")
            .replace("é", "e").replace("è", "e").replace("ë", "e").replace("ê", "e")
            .replace("í", "i").replace("ì", "i").replace("ï", "i").replace("î", "i")
            .replace("ó", "o").replace("ò", "o").replace("ö", "o").replace("ô", "o").replace("ō", "o")
            .replace("ú", "u").replace("ù", "u").replace("ü", "u").replace("û", "u")
            .replace("ñ", "n")
    }

    fun discoverGenreLinks(html: String): Map<String, String> {
        if (html.isBlank()) return emptyMap()
        val doc = Jsoup.parse(html, BASE_URL)
        return extractGenreLinksFromDoc(doc).first
    }

    private fun extractGenreLinksFromDoc(doc: Document): Triple<Map<String, String>, Map<String, String>, String?> {
        val urls = linkedMapOf<String, String>()
        val values = linkedMapOf<String, String>()
        var detectedParam: String? = null

        val links = doc.select(
            "a[href*='genre='], a[href*='genero='], a[href*='genres='], a[href*='generos='], " +
                "a[href*='genre%5B%5D='], a[href*='genero%5B%5D='], a[href*='genre[]='], a[href*='genero[]='], " +
                "a[href*='/genero/'], a[href*='/generos/'], a[href*='/genre/'], a[href*='/genres/']"
        )
        for (a in links) {
            val href = a.attr("href").trim()
            if (href.isBlank() || href.startsWith("#") || href.startsWith("javascript:", ignoreCase = true)) continue
            val abs = normalizeUrl(href).ifBlank { continue }
            val host = runCatching { URI(abs).host?.lowercase().orEmpty() }.getOrDefault("")
            if (host.isNotBlank() && !host.contains("animegratis")) continue

            val labelRaw = a.text().trim()
            val labelNorm = stripAccentsLower(labelRaw)
                .replace(Regex("""\s*\(\d+\)\s*$"""), "")
                .trim()

            // Strip pagination so stored URL is always page 1
            val cleanAbs = abs
                .replace(Regex("""([?&])page=\d+&?""")) { m ->
                    if (m.groupValues[1] == "?" && m.value.endsWith("&")) "?" else ""
                }
                .trimEnd('?', '&')

            val queryMatch = Regex("""[?&](genres?(?:\[\]|%5B%5D)?|generos?(?:\[\]|%5B%5D)?)=([^&#]+)""", RegexOption.IGNORE_CASE)
                .find(cleanAbs)
            if (queryMatch != null) {
                val pName = queryMatch.groupValues[1]
                    .replace("%5B", "[", ignoreCase = true)
                    .replace("%5D", "]", ignoreCase = true)
                val decodedVal = runCatching {
                    java.net.URLDecoder.decode(queryMatch.groupValues[2], "UTF-8").trim()
                }.getOrDefault(queryMatch.groupValues[2].trim())
                if (decodedVal.isNotBlank()) {
                    if (detectedParam == null) detectedParam = pName
                    val valNorm = stripAccentsLower(decodedVal)
                    if (labelNorm.isNotBlank() && labelNorm.length <= 40 && labelNorm !in setOf("todos", "all", "generos", "genero")) {
                        values.putIfAbsent(labelNorm, decodedVal)
                        urls.putIfAbsent(labelNorm, cleanAbs)
                        urls.putIfAbsent(labelNorm.replace(Regex("""\s+"""), "-"), cleanAbs)
                    }
                    values.putIfAbsent(valNorm, decodedVal)
                    urls.putIfAbsent(valNorm, cleanAbs)
                }
                continue
            }

            val pathMatch = Regex("""/(?:generos?|genres?)/([^/?#]+)""", RegexOption.IGNORE_CASE)
                .find(cleanAbs)
            if (pathMatch != null) {
                val seg = runCatching {
                    java.net.URLDecoder.decode(pathMatch.groupValues[1], "UTF-8").trim()
                }.getOrDefault(pathMatch.groupValues[1].trim())
                val segNorm = stripAccentsLower(seg)
                if (segNorm.isNotBlank() && segNorm !in setOf("todos", "all", "page")) {
                    urls.putIfAbsent(segNorm, cleanAbs)
                    if (labelNorm.isNotBlank() && labelNorm.length <= 40 && labelNorm !in setOf("todos", "all", "generos", "genero")) {
                        urls.putIfAbsent(labelNorm, cleanAbs)
                        urls.putIfAbsent(labelNorm.replace(Regex("""\s+"""), "-"), cleanAbs)
                    }
                }
            }
        }
        return Triple(urls, values, detectedParam)
    }

    fun parseDirectoryFilterOptions(html: String): DirectoryFilterOptions {
        if (html.isBlank()) return DirectoryFilterOptions()
        val doc = Jsoup.parse(html, BASE_URL)
        val types = linkedMapOf<String, String>()
        val statuses = linkedMapOf<String, String>()
        val genres = linkedMapOf<String, String>()

        var typeParam = "type"
        val typeSelect = doc.selectFirst(
            "select[name='type'], select[name='tipo'], select[name='format'], select#type, select#tipo, select[id*='type'], select[id*='tipo']"
        )
        if (typeSelect != null) {
            typeSelect.attr("name").trim().takeIf { it.isNotBlank() }?.let { typeParam = it }
            typeSelect.select("option").forEach { opt ->
                val v = opt.attr("value").trim()
                val label = opt.text().trim().lowercase()
                if (v.isNotBlank() && label.isNotBlank()) types[label] = v
            }
        }

        var statusParam = "status"
        val statusSelect = doc.selectFirst(
            "select[name='status'], select[name='estado'], select#status, select#estado, select[id*='status'], select[id*='estado']"
        )
        if (statusSelect != null) {
            statusSelect.attr("name").trim().takeIf { it.isNotBlank() }?.let { statusParam = it }
            statusSelect.select("option").forEach { opt ->
                val v = opt.attr("value").trim()
                val label = opt.text().trim().lowercase()
                if (v.isNotBlank() && label.isNotBlank()) statuses[label] = v
            }
        }

        var genreParam = "genre"
        var hasExplicitGenreParam = false
        val genreSelect = doc.selectFirst(
            "select[name='genre'], select[name='genero'], select[name='genres'], select[name='generos'], " +
                "select[name='genre[]'], select[name='genero[]'], select[name='genres[]'], " +
                "select[name='category'], select[name='categoria'], " +
                "select#genre, select#genero, select#genres, select#genreFilter, select#generoFilter, " +
                "select[id*='genre'], select[id*='genero'], select[id*='Genre'], select[id*='Genero'], select[data-filter='genre'], select[data-filter='genero']"
        )
        if (genreSelect != null) {
            genreSelect.attr("name").trim().takeIf { it.isNotBlank() }?.let {
                genreParam = it
                hasExplicitGenreParam = true
            }
            genreSelect.select("option").forEach { opt ->
                val v = opt.attr("value").trim()
                val label = opt.text().trim().lowercase()
                if (v.isNotBlank() && label.isNotBlank() &&
                    label !in setOf("todos", "todos los géneros", "todos los generos", "all", "género", "genero", "seleccionar")
                ) {
                    genres[label] = v
                }
            }
        }

        // Checkbox / radio genre inputs
        val genreInputs = doc.select(
            "input[name='genre'], input[name='genero'], input[name='genres'], input[name='generos'], " +
                "input[name='genre[]'], input[name='genero[]'], input[name='genres[]'], " +
                "input[name='category'], input[name='categoria']"
        )
        if (genreInputs.isNotEmpty()) {
            if (!hasExplicitGenreParam) {
                genreInputs.first()?.attr("name")?.trim()?.takeIf { it.isNotBlank() }?.let {
                    genreParam = it
                    hasExplicitGenreParam = true
                }
            }
            genreInputs.forEach { input ->
                val v = input.attr("value").trim()
                val inputId = input.attr("id").trim()
                val labelText = input.closest("label")?.text()?.trim()
                    ?.ifBlank { null }
                    ?: if (inputId.isNotBlank()) doc.selectFirst("label[for='$inputId']")?.text()?.trim() else null
                    ?: input.attr("data-label").trim().ifBlank { input.attr("aria-label").trim() }
                val label = labelText.orEmpty().lowercase().trim()
                if (v.isNotBlank() && label.isNotBlank()) {
                    genres.putIfAbsent(label, v)
                }
            }
        }

        // Custom button/chip data-genre controls
        doc.select("[data-genre], [data-genero], button[data-filter='genre'], button[data-filter='genero']").forEach { el ->
            val v = el.attr("data-genre").trim()
                .ifBlank { el.attr("data-genero").trim() }
                .ifBlank { el.attr("data-value").trim() }
            val label = el.text().trim().lowercase()
            if (v.isNotBlank() && label.isNotBlank() && label.length <= 40 &&
                label !in setOf("todos", "all", "limpiar", "generos", "géneros")
            ) {
                genres.putIfAbsent(label, v)
            }
        }

        // Anchor-based genre links (either /genero/<slug> or /directorio?<param>=<value>)
        val (linkUrls, linkValues, linkParam) = extractGenreLinksFromDoc(doc)
        if (!hasExplicitGenreParam && !linkParam.isNullOrBlank()) {
            genreParam = linkParam
        }
        linkValues.forEach { (k, v) -> genres.putIfAbsent(k, v) }

        return DirectoryFilterOptions(
            typeParamName = typeParam,
            statusParamName = statusParam,
            genreParamName = genreParam,
            typeValues = types,
            statusValues = statuses,
            genreValues = genres,
            genreUrls = linkUrls
        )
    }

    fun htmlReflectsActiveGenre(html: String, candidateKeys: List<String>): Boolean {
        if (html.isBlank() || candidateKeys.isEmpty()) return false
        val normKeys = candidateKeys
            .map { stripAccentsLower(it).replace("-", " ").replace(Regex("""\s+"""), " ").trim() }
            .filter { it.length >= 3 }
            .distinct()
        if (normKeys.isEmpty()) return false
        val slugKeys = normKeys.map { it.replace(" ", "-") }.distinct()

        val doc = Jsoup.parse(html, BASE_URL)

        // 1. Check selected <option selected> in any genre select
        val selectedOpts = doc.select(
            "select[name*='genre'] option[selected], select[name*='genero'] option[selected], " +
                "select[id*='genre'] option[selected], select[id*='genero'] option[selected], " +
                "select[id*='Genre'] option[selected], select[id*='Genero'] option[selected]"
        )
        for (opt in selectedOpts) {
            val v = stripAccentsLower(opt.attr("value")).replace("-", " ").trim()
            val t = stripAccentsLower(opt.text()).replace("-", " ").trim()
            if (v.isNotBlank() && (v in normKeys || t in normKeys || opt.attr("value").trim().lowercase() in slugKeys)) {
                return true
            }
        }

        // 2. Check checked checkbox/radio in genre inputs
        val checkedInputs = doc.select(
            "input[name*='genre'][checked], input[name*='genero'][checked]"
        )
        for (inp in checkedInputs) {
            val v = stripAccentsLower(inp.attr("value")).replace("-", " ").trim()
            val lbl = stripAccentsLower(inp.closest("label")?.text().orEmpty()).replace("-", " ").trim()
            if (v.isNotBlank() && (v in normKeys || lbl in normKeys)) return true
        }

        // 3. Check page <title> or <h1> mentioning the genre
        val titleNorm = stripAccentsLower(doc.title()).replace("-", " ")
        val h1Norm = stripAccentsLower(doc.selectFirst("main h1, h1")?.text().orEmpty()).replace("-", " ")
        for (k in normKeys) {
            val wordRegex = Regex("""\b${Regex.escape(k)}\b""")
            if (wordRegex.containsMatchIn(titleNorm) || wordRegex.containsMatchIn(h1Norm)) {
                return true
            }
        }
        return false
    }

    // -------------------------------------------------------------------------
    // ANIME DETAIL
    // -------------------------------------------------------------------------

    fun parseAnimeDetail(slug: String, html: String): AnimeDetail {
        val cleanSlug = slug.trim().trim('/')
        if (html.isBlank()) {
            return AnimeDetail(
                slug = cleanSlug,
                animeId = "",
                title = formatSlugTitle(cleanSlug),
                coverUrl = defaultCoverUrl(cleanSlug),
                synopsis = "",
                provider = AnimeProvider.ANIMEGRATIS
            )
        }
        val doc = Jsoup.parse(html, BASE_URL)

        val title = doc.selectFirst("h1")?.text()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("meta[property='og:title']")?.attr("content")?.trim()
                ?.let(::cleanTitleSuffix)
                ?.takeIf { it.isNotBlank() }
            ?: formatSlugTitle(cleanSlug)

        val altTitle = extractAlternativeTitle(doc)

        val coverUrl = extractDetailCoverUrl(doc, cleanSlug)

        val synopsis = extractSynopsis(doc)

        val badgeTexts = doc.select(
            "span.card-badge, span.badge, [class*='badge'], main header span, .anime-meta span, .metadata span"
        ).map { it.text().trim() }.filter { it.isNotBlank() }.distinct()

        val status = badgeTexts.firstOrNull { b ->
            val l = b.lowercase()
            l.contains("emisión") || l.contains("emision") || l.contains("finalizado") ||
                l.contains("próximamente") || l.contains("proximamente") || l.contains("estreno")
        }.orEmpty()

        val type = badgeTexts.firstOrNull { b ->
            val l = b.lowercase()
            l == "serie" || l == "series" || l == "tv" || l == "anime" ||
                l.contains("película") || l.contains("pelicula") || l == "movie" ||
                l == "ova" || l == "ona" || l == "especial" || l == "special"
        }.orEmpty()

        val airedInfo = badgeTexts.firstOrNull { b ->
            Regex("""\b(?:19|20)\d{2}\b""").containsMatchIn(b)
        }.orEmpty()

        val genres = doc.select(
            "a[href*='genre='], a[href*='genero='], a[href*='/genero/'], a[href*='/generos/'], .genre-badge, [data-genre]"
        ).map { it.text().trim() }
            .filter { it.length in 2..32 && !isGenericActionLabel(it) }
            .distinctBy { it.lowercase() }

        val audioImgHints = doc.select("main img[src], main img[alt]").joinToString(" ") {
            "${it.attr("src")} ${it.attr("alt")}"
        }
        val audioTabHints = doc.select("button, a, [data-audio], [data-lang], [data-idioma], [role='tab']")
            .joinToString(" ") { "${it.text()} ${it.attr("data-audio")} ${it.attr("data-lang")} ${it.attr("data-idioma")}" }
        val fullMetaText = buildString {
            append(cleanSlug).append(' ')
            append(title).append(' ')
            append(altTitle).append(' ')
            append(badgeTexts.joinToString(" ")).append(' ')
            append(audioImgHints).append(' ')
            append(audioTabHints.take(1200)).append(' ')
            append(doc.selectFirst("meta[name='description']")?.attr("content").orEmpty()).append(' ')
            append(synopsis)
        }.lowercase()

        val hasCastellano = fullMetaText.contains("castellano") ||
            fullMetaText.contains("español de españa") ||
            fullMetaText.contains("espanol de espana")
        val hasDub = fullMetaText.contains("latino") ||
            fullMetaText.contains("doblado") ||
            fullMetaText.contains("doblaje") ||
            fullMetaText.contains("audio español") ||
            fullMetaText.contains("audio espanol") ||
            fullMetaText.contains("mx.svg") ||
            fullMetaText.contains("mx.png") ||
            Regex("""\bdob\b|\bdub\b""").containsMatchIn(fullMetaText) ||
            hasCastellano
        val hasSub = fullMetaText.contains("subtitulado") ||
            fullMetaText.contains("sub español") ||
            fullMetaText.contains("sub espanol") ||
            fullMetaText.contains("japonés") ||
            fullMetaText.contains("japones") ||
            !hasDub ||
            true // animegratis.net titles include subtitulado alongside dub in almost all pages

        val episodes = parseDirectEpisodeLinks(cleanSlug, doc)
        val totalEpisodesText = when {
            episodes.isNotEmpty() -> "${episodes.size} episodios"
            else -> badgeTexts.firstOrNull { Regex("""\d+\s*(?:eps?|episodios?)""", RegexOption.IGNORE_CASE).containsMatchIn(it) }.orEmpty()
        }

        val pageRanges = if (episodes.size > 24) {
            val totalPages = ((episodes.size - 1) / 24) + 1
            (1..totalPages).map { p ->
                val start = (p - 1) * 24 + 1
                val end = minOf(p * 24, episodes.size)
                EpisodePageRange(page = p, label = "$start - $end")
            }
        } else {
            emptyList()
        }

        val relations = parseRelations(cleanSlug, doc)

        return AnimeDetail(
            slug = cleanSlug,
            animeId = "",
            title = cleanTitleSuffix(title),
            alternativeTitle = altTitle,
            coverUrl = coverUrl,
            synopsis = synopsis,
            status = status,
            type = type,
            airedInfo = airedInfo,
            totalEpisodesText = totalEpisodesText,
            genres = genres,
            episodes = episodes,
            pageRanges = pageRanges,
            relations = relations,
            provider = AnimeProvider.ANIMEGRATIS,
            hasSub = hasSub,
            hasDub = hasDub,
            hasCastellano = hasCastellano
        )
    }

    private fun extractAlternativeTitle(doc: Document): String {
        val heading = doc.select("h2, h3, h4, dt, strong").firstOrNull { el ->
            val t = el.text().trim().lowercase()
            t.contains("otros títulos") || t.contains("otros titulos") ||
                t.contains("título alternativo") || t.contains("titulo alternativo") ||
                t.contains("sinónimos") || t.contains("sinonimos")
        }
        val siblingText = heading?.nextElementSibling()?.text()?.trim().orEmpty()
        if (siblingText.isNotBlank() && siblingText.length <= 200) return siblingText
        return ""
    }

    private fun extractSynopsis(doc: Document): String {
        val heading = doc.select("h2, h3, h4").firstOrNull { el ->
            el.text().trim().lowercase().startsWith("sinopsis")
        }
        if (heading != null) {
            val nextP = heading.nextElementSibling()?.takeIf { it.tagName() == "p" || it.tagName() == "div" }
                ?.text()?.trim().orEmpty()
            if (nextP.length >= 25) return nextP
            val parentP = heading.parent()?.select("p")
                ?.maxByOrNull { it.text().length }
                ?.text()?.trim().orEmpty()
            if (parentP.length >= 25) return parentP
        }
        val metaDesc = doc.selectFirst("meta[name='description']")?.attr("content")?.trim().orEmpty()
        if (metaDesc.isNotBlank()) return metaDesc
        val ogDesc = doc.selectFirst("meta[property='og:description']")?.attr("content")?.trim().orEmpty()
        return ogDesc
    }

    private fun parseDirectEpisodeLinks(slug: String, doc: Document): List<EpisodeItem> {
        val episodesByNum = linkedMapOf<Int, EpisodeItem>()
        val selectors = listOf(
            "#episodes-grid a.episode-link[href*='/episodio-']",
            "#episodes-grid a[href*='/episodio-']",
            "div.episode-card a[href*='/episodio-']",
            "a.episode-link[href*='/episodio-']",
            "a[href*='/anime/$slug/episodio-']",
            "a[href*='/episodio-']"
        )

        for (selector in selectors) {
            val links = doc.select(selector)
            if (links.isEmpty()) continue
            links.forEach { link ->
                val href = normalizeUrl(link.attr("href"))
                val (epSlug, epNum) = extractEpisodeFromUrl(href) ?: return@forEach
                if (selector == "a[href*='/episodio-']" && !epSlug.equals(slug, ignoreCase = true)) {
                    return@forEach
                }
                if (episodesByNum.containsKey(epNum)) return@forEach

                val card = link.closest("div.episode-card, article, li") ?: link
                val rawLabel = link.selectFirst(".episode-title, .title, h3, h4, span")?.text()?.trim().orEmpty()
                val label = when {
                    rawLabel.contains("episodio", true) || rawLabel.contains("ep", true) -> rawLabel
                    else -> "Episodio $epNum"
                }
                val thumb = extractImageUrl(link)
                    .ifBlank { extractImageUrl(card) }
                    .ifBlank { defaultEpisodeThumbUrl(epSlug, epNum) }

                episodesByNum[epNum] = EpisodeItem(
                    number = epNum,
                    label = label,
                    url = episodePageUrl(epSlug, epNum),
                    thumbnailUrl = thumb,
                    provider = AnimeProvider.ANIMEGRATIS
                )
            }
            if (episodesByNum.isNotEmpty()) break
        }

        return episodesByNum.values.sortedBy { it.number }
    }

    private fun parseRelations(currentSlug: String, doc: Document): List<AnimeRelation> {
        val heading = doc.select("h2, h3, h4").firstOrNull { el ->
            val t = el.text().trim().lowercase()
            t.contains("la saga de") || t.contains("saga") ||
                t.contains("relacionados") || t.contains("cronología") ||
                t.contains("cronologia") || t.contains("temporadas")
        } ?: return emptyList()

        val container = findHeadingSectionContainer(heading)
        val relations = mutableListOf<AnimeRelation>()
        val seen = linkedSetOf<String>()
        container.select("a[href*='/anime/']").forEachIndexed { idx, link ->
            val href = normalizeUrl(link.attr("href"))
            if (href.contains("/episodio-", true)) return@forEachIndexed
            val relSlug = extractSlugFromAnimeUrl(href) ?: return@forEachIndexed
            if (!seen.add(relSlug)) return@forEachIndexed

            val card = link.closest("div.anime-card, article, li") ?: link
            val title = card.selectFirst("h3, h4, h5, .title")?.text()?.trim()
                ?.takeIf { it.isNotBlank() && !isGenericActionLabel(it) }
                ?: link.text().trim().takeIf { it.isNotBlank() && !isGenericActionLabel(it) }
                ?: formatSlugTitle(relSlug)
            val cover = extractImageUrl(card).ifBlank { defaultCoverUrl(relSlug) }
            val badge = card.selectFirst("span.card-badge, span.badge, .relation-type")?.text()?.trim()
                ?.takeIf { it.isNotBlank() } ?: "Saga"
            val yearHint = Regex("""\b((?:19|20)\d{2})\b""").find(card.text())?.groupValues?.get(1)?.toIntOrNull()

            relations.add(
                AnimeRelation(
                    slug = relSlug,
                    title = cleanTitleSuffix(title),
                    coverUrl = cover,
                    relationType = badge,
                    chronologyOrder = idx + 1,
                    yearHint = yearHint,
                    isCurrent = relSlug.equals(currentSlug, ignoreCase = true),
                    provider = AnimeProvider.ANIMEGRATIS
                )
            )
        }
        return relations
    }

    data class EpisodePageResult(
        val episodes: List<EpisodeItem>,
        val hasNextPage: Boolean = false,
        val lastPage: Int? = null
    )

    fun parseEpisodesJsonOrHtml(slug: String, responseBody: String): List<EpisodeItem> =
        parseEpisodesPageResult(slug, responseBody).episodes

    fun parseEpisodesPageResult(slug: String, responseBody: String): EpisodePageResult {
        if (responseBody.isBlank()) return EpisodePageResult(emptyList())
        val doc = Jsoup.parse(responseBody, BASE_URL)
        return EpisodePageResult(episodes = parseDirectEpisodeLinks(slug, doc), hasNextPage = false)
    }

    // -------------------------------------------------------------------------
    // EPISODE SERVERS & NEXT EPISODE
    // -------------------------------------------------------------------------

    fun parseEpisodeServers(html: String, episodeUrl: String): List<VideoServer> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parse(html, BASE_URL)
        val servers = mutableListOf<VideoServer>()
        val urlToIndex = linkedMapOf<String, Int>()

        fun addServer(rawName: String, rawUrl: String, vararg audioHints: String) {
            val decoded = decodePossibleEmbedUrl(rawUrl)
            if (decoded.isBlank() || isIgnoredIframeUrl(decoded)) return
            val audioType = detectAudioTypeInPriorityOrder(*audioHints, rawName)
            val hostLabel = inferServerName(rawName, decoded)
            val urlKey = decoded.trim().lowercase()
            val existingIdx = urlToIndex[urlKey]
            if (existingIdx != null) {
                val existing = servers[existingIdx]
                val upgradedAudio = if (existing.audioType.isBlank() && audioType.isNotBlank()) audioType else existing.audioType
                val upgradedName = if ((existing.name.isBlank() || existing.name.equals("Servidor", true)) &&
                    hostLabel.isNotBlank() && !hostLabel.equals("Servidor", true)
                ) {
                    hostLabel
                } else {
                    existing.name
                }
                if (upgradedAudio != existing.audioType || upgradedName != existing.name) {
                    servers[existingIdx] = existing.copy(name = upgradedName, audioType = upgradedAudio)
                }
                return
            }
            urlToIndex[urlKey] = servers.size
            servers.add(
                VideoServer(
                    name = hostLabel,
                    rawUrl = rawUrl.trim(),
                    decodedEmbedUrl = decoded,
                    isInternalJkPlayer = false,
                    audioType = audioType
                )
            )
        }

        // 1. Astro islands props="..." (structured [0, val] / [1, arr] tuple serialization first)
        doc.select("astro-island[props]").forEach { island ->
            val rawProps = Parser.unescapeEntities(island.attr("props"), false)
            val structured = extractServersFromAstroProps(rawProps)
            if (structured.isNotEmpty()) {
                structured.forEach { (name, url, audio) ->
                    addServer(name, url, audio)
                }
            } else {
                extractUrlsFromScriptOrJson(rawProps).forEach { (name, url, audio) ->
                    addServer(name, url, audio)
                }
            }
        }

        // 2. Structured JSON <script type="application/json"> blocks
        doc.select("script[type*='json']:not([src])").forEach { script ->
            val body = script.data()
            if (body.length < 16) return@forEach
            val structured = extractServersFromJsonString(body)
            structured.forEach { (name, url, audio) ->
                addServer(name, url, audio)
            }
        }

        // 3. Server selector buttons/tabs with data-* attributes (own attrs before ancestor attrs)
        val dataAttrs = listOf(
            "data-video", "data-embed", "data-src", "data-url",
            "data-player", "data-iframe", "data-link", "data-stream"
        )
        doc.select("[data-video], [data-embed], [data-src], [data-url], [data-player], [data-iframe], [data-link], [data-stream]")
            .forEach { el ->
                if (el.tagName() == "img" || el.tagName() == "source" || el.tagName() == "script" || el.tagName() == "iframe") return@forEach
                val attrVal = dataAttrs.firstNotNullOfOrNull { attr ->
                    el.attr(attr).trim().takeIf { it.isNotBlank() }
                } ?: return@forEach
                if (!looksLikeStreamOrEncodedUrl(attrVal)) return@forEach
                val ownHints = listOf(
                    el.attr("data-lang"),
                    el.attr("data-audio"),
                    el.attr("data-idioma"),
                    el.attr("data-language"),
                    el.attr("data-type"),
                    el.attr("title"),
                    el.text().trim()
                )
                val ancestorHints = mutableListOf<String>()
                var p = el.parent()
                var depth = 0
                while (p != null && depth < 4) {
                    val pAudio = "${p.attr("data-lang")} ${p.attr("data-audio")} ${p.attr("data-idioma")} ${p.attr("data-language")} ${p.attr("data-tab")}".trim()
                    if (pAudio.isNotBlank()) ancestorHints.add(pAudio)
                    if (p.id().isNotBlank()) ancestorHints.add(p.id())
                    p = p.parent()
                    depth++
                }
                val label = el.attr("data-server").ifBlank {
                    el.attr("data-name").ifBlank { el.text().trim() }
                }
                addServer(label, attrVal, *(ownHints + ancestorHints).toTypedArray())
            }

        // 4. Inline <script> blocks with JS server lists / embed URLs
        doc.select("script:not([src])").forEach { script ->
            if (script.attr("type").contains("json", ignoreCase = true)) return@forEach
            val body = script.data()
            if (body.length < 16) return@forEach
            extractUrlsFromScriptOrJson(body).forEach { (name, url, audio) ->
                addServer(name, url, audio)
            }
        }

        // 5. Fallback: language-grouped panels/buttons with onclick="...https://..."
        doc.select("[onclick*='http'], [onclick*='aHR0c']").forEach { el ->
            val onclick = el.attr("onclick")
            val urlMatch = Regex("""['"]((?:https?:)?//[^'"]{10,300}|aHR0c[A-Za-z0-9+/=_-]{10,})['"]""").find(onclick)
            if (urlMatch != null) {
                addServer(
                    el.text().trim(),
                    urlMatch.groupValues[1],
                    el.attr("data-lang"),
                    el.attr("data-audio"),
                    el.attr("data-idioma"),
                    el.text(),
                    el.parent()?.attr("data-lang").orEmpty(),
                    el.parent()?.attr("data-audio").orEmpty(),
                    el.parent()?.id().orEmpty()
                )
            }
        }

        // 6. Direct <iframe> embeds last (upgrades nothing if structured source already tagged it)
        doc.select("iframe[src], iframe[data-src]").forEach { iframe ->
            val src = iframe.attr("src").trim().ifBlank { iframe.attr("data-src").trim() }
            if (src.isNotBlank()) {
                addServer(
                    iframe.attr("title"),
                    src,
                    iframe.attr("data-lang"),
                    iframe.attr("data-audio"),
                    iframe.attr("title"),
                    iframe.id(),
                    iframe.parent()?.id().orEmpty()
                )
            }
        }

        return servers
    }

    /**
     * Finds alternate language URLs linked directly from an episode page
     * (e.g., tabs like ?lang=latino, ?audio=latino, ?idioma=castellano, or /episodio-1-latino).
     */
    fun parseAlternateLanguageEpisodeUrls(html: String, currentUrl: String): List<Pair<String, String>> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parse(html, BASE_URL)
        val currentClean = currentUrl.trim().trimEnd('/').lowercase()
        val results = mutableListOf<Pair<String, String>>()
        val seen = linkedSetOf(currentClean)

        doc.select("a[href]").forEach { a ->
            if (a.closest("nav, footer") != null) return@forEach
            val href = normalizeUrl(a.attr("href"))
            val hrefLower = href.trimEnd('/').lowercase()
            if (hrefLower.isBlank() || hrefLower in seen) return@forEach
            if (!hrefLower.contains("episodio-")) return@forEach

            val textAndAttrs = "${a.text()} ${a.attr("data-lang")} ${a.attr("data-audio")} ${a.attr("data-idioma")} ${a.attr("title")} $hrefLower"
            val isLangParam = Regex("""[?&](?:lang|language|audio|idioma|dub|version)=([^&]+)""").containsMatchIn(hrefLower)
            val isLangSlug = Regex("""episodio-\d+-(?:latino|doblado|castellano|sub|dub|esp)""").containsMatchIn(hrefLower) ||
                Regex("""/anime/[^/]+-(?:latino|doblado|castellano)/episodio-""").containsMatchIn(hrefLower)
            if (!isLangParam && !isLangSlug) return@forEach

            val audio = detectAudioType(textAndAttrs)
            if (audio.isNotBlank() && seen.add(hrefLower)) {
                results.add(audio to href)
            }
        }
        return results.take(3)
    }

    private fun extractServersFromAstroProps(rawProps: String): List<Triple<String, String, String>> {
        val root = runCatching { lenientJson.parseToJsonElement(rawProps) }.getOrNull() ?: return emptyList()
        val unwrapped = unwrapAstroValue(root)
        val out = mutableListOf<Triple<String, String, String>>()
        collectServersFromJsonElement(unwrapped, inheritedAudio = "", out = out)
        return out
    }

    private fun extractServersFromJsonString(rawJson: String): List<Triple<String, String, String>> {
        val root = runCatching { lenientJson.parseToJsonElement(rawJson.trim()) }.getOrNull() ?: return emptyList()
        val out = mutableListOf<Triple<String, String, String>>()
        collectServersFromJsonElement(root, inheritedAudio = "", out = out)
        return out
    }

    private fun unwrapAstroValue(el: JsonElement): JsonElement {
        return when (el) {
            is JsonArray -> {
                if (el.size == 2) {
                    val tag = runCatching { el[0].jsonPrimitive.intOrNull }.getOrNull()
                    val payload = el[1]
                    when (tag) {
                        0 -> unwrapAstroValue(payload)
                        1 -> if (payload is JsonArray) JsonArray(payload.map(::unwrapAstroValue)) else unwrapAstroValue(payload)
                        else -> JsonArray(el.map(::unwrapAstroValue))
                    }
                } else {
                    JsonArray(el.map(::unwrapAstroValue))
                }
            }
            is JsonObject -> JsonObject(el.mapValues { (_, v) -> unwrapAstroValue(v) })
            else -> el
        }
    }

    private fun collectServersFromJsonElement(
        el: JsonElement,
        inheritedAudio: String,
        out: MutableList<Triple<String, String, String>>,
        depth: Int = 0
    ) {
        if (depth > 8) return
        when (el) {
            is JsonArray -> {
                el.forEach { child ->
                    collectServersFromJsonElement(child, inheritedAudio, out, depth + 1)
                }
            }
            is JsonObject -> {
                val objAudioRaw = el.str("lang", "language", "audio", "idioma", "version", "category", "type")
                val objBoolAudio = when {
                    el.bool("isCastellano", "is_castellano", "castellano") == true -> "castellano"
                    el.bool("isDub", "is_dub", "dubbed", "latino", "is_latino", "doblado") == true -> "dub"
                    el.bool("isSub", "is_sub", "subbed", "subtitulado") == true -> "sub"
                    else -> ""
                }
                val resolvedObjAudio = detectAudioTypeInPriorityOrder(objAudioRaw, objBoolAudio, inheritedAudio)
                val candidateUrl = el.str("url", "embed", "embedUrl", "embed_url", "src", "video", "videoUrl", "video_url", "link", "iframe", "player", "code")
                val name = el.str("name", "server", "serverName", "server_name", "title", "label", "provider", "host")
                if (candidateUrl.isNotBlank() && looksLikeStreamOrEncodedUrl(candidateUrl)) {
                    out.add(Triple(name, candidateUrl, resolvedObjAudio))
                }
                el.forEach { (key, value) ->
                    val normalizedKey = key.lowercase().replace('_', ' ').replace('-', ' ')
                    val keyAudio = detectAudioType(normalizedKey).ifBlank {
                        when (key.lowercase()) {
                            "lat", "la", "es_la", "es-la", "esla", "dubbed", "dubs" -> "dub"
                            "es", "es_es", "es-es", "eses", "esp" -> "castellano"
                            "sub", "subs", "subbed", "jp", "ja", "raw", "original" -> "sub"
                            else -> ""
                        }
                    }
                    val nextAudio = keyAudio.ifBlank { resolvedObjAudio }
                    collectServersFromJsonElement(value, nextAudio, out, depth + 1)
                }
            }
            else -> {
                val prim = runCatching { el.jsonPrimitive.contentOrNull }.getOrNull().orEmpty()
                if (prim.length >= 12 && looksLikeStreamOrEncodedUrl(prim)) {
                    val lower = prim.lowercase()
                    if (!lower.contains("cdn.animegratis.net") && STREAM_HOST_HINTS.any { lower.contains(it) }) {
                        out.add(Triple("", prim, inheritedAudio))
                    }
                }
            }
        }
    }

    private fun extractUrlsFromScriptOrJson(raw: String): List<Triple<String, String, String>> {
        val found = mutableListOf<Triple<String, String, String>>()
        val unescaped = raw.replace("\\/", "/")

        // Match JSON objects containing url/embed/src/code + optional server/name/lang/audio
        val objRegex = Regex("""\{[^{}]{0,400}"(?:url|embed|embedUrl|embed_url|src|video|videoUrl|video_url|link|iframe|player)"\s*:\s*"([^"]+)"[^{}]{0,400}\}""")
        objRegex.findAll(unescaped).forEach { m ->
            val block = m.value
            val url = m.groupValues[1]
            if (!looksLikeStreamOrEncodedUrl(url)) return@forEach
            val name = Regex(""""(?:name|server|serverName|server_name|title|label|provider|host)"\s*:\s*"([^"]{1,40})"""")
                .find(block)?.groupValues?.get(1).orEmpty()
            val explicitAudio = Regex(""""(?:lang|language|audio|idioma|type|category|version)"\s*:\s*"([^"]{1,40})"""")
                .find(block)?.groupValues?.get(1).orEmpty()
            val audio = detectAudioType(explicitAudio).ifBlank {
                val backStart = (m.range.first - 140).coerceAtLeast(0)
                detectClosestPrecedingAudioType(unescaped.substring(backStart, m.range.first))
            }
            found.add(Triple(name, url, audio))
        }

        // Fallback: bare https:// embed URLs pointing to known streaming hosts (ONLY inspect preceding context!)
        val urlRegex = Regex("""https?://[^\s"'<>\\)\]]{12,300}""")
        urlRegex.findAll(unescaped).forEach { m ->
            val url = m.value.trimEnd(',', ';', '.')
            val lower = url.lowercase()
            if (lower.endsWith(".webp") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
                lower.endsWith(".png") || lower.endsWith(".svg") || lower.endsWith(".css") ||
                lower.endsWith(".js") || lower.endsWith(".woff2") || lower.contains("cdn.animegratis.net")
            ) return@forEach
            if (STREAM_HOST_HINTS.any { hint -> lower.contains(hint) } && !isIgnoredIframeUrl(lower)) {
                val startIdx = (m.range.first - 140).coerceAtLeast(0)
                val preceding = unescaped.substring(startIdx, m.range.first)
                val audio = detectClosestPrecedingAudioType(preceding)
                found.add(Triple("", url, audio))
            }
        }
        return found
    }

    private fun looksLikeStreamOrEncodedUrl(raw: String): Boolean {
        val t = raw.trim()
        if (t.length < 10) return false
        if (t.startsWith("http://") || t.startsWith("https://") || t.startsWith("//")) {
            val l = t.lowercase()
            if (l.endsWith(".webp") || l.endsWith(".png") || l.endsWith(".jpg") || l.endsWith(".jpeg") || l.endsWith(".css") || l.endsWith(".js")) {
                return false
            }
            return true
        }
        // Possible Base64 encoded http(s) URL (starts with aHR0c)
        return t.startsWith("aHR0c") || t.startsWith("Ly8")
    }

    private fun decodePossibleEmbedUrl(raw: String): String {
        val trimmed = raw.trim().replace("\\/", "/")
        if (trimmed.isBlank()) return ""
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed
        }
        if (trimmed.startsWith("//")) {
            return "https:$trimmed"
        }
        if (trimmed.startsWith("/")) {
            val lower = trimmed.lowercase()
            if (lower.contains("embed") || lower.contains("player") || lower.contains("reproductor")) {
                return "$BASE_URL$trimmed"
            }
            return ""
        }
        // Try URL-decoding or Base64 decoding
        val maybeB64 = runCatching {
            val decoded = String(Base64.getDecoder().decode(trimmed), Charsets.UTF_8).trim()
            if (decoded.startsWith("http://") || decoded.startsWith("https://") || decoded.startsWith("//")) {
                normalizeUrl(decoded)
            } else {
                ""
            }
        }.getOrDefault("")
        if (maybeB64.isNotBlank()) return maybeB64

        val maybeUrlDecoded = runCatching { URLDecoder.decode(trimmed, "UTF-8").trim() }.getOrDefault("")
        if (maybeUrlDecoded.startsWith("http://") || maybeUrlDecoded.startsWith("https://")) {
            return maybeUrlDecoded
        }
        return ""
    }

    private fun isIgnoredIframeUrl(url: String): Boolean {
        val lower = url.lowercase()
        if (lower.isBlank() || lower == BASE_URL || lower == "$BASE_URL/") return true
        return IGNORED_IFRAME_HINTS.any { lower.contains(it) }
    }

    private fun inferServerName(rawLabel: String, embedUrl: String): String {
        val cleanedLabel = rawLabel
            .replace(Regex("""\s+"""), " ")
            .trim()
            .takeIf { it.length in 2..28 && !it.startsWith("http", true) && !isGenericActionLabel(it) }
        if (cleanedLabel != null) return cleanedLabel

        val host = Regex("""https?://(?:www\.)?([^/:]+)""").find(embedUrl)?.groupValues?.get(1).orEmpty().lowercase()
        return when {
            host.contains("wish") -> "StreamWish"
            host.contains("moon") || host.contains("byse") -> "Filemoon"
            host.contains("hide") || host.contains("dhtpre") || host.contains("peytone") || host.contains("smoothpre") -> "VidHide"
            host.contains("mp4upload") -> "Mp4Upload"
            host.contains("ok.ru") -> "Ok.ru"
            host.contains("voe") -> "VOE"
            host.contains("streamtape") -> "StreamTape"
            host.contains("mixdrop") -> "MixDrop"
            host.contains("dood") || host.contains("ds2play") -> "DoodStream"
            host.contains("yourupload") -> "YourUpload"
            host.contains("mega.nz") -> "MEGA"
            host.contains("lulu") -> "LuluStream"
            host.contains("filelions") -> "FileLions"
            host.contains("uqload") -> "Uqload"
            host.contains("vk.com") || host.contains("vkvideo") -> "VK Video"
            host.isNotBlank() -> host.substringBefore('.').replaceFirstChar { it.uppercase() }
            else -> "Servidor"
        }
    }

    fun parseHasNextEpisode(html: String, slug: String, episodeNumber: Int): Boolean? {
        if (html.isBlank()) return null
        val doc = Jsoup.parse(html, BASE_URL)
        val nextNum = episodeNumber + 1
        val exactNext = doc.selectFirst("a[href*='/episodio-$nextNum']")
        if (exactNext != null) return true
        val relNext = doc.selectFirst("a[rel='next']")
        if (relNext != null && relNext.attr("href").contains("episodio-", true)) return true
        val textNext = doc.select("a[href*='/episodio-']").firstOrNull { a ->
            val t = a.text().trim().lowercase()
            t.contains("siguiente") || t.contains("próximo") || t.contains("proximo") || t.contains("next")
        }
        if (textNext != null) return true
        return false
    }

    // -------------------------------------------------------------------------
    // SCHEDULE (HORARIO)
    // -------------------------------------------------------------------------

    fun parseSchedule(html: String): AnimeSchedule {
        val daySpecs = listOf(
            Triple("lunes", "Lunes", listOf("dia-lunes", "lunes")),
            Triple("martes", "Martes", listOf("dia-martes", "martes")),
            Triple("miercoles", "Miércoles", listOf("dia-miercoles", "miercoles", "miércoles")),
            Triple("jueves", "Jueves", listOf("dia-jueves", "jueves")),
            Triple("viernes", "Viernes", listOf("dia-viernes", "viernes")),
            Triple("sabado", "Sábado", listOf("dia-sabado", "sabado", "sábado")),
            Triple("domingo", "Domingo", listOf("dia-domingo", "domingo"))
        )
        if (html.isBlank()) {
            return AnimeSchedule(
                provider = AnimeProvider.ANIMEGRATIS,
                days = daySpecs.map { ScheduleDay(it.first, it.second, emptyList()) }
            )
        }
        val doc = Jsoup.parse(html, BASE_URL)
        val days = daySpecs.map { (dayKey, dayLabel, ids) ->
            val container = ids.firstNotNullOfOrNull { id ->
                doc.getElementById(id) ?: doc.selectFirst("[data-day='$id'], [data-dia='$id']")
            } ?: doc.select("h2, h3").firstOrNull { h ->
                val t = h.text().trim().lowercase()
                t == dayLabel.lowercase() || t == dayKey
            }?.let { findHeadingSectionContainer(it) }

            val items = mutableListOf<ScheduleItem>()
            val seen = linkedSetOf<String>()
            if (container != null) {
                val cards = container.select("ul[data-day-list] li[data-card], li[data-card], article, div.anime-card")
                val nodesToScan = if (cards.isNotEmpty()) cards else container.select("a[href*='/anime/']")
                nodesToScan.forEach { node ->
                    val link = if (node.tagName() == "a") node else node.selectFirst("a[href*='/anime/']")
                    val href = normalizeUrl(link?.attr("href").orEmpty())
                    val slug = extractSlugFromAnimeUrl(href)
                        ?: extractEpisodeFromUrl(href)?.first
                        ?: return@forEach
                    if (!seen.add(slug)) return@forEach

                    val title = node.selectFirst("h3, h4, h5, .title, strong")?.text()?.trim()
                        ?.takeIf { it.isNotBlank() && !isGenericActionLabel(it) }
                        ?: link?.attr("title")?.trim()?.takeIf { it.isNotBlank() }
                        ?: link?.text()?.trim()?.takeIf { it.isNotBlank() && !isGenericActionLabel(it) }
                        ?: formatSlugTitle(slug)

                    val cover = extractImageUrl(node).ifBlank { defaultCoverUrl(slug) }
                    val timeText = Regex("""\b\d{1,2}:\d{2}(?:\s*(?:AM|PM|UTC|CST|EST))?\b""", RegexOption.IGNORE_CASE)
                        .find(node.text())?.value.orEmpty()
                    val epLabel = Regex("""(?:Ep(?:isodio)?\.?\s*\d+)""", RegexOption.IGNORE_CASE)
                        .find(node.text())?.value.orEmpty()
                    val (hasSub, hasDub) = detectAudioFlags("${node.text()} $slug")

                    items.add(
                        ScheduleItem(
                            slug = slug,
                            title = cleanTitleSuffix(title),
                            url = animePageUrl(slug),
                            coverUrl = cover,
                            releaseTime = timeText,
                            episodeLabel = epLabel,
                            provider = AnimeProvider.ANIMEGRATIS,
                            hasSub = hasSub,
                            hasDub = hasDub
                        )
                    )
                }
            }
            ScheduleDay(dayKey = dayKey, dayLabel = dayLabel, items = items)
        }
        return AnimeSchedule(provider = AnimeProvider.ANIMEGRATIS, days = days)
    }

    // -------------------------------------------------------------------------
    // SHARED CARD & IMAGE HELPERS
    // -------------------------------------------------------------------------

    private fun parseAnimeSummaryElement(
        el: Element,
        isDubDirectory: Boolean = false,
        forcedSlug: String? = null
    ): AnimeSummary? {
        val anchor = if (el.tagName() == "a" && el.attr("href").contains("/anime/")) {
            el
        } else {
            el.selectFirst("h3 a[href*='/anime/']")
                ?: el.selectFirst("a[href*='/anime/']:not([href*='/episodio-'])")
                ?: el.selectFirst("a[href*='/anime/']")
        } ?: return null

        val href = normalizeUrl(anchor.attr("href"))
        val slug = forcedSlug
            ?: extractSlugFromAnimeUrl(href)
            ?: return null

        val title = el.selectFirst("h3 a, h3, h2 a, h2, h4, h5, .title")?.text()?.trim()
            ?.takeIf { it.isNotBlank() && !isGenericActionLabel(it) }
            ?: anchor.attr("title").trim().takeIf { it.isNotBlank() && !isGenericActionLabel(it) }
            ?: el.selectFirst("img")?.attr("alt")?.trim()
                ?.replace(Regex("""\s*(?:cover|portada|poster)$""", RegexOption.IGNORE_CASE), "")
                ?.takeIf { it.isNotBlank() && !isGenericActionLabel(it) }
            ?: anchor.text().trim().takeIf { it.isNotBlank() && !isGenericActionLabel(it) }
            ?: formatSlugTitle(slug)

        val cleanedTitle = cleanTitleSuffix(title)
        if (isSectionPlaceholderItem(cleanedTitle, slug)) return null

        val cover = extractImageUrl(el).ifBlank { defaultCoverUrl(slug) }
        val explicitBadges = el.select("span.card-badge, span.badge, [class*='badge']")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }
        val pillTexts = el.select("span, small, div, p")
            .mapNotNull { node ->
                val own = node.ownText().trim()
                own.takeIf { it.length in 2..28 && !it.equals(title, ignoreCase = true) }
            }
        val badges = (explicitBadges + pillTexts).distinct()
        val badgeJoined = badges.joinToString(" ")

        val type = badges.firstOrNull { b ->
            val l = b.lowercase()
            l in setOf("tv", "serie", "series", "anime", "ova", "ona", "especial", "special", "movie", "película", "pelicula", "film") ||
                l.contains("película") || l.contains("pelicula")
        }.orEmpty()

        val status = badges.firstOrNull { b ->
            val l = b.lowercase()
            l.contains("próxim") || l.contains("proxim") || l.contains("por estrenar") ||
                l.contains("sin emitir") || l.contains("not yet aired") || l.contains("upcoming") ||
                l.contains("emisión") || l.contains("emision") || l.contains("en curso") ||
                l.contains("airing") || l.contains("ongoing") ||
                l.contains("finaliz") || l.contains("concl") || l.contains("termin") ||
                l.contains("complet") || l.contains("finished") ||
                l == "estreno" || l == "tba"
        }.orEmpty()

        val epBadge = badges.firstOrNull { b ->
            Regex("""^(?:\d+\s*eps?|ep\.?\s*\d+)$""", RegexOption.IGNORE_CASE).containsMatchIn(b)
        }.orEmpty()

        val synopsis = el.selectFirst("p.line-clamp-2, p.line-clamp-3, p.synopsis, p")?.text()?.trim()
            ?.takeIf { it.length >= 16 && it != title }
            .orEmpty()

        val mediaAudioHints = el.select("img, svg").joinToString(" ") { m ->
            "${m.attr("alt")} ${m.attr("title")} ${m.attr("aria-label")} ${m.attr("src")} ${m.attr("data-src")}"
        }
        val chipAudioHints = el.select("span, small, [title], [aria-label], [data-audio], [data-lang], [data-idioma]")
            .mapNotNull { n ->
                val raw = "${n.ownText()} ${n.attr("title")} ${n.attr("aria-label")} ${n.attr("data-audio")} ${n.attr("data-lang")} ${n.attr("data-idioma")}".trim()
                raw.takeIf { it.isNotBlank() && it.length <= 48 }
            }
            .joinToString(" ")
        val (hasSub, hasDub) = detectAudioFlags(
            "$badgeJoined $chipAudioHints $mediaAudioHints $title $slug ${el.attr("data-audio")} ${el.attr("data-lang")} ${el.attr("data-idioma")}",
            isDubDirectory
        )

        return AnimeSummary(
            slug = slug,
            title = cleanTitleSuffix(title),
            url = animePageUrl(slug),
            coverUrl = cover,
            type = type,
            status = status,
            episodeBadge = epBadge,
            synopsisSnippet = synopsis,
            provider = AnimeProvider.ANIMEGRATIS,
            hasSub = hasSub,
            hasDub = hasDub,
            pairedSubSlug = if (hasSub) slug else "",
            pairedDubSlug = if (hasDub) slug else ""
        )
    }

    private fun isDecorativeImageUrl(raw: String): Boolean {
        val lower = raw.trim().lowercase()
        if (lower.isBlank() || lower.startsWith("data:") || lower.startsWith("javascript:")) return true
        return DECORATIVE_IMAGE_HINTS.any { hint -> lower.contains(hint) }
    }

    private fun unwrapImageProxyUrl(raw: String): String {
        val normalized = normalizeUrl(raw)
        if (normalized.isBlank()) return ""
        // Astro / Next image optimizer proxy: /_image?href=https%3A%2F%2F...
        if (normalized.contains("/_image?") || normalized.contains("/_next/image?")) {
            val paramMatch = Regex("""[?&](?:href|url)=([^&]+)""").find(normalized)
            val encoded = paramMatch?.groupValues?.get(1).orEmpty()
            if (encoded.isNotBlank()) {
                val decoded = runCatching { URLDecoder.decode(encoded, "UTF-8") }.getOrDefault("")
                val clean = normalizeUrl(decoded)
                if (clean.isNotBlank()) return clean
            }
        }
        return normalized
    }

    private fun extractCandidateUrlsFromImg(img: Element): List<String> {
        val srcsetBest = img.attr("srcset")
            .split(",")
            .mapNotNull { entry -> entry.trim().substringBefore(" ").trim().takeIf { it.isNotBlank() } }
            .lastOrNull()
            .orEmpty()
        val dataSrcsetBest = img.attr("data-srcset")
            .split(",")
            .mapNotNull { entry -> entry.trim().substringBefore(" ").trim().takeIf { it.isNotBlank() } }
            .lastOrNull()
            .orEmpty()
        return listOf(
            img.attr("data-src"),
            img.attr("data-lazy-src"),
            img.attr("data-original"),
            dataSrcsetBest,
            img.attr("src"),
            srcsetBest
        ).mapNotNull { cand ->
            val u = unwrapImageProxyUrl(cand)
            u.takeIf { it.isNotBlank() && !isDecorativeImageUrl(it) }
        }
    }

    private fun scoreImageCandidate(url: String, preferCover: Boolean, slugHint: String = ""): Int {
        val l = url.lowercase()
        var score = 0
        if (slugHint.isNotBlank() && l.contains("/anime/${slugHint.lowercase()}/")) score += 60
        if (l.contains("cdn.animegratis.net")) score += 35
        if (l.endsWith(".webp") || l.endsWith(".jpg") || l.endsWith(".jpeg") || l.endsWith(".png")) score += 10
        if (preferCover) {
            if (l.contains("cover") || l.contains("poster") || l.contains("portada")) score += 50
            if (l.contains("/images/")) score += 15
            if (l.contains("banner") || l.contains("backdrop") || l.contains("bg.")) score -= 25
            if (l.contains("/episodes/") || l.contains("thumb")) score -= 35
        } else {
            if (l.contains("thumb") || l.contains("/episodes/")) score += 30
            if (l.contains("cover") || l.contains("poster")) score += 20
        }
        return score
    }

    fun extractDetailCoverUrl(doc: Document, slug: String): String {
        val candidates = mutableListOf<String>()

        // 1. All <img> & <picture><source> inside main (or body if no main)
        val root = doc.selectFirst("main") ?: doc.body()
        root?.select("img")?.forEach { img ->
            if (img.closest("nav, footer, #episodes-grid, .episode-card") != null) return@forEach
            val w = img.attr("width").toIntOrNull()
            val h = img.attr("height").toIntOrNull()
            if ((w != null && w in 1..48) || (h != null && h in 1..48)) return@forEach
            candidates.addAll(extractCandidateUrlsFromImg(img))
        }
        root?.select("picture source[srcset]")?.forEach { source ->
            if (source.closest("nav, footer, #episodes-grid, .episode-card") != null) return@forEach
            val best = source.attr("srcset").split(",")
                .mapNotNull { it.trim().substringBefore(" ").trim().takeIf { s -> s.isNotBlank() } }
                .lastOrNull().orEmpty()
            val u = unwrapImageProxyUrl(best)
            if (u.isNotBlank() && !isDecorativeImageUrl(u)) candidates.add(u)
        }

        // 2. Priority cover containers anywhere in doc
        doc.select(".anime-cover img, .poster img, [class*='cover'] img, [class*='poster'] img").forEach { img ->
            if (img.closest("#episodes-grid, .episode-card") != null) return@forEach
            candidates.addAll(extractCandidateUrlsFromImg(img))
        }

        // 3. OpenGraph / Twitter meta image
        listOf("meta[property='og:image']", "meta[name='twitter:image']", "meta[property='og:image:secure_url']")
            .forEach { sel ->
                val raw = doc.selectFirst(sel)?.attr("content").orEmpty()
                val u = unwrapImageProxyUrl(raw)
                if (u.isNotBlank() && !isDecorativeImageUrl(u) && !u.contains("/og-default", true)) {
                    candidates.add(u)
                }
            }

        val best = candidates.distinct().maxByOrNull { scoreImageCandidate(it, preferCover = true, slugHint = slug) }
        if (!best.isNullOrBlank()) return best
        return defaultCoverUrl(slug)
    }

    fun extractImageUrl(el: Element, preferCover: Boolean = true): String {
        val candidates = mutableListOf<String>()
        val imgs = if (el.tagName() == "img") listOf(el) else el.select("img")
        for (img in imgs) {
            val w = img.attr("width").toIntOrNull()
            val h = img.attr("height").toIntOrNull()
            if ((w != null && w in 1..40) || (h != null && h in 1..40)) continue
            candidates.addAll(extractCandidateUrlsFromImg(img))
        }
        if (el.tagName() != "img") {
            el.select("picture source[srcset]").forEach { source ->
                val best = source.attr("srcset").split(",")
                    .mapNotNull { it.trim().substringBefore(" ").trim().takeIf { s -> s.isNotBlank() } }
                    .lastOrNull().orEmpty()
                val u = unwrapImageProxyUrl(best)
                if (u.isNotBlank() && !isDecorativeImageUrl(u)) candidates.add(u)
            }
        }
        val bestImg = candidates.distinct().maxByOrNull { scoreImageCandidate(it, preferCover = preferCover) }
        if (!bestImg.isNullOrBlank()) return bestImg

        val bgStyle = el.attr("style").ifBlank { el.selectFirst("[style*='background']")?.attr("style").orEmpty() }
        val bgMatch = Regex("""url\(['"]?([^'")]+)['"]?\)""").find(bgStyle)
        if (bgMatch != null) {
            val url = unwrapImageProxyUrl(bgMatch.groupValues[1])
            if (url.isNotBlank() && !isDecorativeImageUrl(url)) return url
        }
        val dataBg = el.attr("data-setbg").ifBlank { el.selectFirst("[data-setbg]")?.attr("data-setbg").orEmpty() }
        if (dataBg.isNotBlank()) {
            val url = unwrapImageProxyUrl(dataBg)
            if (url.isNotBlank() && !isDecorativeImageUrl(url)) return url
        }
        return ""
    }

    private fun JsonObject.str(vararg keys: String): String {
        for (k in keys) {
            val v = this[k]?.jsonPrimitive?.contentOrNull?.trim()
            if (!v.isNullOrBlank()) return v
        }
        return ""
    }

    private fun JsonObject.bool(vararg keys: String): Boolean? {
        for (k in keys) {
            val el: JsonElement = this[k] ?: continue
            val b = runCatching { el.jsonPrimitive.booleanOrNull }.getOrNull()
            if (b != null) return b
            val i = runCatching { el.jsonPrimitive.intOrNull }.getOrNull()
            if (i != null) return i != 0
        }
        return null
    }
}
