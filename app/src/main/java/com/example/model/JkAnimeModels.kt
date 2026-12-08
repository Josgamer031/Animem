package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

val KitsuneJson: Json = Json { ignoreUnknownKeys = true }

@Serializable
enum class AnimeProvider(
    val id: String,
    val displayName: String,
    val shortLabel: String,
    val baseUrl: String,
    val badgeText: String
) {
    ANIMEGRATIS(
        id = "animegratis",
        displayName = "AnimeGratis",
        shortLabel = "AnimeGratis",
        baseUrl = "https://animegratis.net",
        badgeText = "AnimeGratis"
    );

    fun audioTypeLabel(): String = "Sub / Dob"

    companion object {
        fun fromId(id: String?): AnimeProvider = ANIMEGRATIS
    }
}

data class AnimeSummary(
    val slug: String,
    val title: String,
    val url: String,
    val coverUrl: String,
    val type: String = "",
    val status: String = "",
    val episodeBadge: String = "",
    val synopsisSnippet: String = "",
    val provider: AnimeProvider = AnimeProvider.ANIMEGRATIS,
    val hasSub: Boolean = true,
    val hasDub: Boolean = false,
    val pairedSubSlug: String = slug,
    val pairedDubSlug: String = ""
) {
    val hasBothAudio: Boolean get() = hasSub && hasDub
    fun audioLabel(): String = when {
        hasDub && hasSub -> "Doblado · Subtitulado"
        hasDub -> "Doblado"
        else -> "Subtitulado"
    }
}

data class LatestEpisode(
    val animeSlug: String,
    val animeTitle: String,
    val episodeNumber: Int,
    val episodeLabel: String,
    val episodeUrl: String,
    val coverUrl: String,
    val typeLabel: String = "",
    val provider: AnimeProvider = AnimeProvider.ANIMEGRATIS,
    val hasSub: Boolean = true,
    val hasDub: Boolean = false
)

data class HomeFeed(
    val featured: List<AnimeSummary> = emptyList(),
    val latestEpisodes: List<LatestEpisode> = emptyList(),
    val airing: List<AnimeSummary> = emptyList(),
    val recentAdded: List<AnimeSummary> = emptyList(),
    val provider: AnimeProvider = AnimeProvider.ANIMEGRATIS
)

data class HomeSupplementarySections(
    val todayDayLabel: String = "",
    val todaySchedule: List<ScheduleItem> = emptyList(),
    val movies: List<AnimeSummary> = emptyList(),
    val ovas: List<AnimeSummary> = emptyList(),
    val completed: List<AnimeSummary> = emptyList(),
    val provider: AnimeProvider = AnimeProvider.ANIMEGRATIS
)

data class EpisodeItem(
    val number: Int,
    val label: String,
    val url: String,
    val thumbnailUrl: String = "",
    val provider: AnimeProvider = AnimeProvider.ANIMEGRATIS
)

data class EpisodePageRange(
    val page: Int,
    val label: String
)

data class AnimeRelation(
    val slug: String,
    val title: String,
    val coverUrl: String = "",
    val relationType: String = "Relacionado",
    val chronologyOrder: Int = 0,
    val yearHint: Int? = null,
    val isCurrent: Boolean = false,
    val provider: AnimeProvider = AnimeProvider.ANIMEGRATIS
)

data class AnimeDetail(
    val slug: String,
    val animeId: String,
    val title: String,
    val alternativeTitle: String = "",
    val coverUrl: String,
    val synopsis: String,
    val status: String = "",
    val type: String = "",
    val airedInfo: String = "",
    val totalEpisodesText: String = "",
    val genres: List<String> = emptyList(),
    val episodes: List<EpisodeItem> = emptyList(),
    val pageRanges: List<EpisodePageRange> = emptyList(),
    val relations: List<AnimeRelation> = emptyList(),
    val provider: AnimeProvider = AnimeProvider.ANIMEGRATIS,
    val hasSub: Boolean = true,
    val hasDub: Boolean = false,
    val hasCastellano: Boolean = false
) {
    val hasBothAudio: Boolean get() = hasSub && (hasDub || hasCastellano)
}

data class VideoServer(
    val name: String,
    val rawUrl: String,
    val decodedEmbedUrl: String,
    val isInternalJkPlayer: Boolean = false,
    val audioType: String = "" // "", "sub", "dub", "castellano"
)

data class EpisodePlaybackInfo(
    val servers: List<VideoServer>,
    val hasNextEpisode: Boolean? = null,
    val resolvedEpisodeUrl: String = ""
)

data class ResolvedVideo(
    val serverName: String,
    val streamUrl: String?,
    val embedUrl: String,
    val isDirectStream: Boolean,
    val headers: Map<String, String> = emptyMap(),
    val usedWebSniff: Boolean = false,
    val isHls: Boolean = false,
    val offlineCacheKey: String? = null
)

data class DirectoryPage(
    val items: List<AnimeSummary>,
    val currentPage: Int,
    val hasNextPage: Boolean
)

data class DirectoryFilter(
    val query: String = "",
    val status: String = "",
    val type: String = "",
    val genre: String = "",
    val audio: String = "all", // "all", "sub", "dub"
    val page: Int = 1,
    val provider: AnimeProvider = AnimeProvider.ANIMEGRATIS
)

@Serializable
data class WatchHistoryEntry(
    val animeSlug: String,
    val animeTitle: String,
    val coverUrl: String,
    val episodeNumber: Int,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val providerId: String = AnimeProvider.ANIMEGRATIS.id,
    val episodeUrl: String = "",
    val profileId: String = "default",
    val genres: List<String> = emptyList()
)

@Serializable
data class UserProfile(
    val id: String,
    val name: String,
    val avatarKey: String = "kitsune",
    val preferredProviderId: String = AnimeProvider.ANIMEGRATIS.id,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = createdAtMillis,
    val customAvatarPath: String = "",
    val pinHash: String = "",
    val customAvatarData: String = ""
) {
    val hasPin: Boolean
        get() = pinHash.isNotBlank()

    val hasCustomAvatar: Boolean
        get() = customAvatarPath.isNotBlank() || customAvatarData.isNotBlank()
}

sealed interface ProfilePinUpdate {
    data object Keep : ProfilePinUpdate
    data object Clear : ProfilePinUpdate
    data class Set(val pin: String) : ProfilePinUpdate
}

data class ScheduleItem(
    val slug: String,
    val title: String,
    val url: String,
    val coverUrl: String = "",
    val releaseTime: String = "",
    val episodeLabel: String = "",
    val provider: AnimeProvider = AnimeProvider.ANIMEGRATIS,
    val hasSub: Boolean = true,
    val hasDub: Boolean = false
)

data class ScheduleDay(
    val dayKey: String,
    val dayLabel: String,
    val items: List<ScheduleItem> = emptyList()
)

data class AnimeSchedule(
    val provider: AnimeProvider = AnimeProvider.ANIMEGRATIS,
    val days: List<ScheduleDay> = emptyList()
)

@Serializable
enum class WatchStatus(val label: String) {
    WATCHING("Viendo"),
    PLAN_TO_WATCH("Por ver"),
    COMPLETED("Completados"),
    DROPPED("Abandonados")
}

@Serializable
data class FavoriteAnime(
    val animeSlug: String,
    val animeTitle: String,
    val coverUrl: String = "",
    val type: String = "",
    val status: String = "",
    val totalEpisodesText: String = "",
    val providerId: String = AnimeProvider.ANIMEGRATIS.id,
    val profileId: String = "default",
    val addedAtMillis: Long = System.currentTimeMillis(),
    val watchStatus: WatchStatus = WatchStatus.WATCHING,
    val genres: List<String> = emptyList()
)

data class TopWatchedAnime(
    val animeSlug: String,
    val animeTitle: String,
    val coverUrl: String,
    val providerId: String,
    val episodesWatched: Int,
    val watchTimeMs: Long,
    val highestEpisode: Int
)

enum class WrappedPeriod(
    val id: String,
    val label: String,
    val shortLabel: String,
    val posterLabel: String
) {
    LAST_7_DAYS("7d", "Últimos 7 días", "7 días", "ÚLTIMOS 7 DÍAS"),
    THIS_MONTH("month", "Este mes", "Este mes", "ESTE MES"),
    ALL_TIME("all", "Todo el historial", "Todo", "TODO EL HISTORIAL")
}

data class TopGenreStat(
    val name: String,
    val episodesCount: Int,
    val percent: Int
)

data class SpiritCompanion(
    val id: String,
    val name: String,
    val title: String,
    val tagline: String,
    val traitBadge: String,
    val matchReason: String,
    val accentHex: Long
) {
    companion object {
        val DEFAULT = SpiritCompanion(
            id = "kitsune_spark",
            name = "Kitsune Chispa",
            title = "Espíritu de la Primera Llama",
            tagline = "Curioso, veloz y siempre listo para descubrir el próximo gran estreno.",
            traitBadge = "Explorador",
            matchReason = "Acompaña tus primeros episodios en KitsuneStream",
            accentHex = 0xFFFF6B4A
        )
    }
}

data class ProfileWatchStats(
    val totalEpisodesWatched: Int = 0,
    val uniqueAnimesWatched: Int = 0,
    val totalWatchTimeMs: Long = 0L,
    val watchingCount: Int = 0,
    val planToWatchCount: Int = 0,
    val completedCount: Int = 0,
    val droppedCount: Int = 0,
    val jkanimeEpisodesCount: Int = 0,
    val latanimeEpisodesCount: Int = 0,
    val topAnimes: List<TopWatchedAnime> = emptyList(),
    val topGenres: List<TopGenreStat> = emptyList(),
    val period: WrappedPeriod = WrappedPeriod.ALL_TIME,
    val activeDaysCount: Int = 0,
    val longestStreakDays: Int = 0,
    val currentStreakDays: Int = 0,
    val topGenresSharePercent: Int = 0,
    val favoriteHourRangeLabel: String = "Sin horario fijo",
    val favoriteWeekdayLabel: String = "Cualquier día",
    val otakuRankTitle: String = "Kitsune en Entrenamiento",
    val otakuRankSubtitle: String = "Tu aventura anime apenas comienza",
    val otakuAuraLabel: String = "Chispa Inicial",
    val spiritCompanion: SpiritCompanion = SpiritCompanion.DEFAULT
) {
    val totalInList: Int
        get() = watchingCount + planToWatchCount + completedCount + droppedCount

    val subPercent: Int
        get() {
            val total = jkanimeEpisodesCount + latanimeEpisodesCount
            if (total <= 0) return 0
            return ((jkanimeEpisodesCount * 100f) / total.toFloat()).toInt().coerceIn(0, 100)
        }

    val dubPercent: Int
        get() {
            val total = jkanimeEpisodesCount + latanimeEpisodesCount
            if (total <= 0) return 0
            return (100 - subPercent).coerceIn(0, 100)
        }

    val topAnime: TopWatchedAnime?
        get() = topAnimes.firstOrNull()

    val topGenre: TopGenreStat?
        get() = topGenres.firstOrNull()
}

fun computeProfileWatchStats(
    history: List<WatchHistoryEntry>,
    favorites: List<FavoriteAnime>,
    period: WrappedPeriod = WrappedPeriod.ALL_TIME,
    extraGenresByKey: Map<String, List<String>> = emptyMap(),
    nowMillis: Long = System.currentTimeMillis()
): ProfileWatchStats {
    val filteredHistory = when (period) {
        WrappedPeriod.ALL_TIME -> history
        WrappedPeriod.LAST_7_DAYS -> {
            val cutoff = nowMillis - 7L * 86_400_000L
            history.filter { it.updatedAtMillis >= cutoff }
        }
        WrappedPeriod.THIS_MONTH -> {
            val monthCal = java.util.Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(java.util.Calendar.DAY_OF_MONTH, 1)
                set(java.util.Calendar.HOUR_OF_DAY, 0)
                set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }
            val cutoff = monthCal.timeInMillis
            history.filter { it.updatedAtMillis >= cutoff }
        }
    }

    val distinctEpisodes = filteredHistory.distinctBy { "${it.providerId}:${it.animeSlug}:${it.episodeNumber}" }
    val uniqueAnimes = distinctEpisodes.distinctBy { "${it.providerId}:${it.animeSlug}" }.size

    fun entryWatchedMs(entry: WatchHistoryEntry): Long = when {
        entry.positionMs > 0L -> entry.positionMs
        entry.durationMs > 0L -> entry.durationMs
        else -> 0L
    }

    val totalMs = distinctEpisodes.sumOf(::entryWatchedMs)
    val latCount = distinctEpisodes.count { entry ->
        entry.providerId.equals("latanime", ignoreCase = true) ||
            entry.animeSlug.contains("latino", ignoreCase = true) ||
            entry.animeSlug.contains("doblado", ignoreCase = true) ||
            entry.episodeUrl.contains("doblado", ignoreCase = true) ||
            entry.episodeUrl.contains("latino", ignoreCase = true)
    }
    val jkCount = (distinctEpisodes.size - latCount).coerceAtLeast(0)
    val completedCount = favorites.count { it.watchStatus == WatchStatus.COMPLETED }

    // Aggregate top favorite genres weighted by watched episodes in the selected period
    val favoriteGenresByKey = favorites
        .filter { it.genres.isNotEmpty() }
        .associate { "${it.providerId}:${it.animeSlug}" to it.genres }
    val genreCounts = linkedMapOf<String, Int>()
    val genreCanonicalLabel = linkedMapOf<String, String>()
    distinctEpisodes.forEach { entry ->
        val key = "${entry.providerId}:${entry.animeSlug}"
        val rawGenres = when {
            entry.genres.isNotEmpty() -> entry.genres
            !favoriteGenresByKey[key].isNullOrEmpty() -> favoriteGenresByKey[key].orEmpty()
            !extraGenresByKey[key].isNullOrEmpty() -> extraGenresByKey[key].orEmpty()
            else -> emptyList()
        }
        rawGenres
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .forEach { genre ->
                val norm = genre.lowercase()
                genreCanonicalLabel.putIfAbsent(norm, genre)
                genreCounts[norm] = (genreCounts[norm] ?: 0) + 1
            }
    }
    val totalGenreHits = genreCounts.values.sum().coerceAtLeast(1)
    val topGenres = genreCounts.entries
        .sortedByDescending { it.value }
        .take(5)
        .map { (norm, count) ->
            val pct = ((count * 100f) / totalGenreHits.toFloat()).toInt().coerceIn(1, 100)
            TopGenreStat(
                name = genreCanonicalLabel[norm] ?: norm,
                episodesCount = count,
                percent = pct
            )
        }

    // Top 5 most-watched animes grouped by provider + slug
    val topAnimes = distinctEpisodes
        .groupBy { "${it.providerId}:${it.animeSlug}" }
        .values
        .map { group ->
            val latest = group.maxByOrNull { it.updatedAtMillis } ?: group.first()
            val bestCover = group.firstOrNull { it.coverUrl.isNotBlank() }?.coverUrl
                ?: favorites.firstOrNull {
                    it.animeSlug == latest.animeSlug && it.providerId == latest.providerId && it.coverUrl.isNotBlank()
                }?.coverUrl.orEmpty()
            TopWatchedAnime(
                animeSlug = latest.animeSlug,
                animeTitle = latest.animeTitle.ifBlank { latest.animeSlug },
                coverUrl = bestCover,
                providerId = latest.providerId,
                episodesWatched = group.size,
                watchTimeMs = group.sumOf(::entryWatchedMs),
                highestEpisode = group.maxOfOrNull { it.episodeNumber } ?: 1
            )
        }
        .sortedWith(
            compareByDescending<TopWatchedAnime> { it.episodesWatched }
                .thenByDescending { it.watchTimeMs }
                .thenByDescending { it.highestEpisode }
        )
        .take(5)

    // Calendar days, streak, peak hour range, and favorite weekday from real history timestamps
    val validTimestamps = filteredHistory.map { it.updatedAtMillis }.filter { it > 0L }
    val cal = java.util.Calendar.getInstance()
    val dayKeys = sortedSetOf<Long>()
    val hourBuckets = IntArray(4) // 0: madrugada, 1: mañana, 2: tarde, 3: noche
    val weekdayCounts = IntArray(8) // Calendar.SUNDAY (1)..Calendar.SATURDAY (7)

    validTimestamps.forEach { ts ->
        cal.timeInMillis = ts
        val hour = cal.get(java.util.Calendar.HOUR_OF_DAY)
        val bucket = when (hour) {
            in 0..5 -> 0
            in 6..11 -> 1
            in 12..18 -> 2
            else -> 3
        }
        hourBuckets[bucket]++
        val dow = cal.get(java.util.Calendar.DAY_OF_WEEK)
        if (dow in 1..7) weekdayCounts[dow]++

        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        dayKeys.add(cal.timeInMillis / 86_400_000L)
    }

    var longestStreak = 0
    var currentStreak = 0
    var prevDay: Long? = null
    for (day in dayKeys) {
        if (prevDay != null && day == prevDay + 1L) {
            currentStreak++
        } else {
            currentStreak = 1
        }
        if (currentStreak > longestStreak) longestStreak = currentStreak
        prevDay = day
    }

    // Active current streak ending today or yesterday
    cal.timeInMillis = nowMillis
    cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
    cal.set(java.util.Calendar.MINUTE, 0)
    cal.set(java.util.Calendar.SECOND, 0)
    cal.set(java.util.Calendar.MILLISECOND, 0)
    val todayDayKey = cal.timeInMillis / 86_400_000L
    var activeStreakDays = 0
    if (dayKeys.isNotEmpty()) {
        val lastDay = dayKeys.last()
        if (lastDay == todayDayKey || lastDay == todayDayKey - 1L) {
            var cursor = lastDay
            while (cursor in dayKeys) {
                activeStreakDays++
                cursor--
            }
        }
    }

    val peakBucket = if (validTimestamps.isEmpty()) -1 else hourBuckets.indices.maxByOrNull { hourBuckets[it] } ?: -1
    val favoriteHourLabel = when (peakBucket) {
        0 -> "Madrugada (00:00 – 05:59)"
        1 -> "Mañana (06:00 – 11:59)"
        2 -> "Tarde (12:00 – 18:59)"
        3 -> "Noche (19:00 – 23:59)"
        else -> "Sin horario definido"
    }

    val peakDow = if (validTimestamps.isEmpty()) -1 else (1..7).maxByOrNull { weekdayCounts[it] } ?: -1
    val favoriteWeekdayLabel = when (peakDow) {
        java.util.Calendar.MONDAY -> "Lunes"
        java.util.Calendar.TUESDAY -> "Martes"
        java.util.Calendar.WEDNESDAY -> "Miércoles"
        java.util.Calendar.THURSDAY -> "Jueves"
        java.util.Calendar.FRIDAY -> "Viernes"
        java.util.Calendar.SATURDAY -> "Sábado"
        java.util.Calendar.SUNDAY -> "Domingo"
        else -> "Todos los días"
    }

    val totalHours = totalMs / 3_600_000L
    val totalAudioEps = (jkCount + latCount).coerceAtLeast(1)
    val subRatio = jkCount.toFloat() / totalAudioEps.toFloat()
    val (rankTitle, rankSubtitle, auraLabel) = when {
        distinctEpisodes.isEmpty() -> Triple(
            "Kitsune en Entrenamiento",
            "Mira tus primeros episodios para revelar tu esencia anime.",
            "Chispa Inicial"
        )
        totalHours >= 40L || distinctEpisodes.size >= 120 -> Triple(
            "Shogun del Maratón",
            "Dominas temporadas completas sin pestañear.",
            "Llama Carmesí"
        )
        peakBucket == 0 && distinctEpisodes.size >= 10 -> Triple(
            "Búho de Shibuya",
            "Tus mejores episodios ocurren cuando todos duermen.",
            "Neón Nocturno"
        )
        longestStreak >= 7 -> Triple(
            "Guardián de la Racha",
            "Constancia legendaria: $longestStreak días seguidos de anime.",
            "Rayo Dorado"
        )
        completedCount >= 8 -> Triple(
            "Coleccionista de Finales",
            "No dejas ninguna historia a medias.",
            "Aura Índigo"
        )
        latCount >= 6 && subRatio <= 0.25f -> Triple(
            "Alma Latina",
            "El doblaje latino es tu idioma oficial del anime.",
            "Sol Tropical"
        )
        jkCount >= 6 && subRatio >= 0.80f -> Triple(
            "Purista del Sub",
            "Voces originales en japonés y subtítulos siempre.",
            "Sakura Eléctrica"
        )
        uniqueAnimes >= 10 -> Triple(
            "Viajero de Isekais",
            "Saltas entre mundos e historias nuevas cada semana.",
            "Brisa Estelar"
        )
        else -> Triple(
            "Explorador Otaku",
            "Tu lista y tu historial siguen creciendo con grandes historias.",
            "Pulso Kitsune"
        )
    }

    val topGenresSharePercent = topGenres.take(3).sumOf { it.percent }.coerceIn(0, 100)
    val primaryGenreName = topGenres.firstOrNull()?.name.orEmpty()
    val primaryGenreNorm = java.text.Normalizer.normalize(primaryGenreName.lowercase(), java.text.Normalizer.Form.NFD)
        .replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")

    val spiritCompanion = when {
        distinctEpisodes.isEmpty() -> SpiritCompanion.DEFAULT
        primaryGenreNorm.contains("accion") || primaryGenreNorm.contains("shonen") ||
            primaryGenreNorm.contains("artes marciales") || primaryGenreNorm.contains("superpoderes") -> SpiritCompanion(
            id = "crimson_kitsune",
            name = "Kitsune Carmesí",
            title = "Espíritu de Batalla",
            tagline = "Vive por los clímax épicos, los power-ups imposibles y los arcos de torneo.",
            traitBadge = "Energía Alta",
            matchReason = "Tu género dominante es $primaryGenreName (${topGenres.firstOrNull()?.percent ?: 0}%)",
            accentHex = 0xFFFF5252
        )
        primaryGenreNorm.contains("fantasia") || primaryGenreNorm.contains("magia") ||
            primaryGenreNorm.contains("aventura") || primaryGenreNorm.contains("isekai") -> SpiritCompanion(
            id = "astral_dragon",
            name = "Dragón Estelar",
            title = "Guardián de Otros Mundos",
            tagline = "Siempre listo para cruzar un portal y explorar reinos mágicos sin mapa.",
            traitBadge = "Soñador",
            matchReason = "Aventurero por tu pasión en $primaryGenreName (${topGenres.firstOrNull()?.percent ?: 0}%)",
            accentHex = 0xFF7C4DFF
        )
        primaryGenreNorm.contains("romance") || primaryGenreNorm.contains("shojo") ||
            primaryGenreNorm.contains("drama") -> SpiritCompanion(
            id = "sakura_mochi",
            name = "Sakura Mochi",
            title = "Emisario del Corazón",
            tagline = "Disfruta cada mirada bajo los cerezos y nunca perdona un final agridulce.",
            traitBadge = "Emotivo",
            matchReason = "Elegido por tu afinidad con $primaryGenreName (${topGenres.firstOrNull()?.percent ?: 0}%)",
            accentHex = 0xFFFF6EC7
        )
        primaryGenreNorm.contains("comedia") || primaryGenreNorm.contains("parodia") ||
            primaryGenreNorm.contains("recuentos") || primaryGenreNorm.contains("escolar") ||
            primaryGenreNorm.contains("slice") -> SpiritCompanion(
            id = "tanuki_chill",
            name = "Tanuki Chispa",
            title = "Maestro del Buen Rollo",
            tagline = "Convierte cualquier tarde en risas, ramen y episodios ligeros sin estrés.",
            traitBadge = "Buena Vibra",
            matchReason = "Conectado con tus maratones de $primaryGenreName (${topGenres.firstOrNull()?.percent ?: 0}%)",
            accentHex = 0xFFFFB74D
        )
        primaryGenreNorm.contains("misterio") || primaryGenreNorm.contains("suspenso") ||
            primaryGenreNorm.contains("psicologico") || primaryGenreNorm.contains("terror") ||
            primaryGenreNorm.contains("seinen") -> SpiritCompanion(
            id = "shadow_wolf",
            name = "Lobo Sombrío",
            title = "Estratega de las Sombras",
            tagline = "Ama los giros de guion, las teorías oscuras y los duelos de ingenio.",
            traitBadge = "Analítico",
            matchReason = "Forjado por tu gusto en $primaryGenreName (${topGenres.firstOrNull()?.percent ?: 0}%)",
            accentHex = 0xFF40C4FF
        )
        primaryGenreNorm.contains("ciencia ficcion") || primaryGenreNorm.contains("mecha") ||
            primaryGenreNorm.contains("sci") || primaryGenreNorm.contains("espacial") -> SpiritCompanion(
            id = "neon_owl",
            name = "Búho Neón",
            title = "Sabio del Futuro",
            tagline = "Fascinado por futuros distópicos, mechas gigantes y mundos cyberpunk.",
            traitBadge = "Visionario",
            matchReason = "Desbloqueado por tu gusto en $primaryGenreName (${topGenres.firstOrNull()?.percent ?: 0}%)",
            accentHex = 0xFF00E5FF
        )
        primaryGenreNorm.contains("deportes") || longestStreak >= 5 -> SpiritCompanion(
            id = "thunder_inu",
            name = "Inu Relámpago",
            title = "Espíritu Imparable",
            tagline = "Disciplina y constancia: un episodio más antes de dormir nunca falla.",
            traitBadge = "Constante",
            matchReason = if (longestStreak >= 5) {
                "Racha máxima de $longestStreak días seguidos viendo anime"
            } else {
                "Impulsado por tu pasión en $primaryGenreName"
            },
            accentHex = 0xFFFFD740
        )
        peakBucket == 0 -> SpiritCompanion(
            id = "midnight_owl",
            name = "Búho Sabio",
            title = "Centinela de Madrugada",
            tagline = "Cuando la ciudad duerme, tus mejores episodios apenas comienzan.",
            traitBadge = "Nocturno",
            matchReason = "Tu horario pico es de madrugada",
            accentHex = 0xFF8C9EFF
        )
        else -> SpiritCompanion(
            id = "wandering_neko",
            name = "Neko Errante",
            title = "Viajero de Géneros",
            tagline = "Libre y ecléctico: salta de una historia a otra siguiendo su instinto.",
            traitBadge = "Versátil",
            matchReason = "Has explorado $uniqueAnimes animes distintos",
            accentHex = 0xFF69F0AE
        )
    }

    return ProfileWatchStats(
        totalEpisodesWatched = distinctEpisodes.size,
        uniqueAnimesWatched = uniqueAnimes,
        totalWatchTimeMs = totalMs,
        watchingCount = favorites.count { it.watchStatus == WatchStatus.WATCHING },
        planToWatchCount = favorites.count { it.watchStatus == WatchStatus.PLAN_TO_WATCH },
        completedCount = completedCount,
        droppedCount = favorites.count { it.watchStatus == WatchStatus.DROPPED },
        jkanimeEpisodesCount = jkCount,
        latanimeEpisodesCount = latCount,
        topAnimes = topAnimes,
        topGenres = topGenres,
        period = period,
        activeDaysCount = dayKeys.size,
        longestStreakDays = longestStreak,
        currentStreakDays = activeStreakDays,
        topGenresSharePercent = topGenresSharePercent,
        favoriteHourRangeLabel = favoriteHourLabel,
        favoriteWeekdayLabel = favoriteWeekdayLabel,
        otakuRankTitle = rankTitle,
        otakuRankSubtitle = rankSubtitle,
        otakuAuraLabel = auraLabel,
        spiritCompanion = spiritCompanion
    )
}

fun formatWatchDuration(ms: Long): String {
    if (ms <= 0L) return "0 min"
    val totalMinutes = (ms / 60_000L).coerceAtLeast(1L)
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
        hours > 0L -> "${hours}h"
        else -> "${minutes} min"
    }
}

sealed interface LaunchDeepLink {
    data class OpenPlayer(
        val slug: String,
        val episodeNumber: Int,
        val animeTitle: String = "",
        val coverUrl: String = "",
        val providerId: String = AnimeProvider.ANIMEGRATIS.id,
        val episodeUrl: String = ""
    ) : LaunchDeepLink

    data class OpenAnimeDetail(
        val slug: String,
        val providerId: String = AnimeProvider.ANIMEGRATIS.id
    ) : LaunchDeepLink

    data class OpenTab(
        val tabId: String
    ) : LaunchDeepLink
}

@Serializable
enum class AppColorTheme(
    val label: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val tertiaryHex: Long
) {
    KITSUNE_RED("Carmesí", 0xFFFF3B5C, 0xFFFFB84D, 0xFF38BDF8),
    SAKURA_PINK("Sakura", 0xFFFF4D9E, 0xFFC084FC, 0xFF38BDF8),
    CYBER_CYAN("Cian", 0xFF06B6D4, 0xFF818CF8, 0xFFF472B6),
    EMERALD_JADE("Esmeralda", 0xFF10B981, 0xFFFBBF24, 0xFF38BDF8),
    SOLAR_GOLD("Solar", 0xFFF59E0B, 0xFFFF4D6D, 0xFF2DD4BF)
}

data class CloudSyncState(
    val isSignedIn: Boolean = false,
    val userEmail: String = "",
    val userName: String = "",
    val isSyncing: Boolean = false,
    val lastSyncedAtMillis: Long = 0L,
    val syncedProfilesCount: Int = 0,
    val syncedFavoritesCount: Int = 0,
    val syncedHistoryCount: Int = 0,
    val errorMessage: String? = null
)

@Serializable
enum class DownloadStatus {
    QUEUED,
    RESOLVING,
    DOWNLOADING,
    COMPLETED,
    FAILED,
    PAUSED
}

@Serializable
data class OfflineEpisodeDownload(
    val id: String,
    val animeSlug: String,
    val animeTitle: String,
    val coverUrl: String = "",
    val episodeNumber: Int,
    val episodeUrl: String = "",
    val providerId: String = AnimeProvider.ANIMEGRATIS.id,
    val streamUrl: String = "",
    val isHls: Boolean = false,
    val headers: Map<String, String> = emptyMap(),
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progressPercent: Int = 0,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val errorMessage: String? = null,
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    companion object {
        fun buildId(providerId: String, animeSlug: String, episodeNumber: Int): String =
            "${providerId.lowercase()}:${animeSlug.lowercase()}:$episodeNumber"
    }
}

@Serializable
data class CustomAnimeCollection(
    val id: String,
    val name: String,
    val profileId: String = "default",
    val animeKeys: List<String> = emptyList(),
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    companion object {
        fun buildAnimeKey(providerId: String, animeSlug: String): String =
            "${providerId.lowercase()}:${animeSlug.lowercase()}"
    }
}

data class OfflineStorageStats(
    val cachedBytes: Long = 0L,
    val freeDeviceBytes: Long = 0L
)

@Serializable
data class UserPreferences(
    val autoPlayNext: Boolean = true,
    val autoSkipOpening: Boolean = false,
    val recentSearches: List<String> = emptyList(),
    val hasCompletedOnboarding: Boolean = false,
    val premiereAlertsEnabled: Boolean = false,
    val notifiedPremiereKeys: List<String> = emptyList(),
    val colorTheme: AppColorTheme = AppColorTheme.KITSUNE_RED,
    val amoledBlack: Boolean = false,
    val episodesWatchedForAds: Int = 0,
    val isAdFree: Boolean = false,
    val payPalOrderId: String = "",
    val adFreeOwnerUid: String = "",
    val downloadsWifiOnly: Boolean = false,
    val hasSeenAdFreeWelcome: Boolean = false,
    val followedPremiereAnimes: List<String> = emptyList(),
    val seenCommunityPostReplies: Map<String, Int> = emptyMap(),
    val recentSearchesByProfile: Map<String, List<String>> = emptyMap(),
    val appWallpaperUri: String = "",
    val appWallpaperDimAlpha: Float = 0.62f,
    val preferredAudio: String = "ask" // "ask", "sub", "dub"
) {
    val isDubPreferred: Boolean get() = preferredAudio.equals("dub", ignoreCase = true)
    val isSubPreferred: Boolean get() = preferredAudio.equals("sub", ignoreCase = true)
    val shouldAskAudio: Boolean get() = !isDubPreferred && !isSubPreferred

    fun recentSearchesForProfile(profileId: String): List<String> {
        val cleanId = profileId.trim().ifBlank { "default" }
        recentSearchesByProfile[cleanId]?.let { return it }
        return if (cleanId == "default") recentSearches else emptyList()
    }
}

data class AppWallpaperConfig(
    val wallpaperSource: String = "",
    val dimAlpha: Float = 0.62f
) {
    val isEnabled: Boolean
        get() = wallpaperSource.isNotBlank()
}

enum class CommunityTopic(val id: String, val label: String) {
    GENERAL("GENERAL", "General"),
    RECOMMENDATION("RECOMMENDATION", "Recomendación"),
    DEBATE("DEBATE", "Debate"),
    REVIEW("REVIEW", "Reseña"),
    QUESTION("QUESTION", "Pregunta");

    companion object {
        fun fromId(raw: String?): CommunityTopic =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: GENERAL
    }
}

@Keep
@IgnoreExtraProperties
data class CommunityPost(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorName: String = "Otaku",
    val authorAvatarKey: String = "kitsune",
    val authorAvatarUrl: String = "",
    val topic: String = CommunityTopic.GENERAL.id,
    val content: String = "",
    val spoiler: Boolean = false,
    val animeSlug: String = "",
    val animeTitle: String = "",
    val providerId: String = AnimeProvider.ANIMEGRATIS.id,
    val likesCount: Int = 0,
    val likedUserIds: List<String> = emptyList(),
    val repliesCount: Int = 0,
    val lastReplyId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val createdAtMillis: Long
        get() = createdAt?.toDate()?.time ?: 0L

    fun topicEnum(): CommunityTopic = CommunityTopic.fromId(topic)
}

@Keep
@IgnoreExtraProperties
data class CommunityReply(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorName: String = "Otaku",
    val authorAvatarKey: String = "kitsune",
    val authorAvatarUrl: String = "",
    val postId: String = "",
    val text: String = "",
    val spoiler: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val createdAtMillis: Long
        get() = createdAt?.toDate()?.time ?: 0L
}

enum class NewsCategory(
    val id: String,
    val label: String,
    val pathSegment: String,
    val wpSlug: String
) {
    ALL("all", "Todas", "", ""),
    ANIME("anime", "Anime", "noticias/anime", "anime"),
    MANGA("manga", "Manga", "noticias/manga", "manga"),
    CULTURA("cultura", "Cultura Otaku", "noticias/cultura-otaku", "cultura-otaku"),
    VIDEOJUEGOS("videojuegos", "Videojuegos", "noticias/videojuegos", "videojuegos"),
    RESENAS("resenas", "Reseñas", "resenas", "resenas");

    companion object {
        fun fromId(id: String?): NewsCategory =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: ALL
    }
}

data class AnimeNewsArticle(
    val id: String,
    val title: String,
    val summary: String,
    val url: String,
    val imageUrl: String = "",
    val categoryLabel: String = "Noticias",
    val author: String = "SomosKudasai",
    val publishedLabel: String = "",
    val publishedMillis: Long = 0L,
    val contentParagraphs: List<String> = emptyList()
)

data class AnimeNewsPage(
    val articles: List<AnimeNewsArticle> = emptyList(),
    val category: NewsCategory = NewsCategory.ALL,
    val currentPage: Int = 1,
    val hasNextPage: Boolean = false
)

data class AnimeNewsDetail(
    val article: AnimeNewsArticle,
    val paragraphs: List<String> = emptyList(),
    val inlineImages: List<String> = emptyList()
)

enum class GlobalAudioFilter(val label: String) {
    ALL("Todos"),
    DUBBED("Doblado"),
    SUBBED("Subtitulado")
}

data class GlobalSearchItem(
    val id: String,
    val title: String,
    val coverUrl: String,
    val type: String = "",
    val status: String = "",
    val episodeBadge: String = "",
    val jkAnime: AnimeSummary? = null,
    val latAnime: AnimeSummary? = null
) {
    val hasSub: Boolean get() = jkAnime != null
    val hasDub: Boolean get() = latAnime != null
    val hasBoth: Boolean get() = hasSub && hasDub
    val primarySummary: AnimeSummary
        get() = jkAnime ?: latAnime ?: throw IllegalStateException("GlobalSearchItem must have at least one provider")
}

data class GlobalSearchPage(
    val items: List<GlobalSearchItem> = emptyList(),
    val currentPage: Int = 1,
    val hasNextPage: Boolean = false,
    val jkHasNextPage: Boolean = false,
    val latHasNextPage: Boolean = false,
    val jkRawItems: List<AnimeSummary> = emptyList(),
    val latRawItems: List<AnimeSummary> = emptyList()
)

enum class ShortsFilter(val id: String) {
    ALL("all"),
    SAVED("saved"),
    MINE("mine")
}

@Keep
@IgnoreExtraProperties
data class AnimeShort(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorName: String = "Otaku",
    val authorAvatarKey: String = "kitsune",
    val authorAvatarUrl: String = "",
    val animeSlug: String = "",
    val animeTitle: String = "",
    val coverUrl: String = "",
    val providerId: String = AnimeProvider.ANIMEGRATIS.id,
    val episodeNumber: Int = 1,
    val episodeUrl: String = "",
    val startPositionMs: Long = 0L,
    val endPositionMs: Long = 15_000L,
    val caption: String = "",
    val synopsis: String = "",
    val genres: List<String> = emptyList(),
    val seasonLabel: String = "",
    val spoiler: Boolean = false,
    val likesCount: Int = 0,
    val likedUserIds: List<String> = emptyList(),
    val savesCount: Int = 0,
    val savedUserIds: List<String> = emptyList(),
    val commentsCount: Int = 0,
    val lastCommentId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val createdAtMillis: Long
        get() = createdAt?.toDate()?.time ?: 0L

    val durationMs: Long
        get() = (endPositionMs - startPositionMs).coerceAtLeast(3_000L)

    val streamCacheKey: String
        get() = "${providerId}:${animeSlug}:${episodeNumber}"

    fun isLikedBy(uid: String?): Boolean = !uid.isNullOrBlank() && uid in likedUserIds

    fun isSavedBy(uid: String?): Boolean = !uid.isNullOrBlank() && uid in savedUserIds

    fun providerEnum(): AnimeProvider = AnimeProvider.fromId(providerId)

    fun audioLabel(): String =
        if (providerId.equals("latanime", ignoreCase = true) ||
            animeSlug.contains("latino", ignoreCase = true) ||
            animeSlug.contains("doblado", ignoreCase = true) ||
            episodeUrl.contains("latino", ignoreCase = true) ||
            episodeUrl.contains("doblado", ignoreCase = true)
        ) {
            "Doblado Latino"
        } else {
            "Subtitulado"
        }
}

@Keep
@IgnoreExtraProperties
data class AnimeShortComment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorName: String = "Otaku",
    val authorAvatarKey: String = "kitsune",
    val authorAvatarUrl: String = "",
    val shortId: String = "",
    val text: String = "",
    val spoiler: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val createdAtMillis: Long
        get() = createdAt?.toDate()?.time ?: 0L
}

fun formatClipTimestampMs(ms: Long): String {
    val safeSec = (ms.coerceAtLeast(0L) / 1000L)
    val hours = safeSec / 3600L
    val minutes = (safeSec % 3600L) / 60L
    val seconds = safeSec % 60L
    return if (hours > 0L) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}
