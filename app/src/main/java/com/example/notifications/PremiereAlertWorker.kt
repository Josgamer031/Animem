package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.data.FavoritesStore
import com.example.data.JkAnimeRepository
import com.example.data.UserPreferencesStore
import com.example.model.AnimeProvider
import com.example.model.AnimeSchedule
import com.example.model.LatestEpisode
import com.example.model.WatchStatus
import kotlinx.coroutines.flow.firstOrNull
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class ScheduledPremiereTarget(
    val animeKey: String,
    val providerId: String,
    val slug: String,
    val title: String,
    val dayKey: String,
    val releaseTime: String,
    val triggerAtMillis: Long,
    val hasExplicitClockTime: Boolean
)

object ScheduleReleaseTimeCalculator {
    private val DAY_KEY_MAP = mapOf(
        "lunes" to Calendar.MONDAY,
        "martes" to Calendar.TUESDAY,
        "miercoles" to Calendar.WEDNESDAY,
        "jueves" to Calendar.THURSDAY,
        "viernes" to Calendar.FRIDAY,
        "sabado" to Calendar.SATURDAY,
        "domingo" to Calendar.SUNDAY
    )

    private val TIME_REGEX = Regex(
        """\b(\d{1,2}):(\d{2})(?:\s*([ap])\.?\s*m\.?)?\b""",
        RegexOption.IGNORE_CASE
    )

    fun parseWeekday(rawDayKey: String): Int? {
        val clean = rawDayKey.lowercase(Locale.ROOT)
            .replace("á", "a")
            .replace("é", "e")
            .replace("í", "i")
            .replace("ó", "o")
            .replace("ú", "u")
            .trim()
        return DAY_KEY_MAP[clean]
            ?: DAY_KEY_MAP.entries.firstOrNull { (k, _) -> clean.contains(k) }?.value
    }

    fun parseReleaseTime(rawTime: String): Pair<Int, Int>? {
        val match = TIME_REGEX.find(rawTime.trim()) ?: return null
        val hourRaw = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        if (minute !in 0..59) return null

        val amPm = match.groupValues.getOrNull(3)?.lowercase(Locale.ROOT).orEmpty()
        val hour24 = when {
            amPm == "a" -> {
                if (hourRaw !in 1..12) return null
                if (hourRaw == 12) 0 else hourRaw
            }
            amPm == "p" -> {
                if (hourRaw !in 1..12) return null
                if (hourRaw == 12) 12 else hourRaw + 12
            }
            else -> {
                if (hourRaw !in 0..23) return null
                hourRaw
            }
        }
        return hour24 to minute
    }

    fun computeNextReleaseMillis(
        dayKey: String,
        releaseTime: String,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        allowDefaultClockIfBlank: Boolean = false,
        defaultHour24: Int = 12,
        defaultMinute: Int = 0
    ): Pair<Long, Boolean>? {
        val targetWeekday = parseWeekday(dayKey) ?: return null
        val parsedClock = parseReleaseTime(releaseTime)
        val hasExplicitClock = parsedClock != null
        val (hour24, minute) = parsedClock ?: if (allowDefaultClockIfBlank) {
            defaultHour24 to defaultMinute
        } else {
            return null
        }

        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            set(Calendar.HOUR_OF_DAY, hour24)
            set(Calendar.MINUTE, minute)
        }

        val currentCal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val currentWeekday = currentCal.get(Calendar.DAY_OF_WEEK)
        var daysUntil = (targetWeekday - currentWeekday + 7) % 7
        cal.add(Calendar.DAY_OF_YEAR, daysUntil)

        // If today's release minute already passed more than 90 seconds ago, schedule next week
        if (cal.timeInMillis < nowMillis - 90_000L) {
            cal.add(Calendar.DAY_OF_YEAR, 7)
        }

        val clampedTrigger = maxOf(cal.timeInMillis, nowMillis + 5_000L)
        return clampedTrigger to hasExplicitClock
    }

    fun findUpcomingPremieres(
        schedules: List<AnimeSchedule>,
        followedKeys: Set<String>,
        trackedFavoriteKeys: Set<String>,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<ScheduledPremiereTarget> {
        val allTargetKeys = (followedKeys + trackedFavoriteKeys).map { it.lowercase(Locale.ROOT) }.toSet()
        if (allTargetKeys.isEmpty() || schedules.isEmpty()) return emptyList()

        val earliestByKey = LinkedHashMap<String, ScheduledPremiereTarget>()
        for (schedule in schedules) {
            for (day in schedule.days) {
                for (item in day.items) {
                    val key = "${item.provider.id}:${item.slug}".lowercase(Locale.ROOT)
                    if (key !in allTargetKeys) continue
                    val isExplicitFollow = key in followedKeys
                    val computed = computeNextReleaseMillis(
                        dayKey = day.dayKey,
                        releaseTime = item.releaseTime,
                        nowMillis = nowMillis,
                        timeZone = timeZone,
                        allowDefaultClockIfBlank = isExplicitFollow
                    ) ?: continue
                    val (triggerAt, hasClock) = computed
                    val existing = earliestByKey[key]
                    if (existing == null || triggerAt < existing.triggerAtMillis) {
                        earliestByKey[key] = ScheduledPremiereTarget(
                            animeKey = key,
                            providerId = item.provider.id,
                            slug = item.slug,
                            title = item.title,
                            dayKey = day.dayKey,
                            releaseTime = item.releaseTime,
                            triggerAtMillis = triggerAt,
                            hasExplicitClockTime = hasClock
                        )
                    }
                }
            }
        }
        return earliestByKey.values.sortedBy { it.triggerAtMillis }
    }
}

class PremiereAlertWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefsStore = UserPreferencesStore(applicationContext)
        val prefs = prefsStore.preferencesFlow.firstOrNull()
        val forceCheck = inputData.getBoolean(KEY_FORCE_CHECK, false)
        val targetAnimeKey = inputData.getString(KEY_TARGET_ANIME_KEY).orEmpty().trim().lowercase(Locale.ROOT)
        val targetRetryCount = inputData.getInt(KEY_TARGET_RETRY_COUNT, 0)

        val followedKeys = prefs?.followedPremiereAnimes.orEmpty().map { it.lowercase(Locale.ROOT) }.toSet()
        if (!forceCheck && prefs?.premiereAlertsEnabled != true && followedKeys.isEmpty()) {
            return Result.success()
        }

        val favorites = FavoritesStore(applicationContext).favoritesFlow.firstOrNull().orEmpty()
        val trackedFavorites = favorites.filter {
            it.watchStatus == WatchStatus.WATCHING || it.watchStatus == WatchStatus.PLAN_TO_WATCH
        }
        val trackedFavoriteKeys = trackedFavorites.map { "${it.providerId}:${it.animeSlug}".lowercase(Locale.ROOT) }.toSet()

        val repository = JkAnimeRepository(applicationContext)
        val providersToFetch = buildSet {
            add(AnimeProvider.JKANIME)
            if (trackedFavorites.any { it.providerId == AnimeProvider.LATANIME.id } ||
                followedKeys.any { it.startsWith("${AnimeProvider.LATANIME.id}:") } ||
                targetAnimeKey.startsWith("${AnimeProvider.LATANIME.id}:") ||
                forceCheck
            ) {
                add(AnimeProvider.LATANIME)
            }
        }

        val allLatestEpisodes = mutableListOf<LatestEpisode>()
        val fetchedSchedules = mutableListOf<AnimeSchedule>()
        for (provider in providersToFetch) {
            val feed = repository.getHomeFeed(provider).getOrNull()
            if (feed != null) {
                allLatestEpisodes += feed.latestEpisodes
            }
            repository.getSchedule(provider).getOrNull()?.let { fetchedSchedules += it }
        }

        // Sync calendar-exact WorkManager triggers for all tracked/followed animes
        if (fetchedSchedules.isNotEmpty() && (prefs?.premiereAlertsEnabled == true || followedKeys.isNotEmpty())) {
            PremiereAlertScheduler.syncFromSchedules(
                context = applicationContext,
                schedules = fetchedSchedules,
                followedKeys = followedKeys,
                trackedFavoriteKeys = if (prefs?.premiereAlertsEnabled == true) trackedFavoriteKeys else emptySet()
            )
        }

        if (trackedFavorites.isEmpty() && followedKeys.isEmpty() && targetAnimeKey.isBlank()) {
            return Result.success()
        }

        val alreadyNotified = prefs?.notifiedPremiereKeys.orEmpty().toSet()
        val trackedByKey = trackedFavorites.associateBy { "${it.providerId}:${it.animeSlug}".lowercase(Locale.ROOT) }

        val matchedList = allLatestEpisodes
            .filter { ep ->
                val listKey = "${ep.provider.id}:${ep.animeSlug}".lowercase(Locale.ROOT)
                val premiereKey = "$listKey:${ep.episodeNumber}"
                val isTracked = trackedByKey.containsKey(listKey) || listKey in followedKeys || listKey == targetAnimeKey
                isTracked && premiereKey !in alreadyNotified
            }
            .distinctBy { "${it.provider.id}:${it.animeSlug}:${it.episodeNumber}" }
            .toMutableList()

        // If triggered at an exact calendar release minute for a specific anime and it's not in the home feed yet,
        // inspect the anime's detail page directly in case the episode was already published.
        if (targetAnimeKey.isNotBlank() && matchedList.none { "${it.provider.id}:${it.animeSlug}".lowercase(Locale.ROOT) == targetAnimeKey }) {
            val parts = targetAnimeKey.split(":", limit = 2)
            if (parts.size == 2) {
                val targetProvider = AnimeProvider.fromId(parts[0])
                val targetSlug = parts[1]
                val detail = repository.getAnimeDetail(targetSlug, targetProvider).getOrNull()
                val latestDetailEp = detail?.episodes?.maxByOrNull { it.number }
                if (detail != null && latestDetailEp != null) {
                    val detailPremiereKey = "$targetAnimeKey:${latestDetailEp.number}"
                    if (detailPremiereKey !in alreadyNotified) {
                        matchedList += LatestEpisode(
                            animeSlug = detail.slug,
                            animeTitle = detail.title,
                            episodeNumber = latestDetailEp.number,
                            episodeLabel = latestDetailEp.label.ifBlank { "Episodio ${latestDetailEp.number}" },
                            episodeUrl = latestDetailEp.url,
                            coverUrl = detail.coverUrl,
                            typeLabel = detail.type,
                            provider = detail.provider
                        )
                    } else if (targetRetryCount < MAX_EXACT_RETRIES) {
                        // Site hasn't published the new episode yet at the broadcast minute; retry shortly.
                        PremiereAlertScheduler.scheduleFollowUpCheck(
                            context = applicationContext,
                            animeKey = targetAnimeKey,
                            retryCount = targetRetryCount + 1,
                            delayMinutes = 4L
                        )
                    }
                } else if (targetRetryCount < MAX_EXACT_RETRIES) {
                    PremiereAlertScheduler.scheduleFollowUpCheck(
                        context = applicationContext,
                        animeKey = targetAnimeKey,
                        retryCount = targetRetryCount + 1,
                        delayMinutes = 4L
                    )
                }
            }
        }

        if (matchedList.isEmpty()) {
            return Result.success()
        }

        val canPost = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

        if (canPost) {
            ensureChannel()
            matchedList.take(4).forEachIndexed { idx, ep ->
                postEpisodeNotification(ep, idx)
            }
        }

        val keysToRecord = matchedList.map { "${it.provider.id}:${it.animeSlug}:${it.episodeNumber}" }
        prefsStore.recordNotifiedPremiereKeys(keysToRecord)
        return Result.success()
    }

    private fun postEpisodeNotification(ep: LatestEpisode, offset: Int) {
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        DeepLinkIntentHelper.putOpenPlayerExtras(
            intent = intent,
            slug = ep.animeSlug,
            episodeNumber = ep.episodeNumber.coerceAtLeast(1),
            animeTitle = ep.animeTitle,
            coverUrl = ep.coverUrl,
            providerId = ep.provider.id,
            episodeUrl = ep.episodeUrl
        )
        val requestCode = ("${ep.provider.id}:${ep.animeSlug}:${ep.episodeNumber}").hashCode()
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val epText = ep.episodeLabel.ifBlank { "Episodio ${ep.episodeNumber}" }
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_kitsune)
            .setContentTitle(
                applicationContext.getString(R.string.notification_premiere_title, ep.provider.displayName)
            )
            .setContentText("${ep.animeTitle} · $epText")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("${ep.animeTitle} acaba de estrenar $epText en ${ep.provider.displayName}. Toca para reproducirlo ahora.")
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        try {
            NotificationManagerCompat.from(applicationContext)
                .notify(NOTIFICATION_BASE_ID + offset + (ep.animeSlug.hashCode() and 0xFF), notification)
        } catch (_: SecurityException) {
            // Permission revoked concurrently
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    applicationContext.getString(R.string.notification_channel_premieres_name),
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = applicationContext.getString(R.string.notification_channel_premieres_desc)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    companion object {
        const val KEY_FORCE_CHECK = "force_check"
        const val KEY_TARGET_ANIME_KEY = "target_anime_key"
        const val KEY_TARGET_RETRY_COUNT = "target_retry_count"
        private const val MAX_EXACT_RETRIES = 2
        private const val CHANNEL_ID = "kitsune_premieres"
        private const val NOTIFICATION_BASE_ID = 5200
    }
}

object PremiereAlertScheduler {
    private const val PERIODIC_WORK_NAME = "kitsune_premiere_alerts_periodic"
    private const val IMMEDIATE_WORK_NAME = "kitsune_premiere_alerts_now"
    private const val EXACT_WORK_PREFIX = "kitsune_premiere_exact_"
    private const val PREFS_NAME = "kitsune_premiere_scheduler_prefs"
    private const val PREFS_SCHEDULED_KEYS = "scheduled_exact_keys"

    fun schedulePeriodic(context: Context) {
        val workManager = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull() ?: return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<PremiereAlertWorker>(3, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        workManager.enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun cancelPeriodic(context: Context) {
        val workManager = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull() ?: return
        workManager.cancelUniqueWork(PERIODIC_WORK_NAME)
        cancelAllExactSchedules(context)
    }

    fun triggerImmediateCheck(context: Context) {
        val workManager = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull() ?: return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val data = Data.Builder()
            .putBoolean(PremiereAlertWorker.KEY_FORCE_CHECK, true)
            .build()
        val request = OneTimeWorkRequestBuilder<PremiereAlertWorker>()
            .setConstraints(constraints)
            .setInputData(data)
            .build()
        workManager.enqueueUniqueWork(
            IMMEDIATE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun scheduleFollowUpCheck(
        context: Context,
        animeKey: String,
        retryCount: Int,
        delayMinutes: Long = 4L
    ) {
        val workManager = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull() ?: return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val data = Data.Builder()
            .putBoolean(PremiereAlertWorker.KEY_FORCE_CHECK, true)
            .putString(PremiereAlertWorker.KEY_TARGET_ANIME_KEY, animeKey)
            .putInt(PremiereAlertWorker.KEY_TARGET_RETRY_COUNT, retryCount)
            .build()
        val request = OneTimeWorkRequestBuilder<PremiereAlertWorker>()
            .setConstraints(constraints)
            .setInitialDelay(delayMinutes.coerceAtLeast(1L), TimeUnit.MINUTES)
            .setInputData(data)
            .build()
        workManager.enqueueUniqueWork(
            exactWorkName(animeKey),
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun syncFromSchedules(
        context: Context,
        schedules: List<AnimeSchedule>,
        followedKeys: Set<String>,
        trackedFavoriteKeys: Set<String>,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val workManager = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull() ?: return
        val upcoming = ScheduleReleaseTimeCalculator.findUpcomingPremieres(
            schedules = schedules,
            followedKeys = followedKeys,
            trackedFavoriteKeys = trackedFavoriteKeys,
            nowMillis = nowMillis
        ).take(20)

        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val previousKeys = prefs.getStringSet(PREFS_SCHEDULED_KEYS, emptySet()).orEmpty()
        val nextKeys = upcoming.map { it.animeKey }.toSet()

        (previousKeys - nextKeys).forEach { staleKey ->
            workManager.cancelUniqueWork(exactWorkName(staleKey))
        }

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        upcoming.forEach { target ->
            val delayMs = (target.triggerAtMillis - nowMillis).coerceAtLeast(5_000L)
            val data = Data.Builder()
                .putBoolean(PremiereAlertWorker.KEY_FORCE_CHECK, true)
                .putString(PremiereAlertWorker.KEY_TARGET_ANIME_KEY, target.animeKey)
                .putInt(PremiereAlertWorker.KEY_TARGET_RETRY_COUNT, 0)
                .build()
            val request = OneTimeWorkRequestBuilder<PremiereAlertWorker>()
                .setConstraints(constraints)
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .setInputData(data)
                .build()
            workManager.enqueueUniqueWork(
                exactWorkName(target.animeKey),
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        prefs.edit().putStringSet(PREFS_SCHEDULED_KEYS, nextKeys).apply()
    }

    private fun cancelAllExactSchedules(context: Context) {
        val workManager = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull() ?: return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val previousKeys = prefs.getStringSet(PREFS_SCHEDULED_KEYS, emptySet()).orEmpty()
        previousKeys.forEach { key ->
            workManager.cancelUniqueWork(exactWorkName(key))
        }
        prefs.edit().remove(PREFS_SCHEDULED_KEYS).apply()
    }

    private fun exactWorkName(animeKey: String): String =
        EXACT_WORK_PREFIX + animeKey.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9_\\-]"), "_")
}
