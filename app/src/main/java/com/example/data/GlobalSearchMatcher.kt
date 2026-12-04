package com.example.data

import com.example.model.AnimeProvider
import com.example.model.AnimeSummary
import com.example.model.GlobalSearchItem
import java.text.Normalizer

object GlobalSearchMatcher {

    private val parentheticalLangRegex = Regex(
        """\(\s*(?:espa[nñ]ol\s+latino|audio\s+latino|latino|sub\s+espa[nñ]ol|subtitulado|castellano|espa[nñ]ol\s+de\s+espa[nñ]a|dub|sub)\s*\)""",
        RegexOption.IGNORE_CASE
    )
    private val trailingTitleLangRegex = Regex(
        """(?:\s+[-–:|]\s*|\s+)(?:espa[nñ]ol\s+latino|audio\s+latino|latino|sub\s+espa[nñ]ol|subtitulado|castellano)$""",
        RegexOption.IGNORE_CASE
    )
    private val trailingSlugLangRegex = Regex(
        """-(?:espanol-latino|audio-latino|latino|sub-espanol|subtitulado|castellano|dub|sub)$""",
        RegexOption.IGNORE_CASE
    )
    private val seasonWordsRegex = Regex(
        """\b(?:temporada|season)\s*(\d+)\b""",
        RegexOption.IGNORE_CASE
    )
    private val ordinalSeasonRegex = Regex(
        """\b(\d+)(?:st|nd|rd|th)\s+season\b""",
        RegexOption.IGNORE_CASE
    )
    private val romanSeasonRegex = Regex(
        """\b(ii|iii|iv|v)\b""",
        RegexOption.IGNORE_CASE
    )

    fun isCastellanoEntry(summary: AnimeSummary): Boolean {
        val text = stripAccents("${summary.slug} ${summary.title} ${summary.type} ${summary.status}".lowercase())
        return Regex("""\bcastellano\b|\bespanol\s+espana\b|-castellano(?:-|$)|-espana(?:-|$)|-esp$""")
            .containsMatchIn(text)
    }

    fun isExplicitSubbedLatanimeEntry(summary: AnimeSummary): Boolean {
        val text = stripAccents("${summary.slug} ${summary.title} ${summary.type}".lowercase())
        return Regex("""\bsubtitulado\b|\bsub\s+espanol\b|-sub-espanol(?:-|$)|-subtitulado(?:-|$)""")
            .containsMatchIn(text)
    }

    fun isLatinoDubEntry(summary: AnimeSummary): Boolean {
        if (summary.provider != AnimeProvider.LATANIME) return false
        if (isCastellanoEntry(summary) || isExplicitSubbedLatanimeEntry(summary)) return false
        val slugClean = stripAccents(summary.slug.lowercase())
        val titleClean = stripAccents(summary.title.lowercase())
        val typeClean = stripAccents("${summary.type} ${summary.status}".lowercase())
        return "latino" in slugClean || "latino" in titleClean || "latino" in typeClean
    }

    fun normalizeTitleKey(title: String): String {
        val noParenthetical = parentheticalLangRegex.replace(title, " ")
        val noTrailing = trailingTitleLangRegex.replace(noParenthetical, "")
        val normalized = stripAccents(noTrailing)
            .lowercase()
            .let { seasonWordsRegex.replace(it, " $1 ") }
            .let { ordinalSeasonRegex.replace(it, " $1 ") }
            .let { romanSeasonRegex.replace(it) { m -> romanToArabic(m.value) } }
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return normalized
    }

    fun normalizeSlugKey(slug: String): String {
        val clean = stripAccents(slug.trim().trim('/').lowercase())
        val stripped = trailingSlugLangRegex.replace(clean, "")
        return stripped
            .replace(Regex("-{2,}"), "-")
            .trim('-')
    }

    fun mergeResults(
        query: String,
        jkItems: List<AnimeSummary>,
        latItems: List<AnimeSummary>
    ): List<GlobalSearchItem> {
        val entries = mutableListOf<MutableMergeEntry>()
        val titleIndex = hashMapOf<String, MutableMergeEntry>()
        val slugIndex = hashMapOf<String, MutableMergeEntry>()

        // Doblado strictly uses Español Latino entries from Latanime (never Castellano or subbed mirrors)
        val filteredLatItems = latItems
            .filter(::isLatinoDubEntry)
            .sortedByDescending { summary ->
                val slugLower = summary.slug.lowercase()
                when {
                    slugLower.endsWith("-latino") || slugLower.endsWith("-espanol-latino") -> 3
                    "latino" in slugLower -> 2
                    else -> 1
                }
            }

        fun addEntry(summary: AnimeSummary) {
            val tKey = normalizeTitleKey(summary.title)
            val sKey = normalizeSlugKey(summary.slug)

            val matched = (tKey.takeIf { it.isNotBlank() }?.let { titleIndex[it] })
                ?: (sKey.takeIf { it.isNotBlank() }?.let { slugIndex[it] })

            if (matched != null) {
                if (summary.provider == AnimeProvider.JKANIME && matched.jkAnime == null) {
                    matched.jkAnime = summary
                } else if (summary.provider == AnimeProvider.LATANIME && matched.latAnime == null) {
                    matched.latAnime = summary
                }
                if (tKey.isNotBlank()) titleIndex.putIfAbsent(tKey, matched)
                if (sKey.isNotBlank()) slugIndex.putIfAbsent(sKey, matched)
                return
            }

            val created = MutableMergeEntry(
                jkAnime = if (summary.provider == AnimeProvider.JKANIME) summary else null,
                latAnime = if (summary.provider == AnimeProvider.LATANIME) summary else null,
                order = entries.size
            )
            entries.add(created)
            if (tKey.isNotBlank()) titleIndex[tKey] = created
            if (sKey.isNotBlank()) slugIndex[sKey] = created
        }

        jkItems.forEach(::addEntry)
        filteredLatItems.forEach(::addEntry)

        val qNorm = normalizeTitleKey(query)
        val qTokens = qNorm.split(" ").filter { it.isNotBlank() }

        return entries
            .map { entry ->
                val jk = entry.jkAnime
                val lat = entry.latAnime
                val displayTitle = cleanDisplayTitle(jk?.title ?: lat?.title.orEmpty())
                val coverUrl = jk?.coverUrl?.takeIf { it.isNotBlank() } ?: lat?.coverUrl.orEmpty()
                val type = jk?.type?.takeIf { it.isNotBlank() } ?: lat?.type.orEmpty()
                val status = jk?.status?.takeIf { it.isNotBlank() } ?: lat?.status.orEmpty()
                val episodeBadge = jk?.episodeBadge?.takeIf { it.isNotBlank() } ?: lat?.episodeBadge.orEmpty()
                val itemId = "${jk?.slug.orEmpty()}|${lat?.slug.orEmpty()}"
                val item = GlobalSearchItem(
                    id = itemId,
                    title = displayTitle,
                    coverUrl = coverUrl,
                    type = type,
                    status = status,
                    episodeBadge = episodeBadge,
                    jkAnime = jk,
                    latAnime = lat
                )
                ScoredEntry(
                    item = item,
                    score = computeRelevanceScore(item, qNorm, qTokens),
                    originalOrder = entry.order
                )
            }
            .sortedWith(
                compareByDescending<ScoredEntry> { it.score }
                    .thenBy { it.originalOrder }
            )
            .map { it.item }
    }

    private fun cleanDisplayTitle(raw: String): String {
        val stripped = parentheticalLangRegex.replace(raw, " ")
            .let { trailingTitleLangRegex.replace(it, "") }
            .replace(Regex("\\s+"), " ")
            .trim()
        return stripped.ifBlank { raw.trim() }
    }

    private fun computeRelevanceScore(
        item: GlobalSearchItem,
        qNorm: String,
        qTokens: List<String>
    ): Int {
        var score = 0
        val titleNorm = normalizeTitleKey(item.title)
        if (qNorm.isNotBlank()) {
            when {
                titleNorm == qNorm -> score += 100
                titleNorm.startsWith(qNorm) -> score += 70
                titleNorm.contains(qNorm) -> score += 45
                qTokens.isNotEmpty() && qTokens.all { it in titleNorm } -> score += 25
            }
        }
        if (item.hasBoth) score += 15
        return score
    }

    private fun stripAccents(input: String): String {
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    }

    private fun romanToArabic(roman: String): String = when (roman.lowercase()) {
        "ii" -> "2"
        "iii" -> "3"
        "iv" -> "4"
        "v" -> "5"
        else -> roman
    }

    private data class MutableMergeEntry(
        var jkAnime: AnimeSummary? = null,
        var latAnime: AnimeSummary? = null,
        val order: Int
    )

    private data class ScoredEntry(
        val item: GlobalSearchItem,
        val score: Int,
        val originalOrder: Int
    )
}
