package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AnimeProvider

/**
 * Draws a subtle Neo-Tokyo / manga atmospheric backdrop with soft radial shrine glow,
 * faint diagonal speed-lines, and delicate halftone dot accents.
 * Uses DrawScope dimensions dynamically for orientation / multi-window safety.
 */
fun Modifier.animeAtmosphericHeader(
    primaryAccent: Color,
    secondaryAccent: Color,
    baseColor: Color,
    showSpeedLines: Boolean = true
): Modifier = this.drawBehind {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return@drawBehind

    // Vertical wash
    drawRect(
        brush = Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to primaryAccent.copy(alpha = 0.16f),
                0.62f to secondaryAccent.copy(alpha = 0.05f),
                1.0f to baseColor
            )
        )
    )

    // Asymmetric neon corner glows
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(primaryAccent.copy(alpha = 0.18f), Color.Transparent),
            center = Offset(w * 0.12f, h * 0.10f),
            radius = w * 0.58f
        ),
        radius = w * 0.58f,
        center = Offset(w * 0.12f, h * 0.10f)
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(secondaryAccent.copy(alpha = 0.13f), Color.Transparent),
            center = Offset(w * 0.90f, h * 0.18f),
            radius = w * 0.45f
        ),
        radius = w * 0.45f,
        center = Offset(w * 0.90f, h * 0.18f)
    )

    // Subtle manga diagonal speed-lines in the upper-right zone
    if (showSpeedLines) {
        val lineColor = primaryAccent.copy(alpha = 0.065f)
        val accentLineColor = secondaryAccent.copy(alpha = 0.05f)
        val count = 7
        for (i in 0 until count) {
            val fraction = i / count.toFloat()
            val startX = w * (0.48f + fraction * 0.62f)
            val startY = 0f
            val endX = startX - h * 0.72f
            val endY = h * 0.85f
            drawLine(
                color = if (i % 2 == 0) lineColor else accentLineColor,
                start = Offset(startX, startY),
                end = Offset(endX, endY),
                strokeWidth = if (i % 3 == 0) 2.2f else 1.1f,
                cap = StrokeCap.Round
            )
        }
    }

    // Subtle manga halftone dots fade near the right edge
    val step = 18.dp.toPx()
    if (step > 4f) {
        val startColX = w * 0.62f
        var x = startColX
        var col = 0
        while (x < w) {
            var y = (col % 2) * (step * 0.5f) + 6.dp.toPx()
            while (y < h * 0.78f) {
                val xFactor = ((x - startColX) / (w - startColX).coerceAtLeast(1f)).coerceIn(0f, 1f)
                val yFactor = (1f - (y / (h * 0.78f))).coerceIn(0f, 1f)
                val alpha = 0.065f * xFactor * yFactor
                if (alpha > 0.008f) {
                    drawCircle(
                        color = Color.White.copy(alpha = alpha),
                        radius = (1.1f + 0.9f * xFactor).dp.toPx(),
                        center = Offset(x, y)
                    )
                }
                y += step
            }
            x += step
            col++
        }
    }
}

/**
 * Draws crisp anime collector-card viewfinder corner brackets on top of hero / featured frames.
 */
fun Modifier.animeCornerBrackets(
    color: Color,
    bracketLength: Dp = 14.dp,
    strokeWidth: Dp = 1.6.dp,
    inset: Dp = 10.dp
): Modifier = this.drawWithContent {
    drawContent()
    val len = bracketLength.toPx()
    val stroke = strokeWidth.toPx()
    val pad = inset.toPx()
    val w = size.width
    val h = size.height
    if (w < len * 3 || h < len * 3) return@drawWithContent

    // Top-left
    drawLine(color, Offset(pad, pad), Offset(pad + len, pad), stroke, StrokeCap.Round)
    drawLine(color, Offset(pad, pad), Offset(pad, pad + len), stroke, StrokeCap.Round)
    // Top-right
    drawLine(color, Offset(w - pad, pad), Offset(w - pad - len, pad), stroke, StrokeCap.Round)
    drawLine(color, Offset(w - pad, pad), Offset(w - pad, pad + len), stroke, StrokeCap.Round)
    // Bottom-left
    drawLine(color, Offset(pad, h - pad), Offset(pad + len, h - pad), stroke, StrokeCap.Round)
    drawLine(color, Offset(pad, h - pad), Offset(pad, h - pad - len), stroke, StrokeCap.Round)
    // Bottom-right
    drawLine(color, Offset(w - pad, h - pad), Offset(w - pad - len, h - pad), stroke, StrokeCap.Round)
    drawLine(color, Offset(w - pad, h - pad), Offset(w - pad, h - pad - len), stroke, StrokeCap.Round)
}

/**
 * Subtle Japanese katakana/kanji micro-tag for authentic anime editorial rhythm.
 */
@Composable
fun AnimeJpEyebrow(
    jpText: String,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .drawBehind {
                    val path = Path().apply {
                        moveTo(size.width / 2f, 0f)
                        lineTo(size.width, size.height / 2f)
                        lineTo(size.width / 2f, size.height)
                        lineTo(0f, size.height / 2f)
                        close()
                    }
                    drawPath(path = path, color = accentColor)
                }
        )
        Text(
            text = jpText,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                letterSpacing = 1.6.sp
            ),
            fontWeight = FontWeight.ExtraBold,
            color = accentColor.copy(alpha = 0.92f),
            maxLines = 1
        )
    }
}

/**
 * Hamburger ("3 rayitas") menu button that keeps JKAnime and Latanime provider switching
 * tucked cleanly away from the main screen chrome.
 */
@Composable
fun ProviderMenuButton(
    selectedProvider: AnimeProvider,
    onSelectProvider: (AnimeProvider) -> Unit,
    modifier: Modifier = Modifier,
    onRefresh: (() -> Unit)? = null,
    testTag: String = "provider_menu_button"
) {
    val haptics = LocalHapticFeedback.current
    var expanded by remember { mutableStateOf(false) }
    val isLatino = selectedProvider == AnimeProvider.LATANIME
    val indicatorColor = if (isLatino) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.primary
    }

    Box(modifier = modifier) {
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
            shape = CircleShape,
            border = BorderStroke(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        indicatorColor.copy(alpha = 0.65f),
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )
                )
            )
        ) {
            Box(contentAlignment = Alignment.Center) {
                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        expanded = true
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag(testTag)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = stringResource(R.string.cd_provider_menu),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 10.dp, end = 10.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(indicatorColor)
                        .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(18.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.48f),
                        MaterialTheme.colorScheme.outlineVariant
                    )
                )
            ),
            modifier = Modifier.widthIn(min = 240.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                AnimeJpEyebrow(
                    jpText = "ソース · ${stringResource(R.string.provider_menu_header)}",
                    accentColor = indicatorColor
                )
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
            )

            AnimeProvider.entries.forEach { provider ->
                val selected = provider == selectedProvider
                val latino = provider == AnimeProvider.LATANIME
                val accent = if (latino) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.primary
                }
                val subtitle = if (latino) {
                    stringResource(R.string.provider_latanime_desc)
                } else {
                    stringResource(R.string.provider_jkanime_desc)
                }

                DropdownMenuItem(
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = provider.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = if (selected) accent else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    leadingIcon = {
                        Surface(
                            color = accent.copy(alpha = if (selected) 0.22f else 0.11f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                accent.copy(alpha = if (selected) 0.7f else 0.25f)
                            ),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (latino) Icons.Rounded.Translate else Icons.Rounded.Subtitles,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    trailingIcon = if (selected) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else null,
                    onClick = {
                        expanded = false
                        if (!selected) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectProvider(provider)
                        }
                    },
                    modifier = Modifier
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (selected) accent.copy(alpha = 0.09f) else Color.Transparent
                        )
                        .testTag("${testTag}_option_${provider.id}")
                )
            }

            if (onRefresh != null) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.provider_menu_refresh),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        expanded = false
                        onRefresh()
                    },
                    modifier = Modifier
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .testTag("${testTag}_refresh")
                )
            }
        }
    }
}

/**
 * Sleek anime-styled two-button audio switcher for Explore showing ONLY
 * "Doblado" (Español Latino) and "Subtitulado" (Sub Español) without exposing provider names.
 */
@Composable
fun AnimeAudioModeSwitcher(
    selectedProvider: AnimeProvider,
    onSelectProvider: (AnimeProvider) -> Unit,
    modifier: Modifier = Modifier,
    tagPrefix: String = "explore_audio_mode"
) {
    val haptics = LocalHapticFeedback.current
    val options = remember {
        listOf(
            Triple(AnimeProvider.LATANIME, R.string.audio_badge_dubbed, Icons.Rounded.Translate),
            Triple(AnimeProvider.JKANIME, R.string.audio_badge_subbed, Icons.Rounded.Subtitles)
        )
    }
    val selectedIndex = options.indexOfFirst { it.first == selectedProvider }.coerceAtLeast(0)
    val isDubbed = selectedProvider == AnimeProvider.LATANIME

    val indicatorColor by animateColorAsState(
        targetValue = if (isDubbed) {
            MaterialTheme.colorScheme.secondary
        } else {
            MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(240),
        label = "audio_mode_indicator_color"
    )

    val outerShape = CutCornerShape(topStart = 12.dp, topEnd = 6.dp, bottomEnd = 12.dp, bottomStart = 6.dp)
    val pillShape = CutCornerShape(topStart = 9.dp, topEnd = 4.dp, bottomEnd = 9.dp, bottomStart = 4.dp)

    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        shape = outerShape,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.horizontalGradient(
                listOf(
                    MaterialTheme.colorScheme.secondary.copy(alpha = if (isDubbed) 0.65f else 0.25f),
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                    MaterialTheme.colorScheme.primary.copy(alpha = if (!isDubbed) 0.65f else 0.25f)
                )
            )
        ),
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
        ) {
            val segmentWidth = maxWidth / options.size
            val indicatorOffset by animateDpAsState(
                targetValue = segmentWidth * selectedIndex,
                animationSpec = spring(
                    dampingRatio = 0.76f,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "audio_mode_indicator_offset"
            )

            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(segmentWidth)
                    .fillMaxHeight()
                    .clip(pillShape)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                indicatorColor,
                                indicatorColor.copy(alpha = 0.82f)
                            )
                        )
                    )
            )

            Row(modifier = Modifier.fillMaxSize()) {
                options.forEach { (provider, labelRes, icon) ->
                    val selected = provider == selectedProvider
                    val dubbed = provider == AnimeProvider.LATANIME
                    val contentColor by animateColorAsState(
                        targetValue = when {
                            selected && dubbed -> MaterialTheme.colorScheme.onSecondary
                            selected -> Color.White
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = tween(200),
                        label = "audio_mode_text_color"
                    )

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(pillShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                if (!selected) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectProvider(provider)
                                }
                            }
                            .testTag("${tagPrefix}_${if (dubbed) "dubbed" else "subbed"}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
