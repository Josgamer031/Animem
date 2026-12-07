package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.SentimentVerySatisfied
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ProfileWatchStats
import com.example.model.SpiritCompanion

private fun iconForCompanion(id: String): ImageVector = when (id) {
    "crimson_kitsune" -> Icons.Rounded.LocalFireDepartment
    "astral_dragon" -> Icons.Rounded.AutoAwesome
    "sakura_mochi" -> Icons.Rounded.Favorite
    "tanuki_chill" -> Icons.Rounded.SentimentVerySatisfied
    "shadow_wolf" -> Icons.Rounded.Psychology
    "neon_owl" -> Icons.Rounded.Visibility
    "thunder_inu" -> Icons.Rounded.Bolt
    "midnight_owl" -> Icons.Rounded.NightsStay
    "wandering_neko" -> Icons.Rounded.Pets
    else -> Icons.Rounded.Explore
}

@Composable
fun WrappedSpiritCompanionSlide(
    stats: ProfileWatchStats,
    primary: Color,
    secondary: Color,
    glow: Color
) {
    val companion = stats.spiritCompanion
    val companionAccent = Color(companion.accentHex)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag("wrapped_spirit_companion_slide")
    ) {
        val isTwoColumn = maxWidth >= 560.dp && maxWidth > maxHeight
        val isCompactWidth = maxWidth < 360.dp
        val isCompactHeight = maxHeight < 520.dp
        val horizontalPad = if (isCompactWidth) 16.dp else 24.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = horizontalPad, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isTwoColumn) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CompanionHeaderKicker(glow)
                        Spacer(modifier = Modifier.height(10.dp))
                        CompanionEmblemMedallion(
                            companion = companion,
                            accent = companionAccent,
                            secondary = secondary,
                            sizeDp = if (isCompactHeight) 118 else 148
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = companion.name,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = companion.title.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp,
                            color = companionAccent,
                            textAlign = TextAlign.Center
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1.1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CompanionStoryCard(companion, companionAccent, primary, compact = isCompactHeight)
                        CompanionStreakRow(stats, companionAccent, glow, compact = isCompactHeight)
                        if (stats.topGenres.isNotEmpty()) {
                            GenreAffinityStrip(stats, primary, secondary, companionAccent)
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 10.dp else 14.dp)
                ) {
                    CompanionHeaderKicker(glow)
                    CompanionEmblemMedallion(
                        companion = companion,
                        accent = companionAccent,
                        secondary = secondary,
                        sizeDp = if (isCompactHeight) 112 else 140
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = companionAccent.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, companionAccent.copy(alpha = 0.65f))
                        ) {
                            Text(
                                text = companion.traitBadge.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.2.sp,
                                color = companionAccent,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = companion.name,
                            style = if (isCompactHeight) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = companion.title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = companionAccent,
                            textAlign = TextAlign.Center
                        )
                    }
                    CompanionStoryCard(companion, companionAccent, primary, compact = isCompactHeight)
                    CompanionStreakRow(stats, companionAccent, glow, compact = isCompactWidth)
                    if (stats.topGenres.isNotEmpty()) {
                        GenreAffinityStrip(stats, primary, secondary, companionAccent)
                    }
                }
            }
        }
    }
}

@Composable
private fun CompanionHeaderKicker(glow: Color) {
    Text(
        text = "TU COMPAÑERO ESPIRITUAL",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 2.sp,
        color = glow,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun CompanionEmblemMedallion(
    companion: SpiritCompanion,
    accent: Color,
    secondary: Color,
    sizeDp: Int
) {
    Box(
        modifier = Modifier.size(sizeDp.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.42f),
                        secondary.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )
            drawCircle(
                brush = Brush.sweepGradient(listOf(accent, secondary, Color.White.copy(alpha = 0.7f), accent)),
                radius = radius * 0.78f,
                center = center,
                style = Stroke(width = 3.dp.toPx())
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.22f),
                radius = radius * 0.65f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
            // Corner sparkle dots
            val dotRadius = 3.5.dp.toPx()
            val orbit = radius * 0.88f
            drawCircle(color = accent, radius = dotRadius, center = Offset(center.x, center.y - orbit))
            drawCircle(color = secondary, radius = dotRadius * 0.8f, center = Offset(center.x + orbit, center.y))
            drawCircle(color = Color.White.copy(alpha = 0.8f), radius = dotRadius * 0.75f, center = Offset(center.x - orbit, center.y))
            drawCircle(color = accent.copy(alpha = 0.85f), radius = dotRadius * 0.8f, center = Offset(center.x, center.y + orbit))
        }
        Surface(
            shape = CircleShape,
            color = accent.copy(alpha = 0.24f),
            border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.35f)),
            modifier = Modifier.size((sizeDp * 0.56f).dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = iconForCompanion(companion.id),
                    contentDescription = companion.name,
                    tint = Color.White,
                    modifier = Modifier.size((sizeDp * 0.30f).dp)
                )
            }
        }
    }
}

@Composable
private fun CompanionStoryCard(
    companion: SpiritCompanion,
    accent: Color,
    primary: Color,
    compact: Boolean
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.White.copy(alpha = 0.11f),
        border = BorderStroke(1.2.dp, Brush.horizontalGradient(listOf(accent.copy(alpha = 0.7f), primary.copy(alpha = 0.5f)))),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(if (compact) 12.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "“${companion.tagline}”",
                style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.92f),
                textAlign = TextAlign.Center
            )
            Text(
                text = companion.matchReason,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun CompanionStreakRow(
    stats: ProfileWatchStats,
    accent: Color,
    glow: Color,
    compact: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        StreakStatTile(
            kicker = "RACHA ACTUAL",
            value = "${stats.currentStreakDays}",
            unit = if (stats.currentStreakDays == 1) "día seguido" else "días seguidos",
            accent = accent,
            compact = compact,
            modifier = Modifier.weight(1f)
        )
        StreakStatTile(
            kicker = "MEJOR RACHA",
            value = "${stats.longestStreakDays}",
            unit = "${stats.activeDaysCount} días activos",
            accent = glow,
            compact = compact,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun StreakStatTile(
    kicker: String,
    value: String,
    unit: String,
    accent: Color,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = if (compact) 10.dp else 14.dp, vertical = if (compact) 10.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocalFireDepartment,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = kicker,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                color = Color.White
            )
            Text(
                text = unit,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GenreAffinityStrip(
    stats: ProfileWatchStats,
    primary: Color,
    secondary: Color,
    accent: Color
) {
    val top3 = stats.topGenres.take(3)
    val label = top3.joinToString(" · ") { "${it.name} ${it.percent}%" }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.09f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "AFINIDAD DE GÉNEROS · ${stats.topGenresSharePercent}% DE TU HISTORIAL",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp,
                color = secondary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
            ) {
                val colors = listOf(accent, primary, secondary)
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.16f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f)
                )
                val sum = top3.sumOf { it.percent }.coerceAtLeast(1)
                var x = 0f
                top3.forEachIndexed { idx, g ->
                    val w = size.width * (g.percent / sum.toFloat())
                    drawRoundRect(
                        color = colors[idx % colors.size],
                        topLeft = Offset(x, 0f),
                        size = androidx.compose.ui.geometry.Size(w.coerceAtLeast(4f), size.height),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f)
                    )
                    x += w
                }
            }
        }
    }
}
