package com.example.ui.components

import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.model.AnimeShort
import com.example.model.CommunityPost
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Tiered decorative profile frames earned by community creators based on their
 * uploaded Shorts, Posts, and total Likes. Higher tiers feature subtle animated
 * Canvas rings, glows, and anime-inspired geometric accents.
 */
enum class CreatorFrameTier(
    val id: String,
    val title: String,
    val badgeLabel: String,
    val subtitle: String,
    val minContributions: Int,
    val minLikes: Int,
    val primaryColor: Color,
    val secondaryColor: Color,
    val tertiaryColor: Color,
    val glowColor: Color,
    val icon: ImageVector,
    val isAnimated: Boolean
) {
    STARTER(
        id = "starter",
        title = "Iniciado",
        badgeLabel = "INICIADO",
        subtitle = "Marco base de la comunidad",
        minContributions = 0,
        minLikes = 0,
        primaryColor = Color(0xFF7DD3FC),
        secondaryColor = Color(0xFF38BDF8),
        tertiaryColor = Color(0xFFBAE6FD),
        glowColor = Color(0xFF38BDF8),
        icon = Icons.Rounded.Verified,
        isAnimated = false
    ),
    SAKURA_SPARK(
        id = "sakura_spark",
        title = "Brisa Sakura",
        badgeLabel = "SAKURA",
        subtitle = "1 aporte (short o post)",
        minContributions = 1,
        minLikes = 1,
        primaryColor = Color(0xFFFF6B9E),
        secondaryColor = Color(0xFFFFC1D9),
        tertiaryColor = Color(0xFFFF3D7F),
        glowColor = Color(0xFFFF6B9E),
        icon = Icons.Rounded.AutoAwesome,
        isAnimated = true
    ),
    NEON_CYBER(
        id = "neon_cyber",
        title = "Pulso Neón",
        badgeLabel = "CYBER",
        subtitle = "3 aportes o 5 me gusta",
        minContributions = 3,
        minLikes = 5,
        primaryColor = Color(0xFF00F0FF),
        secondaryColor = Color(0xFFFF2E93),
        tertiaryColor = Color(0xFF7C3AED),
        glowColor = Color(0xFF00F0FF),
        icon = Icons.Rounded.Bolt,
        isAnimated = true
    ),
    SOLAR_SHONEN(
        id = "solar_shonen",
        title = "Aura Shōnen",
        badgeLabel = "SHŌNEN",
        subtitle = "5 aportes o 15 me gusta",
        minContributions = 5,
        minLikes = 15,
        primaryColor = Color(0xFFFFD166),
        secondaryColor = Color(0xFFFF7B00),
        tertiaryColor = Color(0xFFFF3B30),
        glowColor = Color(0xFFFF9F1C),
        icon = Icons.Rounded.LocalFireDepartment,
        isAnimated = true
    ),
    ASTRAL_VOID(
        id = "astral_void",
        title = "Eclipse Astral",
        badgeLabel = "ASTRAL",
        subtitle = "10 aportes o 35 me gusta",
        minContributions = 10,
        minLikes = 35,
        primaryColor = Color(0xFFC084FC),
        secondaryColor = Color(0xFF6366F1),
        tertiaryColor = Color(0xFFE0F2FE),
        glowColor = Color(0xFFA855F7),
        icon = Icons.Rounded.NightsStay,
        isAnimated = true
    ),
    KITSUNE_LEGEND(
        id = "kitsune_legend",
        title = "Leyenda Kitsune",
        badgeLabel = "KITSUNE",
        subtitle = "15 aportes o 75 me gusta",
        minContributions = 15,
        minLikes = 75,
        primaryColor = Color(0xFFFF2A5F),
        secondaryColor = Color(0xFFFFD700),
        tertiaryColor = Color(0xFF00F5D4),
        glowColor = Color(0xFFFF2A5F),
        icon = Icons.Rounded.Diamond,
        isAnimated = true
    );

    fun isUnlockedFor(contributions: Int, likes: Int): Boolean {
        if (this == STARTER) return true
        return contributions >= minContributions || likes >= minLikes
    }

    companion object {
        fun fromId(id: String?): CreatorFrameTier? {
            if (id.isNullOrBlank()) return null
            return entries.firstOrNull { it.id == id }
        }
    }
}

data class CreatorProgress(
    val highestTier: CreatorFrameTier,
    val unlockedTiers: List<CreatorFrameTier>,
    val nextTier: CreatorFrameTier?,
    val progressFraction: Float,
    val nextGoalLabel: String,
    val totalContributions: Int,
    val totalLikes: Int
)

fun resolveCreatorKey(userId: String, authorName: String): String {
    val cleanId = userId.trim()
    return if (cleanId.isNotEmpty()) {
        "uid:$cleanId"
    } else {
        "name:${authorName.trim().lowercase()}"
    }
}

fun computeCreatorProgress(
    shortsCount: Int,
    postsCount: Int,
    totalLikes: Int
): CreatorProgress {
    val contributions = (shortsCount + postsCount).coerceAtLeast(0)
    val likes = totalLikes.coerceAtLeast(0)
    val unlocked = CreatorFrameTier.entries.filter { it.isUnlockedFor(contributions, likes) }
    val highest = unlocked.lastOrNull() ?: CreatorFrameTier.STARTER
    val nextIndex = CreatorFrameTier.entries.indexOf(highest) + 1
    val next = CreatorFrameTier.entries.getOrNull(nextIndex)

    if (next == null) {
        return CreatorProgress(
            highestTier = highest,
            unlockedTiers = unlocked,
            nextTier = null,
            progressFraction = 1f,
            nextGoalLabel = "Rango máximo desbloqueado",
            totalContributions = contributions,
            totalLikes = likes
        )
    }

    val contribFrac = if (next.minContributions > 0) {
        contributions.toFloat() / next.minContributions.toFloat()
    } else 1f
    val likesFrac = if (next.minLikes > 0) {
        likes.toFloat() / next.minLikes.toFloat()
    } else 1f
    val bestFraction = maxOf(contribFrac, likesFrac).coerceIn(0f, 1f)

    val remContrib = (next.minContributions - contributions).coerceAtLeast(0)
    val remLikes = (next.minLikes - likes).coerceAtLeast(0)
    val goalText = when {
        remContrib > 0 && remLikes > 0 ->
            "Te faltan $remContrib aporte${if (remContrib == 1) "" else "s"} o $remLikes me gusta para ${next.title}"
        remContrib > 0 ->
            "Te faltan $remContrib aporte${if (remContrib == 1) "" else "s"} para ${next.title}"
        else ->
            "Te faltan $remLikes me gusta para ${next.title}"
    }

    return CreatorProgress(
        highestTier = highest,
        unlockedTiers = unlocked,
        nextTier = next,
        progressFraction = bestFraction,
        nextGoalLabel = goalText,
        totalContributions = contributions,
        totalLikes = likes
    )
}

fun computeCreatorFrameMap(
    allShorts: List<AnimeShort>,
    allPosts: List<CommunityPost>,
    ownUserId: String? = null,
    ownSelectedFrame: CreatorFrameTier? = null
): Map<String, CreatorFrameTier> {
    val contributionsByKey = HashMap<String, Int>()
    val likesByKey = HashMap<String, Int>()

    for (short in allShorts) {
        val key = resolveCreatorKey(short.userId, short.authorName)
        contributionsByKey[key] = (contributionsByKey[key] ?: 0) + 1
        likesByKey[key] = (likesByKey[key] ?: 0) + short.likesCount.coerceAtLeast(0)
    }
    for (post in allPosts) {
        val key = resolveCreatorKey(post.userId, post.authorName)
        contributionsByKey[key] = (contributionsByKey[key] ?: 0) + 1
        likesByKey[key] = (likesByKey[key] ?: 0) + post.likesCount.coerceAtLeast(0)
    }

    val result = HashMap<String, CreatorFrameTier>(contributionsByKey.size + 1)
    for ((key, count) in contributionsByKey) {
        val likes = likesByKey[key] ?: 0
        val highest = CreatorFrameTier.entries
            .lastOrNull { it.isUnlockedFor(count, likes) }
            ?: CreatorFrameTier.STARTER
        result[key] = highest
    }

    val cleanOwnId = ownUserId?.trim().orEmpty()
    if (cleanOwnId.isNotEmpty() && ownSelectedFrame != null) {
        val ownKey = "uid:$cleanOwnId"
        val ownCount = contributionsByKey[ownKey] ?: 0
        val ownLikes = likesByKey[ownKey] ?: 0
        if (ownSelectedFrame.isUnlockedFor(ownCount, ownLikes)) {
            result[ownKey] = ownSelectedFrame
        }
    }

    return result
}

/**
 * Lightweight local preference store for the signed-in creator's equipped frame override.
 * Storing null represents "Automático" (always show the highest unlocked frame).
 */
object CreatorFramePrefs {
    private const val PREFS_NAME = "kitsune_creator_frames"
    private const val KEY_PREFIX = "equipped_frame_"

    fun getSelectedFrame(context: Context, userId: String?): CreatorFrameTier? {
        val cleanId = userId?.trim().orEmpty()
        if (cleanId.isEmpty()) return null
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return CreatorFrameTier.fromId(prefs.getString("$KEY_PREFIX$cleanId", null))
    }

    fun setSelectedFrame(context: Context, userId: String?, frame: CreatorFrameTier?) {
        val cleanId = userId?.trim().orEmpty()
        if (cleanId.isEmpty()) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().apply {
            if (frame == null) remove("$KEY_PREFIX$cleanId")
            else putString("$KEY_PREFIX$cleanId", frame.id)
        }.apply()
    }
}

@Composable
fun CreatorFramedAvatar(
    avatarUrl: String,
    avatarKey: String,
    authorName: String,
    frame: CreatorFrameTier,
    avatarSize: Dp,
    modifier: Modifier = Modifier,
    customAvatarPath: String = "",
    customAvatarData: String = "",
    animate: Boolean = frame.isAnimated,
    showTierBadge: Boolean = false
) {
    val ringPadding = when {
        avatarSize >= 64.dp -> 10.dp
        avatarSize >= 48.dp -> 7.dp
        else -> 5.dp
    }
    val totalSize = avatarSize + ringPadding * 2

    val angle: Float
    val pulse: Float
    if (animate && frame.isAnimated) {
        val transition = rememberInfiniteTransition(label = "creator_frame_${frame.id}")
        val animatedAngle by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = when (frame) {
                        CreatorFrameTier.KITSUNE_LEGEND -> 5200
                        CreatorFrameTier.NEON_CYBER -> 6400
                        CreatorFrameTier.SOLAR_SHONEN -> 5800
                        CreatorFrameTier.ASTRAL_VOID -> 8600
                        else -> 9800
                    },
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "frame_rotation"
        )
        val animatedPulse by transition.animateFloat(
            initialValue = 0.72f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "frame_pulse"
        )
        angle = animatedAngle
        pulse = animatedPulse
    } else {
        angle = 24f
        pulse = 0.88f
    }

    val bezelColor = MaterialTheme.colorScheme.surfaceContainerLow

    Box(
        modifier = modifier.size(totalSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCreatorFrameArt(
                frame = frame,
                avatarRadiusPx = (avatarSize.toPx() / 2f),
                angleDeg = angle,
                pulse = pulse,
                bezelColor = bezelColor
            )
        }

        // Inner avatar image
        Box(
            modifier = Modifier
                .size(avatarSize)
                .clip(CircleShape)
                .background(bezelColor),
            contentAlignment = Alignment.Center
        ) {
            if (avatarUrl.isNotBlank()) {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = authorName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                ProfileAvatarImage(
                    avatarKey = avatarKey.ifBlank { "kitsune" },
                    customAvatarPath = customAvatarPath,
                    customAvatarData = customAvatarData,
                    contentDescription = authorName,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (showTierBadge && avatarSize >= 52.dp) {
            Surface(
                shape = CircleShape,
                color = Color(0xFF0E1118),
                border = BorderStroke(1.5.dp, frame.primaryColor),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = 2.dp)
                    .size(22.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = frame.icon,
                        contentDescription = frame.title,
                        tint = frame.primaryColor,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawCreatorFrameArt(
    frame: CreatorFrameTier,
    avatarRadiusPx: Float,
    angleDeg: Float,
    pulse: Float,
    bezelColor: Color
) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val center = Offset(cx, cy)
    val ringMargin = ((size.minDimension / 2f) - avatarRadiusPx).coerceAtLeast(2f)
    val strokeW = (ringMargin * 0.44f).coerceIn(2.2f, 9f)
    val mainRadius = avatarRadiusPx + strokeW * 0.68f

    // 1. Subtle outer radial glow
    val glowAlpha = when (frame) {
        CreatorFrameTier.STARTER -> 0.14f
        CreatorFrameTier.SAKURA_SPARK -> 0.22f * pulse
        CreatorFrameTier.NEON_CYBER -> 0.28f * pulse
        CreatorFrameTier.SOLAR_SHONEN -> 0.34f * pulse
        CreatorFrameTier.ASTRAL_VOID -> 0.32f * pulse
        CreatorFrameTier.KITSUNE_LEGEND -> 0.42f * pulse
    }
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                frame.glowColor.copy(alpha = glowAlpha),
                frame.secondaryColor.copy(alpha = glowAlpha * 0.35f),
                Color.Transparent
            ),
            center = center,
            radius = (size.minDimension / 2f) * 1.04f
        ),
        radius = (size.minDimension / 2f) * 1.04f,
        center = center
    )

    // 2. Dark inner bezel so the frame stays crisp over bright avatars
    drawCircle(
        color = bezelColor,
        radius = avatarRadiusPx + strokeW * 0.35f,
        center = center
    )

    // 3. Tier-specific ring and ornaments
    when (frame) {
        CreatorFrameTier.STARTER -> {
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(frame.primaryColor, frame.secondaryColor, frame.tertiaryColor),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height)
                ),
                radius = mainRadius,
                center = center,
                style = Stroke(width = strokeW * 0.85f)
            )
        }

        CreatorFrameTier.SAKURA_SPARK -> {
            rotate(degrees = angleDeg, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            frame.primaryColor,
                            frame.secondaryColor,
                            frame.tertiaryColor,
                            Color.White.copy(alpha = 0.9f),
                            frame.primaryColor
                        ),
                        center = center
                    ),
                    radius = mainRadius,
                    center = center,
                    style = Stroke(width = strokeW)
                )
                // Floating sakura petals (soft oval/dot clusters)
                val petalAngles = listOf(28f, 148f, 268f)
                val dotR = (strokeW * 0.56f).coerceIn(1.8f, 4.4f)
                for (a in petalAngles) {
                    val rad = a * (PI / 180.0)
                    val px = cx + cos(rad).toFloat() * (mainRadius + strokeW * 0.25f)
                    val py = cy + sin(rad).toFloat() * (mainRadius + strokeW * 0.25f)
                    drawCircle(color = Color.White, radius = dotR, center = Offset(px, py))
                    drawCircle(
                        color = frame.primaryColor,
                        radius = dotR * 0.65f,
                        center = Offset(px, py)
                    )
                }
            }
        }

        CreatorFrameTier.NEON_CYBER -> {
            // Subtle inner base track
            drawCircle(
                color = frame.primaryColor.copy(alpha = 0.24f),
                radius = mainRadius,
                center = center,
                style = Stroke(width = strokeW * 0.5f)
            )
            val arcTopLeft = Offset(cx - mainRadius, cy - mainRadius)
            val arcSize = Size(mainRadius * 2f, mainRadius * 2f)
            rotate(degrees = angleDeg, pivot = center) {
                // Dual counter-colored cyber HUD arcs
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            frame.primaryColor,
                            frame.tertiaryColor,
                            frame.secondaryColor,
                            frame.primaryColor
                        ),
                        center = center
                    ),
                    startAngle = 10f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            frame.secondaryColor,
                            frame.primaryColor,
                            frame.tertiaryColor,
                            frame.secondaryColor
                        ),
                        center = center
                    ),
                    startAngle = 190f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
                // Tech node ticks at gaps
                val tickR = mainRadius + strokeW * 0.28f
                for (deg in listOf(168f, 348f)) {
                    val rad = deg * (PI / 180.0)
                    val p = Offset(cx + cos(rad).toFloat() * tickR, cy + sin(rad).toFloat() * tickR)
                    drawCircle(color = Color.White, radius = (strokeW * 0.45f).coerceAtLeast(1.6f), center = p)
                }
            }
        }

        CreatorFrameTier.SOLAR_SHONEN -> {
            rotate(degrees = angleDeg, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            frame.primaryColor,
                            frame.secondaryColor,
                            frame.tertiaryColor,
                            frame.primaryColor,
                            Color.White.copy(alpha = 0.92f),
                            frame.secondaryColor,
                            frame.primaryColor
                        ),
                        center = center
                    ),
                    radius = mainRadius,
                    center = center,
                    style = Stroke(width = strokeW * 1.1f)
                )
                // Dynamic energy flare spikes around circumference
                val spikeCount = 6
                val outerR = mainRadius + strokeW * (0.75f + 0.18f * pulse)
                val innerR = mainRadius + strokeW * 0.12f
                val spread = 0.13
                for (i in 0 until spikeCount) {
                    val baseAngle = (i * (360.0 / spikeCount)) * (PI / 180.0)
                    val tip = Offset(
                        cx + cos(baseAngle).toFloat() * outerR,
                        cy + sin(baseAngle).toFloat() * outerR
                    )
                    val left = Offset(
                        cx + cos(baseAngle - spread).toFloat() * innerR,
                        cy + sin(baseAngle - spread).toFloat() * innerR
                    )
                    val right = Offset(
                        cx + cos(baseAngle + spread).toFloat() * innerR,
                        cy + sin(baseAngle + spread).toFloat() * innerR
                    )
                    val path = Path().apply {
                        moveTo(tip.x, tip.y)
                        lineTo(left.x, left.y)
                        lineTo(right.x, right.y)
                        close()
                    }
                    drawPath(
                        path = path,
                        color = if (i % 2 == 0) frame.primaryColor else frame.secondaryColor
                    )
                }
            }
        }

        CreatorFrameTier.ASTRAL_VOID -> {
            // Outer thin constellation ring
            val outerRingR = mainRadius + strokeW * 0.48f
            rotate(degrees = -angleDeg * 0.65f, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            frame.tertiaryColor.copy(alpha = 0.7f),
                            Color.Transparent,
                            frame.primaryColor.copy(alpha = 0.8f),
                            Color.Transparent,
                            frame.tertiaryColor.copy(alpha = 0.7f)
                        ),
                        center = center
                    ),
                    radius = outerRingR,
                    center = center,
                    style = Stroke(width = (strokeW * 0.36f).coerceAtLeast(1.3f))
                )
            }
            // Main nebula gradient ring
            rotate(degrees = angleDeg, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            frame.secondaryColor,
                            frame.primaryColor,
                            frame.tertiaryColor,
                            frame.secondaryColor,
                            Color(0xFF312E81),
                            frame.primaryColor,
                            frame.secondaryColor
                        ),
                        center = center
                    ),
                    radius = mainRadius,
                    center = center,
                    style = Stroke(width = strokeW)
                )
                // Four-point star sparkles
                val starSize = (strokeW * 0.92f).coerceIn(2.6f, 6.4f)
                for (deg in listOf(45f, 165f, 285f)) {
                    val rad = deg * (PI / 180.0)
                    val p = Offset(
                        cx + cos(rad).toFloat() * (mainRadius + strokeW * 0.35f),
                        cy + sin(rad).toFloat() * (mainRadius + strokeW * 0.35f)
                    )
                    drawFourPointStar(
                        center = p,
                        radius = starSize * (0.85f + 0.15f * pulse),
                        color = Color.White
                    )
                }
            }
        }

        CreatorFrameTier.KITSUNE_LEGEND -> {
            val outerR = mainRadius + strokeW * 0.56f
            // Counter-rotating gilded outer arcs
            rotate(degrees = -angleDeg * 0.85f, pivot = center) {
                val tl = Offset(cx - outerR, cy - outerR)
                val sz = Size(outerR * 2f, outerR * 2f)
                for (start in listOf(0f, 120f, 240f)) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(frame.secondaryColor, frame.tertiaryColor, frame.primaryColor, frame.secondaryColor),
                            center = center
                        ),
                        startAngle = start,
                        sweepAngle = 78f,
                        useCenter = false,
                        topLeft = tl,
                        size = sz,
                        style = Stroke(width = (strokeW * 0.42f).coerceAtLeast(1.5f), cap = StrokeCap.Round)
                    )
                }
            }
            // Main iridescent sweep ring
            rotate(degrees = angleDeg, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            frame.primaryColor,
                            frame.secondaryColor,
                            Color.White.copy(alpha = 0.95f),
                            frame.tertiaryColor,
                            frame.primaryColor,
                            frame.secondaryColor,
                            frame.primaryColor
                        ),
                        center = center
                    ),
                    radius = mainRadius,
                    center = center,
                    style = Stroke(width = strokeW * 1.15f)
                )
            }
            // Fixed top diamond crest + twin kitsune flame gems (left & right)
            val crestCenter = Offset(cx, cy - mainRadius - strokeW * 0.42f)
            val crestR = (strokeW * 0.95f).coerceIn(2.6f, 7.2f)
            drawFourPointStar(center = crestCenter, radius = crestR * pulse, color = frame.secondaryColor)
            drawCircle(color = Color.White, radius = crestR * 0.32f, center = crestCenter)

            val flameR = (strokeW * 0.52f).coerceIn(1.8f, 4.2f)
            for (deg in listOf(205f, 335f)) {
                val rad = deg * (PI / 180.0)
                val p = Offset(
                    cx + cos(rad).toFloat() * (mainRadius + strokeW * 0.36f),
                    cy + sin(rad).toFloat() * (mainRadius + strokeW * 0.36f)
                )
                drawFourPointStar(center = p, radius = flameR * 1.4f, color = frame.tertiaryColor)
            }
        }
    }
}

private fun DrawScope.drawFourPointStar(
    center: Offset,
    radius: Float,
    color: Color
) {
    val inner = radius * 0.34f
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + inner, center.y - inner)
        lineTo(center.x + radius, center.y)
        lineTo(center.x + inner, center.y + inner)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - inner, center.y + inner)
        lineTo(center.x - radius, center.y)
        lineTo(center.x - inner, center.y - inner)
        close()
    }
    drawPath(path = path, color = color)
}

@Composable
fun CreatorTierPill(
    tier: CreatorFrameTier,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    Surface(
        shape = CutCornerShape(topStart = 7.dp, bottomEnd = 7.dp, topEnd = 3.dp, bottomStart = 3.dp),
        color = tier.primaryColor.copy(alpha = 0.16f),
        border = BorderStroke(0.9.dp, tier.primaryColor.copy(alpha = 0.55f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 6.dp else 8.dp,
                vertical = if (compact) 1.5.dp else 2.5.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = tier.icon,
                contentDescription = null,
                tint = tier.primaryColor,
                modifier = Modifier.size(if (compact) 10.dp else 12.dp)
            )
            Text(
                text = if (compact) tier.badgeLabel else "MARCO ${tier.badgeLabel}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = if (compact) 9.sp else 10.sp,
                    letterSpacing = 0.5.sp
                ),
                fontWeight = FontWeight.Black,
                color = tier.primaryColor
            )
        }
    }
}
