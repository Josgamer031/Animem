package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import android.content.Context
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ImageDecoder
import android.graphics.Movie
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.ImageView
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AppWallpaperStorage
import com.example.model.AppWallpaperConfig
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

val LocalAppWallpaperConfig = compositionLocalOf { AppWallpaperConfig() }

private data class SakuraPetalSeed(
    val baseXFraction: Float,
    val baseYFraction: Float,
    val scale: Float,
    val baseRotationDeg: Float,
    val speedMultiplier: Float,
    val swayAmplitude: Float,
    val alpha: Float,
    val tint: Color
)

private val SAKURA_PETAL_SEEDS = listOf(
    SakuraPetalSeed(0.18f, 0.14f, 0.90f, -24f, 0.85f, 0.025f, 0.24f, Color(0xFF93505B)),
    SakuraPetalSeed(0.32f, 0.15f, 1.05f, 18f, 1.00f, 0.030f, 0.30f, Color(0xFFA75E68)),
    SakuraPetalSeed(0.76f, 0.26f, 0.80f, 44f, 0.90f, 0.022f, 0.22f, Color(0xFF834851)),
    SakuraPetalSeed(0.12f, 0.50f, 0.95f, -38f, 1.10f, 0.028f, 0.26f, Color(0xFF9C545E)),
    SakuraPetalSeed(0.93f, 0.65f, 1.45f, 12f, 0.75f, 0.020f, 0.28f, Color(0xFF8A4B55)),
    SakuraPetalSeed(0.45f, 0.77f, 1.30f, -15f, 0.95f, 0.032f, 0.42f, Color(0xFFB56670)),
    SakuraPetalSeed(0.68f, 0.42f, 0.72f, 62f, 1.15f, 0.024f, 0.20f, Color(0xFF9A5560)),
    SakuraPetalSeed(0.28f, 0.91f, 1.35f, 84f, 0.82f, 0.026f, 0.36f, Color(0xFF9E5660)),
    SakuraPetalSeed(0.56f, 0.18f, 0.65f, -52f, 1.05f, 0.020f, 0.18f, Color(0xFF8C4E58)),
    SakuraPetalSeed(0.84f, 0.85f, 0.92f, 31f, 0.92f, 0.025f, 0.22f, Color(0xFF96515B))
)

/**
 * Atmospheric twilight anime sky with soft clouds and gently drifting sakura petals,
 * inspired by classic anime profile selector screens.
 */
@Composable
fun AnimeSakuraTwilightBackdrop(
    modifier: Modifier = Modifier,
    animatePetals: Boolean = true
) {
    val petalProgress = if (animatePetals) {
        val transition = rememberInfiniteTransition(label = "sakura_sky_petals")
        val anim by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 16_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "sakura_drift_phase"
        )
        anim
    } else {
        0.15f
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Deep twilight sky gradient matching the screenshot mood
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.00f to Color(0xFF04060B),
                    0.18f to Color(0xFF090F1B),
                    0.46f to Color(0xFF131F33),
                    0.74f to Color(0xFF1D314F),
                    1.00f to Color(0xFF28436A)
                )
            )
        )

        // Soft ambient twilight cloud glows
        val clouds = listOf(
            Triple(Offset(w * 0.72f, h * 0.25f), w * 0.62f, Color(0x28475B78)),
            Triple(Offset(w * 0.24f, h * 0.34f), w * 0.56f, Color(0x1C3A4E6C)),
            Triple(Offset(w * 0.20f, h * 0.66f), w * 0.74f, Color(0x366D7E97)),
            Triple(Offset(w * 0.80f, h * 0.58f), w * 0.68f, Color(0x2A556B8A)),
            Triple(Offset(w * 0.50f, h * 0.84f), w * 0.88f, Color(0x244B678C))
        )
        clouds.forEach { (center, radius, color) ->
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(color, Color.Transparent),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )
        }

        // Faint horizon haze
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color.Transparent,
                    0.65f to Color.Transparent,
                    1.0f to Color(0x26122238)
                )
            )
        )

        // Drifting sakura petals
        val basePetalSize = minOf(w, h) * 0.048f
        SAKURA_PETAL_SEEDS.forEachIndexed { index, seed ->
            val phase = (seed.baseYFraction + petalProgress * seed.speedMultiplier) % 1.12f - 0.06f
            val y = phase * h
            val sway = sin((phase * 2f * PI) + index).toFloat() * (w * seed.swayAmplitude)
            val x = ((seed.baseXFraction * w) + sway + (petalProgress * w * 0.08f * seed.speedMultiplier)) % (w * 1.08f)
            val rot = seed.baseRotationDeg + sin((phase * PI * 2f) + index).toFloat() * 14f
            val petalLen = basePetalSize * seed.scale
            val petalWid = petalLen * 0.58f

            withTransform({
                translate(left = x, top = y)
                rotate(degrees = rot, pivot = Offset.Zero)
            }) {
                val petalPath = Path().apply {
                    moveTo(-petalLen * 0.55f, 0f)
                    cubicTo(
                        -petalLen * 0.15f, -petalWid * 0.75f,
                        petalLen * 0.35f, -petalWid * 0.52f,
                        petalLen * 0.58f, -petalWid * 0.08f
                    )
                    lineTo(petalLen * 0.42f, 0f)
                    lineTo(petalLen * 0.56f, petalWid * 0.10f)
                    cubicTo(
                        petalLen * 0.32f, petalWid * 0.52f,
                        -petalLen * 0.18f, petalWid * 0.72f,
                        -petalLen * 0.55f, 0f
                    )
                    close()
                }
                drawPath(
                    path = petalPath,
                    color = seed.tint.copy(alpha = seed.alpha)
                )
            }
        }
    }
}

/**
 * Renders an animated GIF or animated WebP wallpaper file natively without external codecs.
 * Uses hardware-accelerated [AnimatedImageDrawable] on API 28+ and [Movie] fallback on API 24–27.
 */
@Composable
fun AnimatedWallpaperImage(
    file: File,
    modifier: Modifier = Modifier
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        AndroidView(
            factory = { ctx ->
                ImageView(ctx).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                }
            },
            update = { imageView ->
                val tagPath = imageView.tag as? String
                if (tagPath != file.absolutePath) {
                    imageView.tag = file.absolutePath
                    val drawable: Drawable? = runCatching {
                        val src = ImageDecoder.createSource(file)
                        ImageDecoder.decodeDrawable(src)
                    }.getOrNull()
                    imageView.setImageDrawable(drawable)
                    if (drawable is AnimatedImageDrawable) {
                        drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                        drawable.start()
                    }
                } else {
                    val d = imageView.drawable
                    if (d is AnimatedImageDrawable && !d.isRunning) {
                        d.start()
                    }
                }
            },
            modifier = modifier
        )
    } else {
        AndroidView(
            factory = { ctx -> LegacyGifView(ctx) },
            update = { gifView -> gifView.setGifFile(file) },
            modifier = modifier
        )
    }
}

@Suppress("DEPRECATION")
private class LegacyGifView(context: Context) : View(context) {
    private var movie: Movie? = null
    private var loadedPath: String? = null
    private var startTimeMs: Long = 0L

    fun setGifFile(file: File) {
        if (loadedPath == file.absolutePath) return
        loadedPath = file.absolutePath
        movie = runCatching { Movie.decodeFile(file.absolutePath) }.getOrNull()
        startTimeMs = 0L
        invalidate()
    }

    override fun onDraw(canvas: AndroidCanvas) {
        super.onDraw(canvas)
        val m = movie ?: return
        val mw = m.width().coerceAtLeast(1)
        val mh = m.height().coerceAtLeast(1)
        val dur = m.duration().takeIf { it > 0 } ?: 1000
        val now = SystemClock.uptimeMillis()
        if (startTimeMs == 0L) startTimeMs = now
        val relTime = ((now - startTimeMs) % dur).toInt()
        m.setTime(relTime)

        val scale = maxOf(width.toFloat() / mw.toFloat(), height.toFloat() / mh.toFloat())
        val dx = (width - mw * scale) / 2f
        val dy = (height - mh * scale) / 2f
        canvas.save()
        canvas.translate(dx, dy)
        canvas.scale(scale, scale)
        m.draw(canvas, 0f, 0f)
        canvas.restore()
        postInvalidateOnAnimation()
    }
}

/**
 * Full-screen wallpaper renderer placed behind Navigation Scaffold with an adaptive scrim
 * so cards, typography, and buttons maintain crisp legibility over dark or bright images/GIFs.
 */
@Composable
fun AppWallpaperLayer(
    config: AppWallpaperConfig,
    isLightWallpaper: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (!config.isEnabled) return
    val scrimBase = if (isLightWallpaper) Color(0xFFF4F6FB) else Color(0xFF060811)
    val dim = config.dimAlpha.coerceIn(0.15f, 0.90f)

    Box(modifier = modifier.fillMaxSize()) {
        when (config.wallpaperSource) {
            AppWallpaperStorage.PRESET_SAKURA_SKY -> {
                AnimeSakuraTwilightBackdrop(modifier = Modifier.fillMaxSize())
            }
            AppWallpaperStorage.PRESET_CINEMA_SHRINE -> {
                Image(
                    painter = painterResource(id = R.drawable.img_cinema_backdrop_1795549224193),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                val file = remember(config.wallpaperSource) {
                    File(config.wallpaperSource).takeIf { it.exists() && it.isFile }
                }
                val isAnimated = remember(config.wallpaperSource) {
                    AppWallpaperStorage.isAnimatedWallpaperFile(config.wallpaperSource)
                }
                if (file != null) {
                    if (isAnimated) {
                        AnimatedWallpaperImage(
                            file = file,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        AsyncImage(
                            model = file,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    AnimeSakuraTwilightBackdrop(modifier = Modifier.fillMaxSize())
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            scrimBase.copy(alpha = (dim * 0.72f).coerceIn(0.12f, 0.88f)),
                            scrimBase.copy(alpha = (dim * 0.86f).coerceIn(0.16f, 0.92f)),
                            scrimBase.copy(alpha = (dim * 0.96f).coerceIn(0.22f, 0.96f))
                        )
                    )
                )
        )
    }
}

