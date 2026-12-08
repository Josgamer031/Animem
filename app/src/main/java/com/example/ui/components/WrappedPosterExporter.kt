package com.example.ui.components

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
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
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.TextPaint
import android.text.TextUtils
import android.util.Base64
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.BuildConfig
import com.example.model.AnimeProvider
import com.example.model.ProfileWatchStats
import com.example.model.UserProfile
import com.example.model.formatWatchDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class WrappedShareOutcome {
    SHARED,
    SAVED_TO_GALLERY
}

enum class WrappedExportSlide(val id: String, val label: String) {
    FULL_POSTER("full", "Póster completo"),
    TIME_TOTAL("time", "Tiempo total"),
    TOP_ONE("top1", "Anime #1"),
    TOP_FIVE("top5", "Top 5 animes"),
    TOP_GENRES("genres", "Géneros favoritos"),
    OTAKU_DNA("dna", "ADN Otaku"),
    SPIRIT_COMPANION("companion", "Compañero espiritual")
}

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

    private const val TAG = "WrappedPosterExporter"
    private const val WIDTH = 1080
    private const val HEIGHT = 1920
    private const val COVER_FETCH_TIMEOUT_MS = 4_000L

    fun currentPeriodStamp(): String {
        val fmt = SimpleDateFormat("MMMM yyyy", Locale("es", "ES"))
        return fmt.format(Date()).replaceFirstChar { it.uppercaseChar() }
    }

    suspend fun saveWrappedPosterToGallery(
        context: Context,
        profile: UserProfile,
        stats: ProfileWatchStats,
        palette: WrappedThemePalette,
        slide: WrappedExportSlide = WrappedExportSlide.FULL_POSTER
    ): Result<String> = runCatching {
        val appContext = context.applicationContext ?: context
        val fileName = "kitsune_wrapped_${slide.id}_${System.currentTimeMillis()}.png"
        val pngBytes = withContext(Dispatchers.IO) {
            generatePosterPngBytes(appContext, profile, stats, palette, slide)
        }
        val savedUri = withContext(Dispatchers.IO) {
            insertIntoMediaStore(appContext, fileName, pngBytes)
        }
        if (savedUri != null) {
            "Pictures/KitsuneStream/$fileName"
        } else {
            // Android 7–9 fallback without storage permissions: export via cache + share sheet
            val shareUri = withContext(Dispatchers.IO) {
                resolveShareableUri(appContext, fileName, pngBytes)
            }
            val caption = buildShareCaption(profile.name, stats)
            val launched = withContext(Dispatchers.Main) {
                launchShareSheet(context, shareUri, caption)
            }
            check(launched) { "No se pudo guardar ni compartir la imagen." }
            "Compartido"
        }
    }.onFailure { err ->
        Log.e(TAG, "Failed to save Kitsune Wrapped poster to gallery", err)
    }

    suspend fun shareWrappedPoster(
        context: Context,
        profile: UserProfile,
        stats: ProfileWatchStats,
        palette: WrappedThemePalette,
        slide: WrappedExportSlide = WrappedExportSlide.FULL_POSTER
    ): Result<WrappedShareOutcome> = runCatching {
        val appContext = context.applicationContext ?: context
        val fileName = "kitsune_wrapped_${slide.id}_${System.currentTimeMillis()}.png"

        val (pngBytes, shareUri) = withContext(Dispatchers.IO) {
            val bytes = generatePosterPngBytes(appContext, profile, stats, palette, slide)
            val uri = resolveShareableUri(appContext, fileName, bytes)
            bytes to uri
        }

        val caption = buildShareCaption(profile.name, stats)
        val launched = withContext(Dispatchers.Main) {
            launchShareSheet(context, shareUri, caption)
        }
        if (launched) {
            WrappedShareOutcome.SHARED
        } else {
            // No share handler (e.g. TV / stripped emulator): save directly to Gallery on Android 10+
            val saved = withContext(Dispatchers.IO) {
                insertIntoMediaStore(appContext, fileName, pngBytes) != null
            }
            if (saved) {
                WrappedShareOutcome.SAVED_TO_GALLERY
            } else {
                error("No hay aplicaciones disponibles para compartir la imagen.")
            }
        }
    }.onFailure { err ->
        Log.e(TAG, "Failed to generate or share Kitsune Wrapped poster", err)
    }

    private suspend fun generatePosterPngBytes(
        appContext: Context,
        profile: UserProfile,
        stats: ProfileWatchStats,
        palette: WrappedThemePalette,
        slide: WrappedExportSlide
    ): ByteArray {
        val avatarBitmap = loadProfileAvatarBitmap(appContext, profile)
        val coverCount = when (slide) {
            WrappedExportSlide.TOP_FIVE -> 5
            WrappedExportSlide.TOP_ONE -> 1
            WrappedExportSlide.FULL_POSTER -> 3
            else -> 0
        }
        val coverBitmaps = stats.topAnimes.take(coverCount).map { anime ->
            val maxSize = if (slide == WrappedExportSlide.TOP_ONE) 620 else 280
            loadRemoteBitmap(appContext, anime.coverUrl, maxWidth = maxSize, maxHeight = (maxSize * 1.4f).toInt())
        }
        val bitmap = try {
            renderPosterBitmapWithFallback(
                profile = profile,
                stats = stats,
                palette = palette,
                avatarBitmap = avatarBitmap,
                topCovers = coverBitmaps,
                slide = slide
            )
        } finally {
            avatarBitmap?.let { if (!it.isRecycled) it.recycle() }
            coverBitmaps.forEach { bmp -> bmp?.let { if (!it.isRecycled) it.recycle() } }
        }

        return try {
            ByteArrayOutputStream().use { baos ->
                val ok = bitmap.compress(Bitmap.CompressFormat.PNG, 95, baos)
                check(ok && baos.size() > 0) { "PNG compression returned empty output" }
                baos.toByteArray()
            }
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    private fun resolveShareableUri(appContext: Context, fileName: String, pngBytes: ByteArray): Uri {
        val authorities = listOf(
            "${appContext.packageName}.fileprovider",
            "${BuildConfig.APPLICATION_ID}.fileprovider"
        ).distinct()

        val candidateDirs = listOfNotNull(
            File(appContext.cacheDir, "wrapped_shares"),
            appContext.cacheDir,
            File(appContext.filesDir, "wrapped_shares"),
            appContext.externalCacheDir?.let { File(it, "wrapped_shares") }
        )

        var lastError: Throwable? = null
        for (dir in candidateDirs) {
            val writtenFile = runCatching {
                if (!dir.exists() && !dir.mkdirs() && !dir.isDirectory) {
                    error("Cannot create directory: ${dir.absolutePath}")
                }
                // Keep share cache tidy (only prune files inside wrapped_shares)
                if (dir.name == "wrapped_shares") {
                    dir.listFiles()
                        ?.filter { it.isFile && it.name.startsWith("kitsune_wrapped_") }
                        ?.sortedByDescending { it.lastModified() }
                        ?.drop(4)
                        ?.forEach { runCatching { it.delete() } }
                }
                val outFile = File(dir, fileName)
                FileOutputStream(outFile).use { stream ->
                    stream.write(pngBytes)
                    stream.flush()
                }
                check(outFile.exists() && outFile.length() > 0L) { "Written file is empty" }
                outFile
            }.onFailure { lastError = it }.getOrNull() ?: continue

            for (authority in authorities) {
                val uri = runCatching {
                    FileProvider.getUriForFile(appContext, authority, writtenFile)
                }.onFailure { lastError = it }.getOrNull()
                if (uri != null) return uri
            }
        }

        // Zero-permission scoped storage fallback on Android 10+ (API 29+)
        insertIntoMediaStore(appContext, fileName, pngBytes)?.let { return it }

        throw IllegalStateException(
            "Unable to resolve share URI: ${lastError?.javaClass?.simpleName}: ${lastError?.message}",
            lastError
        )
    }

    private fun insertIntoMediaStore(appContext: Context, fileName: String, pngBytes: ByteArray): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val resolver = appContext.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/KitsuneStream")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(pngBytes)
                    out.flush()
                } ?: error("Null MediaStore output stream")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }
        }.onFailure { Log.w(TAG, "MediaStore fallback failed", it) }.getOrNull()
    }

    private fun launchShareSheet(context: Context, uri: Uri, caption: String): Boolean {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, caption)
            clipData = ClipData.newRawUri("Kitsune Wrapped", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, "Compartir mi Kitsune Wrapped").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val activity = context.findActivity()
        return try {
            if (activity != null && !activity.isFinishing && !activity.isDestroyed) {
                activity.startActivity(chooser)
            } else {
                chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                (context.applicationContext ?: context).startActivity(chooser)
            }
            true
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No activity found to handle Wrapped share intent", e)
            false
        }
    }

    private fun Context.findActivity(): Activity? {
        var current: Context? = this
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }

    private fun buildShareCaption(profileName: String, stats: ProfileWatchStats): String {
        val topLine = stats.topAnime?.let { " · Anime #1: ${it.animeTitle}" }.orEmpty()
        val genreLine = stats.topGenre?.let { " · Género #1: ${it.name}" }.orEmpty()
        val streakLine = if (stats.longestStreakDays > 0) " · Mejor racha: ${stats.longestStreakDays} días" else ""
        return "Mi Kitsune Wrapped · ${stats.period.label} ($profileName): ${formatWatchDuration(stats.totalWatchTimeMs)}, " +
            "${stats.totalEpisodesWatched} episodios vistos$topLine$genreLine$streakLine · " +
            "Rango: ${stats.otakuRankTitle} · Compañero: ${stats.spiritCompanion.name}."
    }

    private suspend fun loadRemoteBitmap(
        context: Context,
        url: String,
        maxWidth: Int = 280,
        maxHeight: Int = 390
    ): Bitmap? {
        if (url.isBlank()) return null
        return withTimeoutOrNull(COVER_FETCH_TIMEOUT_MS) {
            runCatching {
                val req = ImageRequest.Builder(context)
                    .data(url)
                    .allowHardware(false)
                    .size(maxWidth, maxHeight)
                    .build()
                val result = context.imageLoader.execute(req)
                val drawable = (result as? SuccessResult)?.drawable ?: return@runCatching null
                drawableToSafeSoftwareBitmap(drawable, maxWidth = maxWidth, maxHeight = maxHeight)
            }.getOrNull()
        }
    }

    private fun loadProfileAvatarBitmap(context: Context, profile: UserProfile): Bitmap? {
        val path = profile.customAvatarPath.trim()
        if (path.isNotBlank()) {
            runCatching {
                if (path.startsWith("content://", ignoreCase = true)) {
                    val uri = Uri.parse(path)
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        decodeSampledBytes(stream.readBytes(), targetSize = 256)
                    }
                } else {
                    val f = File(path)
                    if (f.exists() && f.isFile) {
                        decodeSampledFile(f.absolutePath, targetSize = 256)
                    } else null
                }
            }.getOrNull()?.let { return it }
        }

        val rawB64 = profile.customAvatarData.trim()
        if (rawB64.isNotBlank()) {
            runCatching {
                val cleanB64 = rawB64.substringAfter("base64,", rawB64)
                val bytes = Base64.decode(cleanB64, Base64.DEFAULT)
                decodeSampledBytes(bytes, targetSize = 256)
            }.getOrNull()?.let { return it }
        }

        return runCatching {
            val resId = profileAvatarDrawable(profile.avatarKey.ifBlank { "kitsune" })
            val opts = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeResource(context.resources, resId, opts)
            if (opts.outWidth > 0 && opts.outHeight > 0) {
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = calculateInSampleSize(opts.outWidth, opts.outHeight, 256, 256)
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeResource(context.resources, resId, decodeOpts)
                    ?.ensureSoftwareArgb8888()
            } else {
                val drawable = ContextCompat.getDrawable(context, resId) ?: return@runCatching null
                drawableToSafeSoftwareBitmap(drawable, maxWidth = 256, maxHeight = 256)
            }
        }.getOrNull()
    }

    private fun decodeSampledFile(filePath: String, targetSize: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(filePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, targetSize, targetSize)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(filePath, opts)?.ensureSoftwareArgb8888()
    }

    private fun decodeSampledBytes(bytes: ByteArray, targetSize: Int): Bitmap? {
        if (bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, targetSize, targetSize)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.ensureSoftwareArgb8888()
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        if (height > reqH || width > reqW) {
            val halfH = height / 2
            val halfW = width / 2
            while ((halfH / inSampleSize) >= reqH && (halfW / inSampleSize) >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun drawableToSafeSoftwareBitmap(drawable: Drawable, maxWidth: Int, maxHeight: Int): Bitmap? {
        if (drawable is BitmapDrawable) {
            val src = drawable.bitmap
            if (src != null && !src.isRecycled && src.width > 0 && src.height > 0) {
                return src.copy(Bitmap.Config.ARGB_8888, false)
            }
        }
        val w = drawable.intrinsicWidth.takeIf { it > 0 }?.coerceAtMost(maxWidth) ?: maxWidth
        val h = drawable.intrinsicHeight.takeIf { it > 0 }?.coerceAtMost(maxHeight) ?: maxHeight
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        drawable.setBounds(0, 0, w, h)
        drawable.draw(canvas)
        return out
    }

    private fun Bitmap.ensureSoftwareArgb8888(): Bitmap? {
        if (isRecycled || width <= 0 || height <= 0) return null
        if (config == Bitmap.Config.ARGB_8888) return this
        val copy = copy(Bitmap.Config.ARGB_8888, false)
        recycle()
        return copy
    }

    private fun renderPosterBitmapWithFallback(
        profile: UserProfile,
        stats: ProfileWatchStats,
        palette: WrappedThemePalette,
        avatarBitmap: Bitmap?,
        topCovers: List<Bitmap?>,
        slide: WrappedExportSlide = WrappedExportSlide.FULL_POSTER
    ): Bitmap {
        return try {
            renderPosterBitmap(
                outWidth = WIDTH,
                outHeight = HEIGHT,
                profile = profile,
                stats = stats,
                palette = palette,
                avatarBitmap = avatarBitmap,
                topCovers = topCovers,
                slide = slide
            )
        } catch (oom: OutOfMemoryError) {
            Log.w(TAG, "OOM at 1080x1920, falling back to 720x1280", oom)
            renderPosterBitmap(
                outWidth = 720,
                outHeight = 1280,
                profile = profile,
                stats = stats,
                palette = palette,
                avatarBitmap = avatarBitmap,
                topCovers = topCovers,
                slide = slide
            )
        }
    }

    private fun renderPosterBitmap(
        outWidth: Int,
        outHeight: Int,
        profile: UserProfile,
        stats: ProfileWatchStats,
        palette: WrappedThemePalette,
        avatarBitmap: Bitmap?,
        topCovers: List<Bitmap?>,
        slide: WrappedExportSlide = WrappedExportSlide.FULL_POSTER
    ): Bitmap {
        val bmp = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        if (outWidth != WIDTH || outHeight != HEIGHT) {
            canvas.scale(outWidth.toFloat() / WIDTH.toFloat(), outHeight.toFloat() / HEIGHT.toFloat())
        }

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
        val stamp = "${stats.period.label} · ${currentPeriodStamp()}"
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
        if (avatarBitmap != null && !avatarBitmap.isRecycled && avatarBitmap.width > 0 && avatarBitmap.height > 0) {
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
        val safeName = profile.name.ifBlank { "Perfil" }
        val nameTrunc = TextUtils.ellipsize(
            "Resumen de $safeName",
            profilePaint,
            (WIDTH - pad * 2).coerceAtLeast(1f),
            TextUtils.TruncateAt.END
        ).toString()
        canvas.drawText(nameTrunc, pad, 272f, profilePaint)

        // Dispatch individual slide exports cleanly using the same framed anime backdrop
        if (slide != WrappedExportSlide.FULL_POSTER) {
            when (slide) {
                WrappedExportSlide.TIME_TOTAL -> drawTimeTotalSingleSlide(canvas, stats, avatarBitmap, primary, secondary, glow, pad)
                WrappedExportSlide.TOP_ONE -> drawTopOneSingleSlide(canvas, stats, topCovers.firstOrNull(), primary, secondary, pad)
                WrappedExportSlide.TOP_FIVE -> drawTopFiveSingleSlide(canvas, stats, topCovers, primary, secondary, glow, pad)
                WrappedExportSlide.TOP_GENRES -> drawTopGenresSingleSlide(canvas, stats, primary, secondary, glow, pad)
                WrappedExportSlide.OTAKU_DNA -> drawOtakuDnaSingleSlide(canvas, stats, primary, secondary, glow, pad)
                WrappedExportSlide.SPIRIT_COMPANION -> drawSpiritCompanionSingleSlide(canvas, stats, primary, secondary, glow, pad)
                WrappedExportSlide.FULL_POSTER -> Unit
            }
            val singleFooter = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(0xFFFFFFFF.toInt(), 190)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textSize = 26f
                letterSpacing = 0.14f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("KITSUNESTREAM  ·  ${stats.period.posterLabel}", WIDTH / 2f, 1856f, singleFooter)
            return bmp
        }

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

        val durationText = formatWatchDuration(stats.totalWatchTimeMs)
        val maxDurationW = (heroRect.width() - 88f).coerceAtLeast(1f)
        val hugePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 112f
        }
        val measured = hugePaint.measureText(durationText)
        if (measured > maxDurationW) {
            hugePaint.textSize = (112f * (maxDurationW / measured)).coerceAtLeast(52f)
        }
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
                if (coverBmp != null && !coverBmp.isRecycled && coverBmp.width > 0 && coverBmp.height > 0) {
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
                val maxTitleW = (rowRect.right - (coverRect.right + 48f)).coerceAtLeast(1f)
                val ellipsized = TextUtils.ellipsize(anime.animeTitle, titlePaint, maxTitleW, TextUtils.TruncateAt.END).toString()
                canvas.drawText(ellipsized, coverRect.right + 26f, rowRect.centerY() - 6f, titlePaint)

                val audioTag = if (anime.providerId == "latanime" || anime.animeSlug.contains("latino", ignoreCase = true)) "Latino" else "Sub"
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
        val archTextW = (archRect.width() - 80f).coerceAtLeast(1f)
        val rankTrunc = TextUtils.ellipsize(stats.otakuRankTitle, rankTitlePaint, archTextW, TextUtils.TruncateAt.END).toString()
        canvas.drawText(rankTrunc, archRect.left + 40f, archRect.top + 122f, rankTitlePaint)

        val rankSubPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(0xFFFFFFFF.toInt(), 215)
            textSize = 25f
        }
        val subTrunc = TextUtils.ellipsize(stats.otakuRankSubtitle, rankSubPaint, archTextW, TextUtils.TruncateAt.END).toString()
        canvas.drawText(subTrunc, archRect.left + 40f, archRect.top + 168f, rankSubPaint)

        val schedulePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(0xFFFFFFFF.toInt(), 185)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 22f
        }
        val topGenreSuffix = stats.topGenre?.let { "  ·  Top: ${it.name}" }.orEmpty()
        val scheduleTrunc = TextUtils.ellipsize(
            "Día favorito: ${stats.favoriteWeekdayLabel}$topGenreSuffix  ·  ${stats.favoriteHourRangeLabel}",
            schedulePaint,
            archTextW,
            TextUtils.TruncateAt.END
        ).toString()
        canvas.drawText(
            scheduleTrunc,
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
        canvas.drawText("KITSUNESTREAM  ·  ${stats.period.posterLabel}", WIDTH / 2f, 1856f, footerPaint)

        return bmp
    }

    private fun drawTimeTotalSingleSlide(
        canvas: Canvas,
        stats: ProfileWatchStats,
        avatarBitmap: Bitmap?,
        primary: Int,
        secondary: Int,
        glow: Int,
        pad: Float
    ) {
        val centerX = WIDTH / 2f
        val bigAvatarR = 128f
        val avatarCy = 590f
        if (avatarBitmap != null && !avatarBitmap.isRecycled) {
            val clip = Path().apply { addCircle(centerX, avatarCy, bigAvatarR - 6f, Path.Direction.CW) }
            canvas.save()
            canvas.clipPath(clip)
            drawCenterCrop(canvas, avatarBitmap, RectF(centerX - bigAvatarR, avatarCy - bigAvatarR, centerX + bigAvatarR, avatarCy + bigAvatarR))
            canvas.restore()
        }
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 8f
            shader = LinearGradient(centerX - bigAvatarR, avatarCy - bigAvatarR, centerX + bigAvatarR, avatarCy + bigAvatarR, primary, secondary, Shader.TileMode.CLAMP)
        }
        canvas.drawCircle(centerX, avatarCy, bigAvatarR, ring)

        val kicker = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondary
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 30f
            letterSpacing = 0.16f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("TU RESUMEN ANIME", centerX, 800f, kicker)

        val sub = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(0xFFFFFFFF.toInt(), 215)
            textSize = 40f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("En este periodo has disfrutado", centerX, 875f, sub)

        val durationText = formatWatchDuration(stats.totalWatchTimeMs)
        val hero = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 152f
            textAlign = Paint.Align.CENTER
        }
        val maxW = WIDTH - pad * 2
        val measured = hero.measureText(durationText)
        if (measured > maxW) hero.textSize = (152f * (maxW / measured)).coerceAtLeast(72f)
        canvas.drawText(durationText, centerX, 1055f, hero)

        val approxMovies = ((stats.totalWatchTimeMs / 60_000L) / 110L).coerceAtLeast(0L)
        val note = when {
            stats.totalEpisodesWatched == 0 -> "Empieza a ver episodios para desbloquear tu historial."
            approxMovies >= 2 -> "Equivalente a unas $approxMovies películas de anime sin parar."
            else -> "Cada minuto cuenta en tu viaje otaku."
        }
        val notePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(0xFFFFFFFF.toInt(), 190)
            textSize = 32f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(TextUtils.ellipsize(note, notePaint, maxW, TextUtils.TruncateAt.END).toString(), centerX, 1135f, notePaint)

        val tiles = listOf(
            Triple(stats.totalEpisodesWatched.toString(), "EPISODIOS", primary),
            Triple(stats.uniqueAnimesWatched.toString(), "ANIMES", secondary),
            Triple(stats.completedCount.toString(), "COMPLETADOS", glow)
        )
        val gap = 26f
        val tileW = (maxW - gap * 2) / 3f
        val tileTop = 1280f
        val tileBottom = 1540f
        tiles.forEachIndexed { idx, (value, label, accent) ->
            val left = pad + idx * (tileW + gap)
            val rect = RectF(left, tileTop, left + tileW, tileBottom)
            drawGlassCard(canvas, rect, accent, 32f)
            val vPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accent
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textSize = 78f
                textAlign = Paint.Align.CENTER
            }
            val lPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(0xFFFFFFFF.toInt(), 200)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textSize = 22f
                letterSpacing = 0.08f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(value, rect.centerX(), rect.centerY() + 8f, vPaint)
            canvas.drawText(label, rect.centerX(), rect.centerY() + 62f, lPaint)
        }
    }

    private fun drawTopOneSingleSlide(
        canvas: Canvas,
        stats: ProfileWatchStats,
        coverBmp: Bitmap?,
        primary: Int,
        secondary: Int,
        pad: Float
    ) {
        val centerX = WIDTH / 2f
        val top = stats.topAnime
        val kicker = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primary
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 32f
            letterSpacing = 0.16f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("TU OBSESIÓN #1", centerX, 420f, kicker)

        val heading = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 54f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(if (top != null) "No pudiste dejar de verlo" else "Aún sin trono ocupado", centerX, 495f, heading)

        if (top == null) {
            val emptyRect = RectF(pad, 760f, WIDTH - pad, 1080f)
            drawGlassCard(canvas, emptyRect, primary, 36f)
            val emptyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(0xFFFFFFFF.toInt(), 210)
                textSize = 36f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Mira episodios para coronar tu #1", centerX, emptyRect.centerY() + 12f, emptyPaint)
            return
        }

        val posterW = 580f
        val posterH = 828f
        val posterRect = RectF(centerX - posterW / 2f, 565f, centerX + posterW / 2f, 565f + posterH)
        val clip = Path().apply { addRoundRect(posterRect, 42f, 42f, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clip)
        if (coverBmp != null && !coverBmp.isRecycled) {
            drawCenterCrop(canvas, coverBmp, posterRect)
        } else {
            val fallback = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(posterRect.left, posterRect.top, posterRect.right, posterRect.bottom, primary, secondary, Shader.TileMode.CLAMP)
            }
            canvas.drawRect(posterRect, fallback)
        }
        canvas.restore()

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            shader = LinearGradient(posterRect.left, posterRect.top, posterRect.right, posterRect.bottom, primary, secondary, Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(posterRect, 42f, 42f, border)

        val badgeRect = RectF(posterRect.left, posterRect.top, posterRect.left + 128f, posterRect.top + 84f)
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primary }
        canvas.drawRoundRect(badgeRect, 22f, 22f, badgePaint)
        val badgeText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 46f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("#1", badgeRect.centerX(), badgeRect.centerY() + 16f, badgeText)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 62f
            textAlign = Paint.Align.CENTER
        }
        val titleTrunc = TextUtils.ellipsize(top.animeTitle, titlePaint, WIDTH - pad * 2, TextUtils.TruncateAt.END).toString()
        canvas.drawText(titleTrunc, centerX, 1510f, titlePaint)

        val audioLabel = if (top.providerId == "latanime" || top.animeSlug.contains("latino", ignoreCase = true)) "Doblado Latino" else "Subtitulado"
        val pillText = "${top.episodesWatched} episodios · ${formatWatchDuration(top.watchTimeMs)} · $audioLabel"
        val pillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 32f
            textAlign = Paint.Align.CENTER
        }
        val pillW = (pillPaint.measureText(pillText) + 92f).coerceAtMost(WIDTH - pad * 2)
        val pillRect = RectF(centerX - pillW / 2f, 1565f, centerX + pillW / 2f, 1655f)
        drawGlassCard(canvas, pillRect, secondary, 45f)
        canvas.drawText(TextUtils.ellipsize(pillText, pillPaint, pillW - 40f, TextUtils.TruncateAt.END).toString(), centerX, pillRect.centerY() + 11f, pillPaint)
    }

    private fun drawTopFiveSingleSlide(
        canvas: Canvas,
        stats: ProfileWatchStats,
        topCovers: List<Bitmap?>,
        primary: Int,
        secondary: Int,
        glow: Int,
        pad: Float
    ) {
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondary
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 28f
            letterSpacing = 0.14f
        }
        canvas.drawText("TU TOP 5 ANIMES", pad, 390f, labelPaint)
        val heading = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 54f
        }
        canvas.drawText("Los mundos que más visitaste", pad, 462f, heading)

        val list = stats.topAnimes.take(5)
        if (list.isEmpty()) {
            val box = RectF(pad, 620f, WIDTH - pad, 920f)
            drawGlassCard(canvas, box, secondary, 34f)
            val empty = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(0xFFFFFFFF.toInt(), 200)
                textSize = 34f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Sin episodios en este periodo", box.centerX(), box.centerY() + 12f, empty)
            return
        }

        val maxEps = (list.maxOfOrNull { it.episodesWatched } ?: 1).coerceAtLeast(1)
        val rowH = 212f
        val gap = 26f
        val startY = 535f
        list.forEachIndexed { idx, anime ->
            val accent = when (idx) {
                0 -> primary
                1 -> secondary
                2 -> glow
                else -> withAlpha(0xFFFFFFFF.toInt(), 210)
            }
            val topY = startY + idx * (rowH + gap)
            val rowRect = RectF(pad, topY, WIDTH - pad, topY + rowH)
            drawGlassCard(canvas, rowRect, if (idx == 0) primary else accent, 28f)

            val rankPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accent
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textSize = 62f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("#${idx + 1}", rowRect.left + 64f, rowRect.centerY() + 22f, rankPaint)

            val coverRect = RectF(rowRect.left + 126f, rowRect.top + 22f, rowRect.left + 244f, rowRect.bottom - 22f)
            val clip = Path().apply { addRoundRect(coverRect, 18f, 18f, Path.Direction.CW) }
            canvas.save()
            canvas.clipPath(clip)
            val bmp = topCovers.getOrNull(idx)
            if (bmp != null && !bmp.isRecycled) {
                drawCenterCrop(canvas, bmp, coverRect)
            } else {
                canvas.drawRect(coverRect, Paint().apply { color = withAlpha(accent, 90) })
            }
            canvas.restore()

            val textLeft = coverRect.right + 30f
            val textRight = rowRect.right - 34f
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt()
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textSize = 38f
            }
            canvas.drawText(
                TextUtils.ellipsize(anime.animeTitle, titlePaint, (textRight - textLeft).coerceAtLeast(1f), TextUtils.TruncateAt.END).toString(),
                textLeft,
                rowRect.top + 74f,
                titlePaint
            )

            val ratio = (anime.episodesWatched.toFloat() / maxEps.toFloat()).coerceIn(0.12f, 1f)
            val barRect = RectF(textLeft, rowRect.top + 102f, textRight, rowRect.top + 122f)
            canvas.drawRoundRect(barRect, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(0xFFFFFFFF.toInt(), 36) })
            canvas.drawRoundRect(RectF(textLeft, barRect.top, textLeft + barRect.width() * ratio, barRect.bottom), 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent })

            val audioTag = if (anime.providerId == "latanime" || anime.animeSlug.contains("latino", ignoreCase = true)) "Latino" else "Sub"
            val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(0xFFFFFFFF.toInt(), 195)
                textSize = 27f
            }
            canvas.drawText("${anime.episodesWatched} eps · ${formatWatchDuration(anime.watchTimeMs)} · $audioTag", textLeft, rowRect.top + 168f, metaPaint)
        }
    }

    private fun drawTopGenresSingleSlide(
        canvas: Canvas,
        stats: ProfileWatchStats,
        primary: Int,
        secondary: Int,
        glow: Int,
        pad: Float
    ) {
        val kicker = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = glow
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 28f
            letterSpacing = 0.14f
        }
        canvas.drawText("TUS GÉNEROS FAVORITOS", pad, 395f, kicker)

        val topGenre = stats.topGenre
        val heading = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 54f
        }
        canvas.drawText(if (topGenre != null) "Tu estilo #1: ${topGenre.name}" else "Aún descubriendo tu estilo", pad, 468f, heading)

        if (stats.topGenres.isEmpty()) {
            val box = RectF(pad, 640f, WIDTH - pad, 960f)
            drawGlassCard(canvas, box, glow, 36f)
            val empty = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(0xFFFFFFFF.toInt(), 205)
                textSize = 34f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Mira más animes para calcular tus géneros", box.centerX(), box.centerY() + 12f, empty)
            return
        }

        // Hero #1 Genre card
        val heroRect = RectF(pad, 540f, WIDTH - pad, 820f)
        drawGlassCard(canvas, heroRect, primary, 38f)
        val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondary
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 26f
            letterSpacing = 0.12f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("GÉNERO DOMINANTE", heroRect.centerX(), heroRect.top + 74f, badgePaint)
        val bigGenre = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 86f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            TextUtils.ellipsize(topGenre!!.name, bigGenre, heroRect.width() - 60f, TextUtils.TruncateAt.END).toString(),
            heroRect.centerX(),
            heroRect.top + 178f,
            bigGenre
        )
        val heroSub = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(0xFFFFFFFF.toInt(), 210)
            textSize = 32f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("${topGenre.percent}% de tus géneros vistos · ${topGenre.episodesCount} episodios", heroRect.centerX(), heroRect.top + 238f, heroSub)

        val maxCount = (stats.topGenres.maxOfOrNull { it.episodesCount } ?: 1).coerceAtLeast(1)
        val startY = 885f
        val rowH = 152f
        val gap = 22f
        stats.topGenres.take(5).forEachIndexed { idx, genre ->
            val accent = when (idx) {
                0 -> primary
                1 -> secondary
                2 -> glow
                else -> withAlpha(0xFFFFFFFF.toInt(), 210)
            }
            val topY = startY + idx * (rowH + gap)
            val rect = RectF(pad, topY, WIDTH - pad, topY + rowH)
            drawGlassCard(canvas, rect, accent, 26f)

            val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt()
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textSize = 38f
            }
            canvas.drawText("#${idx + 1}  ${genre.name}", rect.left + 36f, rect.top + 66f, namePaint)

            val pctPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accent
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textSize = 38f
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText("${genre.percent}%", rect.right - 36f, rect.top + 66f, pctPaint)

            val barLeft = rect.left + 36f
            val barRight = rect.right - 36f
            val ratio = (genre.episodesCount.toFloat() / maxCount.toFloat()).coerceIn(0.12f, 1f)
            canvas.drawRoundRect(RectF(barLeft, rect.top + 96f, barRight, rect.top + 118f), 11f, 11f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(0xFFFFFFFF.toInt(), 36) })
            canvas.drawRoundRect(RectF(barLeft, rect.top + 96f, barLeft + (barRight - barLeft) * ratio, rect.top + 118f), 11f, 11f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent })
        }
    }

    private fun drawOtakuDnaSingleSlide(
        canvas: Canvas,
        stats: ProfileWatchStats,
        primary: Int,
        secondary: Int,
        glow: Int,
        pad: Float
    ) {
        val centerX = WIDTH / 2f
        val kicker = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = glow
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 32f
            letterSpacing = 0.16f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("TU ADN OTAKU", centerX, 430f, kicker)

        val rankRect = RectF(pad, 480f, WIDTH - pad, 890f)
        drawGlassCard(canvas, rankRect, primary, 40f)
        val auraPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondary
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 28f
            letterSpacing = 0.14f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(stats.otakuAuraLabel.uppercase(), centerX, rankRect.top + 100f, auraPaint)
        val rankPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 72f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            TextUtils.ellipsize(stats.otakuRankTitle, rankPaint, rankRect.width() - 80f, TextUtils.TruncateAt.END).toString(),
            centerX,
            rankRect.top + 210f,
            rankPaint
        )
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(0xFFFFFFFF.toInt(), 210)
            textSize = 33f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            TextUtils.ellipsize(stats.otakuRankSubtitle, subPaint, rankRect.width() - 90f, TextUtils.TruncateAt.END).toString(),
            centerX,
            rankRect.top + 300f,
            subPaint
        )

        val audioRect = RectF(pad, 960f, WIDTH - pad, 1210f)
        drawGlassCard(canvas, audioRect, secondary, 34f)
        val aLabel = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primary
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 34f
        }
        canvas.drawText("Subtitulado ${stats.subPercent}%", audioRect.left + 44f, audioRect.top + 102f, aLabel)
        val aRight = TextPaint(aLabel).apply {
            color = secondary
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("Latino ${stats.dubPercent}%", audioRect.right - 44f, audioRect.top + 102f, aRight)
        val barL = audioRect.left + 44f
        val barR = audioRect.right - 44f
        canvas.drawRoundRect(RectF(barL, audioRect.top + 146f, barR, audioRect.top + 182f), 18f, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(0xFFFFFFFF.toInt(), 36) })
        if (stats.jkanimeEpisodesCount + stats.latanimeEpisodesCount > 0) {
            val splitX = barL + (barR - barL) * (stats.subPercent / 100f)
            if (stats.subPercent > 0) canvas.drawRoundRect(RectF(barL, audioRect.top + 146f, splitX.coerceAtLeast(barL + 22f), audioRect.top + 182f), 18f, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primary })
            if (stats.dubPercent > 0) canvas.drawRoundRect(RectF(splitX.coerceAtMost(barR - 22f), audioRect.top + 146f, barR, audioRect.top + 182f), 18f, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = secondary })
        }

        val gap = 28f
        val cardW = (WIDTH - pad * 2 - gap) / 2f
        val leftCard = RectF(pad, 1280f, pad + cardW, 1590f)
        val rightCard = RectF(pad + cardW + gap, 1280f, WIDTH - pad, 1590f)
        drawGlassCard(canvas, leftCard, glow, 34f)
        drawGlassCard(canvas, rightCard, secondary, 34f)

        val tileVal = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 60f
        }
        val tileSub = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(0xFFFFFFFF.toInt(), 195)
            textSize = 27f
        }
        val tileTag = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = glow
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 24f
            letterSpacing = 0.1f
        }
        canvas.drawText("MEJOR RACHA", leftCard.left + 38f, leftCard.top + 82f, tileTag)
        canvas.drawText("${stats.longestStreakDays} días", leftCard.left + 38f, leftCard.top + 178f, tileVal)
        canvas.drawText("${stats.activeDaysCount} días activos", leftCard.left + 38f, leftCard.top + 236f, tileSub)

        tileTag.color = secondary
        canvas.drawText("DÍA FAVORITO", rightCard.left + 38f, rightCard.top + 82f, tileTag)
        canvas.drawText(
            TextUtils.ellipsize(stats.favoriteWeekdayLabel, tileVal, rightCard.width() - 72f, TextUtils.TruncateAt.END).toString(),
            rightCard.left + 38f,
            rightCard.top + 178f,
            tileVal
        )
        canvas.drawText(
            TextUtils.ellipsize(stats.favoriteHourRangeLabel, tileSub, rightCard.width() - 72f, TextUtils.TruncateAt.END).toString(),
            rightCard.left + 38f,
            rightCard.top + 236f,
            tileSub
        )
    }

    private fun drawSpiritCompanionSingleSlide(
        canvas: Canvas,
        stats: ProfileWatchStats,
        primary: Int,
        secondary: Int,
        glow: Int,
        pad: Float
    ) {
        val companion = stats.spiritCompanion
        val accent = companion.accentHex.toInt()
        val centerX = WIDTH / 2f

        val kicker = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = glow
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 31f
            letterSpacing = 0.16f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("TU COMPAÑERO ESPIRITUAL", centerX, 415f, kicker)

        // Glowing spirit medallion
        val emblemCy = 610f
        val emblemR = 138f
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                centerX, emblemCy, emblemR * 1.45f,
                intArrayOf(withAlpha(accent, 145), withAlpha(secondary, 45), 0x00000000),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(centerX, emblemCy, emblemR * 1.45f, haloPaint)
        canvas.drawCircle(centerX, emblemCy, emblemR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(accent, 64)
        })
        canvas.drawCircle(centerX, emblemCy, emblemR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            color = accent
        })
        canvas.drawCircle(centerX, emblemCy, emblemR * 0.80f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = withAlpha(0xFFFFFFFF.toInt(), 90)
        })
        val monogram = companion.name.split(" ")
            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
            .take(2)
            .joinToString("")
            .ifBlank { "KS" }
        val monoPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 96f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(monogram, centerX, emblemCy + 34f, monoPaint)

        // Trait pill
        val badgeText = companion.traitBadge.uppercase()
        val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 26f
            letterSpacing = 0.14f
            textAlign = Paint.Align.CENTER
        }
        val badgeW = badgePaint.measureText(badgeText) + 64f
        val badgeRect = RectF(centerX - badgeW / 2f, 795f, centerX + badgeW / 2f, 850f)
        canvas.drawRoundRect(badgeRect, 28f, 28f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(accent, 52) })
        canvas.drawRoundRect(badgeRect, 28f, 28f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = withAlpha(accent, 175)
        })
        canvas.drawText(badgeText, centerX, 832f, badgePaint)

        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 76f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            TextUtils.ellipsize(companion.name, namePaint, WIDTH - pad * 2, TextUtils.TruncateAt.END).toString(),
            centerX,
            948f,
            namePaint
        )
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 34f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(companion.title, centerX, 1004f, titlePaint)

        // Story card
        val storyRect = RectF(pad, 1055f, WIDTH - pad, 1285f)
        drawGlassCard(canvas, storyRect, accent, 36f)
        val quotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(0xFFFFFFFF.toInt(), 230)
            textSize = 31f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            TextUtils.ellipsize("“${companion.tagline}”", quotePaint, storyRect.width() - 80f, TextUtils.TruncateAt.END).toString(),
            centerX,
            storyRect.top + 102f,
            quotePaint
        )
        val reasonPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 27f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            TextUtils.ellipsize(companion.matchReason, reasonPaint, storyRect.width() - 80f, TextUtils.TruncateAt.END).toString(),
            centerX,
            storyRect.top + 178f,
            reasonPaint
        )

        // Current & Best streak tiles
        val gap = 28f
        val cardW = (WIDTH - pad * 2 - gap) / 2f
        val leftCard = RectF(pad, 1335f, pad + cardW, 1590f)
        val rightCard = RectF(pad + cardW + gap, 1335f, WIDTH - pad, 1590f)
        drawGlassCard(canvas, leftCard, accent, 34f)
        drawGlassCard(canvas, rightCard, glow, 34f)

        val tileTag = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 24f
            letterSpacing = 0.1f
        }
        val tileVal = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 68f
        }
        val tileSub = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(0xFFFFFFFF.toInt(), 195)
            textSize = 27f
        }
        canvas.drawText("RACHA ACTUAL", leftCard.left + 38f, leftCard.top + 74f, tileTag)
        canvas.drawText("${stats.currentStreakDays}", leftCard.left + 38f, leftCard.top + 162f, tileVal)
        val currUnit = if (stats.currentStreakDays == 1) "día seguido" else "días seguidos"
        canvas.drawText(currUnit, leftCard.left + 38f, leftCard.top + 216f, tileSub)

        tileTag.color = glow
        canvas.drawText("MEJOR RACHA", rightCard.left + 38f, rightCard.top + 74f, tileTag)
        canvas.drawText("${stats.longestStreakDays}", rightCard.left + 38f, rightCard.top + 162f, tileVal)
        canvas.drawText("${stats.activeDaysCount} días activos", rightCard.left + 38f, rightCard.top + 216f, tileSub)

        // Genre affinity footer bar
        if (stats.topGenres.isNotEmpty()) {
            val top3 = stats.topGenres.take(3)
            val affText = "Top géneros (${stats.topGenresSharePercent}%): " +
                top3.joinToString(" · ") { "${it.name} ${it.percent}%" }
            val affPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = secondary
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textSize = 26f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(
                TextUtils.ellipsize(affText, affPaint, WIDTH - pad * 2, TextUtils.TruncateAt.END).toString(),
                centerX,
                1668f,
                affPaint
            )
        }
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
        if (src.isRecycled || src.width <= 0 || src.height <= 0) return
        val srcRatio = src.width.toFloat() / src.height.toFloat().coerceAtLeast(1f)
        val dstRatio = dst.width() / dst.height().coerceAtLeast(1f)
        val srcRect = if (srcRatio > dstRatio) {
            val newW = (src.height * dstRatio).toInt().coerceIn(1, src.width)
            val left = ((src.width - newW) / 2).coerceAtLeast(0)
            Rect(left, 0, (left + newW).coerceAtMost(src.width), src.height)
        } else {
            val newH = (src.width / dstRatio).toInt().coerceIn(1, src.height)
            val top = ((src.height - newH) / 2).coerceAtLeast(0)
            Rect(0, top, src.width, (top + newH).coerceAtMost(src.height))
        }
        canvas.drawBitmap(src, srcRect, dst, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)
}
