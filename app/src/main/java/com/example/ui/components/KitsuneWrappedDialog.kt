package com.example.ui.components

import android.graphics.drawable.ColorDrawable
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import coil.compose.AsyncImage
import com.example.model.AnimeProvider
import com.example.model.ProfileWatchStats
import com.example.model.TopWatchedAnime
import com.example.model.UserProfile
import com.example.model.formatWatchDuration
import kotlinx.coroutines.launch

private const val WRAPPED_SLIDE_COUNT = 5
private const val SLIDE_AUTO_DURATION_MS = 6500

@Composable
fun KitsuneWrappedDialog(
    profile: UserProfile,
    stats: ProfileWatchStats,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { WRAPPED_SLIDE_COUNT })
    var selectedPalette by remember { mutableStateOf(WrappedThemePalette.KITSUNE) }
    var isAutoPlaying by remember { mutableStateOf(true) }
    var isExporting by remember { mutableStateOf(false) }

    val progressAnim = remember { Animatable(0f) }

    LaunchedEffect(pagerState.currentPage, isAutoPlaying) {
        progressAnim.snapTo(0f)
        if (!isAutoPlaying || pagerState.currentPage == WRAPPED_SLIDE_COUNT - 1) {
            if (pagerState.currentPage == WRAPPED_SLIDE_COUNT - 1) {
                progressAnim.snapTo(1f)
            }
            return@LaunchedEffect
        }
        progressAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = SLIDE_AUTO_DURATION_MS, easing = LinearEasing)
        )
        if (isAutoPlaying && pagerState.currentPage < WRAPPED_SLIDE_COUNT - 1) {
            pagerState.animateScrollToPage(pagerState.currentPage + 1)
        }
    }

    val triggerShare: () -> Unit = {
        if (!isExporting) {
            scope.launch {
                isExporting = true
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val result = WrappedPosterExporter.shareWrappedPoster(
                    context = context,
                    profile = profile,
                    stats = stats,
                    palette = selectedPalette
                )
                isExporting = false
                result.onSuccess { outcome ->
                    if (outcome == WrappedShareOutcome.SAVED_TO_GALLERY) {
                        Toast.makeText(
                            context,
                            "Póster guardado en Galería (Pictures/KitsuneStream).",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
                result.onFailure {
                    Toast.makeText(
                        context,
                        "No se pudo generar la imagen para compartir.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        // Ensure the underlying Android Dialog Window truly expands edge-to-edge on all devices/orientations
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.let { window ->
                window.setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                window.setDimAmount(0f)
                WindowCompat.setDecorFitsSystemWindows(window, false)
            }
        }

        BackHandler(onBack = onDismiss)

        val bgTop = Color(selectedPalette.bgTop)
        val bgMid = Color(selectedPalette.bgMid)
        val bgBottom = Color(selectedPalette.bgBottom)
        val primary = Color(selectedPalette.accentPrimary)
        val secondary = Color(selectedPalette.accentSecondary)
        val glow = Color(selectedPalette.accentGlow)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(bgTop, bgMid, bgBottom)))
                .testTag("kitsune_wrapped_dialog")
        ) {
            // Subtle anime ambient background orbs & speedlines (adapts to DrawScope size)
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(primary.copy(alpha = 0.28f), Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.16f),
                        radius = size.maxDimension * 0.42f
                    ),
                    center = Offset(size.width * 0.85f, size.height * 0.16f),
                    radius = size.maxDimension * 0.42f
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(secondary.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(size.width * 0.14f, size.height * 0.72f),
                        radius = size.maxDimension * 0.40f
                    ),
                    center = Offset(size.width * 0.14f, size.height * 0.72f),
                    radius = size.maxDimension * 0.40f
                )
                for (i in 0..5) {
                    val y = size.height * (0.12f + i * 0.16f)
                    drawLine(
                        color = Color.White.copy(alpha = 0.04f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y - size.width * 0.22f),
                        strokeWidth = 2f
                    )
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .displayCutoutPadding()
            ) {
                val isWideOrLandscape = maxWidth >= 600.dp || (maxWidth > maxHeight && maxWidth >= 480.dp)
                val isShortHeight = maxHeight < 520.dp
                val isNarrowWidth = maxWidth < 360.dp
                val contentMaxWidth: Dp = when {
                    maxWidth >= 900.dp -> 900.dp
                    isWideOrLandscape -> 760.dp
                    else -> 600.dp
                }
                val chromeHorizontalPadding = if (isNarrowWidth) 12.dp else 16.dp
                val ctaVerticalPadding = if (isShortHeight) 8.dp else 14.dp

                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Segmented story progress bar
                    Row(
                        modifier = Modifier
                            .widthIn(max = contentMaxWidth)
                            .fillMaxWidth()
                            .padding(
                                horizontal = chromeHorizontalPadding,
                                vertical = if (isShortHeight) 6.dp else 10.dp
                            ),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        repeat(WRAPPED_SLIDE_COUNT) { idx ->
                            val fraction = when {
                                idx < pagerState.currentPage -> 1f
                                idx == pagerState.currentPage -> progressAnim.value
                                else -> 0f
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(3.5.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.White.copy(alpha = 0.22f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(fraction)
                                        .background(Brush.horizontalGradient(listOf(primary, secondary)))
                                )
                            }
                        }
                    }

                    // Top header row (badge + profile name + play/pause + close)
                    Row(
                        modifier = Modifier
                            .widthIn(max = contentMaxWidth)
                            .fillMaxWidth()
                            .padding(horizontal = chromeHorizontalPadding),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp, topEnd = 3.dp, bottomStart = 3.dp),
                                color = primary
                            ) {
                                Text(
                                    text = "WRAPPED",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 1.sp,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Text(
                                text = "${profile.name} · ${WrappedPosterExporter.currentPeriodStamp()}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { isAutoPlaying = !isAutoPlaying },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("wrapped_toggle_autoplay")
                            ) {
                                Icon(
                                    imageVector = if (isAutoPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isAutoPlaying) "Pausar avance" else "Reanudar avance",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("wrapped_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Cerrar Wrapped",
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }

                    // Interactive story pager (tap left/right edges to step slides, swipe horizontally)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(max = contentMaxWidth)
                            .fillMaxWidth()
                            .pointerInput(pagerState) {
                                detectTapGestures { offset ->
                                    val width = size.width.toFloat().coerceAtLeast(1f)
                                    if (pagerState.currentPage == WRAPPED_SLIDE_COUNT - 1) return@detectTapGestures
                                    scope.launch {
                                        if (offset.x < width * 0.25f && pagerState.currentPage > 0) {
                                            pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                        } else if (offset.x > width * 0.75f && pagerState.currentPage < WRAPPED_SLIDE_COUNT - 1) {
                                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                        }
                                    }
                                }
                            }
                    ) {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize()
                        ) { page ->
                            when (page) {
                                0 -> WrappedTimeSlide(profile, stats, primary, secondary, glow)
                                1 -> WrappedTopOneSlide(stats, primary, secondary)
                                2 -> WrappedTopFiveSlide(stats, primary, secondary, glow)
                                3 -> WrappedAudioAndHabitSlide(stats, primary, secondary, glow)
                                else -> WrappedSharePosterSlide(
                                    profile = profile,
                                    stats = stats,
                                    selectedPalette = selectedPalette,
                                    onSelectPalette = { selectedPalette = it },
                                    primary = primary,
                                    secondary = secondary,
                                    glow = glow
                                )
                            }
                        }
                    }

                    // Persistent bottom CTA bar
                    Row(
                        modifier = Modifier
                            .widthIn(max = if (isWideOrLandscape) 560.dp else contentMaxWidth)
                            .fillMaxWidth()
                            .padding(horizontal = chromeHorizontalPadding, vertical = ctaVerticalPadding),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val hasNext = pagerState.currentPage < WRAPPED_SLIDE_COUNT - 1
                        if (hasNext) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        scope.launch {
                                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                        }
                                    }
                                    .testTag("wrapped_next_slide")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = if (isNarrowWidth) 14.dp else 18.dp)
                                ) {
                                    Text(
                                        text = "Siguiente",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = triggerShare,
                            enabled = !isExporting,
                            shape = CutCornerShape(topStart = 14.dp, topEnd = 6.dp, bottomEnd = 14.dp, bottomStart = 6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = primary,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = if (isNarrowWidth) 12.dp else 18.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("wrapped_share_button")
                        ) {
                            if (isExporting) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isNarrowWidth && hasNext) "Generando…" else "Generando póster…",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isNarrowWidth && hasNext) "Compartir" else "Compartir mi Wrapped",
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WrappedTimeSlide(
    profile: UserProfile,
    stats: ProfileWatchStats,
    primary: Color,
    secondary: Color,
    glow: Color
) {
    val countAnim = remember { Animatable(0f) }
    LaunchedEffect(stats.totalEpisodesWatched) {
        countAnim.snapTo(0f)
        countAnim.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
    }
    val animatedEps = (stats.totalEpisodesWatched * countAnim.value).toInt()
    val animatedMinutes = ((stats.totalWatchTimeMs / 60_000L) * countAnim.value).toLong()
    val approxMovies = ((stats.totalWatchTimeMs / 60_000L) / 110L).coerceAtLeast(0L)
    val durationText = formatWatchDuration(animatedMinutes * 60_000L)
    val subtitleText = when {
        stats.totalEpisodesWatched == 0 -> "Empieza a ver episodios para desbloquear tu historial."
        approxMovies >= 2 -> "Equivalente a unas $approxMovies películas de anime sin parar."
        else -> "Cada minuto cuenta en tu viaje otaku."
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTwoColumn = maxWidth >= 560.dp && maxWidth > maxHeight
        val isCompactWidth = maxWidth < 360.dp
        val isCompactHeight = maxHeight < 480.dp
        val avatarSize = when {
            isCompactHeight -> 62.dp
            isCompactWidth -> 72.dp
            else -> 88.dp
        }
        val heroFontSize = when {
            isTwoColumn -> if (durationText.length > 8) 40.sp else 48.sp
            isCompactWidth -> if (durationText.length > 8) 34.sp else 42.sp
            isCompactHeight -> 40.sp
            durationText.length > 9 -> 44.sp
            else -> 54.sp
        }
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
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1.15f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(avatarSize)
                                .clip(CircleShape)
                                .border(3.dp, Brush.linearGradient(listOf(primary, secondary)), CircleShape)
                        ) {
                            ProfileAvatarImage(
                                avatarKey = profile.avatarKey,
                                customAvatarPath = profile.customAvatarPath,
                                customAvatarData = profile.customAvatarData,
                                contentDescription = profile.name,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "TU RESUMEN ANIME",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 2.sp,
                            color = secondary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Hasta hoy has disfrutado",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White.copy(alpha = 0.85f),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = durationText,
                            fontSize = heroFontSize,
                            lineHeight = (heroFontSize.value + 4f).sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            maxLines = 2
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f),
                            textAlign = TextAlign.Center
                        )
                    }
                    Column(
                        modifier = Modifier.weight(0.85f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        WrappedStatTile("$animatedEps", "EPISODIOS", primary, Modifier.fillMaxWidth(), compact = isCompactHeight)
                        WrappedStatTile("${stats.uniqueAnimesWatched}", "ANIMES", secondary, Modifier.fillMaxWidth(), compact = isCompactHeight)
                        WrappedStatTile("${stats.completedCount}", "COMPLETADOS", glow, Modifier.fillMaxWidth(), compact = isCompactHeight)
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(avatarSize)
                            .clip(CircleShape)
                            .border(3.dp, Brush.linearGradient(listOf(primary, secondary)), CircleShape)
                    ) {
                        ProfileAvatarImage(
                            avatarKey = profile.avatarKey,
                            customAvatarPath = profile.customAvatarPath,
                            customAvatarData = profile.customAvatarData,
                            contentDescription = profile.name,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(modifier = Modifier.height(if (isCompactHeight) 12.dp else 18.dp))
                    Text(
                        text = "TU RESUMEN ANIME",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.sp,
                        color = secondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Hasta hoy has disfrutado",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = durationText,
                        fontSize = heroFontSize,
                        lineHeight = (heroFontSize.value + 4f).sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 2
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.78f),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(if (isCompactHeight) 18.dp else 28.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(if (isCompactWidth) 8.dp else 12.dp)
                    ) {
                        WrappedStatTile("$animatedEps", "EPISODIOS", primary, Modifier.weight(1f), compact = isCompactWidth)
                        WrappedStatTile("${stats.uniqueAnimesWatched}", "ANIMES", secondary, Modifier.weight(1f), compact = isCompactWidth)
                        WrappedStatTile("${stats.completedCount}", "COMPLETADOS", glow, Modifier.weight(1f), compact = isCompactWidth)
                    }
                }
            }
        }
    }
}

@Composable
private fun WrappedTopOneSlide(
    stats: ProfileWatchStats,
    primary: Color,
    secondary: Color
) {
    val top = stats.topAnime
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val availWidth = maxWidth
        val availHeight = maxHeight
        val isTwoColumn = availWidth >= 520.dp && availWidth > availHeight
        val isCompactWidth = availWidth < 360.dp
        val isCompactHeight = availHeight < 500.dp
        val horizontalPad = if (isCompactWidth) 16.dp else 24.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = horizontalPad, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            if (top == null) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "TU OBSESIÓN #1",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.sp,
                        color = primary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Aún sin trono ocupado",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color.White.copy(alpha = 0.09f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                        modifier = Modifier
                            .widthIn(max = 420.dp)
                            .fillMaxWidth()
                    ) {
                        Text(
                            text = "Reproduce tu primer episodio para coronar tu anime favorito.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = 0.85f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                }
            } else if (isTwoColumn) {
                val posterHeight = (availHeight * 0.78f).coerceIn(140.dp, 320.dp)
                val audioLabel = if (top.providerId == AnimeProvider.LATANIME.id) "Doblado Latino" else "Subtitulado"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TopOnePosterCard(
                        top = top,
                        primary = primary,
                        secondary = secondary,
                        modifier = Modifier
                            .height(posterHeight)
                            .aspectRatio(0.70f)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Text(
                            text = "TU OBSESIÓN #1",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 2.sp,
                            color = primary
                        )
                        Text(
                            text = "No pudiste dejar de verlo",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                        Text(
                            text = top.animeTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                        ) {
                            Text(
                                text = "${top.episodesWatched} episodios · ${formatWatchDuration(top.watchTimeMs)} · $audioLabel",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            } else {
                val maxPosterHeight = (availHeight * 0.48f).coerceIn(150.dp, 310.dp)
                val maxPosterWidth = (availWidth * 0.62f).coerceIn(110.dp, 220.dp)
                val resolvedWidth = minOf(maxPosterWidth, maxPosterHeight * 0.70f)
                val audioLabel = if (top.providerId == AnimeProvider.LATANIME.id) "Doblado Latino" else "Subtitulado"

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "TU OBSESIÓN #1",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.sp,
                        color = primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "No pudiste dejar de verlo",
                        style = if (isCompactHeight) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(if (isCompactHeight) 14.dp else 20.dp))
                    TopOnePosterCard(
                        top = top,
                        primary = primary,
                        secondary = secondary,
                        modifier = Modifier
                            .width(resolvedWidth)
                            .aspectRatio(0.70f)
                    )
                    Spacer(modifier = Modifier.height(if (isCompactHeight) 12.dp else 18.dp))
                    Text(
                        text = top.animeTitle,
                        style = if (isCompactWidth) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                    ) {
                        Text(
                            text = "${top.episodesWatched} episodios · ${formatWatchDuration(top.watchTimeMs)} · $audioLabel",
                            style = if (isCompactWidth) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopOnePosterCard(
    top: TopWatchedAnime,
    primary: Color,
    secondary: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color.White.copy(alpha = 0.08f),
        border = BorderStroke(2.dp, Brush.linearGradient(listOf(primary, secondary))),
        modifier = modifier
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (top.coverUrl.isNotBlank()) {
                AsyncImage(
                    model = top.coverUrl,
                    contentDescription = top.animeTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(primary, secondary))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WorkspacePremium,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(52.dp)
                    )
                }
            }
            Surface(
                shape = CutCornerShape(bottomEnd = 12.dp),
                color = primary,
                modifier = Modifier.align(Alignment.TopStart)
            ) {
                Text(
                    text = "#1",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun WrappedTopFiveSlide(
    stats: ProfileWatchStats,
    primary: Color,
    secondary: Color,
    glow: Color
) {
    val maxEps = (stats.topAnimes.maxOfOrNull { it.episodesWatched } ?: 1).coerceAtLeast(1)
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTwoColumn = maxWidth >= 600.dp && maxWidth > maxHeight
        val isCompactWidth = maxWidth < 360.dp
        val isCompactHeight = maxHeight < 500.dp
        val horizontalPad = if (isCompactWidth) 14.dp else 22.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = horizontalPad, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "TU TOP 5 ANIMES",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.sp,
                    color = secondary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Los mundos que más visitaste",
                    style = if (isCompactHeight || isCompactWidth) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Black,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(if (isCompactHeight) 10.dp else 16.dp))
                if (stats.topAnimes.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color.White.copy(alpha = 0.1f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Todavía no hay suficientes episodios en tu historial.",
                            color = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.padding(22.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                } else if (isTwoColumn) {
                    val leftItems = stats.topAnimes.take(3)
                    val rightItems = stats.topAnimes.drop(3)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            leftItems.forEachIndexed { idx, anime ->
                                TopFiveAnimeRow(
                                    rank = idx + 1,
                                    anime = anime,
                                    maxEps = maxEps,
                                    primary = primary,
                                    secondary = secondary,
                                    glow = glow,
                                    compact = true
                                )
                            }
                        }
                        if (rightItems.isNotEmpty()) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rightItems.forEachIndexed { offset, anime ->
                                    TopFiveAnimeRow(
                                        rank = offset + 4,
                                        anime = anime,
                                        maxEps = maxEps,
                                        primary = primary,
                                        secondary = secondary,
                                        glow = glow,
                                        compact = true
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 7.dp else 10.dp)) {
                        stats.topAnimes.forEachIndexed { idx, anime ->
                            TopFiveAnimeRow(
                                rank = idx + 1,
                                anime = anime,
                                maxEps = maxEps,
                                primary = primary,
                                secondary = secondary,
                                glow = glow,
                                compact = isCompactHeight || isCompactWidth
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopFiveAnimeRow(
    rank: Int,
    anime: TopWatchedAnime,
    maxEps: Int,
    primary: Color,
    secondary: Color,
    glow: Color,
    compact: Boolean
) {
    val accent = when (rank) {
        1 -> primary
        2 -> secondary
        3 -> glow
        else -> Color.White.copy(alpha = 0.7f)
    }
    val ratio = (anime.episodesWatched.toFloat() / maxEps.toFloat()).coerceIn(0.12f, 1f)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = if (rank == 1) 0.16f else 0.09f),
        border = BorderStroke(
            1.dp,
            if (rank == 1) primary.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.16f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (compact) 8.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp)
        ) {
            Text(
                text = "#$rank",
                style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                color = accent,
                modifier = Modifier.width(if (compact) 28.dp else 34.dp),
                textAlign = TextAlign.Center
            )
            AsyncImage(
                model = anime.coverUrl,
                contentDescription = anime.animeTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(
                        width = if (compact) 38.dp else 44.dp,
                        height = if (compact) 52.dp else 62.dp
                    )
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.12f))
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = anime.animeTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(ratio)
                            .background(accent)
                    )
                }
                val audioTag = if (anime.providerId == AnimeProvider.LATANIME.id) "Latino" else "Sub"
                Text(
                    text = "${anime.episodesWatched} eps · ${formatWatchDuration(anime.watchTimeMs)} · $audioTag",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun WrappedAudioAndHabitSlide(
    stats: ProfileWatchStats,
    primary: Color,
    secondary: Color,
    glow: Color
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTwoColumn = maxWidth >= 560.dp && maxWidth > maxHeight
        val isCompactWidth = maxWidth < 360.dp
        val isCompactHeight = maxHeight < 500.dp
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
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "TU ADN OTAKU",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 2.sp,
                            color = glow
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OtakuRankCard(stats, primary, secondary, glow, compact = isCompactHeight)
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AudioPreferenceCard(stats, primary, secondary, compact = isCompactHeight)
                        HabitTilesRow(stats, secondary, glow, compact = isCompactHeight)
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "TU ADN OTAKU",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.sp,
                        color = glow
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OtakuRankCard(stats, primary, secondary, glow, compact = isCompactHeight)
                    Spacer(modifier = Modifier.height(if (isCompactHeight) 12.dp else 18.dp))
                    AudioPreferenceCard(stats, primary, secondary, compact = isCompactWidth)
                    Spacer(modifier = Modifier.height(if (isCompactHeight) 10.dp else 14.dp))
                    HabitTilesRow(stats, secondary, glow, compact = isCompactWidth)
                }
            }
        }
    }
}

@Composable
private fun OtakuRankCard(
    stats: ProfileWatchStats,
    primary: Color,
    secondary: Color,
    glow: Color,
    compact: Boolean
) {
    Surface(
        shape = CutCornerShape(topStart = 18.dp, bottomEnd = 18.dp, topEnd = 6.dp, bottomStart = 6.dp),
        color = Color.White.copy(alpha = 0.12f),
        border = BorderStroke(1.5.dp, Brush.horizontalGradient(listOf(primary, secondary))),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(if (compact) 14.dp else 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = glow,
                modifier = Modifier.size(if (compact) 24.dp else 30.dp)
            )
            Text(
                text = stats.otakuAuraLabel.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp,
                color = secondary,
                textAlign = TextAlign.Center
            )
            Text(
                text = stats.otakuRankTitle,
                style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Text(
                text = stats.otakuRankSubtitle,
                style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.82f),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun AudioPreferenceCard(
    stats: ProfileWatchStats,
    primary: Color,
    secondary: Color,
    compact: Boolean
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.White.copy(alpha = 0.09f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(if (compact) 12.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Subtitulado ${stats.subPercent}%",
                    style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = primary,
                    maxLines = 1
                )
                Text(
                    text = "Latino ${stats.dubPercent}%",
                    style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = secondary,
                    maxLines = 1
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.15f))
            ) {
                if (stats.subPercent > 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(stats.subPercent.toFloat())
                            .background(primary)
                    )
                }
                if (stats.dubPercent > 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(stats.dubPercent.toFloat())
                            .background(secondary)
                    )
                }
            }
        }
    }
}

@Composable
private fun HabitTilesRow(
    stats: ProfileWatchStats,
    secondary: Color,
    glow: Color,
    compact: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White.copy(alpha = 0.09f),
            modifier = Modifier.weight(1f)
        ) {
            Column(
                modifier = Modifier.padding(if (compact) 11.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocalFireDepartment,
                    contentDescription = null,
                    tint = glow,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "${stats.longestStreakDays} días",
                    style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Mejor racha · ${stats.activeDaysCount} días activos",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.75f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White.copy(alpha = 0.09f),
            modifier = Modifier.weight(1f)
        ) {
            Column(
                modifier = Modifier.padding(if (compact) 11.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = secondary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stats.favoriteWeekdayLabel,
                    style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stats.favoriteHourRangeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.75f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun WrappedSharePosterSlide(
    profile: UserProfile,
    stats: ProfileWatchStats,
    selectedPalette: WrappedThemePalette,
    onSelectPalette: (WrappedThemePalette) -> Unit,
    primary: Color,
    secondary: Color,
    glow: Color
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTwoColumn = maxWidth >= 560.dp && maxWidth > maxHeight
        val isCompactWidth = maxWidth < 360.dp
        val isCompactHeight = maxHeight < 500.dp
        val horizontalPad = if (isCompactWidth) 14.dp else 20.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = horizontalPad, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isTwoColumn) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WrappedPosterPreviewCard(
                        profile = profile,
                        stats = stats,
                        selectedPalette = selectedPalette,
                        primary = primary,
                        secondary = secondary,
                        glow = glow,
                        compact = isCompactHeight,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .widthIn(max = 320.dp)
                            .fillMaxWidth()
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "LISTO PARA COMPARTIR",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.6.sp,
                            color = secondary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Personaliza tu póster",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Se exportará como imagen vertical en alta calidad lista para historias o redes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        WrappedPalettePickerRow(
                            selectedPalette = selectedPalette,
                            onSelectPalette = onSelectPalette
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "LISTO PARA COMPARTIR",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.6.sp,
                        color = secondary
                    )
                    Spacer(modifier = Modifier.height(if (isCompactHeight) 6.dp else 10.dp))
                    WrappedPosterPreviewCard(
                        profile = profile,
                        stats = stats,
                        selectedPalette = selectedPalette,
                        primary = primary,
                        secondary = secondary,
                        glow = glow,
                        compact = isCompactHeight || isCompactWidth,
                        modifier = Modifier
                            .widthIn(max = 330.dp)
                            .fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(if (isCompactHeight) 10.dp else 16.dp))
                    Text(
                        text = "Elige el estilo del póster",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    WrappedPalettePickerRow(
                        selectedPalette = selectedPalette,
                        onSelectPalette = onSelectPalette
                    )
                }
            }
        }
    }
}

@Composable
private fun WrappedPosterPreviewCard(
    profile: UserProfile,
    stats: ProfileWatchStats,
    selectedPalette: WrappedThemePalette,
    primary: Color,
    secondary: Color,
    glow: Color,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(selectedPalette.bgMid),
        border = BorderStroke(1.6.dp, Brush.linearGradient(listOf(primary, secondary))),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(selectedPalette.bgTop),
                            Color(selectedPalette.bgMid),
                            Color(selectedPalette.bgBottom)
                        )
                    )
                )
                .padding(if (compact) 14.dp else 18.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 9.dp else 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Surface(color = primary, shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "KITSUNE WRAPPED",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.9.sp,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(if (compact) 34.dp else 40.dp)
                        .clip(CircleShape)
                        .border(2.dp, primary, CircleShape)
                ) {
                    ProfileAvatarImage(
                        avatarKey = profile.avatarKey,
                        customAvatarPath = profile.customAvatarPath,
                        customAvatarData = profile.customAvatarData,
                        contentDescription = profile.name,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.10f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(if (compact) 10.dp else 12.dp)) {
                    Text(
                        text = "TIEMPO TOTAL",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = secondary
                    )
                    Text(
                        text = formatWatchDuration(stats.totalWatchTimeMs),
                        style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${stats.totalEpisodesWatched} eps · ${stats.uniqueAnimesWatched} animes · racha ${stats.longestStreakDays}d",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (stats.topAnimes.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)) {
                    Text(
                        text = "TOP ANIMES",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = secondary
                    )
                    stats.topAnimes.take(3).forEachIndexed { idx, anime ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "#${idx + 1}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Black,
                                color = if (idx == 0) primary else if (idx == 1) secondary else glow
                            )
                            Text(
                                text = anime.animeTitle,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${anime.episodesWatched} ep",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = primary.copy(alpha = 0.22f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(if (compact) 8.dp else 10.dp)) {
                    Text(
                        text = "Sub ${stats.subPercent}% · Latino ${stats.dubPercent}%",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                    Text(
                        text = stats.otakuRankTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Text(
                text = "KITSUNESTREAM · ${WrappedPosterExporter.currentPeriodStamp().uppercase()}",
                fontSize = 9.sp,
                letterSpacing = 1.2.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White.copy(alpha = 0.65f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun WrappedPalettePickerRow(
    selectedPalette: WrappedThemePalette,
    onSelectPalette: (WrappedThemePalette) -> Unit
) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WrappedThemePalette.entries.forEach { palette ->
            val isSelected = palette == selectedPalette
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectPalette(palette) }
                    .padding(4.dp)
                    .testTag("wrapped_palette_${palette.id}")
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(Color(palette.accentPrimary), Color(palette.accentSecondary))
                            )
                        )
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) Color.White else Color.White.copy(alpha = 0.3f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = palette.label,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Text(
                    text = palette.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.7f),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun WrappedStatTile(
    value: String,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = if (compact) 6.dp else 8.dp,
                vertical = if (compact) 10.dp else 14.dp
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                fontSize = if (compact) 9.sp else 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = if (compact) 0.3.sp else 0.6.sp,
                color = Color.White.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
