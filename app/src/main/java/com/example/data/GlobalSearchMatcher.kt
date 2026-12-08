package com.example.data

import com.example.model.AnimeProvider
import com.example.model.AnimeSummary
import com.example.model.GlobalSearchItem
import java.text.Normalizer

object GlobalSearchMatcher {

    private val bracketedTagRegex = Regex(
        """[\(\[]\s*(?:espa[nñ]ol\s+latino|audio\s+latino|audio\s+espa[nñ]ol|latinoam[eé]rica|latino|doblado|dob|sub\s+espa[nñ]ol|subtitulado|castellano|espa[nñ]ol\s+de\s+espa[nñ]a|dub|sub|tv|hd|bd|blu-?ray|ova|ona|sin\s+censura|uncensored|remaster(?:izado)?|web|19\d{2}|20\d{2})\s*[\)\]]""",
        RegexOption.IGNORE_CASE
    )
    private val trailingTitleTagRegex = Regex(
        """(?:\s+[-–:|]\s*|\s+)(?:espa[nñ]ol\s+latino|audio\s+latino|audio\s+espa[nñ]ol|latinoam[eé]rica|latino|doblado|sub\s+espa[nñ]ol|subtitulado|castellano|sin\s+censura|uncensored|the\s+animation|hd|bd|blu-?ray|tv|(?:19|20)\d{2})$""",
        RegexOption.IGNORE_CASE
    )
    private val trailingSlugTagRegex = Regex(
        """-(?:espanol-latino|audio-latino|audio-espanol|latinoamerica|latino|doblado|sub-espanol|subtitulado|castellano|sin-censura|uncensored|the-animation|dub|sub|tv|hd|bd|(?:19|20)\d{2})$""",
        RegexOption.IGNORE_CASE
    )
    private val seasonWordsRegex = Regex(
        """\b(?:temporada|season|temp\.?)\s*(\d+)\b""",
        RegexOption.IGNORE_CASE
    )
    private val shortSeasonRegex = Regex(
        """\b[st](\d{1,2})\b""",
        RegexOption.IGNORE_CASE
    )
    private val spanishOrdinalSeasonRegex = Regex(
        """\b(\d+)(?:ra|da|ta|ma|va|na|a|o)?\s+temporada\b""",
        RegexOption.IGNORE_CASE
    )
    private val englishOrdinalSeasonRegex = Regex(
        """\b(\d+)(?:st|nd|rd|th)\s+season\b""",
        RegexOption.IGNORE_CASE
    )
    private val partCourRegex = Regex(
        """\b(?:parte|part|cour)\s*(\d+)\b""",
        RegexOption.IGNORE_CASE
    )
    private val ordinalCourRegex = Regex(
        """\b(\d+)(?:st|nd|rd|th)\s+(?:part|cour)\b""",
        RegexOption.IGNORE_CASE
    )
    private val finalSeasonRegex = Regex(
        """\b(?:the\s+final\s+season|final\s+season|temporada\s+final)\b""",
        RegexOption.IGNORE_CASE
    )
    private val romanSeasonRegex = Regex(
        """\b(ii|iii|iv|v|vi)\b""",
        RegexOption.IGNORE_CASE
    )

    private val stopWords = setOf(
        "the", "no", "wa", "wo", "ni", "ga", "de", "to", "el", "la", "los", "las", "un", "una",
        "of", "in", "on", "at", "a", "an", "and", "y", "en", "del", "al", "con", "por", "para"
    )

    /**
     * Curated groups of Romaji / English / Spanish aliases for popular anime where sources
     * frequently disagree on naming language. The first element of each group is its canonical key.
     */
    private val aliasGroups: List<List<String>> = listOf(
        listOf("sousou no frieren", "frieren beyond journeys end", "frieren beyond journey s end", "frieren mas alla del final del viaje", "frieren"),
        listOf("kimetsu no yaiba", "demon slayer", "guardianes de la noche"),
        listOf("shingeki no kyojin", "attack on titan", "ataque a los titanes", "ataque de los titanes"),
        listOf("boku no hero academia", "my hero academia"),
        listOf("ore dake level up na ken", "solo leveling"),
        listOf("kusuriya no hitorigoto", "the apothecary diaries", "apothecary diaries", "los diarios de la boticaria"),
        listOf("dungeon meshi", "delicious in dungeon", "tragones y mazmorras"),
        listOf("tate no yuusha no nariagari", "the rising of the shield hero", "rising of the shield hero"),
        listOf("tensei shitara slime datta ken", "that time i got reincarnated as a slime", "tensura"),
        listOf("mushoku tensei isekai ittara honki dasu", "mushoku tensei jobless reincarnation", "mushoku tensei"),
        listOf("kono subarashii sekai ni shukufuku wo", "konosuba gods blessing on this wonderful world", "konosuba god s blessing on this wonderful world", "konosuba"),
        listOf("yakusoku no neverland", "the promised neverland", "promised neverland"),
        listOf("kaguya sama wa kokurasetai", "kaguya sama love is war", "kaguya sama"),
        listOf("enen no shouboutai", "fire force"),
        listOf("sono bisque doll wa koi wo suru", "my dress up darling"),
        listOf("yofukashi no uta", "call of the night"),
        listOf("kaijuu 8 gou", "kaiju 8 gou", "kaiju no 8", "kaiju n 8"),
        listOf("boku no kokoro no yabai yatsu", "the dangers in my heart", "dangers in my heart"),
        listOf("tsuki ga michibiku isekai douchuu", "tsukimichi moonlit fantasy", "tsukimichi"),
        listOf("fumetsu no anata e", "to your eternity"),
        listOf("shuumatsu no walkure", "record of ragnarok"),
        listOf("kage no jitsuryokusha ni naritakute", "the eminence in shadow", "eminence in shadow"),
        listOf("jigokuraku", "hells paradise", "hell s paradise"),
        listOf("ousama ranking", "ranking of kings"),
        listOf("nanatsu no taizai", "the seven deadly sins", "seven deadly sins", "los siete pecados capitales"),
        listOf("ansatsu kyoushitsu", "assassination classroom"),
        listOf("kiseijuu sei no kakuritsu", "parasyte the maxim", "parasyte"),
        listOf("youkoso jitsuryoku shijou shugi no kyoushitsu e", "classroom of the elite"),
        listOf("gotoubun no hanayome", "the quintessential quintuplets", "quintessential quintuplets", "las quintillizas"),
        listOf("komi san wa comyushou desu", "komi cant communicate", "komi can t communicate", "komi san no puede comunicarse"),
        listOf("tomo chan wa onnanoko", "tomo chan is a girl"),
        listOf("kanojo okarishimasu", "rent a girlfriend"),
        listOf("kami no tou", "tower of god", "torre de dios"),
        listOf("chiyu mahou no machigatta tsukaikata", "the wrong way to use healing magic", "wrong way to use healing magic"),
        listOf("maou gakuin no futekigousha", "the misfit of demon king academy", "misfit of demon king academy"),
        listOf("kuroshitsuji", "black butler"),
        listOf("ao no exorcist", "blue exorcist"),
        listOf("ao no hako", "blue box", "la caja azul"),
        listOf("hagane no renkinjutsushi", "fullmetal alchemist"),
        listOf("meitantei conan", "detective conan"),
        listOf("captain tsubasa", "super campeones", "oliver y benji"),
        listOf("saint seiya", "los caballeros del zodiaco", "caballeros del zodiaco"),
        listOf("rurouni kenshin", "samurai x"),
        listOf("re zero kara hajimeru isekai seikatsu", "re zero starting life in another world", "re zero"),
        listOf("seishun buta yarou wa bunny girl senpai no yume wo minai", "rascal does not dream of bunny girl senpai", "bunny girl senpai"),
        listOf("danmachi", "dungeon ni deai wo motomeru no wa machigatteiru darou ka", "is it wrong to try to pick up girls in a dungeon"),
        listOf("tokidoki bosotto russia go de dereru tonari no alya san", "alya sometimes hides her feelings in russian", "roshidere"),
        listOf("make heroine ga oosugiru", "too many losing heroines", "makeine"),
        listOf("shikanoko nokonoko koshitantan", "my deer friend nokotan"),
        listOf("oshinoko", "oshi no ko"),
        listOf("dandadan", "dan da dan"),
        listOf("mashle magic and muscles", "mashle"),
        listOf("jujutsu kaisen", "sorcery fight"),
        listOf("zom 100 zombie ni naru made ni shitai 100 no koto", "zom 100 bucket list of the dead", "zom 100"),
        listOf("spy x family", "spyxfamily"),
        listOf("dr stone", "doctor stone"),
        listOf("steins gate", "steinsgate"),
        listOf("tokyo revengers", "tokyo manji revengers"),
        listOf("boku dake ga inai machi", "erased"),
        listOf("shigatsu wa kimi no uso", "your lie in april"),
        listOf("yuu yuu hakusho", "yu yu hakusho"),
        listOf("hokuto no ken", "fist of the north star"),
        listOf("hunter x hunter", "cazador x"),
        listOf("mob psycho 100", "mob psycho"),
        listOf("chainsaw man", "el hombre motosierra")
    )

    private val aliasToCanonical: List<Pair<String, String>> = aliasGroups
        .flatMap { group ->
            val canonical = group.first()
            group.distinct().map { variant -> variant to canonical }
        }
        .sortedByDescending { it.first.length }

    fun isCastellanoEntry(summary: AnimeSummary): Boolean {
        val text = stripAccents("${summary.slug} ${summary.title} ${summary.type} ${summary.status}".lowercase())
        return Regex("""\bcastellano\b|\bespanol\s+espana\b|\bespanol\s+de\s+espana\b|-castellano(?:-|$)|-espana(?:-|$)|-esp$""")
            .containsMatchIn(text)
    }

    fun isExplicitSubbedLatanimeEntry(summary: AnimeSummary): Boolean {
        val text = stripAccents("${summary.slug} ${summary.title} ${summary.type}".lowercase())
        return Regex("""\bsubtitulado\b|\bsub\s+espanol\b|-sub-espanol(?:-|$)|-subtitulado(?:-|$)|-sub$""")
            .containsMatchIn(text)
    }

    /**
     * Unified Latino dub check:
     * - Strictly excludes Castellano and explicit subbed mirrors.
     * - Accepts "latino", "doblado", "dub", or "audio espanol" markers (not just the literal word "latino").
     */
    fun isLatinoDubEntry(summary: AnimeSummary): Boolean {
        if (isCastellanoEntry(summary) || isExplicitSubbedLatanimeEntry(summary)) return false
        if (summary.hasDub) return true
        val text = stripAccents("${summary.slug} ${summary.title} ${summary.type} ${summary.status}".lowercase())
        return "latino" in text ||
            "doblado" in text ||
            Regex("""\bdub\b|-dub(?:-|$)|\baudio\s+espanol\b|-audio-espanol(?:-|$)""").containsMatchIn(text)
    }

    /**
     * Broader check for entries that are not Castellano and not explicitly marked Subtitulado-only.
     */
    fun isAcceptableLatanimeDub(summary: AnimeSummary): Boolean {
        return !isCastellanoEntry(summary) && (summary.hasDub || !isExplicitSubbedLatanimeEntry(summary))
    }

    fun latinoMatchPriority(summary: AnimeSummary): Int {
        val slugLower = stripAccents(summary.slug.lowercase())
        val titleLower = stripAccents(summary.title.lowercase())
        return when {
            slugLower.endsWith("-latino") || slugLower.endsWith("-espanol-latino") -> 4
            "latino" in slugLower || "latino" in titleLower -> 3
            "doblado" in slugLower || "doblado" in titleLower || slugLower.endsWith("-dub") -> 2
            else -> 1
        }
    }

    fun normalizeTitleKey(title: String): String {
        var working = bracketedTagRegex.replace(title, " ")
        repeat(3) {
            val next = trailingTitleTagRegex.replace(working.trim(), "")
            if (next == working.trim()) return@repeat
            working = next
        }
        val base = stripAccents(working)
            .lowercase()
            .replace("&", " and ")
            .replace("'", "")
            .replace("’", "")
            .let { spanishOrdinalSeasonRegex.replace(it, " s$1 ") }
            .let { englishOrdinalSeasonRegex.replace(it, " s$1 ") }
            .let { seasonWordsRegex.replace(it, " s$1 ") }
            .let { shortSeasonRegex.replace(it, " s$1 ") }
            .let { ordinalCourRegex.replace(it, " p$1 ") }
            .let { partCourRegex.replace(it, " p$1 ") }
            .let { finalSeasonRegex.replace(it, " final ") }
            .let { romanSeasonRegex.replace(it) { m -> " s${romanToArabic(m.value)} " } }
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return applyCanonicalAlias(base)
    }

    fun normalizeSlugKey(slug: String): String {
        var clean = stripAccents(slug.trim().trim('/').lowercase())
        repeat(3) {
            val next = trailingSlugTagRegex.replace(clean, "")
            if (next == clean) return@repeat
            clean = next
        }
        return clean
            .replace(Regex("-{2,}"), "-")
            .trim('-')
    }

    fun compactKey(normalized: String): String =
        normalized.replace(Regex("[^a-z0-9]"), "")

    /**
     * Returns alternate well-known titles (Romaji / English / Spanish) to retry remote search
     * when the primary title yields no match on the opposite provider.
     */
    fun aliasSearchQueries(cleanTitle: String): List<String> {
        val baseNorm = stripAccents(cleanTitle)
            .lowercase()
            .replace("'", "")
            .replace("’", "")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (baseNorm.isBlank()) return emptyList()

        val matchedGroup = aliasGroups.firstOrNull { group ->
            group.any { variant ->
                variant.length >= 4 && (baseNorm == variant || baseNorm.startsWith("$variant "))
            }
        } ?: return emptyList()

        val matchedVariant = matchedGroup
            .filter { baseNorm == it || baseNorm.startsWith("$it ") }
            .maxByOrNull { it.length }
            .orEmpty()
        val trailingSuffix = baseNorm.removePrefix(matchedVariant).trim()

        return matchedGroup
            .distinct()
            .filterNot { it == matchedVariant }
            .map { alt -> if (trailingSuffix.isNotBlank()) "$alt $trailingSuffix" else alt }
            .take(2)
    }

    /**
     * Checks whether two anime entries from opposite sources likely represent the same anime
     * and the same season/part.
     */
    fun areLikelySameAnime(
        titleA: String,
        slugA: String,
        titleB: String,
        slugB: String
    ): Boolean {
        val tA = normalizeTitleKey(titleA)
        val tB = normalizeTitleKey(titleB)
        if (tA.isNotBlank() && tA == tB) return true

        val sA = normalizeSlugKey(slugA)
        val sB = normalizeSlugKey(slugB)
        if (sA.isNotBlank() && sA == sB) return true

        // Compare normalized slug as title too (helps when one title has extra subtitle)
        val stA = normalizeTitleKey(sA.replace('-', ' '))
        val stB = normalizeTitleKey(sB.replace('-', ' '))
        if (stA.isNotBlank() && (stA == stB || stA == tB || tA == stB)) return true

        val refA = tA.ifBlank { stA }
        val refB = tB.ifBlank { stB }
        if (refA.isBlank() || refB.isBlank()) return false

        // Guard: never merge different seasons/parts (e.g., Season 1 vs Season 2, Part 1 vs Part 2)
        if (extractSeasonSignature(refA) != extractSeasonSignature(refB)) return false

        // Compact no-space comparison: "dan da dan" == "dandadan", "spy x family" == "spyxfamily"
        val cA = compactKey(refA)
        val cB = compactKey(refB)
        if (cA.length >= 4 && cA == cB) return true

        // Prefix match when one side has a long descriptive subtitle and the shorter is distinctive
        val shorter = if (refA.length <= refB.length) refA else refB
        val longer = if (refA.length <= refB.length) refB else refA
        val shorterCore = stripSeasonTokens(shorter)
        val longerCore = stripSeasonTokens(longer)
        if (shorterCore.length >= 7 &&
            shorterCore.split(' ').count { it.length >= 2 } >= 2 &&
            longerCore.startsWith("$shorterCore ")
        ) {
            return true
        }

        // Token Jaccard/Dice similarity on significant words
        val tokensA = significantTokens(shorterCore)
        val tokensB = significantTokens(longerCore)
        if (tokensA.size >= 2 && tokensB.size >= 2) {
            val intersection = tokensA.intersect(tokensB).size
            if (intersection >= 2) {
                val union = (tokensA + tokensB).size
                val jaccard = intersection.toDouble() / union.toDouble()
                if (jaccard >= 0.78) return true
                // Allow slight spelling tweak (e.g. "shouboutai" vs "shobotai", "kaijuu" vs "kaiju")
                val minSize = minOf(tokensA.size, tokensB.size)
                if (minSize >= 3 && intersection.toDouble() / minSize.toDouble() >= 0.85 &&
                    kotlin.math.abs(tokensA.size - tokensB.size) <= 1
                ) {
                    return true
                }
            }
        }

        // Tiny edit distance on compact keys for single-word / romaji vowel differences ("haikyuu" vs "haikyu")
        if (cA.length >= 6 && cB.length >= 6 && kotlin.math.abs(cA.length - cB.length) <= 2) {
            val dist = boundedLevenshtein(cA, cB, maxDistance = 2)
            val ratio = 1.0 - (dist.toDouble() / maxOf(cA.length, cB.length).toDouble())
            if (dist in 0..2 && ratio >= 0.86) return true
        }

        return false
    }

    fun mergeResults(
        query: String,
        jkItems: List<AnimeSummary>,
        latItems: List<AnimeSummary>
    ): List<GlobalSearchItem> {
        val entries = mutableListOf<MutableMergeEntry>()
        val titleIndex = hashMapOf<String, MutableMergeEntry>()
        val slugIndex = hashMapOf<String, MutableMergeEntry>()
        val compactIndex = hashMapOf<String, MutableMergeEntry>()

        // Doblado strictly excludes Castellano & explicit subbed mirrors, prioritizing explicit Latino tags
        val filteredLatItems = latItems
            .filter { summary ->
                if (query.isBlank()) isLatinoDubEntry(summary) else isAcceptableLatanimeDub(summary)
            }
            .sortedByDescending(::latinoMatchPriority)

        fun addEntry(summary: AnimeSummary, isDubBucket: Boolean) {
            val tKey = normalizeTitleKey(summary.title)
            val sKey = normalizeSlugKey(summary.slug)
            val cKey = compactKey(tKey)

            val exact = (tKey.takeIf { it.isNotBlank() }?.let { titleIndex[it] })
                ?: (sKey.takeIf { it.isNotBlank() }?.let { slugIndex[it] })
                ?: (cKey.takeIf { it.length >= 4 }?.let { compactIndex[it] })

            val matched = exact ?: findFuzzyMatch(summary, isDubBucket, entries)

            if (matched != null) {
                if (!isDubBucket && matched.jkAnime == null) {
                    matched.jkAnime = summary
                }
                if ((isDubBucket || summary.hasDub) && matched.latAnime == null) {
                    matched.latAnime = summary
                }
                if (tKey.isNotBlank()) titleIndex.putIfAbsent(tKey, matched)
                if (sKey.isNotBlank()) slugIndex.putIfAbsent(sKey, matched)
                if (cKey.length >= 4) compactIndex.putIfAbsent(cKey, matched)
                return
            }

            val created = MutableMergeEntry(
                jkAnime = if (!isDubBucket || summary.hasSub) summary else null,
                latAnime = if (isDubBucket || summary.hasDub) summary else null,
                order = entries.size
            )
            entries.add(created)
            if (tKey.isNotBlank()) titleIndex[tKey] = created
            if (sKey.isNotBlank()) slugIndex[sKey] = created
            if (cKey.length >= 4) compactIndex[cKey] = created
        }

        val isBrowseAll = query.isBlank()
        if (isBrowseAll) {
            val maxSize = maxOf(jkItems.size, filteredLatItems.size)
            for (i in 0 until maxSize) {
                if (i < jkItems.size) addEntry(jkItems[i], isDubBucket = false)
                if (i < filteredLatItems.size) addEntry(filteredLatItems[i], isDubBucket = true)
            }
        } else {
            jkItems.forEach { addEntry(it, isDubBucket = false) }
            filteredLatItems.forEach { addEntry(it, isDubBucket = true) }
        }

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
                    score = if (isBrowseAll) 0 else computeRelevanceScore(item, qNorm, qTokens),
                    originalOrder = entry.order
                )
            }
            .sortedWith(
                compareByDescending<ScoredEntry> { it.score }
                    .thenBy { it.originalOrder }
            )
            .map { it.item }
    }

    fun mergeSummaries(
        jkItems: List<AnimeSummary>,
        latItems: List<AnimeSummary>,
        strictLatinoFilter: Boolean = true
    ): List<AnimeSummary> {
        val entries = mutableListOf<MutableMergeEntry>()
        val titleIndex = hashMapOf<String, MutableMergeEntry>()
        val slugIndex = hashMapOf<String, MutableMergeEntry>()
        val compactIndex = hashMapOf<String, MutableMergeEntry>()

        val validLat = (if (strictLatinoFilter) {
            latItems.filter(::isAcceptableLatanimeDub)
        } else {
            latItems.filter { !isCastellanoEntry(it) }
        }).sortedByDescending(::latinoMatchPriority)

        fun addEntry(summary: AnimeSummary, isDubBucket: Boolean) {
            val tKey = normalizeTitleKey(summary.title)
            val sKey = normalizeSlugKey(summary.slug)
            val cKey = compactKey(tKey)

            val exact = (tKey.takeIf { it.isNotBlank() }?.let { titleIndex[it] })
                ?: (sKey.takeIf { it.isNotBlank() }?.let { slugIndex[it] })
                ?: (cKey.takeIf { it.length >= 4 }?.let { compactIndex[it] })

            val matched = exact ?: findFuzzyMatch(summary, isDubBucket, entries)

            if (matched != null) {
                if (!isDubBucket && matched.jkAnime == null) {
                    matched.jkAnime = summary
                }
                if ((isDubBucket || summary.hasDub) && matched.latAnime == null) {
                    matched.latAnime = summary
                }
                if (tKey.isNotBlank()) titleIndex.putIfAbsent(tKey, matched)
                if (sKey.isNotBlank()) slugIndex.putIfAbsent(sKey, matched)
                if (cKey.length >= 4) compactIndex.putIfAbsent(cKey, matched)
                return
            }
            val created = MutableMergeEntry(
                jkAnime = if (!isDubBucket || summary.hasSub) summary else null,
                latAnime = if (isDubBucket || summary.hasDub) summary else null,
                order = entries.size
            )
            entries.add(created)
            if (tKey.isNotBlank()) titleIndex[tKey] = created
            if (sKey.isNotBlank()) slugIndex[sKey] = created
            if (cKey.length >= 4) compactIndex[cKey] = created
        }

        val maxSize = maxOf(jkItems.size, validLat.size)
        for (i in 0 until maxSize) {
            if (i < jkItems.size) addEntry(jkItems[i], isDubBucket = false)
            if (i < validLat.size) addEntry(validLat[i], isDubBucket = true)
        }

        return entries.map { entry ->
            val jk = entry.jkAnime
            val lat = entry.latAnime
            val primary = jk ?: lat!!
            val title = cleanDisplayTitle(primary.title)
            val isDub = lat != null && isAcceptableLatanimeDub(lat)
            primary.copy(
                title = title,
                coverUrl = jk?.coverUrl?.takeIf { it.isNotBlank() } ?: lat?.coverUrl.orEmpty(),
                type = jk?.type?.takeIf { it.isNotBlank() } ?: lat?.type.orEmpty(),
                status = jk?.status?.takeIf { it.isNotBlank() } ?: lat?.status.orEmpty(),
                episodeBadge = jk?.episodeBadge?.takeIf { it.isNotBlank() } ?: lat?.episodeBadge.orEmpty(),
                synopsisSnippet = jk?.synopsisSnippet?.takeIf { it.isNotBlank() } ?: lat?.synopsisSnippet.orEmpty(),
                hasSub = jk != null,
                hasDub = isDub,
                pairedSubSlug = jk?.slug.orEmpty(),
                pairedDubSlug = if (isDub) lat?.slug.orEmpty() else ""
            )
        }
    }

    fun cleanDisplayTitle(raw: String): String {
        var stripped = bracketedTagRegex.replace(raw, " ")
        repeat(2) {
            val next = trailingTitleTagRegex.replace(stripped.trim(), "")
            if (next == stripped.trim()) return@repeat
            stripped = next
        }
        val finalText = stripped.replace(Regex("\\s+"), " ").trim()
        return finalText.ifBlank { raw.trim() }
    }

    private fun findFuzzyMatch(
        incoming: AnimeSummary,
        isDubBucket: Boolean,
        entries: List<MutableMergeEntry>
    ): MutableMergeEntry? {
        return entries.firstOrNull { entry ->
            val opposite = if (!isDubBucket) {
                if (entry.jkAnime != null) null else entry.latAnime
            } else {
                if (entry.latAnime != null) null else entry.jkAnime
            }
            opposite != null && areLikelySameAnime(
                titleA = incoming.title,
                slugA = incoming.slug,
                titleB = opposite.title,
                slugB = opposite.slug
            )
        }
    }

    private fun applyCanonicalAlias(normalized: String): String {
        if (normalized.isBlank()) return normalized
        for ((variant, canonical) in aliasToCanonical) {
            if (normalized == variant) return canonical
            if (normalized.startsWith("$variant ")) {
                val suffix = normalized.removePrefix(variant).trim()
                return "$canonical $suffix"
            }
        }
        return normalized
    }

    private fun extractSeasonSignature(normalized: String): String {
        val seasonMatch = Regex("""\bs(\d{1,2})\b""").find(normalized)?.groupValues?.get(1)
        val partMatch = Regex("""\bp(\d{1,2})\b""").find(normalized)?.groupValues?.get(1)
        val isFinal = Regex("""\bfinal\b""").containsMatchIn(normalized)
        val trailingNum = Regex("""\b([2-9]|1[0-5])$""").find(normalized)?.groupValues?.get(1)
        val season = seasonMatch ?: trailingNum ?: "1"
        val part = partMatch ?: "1"
        return "s$season-p$part-${if (isFinal) "f" else "n"}"
    }

    private fun stripSeasonTokens(normalized: String): String =
        normalized
            .replace(Regex("""\b[sp]\d{1,2}\b"""), " ")
            .replace(Regex("""\bfinal\b"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun significantTokens(text: String): Set<String> =
        text.split(' ')
            .filter { it.length >= 2 && it !in stopWords }
            .toSet()

    private fun boundedLevenshtein(a: String, b: String, maxDistance: Int): Int {
        if (a == b) return 0
        if (kotlin.math.abs(a.length - b.length) > maxDistance) return maxDistance + 1
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            var rowMin = i
            val ca = a[i - 1]
            for (j in 1..b.length) {
                val cost = if (ca == b[j - 1]) 0 else 1
                val v = minOf(
                    prev[j] + 1,
                    curr[j - 1] + 1,
                    prev[j - 1] + cost
                )
                curr[j] = v
                if (v < rowMin) rowMin = v
            }
            if (rowMin > maxDistance) return maxDistance + 1
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }

    private fun computeRelevanceScore(
        item: GlobalSearchItem,
        qNorm: String,
        qTokens: List<String>
    ): Int {
        var score = 0
        val titleNorm = normalizeTitleKey(item.title)
        if (qNorm.isNotBlank()) {
            val qCompact = compactKey(qNorm)
            val tCompact = compactKey(titleNorm)
            when {
                titleNorm == qNorm || (qCompact.length >= 4 && tCompact == qCompact) -> score += 100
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
        "vi" -> "6"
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
