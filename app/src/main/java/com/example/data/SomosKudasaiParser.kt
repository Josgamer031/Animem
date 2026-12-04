package com.example.data

import com.example.model.AnimeNewsArticle
import com.example.model.AnimeNewsDetail
import com.example.model.AnimeNewsPage
import com.example.model.KitsuneJson
import com.example.model.NewsCategory
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

object SomosKudasaiParser {

    const val BASE_URL = "https://somoskudasai.com"

    private val isoDateFormats = listOf(
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss",
        "yyyy-MM-dd HH:mm:ss"
    )

    private val rfc822DateFormats = listOf(
        "EEE, dd MMM yyyy HH:mm:ss Z",
        "EEE, d MMM yyyy HH:mm:ss Z",
        "EEE, dd MMM yyyy HH:mm:ss z"
    )

    fun parseWpRestJson(
        jsonRaw: String,
        category: NewsCategory = NewsCategory.ALL,
        currentPage: Int = 1,
        perPage: Int = 20
    ): AnimeNewsPage {
        val root = runCatching { KitsuneJson.parseToJsonElement(jsonRaw.trim()) }.getOrNull()
        val array = root as? JsonArray ?: return AnimeNewsPage(emptyList(), category, currentPage, false)
        val articles = array.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val link = obj.stringField("link").let(::normalizeUrl)
            val titleHtml = obj["title"]?.asJsonObjectOrNull()?.stringField("rendered")
                ?: obj.stringField("title")
            val title = cleanHtmlText(titleHtml)
            if (link.isBlank() || title.isBlank()) return@mapNotNull null

            val id = obj["id"]?.jsonPrimitive?.intOrNull?.toString()
                ?: link.hashCode().toString()
            val excerptHtml = obj["excerpt"]?.asJsonObjectOrNull()?.stringField("rendered").orEmpty()
            val contentHtml = obj["content"]?.asJsonObjectOrNull()?.stringField("rendered").orEmpty()
            val summary = cleanHtmlText(excerptHtml).ifBlank {
                cleanHtmlText(contentHtml).take(220)
            }
            val dateRaw = obj.stringField("date_gmt").ifBlank { obj.stringField("date") }
            val (dateLabel, dateMillis) = parseDate(dateRaw)

            val embedded = obj["_embedded"]?.asJsonObjectOrNull()
            val author = embedded?.get("author")
                ?.asJsonArrayOrNull()
                ?.firstOrNull()
                ?.asJsonObjectOrNull()
                ?.stringField("name")
                ?.takeIf { it.isNotBlank() }
                ?: "SomosKudasai"

            val embeddedCategory = embedded?.get("wp:term")
                ?.asJsonArrayOrNull()
                ?.firstOrNull()
                ?.asJsonArrayOrNull()
                ?.firstOrNull()
                ?.asJsonObjectOrNull()
                ?.stringField("name")
                ?.let(::cleanHtmlText)
                .orEmpty()

            val featuredMediaUrl = embedded?.get("wp:featuredmedia")
                ?.asJsonArrayOrNull()
                ?.firstOrNull()
                ?.asJsonObjectOrNull()
                ?.let { media ->
                    media.stringField("source_url").ifBlank {
                        media["media_details"]?.asJsonObjectOrNull()
                            ?.get("sizes")?.asJsonObjectOrNull()
                            ?.get("large")?.asJsonObjectOrNull()
                            ?.stringField("source_url")
                            .orEmpty()
                    }
                }
                .orEmpty()

            val jetpackMedia = obj.stringField("jetpack_featured_media_url")
                .ifBlank { obj.stringField("featured_image_url") }

            val yoastImage = obj["yoast_head_json"]?.asJsonObjectOrNull()
                ?.get("og_image")?.asJsonArrayOrNull()
                ?.firstOrNull()?.asJsonObjectOrNull()
                ?.stringField("url")
                .orEmpty()

            val contentParagraphs = extractParagraphsFromHtml(contentHtml)
            val fallbackContentImg = if (featuredMediaUrl.isBlank() && jetpackMedia.isBlank() && yoastImage.isBlank() && contentHtml.isNotBlank()) {
                extractFirstImageFromHtml(contentHtml)
            } else {
                ""
            }

            val resolvedCategory = embeddedCategory.ifBlank {
                inferCategoryLabelFromUrl(link).ifBlank {
                    if (category != NewsCategory.ALL) category.label else "Noticias"
                }
            }

            val article = AnimeNewsArticle(
                id = id,
                title = title,
                summary = summary,
                url = link,
                imageUrl = normalizeUrl(
                    featuredMediaUrl
                        .ifBlank { jetpackMedia }
                        .ifBlank { yoastImage }
                        .ifBlank { fallbackContentImg }
                ),
                categoryLabel = resolvedCategory,
                author = cleanHtmlText(author),
                publishedLabel = dateLabel,
                publishedMillis = dateMillis,
                contentParagraphs = contentParagraphs
            )

            if (category == NewsCategory.ALL || matchesCategory(article, category)) article else null
        }

        return AnimeNewsPage(
            articles = articles.distinctBy { it.url },
            category = category,
            currentPage = currentPage,
            hasNextPage = array.size >= perPage
        )
    }

    fun parseRssFeed(
        xmlRaw: String,
        category: NewsCategory = NewsCategory.ALL,
        currentPage: Int = 1
    ): AnimeNewsPage {
        val doc = Jsoup.parse(xmlRaw, BASE_URL, Parser.xmlParser())
        val rssItems = doc.select("channel > item, item")
        val atomEntries = if (rssItems.isEmpty()) doc.select("feed > entry, entry") else emptyList()

        val articles = if (rssItems.isNotEmpty()) {
            rssItems.mapNotNull { item ->
                val title = cleanHtmlText(item.selectFirst("title")?.text().orEmpty())
                val link = normalizeUrl(item.selectFirst("link")?.text().orEmpty())
                if (title.isBlank() || link.isBlank()) return@mapNotNull null

                val pubDate = item.selectFirst("pubDate")?.text().orEmpty()
                val (dateLabel, dateMillis) = parseDate(pubDate)
                val author = cleanHtmlText(
                    item.selectFirst("dc\\:creator, creator")?.text().orEmpty()
                ).ifBlank { "SomosKudasai" }

                val categories = item.select("category").map { cleanHtmlText(it.text()) }.filter { it.isNotBlank() }
                val catLabel = categories.firstOrNull {
                    !it.equals("noticias", ignoreCase = true)
                } ?: categories.firstOrNull()
                    ?: inferCategoryLabelFromUrl(link).ifBlank {
                        if (category != NewsCategory.ALL) category.label else "Noticias"
                    }

                val descriptionHtml = item.selectFirst("description")?.text().orEmpty()
                val encodedHtml = item.selectFirst("content\\:encoded, encoded")?.text().orEmpty()
                val summary = cleanHtmlText(descriptionHtml).ifBlank {
                    cleanHtmlText(encodedHtml).take(220)
                }

                val mediaUrl = item.selectFirst("media\\:content, media\\:thumbnail, enclosure")
                    ?.let { el -> el.attr("url").ifBlank { el.attr("src") } }
                    .orEmpty()
                val htmlImage = extractFirstImageFromHtml(encodedHtml.ifBlank { descriptionHtml })
                val paragraphs = extractParagraphsFromHtml(encodedHtml.ifBlank { descriptionHtml })

                val article = AnimeNewsArticle(
                    id = link.substringAfterLast("/", link).ifBlank { link.hashCode().toString() },
                    title = title,
                    summary = summary,
                    url = link,
                    imageUrl = normalizeUrl(mediaUrl.ifBlank { htmlImage }),
                    categoryLabel = catLabel,
                    author = author,
                    publishedLabel = dateLabel,
                    publishedMillis = dateMillis,
                    contentParagraphs = paragraphs
                )

                if (category == NewsCategory.ALL || matchesCategory(article, category, categories)) {
                    article
                } else {
                    null
                }
            }
        } else {
            atomEntries.mapNotNull { entry ->
                val title = cleanHtmlText(entry.selectFirst("title")?.text().orEmpty())
                val link = normalizeUrl(
                    entry.selectFirst("link[rel=alternate][href], link[href]")?.attr("href").orEmpty()
                        .ifBlank { entry.selectFirst("id")?.text().orEmpty() }
                )
                if (title.isBlank() || link.isBlank() || !link.startsWith("http")) return@mapNotNull null
                val dateRaw = entry.selectFirst("published, updated")?.text().orEmpty()
                val (dateLabel, dateMillis) = parseDate(dateRaw)
                val contentHtml = entry.selectFirst("content")?.text().orEmpty()
                val summaryHtml = entry.selectFirst("summary")?.text().orEmpty()
                val summary = cleanHtmlText(summaryHtml).ifBlank { cleanHtmlText(contentHtml).take(220) }
                val img = extractFirstImageFromHtml(contentHtml.ifBlank { summaryHtml })
                val categories = entry.select("category").map {
                    cleanHtmlText(it.attr("term").ifBlank { it.text() })
                }.filter { it.isNotBlank() }
                val article = AnimeNewsArticle(
                    id = link.hashCode().toString(),
                    title = title,
                    summary = summary,
                    url = link,
                    imageUrl = img,
                    categoryLabel = categories.firstOrNull() ?: inferCategoryLabelFromUrl(link).ifBlank { "Noticias" },
                    author = cleanHtmlText(entry.selectFirst("author > name")?.text().orEmpty()).ifBlank { "SomosKudasai" },
                    publishedLabel = dateLabel,
                    publishedMillis = dateMillis,
                    contentParagraphs = extractParagraphsFromHtml(contentHtml.ifBlank { summaryHtml })
                )
                if (category == NewsCategory.ALL || matchesCategory(article, category, categories)) {
                    article
                } else {
                    null
                }
            }
        }

        return AnimeNewsPage(
            articles = articles.distinctBy { it.url },
            category = category,
            currentPage = currentPage,
            hasNextPage = articles.size >= 10
        )
    }

    fun parseNewsHtml(
        html: String,
        category: NewsCategory = NewsCategory.ALL,
        currentPage: Int = 1
    ): AnimeNewsPage {
        val doc = Jsoup.parse(html, BASE_URL)
        val articles = mutableListOf<AnimeNewsArticle>()
        val seenUrls = hashSetOf<String>()

        fun addArticle(article: AnimeNewsArticle) {
            if (article.title.length >= 8 && isArticleUrl(article.url) && seenUrls.add(article.url)) {
                if (category == NewsCategory.ALL || matchesCategory(article, category)) {
                    articles.add(article)
                }
            }
        }

        // 1. Standard semantic / theme article cards
        val cardElements = doc.select(
            "article, div.ar-post, div.post, li.post, div.card, [class*=post-card], [class*=news-card], [class*=article-card], main li, section li"
        )
        cardElements.forEach { card ->
            val anchor = card.selectFirst(
                "h1 a[href], h2 a[href], h3 a[href], h4 a[href], a.ar-post-link[href], a[href]"
            ) ?: return@forEach
            val href = normalizeUrl(anchor.attr("href"))
            if (!isArticleUrl(href)) return@forEach

            val title = card.selectFirst("h1, h2, h3, h4, h5, .ar-post-title, .entry-title")
                ?.text()?.trim()?.takeIf { it.isNotBlank() }
                ?: anchor.attr("title").trim().takeIf { it.isNotBlank() }
                ?: anchor.text().trim().takeIf { it.isNotBlank() }
                ?: return@forEach

            val imageUrl = extractImageUrl(card)
            val categoryLabel = card.selectFirst(
                ".cat, .category, .ar-post-cat, a[href*='/categoria/'], a[href*='/noticias/'], span.badge"
            )?.text()?.trim()?.takeIf { it.isNotBlank() && it.length < 32 }
                ?: inferCategoryLabelFromUrl(href).ifBlank {
                    if (category != NewsCategory.ALL) category.label else "Noticias"
                }
            val summary = card.selectFirst("p, .excerpt, .entry-summary")
                ?.text()?.trim().orEmpty()
            val timeEl = card.selectFirst("time")
            val dateRaw = timeEl?.attr("datetime")?.ifBlank { timeEl.text() }
                ?: card.selectFirst(".date, .meta, .ar-post-date")?.text().orEmpty()
            val (dateLabel, dateMillis) = parseDate(dateRaw)

            addArticle(
                AnimeNewsArticle(
                    id = href.hashCode().toString(),
                    title = cleanHtmlText(title),
                    summary = cleanHtmlText(summary),
                    url = href,
                    imageUrl = imageUrl,
                    categoryLabel = cleanHtmlText(categoryLabel),
                    publishedLabel = dateLabel,
                    publishedMillis = dateMillis
                )
            )
        }

        // 2. Broad fallback for Tailwind / Astro / modern div-wrapped anchor cards
        if (articles.isEmpty()) {
            doc.select("main a[href], section a[href], body a[href]")
                .forEach { a ->
                    val href = normalizeUrl(a.attr("href"))
                    if (!isArticleUrl(href)) return@forEach
                    val container = findCardContainer(a) ?: a
                    val title = a.selectFirst("h1, h2, h3, h4, h5")?.text()?.trim()?.takeIf { it.isNotBlank() }
                        ?: container.selectFirst("h1, h2, h3, h4, h5")?.text()?.trim()?.takeIf { it.isNotBlank() }
                        ?: a.attr("title").trim().takeIf { it.isNotBlank() }
                        ?: a.selectFirst("img")?.attr("alt")?.trim()?.takeIf { it.length >= 14 }
                        ?: a.selectFirst("p, span, strong")?.text()?.trim()?.takeIf { it.length >= 18 }
                        ?: a.text().trim().takeIf { it.isNotBlank() }
                        ?: return@forEach
                    if (title.length < 14) return@forEach

                    val img = extractImageUrl(container).ifBlank { extractImageUrl(a) }
                    val summary = container.selectFirst("p")?.text()?.trim().orEmpty()
                        .let { if (it.equals(title, ignoreCase = true)) "" else it }
                    val timeEl = container.selectFirst("time")
                    val (dateLabel, dateMillis) = parseDate(
                        timeEl?.attr("datetime")?.ifBlank { timeEl.text() }.orEmpty()
                    )

                    addArticle(
                        AnimeNewsArticle(
                            id = href.hashCode().toString(),
                            title = cleanHtmlText(title),
                            summary = cleanHtmlText(summary),
                            url = href,
                            imageUrl = img,
                            categoryLabel = inferCategoryLabelFromUrl(href).ifBlank {
                                if (category != NewsCategory.ALL) category.label else "Noticias"
                            },
                            publishedLabel = dateLabel,
                            publishedMillis = dateMillis
                        )
                    )
                }
        }

        // 3. Embedded JSON-LD / Next.js __NEXT_DATA__ fallback
        if (articles.isEmpty()) {
            extractFromJsonLd(doc, category).forEach(::addArticle)
        }
        if (articles.isEmpty()) {
            extractFromNextData(doc, category).forEach(::addArticle)
        }

        val hasNextPage = doc.selectFirst(
            "a.next, a[rel=next], .nav-previous a, .pagination a:contains(Siguiente), a[href*='/page/${currentPage + 1}']"
        ) != null || articles.size >= 12

        return AnimeNewsPage(
            articles = articles,
            category = category,
            currentPage = currentPage,
            hasNextPage = hasNextPage
        )
    }

    fun parseArticleDetail(article: AnimeNewsArticle, html: String): AnimeNewsDetail {
        val doc = Jsoup.parse(html, BASE_URL)
        val contentRoot = doc.selectFirst(
            "article .entry-content, .entry-content, .post-content, .single-content, main article, article, main"
        ) ?: doc.body()

        val title = doc.selectFirst("h1.entry-title, article h1, main h1, h1")
            ?.text()?.trim()?.takeIf { it.isNotBlank() }
            ?: article.title
        val heroImage = doc.selectFirst("meta[property=og:image]")?.attr("content")
            ?.let(::normalizeUrl)
            ?.takeIf { it.isNotBlank() }
            ?: article.imageUrl
        val author = doc.selectFirst(".author-name, .byline, a[rel=author], meta[name=author]")
            ?.let { el -> if (el.tagName() == "meta") el.attr("content") else el.text() }
            ?.trim()?.takeIf { it.isNotBlank() }
            ?: article.author
        val dateRaw = doc.selectFirst("meta[property=article:published_time]")?.attr("content")
            ?: doc.selectFirst("time")?.attr("datetime")
            ?: doc.selectFirst("time")?.text()
            ?: ""
        val (dateLabel, dateMillis) = parseDate(dateRaw).let { parsed ->
            if (parsed.first.isNotBlank()) parsed else (article.publishedLabel to article.publishedMillis)
        }

        val paragraphs = contentRoot.select("p, h2, h3, blockquote, li")
            .mapNotNull { el ->
                if (el.closest(".sharedaddy, .jp-relatedposts, .related-posts, .comments-area, nav, footer, header") != null) {
                    return@mapNotNull null
                }
                val text = el.text().trim()
                if (text.length < 15) return@mapNotNull null
                text
            }
            .distinct()

        val inlineImages = contentRoot.select("img")
            .mapNotNull { img -> extractImgAttr(img).takeIf { it.isNotBlank() && it != heroImage } }
            .distinct()
            .take(5)

        val updatedArticle = article.copy(
            title = cleanHtmlText(title),
            imageUrl = heroImage,
            author = cleanHtmlText(author),
            publishedLabel = dateLabel,
            publishedMillis = dateMillis,
            contentParagraphs = paragraphs.ifEmpty { article.contentParagraphs }
        )

        return AnimeNewsDetail(
            article = updatedArticle,
            paragraphs = updatedArticle.contentParagraphs.ifEmpty {
                listOfNotNull(article.summary.takeIf { it.isNotBlank() })
            },
            inlineImages = inlineImages
        )
    }

    private fun extractFromJsonLd(doc: Document, category: NewsCategory): List<AnimeNewsArticle> {
        val results = mutableListOf<AnimeNewsArticle>()
        doc.select("script[type=application/ld+json]").forEach { script ->
            val raw = script.data().trim()
            if (raw.isBlank()) return@forEach
            val root = runCatching { KitsuneJson.parseToJsonElement(raw) }.getOrNull() ?: return@forEach
            walkJsonForArticles(root, category, results)
        }
        return results
    }

    private fun extractFromNextData(doc: Document, category: NewsCategory): List<AnimeNewsArticle> {
        val script = doc.selectFirst("script#__NEXT_DATA__") ?: return emptyList()
        val raw = script.data().trim()
        if (raw.isBlank()) return emptyList()
        val root = runCatching { KitsuneJson.parseToJsonElement(raw) }.getOrNull() ?: return emptyList()
        val results = mutableListOf<AnimeNewsArticle>()
        walkJsonForArticles(root, category, results)
        return results
    }

    private fun walkJsonForArticles(
        elem: JsonElement,
        category: NewsCategory,
        out: MutableList<AnimeNewsArticle>
    ) {
        when (elem) {
            is JsonArray -> elem.forEach { walkJsonForArticles(it, category, out) }
            is JsonObject -> {
                val title = elem.stringField("headline")
                    .ifBlank { elem.stringField("title") }
                    .let(::cleanHtmlText)
                val rawUrl = elem.stringField("url")
                    .ifBlank { elem.stringField("link") }
                    .ifBlank { elem.stringField("permalink") }
                    .ifBlank {
                        elem.stringField("slug").takeIf { it.isNotBlank() }?.let { "/noticias/$it/" }.orEmpty()
                    }
                val normUrl = normalizeUrl(rawUrl)
                if (title.length >= 12 && isArticleUrl(normUrl)) {
                    val img = elem.stringField("image")
                        .ifBlank { elem.stringField("thumbnail") }
                        .ifBlank { elem.stringField("featuredImage") }
                        .ifBlank { elem["image"]?.asJsonObjectOrNull()?.stringField("url").orEmpty() }
                        .let(::normalizeUrl)
                    val summary = elem.stringField("description")
                        .ifBlank { elem.stringField("excerpt") }
                        .let(::cleanHtmlText)
                    val (dateLabel, dateMillis) = parseDate(
                        elem.stringField("datePublished").ifBlank { elem.stringField("date") }
                    )
                    out.add(
                        AnimeNewsArticle(
                            id = normUrl.hashCode().toString(),
                            title = title,
                            summary = summary,
                            url = normUrl,
                            imageUrl = img,
                            categoryLabel = inferCategoryLabelFromUrl(normUrl).ifBlank {
                                if (category != NewsCategory.ALL) category.label else "Noticias"
                            },
                            publishedLabel = dateLabel,
                            publishedMillis = dateMillis
                        )
                    )
                }
                elem.values.forEach { child ->
                    if (child is JsonObject || child is JsonArray) {
                        walkJsonForArticles(child, category, out)
                    }
                }
            }
            else -> Unit
        }
    }

    private fun findCardContainer(anchor: Element): Element? {
        var cur: Element? = anchor.parent()
        var best: Element? = anchor.parent()
        repeat(4) {
            val candidate = cur ?: return best
            val links = candidate.select("a[href]")
                .map { normalizeUrl(it.attr("href")) }
                .filter(::isArticleUrl)
                .distinct()
            if (links.size > 1) return best
            best = candidate
            if (candidate.tagName() in listOf("article", "li") ||
                candidate.className().contains("card") ||
                candidate.className().contains("post")
            ) {
                return candidate
            }
            cur = candidate.parent()
        }
        return best
    }

    private fun inferCategoryLabelFromUrl(url: String): String {
        val lower = url.lowercase()
        return when {
            "/anime/" in lower -> "Anime"
            "/manga/" in lower -> "Manga"
            "/cultura" in lower -> "Cultura Otaku"
            "/videojuego" in lower -> "Videojuegos"
            "/resena" in lower || "/reseña" in lower -> "Reseñas"
            else -> ""
        }
    }

    private fun matchesCategory(
        article: AnimeNewsArticle,
        category: NewsCategory,
        extraTags: List<String> = emptyList()
    ): Boolean {
        if (category == NewsCategory.ALL) return true
        val haystack = (listOf(article.categoryLabel, article.url, article.title, article.summary) + extraTags)
            .joinToString(" ")
            .lowercase()
        return when (category) {
            NewsCategory.ALL -> true
            NewsCategory.ANIME -> "anime" in haystack || "temporada" in haystack || "crunchyroll" in haystack || "episodio" in haystack
            NewsCategory.MANGA -> "manga" in haystack || "novela" in haystack || "shonen jump" in haystack
            NewsCategory.CULTURA -> "cultura" in haystack || "japon" in haystack || "japón" in haystack || "cosplay" in haystack || "vtuber" in haystack
            NewsCategory.VIDEOJUEGOS -> "videojuego" in haystack || "juego" in haystack || "gaming" in haystack || "playstation" in haystack || "nintendo" in haystack
            NewsCategory.RESENAS -> "resena" in haystack || "reseña" in haystack || "opinion" in haystack || "opinión" in haystack
        }
    }

    private fun isArticleUrl(url: String): Boolean {
        if (!url.startsWith("http")) return false
        if (!url.contains("somoskudasai.com", ignoreCase = true)) return false
        val path = url.substringBefore('#').substringBefore('?')
            .substringAfter("somoskudasai.com", "")
            .trim('/')
            .lowercase()
        if (path.isBlank()) return false

        val landingPages = setOf(
            "noticias", "noticias/anime", "noticias/manga", "noticias/cultura-otaku",
            "noticias/videojuegos", "resenas", "anime", "manga", "cultura-otaku",
            "videojuegos", "contacto", "privacidad", "nosotros", "webmasters",
            "politica-de-privacidad", "terminos", "feed", "rss"
        )
        if (path in landingPages) return false

        val firstSegment = path.substringBefore('/')
        val nonArticlePrefixes = setOf(
            "categoria", "category", "tag", "author", "page", "wp-content", "wp-admin",
            "wp-json", "feed", "contacto", "privacidad", "nosotros", "webmasters", "search"
        )
        if (firstSegment in nonArticlePrefixes) return false

        val lastSegment = path.substringAfterLast('/')
        return (path.count { it == '/' } >= 1 && lastSegment.length >= 6) || path.length > 16
    }

    private fun extractImageUrl(container: Element): String {
        val sourceUrl = container.selectFirst("picture source[srcset], picture source[data-srcset]")
            ?.let { s ->
                s.attr("srcset").ifBlank { s.attr("data-srcset") }
                    .substringBefore(",").substringBefore(" ").trim()
            }
            .orEmpty()
        if (sourceUrl.isNotBlank() && !sourceUrl.startsWith("data:")) {
            return normalizeUrl(sourceUrl)
        }
        val img = container.selectFirst("img") ?: return ""
        return extractImgAttr(img)
    }

    private fun extractImgAttr(img: Element): String {
        val raw = img.attr("data-src").ifBlank {
            img.attr("data-lazy-src").ifBlank {
                img.attr("data-original").ifBlank {
                    img.attr("data-srcset").substringBefore(",").substringBefore(" ").ifBlank {
                        img.attr("srcset").substringBefore(",").substringBefore(" ").ifBlank {
                            img.attr("src")
                        }
                    }
                }
            }
        }
        return if (raw.startsWith("data:")) "" else normalizeUrl(raw)
    }

    private fun extractFirstImageFromHtml(html: String): String {
        if (html.isBlank()) return ""
        val doc = Jsoup.parseBodyFragment(html, BASE_URL)
        val img = doc.selectFirst("img") ?: return ""
        return extractImgAttr(img)
    }

    private fun extractParagraphsFromHtml(html: String): List<String> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parseBodyFragment(html, BASE_URL)
        return doc.select("p, h2, h3, blockquote, li")
            .mapNotNull { it.text().trim().takeIf { txt -> txt.length >= 15 } }
            .distinct()
    }

    private fun cleanHtmlText(raw: String): String {
        if (raw.isBlank()) return ""
        return Jsoup.parse(raw).text()
            .replace(Regex("""\[\s*…\s*\]|\[\.\.\.\]"""), "…")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        return when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") -> "$BASE_URL$trimmed"
            trimmed.startsWith("http://somoskudasai.com") ->
                trimmed.replaceFirst("http://", "https://")
            else -> trimmed
        }
    }

    private fun parseDate(raw: String): Pair<String, Long> {
        val clean = raw.trim()
        if (clean.isBlank()) return "" to 0L

        for (pattern in isoDateFormats) {
            runCatching {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    if (!pattern.contains("XXX") && !pattern.endsWith("'Z'")) {
                        timeZone = TimeZone.getTimeZone("UTC")
                    } else if (pattern.endsWith("'Z'")) {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }
                }
                val parsed = sdf.parse(clean) ?: return@runCatching
                val outFmt = SimpleDateFormat("d MMM yyyy · HH:mm", Locale("es", "ES"))
                return outFmt.format(parsed) to parsed.time
            }
        }

        for (pattern in rfc822DateFormats) {
            runCatching {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                val parsed = sdf.parse(clean) ?: return@runCatching
                val outFmt = SimpleDateFormat("d MMM yyyy · HH:mm", Locale("es", "ES"))
                return outFmt.format(parsed) to parsed.time
            }
        }

        return clean.take(28) to 0L
    }

    private fun JsonObject.stringField(key: String): String =
        this[key]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()

    private fun JsonElement.asJsonObjectOrNull(): JsonObject? =
        runCatching { this.jsonObject }.getOrNull()

    private fun JsonElement.asJsonArrayOrNull(): JsonArray? =
        runCatching { this.jsonArray }.getOrNull()
}
