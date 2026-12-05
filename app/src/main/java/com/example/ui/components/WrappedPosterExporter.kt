package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.text.TextPaint
import android.text.TextUtils
import android.util.Base64
import androidx.core.content.FileProvider
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.model.AnimeProvider
import com.example.model.ProfileWatchStats
import com.example.model.UserProfile
import com.example.model.formatWatchDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class WrappedThemePalette(
    val id: String,
    val label: String,
    val bgTop: Long,
    val bgMid: Long,
    val bgBottom: Long,
    val accentPrimary: Long,
    val accentSecondary: Long,
    val accentGlow: Long
) {
    KITSUNE(
        id = "kitsune",
        label = "Kitsune",
        bgTop = 0xFF1A0714,
        bgMid = 0xFF0E0B1D,
        bgBottom = 0xFF08111F,
        accentPrimary = 0xFFFF3D6E,
        accentSecondary = 0xFF38BDF8,
        accentGlow = 0xFFFF6B35
    ),
    SAKURA(
        id = "sakura",
        label = "Sakura",
        bgTop = 0xFF280923,
        bgMid = 0xFF160B29,
        bgBottom = 0xFF0B0D20,
        accentPrimary = 0xFFF472B6,
        accentSecondary = 0xFFC084FC,
        accentGlow = 0xFFFB7185
    ),
    SHIBUYA(
        id = "shibuya",
        label = "Shibuya",
        bgTop = 0xFF051924,
        bgMid = 0xFF0B112B,
        bgBottom = 0xFF160929,
        accentPrimary = 0xFF22D3EE,
        accentSecondary = 0xFFA855F7,
        accentGlow = 0xFF34D399
    ),
    SOLAR(
        id = "solar",
        label = "Solar",
        bgTop = 0xFF241104,
        bgMid = 0xFF160B17,
        bgBottom = 0xFF0B0A14,
        accentPrimary = 0xFFFBBF24,
        accentSecondary = 0xFFFB7185,
        accentGlow = 0xFFF97316
    )
}

object WrappedPosterExporter {

    private const val WIDTH = 1080
    private const val HEIGHT = 1920

    fun currentPeriodStamp(): String {
        val fmt = SimpleDateFormat("MMMM yyyy", Locale("es", "ES"))
        return fmt.format(Date()).replaceFirstChar { it.uppercaseChar() }
    }

    suspend fun shareWrappedPoster(
        context: Context,
        profile: UserProfile,
        stats: ProfileWatchStats,
        palette: WrappedThemePalette
    ): Result<Unit> = runCatching {
        val file = withContext(Dispatchers.IO) {
            val avatarBitmap = loadProfileAvatarBitmap(context, profile)
            val coverBitmaps = stats.topAnimes.take(3).map { anime ->
                loadRemoteBitmap(context, anime.coverUrl)
            }
            val bitmap = renderPosterBitmap(
                profile = profile,
                stats = stats,
                palette = palette,
                avatarBitmap = avatarBitmap,
                topCovers = coverBitmaps
            )
            val shareDir = File(context.cacheDir, "wrapped_shares").apply {
                if (!exists()) mkdirs()
                // Clean up older exports to keep cache small
                listFiles()?.sortedByDescending { it.lastModified() }?.drop(4)?.forEach { it.delete() }
            }
            val outFile = File(shareDir, "kitsune_wrapped_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, stream)
            }
            bitmap.recycle()
            avatarBitmap?.recycle()
            coverBitmaps.forEach { it?.recycle() }
            outFile
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val caption = buildShareCaption(profile.name, stats)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, caption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, "Compartir mi Kitsune Wrapped").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun buildShareCaption(profileName: String, stats: ProfileWatchStats): String {
        val topLine = stats.topAnime?.let { " · Anime #1: ${it.animeTitle}" }.orEmpty()
        return "Mi Kitsune Wrapped ($profileName): ${formatWatchDuration(stats.totalWatchTimeMs)}, " +
            "${stats.totalEpisodesWatched} episodios vistos$topLine · Rango: ${stats.otakuRankTitle}."
    }

    private suspend fun loadRemoteBitmap(context: Context, url: String): Bitmap? {
        if (url.isBlank()) return null
        return runCatching {
            val req = ImageRequest.Builder(context)
                .data(url)
                .allowHardware(false)
                .size(280, 390)
                .build()
            val result = context.imageLoader.execute(req)
            val drawable = (result as? SuccessResult)?.drawable
            (drawable as? BitmapDrawable)?.bitmap?.copy(Bitmap.Config.ARGB_8888, false)
        }.getOrNull()
    }

    private fun loadProfileAvatarBitmap(context: Context, profile: UserProfile): Bitmap? {
        runCatching {
            val path = profile.customAvatarPath.trim()
            if (path.isNotBlank()) {
                val f = File(path)
                if (f.exists() && f.isFile) {
                    BitmapFactory.decodeFile(f.absolutePath)?.let { return it }
                }
            }
            val b64 = profile.customAvatarData.trim()
            if (b64.isNotBlank()) {
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { return it }
            }
            val resId = profileAvatarDrawable(profile.avatarKey.ifBlank { "kitsune" })
            BitmapFactory.decodeResource(context.resources, resId)
        }.getOrNull()?.let { return it }
        return null
    }

    private fun renderPosterBitmap(
        profile: UserProfile,
        stats: ProfileWatchStats,
        palette: WrappedThemePalette,
        avatarBitmap: Bitmap?,
        topCovers: List<Bitmap?>
    ): Bitmap {
        val bmp = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgTop = palette.bgTop.toInt()
        val bgMid = palette.bgMid.toInt()
        val bgBottom = palette.bgBottom.toInt()
        val primary = palette.accentPrimary.toInt()
        val secondary = palette.accentSecondary.toInt()
        val glow = palette.accentGlow.toInt()

        // 1. Base vertical gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, WIDTH * 0.25f, HEIGHT.toFloat(),
                intArrayOf(bgTop, bgMid, bgBottom),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), bgPaint)

        // 2. Ambient radial glow orbs
        val orb1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                WIDTH * 0.85f, HEIGHT * 0.14f, 520f,
                withAlpha(primary, 115), 0x00000000, Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(WIDTH * 0.85f, HEIGHT * 0.14f, 520f, orb1)

        val orb2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                WIDTH * 0.12f, HEIGHT * 0.62f, 540f,
                withAlpha(secondary, 90), 0x00000000, Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(WIDTH * 0.12f, HEIGHT * 0.62f, 540f, orb2)

        val orb3 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                WIDTH * 0.82f, HEIGHT * 0.90f, 440f,
                withAlpha(glow, 85), 0x00000000, Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(WIDTH * 0.82f, HEIGHT * 0.90f, 440f, orb3)

        // 3. Subtle diagonal anime graphic slashes
        val slashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(0xFFFFFFFF.toInt(), 12)
            strokeWidth = 3f
        }
        for (i in 0..7) {
            val y = 140f + i * 240f
            canvas.drawLine(-40f, y, WIDTH + 40f, y - 190f, slashPaint)
        }

        // Outer sleek frame
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            shader = LinearGradient(
                0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(),
                withAlpha(primary, 160), withAlpha(secondary, 160), Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(RectF(34f, 34f, WIDTH - 34f, HEIGHT - 34f), 42f, 42f, framePaint)

        // 4. Header: KITSUNE WRAPPED badge + date stamp + avatar
        val pad = 76f
        val pillRect = RectF(pad, 88f, pad + 372f, 148f)
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(pillRect.left, 0f, pillRect.right, 0f, primary, glow, Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(pillRect, 14f, 14f, pillPaint)

        val boldWhite = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 26f
            letterSpacing = 0.12f
        }
        canvas.drawText("KITSUNE WRAPPED", pad + 30f, 128f, boldWhite)

        val mutedText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(0xFFFFFFFF.toInt(), 185)
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val stamp = currentPeriodStamp()
        canvas.drawText(stamp, pad, 194f, mutedText)

        // Profile avatar + name on right
        val avatarSize = 112f
        val avatarCx = WIDTH - pad - avatarSize / 2f
        val avatarCy = 142f
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            shader = LinearGradient(
                avatarCx - 56f, avatarCy - 56f, avatarCx + 56f, avatarCy + 56f,
                primary, secondary, Shader.TileMode.CLAMP
            )
        }
        if (avatarBitmap != null) {
            val clipPath = Path().apply {
                addCircle(avatarCx, avatarCy, avatarSize / 2f - 4f, Path.Direction.CW)
            }
            canvas.save()
            canvas.clipPath(clipPath)
            drawCenterCrop(
                canvas,
                avatarBitmap,
                RectF(
                    avatarCx - avatarSize / 2f,
                    avatarCy - avatarSize / 2f,
                    avatarCx + avatarSize / 2f,
                    avatarCy + avatarSize / 2f
                )
            )
            canvas.restore()
        } else {
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(primary, 90) }
            canvas.drawCircle(avatarCx, avatarCy, avatarSize / 2f - 4f, fill)
        }
        canvas.drawCircle(avatarCx, avatarCy, avatarSize / 2f, ringPaint)

        val profilePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 44f
        }
        val nameTrunc = TextUtils.ellipsize(profile.name, profilePaint, WIDTH - pad * 2 - 140f, TextUtils.TruncateAt.END).toString()
        canvas.drawText("Resumen de $nameTrunc", pad, 272f, profilePaint)

        // 5. Big Hero KPI Card (Watch time + Episodes + Animes + Streak)
        val heroRect = RectF(pad, 318f, WIDTH - pad, 650f)
        drawGlassCard(canvas, heroRect, primary, 36f)

        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondary
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 24f
            letterSpacing = 0.1f
        }
        canvas.drawText("TIEMPO TOTAL VIENDO ANIME", heroRect.left + 44f, heroRect.top + 66f, labelPaint)

        val hugePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 112f
        }
        val durationText = formatWatchDuration(stats.totalWatchTimeMs)
        canvas.drawText(durationText, heroRect.left + 44f, heroRect.top + 188f, hugePaint)

        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(0xFFFFFFFF.toInt(), 36)
            strokeWidth = 2f
        }
        canvas.drawLine(heroRect.left + 44f, heroRect.top + 220f, heroRect.right - 44f, heroRect.top + 220f, dividerPaint)

        val miniStats = listOf(
            stats.totalEpisodesWatched.toString() to "EPISODIOS",
            stats.uniqueAnimesWatched.toString() to "ANIMES",
            "${stats.longestStreakDays}d" to "MEJOR RACHA",
            stats.completedCount.toString() to "COMPLETADOS"
        )
        val colW = (heroRect.width() - 88f) / miniStats.size
        miniStats.forEachIndexed { idx, (valStr, lbl) ->
            val x = heroRect.left + 44f + idx * colW
            val vPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (idx % 2 == 0) 0xFFFFFFFF.toInt() else primary
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textSize = 42f
            }
            val lPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(0xFFFFFFFF.toInt(), 170)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textSize = 18f
                letterSpacing = 0.06f
            }
            canvas.drawText(valStr, x, heroRect.top + 276f, vPaint)
            canvas.drawText(lbl, x, heroRect.top + 306f, lPaint)
        }

        // 6. Top Animes Section
        val topHeaderY = 720f
        canvas.drawText("TU TOP ANIMES", pad, topHeaderY, labelPaint)

        val topBoxRect = RectF(pad, topHeaderY + 26f, WIDTH - pad, 1255f)
        drawGlassCard(canvas, topBoxRect, secondary, 34f)

        if (stats.topAnimes.isEmpty()) {
            val emptyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(0xFFFFFFFF.toInt(), 180)
                textSize = 32f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(
                "Mira episodios para llenar tu Top Animes",
                topBoxRect.centerX(),
                topBoxRect.centerY() + 12f,
                emptyPaint
            )
        } else {
            val displayList = stats.topAnimes.take(3)
            val rowH = 152f
            val startY = topBoxRect.top + 34f
            displayList.forEachIndexed { idx, anime ->
                val rowTop = startY + idx * (rowH + 14f)
                val rowRect = RectF(topBoxRect.left + 28f, rowTop, topBoxRect.right - 28f, rowTop + rowH)
                val rowFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(0xFFFFFFFF.toInt(), if (idx == 0) 26 else 14)
                }
                canvas.drawRoundRect(rowRect, 22f, 22f, rowFill)
                if (idx == 0) {
                    val goldBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 2.5f
                        color = withAlpha(primary, 190)
                    }
                    canvas.drawRoundRect(rowRect, 22f, 22f, goldBorder)
                }

                // Rank number
                val rankPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = when (idx) {
                        0 -> primary
                        1 -> secondary
                        else -> glow
                    }
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textSize = 54f
                }
                canvas.drawText("#${idx + 1}", rowRect.left + 24f, rowRect.centerY() + 18f, rankPaint)

                // Cover thumbnail
                val coverRect = RectF(rowRect.left + 114f, rowRect.top + 16f, rowRect.left + 198f, rowRect.bottom - 16f)
                val coverBmp = topCovers.getOrNull(idx)
                val coverPath = Path().apply { addRoundRect(coverRect, 14f, 14f, Path.Direction.CW) }
                canvas.save()
                canvas.clipPath(coverPath)
                if (coverBmp != null) {
                    drawCenterCrop(canvas, coverBmp, coverRect)
                } else {
                    val fallback = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(coverRect.left, coverRect.top, coverRect.right, coverRect.bottom, primary, secondary, Shader.TileMode.CLAMP)
                    }
                    canvas.drawRect(coverRect, fallback)
                }
                canvas.restore()

                // Title + episodes
                val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFFFFFFFF.toInt()
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textSize = 33f
                }
                val maxTitleW = rowRect.right - (coverRect.right + 48f)
                val ellipsized = TextUtils.ellipsize(anime.animeTitle, titlePaint, maxTitleW, TextUtils.TruncateAt.END).toString()
                canvas.drawText(ellipsized, coverRect.right + 26f, rowRect.centerY() - 6f, titlePaint)

                val audioTag = if (anime.providerId == AnimeProvider.LATANIME.id) "Latino" else "Sub"
                val subLine = "${anime.episodesWatched} eps · ${formatWatchDuration(anime.watchTimeMs)} · $audioTag"
                val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(0xFFFFFFFF.toInt(), 185)
                    textSize = 24f
                }
                canvas.drawText(subLine, coverRect.right + 26f, rowRect.centerY() + 34f, subPaint)
            }
        }

        // 7. Audio DNA Card (Sub vs Latino)
        val dnaTop = 1300f
        val dnaRect = RectF(pad, dnaTop, WIDTH - pad, dnaTop + 196f)
        drawGlassCard(canvas, dnaRect, primary, 30f)

        canvas.drawText("TU ADN DE AUDIO", dnaRect.left + 40f, dnaRect.top + 54f, labelPaint)

        val audioValuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 30f
        }
        val subPct = stats.subPercent
        val dubPct = stats.dubPercent
        canvas.drawText("Subtitulado $subPct%", dnaRect.left + 40f, dnaRect.top + 104f, audioValuePaint)
        val rightPaint = TextPaint(audioValuePaint).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("Latino $dubPct%", dnaRect.right - 40f, dnaRect.top + 104f, rightPaint)

        val barLeft = dnaRect.left + 40f
        val barRight = dnaRect.right - 40f
        val barTop = dnaRect.top + 130f
        val barBottom = barTop + 26f
        val barTrack = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(0xFFFFFFFF.toInt(), 36) }
        canvas.drawRoundRect(RectF(barLeft, barTop, barRight, barBottom), 13f, 13f, barTrack)

        val totalAudio = stats.jkanimeEpisodesCount + stats.latanimeEpisodesCount
        if (totalAudio > 0) {
            val splitX = barLeft + (barRight - barLeft) * (subPct / 100f)
            if (subPct > 0) {
                val pSub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primary }
                canvas.drawRoundRect(RectF(barLeft, barTop, splitX.coerceAtLeast(barLeft + 18f), barBottom), 13f, 13f, pSub)
            }
            if (dubPct > 0) {
                val pDub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = secondary }
                canvas.drawRoundRect(RectF(splitX.coerceAtMost(barRight - 18f), barTop, barRight, barBottom), 13f, 13f, pDub)
            }
        }

        // 8. Personality Archetype Card
        val archTop = 1536f
        val archRect = RectF(pad, archTop, WIDTH - pad, 1784f)
        val archBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                archRect.left, archRect.top, archRect.right, archRect.bottom,
                withAlpha(primary, 75), withAlpha(secondary, 65), Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(archRect, 34f, 34f, archBg)
        val archStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = withAlpha(0xFFFFFFFF.toInt(), 70)
        }
        canvas.drawRoundRect(archRect, 34f, 34f, archStroke)

        val auraPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 22f
            letterSpacing = 0.1f
        }
        canvas.drawText("AURA OTAKU · ${stats.otakuAuraLabel.uppercase()}", archRect.left + 40f, archRect.top + 54f, auraPaint)

        val rankTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 52f
        }
        val rankTrunc = TextUtils.ellipsize(stats.otakuRankTitle, rankTitlePaint, archRect.width() - 80f, TextUtils.TruncateAt.END).toString()
        canvas.drawText(rankTrunc, archRect.left + 40f, archRect.top + 122f, rankTitlePaint)

        val rankSubPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(0xFFFFFFFF.toInt(), 215)
            textSize = 25f
        }
        val subTrunc = TextUtils.ellipsize(stats.otakuRankSubtitle, rankSubPaint, archRect.width() - 80f, TextUtils.TruncateAt.END).toString()
        canvas.drawText(subTrunc, archRect.left + 40f, archRect.top + 168f, rankSubPaint)

        val schedulePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(0xFFFFFFFF.toInt(), 185)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 22f
        }
        canvas.drawText(
            "Día favorito: ${stats.favoriteWeekdayLabel}  ·  ${stats.favoriteHourRangeLabel}",
            archRect.left + 40f,
            archRect.top + 214f,
            schedulePaint
        )

        // 9. Clean footer branding (no external URLs)
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(0xFFFFFFFF.toInt(), 190)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 26f
            letterSpacing = 0.14f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("KITSUNESTREAM  ·  MI RESUMEN ANIME", WIDTH / 2f, 1856f, footerPaint)

        return bmp
    }

    private fun drawGlassCard(canvas: Canvas, rect: RectF, accentColor: Int, radius: Float) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x22FFFFFF
        }
        val darkTint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x55090C18
        }
        canvas.drawRoundRect(rect, radius, radius, darkTint)
        canvas.drawRoundRect(rect, radius, radius, fill)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
            color = withAlpha(accentColor, 120)
        }
        canvas.drawRoundRect(rect, radius, radius, stroke)
    }

    private fun drawCenterCrop(canvas: Canvas, src: Bitmap, dst: RectF) {
        val srcRatio = src.width.toFloat() / src.height.toFloat().coerceAtLeast(1f)
        val dstRatio = dst.width() / dst.height().coerceAtLeast(1f)
        val srcRect = if (srcRatio > dstRatio) {
            val newW = (src.height * dstRatio).toInt()
            val left = (src.width - newW) / 2
            Rect(left, 0, left + newW, src.height)
        } else {
            val newH = (src.width / dstRatio).toInt()
            val top = (src.height - newH) / 2
            Rect(0, top, src.width, top + newH)
        }
        canvas.drawBitmap(src, srcRect, dst, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)
}
