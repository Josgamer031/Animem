package com.example.ui.components

import android.content.Context
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.model.AnimeShort
import com.example.model.CommunityPost
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Reusable spring press-scale feedback modifier for fluid tactile interactions.
 */
fun Modifier.springPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.96f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "spring_press_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * 8 high-craft anime-inspired profile frames unlocked automatically by creator
 * activity (uploaded Shorts, Community Posts, and received Likes).
 */
enum class CreatorFrameTier(
    val id: String,
    val title: String,
    val badgeLabel: String,
    val subtitle: String,
    val rarityLabel: String,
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
        subtitle = "Marco base de comunidad",
        rarityLabel = "Común",
        minContributions = 0,
        minLikes = 0,
        primaryColor = Color(0xFF7DD3FC),
        secondaryColor = Color(0xFF38BDF8),
        tertiaryColor = Color(0xFFE0F2FE),
        glowColor = Color(0xFF38BDF8),
        icon = Icons.Rounded.Verified,
        isAnimated = false
    ),
    SAKURA_SPARK(
        id = "sakura_spark",
        title = "Brisa Sakura",
        badgeLabel = "SAKURA",
        subtitle = "1 aporte o 1 me gusta",
        rarityLabel = "Especial",
        minContributions = 1,
        minLikes = 1,
        primaryColor = Color(0xFFFF6B9E),
        secondaryColor = Color(0xFFFFC8DD),
        tertiaryColor = Color(0xFFFF3D7F),
        glowColor = Color(0xFFFF6B9E),
        icon = Icons.Rounded.AutoAwesome,
        isAnimated = true
    ),
    EMERALD_SPIRIT(
        id = "emerald_spirit",
        title = "Espíritu Jade",
        badgeLabel = "JADE",
        subtitle = "2 aportes o 3 me gusta",
        rarityLabel = "Especial",
        minContributions = 2,
        minLikes = 3,
        primaryColor = Color(0xFF10B981),
        secondaryColor = Color(0xFF6EE7B7),
        tertiaryColor = Color(0xFF06B6D4),
        glowColor = Color(0xFF10B981),
        icon = Icons.Rounded.Eco,
        isAnimated = true
    ),
    NEON_CYBER(
        id = "neon_cyber",
        title = "Pulso Neón",
        badgeLabel = "CYBER",
        subtitle = "3 aportes o 6 me gusta",
        rarityLabel = "Raro",
        minContributions = 3,
        minLikes = 6,
        primaryColor = Color(0xFF00F0FF),
        secondaryColor = Color(0xFFFF2E93),
        tertiaryColor = Color(0xFF7C3AED),
        glowColor = Color(0xFF00F0FF),
        icon = Icons.Rounded.Bolt,
        isAnimated = true
    ),
    CRIMSON_KATANA(
        id = "crimson_katana",
        title = "Filo Carmesí",
        badgeLabel = "KATANA",
        subtitle = "5 aportes o 12 me gusta",
        rarityLabel = "Épico",
        minContributions = 5,
        minLikes = 12,
        primaryColor = Color(0xFFFF3B5C),
        secondaryColor = Color(0xFFF8FAFC),
        tertiaryColor = Color(0xFF991B1B),
        glowColor = Color(0xFFFF2A5F),
        icon = Icons.Rounded.FlashOn,
        isAnimated = true
    ),
    SOLAR_SHONEN(
        id = "solar_shonen",
        title = "Aura Shōnen",
        badgeLabel = "SHŌNEN",
        subtitle = "7 aportes o 20 me gusta",
        rarityLabel = "Épico",
        minContributions = 7,
        minLikes = 20,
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
        subtitle = "12 aportes o 40 me gusta",
        rarityLabel = "Mítico",
        minContributions = 12,
        minLikes = 40,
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
        subtitle = "18 aportes o 80 me gusta",
        rarityLabel = "Legendario",
        minContributions = 18,
        minLikes = 80,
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
            "Faltan $remContrib aporte${if (remContrib == 1) "" else "s"} o $remLikes me gusta para ${next.title}"
        remContrib > 0 ->
            "Faltan $remContrib aporte${if (remContrib == 1) "" else "s"} para ${next.title}"
        else ->
            "Faltan $remLikes me gusta para ${next.title}"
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
    ownSelectedFrame: CreatorFrameTier? = null,
    publicFrameOverrides: Map<String, String> = emptyMap()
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

    for ((uid, frameId) in publicFrameOverrides) {
        val cleanUid = uid.trim()
        val chosen = CreatorFrameTier.fromId(frameId) ?: continue
        if (cleanUid.isEmpty()) continue
        val key = "uid:$cleanUid"
        val count = contributionsByKey[key] ?: 0
        val likes = likesByKey[key] ?: 0
        if (chosen.isUnlockedFor(count, likes)) {
            result[key] = chosen
        }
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
 * Local preference store for the signed-in creator's equipped frame override
 * and optional creator bio/tagline.
 */
object CreatorFramePrefs {
    private const val PREFS_NAME = "kitsune_creator_frames"
    private const val KEY_PREFIX = "equipped_frame_"
    private const val BIO_PREFIX = "creator_bio_"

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

    private const val AVATAR_PATH_PREFIX = "creator_avatar_path_"

    fun getCreatorBio(context: Context, userId: String?): String {
        val cleanId = userId?.trim().orEmpty()
        if (cleanId.isEmpty()) return ""
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString("$BIO_PREFIX$cleanId", "").orEmpty()
    }

    fun setCreatorBio(context: Context, userId: String?, bio: String) {
        val cleanId = userId?.trim().orEmpty()
        if (cleanId.isEmpty()) return
        val cleanBio = bio.trim().take(140)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString("$BIO_PREFIX$cleanId", cleanBio).apply()
    }

    fun getCachedAvatarPath(context: Context, userId: String?): String {
        val cleanId = userId?.trim().orEmpty()
        if (cleanId.isEmpty()) return ""
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val path = prefs.getString("$AVATAR_PATH_PREFIX$cleanId", "").orEmpty().trim()
        if (path.isEmpty()) return ""
        val file = File(path)
        return if (file.exists() && file.isFile) path else ""
    }

    fun setCachedAvatarPath(context: Context, userId: String?, path: String) {
        val cleanId = userId?.trim().orEmpty()
        if (cleanId.isEmpty()) return
        val cleanPath = path.trim()
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().apply {
            if (cleanPath.isEmpty()) remove("$AVATAR_PATH_PREFIX$cleanId")
            else putString("$AVATAR_PATH_PREFIX$cleanId", cleanPath)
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
        avatarSize >= 72.dp -> 14.dp
        avatarSize >= 56.dp -> 11.dp
        avatarSize >= 44.dp -> 8.dp
        else -> 6.dp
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
                        CreatorFrameTier.KITSUNE_LEGEND -> 5400
                        CreatorFrameTier.CRIMSON_KATANA -> 4600
                        CreatorFrameTier.SOLAR_SHONEN -> 5800
                        CreatorFrameTier.NEON_CYBER -> 6400
                        CreatorFrameTier.ASTRAL_VOID -> 8400
                        CreatorFrameTier.EMERALD_SPIRIT -> 9200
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
                animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "frame_pulse"
        )
        angle = animatedAngle
        pulse = animatedPulse
    } else {
        angle = 26f
        pulse = 0.9f
    }

    val bezelColor = MaterialTheme.colorScheme.surfaceContainerLow
    // Reusable scratch Path avoids GC allocations on every animation frame (60-120fps)
    val scratchPath = remember { Path() }
    val hasValidCustomFile = remember(customAvatarPath) {
        customAvatarPath.trim()
            .takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.let { it.exists() && it.isFile } == true
    }
    val hasCustomLocal = hasValidCustomFile || customAvatarData.isNotBlank()

    Box(
        modifier = modifier.size(totalSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCreatorFrameArt(
                frame = frame,
                avatarRadiusPx = avatarSize.toPx() / 2f,
                angleDeg = angle,
                pulse = pulse,
                bezelColor = bezelColor,
                scratchPath = scratchPath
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
            if (hasCustomLocal) {
                ProfileAvatarImage(
                    avatarKey = avatarKey.ifBlank { "kitsune" },
                    customAvatarPath = customAvatarPath,
                    customAvatarData = customAvatarData,
                    contentDescription = authorName,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (avatarUrl.isNotBlank()) {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = authorName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                ProfileAvatarImage(
                    avatarKey = avatarKey.ifBlank { "kitsune" },
                    customAvatarPath = "",
                    customAvatarData = "",
                    contentDescription = authorName,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (showTierBadge && avatarSize >= 52.dp) {
            val badgeSize = if (avatarSize >= 72.dp) 26.dp else 22.dp
            Surface(
                shape = CircleShape,
                color = Color(0xFF0A0D14),
                border = BorderStroke(
                    width = 1.6.dp,
                    brush = Brush.linearGradient(listOf(frame.primaryColor, frame.secondaryColor))
                ),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = 2.dp)
                    .size(badgeSize)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = frame.icon,
                        contentDescription = frame.title,
                        tint = frame.primaryColor,
                        modifier = Modifier.size(if (avatarSize >= 72.dp) 15.dp else 13.dp)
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
    bezelColor: Color,
    scratchPath: Path
) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val center = Offset(cx, cy)
    val ringMargin = ((size.minDimension / 2f) - avatarRadiusPx).coerceAtLeast(2.5f)
    val strokeW = (ringMargin * 0.40f).coerceIn(2.4f, 9.5f)
    val mainRadius = avatarRadiusPx + strokeW * 0.72f

    // 1. Multi-stop radial ambient glow
    val glowAlpha = when (frame) {
        CreatorFrameTier.STARTER -> 0.16f
        CreatorFrameTier.SAKURA_SPARK -> 0.28f * pulse
        CreatorFrameTier.EMERALD_SPIRIT -> 0.28f * pulse
        CreatorFrameTier.NEON_CYBER -> 0.34f * pulse
        CreatorFrameTier.CRIMSON_KATANA -> 0.36f * pulse
        CreatorFrameTier.SOLAR_SHONEN -> 0.40f * pulse
        CreatorFrameTier.ASTRAL_VOID -> 0.38f * pulse
        CreatorFrameTier.KITSUNE_LEGEND -> 0.48f * pulse
    }
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                frame.glowColor.copy(alpha = glowAlpha),
                frame.secondaryColor.copy(alpha = glowAlpha * 0.42f),
                Color.Transparent
            ),
            center = center,
            radius = (size.minDimension / 2f) * 1.05f
        ),
        radius = (size.minDimension / 2f) * 1.05f,
        center = center
    )

    // 2. Dark contrast bezel separating avatar from glowing frame
    drawCircle(
        color = bezelColor,
        radius = avatarRadiusPx + strokeW * 0.36f,
        center = center
    )

    // 3. Tier-specific anime art
    when (frame) {
        CreatorFrameTier.STARTER -> {
            // Double metallic frost ring with subtle specular glints
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(frame.tertiaryColor, frame.primaryColor, frame.secondaryColor, frame.tertiaryColor),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height)
                ),
                radius = mainRadius,
                center = center,
                style = Stroke(width = strokeW * 0.9f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.45f),
                radius = mainRadius + strokeW * 0.42f,
                center = center,
                style = Stroke(width = (strokeW * 0.2f).coerceAtLeast(0.9f))
            )
            for (deg in listOf(-45f, 135f)) {
                val rad = deg * (PI / 180.0)
                val p = Offset(
                    cx + cos(rad).toFloat() * mainRadius,
                    cy + sin(rad).toFloat() * mainRadius
                )
                drawCircle(color = Color.White.copy(alpha = 0.88f), radius = (strokeW * 0.32f).coerceAtLeast(1.2f), center = p)
            }
        }

        CreatorFrameTier.SAKURA_SPARK -> {
            // Delicate outer rose-gold halo thread
            val outerR = mainRadius + strokeW * 0.48f
            drawCircle(
                color = frame.secondaryColor.copy(alpha = 0.42f * pulse),
                radius = outerR,
                center = center,
                style = Stroke(width = (strokeW * 0.24f).coerceAtLeast(1.0f))
            )
            rotate(degrees = angleDeg, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            frame.primaryColor,
                            frame.secondaryColor,
                            Color.White.copy(alpha = 0.94f),
                            frame.tertiaryColor,
                            frame.secondaryColor,
                            frame.primaryColor
                        ),
                        center = center
                    ),
                    radius = mainRadius,
                    center = center,
                    style = Stroke(width = strokeW * 1.05f)
                )
                // Sculpted notched sakura petals orbiting the ring
                val petalR = (strokeW * 0.95f).coerceIn(2.6f, 7.0f)
                val orbitR = mainRadius + strokeW * 0.36f
                for (i in 0 until 4) {
                    val deg = i * 90f + 22f
                    val rad = deg * (PI / 180.0)
                    val px = cx + cos(rad).toFloat() * orbitR
                    val py = cy + sin(rad).toFloat() * orbitR
                    rotate(degrees = deg + 45f, pivot = Offset(px, py)) {
                        drawSakuraPetal(scratchPath, Offset(px, py), petalR, if (i % 2 == 0) Color(0xFFFFD6E7) else frame.primaryColor)
                    }
                }
            }
        }

        CreatorFrameTier.EMERALD_SPIRIT -> {
            val outerR = mainRadius + strokeW * 0.52f
            // Counter-rotating spirit leaf arcs
            rotate(degrees = -angleDeg * 0.7f, pivot = center) {
                val tl = Offset(cx - outerR, cy - outerR)
                val sz = Size(outerR * 2f, outerR * 2f)
                for (start in listOf(15f, 135f, 255f)) {
                    drawArc(
                        color = frame.secondaryColor.copy(alpha = 0.78f),
                        startAngle = start,
                        sweepAngle = 55f,
                        useCenter = false,
                        topLeft = tl,
                        size = sz,
                        style = Stroke(width = (strokeW * 0.32f).coerceAtLeast(1.2f), cap = StrokeCap.Round)
                    )
                }
            }
            rotate(degrees = angleDeg, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            frame.primaryColor,
                            frame.secondaryColor,
                            Color.White.copy(alpha = 0.9f),
                            frame.tertiaryColor,
                            frame.primaryColor
                        ),
                        center = center
                    ),
                    radius = mainRadius,
                    center = center,
                    style = Stroke(width = strokeW * 1.05f)
                )
                // Glowing jade dewdrop beads
                val beadR = (strokeW * 0.52f).coerceIn(1.8f, 4.4f)
                for (deg in listOf(0f, 120f, 240f)) {
                    val rad = deg * (PI / 180.0)
                    val p = Offset(
                        cx + cos(rad).toFloat() * (mainRadius + strokeW * 0.42f),
                        cy + sin(rad).toFloat() * (mainRadius + strokeW * 0.42f)
                    )
                    drawCircle(color = frame.secondaryColor, radius = beadR * (0.9f + 0.2f * pulse), center = p)
                    drawCircle(color = Color.White, radius = beadR * 0.42f, center = p)
                }
            }
        }

        CreatorFrameTier.NEON_CYBER -> {
            // Precision segmented HUD base track
            val trackR = mainRadius + strokeW * 0.52f
            val tickCount = 24
            for (i in 0 until tickCount) {
                val rad = (i * (360.0 / tickCount)) * (PI / 180.0)
                val inner = trackR - strokeW * 0.14f
                val outer = trackR + if (i % 6 == 0) strokeW * 0.34f else strokeW * 0.12f
                drawLine(
                    color = (if (i % 2 == 0) frame.primaryColor else frame.secondaryColor).copy(
                        alpha = if (i % 6 == 0) 0.78f * pulse else 0.30f
                    ),
                    start = Offset(cx + cos(rad).toFloat() * inner, cy + sin(rad).toFloat() * inner),
                    end = Offset(cx + cos(rad).toFloat() * outer, cy + sin(rad).toFloat() * outer),
                    strokeWidth = (strokeW * 0.22f).coerceAtLeast(1.0f),
                    cap = StrokeCap.Round
                )
            }
            val arcTopLeft = Offset(cx - mainRadius, cy - mainRadius)
            val arcSize = Size(mainRadius * 2f, mainRadius * 2f)
            rotate(degrees = angleDeg, pivot = center) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(frame.primaryColor, frame.tertiaryColor, frame.secondaryColor, frame.primaryColor),
                        center = center
                    ),
                    startAngle = 8f,
                    sweepAngle = 148f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW * 1.08f, cap = StrokeCap.Round)
                )
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(frame.secondaryColor, frame.primaryColor, frame.tertiaryColor, frame.secondaryColor),
                        center = center
                    ),
                    startAngle = 188f,
                    sweepAngle = 148f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW * 1.08f, cap = StrokeCap.Round)
                )
                // Glowing white-core HUD beacon nodes
                val nodeR = (strokeW * 0.56f).coerceIn(1.8f, 4.5f)
                for (deg in listOf(172f, 352f)) {
                    val rad = deg * (PI / 180.0)
                    val p = Offset(cx + cos(rad).toFloat() * mainRadius, cy + sin(rad).toFloat() * mainRadius)
                    drawCircle(color = frame.primaryColor.copy(alpha = 0.65f), radius = nodeR * 1.35f, center = p)
                    drawCircle(color = Color.White, radius = nodeR * 0.62f, center = p)
                }
            }
        }

        CreatorFrameTier.CRIMSON_KATANA -> {
            // Razor-sharp silver & crimson double slash arcs
            drawCircle(
                color = frame.tertiaryColor.copy(alpha = 0.65f),
                radius = mainRadius,
                center = center,
                style = Stroke(width = strokeW * 0.8f)
            )
            val tl = Offset(cx - mainRadius, cy - mainRadius)
            val sz = Size(mainRadius * 2f, mainRadius * 2f)
            rotate(degrees = angleDeg, pivot = center) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            frame.primaryColor,
                            Color.White,
                            frame.primaryColor,
                            Color.Transparent
                        ),
                        center = center
                    ),
                    startAngle = 0f,
                    sweepAngle = 165f,
                    useCenter = false,
                    topLeft = tl,
                    size = sz,
                    style = Stroke(width = strokeW * 1.15f, cap = StrokeCap.Butt)
                )
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            frame.secondaryColor,
                            frame.primaryColor,
                            Color.Transparent
                        ),
                        center = center
                    ),
                    startAngle = 185f,
                    sweepAngle = 155f,
                    useCenter = false,
                    topLeft = tl,
                    size = sz,
                    style = Stroke(width = strokeW * 0.92f, cap = StrokeCap.Round)
                )
                // Twin diagonal katana blade tips
                val outerR = mainRadius + strokeW * (0.95f + 0.16f * pulse)
                val innerR = mainRadius - strokeW * 0.05f
                for (deg in listOf(38f, 218f)) {
                    val rad = deg * (PI / 180.0)
                    scratchPath.reset()
                    scratchPath.moveTo(cx + cos(rad).toFloat() * outerR, cy + sin(rad).toFloat() * outerR)
                    scratchPath.lineTo(cx + cos(rad - 0.14).toFloat() * innerR, cy + sin(rad - 0.14).toFloat() * innerR)
                    scratchPath.lineTo(cx + cos(rad + 0.06).toFloat() * (innerR + strokeW * 0.45f), cy + sin(rad + 0.06).toFloat() * (innerR + strokeW * 0.45f))
                    scratchPath.close()
                    drawPath(path = scratchPath, color = Color.White)
                }
            }
        }

        CreatorFrameTier.SOLAR_SHONEN -> {
            // Outer flickering flame corona
            rotate(degrees = -angleDeg * 0.55f, pivot = center) {
                val sparkCount = 8
                val outerR = mainRadius + strokeW * (0.86f + 0.24f * pulse)
                val innerR = mainRadius + strokeW * 0.10f
                for (i in 0 until sparkCount) {
                    val baseAngle = (i * (360.0 / sparkCount)) * (PI / 180.0)
                    val tipR = if (i % 2 == 0) outerR else outerR - strokeW * 0.22f
                    scratchPath.reset()
                    scratchPath.moveTo(cx + cos(baseAngle).toFloat() * tipR, cy + sin(baseAngle).toFloat() * tipR)
                    scratchPath.lineTo(cx + cos(baseAngle - 0.15).toFloat() * innerR, cy + sin(baseAngle - 0.15).toFloat() * innerR)
                    scratchPath.lineTo(cx + cos(baseAngle + 0.15).toFloat() * innerR, cy + sin(baseAngle + 0.15).toFloat() * innerR)
                    scratchPath.close()
                    drawPath(
                        path = scratchPath,
                        color = if (i % 2 == 0) frame.secondaryColor else frame.tertiaryColor.copy(alpha = 0.85f)
                    )
                }
            }
            // Main molten-gold energy ring + bright inner tips
            rotate(degrees = angleDeg, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            frame.primaryColor,
                            Color.White.copy(alpha = 0.96f),
                            frame.secondaryColor,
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
                val coreCount = 4
                val outerR = mainRadius + strokeW * (0.68f + 0.16f * pulse)
                val innerR = mainRadius + strokeW * 0.08f
                for (i in 0 until coreCount) {
                    val baseAngle = (i * 90.0 + 45.0) * (PI / 180.0)
                    scratchPath.reset()
                    scratchPath.moveTo(cx + cos(baseAngle).toFloat() * outerR, cy + sin(baseAngle).toFloat() * outerR)
                    scratchPath.lineTo(cx + cos(baseAngle - 0.10).toFloat() * innerR, cy + sin(baseAngle - 0.10).toFloat() * innerR)
                    scratchPath.lineTo(cx + cos(baseAngle + 0.10).toFloat() * innerR, cy + sin(baseAngle + 0.10).toFloat() * innerR)
                    scratchPath.close()
                    drawPath(path = scratchPath, color = frame.primaryColor)
                }
            }
        }

        CreatorFrameTier.ASTRAL_VOID -> {
            val outerRingR = mainRadius + strokeW * 0.56f
            // Counter-rotating constellation thread
            rotate(degrees = -angleDeg * 0.65f, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            frame.tertiaryColor.copy(alpha = 0.82f),
                            Color.Transparent,
                            frame.primaryColor.copy(alpha = 0.85f),
                            Color.Transparent,
                            frame.tertiaryColor.copy(alpha = 0.82f)
                        ),
                        center = center
                    ),
                    radius = outerRingR,
                    center = center,
                    style = Stroke(width = (strokeW * 0.34f).coerceAtLeast(1.2f))
                )
                // Tiny constellation dust dots
                for (deg in listOf(20f, 110f, 200f, 290f)) {
                    val rad = deg * (PI / 180.0)
                    drawCircle(
                        color = frame.tertiaryColor.copy(alpha = 0.85f),
                        radius = (strokeW * 0.25f).coerceAtLeast(1.0f),
                        center = Offset(cx + cos(rad).toFloat() * outerRingR, cy + sin(rad).toFloat() * outerRingR)
                    )
                }
            }
            // Main nebula gradient ring
            rotate(degrees = angleDeg, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            frame.secondaryColor,
                            frame.primaryColor,
                            Color.White.copy(alpha = 0.94f),
                            frame.tertiaryColor,
                            frame.secondaryColor,
                            Color(0xFF1E1B4B),
                            frame.primaryColor,
                            frame.secondaryColor
                        ),
                        center = center
                    ),
                    radius = mainRadius,
                    center = center,
                    style = Stroke(width = strokeW * 1.1f)
                )
                // Sparkling 4-point star diamonds with violet halo
                val starSize = (strokeW * 1.05f).coerceIn(2.8f, 7.2f)
                for (deg in listOf(45f, 165f, 285f)) {
                    val rad = deg * (PI / 180.0)
                    val p = Offset(
                        cx + cos(rad).toFloat() * (mainRadius + strokeW * 0.42f),
                        cy + sin(rad).toFloat() * (mainRadius + strokeW * 0.42f)
                    )
                    drawCircle(color = frame.primaryColor.copy(alpha = 0.42f), radius = starSize * 0.9f, center = p)
                    drawFourPointStar(
                        path = scratchPath,
                        center = p,
                        radius = starSize * (0.85f + 0.18f * pulse),
                        color = Color.White
                    )
                }
            }
        }

        CreatorFrameTier.KITSUNE_LEGEND -> {
            val outerR = mainRadius + strokeW * 0.62f
            // Counter-rotating gilded runic outer arcs
            rotate(degrees = -angleDeg * 0.8f, pivot = center) {
                val tl = Offset(cx - outerR, cy - outerR)
                val sz = Size(outerR * 2f, outerR * 2f)
                for (start in listOf(0f, 120f, 240f)) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                frame.secondaryColor,
                                Color.White,
                                frame.tertiaryColor,
                                frame.primaryColor,
                                frame.secondaryColor
                            ),
                            center = center
                        ),
                        startAngle = start,
                        sweepAngle = 82f,
                        useCenter = false,
                        topLeft = tl,
                        size = sz,
                        style = Stroke(width = (strokeW * 0.40f).coerceAtLeast(1.4f), cap = StrokeCap.Round)
                    )
                }
            }
            // Main iridescent crimson-gold-teal sweep ring
            rotate(degrees = angleDeg, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            frame.primaryColor,
                            frame.secondaryColor,
                            Color.White.copy(alpha = 0.98f),
                            frame.tertiaryColor,
                            frame.primaryColor,
                            frame.secondaryColor,
                            frame.primaryColor
                        ),
                        center = center
                    ),
                    radius = mainRadius,
                    center = center,
                    style = Stroke(width = strokeW * 1.22f)
                )
            }
            // Inner gold filigree pinstripe
            drawCircle(
                color = frame.secondaryColor.copy(alpha = 0.8f),
                radius = mainRadius - strokeW * 0.56f,
                center = center,
                style = Stroke(width = (strokeW * 0.18f).coerceAtLeast(0.8f))
            )
            // Stylized twin Kitsune fox-ear crest at top-left & top-right
            val earTipR = mainRadius + strokeW * (1.28f + 0.14f * pulse)
            val earBaseR = mainRadius + strokeW * 0.10f
            for (earDeg in listOf(-124.0, -56.0)) {
                val rad = earDeg * (PI / 180.0)
                // Outer gold/crimson ear
                scratchPath.reset()
                scratchPath.moveTo(cx + cos(rad).toFloat() * earTipR, cy + sin(rad).toFloat() * earTipR)
                scratchPath.lineTo(cx + cos(rad - 0.18).toFloat() * earBaseR, cy + sin(rad - 0.18).toFloat() * earBaseR)
                scratchPath.lineTo(cx + cos(rad + 0.18).toFloat() * earBaseR, cy + sin(rad + 0.18).toFloat() * earBaseR)
                scratchPath.close()
                drawPath(path = scratchPath, color = frame.secondaryColor)
                // Inner glowing ruby ear core
                scratchPath.reset()
                scratchPath.moveTo(
                    cx + cos(rad).toFloat() * (earTipR - strokeW * 0.36f),
                    cy + sin(rad).toFloat() * (earTipR - strokeW * 0.36f)
                )
                scratchPath.lineTo(cx + cos(rad - 0.09).toFloat() * earBaseR, cy + sin(rad - 0.09).toFloat() * earBaseR)
                scratchPath.lineTo(cx + cos(rad + 0.09).toFloat() * earBaseR, cy + sin(rad + 0.09).toFloat() * earBaseR)
                scratchPath.close()
                drawPath(path = scratchPath, color = frame.primaryColor)
            }
            // Center top star-diamond jewel between ears
            val crestCenter = Offset(cx, cy - mainRadius - strokeW * 0.45f)
            val crestR = (strokeW * 1.05f).coerceIn(2.8f, 7.6f)
            drawFourPointStar(path = scratchPath, center = crestCenter, radius = crestR * pulse, color = frame.secondaryColor)
            drawCircle(color = Color.White, radius = crestR * 0.34f, center = crestCenter)

            // Twin floating cyan kitsune-bi (fox-fire) stars at flanks
            val flameR = (strokeW * 0.72f).coerceIn(2.2f, 5.4f)
            for (deg in listOf(196f, 344f)) {
                val rad = deg * (PI / 180.0)
                val p = Offset(
                    cx + cos(rad).toFloat() * (mainRadius + strokeW * 0.48f),
                    cy + sin(rad).toFloat() * (mainRadius + strokeW * 0.48f)
                )
                drawCircle(color = frame.tertiaryColor.copy(alpha = 0.4f), radius = flameR * 1.2f, center = p)
                drawFourPointStar(path = scratchPath, center = p, radius = flameR, color = frame.tertiaryColor)
                drawCircle(color = Color.White, radius = flameR * 0.32f, center = p)
            }
        }
    }
}

private fun DrawScope.drawSakuraPetal(
    path: Path,
    center: Offset,
    radius: Float,
    color: Color
) {
    path.reset()
    path.moveTo(center.x, center.y + radius * 0.75f)
    path.cubicTo(
        center.x - radius * 0.95f, center.y + radius * 0.2f,
        center.x - radius * 0.85f, center.y - radius * 0.85f,
        center.x - radius * 0.16f, center.y - radius * 0.72f
    )
    path.lineTo(center.x, center.y - radius * 0.42f)
    path.lineTo(center.x + radius * 0.16f, center.y - radius * 0.72f)
    path.cubicTo(
        center.x + radius * 0.85f, center.y - radius * 0.85f,
        center.x + radius * 0.95f, center.y + radius * 0.2f,
        center.x, center.y + radius * 0.75f
    )
    path.close()
    drawPath(path = path, color = color)
}

private fun DrawScope.drawFourPointStar(
    path: Path,
    center: Offset,
    radius: Float,
    color: Color
) {
    val inner = radius * 0.32f
    path.reset()
    path.moveTo(center.x, center.y - radius)
    path.lineTo(center.x + inner, center.y - inner)
    path.lineTo(center.x + radius, center.y)
    path.lineTo(center.x + inner, center.y + inner)
    path.lineTo(center.x, center.y + radius)
    path.lineTo(center.x - inner, center.y + inner)
    path.lineTo(center.x - radius, center.y)
    path.lineTo(center.x - inner, center.y - inner)
    path.close()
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
        border = BorderStroke(
            width = 0.9.dp,
            brush = Brush.linearGradient(listOf(tier.primaryColor.copy(alpha = 0.75f), tier.secondaryColor.copy(alpha = 0.55f)))
        ),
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
