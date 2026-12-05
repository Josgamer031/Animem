package com.example.ui.components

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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.model.AnimeProvider
import com.example.model.ProfileWatchStats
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
            // Subtle anime ambient background orbs & speedlines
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

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Segmented story progress bar
                Row(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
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

                // Top header row (badge + play/pause + close)
                Row(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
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
                            overflow = TextOverflow.Ellipsis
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
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .pointerInput(pagerState) {
                            detectTapGestures { offset ->
                                val width = size.width.toFloat().coerceAtLeast(1f)
                                if (pagerState.currentPage == WRAPPED_SLIDE_COUNT - 1) return@detectTapGestures
                                scope.launch {
                                    if (offset.x < width * 0.30f && pagerState.currentPage > 0) {
                                        pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                    } else if (offset.x > width * 0.70f && pagerState.currentPage < WRAPPED_SLIDE_COUNT - 1) {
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
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (pagerState.currentPage < WRAPPED_SLIDE_COUNT - 1) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .heightIn(min = 50.dp)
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
                                modifier = Modifier.padding(horizontal = 18.dp)
                            ) {
                                Text(
                                    text = "Siguiente",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelLarge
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
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("wrapped_share_button")
                    ) {
                        if (isExporting) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Generando póster…", fontWeight = FontWeight.Bold)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Compartir mi Wrapped",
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(86.dp)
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
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = "TU RESUMEN ANIME",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 2.sp,
            color = secondary
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Hasta hoy has disfrutado",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White.copy(alpha = 0.85f),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = formatWatchDuration(animatedMinutes * 60_000L),
            fontSize = 56.sp,
            lineHeight = 60.sp,
            fontWeight = FontWeight.Black,
            color = Color.White,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = when {
                stats.totalEpisodesWatched == 0 -> "Empieza a ver episodios para desbloquear tu historial."
                approxMovies >= 2 -> "Equivalente a unas $approxMovies películas de anime sin parar."
                else -> "Cada minuto cuenta en tu viaje otaku."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.78f),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(30.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            WrappedStatTile("$animatedEps", "EPISODIOS", primary, Modifier.weight(1f))
            WrappedStatTile("${stats.uniqueAnimesWatched}", "ANIMES", secondary, Modifier.weight(1f))
            WrappedStatTile("${stats.completedCount}", "COMPLETADOS", glow, Modifier.weight(1f))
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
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
            text = if (top != null) "No pudiste dejar de verlo" else "Aún sin trono ocupado",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(22.dp))
        if (top != null) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.White.copy(alpha = 0.08f),
                border = BorderStroke(2.dp, Brush.linearGradient(listOf(primary, secondary))),
                modifier = Modifier
                    .width(210.dp)
                    .aspectRatio(0.70f)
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
                                modifier = Modifier.size(56.dp)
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
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = top.animeTitle,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(10.dp))
            val audioLabel = if (top.providerId == AnimeProvider.LATANIME.id) "Doblado Latino" else "Subtitulado"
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
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        } else {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.White.copy(alpha = 0.09f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Reproduce tu primer episodio para coronar tu anime favorito.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(28.dp)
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "TU TOP 5 ANIMES",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 2.sp,
            color = secondary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Los mundos que más visitaste",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Black,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(18.dp))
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
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                stats.topAnimes.forEachIndexed { idx, anime ->
                    val accent = when (idx) {
                        0 -> primary
                        1 -> secondary
                        2 -> glow
                        else -> Color.White.copy(alpha = 0.7f)
                    }
                    val ratio = (anime.episodesWatched.toFloat() / maxEps.toFloat()).coerceIn(0.12f, 1f)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White.copy(alpha = if (idx == 0) 0.16f else 0.09f),
                        border = BorderStroke(
                            1.dp,
                            if (idx == 0) primary.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.16f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "#${idx + 1}",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Black,
                                color = accent,
                                modifier = Modifier.width(34.dp),
                                textAlign = TextAlign.Center
                            )
                            AsyncImage(
                                model = anime.coverUrl,
                                contentDescription = anime.animeTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 44.dp, height = 62.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.White.copy(alpha = 0.12f))
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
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
                                    color = Color.White.copy(alpha = 0.78f)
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
private fun WrappedAudioAndHabitSlide(
    stats: ProfileWatchStats,
    primary: Color,
    secondary: Color,
    glow: Color
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.Center,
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
        Surface(
            shape = CutCornerShape(topStart = 18.dp, bottomEnd = 18.dp, topEnd = 6.dp, bottomStart = 6.dp),
            color = Color.White.copy(alpha = 0.12f),
            border = BorderStroke(1.5.dp, Brush.horizontalGradient(listOf(primary, secondary))),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = glow,
                    modifier = Modifier.size(30.dp)
                )
                Text(
                    text = stats.otakuAuraLabel.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp,
                    color = secondary
                )
                Text(
                    text = stats.otakuRankTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stats.otakuRankSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.82f),
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Audio preference bar
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White.copy(alpha = 0.09f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Subtitulado ${stats.subPercent}%",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = primary
                    )
                    Text(
                        text = "Latino ${stats.dubPercent}%",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = secondary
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

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White.copy(alpha = 0.09f),
                modifier = Modifier.weight(1f)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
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
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        color = Color.White
                    )
                    Text(
                        text = "Mejor racha · ${stats.activeDaysCount} días activos",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.75f)
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White.copy(alpha = 0.09f),
                modifier = Modifier.weight(1f)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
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
                        style = MaterialTheme.typography.titleLarge,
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "LISTO PARA COMPARTIR",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.6.sp,
            color = secondary
        )
        Spacer(modifier = Modifier.height(10.dp))

        // Compact 9:16 visual preview of the exported PNG poster
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(selectedPalette.bgMid),
            border = BorderStroke(1.6.dp, Brush.linearGradient(listOf(primary, secondary))),
            modifier = Modifier
                .widthIn(max = 310.dp)
                .fillMaxWidth()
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
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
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
                            color = Color.White
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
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
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "TIEMPO TOTAL",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = secondary
                        )
                        Text(
                            text = formatWatchDuration(stats.totalWatchTimeMs),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Black,
                            color = Color.White
                        )
                        Text(
                            text = "${stats.totalEpisodesWatched} eps · ${stats.uniqueAnimesWatched} animes · racha ${stats.longestStreakDays}d",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                }

                if (stats.topAnimes.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    Column(modifier = Modifier.padding(10.dp)) {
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
                            color = Color.White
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

        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Elige el estilo del póster",
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.8f)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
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
                            .size(44.dp)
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
                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}

@Composable
private fun WrappedStatTile(
    value: String,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                color = accent,
                maxLines = 1
            )
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                color = Color.White.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
